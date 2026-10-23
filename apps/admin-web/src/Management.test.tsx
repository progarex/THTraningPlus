import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { cleanup, render, screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { ClubsScreen, MembersScreen } from './Management';
import { ProgrammingScreen } from './Programming';
import { LocaleProvider } from './i18n';
import { createApi, type Club, type Me } from './api';

const club: Club = { id: 'club-a', slug: 'club-a', name: 'Test club', kind: 'CLUB', city: 'Madrid', country: 'ES', timeZone: 'Europe/Madrid', description: '', isListed: true, joinPolicy: 'APPROVAL_REQUIRED', status: 'ACTIVE', version: 'club-version', cooldownDays: 7 };
const me: Me = { id: 'admin', displayName: 'Test admin', isPlatformAdmin: true, status: 'ACTIVE', createdAt: '2026-10-22T12:00:00Z', version: 'user-version', memberships: [], ownedClubs: [] };
const member = { id: 'request-a', clubId: club.id, userId: 'member-a', displayName: 'Test member', emailMasked: 'a***@e***.test', username: 'athlete', createdAt: '2026-10-22T12:00:00Z', version: 'member-version', status: 'PENDING' };
const api = createApi('https://example.test/api/v1', async () => 'test-token');
const json = (data: unknown, status = 200) => new Response(JSON.stringify(data), { status, headers: { 'content-type': 'application/json' } });
function renderWithQuery(children: React.ReactNode) {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false }, mutations: { retry: false } } });
  return render(<LocaleProvider><QueryClientProvider client={client}>{children}</QueryClientProvider></LocaleProvider>);
}
beforeEach(() => {
  localStorage.clear();
  HTMLDialogElement.prototype.showModal = vi.fn(function (this: HTMLDialogElement) { this.setAttribute('open', ''); });
  HTMLDialogElement.prototype.close = vi.fn(function (this: HTMLDialogElement) { this.removeAttribute('open'); });
});
afterEach(() => { cleanup(); vi.unstubAllGlobals(); });

describe('management component workflows with synthetic responses, not real backend tests', () => {
  it('creates a club only after a real client POST resolves', async () => {
    const fetch = vi.fn().mockImplementation((request: Request) => Promise.resolve(
      request.method === 'POST' ? json(club, 201) : json({ items: [], nextCursor: null }),
    ));
    vi.stubGlobal('fetch', fetch);
    renderWithQuery(<ClubsScreen api={api} user={me} onSelect={() => {}} />);
    await userEvent.click(screen.getByRole('button', { name: 'New club' }));
    await userEvent.type(screen.getByLabelText('Name'), 'Test club');
    await userEvent.type(screen.getByLabelText('URL slug'), 'test-club');
    await userEvent.type(screen.getByLabelText('City'), 'Madrid');
    await userEvent.click(screen.getByRole('button', { name: 'Create' }));
    await waitFor(() => expect(fetch.mock.calls.some(call => (call[0] as Request).method === 'POST')).toBe(true));
    const request = fetch.mock.calls.map(call => call[0] as Request).find(request => request.method === 'POST')!;
    expect(await request.clone().json()).toMatchObject({ slug: 'test-club', name: 'Test club', country: 'ES', timeZone: 'Europe/Madrid' });
  });
  it('keeps a failed club form open with explicit error and original input', async () => {
    const fetch = vi.fn().mockImplementation((request: Request) => Promise.resolve(request.method === 'POST'
      ? json({ code: 'CONFLICT', traceId: 'test-reference' }, 409) : json({ items: [], nextCursor: null })));
    vi.stubGlobal('fetch', fetch);
    renderWithQuery(<ClubsScreen api={api} user={me} onSelect={() => {}} />);
    await userEvent.click(screen.getByRole('button', { name: 'New club' }));
    await userEvent.type(screen.getByLabelText('Name'), 'Keep this');
    await userEvent.type(screen.getByLabelText('URL slug'), 'keep-this');
    await userEvent.type(screen.getByLabelText('City'), 'Madrid');
    await userEvent.click(screen.getByRole('button', { name: 'Create' }));
    await waitFor(() => expect(screen.getByRole('alert').textContent).toContain('Request failed'));
    expect((screen.getByLabelText('Name') as HTMLInputElement).value).toBe('Keep this');
    await userEvent.click(screen.getByRole('button', { name: 'Create' }));
    await waitFor(() => expect(fetch.mock.calls.filter(call => (call[0] as Request).method === 'POST')).toHaveLength(2));
    const posts = fetch.mock.calls.map(call => call[0] as Request).filter(request => request.method === 'POST');
    expect(posts[1].headers.get('idempotency-key')).toBe(posts[0].headers.get('idempotency-key'));
    await userEvent.type(screen.getByLabelText('Name'), ' changed');
    await userEvent.click(screen.getByRole('button', { name: 'Create' }));
    await waitFor(() => expect(fetch.mock.calls.filter(call => (call[0] as Request).method === 'POST')).toHaveLength(3));
    const changed = fetch.mock.calls.map(call => call[0] as Request).filter(request => request.method === 'POST')[2];
    expect(changed.headers.get('idempotency-key')).not.toBe(posts[0].headers.get('idempotency-key'));
  });
  it('requires confirmation before approval and sends both concurrency headers', async () => {
    const fetch = vi.fn().mockImplementation((request: Request) => Promise.resolve(request.method === 'POST' ? json({ ...member, status: 'APPROVED' }) : json({ items: [member], nextCursor: null })));
    vi.stubGlobal('fetch', fetch);
    renderWithQuery(<MembersScreen api={api} club={club} />);
    await userEvent.click(await screen.findByRole('button', { name: 'Approve' }));
    expect(fetch.mock.calls.some(call => (call[0] as Request).method === 'POST')).toBe(false);
    await userEvent.click(screen.getByRole('button', { name: 'Confirm' }));
    await waitFor(() => expect(fetch.mock.calls.some(call => (call[0] as Request).method === 'POST')).toBe(true));
    const request = fetch.mock.calls.map(call => call[0] as Request).find(request => request.method === 'POST')!;
    expect(request.url).toContain('/clubs/club-a/membership-requests/request-a/approve');
    expect(request.headers.get('if-match')).toBe('"member-version"');
    expect(request.headers.get('idempotency-key')).toBeTruthy();
  });
  it('creates a WOD from the shared library with a valid typed prescription', async () => {
    const fetch = vi.fn().mockImplementation((request: Request) => Promise.resolve(request.method === 'POST' ? json({ id: 'wod-a' }, 201) : json({ items: [], nextCursor: null })));
    vi.stubGlobal('fetch', fetch);
    renderWithQuery(<ProgrammingScreen api={api} club={club} />);
    await userEvent.click(screen.getByRole('button', { name: 'New workout' }));
    const picker = screen.getByRole('combobox', { name: 'Choose a workout' });
    const first = picker.querySelectorAll('option')[1].value;
    await userEvent.selectOptions(picker, first);
    await userEvent.click(screen.getByRole('button', { name: 'Create' }));
    await waitFor(() => expect(fetch.mock.calls.some(call => (call[0] as Request).method === 'POST')).toBe(true));
    const request = fetch.mock.calls.map(call => call[0] as Request).find(request => request.method === 'POST')!;
    expect(await request.clone().json()).toMatchObject({ status: 'DRAFT', track: 'WOD', workoutJson: { id: first } });
  });
  it('does not issue writes for malformed prescription JSON', async () => {
    const fetch = vi.fn().mockResolvedValue(json({ items: [], nextCursor: null }));
    vi.stubGlobal('fetch', fetch);
    renderWithQuery(<ProgrammingScreen api={api} club={club} />);
    await userEvent.click(screen.getByRole('button', { name: 'New workout' }));
    await userEvent.type(screen.getByLabelText('Title'), 'Invalid workout');
    await userEvent.type(screen.getByLabelText('Workout prescription (JSON)'), 'invalid');
    await userEvent.click(screen.getByRole('button', { name: 'Create' }));
    expect(screen.getByRole('alert').textContent).toContain('shared schema');
    expect(fetch.mock.calls.some(call => (call[0] as Request).method !== 'GET')).toBe(false);
  });
});
