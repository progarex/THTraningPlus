import { beforeEach, afterEach, describe, it, expect, vi } from 'vitest';
import { cleanup, render, screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { Directory } from './Directory';
import { LocaleProvider } from './i18n';

const club = { id: 'club-public', name: 'Test public club', kind: 'CLUB', city: 'Madrid', country: 'ES', timeZone: 'Europe/Madrid', description: 'Public description' };
beforeEach(() => {
  localStorage.clear();
  HTMLDialogElement.prototype.showModal = vi.fn(function (this: HTMLDialogElement) { this.setAttribute('open', ''); });
  HTMLDialogElement.prototype.close = vi.fn(function (this: HTMLDialogElement) { this.removeAttribute('open'); });
});
afterEach(() => { cleanup(); vi.unstubAllGlobals(); });
function mount() {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } });
  render(<LocaleProvider><QueryClientProvider client={client}><Directory /></QueryClientProvider></LocaleProvider>);
}
describe('public directory client without identity', () => {
  it('fetches public list and details without sending an authorization header', async () => {
    const fetch = vi.fn().mockImplementation((request: Request) => Promise.resolve(new Response(JSON.stringify(
      new URL(request.url).pathname.endsWith('/clubs') ? { items: [club], nextCursor: null } : club,
    ), { headers: { 'content-type': 'application/json' } })));
    vi.stubGlobal('fetch', fetch);
    mount();
    expect(await screen.findByRole('heading', { name: 'Test public club', level: 2 })).toBeTruthy();
    await userEvent.click(screen.getByRole('button', { name: 'View details' }));
    await waitFor(() => expect(fetch).toHaveBeenCalledTimes(2));
    for (const call of fetch.mock.calls) expect((call[0] as Request).headers.has('authorization')).toBe(false);
    expect(screen.getByText(/Membership and management require secure sign-in/)).toBeTruthy();
  });
  it('uses the authoritative query parameter for server-side searches', async () => {
    const fetch = vi.fn().mockResolvedValue(new Response(JSON.stringify({ items: [], nextCursor: null }), { headers: { 'content-type': 'application/json' } }));
    vi.stubGlobal('fetch', fetch);
    mount();
    await screen.findByText('Nothing here yet');
    await userEvent.type(screen.getByRole('textbox', { name: 'Search' }), 'Madrid');
    await userEvent.click(screen.getByRole('button', { name: 'Search' }));
    await waitFor(() => expect(fetch).toHaveBeenCalledTimes(2));
    expect(new URL((fetch.mock.calls[1][0] as Request).url).searchParams.get('query')).toBe('Madrid');
    expect(new URL((fetch.mock.calls[1][0] as Request).url).searchParams.has('q')).toBe(false);
  });
  it('shows an explicit unavailable state, never a fake empty catalog', async () => {
    vi.stubGlobal('fetch', vi.fn().mockResolvedValue(new Response('not deployed', { status: 503 })));
    mount();
    expect((await screen.findByRole('alert')).textContent).toContain('unavailable');
    expect(screen.queryByText('Nothing here yet')).toBeNull();
  });
});
