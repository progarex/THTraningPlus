import assert from 'node:assert/strict';
import { readdir, readFile } from 'node:fs/promises';
import test from 'node:test';
import path from 'node:path';
import { fileURLToPath } from 'node:url';

const assets = fileURLToPath(new URL('../../dist/public/assets', import.meta.url));

test('the built SPA uses only the web API and does not ship the Android key transport', async () => {
  const javascript = (await readdir(assets)).filter(name => name.endsWith('.js'));
  assert.ok(javascript.length > 0, 'Build the SPA before running artifact checks.');
  const source = (await Promise.all(javascript.map(name => readFile(path.join(assets, name), 'utf8')))).join('\n');
  assert.match(source, /\/api\/web\/v1/);
  assert.doesNotMatch(source, /\/api\/app\/v1|\/api\/v1(?:\/|["'`])/);
  assert.doesNotMatch(source, /X-OT-App-Key|OT_APP_KEY|APP_KEY_PEPPER/i);
});
