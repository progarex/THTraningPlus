import assert from 'node:assert/strict';
import { createHash } from 'node:crypto';
import { readFile } from 'node:fs/promises';
import path from 'node:path';
import { fileURLToPath } from 'node:url';
import test from 'node:test';
import argon2 from 'argon2';
import sharp from 'sharp';
import validate from '../../src/generated/workout-validator.js';

const root = fileURLToPath(new URL('../..', import.meta.url));
const repository = path.resolve(root, '..', '..');
const hash = (bytes) => createHash('sha256').update(bytes).digest('hex');

test('all canonical workouts validate and the movement source is preserved', async () => {
  const source = await readFile(path.join(repository, 'assets', 'opentraining_workout_library.json'));
  const library = JSON.parse(source);
  assert.ok(library.workouts.length > 0);
  assert.ok(library.movements.length > 0);
  for (const workout of library.workouts) {
    assert.equal(validate(workout), true, `Canonical fixture ${workout.id} rejected.`);
  }
  for (const target of ['public', 'dist']) {
    const copy = await readFile(path.join(root, target, 'data', 'workout-library.json'));
    assert.equal(hash(copy), hash(source));
  }
});

test('the generated validator rejects unknown and invalid canonical fields without runtime eval', async () => {
  const library = JSON.parse(await readFile(path.join(root, 'public', 'data', 'workout-library.json'), 'utf8'));
  assert.equal(validate({ ...library.workouts[0], injectedField: 'not canonical' }), false);
  const invalid = structuredClone(library.workouts[0]);
  invalid.blocks[0].scoreType = 'NOT_A_SCORE';
  assert.equal(validate(invalid), false);
  const generated = await readFile(path.join(root, 'src', 'generated', 'workout-validator.js'), 'utf8');
  assert.doesNotMatch(generated, /\beval\s*\(|\bnew\s+Function\b/);
});

test('canonical JSON schema copies have identical SHA256 hashes', async () => {
  const source = await readFile(path.join(repository, 'contracts', 'workout.schema.json'));
  for (const target of ['public', 'dist']) {
    const copy = await readFile(path.join(root, target, 'data', 'workout.schema.json'));
    assert.equal(hash(copy), hash(source));
  }
});

test('the supplied fonts become actual WOFF2 and retain their license notices', async () => {
  for (const name of ['archivo-extrabold', 'archivo-medium', 'inter-regular', 'inter-semibold']) {
    const bytes = await readFile(path.join(root, 'public', 'brand', 'fonts', `${name}.woff2`));
    assert.equal(bytes.subarray(0, 4).toString('ascii'), 'wOF2');
    assert.ok(bytes.length > 1_000);
  }
  for (const name of ['OFL_Archivo.txt', 'OFL_Inter.txt']) {
    const source = await readFile(path.join(repository, 'assets', 'licenses', name));
    const copy = await readFile(path.join(root, 'public', 'brand', name));
    assert.equal(hash(copy), hash(source));
  }
});

test('the platform-native Argon2id and actual WebP encoders load on the local Node runtime', async () => {
  const password = 'Unit-test-only phrase 123!';
  const encoded = await argon2.hash(password, { type: argon2.argon2id });
  assert.match(encoded, /^\$argon2id\$/);
  assert.equal(await argon2.verify(encoded, password), true);
  assert.equal(await argon2.verify(encoded, 'different unit test phrase'), false);
  const webp = await sharp({
    create: { width: 2, height: 2, channels: 3, background: '#FF5426' },
  }).webp().toBuffer();
  const metadata = await sharp(webp).metadata();
  assert.equal(metadata.format, 'webp');
  assert.equal(metadata.width, 2);
  assert.equal(metadata.height, 2);
});
