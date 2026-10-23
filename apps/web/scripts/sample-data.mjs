// Creates disposable demo data through the public API (admin, owners, clubs, WODs, members, Android app key).
// Usage: OTP_BASE_URL=https://host OTP_ADMIN_USERNAME=admin OTP_ADMIN_PASSWORD=... \
//        OTP_SAMPLE_CREDENTIALS_FILE=<path outside the repo> node scripts/sample-data.mjs
// The admin must already exist (npm run create-admin). Generated passwords are written only to the credentials file.
import { randomBytes } from 'node:crypto';
import { writeFile } from 'node:fs/promises';

const base = process.env.OTP_BASE_URL?.replace(/\/$/, '');
const adminUsername = process.env.OTP_ADMIN_USERNAME;
let adminPassword = process.env.OTP_ADMIN_PASSWORD;
const output = process.env.OTP_SAMPLE_CREDENTIALS_FILE;
if (!base || !adminUsername || !adminPassword || !output) throw new Error('OTP_BASE_URL, OTP_ADMIN_USERNAME, OTP_ADMIN_PASSWORD and OTP_SAMPLE_CREDENTIALS_FILE are required.');
const appVersion = process.env.OTP_APP_VERSION ?? '1.0.0';
const secret = () => `Otp-${randomBytes(12).toString('base64url')}9`;

async function call(method, path, { session, bearer, appKey, body, match } = {}) {
  const headers = { accept: 'application/json' };
  if (body !== undefined) headers['content-type'] = 'application/json';
  if (session || path.startsWith('/api/web/')) headers.origin = new URL(base).origin;
  if (session) { headers.cookie = session.cookie; if (method !== 'GET') headers['x-csrf-token'] = session.csrf; }
  if (bearer) headers.authorization = `Bearer ${bearer}`;
  if (appKey) { headers['x-ot-app-key'] = appKey; headers['x-ot-app-version'] = appVersion; }
  if (match) headers['if-match'] = `"${match}"`;
  const response = await fetch(`${base}${path}`, { method, headers, body: body === undefined ? undefined : JSON.stringify(body) });
  const text = await response.text();
  const json = text ? JSON.parse(text) : null;
  if (!response.ok) throw new Error(`${method} ${path} -> ${response.status} ${json?.code ?? text.slice(0, 200)}`);
  return { json, response };
}
async function webLogin(username, password) {
  const { json, response } = await call('POST', '/api/web/v1/auth/login', { body: { username, password, client: 'web' } });
  const cookie = response.headers.getSetCookie().map(value => value.split(';')[0]).join('; ');
  return { cookie, csrf: json.csrfToken, user: json.user };
}
async function ensureWebPassword(username, password, nextPassword) {
  let session = await webLogin(username, password);
  if (!session.user.mustChangePassword) return { session, password };
  const changed = await call('POST', '/api/web/v1/auth/change-password', { session,
    body: { currentPassword: password, newPassword: nextPassword, client: 'web' } });
  const cookie = changed.response.headers.getSetCookie().map(value => value.split(';')[0]).join('; ') || session.cookie;
  session = { cookie, csrf: changed.json.csrfToken, user: changed.json.user };
  return { session, password: nextPassword };
}
const isoDate = offset => new Date(Date.now() + offset * 86400000).toISOString().slice(0, 10);

const credentials = { baseUrl: base, createdAt: new Date().toISOString(), owners: [], members: [] };
const admin = await ensureWebPassword(adminUsername, adminPassword, secret());
adminPassword = admin.password;
credentials.admin = { username: adminUsername, password: adminPassword };

const androidKey = randomBytes(32).toString('base64url');
const { json: registeredKey } = await call('POST', '/api/web/v1/admin/app-keys/register', {
  session: admin.session, body: { label: `Sample Android ${isoDate(0)}`, key: androidKey },
});
const appKey = { ...registeredKey, key: androidKey };
credentials.androidAppKey = appKey.key;

const clubs = [
  { name: 'Northside Strength Lab', city: 'Madrid', timeZone: 'Europe/Madrid', isListed: true,
    description: 'Strength and conditioning club with daily programmed sessions.', owner: ['coach.lucia', 'Lucía Martín'] },
  { name: 'Harbour Endurance Collective', city: 'Valencia', timeZone: 'Europe/Madrid', isListed: true,
    description: 'Running, rowing and mixed endurance training by the sea.', owner: ['coach.mateo', 'Mateo Ruiz'] },
];
const { json: library } = await call('GET', '/api/web/v1/library/workouts?limit=150', { session: admin.session });
const workouts = library.items;
const pick = predicate => workouts.filter(predicate);
const strength = pick(item => item.blocks.some(block => ['LOAD', 'LOAD_SETS'].includes(block.scoreType)));
const conditioning = pick(item => item.blocks.some(block => ['FOR_TIME', 'AMRAP', 'EMOM'].includes(block.format)) && !item.gpsTracking);
const endurance = pick(item => item.gpsTracking || item.blocks.some(block => block.format === 'ENDURANCE'));

const ownerSessions = [];
for (const [index, club] of clubs.entries()) {
  const { owner, ...clubBody } = club;
  const { json: created } = await call('POST', '/api/web/v1/admin/clubs', { session: admin.session, body: clubBody });
  const { json: ownerAccount } = await call('POST', '/api/web/v1/admin/owners', { session: admin.session,
    body: { username: owner[0], displayName: owner[1] } });
  await call('PUT', `/api/web/v1/admin/clubs/${created.id}/owners`, { session: admin.session, match: created.version,
    body: { userIds: [ownerAccount.user.id] } });
  const ownerLogin = await ensureWebPassword(owner[0], ownerAccount.temporaryPassword, secret());
  credentials.owners.push({ username: owner[0], password: ownerLogin.password, club: club.name });
  ownerSessions.push(ownerLogin.session);

  const pool = index === 0 ? [...strength, ...conditioning] : [...endurance, ...conditioning];
  for (let day = -3; day <= 4; day += 1) {
    const workout = pool[(day + 3 + index * 5) % pool.length];
    await call('POST', `/api/web/v1/owner/clubs/${created.id}/wods`, { session: ownerLogin.session, body: {
      date: isoDate(day), title: workout.name, track: index === 0 ? 'Performance' : 'Endurance', sortOrder: 0,
      workout, notes: 'Sample programming generated for demo purposes.', status: 'PUBLISHED',
    } });
  }
  credentials.owners.at(-1).clubId = created.id;
}

const members = [
  ['ana.garcia', 'Ana García', 0, true], ['diego.lopez', 'Diego López', 0, true],
  ['sofia.navarro', 'Sofía Navarro', 1, true], ['pablo.ortega', 'Pablo Ortega', 1, false],
];
for (const [username, displayName, clubIndex, approve] of members) {
  const password = secret();
  const { json: registered } = await call('POST', '/api/app/v1/auth/register', { appKey: appKey.key,
    body: { username, password, displayName, client: 'android' } });
  const clubId = credentials.owners[clubIndex].clubId;
  const { json: membership } = await call('POST', `/api/app/v1/clubs/${clubId}/membership-requests`, {
    appKey: appKey.key, bearer: registered.accessToken, body: { handle: username, message: 'Hi coach, I would like to join.' } });
  if (approve) {
    await call('POST', `/api/web/v1/owner/requests/${membership.id}/approve`, { session: ownerSessions[clubIndex], match: membership.version, body: {} });
  }
  credentials.members.push({ username, password, club: clubs[clubIndex].name, status: approve ? 'APPROVED' : 'PENDING' });
}

await writeFile(output, `${JSON.stringify(credentials, null, 2)}\n`, { mode: 0o600 });
console.info(JSON.stringify({ code: 'SAMPLE_DATA_COMPLETE', clubs: clubs.length, owners: credentials.owners.length,
  members: members.length, wodsPerClub: 8, credentialsFile: output }));
