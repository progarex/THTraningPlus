import { test } from 'node:test';
import assert from 'node:assert/strict';
import { randomBytes } from 'node:crypto';
import { readFile } from 'node:fs/promises';
import type { Unit, Row, Params, Repository } from '../../src/server/database.js';
import { importLibrary } from '../../src/server/library.js';
import { canonicalLibrary, canonicalSource } from '../../src/server/workouts.js';
import { createHash } from 'node:crypto';
import { purgeRetention } from '../../src/server/privacy.js';
import { loadConfig } from '../../src/server/config.js';
import { AppKeyCache } from '../../src/server/app-keys.js';
import { migrate } from '../../src/server/migrations.js';

test('library import validates all loaded workouts, upserts by id and records exact source hash', async () => {
  const statements: { sql: string; params: Params }[] = [];
  const metadata = { version: 'test', workoutCount: canonicalLibrary.workouts.length, movementCount: canonicalLibrary.movements.length,
    sourceHash: createHash('sha256').update(canonicalSource).digest('hex'), updatedAt: new Date() };
  const unit: Unit = { query: async <T extends Row>(sql: string, params: Params = {}) => {
    statements.push({ sql, params }); return (sql.startsWith('SELECT version') ? [metadata] : []) as unknown as T[];
  } };
  for (let attempt = 0; attempt < 2; attempt++) assert.equal((await importLibrary(unit)).sourceHash, metadata.sourceHash);
  const upserts = statements.filter(item => item.sql.startsWith('UPDATE dbo.LibraryWorkouts'));
  assert.equal(upserts.length, canonicalLibrary.workouts.length * 2);
  assert.deepEqual(upserts.slice(0, canonicalLibrary.workouts.length).map(item => item.params.id), canonicalLibrary.workouts.map(item => item.id));
  assert.ok(statements.some(item => item.sql.includes('WHERE id=1 AND sourceHash<>@hash')));
  assert.ok(statements.some(item => item.sql.includes('DELETE dbo.LibraryMovements')));
});

test('retention uses configurable cutoffs, only eligible members and credential-first account erasure', async () => {
  const statements: { sql: string; params: Params }[] = [];
  const config = loadConfig({ RETENTION_AUDIT_DAYS: '7', RETENTION_NEVER_LOGGED_IN_DAYS: '14', RETENTION_STALE_ACCOUNT_DAYS: '365' });
  const unit: Unit = { query: async <T extends Row>(sql: string, params: Params = {}) => {
    statements.push({ sql, params }); return (sql.startsWith('SELECT id FROM dbo.Users') ? [{ id: 'eligible-user' }] : []) as unknown as T[];
  } };
  assert.deepEqual(await purgeRetention(unit, config), { deletedAccounts: 1 });
  assert.equal(statements[0]!.params.auditDays, 7);
  assert.match(statements[1]!.sql, /role='MEMBER'/);
  assert.equal(statements[1]!.params.neverDays, 14); assert.equal(statements[1]!.params.staleDays, 365);
  assert.equal(statements[2]!.params.uid, 'eligible-user');
  assert.ok(statements[2]!.sql.indexOf('DELETE dbo.RefreshTokens') < statements[2]!.sql.indexOf('DELETE dbo.Users'));
  for (const value of ['0', '-1', 'abc', '3651']) assert.throws(() => loadConfig({ RETENTION_AUDIT_DAYS: value }));
});

test('cache cold hydration and misses coalesce; unknown-key reloads are bounded and discover rotated keys', async () => {
  let now = 100, reads = 0;
  const config = loadConfig({ APP_KEY_PEPPER: randomBytes(32).toString('base64') });
  const keys: Row[] = [];
  const repository: Repository = { transaction: async work => work({ query: async <T extends Row>(sql: string) => {
    reads++; return (sql.includes('FROM dbo.AppKeys') ? keys : [{ minAppVersion: '1', clubsEnabled: true }]) as T[];
  } }), close: async () => {} };
  const cache = new AppKeyCache(config, repository, () => now);
  const secret = randomBytes(32).toString('base64url'), unknown = randomBytes(32).toString('base64url');
  keys.push({ id: 'first', keyHash: cache.digest(secret), status: 'ACTIVE' });
  await Promise.all([cache.validate(secret, '1', true), cache.validate(secret, '1', true)]);
  assert.equal(cache.ready, true); assert.equal(reads, 2);
  for (let attempt = 0; attempt < 5; attempt++) await assert.rejects(cache.validate(unknown, '1', true), { code: 'APP_KEY_INVALID' });
  assert.equal(reads, 2);
  keys.push({ id: 'rotated', keyHash: cache.digest(unknown), status: 'ACTIVE' }); now += 30001;
  assert.equal(await cache.validate(unknown, '1', true), 'rotated'); assert.equal(reads, 4);
  const startup = await readFile(new URL('../../src/server/index.ts', import.meta.url), 'utf8');
  assert.ok(startup.indexOf('await appKeyCache.hydrate()') < startup.indexOf('await app.listen('));
});

test('fresh baseline migration is checksum tracked and safe to run twice', async () => {
  const applied = new Map<string, string>(); let createUsers = 0, alterUsernames = 0;
  const repository: Repository = { transaction: async work => work({ query: async <T extends Row>(sql: string, params: Params = {}) => {
    if (sql.includes('CREATE TABLE dbo.Users')) createUsers++;
    if (sql.includes('DROP CONSTRAINT CK_Users_Username')) alterUsernames++;
    if (sql.includes('INSERT dbo.SchemaMigrations')) applied.set(String(params.name), String(params.checksum));
    return (sql.includes('SELECT @result') ? [{ result: 0 }] : sql.startsWith('SELECT checksum') && applied.has(String(params.name)) ? [{ checksum: applied.get(String(params.name)) }] : []) as unknown as T[];
  } }), close: async () => {} };
  await migrate(repository); await migrate(repository);
  assert.deepEqual([...applied.keys()], ['001_baseline.sql', '002_username_hyphens.sql']);
  assert.equal(createUsers, 1); assert.equal(alterUsernames, 1);
});
