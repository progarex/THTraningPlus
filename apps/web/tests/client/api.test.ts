import { afterEach, describe, expect, it, vi } from 'vitest';
import { Api } from '../../src/client/api';

const user = { id: 'one', username: 'owner', displayName: 'Owner', role: 'CLUB_OWNER', enabled: true, mustChangePassword: false, favouriteClubId: null, version: '1' };
const self = { ...user, memberships: [], ownedClubs: [], csrfToken: 'csrf-one' };
const json = (body: unknown, status = 200) => new Response(JSON.stringify(body), { status, headers: { 'Content-Type': 'application/json' } });
afterEach(() => vi.useRealTimers());

describe('cookie-only web transport', () => {
  it('sends an empty object for bodyless POST actions, but not GET or DELETE', async () => {
    const transport = vi.fn<typeof fetch>().mockResolvedValue(new Response(null, { status: 204 }));
    const api = new Api(transport);
    await api.write('/owner/request/approve', 'POST');
    await api.write('/owner/member/reset-password', 'POST');
    await api.write('/owner/item', 'DELETE');
    expect(transport.mock.calls.map(([, init]) => init?.body)).toEqual(['{}', '{}', undefined]);
  });
  it('deduplicates boot GET /me and attaches only CSRF to writes', async () => {
    const transport = vi.fn<typeof fetch>().mockImplementation(async () => json(self));
    const api = new Api(transport);
    await Promise.all([api.boot(), api.boot()]);
    expect(transport).toHaveBeenCalledTimes(1);
    expect(transport.mock.calls[0]?.[0]).toBe('/api/web/v1/me');
    transport.mockImplementation(async () => json({}));
    for (const method of ['POST', 'PUT', 'PATCH', 'DELETE']) await api.write('/owner/item', method, {});
    for (const [url, init] of transport.mock.calls) {
      expect(String(url)).toMatch(/^\/api\/web\/v1\//);
      expect(init?.credentials).toBe('same-origin');
      const headers = new Headers(init?.headers);
      expect(headers.has('Authorization')).toBe(false);
      expect(headers.has('X-OT-App-Key')).toBe(false);
      expect(headers.get('X-CSRF-Token')).toBe(init?.method ? self.csrfToken : null);
    }
  });
  it('bounds read-only cold-start retries and never retries failed mutations', async () => {
    vi.useFakeTimers();
    const transport = vi.fn<typeof fetch>().mockImplementation(async () => json({ code: 'DEPENDENCY_UNAVAILABLE' }, 503));
    const api = new Api(transport); const boot = api.boot();
    await vi.runAllTimersAsync(); await boot;
    expect(transport).toHaveBeenCalledTimes(3);
    expect(api.snapshot()).toMatchObject({ booting: false, notice: 'DEPENDENCY_UNAVAILABLE' });
    await expect(api.write('/owner/item', 'POST', {})).rejects.toMatchObject({ status: 503 });
    expect(transport).toHaveBeenCalledTimes(4);
  });
  it('expires locally on 401 without refreshing or replaying a mutation', async () => {
    const transport = vi.fn<typeof fetch>().mockResolvedValueOnce(json(self)).mockResolvedValue(json({ code: 'AUTHENTICATION_REQUIRED' }, 401));
    const api = new Api(transport); await api.boot();
    await expect(api.write('/owner/item', 'POST', {})).rejects.toMatchObject({ status: 401 });
    expect(api.snapshot()).toMatchObject({ user: null, notice: 'AUTHENTICATION_REQUIRED' });
    expect(transport).toHaveBeenCalledTimes(2);
  });
  it('surfaces CSRF failures without retrying or losing the current account', async () => {
    const transport = vi.fn<typeof fetch>().mockResolvedValueOnce(json(self)).mockImplementation(async () => json({ code: 'CSRF_INVALID' }, 403));
    const api = new Api(transport); await api.boot();
    await expect(api.write('/owner/item', 'DELETE')).rejects.toMatchObject({ status: 403, code: 'CSRF_INVALID' });
    expect(transport).toHaveBeenCalledTimes(2);
    expect(api.snapshot().user?.id).toBe(user.id);
  });
  it('accepts password-change session bindings and sends no Android client fields', async () => {
    const transport = vi.fn<typeof fetch>().mockResolvedValueOnce(json(self)).mockResolvedValueOnce(json({ user: { ...user, mustChangePassword: false }, csrfToken: 'updated-csrf' })).mockResolvedValue(new Response(null, { status: 204 }));
    const api = new Api(transport); await api.boot();
    await api.changePassword('old-password', 'new-password');
    await api.logout();
    expect(JSON.parse(String(transport.mock.calls[1]?.[1]?.body))).toEqual({ currentPassword: 'old-password', newPassword: 'new-password' });
    expect(new Headers(transport.mock.calls[2]?.[1]?.headers).get('X-CSRF-Token')).toBe('updated-csrf');
  });
  it('makes failed logout revocation explicit and clears the local account', async () => {
    const transport = vi.fn<typeof fetch>().mockResolvedValueOnce(json(self)).mockRejectedValue(new TypeError('offline'));
    const api = new Api(transport); await api.boot(); await api.logout();
    expect(api.snapshot()).toMatchObject({ user: null, notice: 'LOGOUT_UNCONFIRMED' });
    expect(transport).toHaveBeenCalledTimes(2);
  });
  it('rejects reads completing after an account switch', async () => {
    let finish!: (response: Response) => void;
    const transport = vi.fn<typeof fetch>().mockResolvedValueOnce(json(self)).mockImplementationOnce(() => new Promise(resolve => { finish = resolve; })).mockResolvedValue(json({ user: { ...user, id: 'two' }, csrfToken: 'csrf-two' }));
    const api = new Api(transport); await api.boot();
    const read = api.request('/owner/private');
    await api.authenticate('login', { username: 'another', password: 'password' });
    finish(json({ private: 'old account data' }));
    await expect(read).rejects.toMatchObject({ code: 'SESSION_CHANGED' });
    expect(api.snapshot().user?.id).toBe('two');
  });
  it('queues logout after an in-flight login with the resulting CSRF binding', async () => {
    let finish!: (response: Response) => void;
    const transport = vi.fn<typeof fetch>().mockImplementationOnce(() => new Promise(resolve => { finish = resolve; })).mockResolvedValue(new Response(null, { status: 204 }));
    const api = new Api(transport);
    const login = api.authenticate('login', { username: 'owner', password: 'password' }).catch(error => error);
    await Promise.resolve();
    const logout = api.logout();
    finish(json({ user, csrfToken: 'fresh-csrf' }));
    expect(await login).toMatchObject({ code: 'SESSION_CHANGED' });
    await logout;
    expect(transport.mock.calls[1]?.[0]).toBe('/api/web/v1/auth/logout');
    expect(new Headers(transport.mock.calls[1]?.[1]?.headers).get('X-CSRF-Token')).toBe('fresh-csrf');
    expect(api.snapshot().user).toBeNull();
  });
  it('does not let a queued logout invalidate a newer queued login', async () => {
    const transport = vi.fn<typeof fetch>().mockResolvedValueOnce(json(self)).mockResolvedValueOnce(new Response(null, { status: 204 })).mockResolvedValueOnce(json({ user: { ...user, id: 'two' }, csrfToken: 'csrf-two' }));
    const api = new Api(transport); await api.boot();
    const logout = api.logout();
    const login = api.authenticate('login', { username: 'another', password: 'password' });
    await Promise.all([logout, login]);
    expect(api.snapshot().user?.id).toBe('two');
    expect(transport.mock.calls.map(([url]) => url)).toEqual(['/api/web/v1/me', '/api/web/v1/auth/logout', '/api/web/v1/auth/login']);
  });
});
