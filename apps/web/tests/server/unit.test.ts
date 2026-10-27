import { test } from 'node:test';
import assert from 'node:assert/strict';
import { randomBytes } from 'node:crypto';
import sharp from 'sharp';
import { loadConfig, insecureLoopback } from '../../src/server/config.js';
import { checkPassword, LoginLimiter, tokenHash } from '../../src/server/auth.js';
import { canonicalLibrary, validateWorkout, clubToday } from '../../src/server/workouts.js';
import { validateLogo, precondition } from '../../src/server/services.js';
import { usernameSchema, handleSchema, registerSchema, dateSchema, workoutSchema } from '../../src/shared/schemas.js';
import { defaultPublicDirectory } from '../../src/server/app.js';
import { fileURLToPath } from 'node:url';

test('unit: secure configuration, missing dependencies and explicit loopback cookie exception', () => {
  const missing = loadConfig({});
  assert.equal(missing.sql, undefined);
  assert.deepEqual(missing.signingKeys, {});
  assert.equal(missing.port, 8080);
  for (const env of [
    { SQL_AUTHENTICATION: 'password' }, { SQL_AUTHENTICATION: 'access-token' }, { SQL_ENCRYPT: 'false' }, { SQL_TRUST_SERVER_CERTIFICATE: 'true' },
  ]) assert.throws(() => loadConfig({ NODE_ENV: 'production', ...env }));
  const sqlTarget = { SQL_SERVER: 'db.example.test', SQL_DATABASE: 'opentrainingplus', SQL_AUTHENTICATION: 'access-token' };
  assert.equal(loadConfig(sqlTarget).sql, undefined);
  assert.equal(loadConfig({ ...sqlTarget, SQL_ACCESS_TOKEN: 'token' }).sql?.accessToken, 'token');
  assert.throws(() => loadConfig({ JWT_SIGNING_KEYS: '{"a":"c2hvcnQ="}' }));
  assert.throws(() => loadConfig({ JWT_ACTIVE_KEY_ID: 'missing' }));
  assert.throws(() => loadConfig({ APP_KEY_PEPPER: Buffer.alloc(16).toString('base64') }));
  assert.throws(() => loadConfig({ APP_KEY_PEPPER: 'not-canonical-base64' }));
  assert.equal(loadConfig({ APP_KEY_PEPPER: Buffer.alloc(32, 1).toString('base64') }).appKeyPepper?.length, 32);
  assert.throws(() => loadConfig({ PUBLIC_ORIGIN: 'https://example.test/path' }));
  assert.equal(insecureLoopback(loadConfig({ PUBLIC_ORIGIN: 'http://127.0.0.1:8080' })), true);
  assert.equal(insecureLoopback(loadConfig({ PUBLIC_ORIGIN: 'http://example.test' })), false);
  assert.equal(insecureLoopback(loadConfig({ NODE_ENV: 'production', PUBLIC_ORIGIN: 'https://localhost' })), false);
});
test('unit: source-mode dev and compiled server resolve the same built SPA directory', () => {
  const expected = fileURLToPath(new URL('../../dist/public', import.meta.url));
  assert.equal(defaultPublicDirectory(), expected);
  assert.equal(defaultPublicDirectory(new URL('../../src/server/app.ts', import.meta.url).href), expected);
  assert.equal(defaultPublicDirectory(new URL('../../dist/server/app.js', import.meta.url).href), expected);
});
test('unit: account normalization is distinct from per-club handle and rejects privilege injection', () => {
  assert.equal(usernameSchema.parse(' ＡLICE '), 'alice');
  assert.equal(usernameSchema.parse('a'.repeat(30)).length, 30);
  assert.equal(handleSchema.safeParse('a'.repeat(21)).success, false);
  assert.equal(usernameSchema.safeParse('a'.repeat(31)).success, false);
  assert.equal(usernameSchema.safeParse('пользователь').success, false);
  assert.equal(registerSchema.safeParse({ username: 'alice', password: 'safe unique test phrase', displayName: 'Alice', role: 'ADMIN' }).success, false);
  assert.equal(dateSchema.safeParse('2026-02-30').success, false);
});
test('unit: password denylist and refresh entropy/hash-only representation', () => {
  for (const value of ['password123', '1234567890', 'aaaaaaaaaa', 'short']) assert.throws(() => checkPassword(value));
  checkPassword('a distinctive long phrase 8274!');
  const token = randomBytes(32).toString('base64url');
  assert.equal(token.length, 43);
  assert.equal(tokenHash(token).length, 32);
  assert.equal(tokenHash(token).equals(tokenHash(token)), true);
});
test('unit: independent bounded IP/username limits expire', () => {
  let now = 0;
  const limiter = new LoginLimiter(() => now);
  for (let i = 0; i < 20; i++) limiter.consume(`ip-${i}`, 'same-user');
  assert.throws(() => limiter.consume('new-ip', 'same-user'));
  now += 900001;
  limiter.consume('new-ip', 'same-user');
  for (let i = 0; i < 100; i++) limiter.consume('same-ip', `user-${i}`);
  assert.throws(() => limiter.consume('same-ip', 'new-user'));
});
test('unit: all canonical prescriptions pass shape AND domain semantics', () => {
  assert.ok(canonicalLibrary.workouts.length > 0);
  for (const workout of canonicalLibrary.workouts) {
    assert.equal(workoutSchema.safeParse(workout).success, true, workout.id);
    assert.doesNotThrow(() => validateWorkout(workout), workout.id);
  }
  const original = structuredClone(canonicalLibrary.workouts[0]!);
  const unknown = { ...original, secret: 'bad' };
  assert.throws(() => validateWorkout(unknown));
  const invalid = structuredClone(original);
  invalid.blocks[0]!.items[0]!.movement = 'not-in-canonical-catalog';
  assert.throws(() => validateWorkout(invalid));
  const score = structuredClone(original);
  score.blocks[0]!.format = 'AMRAP'; score.blocks[0]!.scoreType = 'LOAD';
  assert.throws(() => validateWorkout(score));
});
test('unit: IANA today handles UTC midnight and DST transitions', () => {
  assert.equal(clubToday('America/Los_Angeles', new Date('2026-03-08T07:59:00Z')), '2026-03-07');
  assert.equal(clubToday('America/Los_Angeles', new Date('2026-03-08T10:01:00Z')), '2026-03-08');
  assert.equal(clubToday('Pacific/Auckland', new Date('2026-10-22T23:00:00Z')), '2026-10-23');
});
test('unit: strong rowversion preconditions', () => {
  const row = { version: Buffer.from('0000000000000001', 'hex') };
  assert.throws(() => precondition(row), { code: 'PRECONDITION_REQUIRED' });
  assert.throws(() => precondition(row, '*'), { code: 'VERSION_MISMATCH' });
  assert.throws(() => precondition(row, 'W/"AAAAAAAAAAE="'), { code: 'VERSION_MISMATCH' });
  precondition(row, '"AAAAAAAAAAE="');
});
test('unit: actual WebP decode/type/dimension/size validation', async () => {
  const webp = await sharp({ create: { width: 32, height: 32, channels: 3, background: '#ff5426' } }).webp().toBuffer();
  assert.deepEqual(await validateLogo(webp.toString('base64')), webp);
  await assert.rejects(validateLogo(Buffer.from('not a webp').toString('base64')));
  const large = await sharp({ create: { width: 1025, height: 2, channels: 3, background: 'red' } }).webp().toBuffer();
  await assert.rejects(validateLogo(large.toString('base64')));
  await assert.rejects(validateLogo(Buffer.alloc(102401).toString('base64')));
  await assert.rejects(validateLogo(webp.subarray(0, 16).toString('base64')));
});
