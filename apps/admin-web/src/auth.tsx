import { createContext, useContext, useEffect, useMemo, useRef, useState, type ReactNode } from 'react';
import { ApiError, createApi, createPasswordApi, type Api, type Model } from './api';
import { config } from './config';
import { useLocale } from './i18n';
import { ErrorNotice, Field, Modal } from './ui';

type Session = {
  accountKey: string;
  api: Api | null;
  signedIn: boolean;
  username?: string;
  signIn: () => Promise<void>;
  signOut: () => Promise<void>;
};
const SessionContext = createContext<Session>({
  accountKey: 'signed-out', api: null, signedIn: false,
  signIn: async () => { throw new Error('Session provider is unavailable.'); },
  signOut: async () => {},
});

export function PasswordSession({ children }: { children: ReactNode }) {
  const { t } = useLocale();
  const [session, setSession] = useState<Model['PasswordSession'] | null>(null);
  const [accountKey, setAccountKey] = useState('signed-out');
  const current = useRef(session);
  current.current = session;
  const [dialogOpen, setDialogOpen] = useState(false);
  const [notice, setNotice] = useState<unknown>(null);
  const passwords = useMemo(() => createPasswordApi(config.apiUrl), []);
  const api = useMemo(() => {
    if (!session) return null;
    const invalidate = () => {
      if (current.current?.accessToken === session.accessToken) {
        current.current = null;
        setSession(null);
        setAccountKey('signed-out');
        setNotice(new ApiError('sessionExpired', 401));
      }
    };
    return createApi(config.apiUrl, async () => {
      if (current.current?.accessToken !== session.accessToken || Date.parse(session.expiresAt) <= Date.now()) {
        invalidate();
        throw new ApiError('sessionExpired', 401);
      }
      return session.accessToken;
    }, invalidate);
  }, [session]);
  useEffect(() => {
    if (!session) return;
    const timer = window.setTimeout(() => {
      if (current.current?.accessToken !== session.accessToken) return;
      current.current = null;
      setSession(null);
      setAccountKey('signed-out');
      setNotice(new ApiError('sessionExpired', 401));
    }, Math.max(0, Date.parse(session.expiresAt) - Date.now()));
    return () => window.clearTimeout(timer);
  }, [session]);
  async function logout() {
    const token = current.current?.accessToken;
    current.current = null;
    setSession(null);
    setAccountKey('signed-out');
    setNotice(null);
    if (token) {
      try { await passwords.logout(token); }
      catch (error) { setNotice(error); }
    }
  }
  return <SessionContext.Provider value={{
    accountKey,
    api, signedIn: Boolean(session), username: session?.username,
    signIn: async () => { setNotice(null); setDialogOpen(true); },
    signOut: logout,
  }}>
    {children}
    {notice !== null && <div className="session-notice"><ErrorNotice error={notice} /><button onClick={() => setNotice(null)}>{t('close')}</button></div>}
    {dialogOpen && <PasswordDialog passwords={passwords} onClose={() => setDialogOpen(false)} onSession={value => {
      current.current = value;
      setSession(value);
      setAccountKey(crypto.randomUUID());
      setNotice(null);
      setDialogOpen(false);
    }} />}
  </SessionContext.Provider>;
}

function PasswordDialog({ passwords, onClose, onSession }: {
  passwords: ReturnType<typeof createPasswordApi>;
  onClose: () => void;
  onSession: (value: Model['PasswordSession']) => void;
}) {
  const { t } = useLocale();
  const [register, setRegister] = useState(false);
  const [username, setUsername] = useState('');
  const [displayName, setDisplayName] = useState('');
  const [password, setPassword] = useState('');
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<unknown>(null);
  async function submit(event: React.FormEvent<HTMLFormElement>) {
    event.preventDefault();
    if (busy) return;
    const submitted = password;
    setPassword('');
    setBusy(true);
    setError(null);
    try {
      const credentials = { username: username.trim(), password: submitted };
      const value = register ? await passwords.register({ ...credentials, displayName: displayName.trim() }) : await passwords.login(credentials);
      if (!value || !/^[A-Za-z0-9_.~-]{43,128}$/.test(value.accessToken) || value.tokenType !== 'Bearer' ||
        !/^[a-f0-9-]{36}$/i.test(value.userId) || !value.username ||
        !Number.isFinite(Date.parse(value.expiresAt)) || Date.parse(value.expiresAt) <= Date.now() ||
        Date.parse(value.expiresAt) > Date.now() + 65 * 60 * 1000) throw new ApiError('unknown');
      onSession(value);
    } catch (failure) {
      setError(failure instanceof ApiError && failure.status === 401 ? new ApiError('invalidCredentials', 401, failure.reference) : failure);
      setBusy(false);
    }
  }
  return <Modal title={t(register ? 'registerAccount' : 'signIn')} onClose={onClose} busy={busy}>
    <p>{t('passwordAccessBody')}</p>
    {error !== null && <ErrorNotice error={error} />}
    <form onSubmit={event => void submit(event)}>
      <Field label={t('username')}><input autoComplete="username" value={username} onChange={event => setUsername(event.target.value)} minLength={3} maxLength={32} pattern="[A-Za-z0-9][A-Za-z0-9_.\-]{2,31}" required disabled={busy} /></Field>
      {register && <Field label={t('name')}><input autoComplete="name" value={displayName} onChange={event => setDisplayName(event.target.value)} maxLength={120} required disabled={busy} /></Field>}
      <Field label={t('password')}><input type="password" autoComplete={register ? 'new-password' : 'current-password'} value={password} onChange={event => setPassword(event.target.value)} minLength={register ? 12 : 1} maxLength={128} required disabled={busy} /></Field>
      {register && <p>{t('passwordPolicy')}</p>}
      <div className="dialog-actions"><button type="button" disabled={busy} onClick={() => { setRegister(!register); setPassword(''); setError(null); }}>{t(register ? 'haveAccount' : 'registerAccount')}</button>
        <button className="primary" type="submit" disabled={busy}>{t(busy ? 'loading' : register ? 'registerAccount' : 'signIn')}</button></div>
    </form>
  </Modal>;
}
export const useSession = () => useContext(SessionContext);
