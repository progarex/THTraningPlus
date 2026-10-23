import createClient from 'openapi-fetch';
import type { paths, components } from '../../../contracts/generated/club-api';
import type { TranslationKey } from './i18n';

export type Model = components['schemas'];
export type Club = Model['Club'];
export type Me = Model['Me'];
export type Wod = Model['Wod'];
export type Member = Model['Member'];
export type User = Model['User'];
export type Workout = Model['Workout'];
export type Api = ReturnType<typeof createApi>;

export class ApiError extends Error {
  constructor(public kind: TranslationKey, public status = 0, public reference?: string, public retryAfter?: string) {
    super(kind);
    this.name = 'ApiError';
  }
}

export function strongEtag(version: string): string {
  if (!version || /["\r\n]/.test(version)) throw new ApiError('unknown');
  return `"${version}"`;
}

async function fetchContract(request: Request): Promise<Response> {
  let response: Response;
  try {
    response = await fetch(new Request(request, { signal: AbortSignal.any([request.signal, AbortSignal.timeout(30000)]) }));
  } catch (error) {
    if (request.signal.aborted) throw error;
    throw new ApiError('offline');
  }
  if (response.status !== 204 && response.status !== 304 && !response.headers.get('content-type')?.includes('json')) {
    throw new ApiError(response.ok ? 'unknown' : 'unavailable', response.status);
  }
  return response;
}
function contractResult<T>(value: { data?: T; error?: unknown; response: Response }): T {
  if (value.error || !value.response.ok) {
    const error = value.error;
    const reference = typeof error === 'object' && error !== null && 'traceId' in error && typeof error.traceId === 'string' ? error.traceId : undefined;
    const status = value.response.status;
    throw new ApiError(
      status === 429 ? 'rateLimited' : status === 412 || status === 428 ? 'conflict' : status === 401 || status === 403 ? 'denied' : status >= 500 ? 'unavailable' : 'responseError',
      status, reference, value.response.headers.get('retry-after') ?? undefined,
    );
  }
  if (value.data === undefined) throw new ApiError('unknown', value.response.status);
  return value.data;
}
export function createPublicApi(baseUrl: string) {
  const client = createClient<paths>({ baseUrl, cache: 'no-store', fetch: fetchContract, headers: { Accept: 'application/json, application/problem+json' } });
  return {
    clubs: async (q: string, cursor?: string, signal?: AbortSignal) => contractResult(await client.GET('/clubs', { params: { query: { query: q || undefined, cursor, limit: 25 } }, signal })),
    club: async (clubId: string, signal?: AbortSignal) => contractResult(await client.GET('/clubs/{clubId}', { params: { path: { clubId } }, signal })),
  };
}

export function createPasswordApi(baseUrl: string) {
  const client = createClient<paths>({ baseUrl, cache: 'no-store', fetch: fetchContract, headers: { Accept: 'application/json, application/problem+json' } });
  return {
    login: async (body: Model['LoginCredentials']) => contractResult(await client.POST('/auth/login', { body })),
    register: async (body: Model['RegisterAccount']) => contractResult(await client.POST('/auth/register', { body })),
    logout: async (token: string) => {
      const result = await client.POST('/auth/logout', { headers: { Authorization: `Bearer ${token}` } });
      if (result.response.status !== 204) contractResult(result);
    },
  };
}

export function createApi(baseUrl: string, getToken: () => Promise<string>, onUnauthorized?: () => void) {
  const client = createClient<paths>({
    baseUrl,
    cache: 'no-store',
    fetch: fetchContract,
  });
  client.use({
    onResponse({ response }) {
      if (response.status === 401) onUnauthorized?.();
      return response;
    },
    async onRequest({ request }) {
      const token = await getToken();
      if (!token) throw new ApiError('denied', 401);
      request.headers.set('Authorization', `Bearer ${token}`);
      request.headers.set('Accept', 'application/json, application/problem+json');
      return request;
    },
  });
  const result = contractResult;
  function empty(value: { error?: unknown; response: Response }) {
    if (value.response.status !== 204) result(value);
  }
  const postHeader = (key: string = crypto.randomUUID()) => ({ 'Idempotency-Key': key });
  return {
    me: async (signal?: AbortSignal) => result(await client.GET('/me', { signal })),
    clubs: async (admin: boolean, q: string, cursor?: string, signal?: AbortSignal) =>
      result(await client.GET(admin ? '/admin/clubs' : '/clubs', { params: { query: { query: q || undefined, cursor, limit: 25 } }, signal })),
    createClub: async (body: Model['ClubCreate'], key?: string) => result(await client.POST('/admin/clubs', { params: { header: postHeader(key) }, body })),
    updateClub: async (club: Club, body: Model['ClubAdminEdit'], admin: boolean) => {
      if (admin) return result(await client.PATCH('/admin/clubs/{id}', { params: { path: { id: club.id }, header: { 'If-Match': strongEtag(club.version) } }, body }));
      const { status, ...ownerBody } = body;
      if (status) throw new ApiError('denied', 403);
      return result(await client.PATCH('/clubs/{clubId}', { params: { path: { clubId: club.id }, header: { 'If-Match': strongEtag(club.version) } }, body: ownerBody }));
    },
    owners: async (id: string, cursor?: string, signal?: AbortSignal) => result(await client.GET('/admin/clubs/{id}/owners', { params: { path: { id }, query: { cursor, limit: 25 } }, signal })),
    grantOwner: async (id: string, email: string, key?: string) => result(await client.POST('/admin/clubs/{id}/owners', { params: { path: { id }, header: postHeader(key) }, body: { email } })),
    revokeOwner: async (id: string, userId: string) => empty(await client.DELETE('/admin/clubs/{id}/owners/{userId}', { params: { path: { id, userId } } })),
    revokeInvite: async (id: string, version: string) => empty(await client.DELETE('/admin/owner-invites/{id}', { params: { path: { id }, header: { 'If-Match': strongEtag(version) } } })),
    members: async (clubId: string, requests: boolean, q: string, cursor?: string, signal?: AbortSignal) => requests
      ? result(await client.GET('/clubs/{clubId}/membership-requests', { params: { path: { clubId }, query: { status: 'PENDING', cursor, limit: 25 } }, signal }))
      : result(await client.GET('/clubs/{clubId}/members', { params: { path: { clubId }, query: { query: q || undefined, cursor, limit: 25 } }, signal })),
    approve: async (row: Member) => result(await client.POST('/clubs/{clubId}/membership-requests/{id}/approve', { params: { path: { clubId: row.clubId, id: row.id }, header: { ...postHeader(), 'If-Match': strongEtag(row.version) } } })),
    reject: async (row: Member, reason: string) => result(await client.POST('/clubs/{clubId}/membership-requests/{id}/reject', { params: { path: { clubId: row.clubId, id: row.id }, header: { ...postHeader(), 'If-Match': strongEtag(row.version) } }, body: { reason: reason || null } })),
    remove: async (row: Member) => empty(await client.DELETE('/clubs/{clubId}/members/{userId}', { params: { path: { clubId: row.clubId, userId: row.userId }, header: { 'If-Match': strongEtag(row.version) } } })),
    wods: async (clubId: string, from: string, to: string, cursor?: string, signal?: AbortSignal) => result(await client.GET('/clubs/{clubId}/wods', { params: { path: { clubId }, query: { from, to, includeDrafts: true, cursor, limit: 50 } }, signal })),
    createWod: async (clubId: string, body: Model['WodWrite'], key?: string) => result(await client.POST('/clubs/{clubId}/wods', { params: { path: { clubId }, header: postHeader(key) }, body })),
    updateWod: async (row: Wod, body: Model['WodWrite']) => result(await client.PUT('/clubs/{clubId}/wods/{wodId}', { params: { path: { clubId: row.clubId, wodId: row.id }, header: { 'If-Match': strongEtag(row.version) } }, body })),
    deleteWod: async (row: Wod) => empty(await client.DELETE('/clubs/{clubId}/wods/{wodId}', { params: { path: { clubId: row.clubId, wodId: row.id }, header: { 'If-Match': strongEtag(row.version) } } })),
    publishWod: async (row: Wod) => result(await client.POST('/clubs/{clubId}/wods/{wodId}/publish', { params: { path: { clubId: row.clubId, wodId: row.id }, header: { ...postHeader(), 'If-Match': strongEtag(row.version) } } })),
    duplicateWod: async (row: Wod, date: string, key?: string) => result(await client.POST('/clubs/{clubId}/wods/{wodId}/duplicate', { params: { path: { clubId: row.clubId, wodId: row.id }, header: { ...postHeader(key), 'If-Match': strongEtag(row.version) } }, body: { date } })),
    users: async (q: string, cursor?: string, signal?: AbortSignal) => result(await client.GET('/admin/users', { params: { query: { query: q || undefined, cursor, limit: 25 } }, signal })),
    updateUser: async (user: User, body: { status?: User['status']; isPlatformAdmin?: boolean }) => result(await client.PATCH('/admin/users/{id}', { params: { path: { id: user.id }, header: { 'If-Match': strongEtag(user.version) } }, body })),
    audit: async (clubId?: string, from?: string, to?: string, cursor?: string, signal?: AbortSignal) => result(await client.GET('/admin/audit', { params: { query: { clubId, from, to, cursor, limit: 25 } }, signal })),
  };
}

export async function checkApi(baseUrl: string, signal?: AbortSignal): Promise<void> {
  let response: Response;
  try {
    response = await fetch(`${baseUrl}/meta`, { signal: signal ? AbortSignal.any([signal, AbortSignal.timeout(15000)]) : AbortSignal.timeout(15000), cache: 'no-store', headers: { Accept: 'application/json' } });
  } catch (error) {
    if (signal?.aborted) throw error;
    throw new ApiError('offline');
  }
  if (!response.ok || !response.headers.get('content-type')?.includes('application/json')) throw new ApiError('unavailable', response.status);
  const data: unknown = await response.json();
  if (typeof data !== 'object' || data === null || !('apiVersion' in data) || !('features' in data) ||
      typeof data.features !== 'object' || data.features === null || !('clubs' in data.features) || data.features.clubs !== true) {
    throw new ApiError('unavailable');
  }
}
