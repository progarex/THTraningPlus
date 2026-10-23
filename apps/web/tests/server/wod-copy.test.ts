import { test } from 'node:test';
import assert from 'node:assert/strict';
import { randomBytes, randomUUID } from 'node:crypto';
import { createApp } from '../../src/server/app.js';
import { loadConfig } from '../../src/server/config.js';
import type { Params, Repository, Row, Unit } from '../../src/server/database.js';
import { canonicalLibrary } from '../../src/server/workouts.js';
import { rowVersion } from '../../src/server/services.js';
import { ApiError } from '../../src/server/errors.js';

const origin = 'https://app.example.test';
const clubId = randomUUID(), userId = randomUUID(), firstId = randomUUID(), lastId = randomUUID();
const sessionToken = randomBytes(32).toString('base64url'), csrfToken = randomBytes(32).toString('base64url');
const headers = { origin, cookie: `__Secure-otplus-session=${sessionToken}`, 'x-csrf-token': csrfToken };
const source = (id: string, date: string): Row => ({
  id, clubId, date, title: 'Source WOD', track: 'Fitness', sortOrder: 2,
  workout: JSON.stringify(canonicalLibrary.workouts[0]), notes: 'Preserve prescription',
  status: 'PUBLISHED', publishAt: null, version: Buffer.alloc(8, 1),
});
class CopyBoundary implements Repository {
  user = { id: userId, role: 'CLUB_OWNER', enabled: true, securityVersion: 1, mustChangePassword: false };
  club = { id: clubId, archived: false };
  owns = true; failInsertAt = 0; inserted = 0; commits = 0; rollbacks = 0;
  rows = [source(firstId, '2026-10-20'), source(lastId, '2026-10-26')];
  statements: string[] = [];
  async transaction<T>(work: (unit: Unit) => Promise<T>): Promise<T> {
    const snapshot = this.rows.map(row => ({ ...row }));
    try {
      const result = await work({
        query: async <R extends Row>(statement: string, params: Params = {}): Promise<R[]> => {
          this.statements.push(statement);
          let rows: Row[] = [];
          if (statement.includes('FROM dbo.WebSessions WITH')) rows = [{ userId, securityVersion: 1, csrfToken }];
          else if (statement.includes('FROM dbo.Users')) rows = [this.user];
          else if (statement.includes('FROM dbo.Clubs WITH')) rows = [this.club];
          else if (statement.includes('FROM dbo.ClubOwners')) rows = this.owns ? [{ userId }] : [];
          else if (statement.startsWith('SELECT TOP(101)')) rows = this.rows.filter(row =>
            row.clubId === params.clubId && row.date >= params.from! && row.date <= params.to!);
          else if (statement.includes('FROM dbo.Wods')) rows = this.rows.filter(row => row.id === params.id);
          else if (statement.startsWith('INSERT dbo.Wods')) {
            this.inserted++;
            if (this.inserted === this.failInsertAt) throw new ApiError(503, 'DEPENDENCY_UNAVAILABLE');
            this.rows.push({ ...params, status: 'DRAFT', publishAt: null, version: Buffer.alloc(8, 2) });
          }
          return rows as R[];
        },
      });
      this.commits++;
      return result;
    } catch (error) {
      this.rows = snapshot; this.rollbacks++; throw error;
    }
  }
  async close() {}
}
const setup = async () => {
  const repository = new CopyBoundary();
  const app = await createApp(loadConfig({ NODE_ENV: 'test', PUBLIC_ORIGIN: origin }), { repository });
  return { app, repository };
};
test('WOD copy HTTP boundary: duplicate requires source precondition, ownership and validated date; creates a new draft', async () => {
  const { app, repository } = await setup();
  const url = `/api/web/v1/owner/wods/${firstId}/duplicate`;
  try {
    assert.equal((await app.inject({ method: 'POST', url, headers, payload: { date: '2026-02-30' } })).statusCode, 400);
    assert.equal((await app.inject({ method: 'POST', url, headers, payload: { date: '2026-11-01' } })).statusCode, 428);
    const versionedHeaders = { ...headers, 'if-match': `"${rowVersion(repository.rows[0]!)}"` };
    assert.equal((await app.inject({ method: 'POST', url, headers: { ...headers, 'if-match': '"stale"' },
      payload: { date: '2026-11-01' } })).statusCode, 412);
    repository.owns = false;
    assert.equal((await app.inject({ method: 'POST', url, headers: versionedHeaders, payload: { date: '2026-11-01' } })).statusCode, 403);
    repository.owns = true; repository.club.archived = true;
    assert.equal((await app.inject({ method: 'POST', url, headers: versionedHeaders, payload: { date: '2026-11-01' } })).statusCode, 409);
    repository.club.archived = false;
    const result = await app.inject({ method: 'POST', url, headers: versionedHeaders, payload: { date: '2026-11-01' } });
    assert.equal(result.statusCode, 201, result.body);
    assert.notEqual(result.json().id, firstId);
    assert.equal(result.json().date, '2026-11-01');
    assert.equal(result.json().status, 'DRAFT');
    assert.equal(result.json().publishAt, null);
    assert.deepEqual(result.json().workout, canonicalLibrary.workouts[0]);
    assert.equal(result.json().notes, repository.rows[0]!.notes);
    assert.equal(repository.rows[0]!.status, 'PUBLISHED');
  } finally { await app.close(); }
});
test('WOD copy HTTP boundary: arbitrary seven-day snapshot preserves offsets, tracks and versions; stale sets fail', async () => {
  const { app, repository } = await setup();
  const url = `/api/web/v1/owner/clubs/${clubId}/wods/copy-week`;
  const body = { sourceFrom: '2026-10-20', targetFrom: '2026-11-03',
    sourceVersions: repository.rows.map(row => ({ id: row.id as string, version: rowVersion(row) })) };
  try {
    assert.equal((await app.inject({ method: 'POST', url, headers,
      payload: { ...body, sourceFrom: '2026-10-32' } })).statusCode, 400);
    assert.equal((await app.inject({ method: 'POST', url, headers,
      payload: { ...body, sourceVersions: body.sourceVersions.slice(0, 1) } })).statusCode, 412);
    assert.equal((await app.inject({ method: 'POST', url, headers,
      payload: { ...body, sourceVersions: body.sourceVersions.map(item => ({ ...item, version: 'stale' })) } })).statusCode, 412);
    repository.owns = false;
    assert.equal((await app.inject({ method: 'POST', url, headers, payload: body })).statusCode, 403);
    repository.owns = true;
    const result = await app.inject({ method: 'POST', url, headers, payload: body });
    assert.equal(result.statusCode, 200, result.body);
    assert.deepEqual(result.json().items.map((row: { date: string }) => row.date), ['2026-11-03', '2026-11-09']);
    assert.ok(result.json().items.every((row: { status: string; track: string }) => row.status === 'DRAFT' && row.track === 'Fitness'));
    assert.equal(result.json().nextCursor, null);
    assert.ok(repository.statements.some(statement => statement.includes('TOP(101) * FROM dbo.Wods WITH(UPDLOCK,HOLDLOCK)')));
    const empty = await app.inject({ method: 'POST', url, headers,
      payload: { sourceFrom: '2026-01-01', targetFrom: '2026-02-01', sourceVersions: [] } });
    assert.equal(empty.statusCode, 200, empty.body);
    assert.deepEqual(empty.json().items, []);
  } finally { await app.close(); }
});
test('WOD copy HTTP boundary: failed second insert rolls back the entire operation; overlapping dates copy only the snapshot', async () => {
  const { app, repository } = await setup();
  const url = `/api/web/v1/owner/clubs/${clubId}/wods/copy-week`;
  const body = { sourceFrom: '2026-10-20', targetFrom: '2026-10-21',
    sourceVersions: repository.rows.map(row => ({ id: row.id as string, version: rowVersion(row) })) };
  try {
    repository.failInsertAt = 2;
    const failed = await app.inject({ method: 'POST', url, headers, payload: body });
    assert.equal(failed.statusCode, 503);
    assert.equal(repository.rows.length, 2);
    assert.equal(repository.rollbacks, 1);
    repository.failInsertAt = 0;
    const copied = await app.inject({ method: 'POST', url, headers, payload: body });
    assert.equal(copied.statusCode, 200, copied.body);
    assert.equal(copied.json().items.length, 2);
    assert.equal(repository.rows.length, 4);
  } finally { await app.close(); }
});
