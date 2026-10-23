import '@testing-library/jest-dom/vitest';
import { afterEach, expect, it, vi } from 'vitest';
import { cleanup, render, screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { Api } from '../../src/client/api';
import { App } from '../../src/client/App';
import { Admin, AdminAppKeys, AdminStatusSettings } from '../../src/client/admin';
import { LocaleProvider } from '../../src/client/locale';

const user = { id: 'member-one', username: 'member', displayName: 'Member One', role: 'MEMBER', enabled: true, mustChangePassword: false, favouriteClubId: null, version: '1' };
const self = { ...user, memberships: [], ownedClubs: [], csrfToken: 'csrf-one' };
const key = { id: 'key-one', label: 'Android production', status: 'ACTIVE', createdAt: '2026-10-23T06:00:00Z', revokedAt: null, lastUsedAt: null };
const json = (body: unknown, status = 200) => new Response(JSON.stringify(body), { status, headers: { 'Content-Type': 'application/json' } });
afterEach(() => { cleanup(); localStorage.clear(); sessionStorage.clear(); });

it('has login only, no web registration', async () => {
  const transport = vi.fn<typeof fetch>().mockResolvedValue(json({ code: 'AUTHENTICATION_REQUIRED' }, 401));
  render(<LocaleProvider><App api={new Api(transport)} /></LocaleProvider>);
  expect(await screen.findByRole('button', { name: /Sign in/ })).toBeInTheDocument();
  expect(screen.queryByText('Create account')).not.toBeInTheDocument();
  expect(transport.mock.calls.map(([url]) => url)).toEqual(['/api/web/v1/me']);
  const username = screen.getByRole('textbox', { name: /Platform username/ }) as HTMLInputElement;
  expect(() => new RegExp(username.pattern, 'v')).not.toThrow();
  username.value = 'owner.name_-99';
  expect(username.validity.patternMismatch).toBe(false);
  username.value = 'owner+invalid';
  expect(username.validity.patternMismatch).toBe(true);
});
it('validates owner usernames with a Unicode-sets-compatible HTML pattern', async () => {
  const events = userEvent.setup();
  const transport = vi.fn<typeof fetch>().mockImplementation(async () => json({ items: [], nextCursor: null }));
  render(<LocaleProvider><Admin api={new Api(transport)} /></LocaleProvider>);
  await events.click(screen.getByRole('button', { name: 'Owners' }));
  await events.click(screen.getByRole('button', { name: /Create owner/ }));
  const dialog = await screen.findByRole('dialog');
  const username = within(dialog).getByRole('textbox', { name: 'Platform username' }) as HTMLInputElement;
  expect(() => new RegExp(username.pattern, 'v')).not.toThrow();
  username.value = 'owner.name_-99';
  expect(username.validity.patternMismatch).toBe(false);
  username.value = 'owner/invalid';
  expect(username.validity.patternMismatch).toBe(true);
  expect(transport.mock.calls.some(([, init]) => init?.method === 'POST')).toBe(false);
});
it('shows member guidance in EN/ES without club requests or management', async () => {
  const events = userEvent.setup();
  const transport = vi.fn<typeof fetch>().mockImplementation(async () => json(self));
  render(<LocaleProvider><App api={new Api(transport)} /></LocaleProvider>);
  expect(await screen.findByRole('heading', { name: 'Use OpenTraining+ Android app' })).toBeInTheDocument();
  expect(screen.getByRole('button', { name: 'Change password' })).toBeInTheDocument();
  await events.selectOptions(screen.getByRole('combobox', { name: 'Language' }), 'es');
  expect(screen.getByRole('heading', { name: 'Usa la aplicación OpenTraining+ para Android' })).toBeInTheDocument();
  expect(screen.getByRole('button', { name: /Cerrar sesión/ })).toBeInTheDocument();
  expect(transport.mock.calls.every(([url]) => url === '/api/web/v1/me')).toBe(true);
});
it('locks forced password-change users out of business screens', async () => {
  const transport = vi.fn<typeof fetch>().mockResolvedValue(json({ ...self, mustChangePassword: true }));
  render(<LocaleProvider><App api={new Api(transport)} /></LocaleProvider>);
  expect(await screen.findByLabelText('Current password')).toBeInTheDocument();
  expect(screen.queryByRole('heading', { name: 'Use OpenTraining+ Android app' })).not.toBeInTheDocument();
  expect(transport).toHaveBeenCalledTimes(1);
});
it('registers an Android-generated key without storing or echoing it, and confirms revocation', async () => {
  const events = userEvent.setup(); const plaintext = 'A'.repeat(43);
  const log = vi.spyOn(console, 'log').mockImplementation(() => undefined);
  const stored = vi.spyOn(Storage.prototype, 'setItem');
  let created = false;
  const transport = vi.fn<typeof fetch>().mockImplementation(async (url, init) => {
    if (String(url).endsWith('/revoke')) return json({ ...key, status: 'REVOKED' });
    if (init?.method === 'POST') { created = true; return json(key, 201); }
    return json({ items: created ? [key] : [], nextCursor: null });
  });
  render(<LocaleProvider><AdminAppKeys api={new Api(transport)} /></LocaleProvider>);
  await screen.findByText('Nothing here yet');
  await events.type(screen.getByLabelText('Release label'), key.label);
  await events.type(screen.getByLabelText('Android build key'), plaintext);
  await events.click(screen.getByRole('button', { name: 'Register build key' }));
  await screen.findByRole('button', { name: 'Revoke' });
  expect(screen.queryByText(plaintext)).not.toBeInTheDocument();
  expect(JSON.stringify(stored.mock.calls)).not.toContain(plaintext);
  expect(JSON.stringify(log.mock.calls)).not.toContain(plaintext);
  const registration = transport.mock.calls.find(([url]) => String(url).endsWith('/register'));
  expect(JSON.parse(String(registration?.[1]?.body))).toEqual({ label: key.label, key: plaintext });
  expect(screen.getByLabelText('Android build key')).toHaveValue('');
  await events.click(screen.getByRole('button', { name: 'Revoke' }));
  expect(transport.mock.calls.some(([url]) => String(url).endsWith('/revoke'))).toBe(false);
  const confirm = await screen.findByRole('dialog');
  expect(within(confirm).getByText(/lose online access/)).toBeInTheDocument();
  await events.click(within(confirm).getByRole('button', { name: 'Confirm' }));
  await waitFor(() => expect(transport.mock.calls.some(([url, init]) => String(url).endsWith('/revoke') && init?.method === 'POST')).toBe(true));
});
it('edits status settings using the frozen DTO', async () => {
  const events = userEvent.setup();
  const transport = vi.fn<typeof fetch>().mockImplementation(async () => json({ minAppVersion: '1.0.0', features: { clubs: true } }));
  render(<LocaleProvider><AdminStatusSettings api={new Api(transport)} /></LocaleProvider>);
  const input = await screen.findByLabelText('Minimum app version');
  await events.clear(input); await events.type(input, '2.0.0');
  await events.click(screen.getByLabelText('Enable clubs'));
  await events.click(screen.getByRole('button', { name: 'Save settings' }));
  expect(await screen.findByText('Settings saved.')).toBeInTheDocument();
  const write = transport.mock.calls.find(([, init]) => init?.method === 'PUT');
  expect(write?.[0]).toBe('/api/web/v1/admin/status-settings');
  expect(JSON.parse(String(write?.[1]?.body))).toEqual({ minAppVersion: '2.0.0', features: { clubs: false } });
});
it('supports manual Android cache refresh after automatic startup loading', async () => {
  const events = userEvent.setup();
  const transport = vi.fn<typeof fetch>().mockImplementation(async (url) => String(url).endsWith('/refresh') ? new Response(null, { status: 204 }) : json({ items: [], nextCursor: null }));
  render(<LocaleProvider><AdminAppKeys api={new Api(transport)} /></LocaleProvider>);
  await screen.findByText('Nothing here yet');
  expect(transport.mock.calls.some(([url]) => String(url).endsWith('/refresh'))).toBe(false);
  expect(screen.getByText(/loads automatically at startup/)).toBeInTheDocument();
  await events.click(screen.getByRole('button', { name: 'Refresh Android configuration cache' }));
  expect(await screen.findByRole('status')).toHaveTextContent('Android configuration cache refreshed.');
  const write = transport.mock.calls.find(([url]) => String(url).endsWith('/refresh'));
  expect(write?.[1]?.method).toBe('POST');
  expect(JSON.parse(String(write?.[1]?.body))).toEqual({});
});

it('exports a member JSON download and requires explicit confirmation before deleting and clearing the session', async () => {
  const events = userEvent.setup();
  const transport = vi.fn<typeof fetch>().mockImplementation(async (url, init) => init?.method === 'DELETE' ? new Response(null, { status: 204 }) : String(url).endsWith('/export') ? json({ user }) : json(self));
  const create = vi.fn(() => 'blob:test-export'), revoke = vi.fn();
  const oldCreate = URL.createObjectURL, oldRevoke = URL.revokeObjectURL;
  URL.createObjectURL = create; URL.revokeObjectURL = revoke;
  const click = vi.spyOn(HTMLAnchorElement.prototype, 'click').mockImplementation(() => undefined);
  try {
    render(<LocaleProvider><App api={new Api(transport)} /></LocaleProvider>);
    await screen.findByRole('heading', { name: 'Your personal data' });
    await events.click(screen.getByRole('button', { name: 'Export personal data' }));
    await waitFor(() => expect(create).toHaveBeenCalledOnce());
    expect(click).toHaveBeenCalledOnce();
    expect(screen.getByRole('button', { name: 'Delete account permanently' })).toBeDisabled();
    await events.type(screen.getByRole('textbox', { name: 'Type DELETE to confirm account deletion' }), 'DELETE');
    await events.click(screen.getByRole('button', { name: 'Delete account permanently' }));
    await screen.findByRole('button', { name: /Sign in/ });
    const removed = transport.mock.calls.find(([, init]) => init?.method === 'DELETE')!;
    expect(removed[0]).toBe('/api/web/v1/me');
    expect(JSON.parse(String(removed[1]?.body))).toEqual({ confirmation: 'DELETE' });
    expect(new Headers(removed[1]?.headers).get('If-Match')).toBe('"1"');
    expect(new Headers(removed[1]?.headers).get('X-CSRF-Token')).toBe('csrf-one');
  } finally { URL.createObjectURL = oldCreate; URL.revokeObjectURL = oldRevoke; click.mockRestore(); }
});

it('admin selects pending drafts and confirms a versioned bulk approval', async () => {
  const events = userEvent.setup();
  const draft = { id: 'draft-one', title: 'Draft one', date: '2026-10-23', version: 'draft-version' };
  const transport = vi.fn<typeof fetch>().mockImplementation(async (url, init) => String(url).endsWith('/pending') ? json({ items: [draft], nextCursor: null }) : init?.method === 'POST' ? json({ approved: 1 }) : json({ items: [], nextCursor: null }));
  render(<LocaleProvider><Admin api={new Api(transport)} /></LocaleProvider>);
  await events.click(screen.getByRole('button', { name: 'Library approval' }));
  await events.click(await screen.findByRole('checkbox', { name: /Draft one/ }));
  await events.click(screen.getByRole('button', { name: 'Approve selected workouts' }));
  await events.click(within(await screen.findByRole('dialog')).getByRole('button', { name: 'Confirm' }));
  await waitFor(() => expect(transport.mock.calls.some(([url]) => String(url).endsWith('/approve'))).toBe(true));
  const approved = transport.mock.calls.find(([url]) => String(url).endsWith('/approve'))!;
  expect(JSON.parse(String(approved[1]?.body))).toEqual({ items: [{ id: 'draft-one', version: 'draft-version' }] });
});
