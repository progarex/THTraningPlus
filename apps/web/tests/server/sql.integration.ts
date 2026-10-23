import { test } from 'node:test';
import assert from 'node:assert/strict';
import sql from 'mssql';
import argon2 from 'argon2';
import sharp from 'sharp';
import { randomBytes, randomUUID } from 'node:crypto';
import type { FastifyInstance } from 'fastify';
import { createApp } from '../../src/server/app.js';
import { AppKeyCache } from '../../src/server/app-keys.js';
import { Authentication, passwordOptions, tokenHash } from '../../src/server/auth.js';
import { loadConfig } from '../../src/server/config.js';
import { SqlRepository, type Repository, type Unit } from '../../src/server/database.js';
import { migrate } from '../../src/server/migrations.js';
import { canonicalLibrary } from '../../src/server/workouts.js';
import { exportAccount, eraseAccount, purgeRetention } from '../../src/server/privacy.js';
import { importLibrary } from '../../src/server/library.js';
import { rowVersion } from '../../src/server/services.js';

// This lane requires an isolated real SQL Server; no skip or in-memory substitute.
test('real SQL: fresh baseline migrations, app-key cache, cookie CSRF/expiry, revocation and refresh replay', { timeout: 120000 }, async () => {
  for (const name of ['SQL_TEST_SERVER', 'SQL_TEST_DATABASE', 'SQL_TEST_USER', 'SQL_TEST_PASSWORD']) {
    assert.ok(process.env[name], `Required real-SQL prerequisite missing: ${name}`);
  }
  const database = process.env.SQL_TEST_DATABASE!;
  assert.match(database, /^opentrainingplus_test_[A-Za-z0-9_]+$/,
    'Use a new disposable database named opentrainingplus_test_<unique suffix>');
  const config = loadConfig({
    NODE_ENV: 'test', PUBLIC_ORIGIN: 'https://sql.example.test',
    SQL_SERVER: process.env.SQL_TEST_SERVER, SQL_DATABASE: database, SQL_PORT: process.env.SQL_TEST_PORT ?? '1433',
    SQL_AUTHENTICATION: 'password', SQL_USER: process.env.SQL_TEST_USER, SQL_PASSWORD: process.env.SQL_TEST_PASSWORD,
    SQL_ENCRYPT: process.env.SQL_TEST_ENCRYPT ?? 'false',
    SQL_TRUST_SERVER_CERTIFICATE: process.env.SQL_TEST_TRUST_SERVER_CERTIFICATE ?? 'true',
    JWT_ACTIVE_KEY_ID: 'test', JWT_SIGNING_KEYS: JSON.stringify({ test: randomBytes(32).toString('base64') }),
    APP_KEY_PEPPER: randomBytes(32).toString('base64'),
  });
  const master = await new sql.ConnectionPool({
    server: config.sql!.server, port: config.sql!.port, database: 'master',
    user: config.sql!.user!, password: config.sql!.password!,
    options: { encrypt: config.sql!.encrypt, trustServerCertificate: config.sql!.trustServerCertificate },
  }).connect();
  const sqlRepository = new SqlRepository(config);
  let created = false, app: FastifyInstance | undefined, calls = 0;
  const repository: Repository = {
    transaction: async <T>(work: (unit: Unit) => Promise<T>): Promise<T> => {
      calls++;
      return sqlRepository.transaction(work);
    },
    close: () => sqlRepository.close(),
  };
  try {
    const existing = await master.request().input('name', sql.NVarChar(128), database).query('SELECT DB_ID(@name) AS id');
    assert.equal(existing.recordset[0].id, null, 'Refusing to modify an existing test database');
    await master.request().query(`CREATE DATABASE [${database}]`);
    created = true;
    await migrate(repository);
    await migrate(repository);
    const adminId = randomUUID(), password = `test-${randomBytes(24).toString('base64url')}`;
    const clubId = randomUUID(), wodId = randomUUID(), secondWodId = randomUUID();
    const hash = await argon2.hash(password, passwordOptions);
    await repository.transaction(async unit => {
      await unit.query(`INSERT dbo.Users(id,username,displayName,role,passwordHash)
        VALUES(@id,'test.admin','SQL admin','ADMIN',@hash)`, { id: adminId, hash });
      await unit.query(`INSERT dbo.Clubs(id,name,city,timeZone,isListed) VALUES(@id,'SQL club','Test city','UTC',1)`, { id: clubId });
      for (const [id, date] of [[wodId, '2026-10-20'], [secondWodId, '2026-10-26']]) {
        await unit.query(`INSERT dbo.Wods(id,clubId,date,title,track,sortOrder,workout,status)
          VALUES(@id,@clubId,@date,'SQL source','Fitness',0,@workout,'PUBLISHED')`,
        { id, clubId, date, workout: JSON.stringify(canonicalLibrary.workouts[0]) });
      }
    });
    const cache = new AppKeyCache(config, repository);
    calls = 0;
    app = await createApp(config, { repository, appKeyCache: cache });
    assert.equal(calls, 0);
    assert.equal((await app.inject('/api/app/v1/status')).statusCode, 401);
    assert.equal(calls, 0);
    const login = await app.inject({ method: 'POST', url: '/api/web/v1/auth/login',
      headers: { origin: config.publicOrigin! }, payload: { username: 'test.admin', password } });
    assert.equal(login.statusCode, 200, login.body);
    assert.equal(login.json().accessToken, undefined);
    const cookie = String(login.headers['set-cookie']).split(';')[0]!;
    const headers = { origin: config.publicOrigin!, cookie, 'x-csrf-token': login.json().csrfToken as string };
    for (const query of ['', ' ', '  SQL  ']) {
      const directory = await app.inject({ url: `/api/web/v1/admin/clubs?query=${encodeURIComponent(query)}`, headers });
      assert.equal(directory.statusCode, 200, directory.body);
      assert.equal(directory.json().items.length, 1, 'blank searches must show the default directory');
    }
    const ownerId = randomUUID();
    await repository.transaction(unit => unit.query(`INSERT dbo.Users(id,username,displayName,role,passwordHash)
      VALUES(@id,'test.owner','SQL owner','CLUB_OWNER',@hash)`, { id: ownerId, hash }));
    for (const query of ['', ' ', ' SQL ']) {
      const owners = await app.inject({ url: `/api/web/v1/admin/owners?query=${encodeURIComponent(query)}`, headers });
      assert.equal(owners.statusCode, 200, owners.body);
      assert.equal(owners.json().items.length, 1);
    }
    const missingLogo = await app.inject({ url: `/api/web/v1/clubs/${clubId}/logo`, headers });
    assert.equal(missingLogo.statusCode, 404);
    assert.notEqual(missingLogo.json().code, 'APP_KEY_INVALID');
    const logo = await sharp({ create: { width: 32, height: 32, channels: 4, background: '#336699' } }).webp().toBuffer();
    const [club] = await repository.transaction(unit => unit.query('SELECT * FROM dbo.Clubs WHERE id=@id', { id: clubId }));
    const upload = await app.inject({ method: 'PUT', url: `/api/web/v1/owner/clubs/${clubId}/logo`, headers: {
      ...headers, 'if-match': `"${rowVersion(club!)}"`,
    }, payload: { webpBase64: logo.toString('base64') } });
    assert.equal(upload.statusCode, 200, upload.body);
    assert.equal(upload.json().hasLogo, true);
    const downloaded = await app.inject({ url: `/api/web/v1/clubs/${clubId}/logo`, headers });
    assert.equal(downloaded.statusCode, 200, downloaded.body);
    assert.equal(downloaded.headers['content-type'], 'image/webp');
    assert.deepEqual(downloaded.rawPayload, logo);
    const originals = await repository.transaction(unit => unit.query('SELECT * FROM dbo.Wods WHERE clubId=@id ORDER BY date', { id: clubId }));
    const duplicated = await app.inject({ method: 'POST', url: `/api/web/v1/owner/wods/${wodId}/duplicate`,
      headers: { ...headers, 'if-match': `"${rowVersion(originals[0]!)}"` }, payload: { date: '2026-11-01' } });
    assert.equal(duplicated.statusCode, 201, duplicated.body);
    assert.equal(duplicated.json().status, 'DRAFT');
    assert.notEqual(duplicated.json().id, wodId);
    const week = { sourceFrom: '2026-10-20', targetFrom: '2026-11-03',
      sourceVersions: originals.map(row => ({ id: row.id as string, version: rowVersion(row) })) };
    const copied = await app.inject({ method: 'POST', url: `/api/web/v1/owner/clubs/${clubId}/wods/copy-week`, headers, payload: week });
    assert.equal(copied.statusCode, 200, copied.body);
    assert.deepEqual(copied.json().items.map((item: { date: string }) => item.date), ['2026-11-03', '2026-11-09']);
    await repository.transaction(async unit => { await unit.query('UPDATE dbo.Wods SET title=@title WHERE id=@id', { title: 'Changed source', id: wodId }); });
    const staleWeek = await app.inject({ method: 'POST', url: `/api/web/v1/owner/clubs/${clubId}/wods/copy-week`, headers, payload: week });
    assert.equal(staleWeek.statusCode, 412, staleWeek.body);
    const [stored] = await repository.transaction(unit => unit.query('SELECT * FROM dbo.WebSessions WHERE userId=@id', { id: adminId }));
    assert.ok((stored!.tokenHash as Buffer).equals(tokenHash(cookie.split('=')[1]!)));
    const create = async (label: string) => app!.inject({ method: 'POST', url: '/api/web/v1/admin/app-keys', headers,
      payload: { label, key: randomBytes(32).toString('base64url') } });
    const releaseKey = randomBytes(32).toString('base64url');
    const register = () => app!.inject({ method: 'POST', url: '/api/web/v1/admin/app-keys/register', headers,
      payload: { label: 'sql-first', key: releaseKey } });
    const first = await register(), second = await create('sql-second');
    assert.equal(first.statusCode, 201, first.body);
    assert.equal(second.statusCode, 201, second.body);
    assert.equal(first.json().key, undefined);
    assert.equal((await register()).json().id, first.json().id, 'registration is retry-safe even at the active limit');
    assert.equal((await create('sql-third')).json().code, 'APP_KEY_LIMIT_REACHED');
    const refreshed = await app.inject({ method: 'POST', url: '/api/web/v1/admin/app-keys/refresh', headers, payload: {} });
    assert.equal(refreshed.statusCode, 204, refreshed.body);
    const appHeaders = { 'x-ot-app-key': releaseKey, 'x-ot-app-version': '1' };
    for (const username of ['integration-native-a1', 'member_under.score']) {
      const registered = await app.inject({ method: 'POST', url: '/api/app/v1/auth/register',
        headers: appHeaders, payload: { username, password, displayName: 'Registration regression', client: 'android' } });
      assert.equal(registered.statusCode, 201, registered.body);
      assert.equal(registered.json().user.username, username);
      const joined = await app.inject({ method: 'POST', url: `/api/app/v1/clubs/${clubId}/membership-requests`,
        headers: { ...appHeaders, authorization: `Bearer ${registered.json().accessToken}` },
        payload: { handle: username === 'integration-native-a1' ? 'hyphen-handle' : 'under_score', message: '' } });
      assert.equal(joined.statusCode, 201, joined.body);
    }
    await assert.rejects(repository.transaction(unit => unit.query(
      "INSERT dbo.Users(id,username,displayName,role,passwordHash) VALUES(@id,'invalid+name','Invalid','MEMBER',@hash)",
      { id: randomUUID(), hash },
    )), { code: 'DEPENDENCY_UNAVAILABLE' });
    calls = 0;
    assert.equal((await app.inject({ url: '/api/app/v1/status', headers: appHeaders })).statusCode, 200);
    assert.equal(calls, 0);
    const csrf = await app.inject({ method: 'PUT', url: '/api/web/v1/admin/status-settings',
      headers: { origin: config.publicOrigin!, cookie }, payload: { minAppVersion: '2', features: { clubs: false } } });
    assert.equal(csrf.statusCode, 403);
    const settings = await app.inject({ method: 'PUT', url: '/api/web/v1/admin/status-settings', headers,
      payload: { minAppVersion: '2', features: { clubs: false } } });
    assert.equal(settings.statusCode, 200, settings.body);
    calls = 0;
    assert.equal((await app.inject({ url: '/api/app/v1/status', headers: appHeaders })).statusCode, 426);
    const currentHeaders = { ...appHeaders, 'x-ot-app-version': '2' };
    assert.deepEqual((await app.inject({ url: '/api/app/v1/status', headers: currentHeaders })).json().features, { clubs: false });
    assert.equal(calls, 0);
    const revoked = await app.inject({ method: 'POST', url: `/api/web/v1/admin/app-keys/${first.json().id}/revoke`, headers, payload: {} });
    assert.equal(revoked.statusCode, 200, revoked.body);
    assert.equal((await register()).json().code, 'APP_KEY_REVOKED');
    calls = 0;
    assert.equal((await app.inject({ url: '/api/app/v1/status', headers: currentHeaders })).json().code, 'APP_KEY_REVOKED');
    assert.equal(calls, 0);
    assert.equal((await create('sql-replacement')).statusCode, 201);
    await repository.transaction(async unit => {
      await unit.query('UPDATE dbo.WebSessions SET expiresAt=DATEADD(second,-1,SYSUTCDATETIME()) WHERE userId=@id', { id: adminId });
    });
    assert.equal((await app.inject({ url: '/api/web/v1/me', headers: { cookie } })).statusCode, 401);
    const auth = new Authentication(config, repository);
    const native = await auth.login({ username: 'test.admin', password }, '127.0.0.1');
    const rotated = await auth.refresh(native.refreshToken);
    await assert.rejects(auth.refresh(native.refreshToken), { code: 'INVALID_CREDENTIALS' });
    await assert.rejects(auth.refresh(rotated.refreshToken), { code: 'INVALID_CREDENTIALS' });
    const replacement = await auth.login({ username: 'test.admin', password }, '127.0.0.1');
    const claims = await auth.claims(`Bearer ${replacement.accessToken}`);
    await repository.transaction(async unit => {
      const actor = await auth.authorize(unit, claims);
      await auth.changePassword(unit, actor, password, `next-${randomBytes(24).toString('base64url')}`);
    });
    await assert.rejects(repository.transaction(unit => auth.authorize(unit, claims)), { code: 'AUTHENTICATION_REQUIRED' });
    const events = await repository.transaction(unit => unit.query('SELECT event FROM dbo.AuthEvents WHERE userId=@id', { id: adminId }));
    assert.ok(events.some(event => event.event === 'LOGIN_SUCCESS'));
    assert.ok(events.some(event => event.event === 'PASSWORD_CHANGE'));
    const firstImport = await repository.transaction(importLibrary);
    const secondImport = await repository.transaction(importLibrary);
    assert.deepEqual(secondImport, firstImport, 'Unchanged import must preserve metadata timestamp');
    const [libraryCounts] = await repository.transaction(unit => unit.query('SELECT (SELECT COUNT(*) FROM dbo.LibraryWorkouts) AS workouts,(SELECT COUNT(*) FROM dbo.LibraryMovements) AS movements'));
    assert.equal(libraryCounts!.workouts, canonicalLibrary.workouts.length);
    assert.equal(libraryCounts!.movements, canonicalLibrary.movements.length);
    const privacyId = randomUUID();
    await repository.transaction(async unit => {
      await unit.query("INSERT dbo.Users(id,username,displayName,role,passwordHash,createdAt) VALUES(@id,'privacy.member','Private member','MEMBER',@hash,DATEADD(day,-40,SYSUTCDATETIME()))", { id: privacyId, hash });
      const [privateUser] = await unit.query('SELECT * FROM dbo.Users WHERE id=@id', { id: privacyId });
      const privateSession = await auth.issue(unit, privateUser!);
      await auth.issueWeb(unit, privateUser!);
      await unit.query("INSERT dbo.Memberships(id,clubId,userId,username,status,message) VALUES(@id,@club,@uid,'private','PENDING','Personal message')", { id: randomUUID(), club: clubId, uid: privacyId });
      await unit.query("INSERT dbo.ClubOwners(clubId,userId) VALUES(@club,@uid); INSERT dbo.AuthEvents(userId,event) VALUES(@uid,'LOGIN_SUCCESS')", { club: clubId, uid: privacyId });
      const exported = await exportAccount(unit, { user: privateUser!, sessionId: '' });
      assert.equal(exported.memberships.length, 1); assert.equal(exported.ownedClubs.length, 1);
      assert.equal(exported.sessions.length, 1); assert.equal(exported.refreshTokens.length, 1);
      assert.doesNotMatch(JSON.stringify(exported), /passwordHash|tokenHash|csrfToken/);
      await eraseAccount(unit, privacyId);
      assert.deepEqual(await unit.query('SELECT id FROM dbo.Users WHERE id=@id', { id: privacyId }), []);
      for (const table of ['Sessions', 'WebSessions', 'Memberships', 'ClubOwners', 'AuthEvents']) {
        const [remaining] = await unit.query('SELECT COUNT(*) AS n FROM dbo.' + table + ' WHERE userId=@uid', { uid: privacyId });
        assert.equal(remaining!.n, 0);
      }
      assert.ok(privateSession.refreshToken);
      await unit.query("INSERT dbo.Users(id,username,displayName,role,passwordHash,createdAt) VALUES(@id,'retention.member','Stale member','MEMBER',@hash,DATEADD(day,-40,SYSUTCDATETIME()))", { id: randomUUID(), hash });
      assert.equal((await purgeRetention(unit, config)).deletedAccounts, 1);
    });
    const [count] = await repository.transaction(unit => unit.query('SELECT COUNT(*) AS count FROM dbo.SchemaMigrations'));
    assert.equal(count!.count, 2);
  } finally {
    await app?.close();
    await sqlRepository.close();
    if (created) {
      await master.request().query(`ALTER DATABASE [${database}] SET SINGLE_USER WITH ROLLBACK IMMEDIATE; DROP DATABASE [${database}]`);
    }
    await master.close();
  }
});
