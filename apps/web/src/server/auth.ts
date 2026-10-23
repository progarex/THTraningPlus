import { createHash, randomBytes, randomUUID, timingSafeEqual } from 'node:crypto';
import argon2 from 'argon2';
import { SignJWT, jwtVerify } from 'jose';
import type { Config } from './config.js';
import type { Repository, Row, Unit } from './database.js';
import type { User } from '../shared/schemas.js';
import { ApiError, fail } from './errors.js';

export const tokenHash = (token: string): Buffer => createHash('sha256').update(token).digest();
export const temporaryPassword = (): string => randomBytes(24).toString('base64url');
export const passwordOptions = { type: argon2.argon2id, memoryCost: 19456, timeCost: 2, parallelism: 1 } as const;
const commonPasswords = new Set([
  'password', 'password1', 'password12', 'password123', 'password1234', 'password12345', 'password123456', 'password!',
  '1234567890', '12345678910', '12345678901', '123456789012', '0123456789', '1111111111', '0000000000',
  'qwerty12345', 'qwertyuiop', 'qwertyuiop123', 'qwertyuiop1', 'asdfghjkl1', 'asdfghjkl;', 'abcdefghij',
  'iloveyou123', 'iloveyou12', 'letmein1234', 'welcome123', 'welcome1234', 'welcome12345', 'admin12345',
  'administrator', 'changeme123', 'changeme1234', 'opentraining', 'opentraining+', 'contraseña', 'contrasena123',
  'trainingplus', 'trainingplus123', 'passwordpassword', 'p@ssw0rd123', 'p@ssword123', 'passw0rd123',
]);
export function checkPassword(password: string): void {
  if (password.length < 10 || password.length > 128 || commonPasswords.has(password.toLowerCase().normalize('NFKC')) ||
    /^(.)\1+$/.test(password)) fail(400, 'WEAK_PASSWORD');
}
export function userDto(row: Row): User {
  return { id: row.id, username: row.username, displayName: row.displayName, role: row.role,
    mustChangePassword: Boolean(row.mustChangePassword), favouriteClubId: row.favouriteClubId ?? null,
    enabled: Boolean(row.enabled), version: Buffer.from(row.version).toString('base64') };
}
export interface Actor { user: Row; sessionId: string; csrfToken?: string }
export interface SessionResult { accessToken: string; expiresIn: 900; user: User; refreshToken: string }
export interface WebSessionResult { user: User; csrfToken: string; sessionToken: string }
export class LoginLimiter {
  private buckets = new Map<string, { count: number; expires: number }>();
  constructor(private readonly now = Date.now) {}
  consume(ip: string, username: string): void {
    const now = this.now();
    for (const [key, value] of this.buckets) if (value.expires <= now) this.buckets.delete(key);
    if (this.buckets.size > 10000) throw new ApiError(429, 'RATE_LIMITED');
    const consume = (key: string, limit: number) => {
      const value = this.buckets.get(key) ?? { count: 0, expires: now + 900000 };
      value.count++; this.buckets.set(key, value);
      return value.count > limit;
    };
    const ipLimited = consume(`ip:${ip}`, 100);
    const nameLimited = consume(`user:${tokenHash(username).toString('hex')}`, 20);
    if (ipLimited || nameLimited) throw new ApiError(429, 'RATE_LIMITED');
  }
}
export class Authentication {
  private dummyHash?: Promise<string>;
  readonly limiter = new LoginLimiter();
  constructor(readonly config: Config, readonly repository: Repository) {}
  configured(): void {
    if (!this.config.publicOrigin || !this.config.activeKeyId || !this.config.signingKeys[this.config.activeKeyId])
      throw new ApiError(503, 'SIGNING_NOT_CONFIGURED', true);
  }
  private dummy(): Promise<string> {
    return this.dummyHash ??= argon2.hash(randomBytes(32), passwordOptions);
  }
  async issueWeb(unit: Unit, user: Row): Promise<WebSessionResult> {
    const sessionToken = randomBytes(32).toString('base64url'), csrfToken = randomBytes(32).toString('base64url');
    await unit.query(`INSERT dbo.WebSessions(tokenHash,userId,securityVersion,csrfToken,expiresAt)
      VALUES(@hash,@uid,@sv,@csrf,DATEADD(hour,12,SYSUTCDATETIME()))`,
    { hash: tokenHash(sessionToken), uid: user.id, sv: user.securityVersion, csrf: csrfToken });
    return { user: userDto(user), csrfToken, sessionToken };
  }
  async issue(unit: Unit, user: Row, sessionId?: string): Promise<SessionResult> {
    this.configured();
    const sid = sessionId ?? randomUUID();
    const refreshToken = randomBytes(32).toString('base64url');
    if (!sessionId) await unit.query(`INSERT dbo.Sessions(id,userId,securityVersion,expiresAt)
      VALUES(@sid,@uid,@sv,DATEADD(day,30,SYSUTCDATETIME()))`, { sid, uid: user.id, sv: user.securityVersion });
    await unit.query(`INSERT dbo.RefreshTokens(tokenHash,sessionId,expiresAt)
      SELECT @hash,id,expiresAt FROM dbo.Sessions WHERE id=@sid`, { hash: tokenHash(refreshToken), sid });
    const kid = this.config.activeKeyId!;
    const accessToken = await new SignJWT({ sid, sv: user.securityVersion })
      .setProtectedHeader({ alg: 'HS256', kid, typ: 'JWT' }).setSubject(user.id)
      .setIssuer(this.config.publicOrigin!).setAudience('opentraining-api').setIssuedAt().setExpirationTime('15m')
      .sign(this.config.signingKeys[kid]!);
    return { accessToken, expiresIn: 900, user: userDto(user), refreshToken };
  }
  async register(input: { username: string; password: string; displayName: string }, ip: string): Promise<SessionResult> {
    this.configured(); this.limiter.consume(ip, input.username); checkPassword(input.password);
    const passwordHash = await argon2.hash(input.password, passwordOptions);
    return this.repository.transaction(async unit => {
      if ((await unit.query('SELECT id FROM dbo.Users WITH(UPDLOCK,HOLDLOCK) WHERE username=@username', { username: input.username })).length)
        fail(409, 'USERNAME_TAKEN');
      const id = randomUUID();
      await unit.query(`INSERT dbo.Users(id,username,displayName,role,passwordHash)
        VALUES(@id,@username,@displayName,'MEMBER',@passwordHash)`, { id, username: input.username, displayName: input.displayName, passwordHash });
      const [user] = await unit.query('SELECT * FROM dbo.Users WHERE id=@id', { id });
      return this.issue(unit, user!);
    });
  }
  async login(input: { username: string; password: string }, ip: string, web: true): Promise<WebSessionResult>;
  async login(input: { username: string; password: string }, ip: string, web?: false): Promise<SessionResult>;
  async login(input: { username: string; password: string }, ip: string, web = false): Promise<SessionResult | WebSessionResult> {
    if (!web) this.configured();
    this.limiter.consume(ip, input.username);
    const dummyHash = await this.dummy();
    const result = await this.repository.transaction(async unit => {
      const [user] = await unit.query(`SELECT *, CASE WHEN lockedUntil>SYSUTCDATETIME() THEN 1 ELSE 0 END AS locked
        FROM dbo.Users WITH(UPDLOCK,HOLDLOCK) WHERE username=@username`, { username: input.username });
      const valid = await argon2.verify(user?.passwordHash ?? dummyHash, input.password).catch(() => false);
      if (!user || !valid || !user.enabled || user.deletedAt || user.locked) {
        if (user && user.enabled && !user.locked) await unit.query(`UPDATE dbo.Users SET
          failedAttempts=CASE WHEN failedAttempts>=9 THEN 0 ELSE failedAttempts+1 END,
          lockedUntil=CASE WHEN failedAttempts>=9 THEN DATEADD(minute,15,SYSUTCDATETIME()) ELSE lockedUntil END
          WHERE id=@id`, { id: user.id });
        await unit.query("INSERT dbo.AuthEvents(userId,event) VALUES(@uid,'LOGIN_FAILURE')", { uid: user?.id });
        if (user?.enabled && !user.locked && user.failedAttempts >= 9)
          await unit.query("INSERT dbo.AuthEvents(userId,event) VALUES(@uid,'LOCKOUT')", { uid: user.id });
        return null;
      }
      await unit.query(`UPDATE dbo.Users SET failedAttempts=0,lockedUntil=NULL,lastLoginAt=SYSUTCDATETIME() WHERE id=@id;
        INSERT dbo.AuthEvents(userId,event) VALUES(@id,'LOGIN_SUCCESS')`, { id: user.id });
      const [current] = await unit.query('SELECT * FROM dbo.Users WHERE id=@id', { id: user.id });
      return web ? this.issueWeb(unit, current!) : this.issue(unit, current!);
    });
    if (!result) fail(401, 'INVALID_CREDENTIALS');
    return result;
  }
  async refresh(token: string): Promise<SessionResult> {
    this.configured();
    const result = await this.repository.transaction(async unit => {
      const [entry] = await unit.query(`SELECT t.*,s.userId FROM dbo.RefreshTokens t
        JOIN dbo.Sessions s ON s.id=t.sessionId WHERE t.tokenHash=@hash`, { hash: tokenHash(token) });
      if (!entry) return null;
      const [user] = await unit.query('SELECT * FROM dbo.Users WITH(UPDLOCK,HOLDLOCK) WHERE id=@id', { id: entry.userId });
      const [session] = await unit.query(`SELECT *,CASE WHEN expiresAt>SYSUTCDATETIME() THEN 1 ELSE 0 END AS valid
        FROM dbo.Sessions WITH(UPDLOCK,HOLDLOCK) WHERE id=@sid`, { sid: entry.sessionId });
      const [current] = await unit.query(`SELECT *, CASE WHEN expiresAt>SYSUTCDATETIME() THEN 1 ELSE 0 END AS valid
        FROM dbo.RefreshTokens WITH(UPDLOCK,HOLDLOCK) WHERE tokenHash=@hash`, { hash: tokenHash(token) });
      if (current?.usedAt) {
        await unit.query('UPDATE dbo.Sessions SET revokedAt=SYSUTCDATETIME() WHERE id=@sid', { sid: entry.sessionId });
        return null;
      }
      if (!user?.enabled || user.deletedAt || !session?.valid || session.revokedAt || !current?.valid ||
        session.securityVersion !== user.securityVersion) return null;
      await unit.query('UPDATE dbo.RefreshTokens SET usedAt=SYSUTCDATETIME() WHERE tokenHash=@hash', { hash: tokenHash(token) });
      return this.issue(unit, user, session.id);
    });
    // Revocation above must commit, including on replay, before returning an error.
    if (!result) fail(401, 'INVALID_CREDENTIALS');
    return result;
  }
  async logout(token: string | undefined): Promise<void> {
    if (!token) return;
    await this.repository.transaction(async unit => {
      await unit.query(`UPDATE s SET revokedAt=SYSUTCDATETIME() FROM dbo.Sessions s
        JOIN dbo.RefreshTokens t ON t.sessionId=s.id WHERE t.tokenHash=@hash`, { hash: tokenHash(token) });
    });
  }
  async claims(authorization?: string): Promise<{ sub: string; sid: string; sv: number }> {
    this.configured();
    if (!authorization?.startsWith('Bearer ')) fail(401, 'AUTHENTICATION_REQUIRED');
    try {
      const { payload } = await jwtVerify(authorization.slice(7), header => {
        if (header.alg !== 'HS256' || !header.kid || !this.config.signingKeys[header.kid]) throw new Error();
        return this.config.signingKeys[header.kid]!;
      }, { algorithms: ['HS256'], issuer: this.config.publicOrigin!, audience: 'opentraining-api', maxTokenAge: '15m', requiredClaims: ['sub', 'sid', 'sv', 'iat', 'exp'] });
      if (typeof payload.sub !== 'string' || typeof payload.sid !== 'string' || !Number.isInteger(payload.sv)) throw new Error();
      return { sub: payload.sub, sid: payload.sid, sv: payload.sv as number };
    } catch { fail(401, 'AUTHENTICATION_REQUIRED'); }
  }
  async authorize(unit: Unit, claims: { sub: string; sid: string; sv: number }, allowForced = false): Promise<Actor> {
    const [user] = await unit.query('SELECT * FROM dbo.Users WITH(UPDLOCK,HOLDLOCK) WHERE id=@id', { id: claims.sub });
    const [session] = await unit.query(`SELECT * FROM dbo.Sessions WITH(UPDLOCK,HOLDLOCK)
      WHERE id=@sid AND userId=@uid AND revokedAt IS NULL AND expiresAt>SYSUTCDATETIME()`, { sid: claims.sid, uid: claims.sub });
    if (!user?.enabled || user.deletedAt || !session || claims.sv !== user.securityVersion || session.securityVersion !== user.securityVersion)
      fail(401, 'AUTHENTICATION_REQUIRED');
    if (user.mustChangePassword && !allowForced) fail(403, 'PASSWORD_CHANGE_REQUIRED');
    return { user, sessionId: session.id };
  }
  async authorizeWeb(unit: Unit, token: string, allowForced: boolean, csrf?: string): Promise<Actor> {
    const hash = tokenHash(token);
    const [session] = await unit.query(`SELECT * FROM dbo.WebSessions WITH(UPDLOCK,HOLDLOCK)
      WHERE tokenHash=@hash AND revokedAt IS NULL AND expiresAt>SYSUTCDATETIME()`, { hash });
    if (!session) fail(401, 'AUTHENTICATION_REQUIRED');
    const [user] = await unit.query('SELECT * FROM dbo.Users WITH(UPDLOCK,HOLDLOCK) WHERE id=@id', { id: session.userId });
    if (!user?.enabled || user.deletedAt || session.securityVersion !== user.securityVersion) fail(401, 'AUTHENTICATION_REQUIRED');
    if (csrf !== undefined && (!/^[A-Za-z0-9_-]{43}$/.test(csrf) ||
      !timingSafeEqual(tokenHash(csrf), tokenHash(session.csrfToken)))) fail(403, 'CSRF_INVALID');
    if (user.mustChangePassword && !allowForced) fail(403, 'PASSWORD_CHANGE_REQUIRED');
    await unit.query(`UPDATE dbo.WebSessions SET lastSeenAt=SYSUTCDATETIME(),expiresAt=DATEADD(hour,12,SYSUTCDATETIME())
      WHERE tokenHash=@hash`, { hash });
    return { user, sessionId: hash.toString('hex'), csrfToken: session.csrfToken };
  }
  async changePassword(unit: Unit, actor: Actor, current: string, next: string, web: true): Promise<WebSessionResult>;
  async changePassword(unit: Unit, actor: Actor, current: string, next: string, web?: false): Promise<SessionResult>;
  async changePassword(unit: Unit, actor: Actor, current: string, next: string, web = false): Promise<SessionResult | WebSessionResult> {
    checkPassword(next);
    if (!await argon2.verify(actor.user.passwordHash, current).catch(() => false)) fail(401, 'INVALID_CREDENTIALS');
    await this.reset(unit, actor.user.id, next, false);
    const [user] = await unit.query('SELECT * FROM dbo.Users WHERE id=@id', { id: actor.user.id });
    return web ? this.issueWeb(unit, user!) : this.issue(unit, user!);
  }
  async reset(unit: Unit, id: string, password: string, forced = true): Promise<void> {
    checkPassword(password);
    const hash = await argon2.hash(password, passwordOptions);
    await unit.query(`UPDATE dbo.Users SET passwordHash=@hash,mustChangePassword=@forced,securityVersion=securityVersion+1,
      failedAttempts=0,lockedUntil=NULL WHERE id=@id;
      UPDATE dbo.Sessions SET revokedAt=SYSUTCDATETIME() WHERE userId=@id;
      UPDATE dbo.WebSessions SET revokedAt=SYSUTCDATETIME() WHERE userId=@id;
      INSERT dbo.AuthEvents(userId,event) VALUES(@id,'PASSWORD_CHANGE')`, { hash, forced, id });
  }
}
