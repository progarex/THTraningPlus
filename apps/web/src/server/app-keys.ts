import { createHmac, randomUUID, timingSafeEqual } from 'node:crypto';
import type { Config } from './config.js';
import type { AppKey, StatusSettings } from '../shared/schemas.js';
import { statusSettingsSchema } from '../shared/schemas.js';
import type { Repository, Unit } from './database.js';
import { fail } from './errors.js';

export interface KeyRecord extends AppKey { keyHash: Buffer; activeSlot: number | null }
interface SettingsRecord { minAppVersion: string; clubsEnabled: boolean }
const iso = (value: string | Date): string => new Date(value).toISOString();
export function appKeyDto(row: KeyRecord): AppKey {
  return { id: row.id, label: row.label, status: row.status, createdAt: iso(row.createdAt),
    revokedAt: row.revokedAt ? iso(row.revokedAt) : null, lastUsedAt: row.lastUsedAt ? iso(row.lastUsedAt) : null };
}
export class AppKeyCache {
  private keys: KeyRecord[] = [];
  private settings: StatusSettings | undefined;
  private loadedAt = 0;
  private epoch = 0;
  private nextMissReloadAt = 0;
  private refreshing: Promise<void> | undefined;
  constructor(private readonly config: Config, private readonly repository: Repository, private readonly now = Date.now) {}
  get ready(): boolean { return this.settings !== undefined; }
  get statusSettings(): StatusSettings {
    if (!this.settings) fail(503, 'APP_KEY_CACHE_NOT_READY');
    return structuredClone(this.settings);
  }
  digest(key: string): Buffer {
    if (!this.config.appKeyPepper) fail(503, 'APP_KEY_NOT_CONFIGURED');
    return createHmac('sha256', this.config.appKeyPepper).update(key).digest();
  }
  async hydrate(): Promise<void> {
    if (this.refreshing) return this.refreshing;
    this.digest('');
    this.refreshing = (async () => {
      for (let attempt = 0; attempt < 3; attempt++) {
        const epoch = this.epoch;
        const snapshot = await this.repository.transaction(async unit => {
          const keys = await unit.query<KeyRecord>('SELECT * FROM dbo.AppKeys');
          const [settings] = await unit.query<SettingsRecord>('SELECT minAppVersion,clubsEnabled FROM dbo.StatusSettings WHERE id=1');
          if (!settings) fail(503, 'APP_KEY_CACHE_NOT_READY');
          const parsed = statusSettingsSchema.safeParse({
            minAppVersion: settings.minAppVersion, features: { clubs: Boolean(settings.clubsEnabled) },
          });
          if (!parsed.success) fail(503, 'APP_KEY_CACHE_CONFIGURATION_INVALID');
          return { keys, settings: parsed.data };
        });
        // Never replace a just-committed administrative mutation with an older snapshot.
        if (epoch !== this.epoch) continue;
        this.keys = snapshot.keys.map(key => ({ ...key, keyHash: Buffer.from(key.keyHash) }));
        this.settings = snapshot.settings;
        this.loadedAt = this.now();
        return;
      }
      fail(503, 'APP_KEY_CACHE_REFRESH_FAILED');
    })().finally(() => { this.refreshing = undefined; });
    return this.refreshing;
  }
  private find(key: string | undefined): KeyRecord {
    if (!key || !/^[A-Za-z0-9_-]{43,256}$/.test(key)) fail(401, 'APP_KEY_INVALID');
    if (!this.config.appKeyPepper) fail(401, 'APP_KEY_INVALID');
    const digest = this.digest(key);
    let found: KeyRecord | undefined;
    for (const candidate of this.keys) {
      if (timingSafeEqual(digest, candidate.keyHash)) found = candidate;
    }
    if (!found) fail(401, 'APP_KEY_INVALID');
    if (found.status === 'REVOKED') fail(401, 'APP_KEY_REVOKED');
    return found;
  }
  async validate(key: string | undefined, version: string | undefined, status: boolean): Promise<string> {
    if (key && /^[A-Za-z0-9_-]{43,256}$/.test(key) && this.config.appKeyPepper &&
      !this.keys.some(candidate => timingSafeEqual(this.digest(key), candidate.keyHash)) && (this.refreshing || this.now() >= this.nextMissReloadAt)) {
      this.nextMissReloadAt = this.now() + 30000;
      await this.hydrate();
    }
    let found = this.find(key);
    if (!status && this.now() - this.loadedAt >= 600000) {
      await this.hydrate();
      found = this.find(key);
    }
    const settings = this.statusSettings;
    const parts = (value: string) => value.split('.').map(Number);
    if (!version || !/^\d{1,9}(?:\.\d{1,9}){0,2}$/.test(version)) fail(426, 'APP_UPDATE_REQUIRED');
    const current = parts(version), minimum = parts(settings.minAppVersion);
    for (let i = 0; i < 3; i++) {
      if ((current[i] ?? 0) < (minimum[i] ?? 0)) fail(426, 'APP_UPDATE_REQUIRED');
      if ((current[i] ?? 0) > (minimum[i] ?? 0)) break;
    }
    return found.id;
  }
  async recordUse(id: string): Promise<void> {
    const key = this.keys.find(item => item.id === id && item.status === 'ACTIVE');
    if (!key || (key.lastUsedAt && this.now() - new Date(key.lastUsedAt).getTime() < 600000)) return;
    await this.repository.transaction(async unit => {
      await unit.query("UPDATE dbo.AppKeys SET lastUsedAt=SYSUTCDATETIME() WHERE id=@id AND status='ACTIVE'", { id });
    });
    key.lastUsedAt = new Date(this.now()).toISOString();
  }
  publishKey(key: KeyRecord): void {
    this.epoch++;
    this.keys = [...this.keys.filter(item => item.id !== key.id), key];
  }
  publishSettings(settings: StatusSettings): void { this.epoch++; this.settings = structuredClone(settings); }
  async register(unit: Unit, label: string, key: string): Promise<KeyRecord> {
    if (!/^[A-Za-z0-9_-]{43}$/.test(key) || Buffer.from(key, 'base64url').toString('base64url') !== key)
      fail(400, 'APP_KEY_INVALID');
    const hash = this.digest(key);
    const existing = await unit.query<KeyRecord>('SELECT * FROM dbo.AppKeys WITH(UPDLOCK,HOLDLOCK) WHERE keyHash=@hash', { hash });
    if (existing[0]) {
      if (existing[0].status !== 'ACTIVE') fail(409, 'APP_KEY_REVOKED');
      if (existing[0].label !== label) fail(409, 'APP_KEY_LABEL_MISMATCH');
      return existing[0];
    }
    const active = await unit.query<KeyRecord>("SELECT * FROM dbo.AppKeys WITH(UPDLOCK,HOLDLOCK) WHERE status='ACTIVE'");
    if (active.length >= 2) fail(409, 'APP_KEY_LIMIT_REACHED');
    const id = randomUUID(), activeSlot = active.some(item => item.activeSlot === 1) ? 2 : 1;
    await unit.query("INSERT dbo.AppKeys(id,label,keyHash,status,activeSlot) VALUES(@id,@label,@hash,'ACTIVE',@slot)",
      { id, label, hash, slot: activeSlot });
    const [record] = await unit.query<KeyRecord>('SELECT * FROM dbo.AppKeys WHERE id=@id', { id });
    if (!record) fail(503, 'DEPENDENCY_UNAVAILABLE');
    return record;
  }
  async revoke(unit: Unit, id: string): Promise<KeyRecord> {
    await unit.query("UPDATE dbo.AppKeys SET status='REVOKED',activeSlot=NULL,revokedAt=COALESCE(revokedAt,SYSUTCDATETIME()) WHERE id=@id", { id });
    const [record] = await unit.query<KeyRecord>('SELECT * FROM dbo.AppKeys WHERE id=@id', { id });
    if (!record) fail(404, 'NOT_FOUND');
    return record;
  }
}
