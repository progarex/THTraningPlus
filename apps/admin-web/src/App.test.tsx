import { afterEach, beforeEach, describe, it, expect, vi } from 'vitest';
import { cleanup, render, screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { LocaleProvider } from './i18n';
import { PasswordSession } from './auth';
import { App } from './App';

beforeEach(() => { localStorage.clear(); window.location.hash = ''; });
afterEach(() => { cleanup(); vi.unstubAllGlobals(); });
function renderApp() { return render(<LocaleProvider><PasswordSession><App /></PasswordSession></LocaleProvider>); }
describe('deployed password workspace', () => {
  it('offers real password sign-in without presenting fake private records', () => {
    renderApp();
    expect(screen.getByRole('button', { name: 'Sign in' }).hasAttribute('disabled')).toBe(false);
    expect(screen.getByText(/Use your username and password/)).toBeTruthy();
    expect(screen.getByRole('heading', { name: 'Built for the people who build stronger communities.' })).toBeTruthy();
    expect(screen.queryByRole('table')).toBeNull();
  });
  it('switches to Spanish and remembers the preference', async () => {
    renderApp();
    await userEvent.selectOptions(screen.getByRole('combobox', { name: 'Language' }), 'es');
    expect(screen.getByRole('heading', { name: 'Tu comunidad de entrenamiento, conectada.' })).toBeTruthy();
    expect(document.documentElement.lang).toBe('es');
    expect(localStorage.getItem('ot-admin-language')).toBe('es');
  });
  it('switches theme and remembers the preference', async () => {
    renderApp();
    await userEvent.click(screen.getByRole('button', { name: 'Change colour theme' }));
    expect(document.documentElement.dataset.theme).toBe('dark');
    expect(localStorage.getItem('ot-admin-theme')).toBe('dark');
  });
  it('reports unavailable metadata instead of presenting a connected admin', async () => {
    window.location.hash = 'setup';
    vi.stubGlobal('fetch', vi.fn().mockResolvedValue(new Response('not deployed', { status: 404 })));
    renderApp();
    await userEvent.click(screen.getByRole('button', { name: 'Check connection' }));
    await waitFor(() => expect(screen.getByRole('alert').textContent).toContain('unavailable'));
    expect(screen.getByText('Unavailable')).toBeTruthy();
  });
  it('restores a deep-linked section and offers connection details', () => {
    window.location.hash = 'wods'; renderApp();
    expect(screen.getByRole('heading', { name: 'Programming', level: 1 })).toBeTruthy();
    expect(screen.getByRole('link', { name: 'View connection details' })).toBeTruthy();
  });
});
