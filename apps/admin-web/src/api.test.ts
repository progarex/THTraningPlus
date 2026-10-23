import { describe, it, expect, vi, afterEach } from 'vitest';
import { ApiError, checkApi, createApi, strongEtag } from './api';

const base = 'https://example.test/api/v1';
const json = (data: unknown, status = 200, headers = {}) => new Response(JSON.stringify(data), { status, headers: { 'content-type': 'application/json', ...headers } });
afterEach(() => vi.unstubAllGlobals());

describe('contract client boundary', () => {
  it('does not mistake hosting HTML for a working API', async () => {
    vi.stubGlobal('fetch', vi.fn().mockResolvedValue(new Response('<h1>Welcome</h1>', { headers: { 'content-type': 'text/html' } })));
    await expect(checkApi(base)).rejects.toMatchObject({ kind: 'unavailable' });
  });
  it('requires clubs to be actually enabled', async () => {
    vi.stubGlobal('fetch', vi.fn().mockResolvedValue(json({ apiVersion: '1', features: { clubs: false } })));
    await expect(checkApi(base)).rejects.toBeInstanceOf(ApiError);
  });
  it('accepts a real enabled meta response', async () => {
    vi.stubGlobal('fetch', vi.fn().mockResolvedValue(json({ apiVersion: '1', minimumAppVersion: 1, features: { clubs: true } })));
    await expect(checkApi(base)).resolves.toBeUndefined();
  });
  it('sends bearer, correct path and no-store on protected reads', async () => {
    const fetch = vi.fn().mockResolvedValue(json({ items: [], nextCursor: null }));
    vi.stubGlobal('fetch', fetch);
    await createApi(base, async () => 'test-token').clubs(true, 'test', undefined);
    const request: Request = fetch.mock.calls[0][0];
    expect(request.url).toBe(`${base}/admin/clubs?query=test&limit=25`);
    expect(request.headers.get('authorization')).toBe('Bearer test-token');
    expect(request.cache).toBe('no-store');
  });
  it('fails before sending a protected request when no token exists', async () => {
    const fetch = vi.fn(); vi.stubGlobal('fetch', fetch);
    await expect(createApi(base, async () => '').me()).rejects.toMatchObject({ status: 401 });
    expect(fetch).not.toHaveBeenCalled();
  });
  it('preserves conflict/support references without echoing server detail/PII', async () => {
    vi.stubGlobal('fetch', vi.fn().mockResolvedValue(json({ code: 'VERSION_MISMATCH', traceId: 'safe-trace', detail: 'private server information' }, 412)));
    await expect(createApi(base, async () => 'test').me()).rejects.toMatchObject({ kind: 'conflict', reference: 'safe-trace', message: 'conflict' });
  });
  it('surfaces network errors, never empty success', async () => {
    vi.stubGlobal('fetch', vi.fn().mockRejectedValue(new TypeError('network')));
    await expect(createApi(base, async () => 'test').me()).rejects.toMatchObject({ kind: 'offline' });
  });
  it('adds a unique receipt key to POST and exact precondition to invite revocation', async () => {
    const fetch = vi.fn().mockResolvedValueOnce(json({ status: 'INVITE_QUEUED', clubId: 'club' }, 201))
      .mockResolvedValueOnce(new Response(null, { status: 204 }));
    vi.stubGlobal('fetch', fetch);
    const api = createApi(base, async () => 'test');
    await api.grantOwner('club', 'test@example.test');
    expect((fetch.mock.calls[0][0] as Request).headers.get('idempotency-key')).toMatch(/^[a-f0-9-]{36}$/);
    await api.revokeInvite('invite', 'rowversion');
    expect((fetch.mock.calls[1][0] as Request).headers.get('if-match')).toBe('"rowversion"');
  });
  it('does not accept a successful status without the promised body', async () => {
    vi.stubGlobal('fetch', vi.fn().mockResolvedValue(new Response(null, { status: 204 })));
    await expect(createApi(base, async () => 'test').me()).rejects.toMatchObject({ kind: 'unknown' });
  });
  it('validates strong rowversion ETags', () => {
    expect(strongEtag('AAAAAA==')).toBe('"AAAAAA=="');
    expect(() => strongEtag('W/"unsafe"')).toThrow();
    expect(() => strongEtag('')).toThrow();
  });
});
