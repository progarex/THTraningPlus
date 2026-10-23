// Lead Architect: structural checks are not SQL or deployed authorization evidence.
import assert from 'node:assert/strict';
import fs from 'node:fs';
import path from 'node:path';
import { fileURLToPath } from 'node:url';
import YAML from 'yaml';
import Ajv from 'ajv';
import addFormats from 'ajv-formats';

const root = path.resolve(path.dirname(fileURLToPath(import.meta.url)), '..');
const contract = YAML.parse(fs.readFileSync(path.join(root, 'openapi.yaml'), 'utf8'), { uniqueKeys: true });
assert.ok(contract.servers?.length > 0, 'Generated contract must declare its same-origin server.');
const schema = JSON.parse(fs.readFileSync(path.join(root, 'workout.schema.json'), 'utf8'));
const library = JSON.parse(fs.readFileSync(path.join(root, '..', 'assets', 'opentraining_workout_library.json'), 'utf8'));
const ajv = new Ajv({ allErrors: true, strict: true, allowUnionTypes: true });
addFormats(ajv);
const validate = ajv.compile(schema);
assert.equal(library.workouts.length, 135, 'Authorized seed fixture changed: review the contract');
for (const workout of library.workouts) {
  assert.ok(validate(workout), `${workout.id}: ${ajv.errorsText(validate.errors)}`);
}
assert.equal(validate({ ...library.workouts[0], unknownField: true }), false);
assert.equal(validate({ ...library.workouts[0], blocks: [] }), false);
const ids = new Set();
const methods = ['get', 'post', 'put', 'patch', 'delete'];
const schemes = contract.components?.securitySchemes ?? {};
const appKey = Object.entries(schemes).find(([, value]) =>
  value.type === 'apiKey' && value.in === 'header' && value.name === 'X-OT-App-Key')?.[0];
const webSession = Object.entries(schemes).find(([, value]) =>
  value.type === 'apiKey' && value.in === 'cookie')?.[0];
const bearer = Object.entries(schemes).find(([, value]) =>
  value.type === 'http' && value.scheme === 'bearer')?.[0];
assert.ok(appKey && webSession && bearer, 'Generated contract must declare distinct app-key, cookie and JWT schemes.');
const resolve = ref => {
  assert.ok(ref.startsWith('#/'), `Unexpected external reference ${ref}`);
  let node = contract;
  for (const key of ref.slice(2).split('/')) node = node[key];
  assert.ok(node, `Missing reference ${ref}`);
  return node;
};
const walk = node => {
  if (!node || typeof node !== 'object') return;
  if (node.$ref) resolve(node.$ref);
  Object.values(node).forEach(walk);
};
walk(contract);
let operations = 0;
const implemented = new Set();
for (const [route, item] of Object.entries(contract.paths)) {
  assert.match(route, /^\/api\/(?:app|web)\/v1(?:\/|$)/, `Retired or unexpected API prefix: ${route}`);
  for (const method of methods) {
    const operation = item[method];
    if (!operation) continue;
    operations++;
    implemented.add(`${method.toUpperCase()} ${route}`);
    assert.ok(operation.operationId && !ids.has(operation.operationId), `${method} ${route}: missing/duplicate operationId`);
    ids.add(operation.operationId);
    assert.ok(typeof operation.summary === 'string' && operation.summary.length > 0,
      `${method} ${route}: missing operation summary`);
    const security = operation.security ?? contract.security ?? [];
    const transport = route.startsWith('/api/app/v1/') ? appKey : webSession;
    const publicWebLogin = method === 'post' && route === '/api/web/v1/auth/login';
    if (publicWebLogin) {
      assert.ok(Object.hasOwn(operation, 'security') || Object.hasOwn(contract, 'security'),
        'Public web login must explicitly declare unauthenticated access for client generators.');
      assert.deepEqual(security, [], 'Web login must not require a pre-existing session.');
    }
    if (!publicWebLogin) {
      assert.ok(security.length > 0 && security.every(requirement => Object.hasOwn(requirement, transport)),
        `${method} ${route}: transport security missing or bypassable through an alternative`);
    }
    const appExemptions = ['/status', '/auth/register', '/auth/login', '/auth/refresh', '/auth/logout'];
    if (transport === appKey && !appExemptions.some(suffix => route === `/api/app/v1${suffix}`)) {
      assert.ok(security.every(requirement => Object.hasOwn(requirement, bearer)),
        `${method} ${route}: JWT must be required together with the app key`);
    }
    const parameters = [...(item.parameters ?? []), ...(operation.parameters ?? [])].map(p => p.$ref ? resolve(p.$ref) : p);
    for (const match of route.matchAll(/\{([^}]+)\}/g)) {
      assert.ok(parameters.some(p => p.name === match[1] && p.in === 'path' && p.required), `Missing path parameter ${route}`);
    }
    walk(operation);
    assert.ok(operation.responses && Object.keys(operation.responses).some(status => /^2\d\d$/.test(status)),
      `${method} ${route}: no success response schema`);
  }
}
const target = {
  app: [
    'GET /status', 'POST /auth/register', 'POST /auth/login', 'POST /auth/refresh',
    'POST /auth/logout', 'POST /auth/change-password', 'GET /me',
    'PUT /me/favourite-club', 'DELETE /me', 'GET /me/export', 'GET /clubs',
    'GET /clubs/{id}', 'GET /clubs/{id}/logo', 'GET /clubs/{id}/handle-availability',
    'POST /clubs/{id}/membership-requests', 'DELETE /me/memberships/{clubId}',
    'GET /me/memberships', 'GET /clubs/{id}/wods', 'GET /me/wods/today',
  ],
  web: [
    'POST /auth/login', 'POST /auth/logout', 'POST /auth/change-password', 'GET /me',
    'GET /admin/clubs', 'POST /admin/clubs', 'PATCH /admin/clubs/{id}',
    'PUT /admin/clubs/{id}/owners', 'GET /admin/owners', 'POST /admin/owners',
    'PATCH /admin/owners/{id}', 'POST /admin/owners/{id}/reset-password',
    'GET /admin/app-keys', 'POST /admin/app-keys', 'POST /admin/app-keys/{id}/revoke',
    'GET /admin/status-settings', 'PUT /admin/status-settings', 'GET /owner/clubs',
    'GET /owner/clubs/{id}/requests', 'POST /owner/requests/{id}/approve',
    'POST /owner/requests/{id}/reject', 'GET /owner/clubs/{id}/members',
    'DELETE /owner/clubs/{id}/members/{userId}',
    'POST /owner/clubs/{id}/members/{userId}/reset-password',
    'GET /owner/clubs/{id}/wods', 'POST /owner/clubs/{id}/wods',
    'PUT /owner/wods/{id}', 'DELETE /owner/wods/{id}',
    'POST /owner/wods/{id}/publish', 'POST /owner/wods/{id}/duplicate',
    'POST /owner/clubs/{id}/wods/copy-week', 'GET /library/workouts',
    'PUT /owner/clubs/{id}/logo', 'PATCH /owner/clubs/{id}',
  ],
};
const missing = Object.entries(target).flatMap(([transport, entries]) => entries.map(entry =>
  entry.replace(' /', ` /api/${transport}/v1/`))).filter(entry => !implemented.has(entry));
console.log(`PASS (structural only): ${operations} generated operations, transport security, references and 135 canonical workout fixtures.`);
if (missing.length) {
  console.log(`TARGET INCOMPLETE: ${missing.length} specification operations are not implemented:\n${missing.join('\n')}`);
}
if (process.argv.includes('--require-target')) {
  assert.deepEqual(missing, [], 'P1 target-route parity is a separate required release gate.');
}
