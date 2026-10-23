import { useEffect, useState, useSyncExternalStore, type FormEvent } from 'react';
import { api as defaultApi, type Api } from './api';
import type { Self } from './models';
import { useLocale } from './locale';
import { DataState, ErrorNotice, Field, useResource } from './ui';
import { Admin } from './admin';
import { AccountPrivacy } from './privacy';
import { Owner } from './owner';

export function Preferences() {
  const { language, setLanguage, t, theme, toggleTheme } = useLocale();
  return <div className="preferences"><label><span className="sr-only">{t('Language', 'Idioma')}</span><select aria-label={t('Language', 'Idioma')} value={language} onChange={event => setLanguage(event.target.value === 'es' ? 'es' : 'en')}><option value="en">EN</option><option value="es">ES</option></select></label><button type="button" className="quiet" onClick={toggleTheme} aria-label={t('Switch color theme', 'Cambiar tema')} aria-pressed={theme === 'dark'}>{theme === 'dark' ? '☀' : '◐'}</button></div>;
}
export function App({ api = defaultApi }: { api?: Api }) {
  const session = useSyncExternalStore(api.subscribe, api.snapshot);
  const { t } = useLocale(); const [passwordUserId, setPasswordUserId] = useState<string | null>(null);
  useEffect(() => { void api.boot(); }, [api]);
  if (session.booting) return <main className="startup"><img src="/brand/app_icon_dark.svg" alt="" /><h1>OpenTraining+</h1><p role="status">{t('Starting up…', 'Iniciando…')}</p></main>;
  if (!session.user) return <Login api={api} notice={session.notice} />;
  if (session.user.mustChangePassword || passwordUserId === session.user.id) return <PasswordChange key={session.user.id} api={api} forced={session.user.mustChangePassword} onDone={() => setPasswordUserId(null)} />;
  return <Authenticated key={session.user.id} api={api} onPassword={() => setPasswordUserId(session.user!.id)} />;
}
function Login({ api, notice }: { api: Api; notice: string | null }) {
  const { t } = useLocale();
  const [busy, setBusy] = useState(false); const [error, setError] = useState<unknown>(null);
  async function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault(); const data = new FormData(event.currentTarget); setBusy(true); setError(null);
    try { await api.authenticate('login', { username: String(data.get('username')), password: String(data.get('password')) }); }
    catch (failure) { setError(failure); } finally { setBusy(false); }
  }
  return <div className="login-layout"><section className="login-story" aria-label="OpenTraining+"><img className="wordmark" src="/brand/lockup_horizontal_dark.svg" alt="OpenTraining+" /><div><p className="eyebrow">TRAIN TOGETHER. GO FURTHER.</p><h1>{t('Your club.\nYour next chapter.', 'Tu club.\nTu próximo reto.')}</h1><p>{t('A shared space for focused training. Connect with your club and make every session count.', 'Un espacio para entrenar con propósito. Conecta con tu club y haz que cada sesión cuente.')}</p></div><span className="story-bottom">OPEN TRAINING. REAL PROGRESS.</span></section>
    <section className="login-side"><header><span className="mobile-brand">OpenTraining<span>+</span></span><Preferences /></header><main className="login-form">
      <p className="eyebrow">{t('WELCOME TO YOUR TRAINING SPACE', 'BIENVENIDO A TU ESPACIO')}</p><h2>{t('Welcome back.', 'Qué bueno verte.')}</h2><p>{t('Sign in with your platform account.', 'Entra con tu cuenta de la plataforma.')}</p>
      <ErrorNotice error={error ?? notice} /><form onSubmit={submit}><fieldset disabled={busy}>
        <Field label={t('Platform username', 'Usuario de plataforma')} hint={t('3–30 letters, numbers, dots, underscores or hyphens.', '3–30 letras, números, puntos, guiones o guiones bajos.')}><input name="username" autoComplete="username" required pattern={'[A-Za-z0-9._\\-]{3,30}'} minLength={3} maxLength={30} autoCapitalize="none" spellCheck={false} /></Field>
        <Field label={t('Password', 'Contraseña')}><input name="password" type="password" autoComplete="current-password" minLength={1} maxLength={128} required /></Field>
        <button className="primary full" disabled={busy}>{busy ? t('Please wait…', 'Espera…') : t('Sign in', 'Iniciar sesión')} <span aria-hidden="true">→</span></button>
      </fieldset></form>
      <p className="security-note">{t('Your training belongs to you. Secure, simple, connected.', 'Tu entrenamiento te pertenece. Seguro, sencillo, conectado.')}</p>
    </main><footer>© {new Date().getFullYear()} OpenTraining+</footer></section></div>;
}
function PasswordChange({ api, forced, onDone }: { api: Api; forced: boolean; onDone: () => void }) {
  const { t } = useLocale(); const [busy, setBusy] = useState(false); const [error, setError] = useState<unknown>(null); const [mismatch, setMismatch] = useState(false);
  async function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault(); const data = new FormData(event.currentTarget);
    if (data.get('newPassword') !== data.get('confirmPassword')) { setMismatch(true); return; }
    setBusy(true); setMismatch(false); setError(null);
    try { await api.changePassword(String(data.get('currentPassword')), String(data.get('newPassword'))); onDone(); }
    catch (failure) { setError(failure); } finally { setBusy(false); }
  }
  return <div className="password-page"><header><span className="mobile-brand">OpenTraining<span>+</span></span><Preferences /></header><main className="panel password-panel"><p className="eyebrow">{t('ACCOUNT SECURITY', 'SEGURIDAD DE CUENTA')}</p><h1>{t('Make it yours.', 'Hazla tuya.')}</h1><p>{forced ? t('Before continuing, replace your temporary password. All club features remain locked until you do.', 'Antes de continuar, cambia tu contraseña temporal. Las funciones del club están bloqueadas hasta entonces.') : t('Choose a strong, unique password.', 'Elige una contraseña segura y única.')}</p><form onSubmit={submit}><fieldset disabled={busy}>
    <Field label={t('Current password', 'Contraseña actual')}><input type="password" name="currentPassword" autoComplete="current-password" required maxLength={128} /></Field>
    <Field label={t('New password', 'Nueva contraseña')} hint={t('10–128 characters, not a common password.', '10–128 caracteres, no una contraseña común.')}><input type="password" name="newPassword" autoComplete="new-password" minLength={10} maxLength={128} required /></Field>
    <Field label={t('Confirm new password', 'Confirmar nueva contraseña')}><input type="password" name="confirmPassword" autoComplete="new-password" minLength={10} maxLength={128} required aria-invalid={mismatch} /></Field>
    {mismatch && <p role="alert" className="notice error">{t('Passwords must match.', 'Las contraseñas deben coincidir.')}</p>}<ErrorNotice error={error} /><button className="primary full">{busy ? t('Saving…', 'Guardando…') : t('Change password', 'Cambiar contraseña')}</button>
    </fieldset></form><div className="form-actions">{!forced && <button disabled={busy} onClick={onDone}>{t('Cancel', 'Cancelar')}</button>}<button disabled={busy} onClick={() => void api.logout()}>{t('Sign out', 'Cerrar sesión')}</button></div></main></div>;
}
function Authenticated({ api, onPassword }: { api: Api; onPassword: () => void }) {
  const self = useResource(() => api.request<Self>('/me'), [api, api.snapshot().user?.mustChangePassword]);
  const { t } = useLocale();
  useEffect(() => { if (self.data) api.updateUser(self.data); }, [api, self.data]);
  return <div className="app-shell"><a className="skip-link" href="#content">{t('Skip to content', 'Ir al contenido')}</a><aside className="sidebar"><img className="wordmark" src="/brand/lockup_horizontal_dark.svg" alt="OpenTraining+" /><span className="eyebrow">{t('YOUR TRAINING SPACE', 'TU ESPACIO DE ENTRENAMIENTO')}</span><div className="sidebar-motif" aria-hidden="true">＋</div><div className="sidebar-bottom"><strong>{self.data?.displayName ?? api.snapshot().user?.displayName}</strong><small>{self.data?.role === 'ADMIN' ? t('Platform administrator', 'Administrador') : self.data?.role === 'CLUB_OWNER' ? t('Club owner', 'Propietario de club') : t('Member', 'Miembro')}</small><button className="sidebar-button" onClick={onPassword}>{t('Change password', 'Cambiar contraseña')}</button><button className="sidebar-button" onClick={() => void api.logout()}>{t('Sign out', 'Cerrar sesión')} →</button></div></aside>
    <div className="workspace"><header className="topbar"><span className="topbar-label">OpenTraining+ <span>/ {t('Workspace', 'Espacio de trabajo')}</span></span><Preferences /></header><main id="content" tabIndex={-1}><DataState loading={self.loading} error={self.error} retry={self.reload}>{self.data && (self.data.role === 'ADMIN' ? <Admin api={api} /> : self.data.role === 'CLUB_OWNER' ? <Owner api={api} self={self.data} reloadSelf={self.reload} /> : <section className="panel"><h1>{t('Use OpenTraining+ Android app', 'Usa la aplicación OpenTraining+ para Android')}</h1><p>{t('Club and training features are available in the Android app. Here you can change your password or sign out.', 'Las funciones de clubes y entrenamiento están disponibles en la aplicación Android. Aquí puedes cambiar tu contraseña o cerrar sesión.')}</p></section>)}</DataState>{self.data && <AccountPrivacy api={api} />}</main><footer><span>OpenTraining+</span><span>{t('Built for the work. Made for the community.', 'Para el esfuerzo. Para la comunidad.')}</span></footer></div></div>;
}
