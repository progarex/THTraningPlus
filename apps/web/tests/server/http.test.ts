import { test } from 'node:test';
import assert from 'node:assert/strict';
import { randomBytes, randomUUID } from 'node:crypto';
import { fileURLToPath } from 'node:url';
import { SignJWT } from 'jose';
import argon2 from 'argon2';
import { createApp } from '../../src/server/app.js';
import { loadConfig } from '../../src/server/config.js';
import type { Repository, Unit, Row, Params } from '../../src/server/database.js';
import { passwordOptions, tokenHash } from '../../src/server/auth.js';
import { AppKeyCache, type KeyRecord } from '../../src/server/app-keys.js';
import { ApiError } from '../../src/server/errors.js';

const origin = 'https://app.example.test';
const signingKey = randomBytes(32), pepper = randomBytes(32);
const config = () => loadConfig({ NODE_ENV: 'test', PUBLIC_ORIGIN: origin, JWT_ACTIVE_KEY_ID: 'test',
  JWT_SIGNING_KEYS: JSON.stringify({ test: signingKey.toString('base64') }), APP_KEY_PEPPER: pepper.toString('base64') });
const fixtures = fileURLToPath(new URL('./fixtures', import.meta.url));
const userId = randomUUID(), sid = randomUUID(), clubId = randomUUID();
const secret = randomBytes(32).toString('base64url'), otherSecret = randomBytes(32).toString('base64url'),
  revokedSecret = randomBytes(32).toString('base64url');
const appHeaders = { 'x-ot-app-key': secret, 'x-ot-app-version': '1.0.0' };
const baseUser = () => ({ id: userId, username: 'member', displayName: 'Member', role: 'MEMBER', mustChangePassword: false,
  enabled: true, favouriteClubId: null, securityVersion: 1, version: Buffer.alloc(8, 1) });
class BoundaryRepository implements Repository {
  calls = 0; commits = 0; rollback = 0; statements: { sql: string; params: Params }[] = [];
  constructor(public answer: (sql: string, params: Params) => Row[] | Promise<Row[]> = () => []) {}
  async transaction<T>(work: (unit: Unit) => Promise<T>): Promise<T> {
    this.calls++;
    try {
      const result = await work({ query: async <R extends Row>(sql: string, params: Params = {}) => {
        this.statements.push({ sql, params }); return await this.answer(sql, params) as R[];
      } });
      this.commits++; return result;
    } catch (error) { this.rollback++; throw error; }
  }
  reset() { this.calls = 0; this.commits = 0; this.rollback = 0; this.statements = []; }
  async close() {}
}
async function bearer(roleHint = 'ADMIN'): Promise<string> {
  return new SignJWT({ sid, sv: 1, role: roleHint }).setProtectedHeader({ alg: 'HS256', kid: 'test' }).setSubject(userId)
    .setIssuer(origin).setAudience('opentraining-api').setIssuedAt().setExpirationTime('15m').sign(signingKey);
}
async function setup(answer: BoundaryRepository['answer'] = () => [], now = Date.now) {
  const repository = new BoundaryRepository();
  const appKeyCache = new AppKeyCache(config(), repository, now);
  const record = (value: string, status: 'ACTIVE' | 'REVOKED', slot: number | null): KeyRecord => ({
    id: randomUUID(), label: 'test', keyHash: appKeyCache.digest(value), status, activeSlot: slot,
    createdAt: new Date(now()).toISOString(), lastUsedAt: new Date(now()).toISOString(),
    revokedAt: status === 'REVOKED' ? new Date(now()).toISOString() : null,
  });
  const keys = [record(secret, 'ACTIVE', 1), record(otherSecret, 'ACTIVE', 2), record(revokedSecret, 'REVOKED', null)];
  const settings = { minAppVersion: '1.0.0', clubsEnabled: true };
  repository.answer = (sql, params) => {
    if (sql === 'SELECT * FROM dbo.AppKeys') return keys;
    if (sql.startsWith('SELECT minAppVersion,clubsEnabled')) return [settings];
    return answer(sql, params);
  };
  await appKeyCache.hydrate();
  repository.reset();
  const app = await createApp(config(), { repository, appKeyCache, publicDir: fixtures });
  return { app, repository, appKeyCache, keys, settings };
}
function namespaceAliases(transport: 'app' | 'web'): string[] {
  const segments = ['api', transport, 'v1'];
  const encode = (value: string) => [...value].map(char => `%${char.charCodeAt(0).toString(16)}`).join('');
  const aliases = new Set<string>();
  for (let segment = 0; segment < segments.length; segment++) {
    for (let index = 0; index < segments[segment]!.length; index++) {
      const changed = [...segments], value = changed[segment]!;
      changed[segment] = value.slice(0, index) + encode(value[index]!) + value.slice(index + 1);
      aliases.add(`/${changed.join('/')}`);
    }
    const changed = [...segments];
    changed[segment] = encode(changed[segment]!);
    aliases.add(`/${changed.join('/')}`);
  }
  aliases.add(`/${segments.map(encode).join('/')}`);
  aliases.add(`/api%2f${transport}/v1`);
  aliases.add(`/api/${transport}%2Fv1`);
  return [...aliases];
}
test('HTTP boundary: createApp has no hidden SQL; cold-cache lazy failures are bounded', async () => {
  const repository = new BoundaryRepository(() => { throw new ApiError(503, 'DEPENDENCY_UNAVAILABLE'); });
  const app = await createApp(config(), { repository, publicDir: fixtures });
  try {
    assert.equal(repository.calls, 0);
    for (const [index, url] of ['/api/app/v1/status', '/api/app/v1/auth/login', '/api/app/v1/unknown'].entries()) {
      const response = await app.inject({ method: 'POST', url, headers: appHeaders, payload: '{broken' });
      assert.equal(response.statusCode, index === 0 ? 503 : 401);
      assert.equal(response.json().code, index === 0 ? 'DEPENDENCY_UNAVAILABLE' : 'APP_KEY_INVALID');
    }
    for (const prefix of namespaceAliases('app')) {
      const response = await app.inject({ method: 'POST', url: `${prefix}/auth/login`, headers: appHeaders,
        payload: { username: 'member', password: 'a distinctive test password' } });
      assert.equal(response.statusCode, 400);
      assert.equal(response.json().code, 'NON_CANONICAL_API_PATH');
    }
    assert.equal((await app.inject('/api/v1/status')).statusCode, 404);
    assert.equal((await app.inject({ url: '/', headers: { accept: 'text/html' } })).statusCode, 200);
    assert.match((await app.inject('/assets/app-AbCd1234.js')).headers['cache-control']!, /immutable/);
    assert.equal(repository.calls, 1);
  } finally { await app.close(); }
});
test('HTTP boundary: invalid/revoked keys precede parsing, unknown paths, JWT and stale-cache reload', async () => {
  let now = Date.now();
  const { app, repository } = await setup(() => { throw new Error('Unexpected SQL'); }, () => now);
  now += 600001;
  try {
    for (const url of ['/api/app/v1/status', '/api/app/v1/me', '/api/app/v1/does-not-exist', '/api/app/v1/auth/login',
      '/api/app/v1/%ZZ', `/api/app/v1/clubs/${'a'.repeat(300)}`]) {
      for (const [key, expected] of [[undefined, 'APP_KEY_INVALID'], ['bad', 'APP_KEY_INVALID'],
        [randomBytes(32).toString('base64url'), 'APP_KEY_INVALID'], [revokedSecret, 'APP_KEY_REVOKED']] as const) {
        const response = await app.inject({ method: 'POST', url,
          headers: { ...(key ? { 'x-ot-app-key': key } : {}), 'content-type': 'application/json' }, payload: '{broken' });
        assert.equal(response.statusCode, 401, `${url}: ${response.body}`);
        assert.equal(response.json().code, expected);
      }
    }
    assert.equal(repository.calls, 1);
  } finally { await app.close(); }
});
test('HTTP boundary: encoded Android namespace aliases are rejected canonically before keys, versions, body or SQL', async () => {
  let now = Date.now();
  const { app, repository } = await setup(() => { throw new Error('Encoded alias must never acquire SQL'); }, () => now);
  now += 600001;
  const cases = [
    {}, { 'x-ot-app-key': 'wrong', 'x-ot-app-version': '1' },
    { 'x-ot-app-key': randomBytes(32).toString('base64url'), 'x-ot-app-version': '1' },
    { 'x-ot-app-key': revokedSecret, 'x-ot-app-version': '1' },
    { 'x-ot-app-key': secret }, { ...appHeaders, 'x-ot-app-version': '0' },
    { ...appHeaders, 'x-ot-app-version': 'malformed' }, appHeaders,
  ];
  try {
    for (const prefix of namespaceAliases('app')) {
      for (const suffix of ['/auth/login', '/auth/refresh', '/me', '/status', '/unknown', '/%ZZ', `/clubs/${'a'.repeat(300)}`]) {
        for (const headers of cases) {
          const response = await app.inject({ method: suffix === '/me' || suffix === '/status' ? 'GET' : 'POST', url: `${prefix}${suffix}`,
            headers: { ...headers, 'content-type': 'application/json' },
            payload: suffix === '/auth/login' ? { username: 'member', password: 'a distinctive test password' } :
              suffix === '/auth/refresh' ? { refreshToken: randomBytes(32).toString('base64url') } : '{broken' });
          assert.equal(response.statusCode, 400, `${prefix}${suffix}: ${response.body}`);
          assert.equal(response.json().code, 'NON_CANONICAL_API_PATH', `${prefix}${suffix}`);
          assert.equal(response.json().accessToken, undefined);
          assert.equal(response.headers['set-cookie'], undefined);
        }
      }
    }
    assert.equal(repository.calls, 0);
  } finally { await app.close(); }
});
test('HTTP boundary: canonical app namespaces still gate encoded route segments by key and version before SQL', async () => {
  const { app, repository } = await setup(() => { throw new Error('Rejected request must never acquire SQL'); });
  try {
    for (const suffix of ['/%61uth/login', '/auth/%72efresh', '/%6de', '/%73tatus', '/%75nknown', '/%ZZ']) {
      for (const [headers, code, status] of [
        [{}, 'APP_KEY_INVALID', 401],
        [{ ...appHeaders, 'x-ot-app-key': 'bad' }, 'APP_KEY_INVALID', 401],
        [{ ...appHeaders, 'x-ot-app-key': revokedSecret }, 'APP_KEY_REVOKED', 401],
        [{ 'x-ot-app-key': secret }, 'APP_UPDATE_REQUIRED', 426],
        [{ ...appHeaders, 'x-ot-app-version': '0' }, 'APP_UPDATE_REQUIRED', 426],
        [{ ...appHeaders, 'x-ot-app-version': 'bad' }, 'APP_UPDATE_REQUIRED', 426],
      ] as const) {
        const response = await app.inject({ method: 'POST', url: `/api/app/v1${suffix}`,
          headers: { ...headers, 'content-type': 'application/json' }, payload: '{broken' });
        assert.equal(response.statusCode, status, `${suffix}: ${response.body}`);
        assert.equal(response.json().code, code);
      }
    }
    assert.equal(repository.calls, 0);
  } finally { await app.close(); }
});
test('HTTP boundary: encoded web namespaces never process credentials, regardless of Origin or malformed suffix', async () => {
  const repository = new BoundaryRepository(() => { throw new Error('Encoded alias must never process credentials'); });
  const app = await createApp(config(), { repository });
  try {
    for (const prefix of namespaceAliases('web')) {
      for (const suffix of ['/auth/login', '/auth/change-password', '/admin/app-keys', '/unknown', '/%ZZ']) {
        for (const presentedOrigin of [undefined, 'null', 'https://evil.example.test', origin]) {
          const response = await app.inject({ method: 'POST', url: `${prefix}${suffix}`,
            headers: { ...(presentedOrigin ? { origin: presentedOrigin } : {}), 'content-type': 'application/json' },
            payload: suffix === '/auth/login' ? { username: 'member', password: 'a distinctive test password' } : '{broken' });
          assert.equal(response.statusCode, 400, `${prefix}${suffix}: ${response.body}`);
          assert.equal(response.json().code, 'NON_CANONICAL_API_PATH');
          assert.equal(response.headers['set-cookie'], undefined);
        }
      }
    }
    for (const suffix of ['/auth/login', '/%61uth/login']) {
      const response = await app.inject({ method: 'POST', url: `/api/web/v1${suffix}`,
        payload: { username: 'member', password: 'a distinctive test password' } });
      assert.equal(response.statusCode, 403);
      assert.equal(response.json().code, 'ORIGIN_NOT_ALLOWED');
    }
    assert.equal(repository.calls, 0);
  } finally { await app.close(); }
});
test('HTTP boundary: every declared app operation checks the key before validation or SQL', async () => {
  const { app, repository } = await setup(() => { throw new Error('Unexpected SQL'); });
  try {
    const spec = (await app.inject('/api/docs')).json() as {
      paths: Record<string, Partial<Record<'get' | 'post' | 'put' | 'delete' | 'patch', unknown>>>;
    };
    for (const [path, methods] of Object.entries(spec.paths)) {
      if (!path.startsWith('/api/app/v1/')) continue;
      for (const method of Object.keys(methods)) {
        if (!['get', 'post', 'put', 'delete', 'patch'].includes(method)) continue;
        for (const [key, code] of [[undefined, 'APP_KEY_INVALID'], [randomBytes(32).toString('base64url'), 'APP_KEY_INVALID'],
          [revokedSecret, 'APP_KEY_REVOKED']] as const) {
          const response = await app.inject({
            method: method.toUpperCase() as 'GET' | 'POST' | 'PUT' | 'DELETE' | 'PATCH',
            url: path.replace(/\{[^}]+\}/g, 'not-a-uuid'),
            headers: { ...(key ? { 'x-ot-app-key': key } : {}), 'content-type': 'application/json' }, payload: '{broken',
          });
          assert.equal(response.statusCode, 401, `${method} ${path}: ${response.body}`);
          assert.equal(response.json().code, code, `${method} ${path}`);
        }
      }
    }
    assert.equal(repository.calls, 1);
  } finally { await app.close(); }
});
test('HTTP boundary: status is SQL-free even expired, both active keys work, version gate is explicit', async () => {
  let now = Date.now();
  const { app, repository } = await setup(() => { throw new Error('Unexpected SQL'); }, () => now);
  now += 3600000;
  try {
    for (const key of [secret, otherSecret]) {
      for (const url of ['/api/app/v1/status', '/api/app/v1/%73tatus']) {
        const response = await app.inject({ url, headers: { ...appHeaders, 'x-ot-app-key': key } });
        assert.equal(response.statusCode, 200);
        assert.deepEqual(response.json().features, { clubs: true });
        assert.match(response.headers['content-security-policy']!, /script-src 'self'/);
      }
    }
    for (const version of [undefined, '0.9.99', 'not-a-version']) {
      const response = await app.inject({ url: '/api/app/v1/status',
        headers: { 'x-ot-app-key': secret, ...(version ? { 'x-ot-app-version': version } : {}) } });
      assert.equal(response.statusCode, 426);
      assert.equal(response.json().code, 'APP_UPDATE_REQUIRED');
    }
    assert.equal(repository.calls, 0);
  } finally { await app.close(); }
});
test('HTTP boundary: cold cache loads lazily; explicit refresh remains origin+CSRF+admin protected', async () => {
  const user = { ...baseUser(), role: 'MEMBER' };
  const sessionToken = randomBytes(32).toString('base64url'), csrfToken = randomBytes(32).toString('base64url');
  const repository: BoundaryRepository = new BoundaryRepository((sql): Row[] => {
    if (sql.includes('FROM dbo.WebSessions WITH')) return [{ userId, securityVersion: 1, csrfToken }];
    if (sql.includes('FROM dbo.Users')) return [user];
    if (sql === 'SELECT * FROM dbo.AppKeys') return [{
      id: randomUUID(), label: 'cold-start-test', keyHash: cache.digest(secret), status: 'ACTIVE', activeSlot: 1,
      createdAt: new Date().toISOString(), revokedAt: null, lastUsedAt: null,
    }];
    if (sql.startsWith('SELECT minAppVersion,clubsEnabled')) return [{ minAppVersion: '1', clubsEnabled: true }];
    return [];
  });
  const cache: AppKeyCache = new AppKeyCache(config(), repository);
  const app = await createApp(config(), { repository, appKeyCache: cache });
  const url = '/api/web/v1/admin/app-keys/refresh';
  const headers = { origin, cookie: `__Secure-otplus-session=${sessionToken}`, 'x-csrf-token': csrfToken };
  try {
    assert.equal(cache.ready, false);
    assert.equal((await app.inject({ url: '/api/app/v1/status', headers: appHeaders })).statusCode, 200);
    assert.equal(repository.calls, 1);
    for (const role of ['MEMBER', 'CLUB_OWNER']) {
      user.role = role;
      assert.equal((await app.inject({ method: 'POST', url, headers, payload: {} })).statusCode, 403);
      assert.equal(cache.ready, true);
    }
    user.role = 'ADMIN';
    assert.equal((await app.inject({ method: 'POST', url, headers: { ...headers, origin: 'null' }, payload: {} })).statusCode, 403);
    assert.equal((await app.inject({ method: 'POST', url, headers: { origin, cookie: headers.cookie }, payload: {} })).statusCode, 403);
    assert.equal((await app.inject({ method: 'POST', url, headers, payload: { unexpected: true } })).statusCode, 400);
    assert.equal(cache.ready, true);
    const response = await app.inject({ method: 'POST', url, headers, payload: {} });
    assert.equal(response.statusCode, 204, response.body);
    assert.equal(cache.ready, true);
    repository.reset();
    assert.equal((await app.inject({ url: '/api/app/v1/status', headers: appHeaders })).statusCode, 200);
    assert.equal(repository.calls, 0);
  } finally { await app.close(); }
});
test('HTTP boundary: valid nonstatus requests refresh stale cache and do not accept failed refresh', async () => {
  let now = Date.now();
  const { app, repository, keys } = await setup(() => [], () => now);
  now += 600001;
  // Changing the fake database must not mutate the previously hydrated snapshot.
  keys[0]!.status = 'REVOKED';
  repository.answer = sql => sql === 'SELECT * FROM dbo.AppKeys' ? keys.map(key => ({ ...key })) :
    sql.startsWith('SELECT minAppVersion,clubsEnabled') ? [{ minAppVersion: '1', clubsEnabled: true }] : [];
  try {
    const response = await app.inject({ url: '/api/app/v1/me', headers: appHeaders });
    assert.equal(response.statusCode, 401);
    assert.equal(response.json().code, 'APP_KEY_REVOKED');
    assert.equal(repository.calls, 1);
    now += 600001;
    repository.answer = () => { throw new ApiError(503, 'DEPENDENCY_UNAVAILABLE'); };
    const unavailable = await app.inject({ url: '/api/app/v1/me', headers: { ...appHeaders, 'x-ot-app-key': otherSecret } });
    assert.equal(unavailable.statusCode, 503);
    assert.equal(unavailable.json().code, 'DEPENDENCY_UNAVAILABLE');
  } finally { await app.close(); }
});
test('HTTP boundary: admin mutations publish only after commit; rotation, last-use, status settings and explicit warm-up', async () => {
  const admin = { ...baseUser(), role: 'ADMIN' };
  const sessionToken = randomBytes(32).toString('base64url'), csrfToken = randomBytes(32).toString('base64url');
  let pendingKey: KeyRecord | undefined;
  let context: Awaited<ReturnType<typeof setup>>;
  let failCommit = false;
  context = await setup((sql, params) => {
    if (sql.includes('FROM dbo.WebSessions WITH')) return [{
      userId, securityVersion: 1, csrfToken,
    }];
    if (sql.includes('FROM dbo.Users')) return [admin];
    if (sql.includes('WHERE keyHash=@hash')) return context.keys.filter(key => key.keyHash.equals(params.hash as Buffer));
    if (sql.includes("FROM dbo.AppKeys WITH")) return context.keys.filter(key => key.status === 'ACTIVE');
    if (sql.startsWith('INSERT dbo.AppKeys')) {
      pendingKey = { id: String(params.id), label: String(params.label), status: 'ACTIVE', keyHash: params.hash as Buffer,
        activeSlot: Number(params.slot), createdAt: new Date().toISOString(), revokedAt: null, lastUsedAt: null };
    }
    if (sql.startsWith("UPDATE dbo.AppKeys SET status='REVOKED'")) {
      const record = context.keys.find(item => item.id === params.id);
      if (record) { record.status = 'REVOKED'; record.revokedAt = new Date().toISOString(); record.activeSlot = null; }
    }
    if (sql.startsWith('SELECT * FROM dbo.AppKeys WHERE')) {
      const record = pendingKey?.id === params.id ? pendingKey : context.keys.find(item => item.id === params.id);
      return record ? [record] : [];
    }
    return [];
  });
  const { app, repository } = context;
  const transaction = repository.transaction.bind(repository);
  repository.transaction = async <T>(work: (unit: Unit) => Promise<T>): Promise<T> => {
    if (!failCommit) return transaction(work);
    return transaction(async unit => {
      await work(unit);
      throw new ApiError(503, 'DEPENDENCY_UNAVAILABLE');
    });
  };
  const headers = { cookie: `__Secure-otplus-session=${sessionToken}`, origin, 'x-csrf-token': csrfToken };
  try {
    const full = await app.inject({ method: 'POST', url: '/api/web/v1/admin/app-keys', headers,
      payload: { label: 'third', key: randomBytes(32).toString('base64url') } });
    assert.equal(full.statusCode, 409);
    assert.equal(full.json().code, 'APP_KEY_LIMIT_REACHED');
    const revoked = await app.inject({ method: 'POST', url: `/api/web/v1/admin/app-keys/${context.keys[0]!.id}/revoke`,
      headers, payload: {} });
    assert.equal(revoked.statusCode, 200, revoked.body);
    repository.reset();
    assert.equal((await app.inject({ url: '/api/app/v1/status', headers: appHeaders })).json().code, 'APP_KEY_REVOKED');
    assert.equal(repository.calls, 0);
    const buildKey = randomBytes(32).toString('base64url');
    const created = await app.inject({ method: 'POST', url: '/api/web/v1/admin/app-keys', headers, payload: { label: 'replacement', key: buildKey } });
    assert.equal(created.statusCode, 201, created.body);
    assert.deepEqual(Object.keys(created.json()).sort(), ['createdAt', 'id', 'label', 'lastUsedAt', 'revokedAt', 'status']);
    assert.ok((pendingKey!.keyHash).equals(context.appKeyCache.digest(buildKey)));
    assert.equal(JSON.stringify(repository.statements).includes(buildKey), false);
    repository.reset();
    const replacementHeaders = { ...appHeaders, 'x-ot-app-key': buildKey };
    assert.equal((await app.inject({ url: '/api/app/v1/status', headers: replacementHeaders })).statusCode, 200);
    assert.equal(repository.calls, 0);
    assert.equal((await app.inject({ url: '/api/app/v1/unknown', headers: replacementHeaders })).statusCode, 404);
    assert.ok(repository.statements.some(({ sql }) => sql.startsWith('UPDATE dbo.AppKeys SET lastUsedAt')));
    const settings = { minAppVersion: '2.0.0', features: { clubs: false } };
    const update = await app.inject({ method: 'PUT', url: '/api/web/v1/admin/status-settings', headers, payload: settings });
    assert.equal(update.statusCode, 200, update.body);
    assert.equal((await app.inject({ url: '/api/app/v1/status', headers: replacementHeaders })).statusCode, 426);
    assert.deepEqual((await app.inject({ url: '/api/app/v1/status',
      headers: { ...replacementHeaders, 'x-ot-app-version': '2.0.0' } })).json().features, { clubs: false });
    failCommit = true;
    const failed = await app.inject({ method: 'PUT', url: '/api/web/v1/admin/status-settings', headers,
      payload: { minAppVersion: '0', features: { clubs: true } } });
    assert.equal(failed.statusCode, 503);
    assert.equal((await app.inject({ url: '/api/app/v1/status', headers: replacementHeaders })).statusCode, 426);
    failCommit = false;
    const refresh = await app.inject({ method: 'POST', url: '/api/web/v1/admin/app-keys/refresh', headers, payload: {} });
    assert.equal(refresh.statusCode, 204, refresh.body);
    assert.ok(repository.statements.some(({ sql }) => sql === 'SELECT * FROM dbo.AppKeys'));
  } finally { await app.close(); }
});
test('HTTP unavailable real repository: web login reports SQL not configured, never fake data', async () => {
  const app = await createApp(config());
  try {
    const response = await app.inject({ method: 'POST', url: '/api/web/v1/auth/login', headers: { origin },
      payload: { username: 'alice', password: 'not-a-real-password' } });
    assert.equal(response.statusCode, 503);
    assert.equal(response.json().code, 'DATABASE_NOT_CONFIGURED');
  } finally { await app.close(); }
});
test('HTTP boundary: exact web Origin checked before credentials; no registration/refresh or bearer web access', async () => {
  const { app, repository } = await setup();
  try {
    for (const badOrigin of [undefined, 'null', 'https://evil.example.test', `${origin}/`]) {
      const response = await app.inject({ method: 'POST', url: '/api/web/v1/auth/login',
        headers: badOrigin ? { origin: badOrigin } : {}, payload: { username: 'member', password: 'secret-test-phrase' } });
      assert.equal(response.statusCode, 403);
      assert.equal(response.json().code, 'ORIGIN_NOT_ALLOWED');
    }
    for (const path of ['/auth/register', '/auth/refresh']) {
      assert.equal((await app.inject({ method: 'POST', url: `/api/web/v1${path}`, headers: { origin }, payload: {} })).statusCode, 404);
    }
    const web = await app.inject({ url: '/api/web/v1/me', headers: { ...appHeaders, authorization: `Bearer ${await bearer()}` } });
    assert.equal(web.statusCode, 401);
    assert.equal(web.json().code, 'AUTHENTICATION_REQUIRED');
    assert.equal(repository.calls, 0);
  } finally { await app.close(); }
});
test('HTTP boundary: app authorization uses current SQL role/securityVersion, forced self allowed but business denied', async () => {
  const user = baseUser();
  const { app } = await setup(sql => {
    if (sql.includes('FROM dbo.Users')) return [user];
    if (sql.includes('FROM dbo.Sessions WITH')) return [{ id: sid, userId, securityVersion: 1 }];
    return [];
  });
  const headers = { ...appHeaders, authorization: `Bearer ${await bearer()}` };
  try {
    assert.equal((await app.inject({ url: '/api/app/v1/admin/owners', headers })).statusCode, 404);
    user.mustChangePassword = true;
    assert.equal((await app.inject({ url: '/api/app/v1/me', headers })).statusCode, 200);
    assert.equal((await app.inject({ url: '/api/app/v1/clubs', headers })).json().code, 'PASSWORD_CHANGE_REQUIRED');
    user.mustChangePassword = false; user.enabled = false;
    assert.equal((await app.inject({ url: '/api/app/v1/me', headers })).statusCode, 401);
    user.enabled = true; user.securityVersion = 2;
    assert.equal((await app.inject({ url: '/api/app/v1/me', headers })).statusCode, 401);
  } finally { await app.close(); }
});
test('HTTP boundary: web opaque hashed sessions, CSRF, member restriction, SQL idle expiry and logout', async () => {
  const user = { ...baseUser(), passwordHash: await argon2.hash('a safe test password 729', passwordOptions) };
  let session: Row | undefined;
  const { app, repository } = await setup((sql, params) => {
    if (sql.startsWith('INSERT dbo.WebSessions')) {
      session = { tokenHash: params.hash, userId, securityVersion: params.sv, csrfToken: params.csrf,
        expiresAt: new Date(Date.now() + 43200000), revokedAt: null };
    }
    if (sql.includes('FROM dbo.WebSessions WITH')) return session && !session.revokedAt &&
      session.expiresAt > new Date() && (params.hash as Buffer).equals(session.tokenHash) ? [session] : [];
    if (sql.startsWith('UPDATE dbo.WebSessions SET revokedAt') && session) session.revokedAt = new Date();
    if (sql.includes('FROM dbo.Users')) return [user];
    return [];
  });
  try {
    const response = await app.inject({ method: 'POST', url: '/api/web/v1/auth/login', headers: { origin },
      payload: { username: 'member', password: 'a safe test password 729' } });
    assert.equal(response.statusCode, 200, response.body);
    assert.deepEqual(Object.keys(response.json()).sort(), ['csrfToken', 'user']);
    assert.equal(response.json().user.role, 'MEMBER');
    const cookie = String(response.headers['set-cookie']).split(';')[0]!;
    for (const expected of ['__Secure-otplus-session=', 'HttpOnly', 'Secure', 'SameSite=Strict', 'Path=/api/web/v1', 'Max-Age=43200'])
      assert.ok(String(response.headers['set-cookie']).includes(expected), expected);
    const rawToken = cookie.split('=')[1]!;
    assert.ok((session!.tokenHash as Buffer).equals(tokenHash(rawToken)));
    assert.ok(!JSON.stringify(repository.statements).includes(rawToken));
    const self = await app.inject({ url: '/api/web/v1/me', headers: { cookie } });
    assert.equal(self.statusCode, 200, self.body);
    assert.equal(self.json().csrfToken, response.json().csrfToken);
    assert.equal((await app.inject({ url: '/api/web/v1/owner/clubs', headers: { cookie } })).statusCode, 403);
    for (const csrf of [undefined, 'wrong-token', randomBytes(32).toString('base64url')]) {
      const failed = await app.inject({ method: 'POST', url: '/api/web/v1/auth/logout', headers: {
        cookie, origin, ...(csrf ? { 'x-csrf-token': csrf } : {}) }, payload: {} });
      assert.equal(failed.statusCode, 403);
      assert.equal(failed.json().code, 'CSRF_INVALID');
    }
    session!.expiresAt = new Date(Date.now() - 1);
    assert.equal((await app.inject({ url: '/api/web/v1/me', headers: { cookie } })).statusCode, 401);
    session!.expiresAt = new Date(Date.now() + 43200000);
    const logout = await app.inject({ method: 'POST', url: '/api/web/v1/auth/logout',
      headers: { cookie, origin, 'x-csrf-token': response.json().csrfToken }, payload: {} });
    assert.equal(logout.statusCode, 204, logout.body);
    assert.match(String(logout.headers['set-cookie']), /Max-Age=0/);
    assert.equal((await app.inject({ url: '/api/web/v1/me', headers: { cookie } })).statusCode, 401);
  } finally { await app.close(); }
});
test('HTTP boundary: Android refresh replay commits revocation without access JWT; logout needs only app key/refresh', async () => {
  const user = baseUser();
  const { app, repository } = await setup(sql => {
    if (sql.includes('JOIN dbo.Sessions')) return [{ sessionId: sid, userId }];
    if (sql.includes('FROM dbo.Users')) return [user];
    if (sql.includes('FROM dbo.Sessions WITH')) return [{ id: sid, securityVersion: 1, valid: true }];
    if (sql.includes('FROM dbo.RefreshTokens WITH')) return [{ usedAt: new Date(), valid: true }];
    return [];
  });
  try {
    const payload = { refreshToken: randomBytes(32).toString('base64url') };
    const result = await app.inject({ method: 'POST', url: '/api/app/v1/auth/refresh', headers: appHeaders, payload });
    assert.equal(result.statusCode, 401);
    assert.equal(result.json().code, 'INVALID_CREDENTIALS');
    assert.ok(repository.statements.some(({ sql }) => sql.includes('SET revokedAt')));
    assert.equal(repository.commits, 1);
    assert.equal(repository.rollback, 0);
    assert.equal((await app.inject({ method: 'POST', url: '/api/app/v1/auth/logout', headers: appHeaders, payload })).statusCode, 204);
  } finally { await app.close(); }
});
test('HTTP boundary: unknown/bad/locked logins remain generic; lockout and successful password changes are audited', async () => {
    const user = { ...baseUser(), failedAttempts: 9, passwordHash: await argon2.hash('old distinctive phrase 729', passwordOptions) };
    const sessionToken = randomBytes(32).toString('base64url'), csrfToken = randomBytes(32).toString('base64url');
    let found = true, locked = false;
    const { app, repository } = await setup(sql => {
      if (sql.includes('FROM dbo.WebSessions WITH')) return [{ userId, securityVersion: user.securityVersion, csrfToken }];
      if (sql.includes('FROM dbo.Users')) return found ? [{ ...user, locked }] : [];
      return [];
    });
    try {
      const login = () => app.inject({ method: 'POST', url: '/api/web/v1/auth/login', headers: { origin },
        payload: { username: 'member', password: 'incorrect distinctive phrase' } });
      const bad = await login();
      assert.equal(bad.statusCode, 401);
      assert.equal(bad.json().code, 'INVALID_CREDENTIALS');
      assert.ok(repository.statements.some(({ sql }) => sql.includes("'LOCKOUT'")));
      found = false;
      assert.equal((await login()).json().code, 'INVALID_CREDENTIALS');
      found = true; locked = true;
      assert.equal((await login()).json().code, 'INVALID_CREDENTIALS');
      locked = false;
      user.mustChangePassword = true;
      const headers = { origin, cookie: `__Secure-otplus-session=${sessionToken}`, 'x-csrf-token': csrfToken };
      const changed = await app.inject({ method: 'POST', url: '/api/web/v1/auth/change-password', headers,
        payload: { currentPassword: 'old distinctive phrase 729', newPassword: 'new distinctive phrase 284' } });
      assert.equal(changed.statusCode, 200, changed.body);
      assert.deepEqual(Object.keys(changed.json()).sort(), ['csrfToken', 'user']);
      assert.notEqual(String(changed.headers['set-cookie']).split(';')[0], headers.cookie);
      assert.ok(repository.statements.some(({ sql }) => sql.includes("'PASSWORD_CHANGE'")));
      assert.ok(repository.statements.some(({ sql }) => sql.includes('UPDATE dbo.WebSessions SET revokedAt')));
      assert.ok(repository.statements.some(({ sql }) => sql.includes('securityVersion=securityVersion+1')));
    } finally { await app.close(); }
});
test('HTTP: generated Zod OpenAPI is split, protected and has no old API', async () => {
  const { app } = await setup();
  try {
    const response = await app.inject('/api/docs');
    assert.equal(response.statusCode, 200);
    const spec = response.json();
    for (const path of ['/api/app/v1/status', '/api/app/v1/auth/refresh', '/api/web/v1/owner/clubs/{id}/members/{userId}/reset-password',
      '/api/web/v1/admin/clubs/{id}/owners', '/api/app/v1/me/wods/today', '/api/web/v1/admin/app-keys',
      '/api/web/v1/admin/status-settings', '/api/web/v1/library/workouts']) assert.ok(spec.paths[path], path);
    assert.equal(Object.keys(spec.paths).some(path => path.startsWith('/api/v1/')), false);
    assert.equal(spec.paths['/api/app/v1/auth/register'].post.requestBody.content['application/json'].schema.additionalProperties, false);
    assert.deepEqual(spec.paths['/api/app/v1/auth/refresh'].post.security, [{ appKey: [] }]);
    assert.deepEqual(spec.paths['/api/web/v1/auth/logout'].post.security, [{ webSession: [], csrfToken: [] }]);
    assert.ok(Object.keys(spec.paths).length >= 40);
  } finally { await app.close(); }
});

test('HTTP privacy: app and web export are private downloads; confirmed erasure revokes every credential', async () => {
  let deleted = false;
  const user = baseUser();
  const csrfToken = randomBytes(32).toString('base64url');
  const { app, repository } = await setup((sql, params) => {
    if (sql.includes('FROM dbo.Users WITH')) return deleted ? [] : [user];
    if (sql.includes('FROM dbo.Sessions WITH')) return [{ id: sid, securityVersion: 1 }];
    if (sql.includes('FROM dbo.WebSessions WITH')) return deleted ? [] : [{ userId, securityVersion: 1, csrfToken }];
    if (sql.includes('SELECT createdAt,lastLoginAt')) return [{ createdAt: new Date('2026-01-01'), lastLoginAt: null, hasApprovedMembership: false }];
    if (sql.includes('DELETE dbo.Users')) { assert.equal(params.uid, userId); deleted = true; }
    return [];
  });
  const bearerHeaders = { ...appHeaders, authorization: `Bearer ${await bearer()}` };
  const webHeaders = { origin, cookie: `__Secure-otplus-session=${secret}`, 'x-csrf-token': csrfToken };
  try {
    for (const [transport, headers] of [['app', bearerHeaders], ['web', webHeaders]] as const) {
      const exported = await app.inject({ url: `/api/${transport}/v1/me/export`, headers });
      assert.equal(exported.statusCode, 200, exported.body);
      assert.match(exported.headers['content-disposition']!, /attachment/);
      assert.match(exported.headers['cache-control']!, /no-store/);
      assert.equal(exported.json().user.id, userId);
      for (const field of ['sessions', 'webSessions', 'refreshTokens', 'auditEvents', 'memberships', 'ownedClubs']) assert.ok(Array.isArray(exported.json()[field]));
      assert.doesNotMatch(exported.body, /passwordHash|tokenHash|csrfToken/);
      const url = `/api/${transport}/v1/me`;
      assert.equal((await app.inject({ method: 'DELETE', url, headers, payload: { confirmation: 'no' } })).statusCode, 400);
      assert.equal((await app.inject({ method: 'DELETE', url, headers, payload: { confirmation: 'DELETE' } })).statusCode, 428);
      assert.equal((await app.inject({ method: 'DELETE', url, headers: { ...headers, 'if-match': '"outdated"' }, payload: { confirmation: 'DELETE' } })).statusCode, 412);
    }
    const removed = await app.inject({ method: 'DELETE', url: '/api/web/v1/me', headers: { ...webHeaders, 'if-match': `"${user.version.toString('base64')}"` }, payload: { confirmation: 'DELETE' } });
    assert.equal(removed.statusCode, 204, removed.body);
    assert.match(String(removed.headers['set-cookie']), /Max-Age=0|Expires=Thu, 01 Jan 1970/);
    const deletion = repository.statements.find(item => item.sql.includes('DELETE dbo.Users'))!;
    for (const table of ['RefreshTokens', 'Sessions', 'WebSessions', 'Memberships', 'ClubOwners']) assert.ok(deletion.sql.includes(`DELETE dbo.${table}`));
    assert.match(deletion.sql, /UPDATE dbo.AuthEvents SET userId=NULL/);
    assert.equal((await app.inject({ url: '/api/app/v1/me/export', headers: bearerHeaders })).statusCode, 401);
    assert.equal((await app.inject({ url: '/api/web/v1/me', headers: webHeaders })).statusCode, 401);
  } finally { await app.close(); }
});

test('HTTP library: metadata is available to members on both transports and import/approval requires admin', async () => {
  const user = baseUser(), csrfToken = randomBytes(32).toString('base64url');
  const metadata = { version: 'test', workoutCount: 3, movementCount: 5, sourceHash: 'a'.repeat(64), updatedAt: new Date().toISOString() };
  const { app } = await setup(sql => {
    if (sql.includes('FROM dbo.Users WITH')) return [user];
    if (sql.includes('FROM dbo.Sessions WITH')) return [{ id: sid, securityVersion: 1 }];
    if (sql.includes('FROM dbo.WebSessions WITH')) return [{ userId, securityVersion: 1, csrfToken }];
    if (sql.includes('FROM dbo.LibraryMetadata WHERE')) return [metadata];
    return [];
  });
  const webHeaders = { origin, cookie: `__Secure-otplus-session=${secret}`, 'x-csrf-token': csrfToken };
  try {
    assert.deepEqual((await app.inject({ url: '/api/app/v1/library/metadata', headers: { ...appHeaders, authorization: `Bearer ${await bearer()}` } })).json(), metadata);
    assert.deepEqual((await app.inject({ url: '/api/web/v1/library/metadata', headers: webHeaders })).json(), metadata);
    for (const path of ['/admin/library/import', '/admin/wods/approve']) {
      const payload = path.endsWith('approve') ? { items: [{ id: randomUUID(), version: 'some' }] } : {};
      assert.equal((await app.inject({ method: 'POST', url: `/api/web/v1${path}`, headers: webHeaders, payload })).statusCode, 403);
    }
    user.role = 'ADMIN';
    const imported = await app.inject({ method: 'POST', url: '/api/web/v1/admin/library/import', headers: webHeaders, payload: {} });
    assert.equal(imported.statusCode, 200, imported.body);
    assert.deepEqual(imported.json(), metadata);
  } finally { await app.close(); }
});

test('HTTP moderation: bulk approval publishes selected drafts atomically with version checks', async () => {
  const { canonicalLibrary } = await import('../../src/server/workouts.js');
  const csrfToken = randomBytes(32).toString('base64url'), id = randomUUID();
  const draft = { id, clubId, date: '2026-10-23', title: 'Draft', track: 'General', sortOrder: 0,
    workout: JSON.stringify(canonicalLibrary.workouts[0]), notes: '', status: 'DRAFT', publishAt: null, version: Buffer.alloc(8, 1) };
  const { app, repository } = await setup(sql => {
    if (sql.includes('FROM dbo.Users WITH')) return [{ ...baseUser(), role: 'ADMIN' }];
    if (sql.includes('FROM dbo.WebSessions WITH')) return [{ userId, securityVersion: 1, csrfToken }];
    if (sql.includes('FROM dbo.Wods')) return [draft];
    return [];
  });
  const headers = { origin, cookie: `__Secure-otplus-session=${secret}`, 'x-csrf-token': csrfToken };
  const items = [{ id, version: draft.version.toString('base64') }];
  try {
    assert.equal((await app.inject({ url: '/api/web/v1/admin/wods/pending', headers })).json().items[0].id, id);
    const response = await app.inject({ method: 'POST', url: '/api/web/v1/admin/wods/approve', headers, payload: { items } });
    assert.equal(response.statusCode, 200, response.body); assert.deepEqual(response.json(), { approved: 1 });
    assert.ok(repository.statements.some(item => item.sql.includes("SET status='PUBLISHED'")));
    const rollbacks = repository.rollback;
    assert.equal((await app.inject({ method: 'POST', url: '/api/web/v1/admin/wods/approve', headers,
      payload: { items: [...items, { id: randomUUID(), version: 'stale' }] } })).statusCode, 412);
    assert.equal(repository.rollback, rollbacks + 1);
    draft.status = 'PUBLISHED';
    assert.equal((await app.inject({ method: 'POST', url: '/api/web/v1/admin/wods/approve', headers, payload: { items } })).statusCode, 409);
  } finally { await app.close(); }
});

test('HTTP privacy: confirmed app deletion uses bearer ownership and immediately invalidates that bearer', async () => {
  let removed = false;
  const user = baseUser();
  const { app } = await setup(sql => {
    if (sql.includes('FROM dbo.Users WITH')) return removed ? [] : [user];
    if (sql.includes('FROM dbo.Sessions WITH')) return [{ id: sid, securityVersion: 1 }];
    if (sql.includes('DELETE dbo.Users')) removed = true;
    return [];
  });
  const headers = { ...appHeaders, authorization: `Bearer ${await bearer()}`, 'if-match': `"${user.version.toString('base64')}"` };
  try {
    assert.equal((await app.inject({ method: 'DELETE', url: '/api/app/v1/me', headers, payload: { confirmation: 'DELETE', userId: randomUUID() } })).statusCode, 400);
    const result = await app.inject({ method: 'DELETE', url: '/api/app/v1/me', headers, payload: { confirmation: 'DELETE' } });
    assert.equal(result.statusCode, 204, result.body);
    assert.equal((await app.inject({ url: '/api/app/v1/me', headers })).statusCode, 401);
  } finally { await app.close(); }
});
