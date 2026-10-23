import { beforeEach, afterEach, describe, it, expect, vi } from 'vitest';
import { cleanup, render, screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { PasswordSession, useSession } from './auth';
import { LocaleProvider } from './i18n';

const token = 't'.repeat(43);
const response = () => new Response(JSON.stringify({
  accessToken: token, tokenType: 'Bearer', expiresAt: new Date(Date.now() + 600_000).toISOString(),
  userId: '10000000-0000-4000-8000-000000000001', username: 'athlete',
}), { headers: { 'content-type': 'application/json' } });
beforeEach(() => {
  localStorage.clear(); sessionStorage.clear();
  HTMLDialogElement.prototype.showModal = vi.fn(function (this: HTMLDialogElement) { this.setAttribute('open', ''); });
  HTMLDialogElement.prototype.close = vi.fn(function (this: HTMLDialogElement) { this.removeAttribute('open'); });
});
afterEach(() => { cleanup(); vi.unstubAllGlobals(); });
function Harness() {
  const session = useSession();
  return <><span>{session.signedIn ? session.username : 'signed-out'}</span>
    <button onClick={() => void session.signIn()}>Open login</button>
    <button onClick={() => void session.signOut()}>Logout</button>
    <button onClick={() => void session.api?.me().catch(() => {})}>Protected</button></>;
}
function mount() { return render(<LocaleProvider><PasswordSession><Harness /></PasswordSession></LocaleProvider>); }
async function fillLogin() {
  await userEvent.click(screen.getByRole('button', { name: 'Open login' }));
  await userEvent.type(screen.getByLabelText('Username'), 'athlete');
  await userEvent.type(screen.getByLabelText('Password'), 'test passphrase only');
}
describe('database password sessions', () => {
  it('logs in using the real endpoint, clears the password and stores no credentials or tokens', async () => {
    let complete: (value: Response) => void = () => { throw new Error('Request not started'); };
    const fetch = vi.fn().mockImplementation(() => new Promise<Response>(resolve => { complete = resolve; }));
    vi.stubGlobal('fetch', fetch);
    mount(); await fillLogin();
    await userEvent.click(screen.getByRole('button', { name: 'Sign in' }));
    expect((screen.getByLabelText('Password') as HTMLInputElement).value).toBe('');
    const request: Request = fetch.mock.calls[0][0];
    expect(new URL(request.url).pathname).toBe('/api/v1/auth/login');
    expect(request.headers.has('authorization')).toBe(false);
    expect(request.headers.has('idempotency-key')).toBe(false);
    expect(await request.json()).toEqual({ username: 'athlete', password: 'test passphrase only' });
    complete(response());
    expect(await screen.findByText('athlete')).toBeTruthy();
    expect(JSON.stringify(localStorage)).not.toContain(token);
    expect(JSON.stringify(sessionStorage)).not.toContain(token);
    expect(JSON.stringify(localStorage)).not.toContain('test passphrase only');
  });
  it('registers only the allowed ordinary-account fields', async () => {
    const fetch = vi.fn().mockResolvedValue(response()); vi.stubGlobal('fetch', fetch);
    mount(); await fillLogin();
    await userEvent.click(screen.getByRole('button', { name: 'Create account' }));
    await userEvent.type(screen.getByLabelText('Name'), 'Test Athlete');
    await userEvent.type(screen.getByLabelText('Password'), 'test passphrase only');
    await userEvent.click(screen.getByRole('button', { name: 'Create account' }));
    expect(await screen.findByText('athlete')).toBeTruthy();
    const request: Request = fetch.mock.calls[0][0];
    expect(new URL(request.url).pathname).toBe('/api/v1/auth/register');
    expect(Object.keys(await request.json()).sort()).toEqual(['displayName', 'password', 'username']);
  });
  it('uses generic credential errors and retains no failed password', async () => {
    vi.stubGlobal('fetch', vi.fn().mockResolvedValue(new Response(JSON.stringify({ code: 'INVALID_CREDENTIALS', traceId: 'safe-id' }), { status: 401, headers: { 'content-type': 'application/problem+json' } })));
    mount(); await fillLogin();
    await userEvent.click(screen.getByRole('button', { name: 'Sign in' }));
    expect((await screen.findByRole('alert')).textContent).toContain('Username or password is incorrect');
    expect((screen.getByLabelText('Password') as HTMLInputElement).value).toBe('');
    expect(screen.getByText('signed-out')).toBeTruthy();
  });
  it('revokes the server session on logout and clears the local session', async () => {
    const fetch = vi.fn().mockResolvedValueOnce(response()).mockResolvedValueOnce(new Response(null, { status: 204 }));
    vi.stubGlobal('fetch', fetch);
    mount(); await fillLogin(); await userEvent.click(screen.getByRole('button', { name: 'Sign in' }));
    await screen.findByText('athlete');
    await userEvent.click(screen.getByRole('button', { name: 'Logout' }));
    expect(screen.getByText('signed-out')).toBeTruthy();
    await waitFor(() => expect(fetch).toHaveBeenCalledTimes(2));
    expect(new URL((fetch.mock.calls[1][0] as Request).url).pathname).toBe('/api/v1/auth/logout');
    expect((fetch.mock.calls[1][0] as Request).headers.has('authorization')).toBe(true);
  });
  it('invalidates a rejected session instead of retrying a protected call', async () => {
    const fetch = vi.fn().mockResolvedValueOnce(response()).mockResolvedValueOnce(new Response(JSON.stringify({ code: 'SESSION_EXPIRED' }), { status: 401, headers: { 'content-type': 'application/problem+json' } }));
    vi.stubGlobal('fetch', fetch);
    mount(); await fillLogin(); await userEvent.click(screen.getByRole('button', { name: 'Sign in' }));
    await screen.findByText('athlete');
    await userEvent.click(screen.getByRole('button', { name: 'Protected' }));
    expect(await screen.findByText('signed-out')).toBeTruthy();
    expect((await screen.findByRole('alert')).textContent).toContain('session has expired');
    expect(fetch).toHaveBeenCalledTimes(2);
  });
});
