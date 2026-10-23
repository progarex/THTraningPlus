import { useEffect, useState } from 'react';
import { QueryClient, QueryClientProvider, useQuery } from '@tanstack/react-query';
import { ArrowRight, Building2, CalendarDays, ChevronRight, CircleHelp, ClipboardList, Dumbbell, LayoutDashboard, LockKeyhole, LogOut, Menu, Moon, Radio, ShieldCheck, Sun, Users, Wrench } from 'lucide-react';
import { useLocale, type TranslationKey } from './i18n';
import { useSession } from './auth';
import { config, identityReady } from './config';
import { checkApi, type Club, type Me } from './api';
import { Badge, ErrorNotice, Loading } from './ui';
import { ClubsScreen, MembersScreen, UsersScreen, AuditScreen } from './Management';
import { ProgrammingScreen } from './Programming';
import { Directory } from './Directory';

const routes = ['overview', 'directory', 'clubs', 'members', 'wods', 'users', 'audit', 'setup'] as const;
type Route = typeof routes[number];
const icons = { overview: LayoutDashboard, directory: Building2, clubs: Building2, members: Users, wods: CalendarDays, users: ShieldCheck, audit: ClipboardList, setup: Wrench };
const descriptions: Record<Route, TranslationKey> = { overview: 'intro', directory: 'directoryIntro', clubs: 'manageClubs', members: 'manageMembers', wods: 'manageWods', users: 'manageUsers', audit: 'manageAudit', setup: 'apiExplanation' };
function currentRoute(): Route {
  const value = window.location.hash.slice(1);
  return routes.find(item => item === value) ?? 'overview';
}

export function App() {
  const { accountKey } = useSession();
  return <AccountWorkspace key={accountKey} />;
}
function AccountWorkspace() {
  const [client] = useState(() => new QueryClient({ defaultOptions: {
    queries: { retry: false, staleTime: 0, gcTime: 0, refetchOnWindowFocus: true },
    mutations: { retry: false },
  } }));
  useEffect(() => () => { void client.cancelQueries(); client.clear(); }, [client]);
  return <QueryClientProvider client={client}><Workspace /></QueryClientProvider>;
}

function Workspace() {
  const { t, locale, setLocale } = useLocale();
  const { api, signedIn, username, signIn, signOut } = useSession();
  const [route, setRoute] = useState<Route>(currentRoute);
  const [navigationOpen, setNavigationOpen] = useState(false);
  const [dark, setDark] = useState(() => {
    const saved = localStorage.getItem('ot-admin-theme');
    return saved ? saved === 'dark' : window.matchMedia?.('(prefers-color-scheme: dark)').matches ?? false;
  });
  const [authError, setAuthError] = useState<unknown>(null);
  const [selectedClub, setSelectedClub] = useState<Club | undefined>();
  const me = useQuery({ queryKey: ['me'], queryFn: ({ signal }) => {
    if (!api) throw new Error('Sign-in required');
    return api.me(signal);
  }, enabled: Boolean(api), refetchOnWindowFocus: true });
  useEffect(() => {
    const change = () => { setRoute(currentRoute()); setNavigationOpen(false); };
    window.addEventListener('hashchange', change);
    return () => window.removeEventListener('hashchange', change);
  }, []);
  useEffect(() => {
    document.documentElement.dataset.theme = dark ? 'dark' : 'light';
    localStorage.setItem('ot-admin-theme', dark ? 'dark' : 'light');
  }, [dark]);
  useEffect(() => { document.title = `${t(route)} | OpenTraining+`; }, [route, locale]);
  const user = me.data;
  const permitted = user?.status === 'ACTIVE' && (user.isPlatformAdmin || user.ownedClubs.length > 0);
  const allowedRoutes = routes.filter(item => !signedIn || !user || user.isPlatformAdmin || !['users', 'audit'].includes(item));
  async function authenticate(logout = false) {
    setAuthError(null);
    try {
      if (logout) await signOut(); else await signIn();
    } catch (error) { setAuthError(error); }
  }
  return <>
    <a className="skip-link" href="#main-content" onClick={event => { event.preventDefault(); document.getElementById('main-content')?.focus(); }}>{t('skip')}</a>
    <div className="app-shell">
      <aside className={`sidebar ${navigationOpen ? 'open' : ''}`} aria-label={t('admin')}>
        <a href="#overview" className="brand"><img src="/brand/lockup_horizontal_dark.svg" alt="OpenTraining+" /><span>{t('admin')}</span></a>
        <div className="workspace-label"><span className="workspace-dot" />{t('deployment')}</div>
        <nav aria-label={t('admin')}>{allowedRoutes.map(item => {
          const Icon = icons[item];
          return <a key={item} href={`#${item}`} aria-current={route === item ? 'page' : undefined}><Icon size={20} /><span>{t(item)}</span>{item === 'setup' && <span className="nav-dot" />}</a>;
        })}</nav>
        <div className="sidebar-bottom"><ShieldCheck size={24} /><p>{t('privacy')}</p><small>OpenTraining+ / Admin v0.1</small></div>
      </aside>
      <div className="workspace">
        <header className="topbar">
          <div className="breadcrumbs"><button className="icon-button mobile-menu" aria-label={t('menu')} aria-expanded={navigationOpen} onClick={() => setNavigationOpen(!navigationOpen)}><Menu size={22} /></button><span>OpenTraining+</span><ChevronRight size={14} /><strong>{t(route)}</strong></div>
          <div className="topbar-actions">
            <label className="language"><span className="sr-only">{t('language')}</span><select value={locale} onChange={event => setLocale(event.target.value === 'es' ? 'es' : 'en')}><option value="en">EN</option><option value="es">ES</option></select></label>
            <button className="icon-button" onClick={() => setDark(!dark)} aria-label={t('theme')}>{dark ? <Sun size={19} /> : <Moon size={19} />}</button>
            {signedIn ? <button className="quiet-button" onClick={() => void authenticate(true)} title={username}><LogOut size={17} /><span>{t('signOut')}</span></button> :
              <button className="primary compact" disabled={!identityReady(config)} onClick={() => void authenticate()}><LockKeyhole size={16} />{t('signIn')}</button>}
          </div>
        </header>
        <main id="main-content" tabIndex={-1}>
          <div className="page-heading"><div><p className="eyebrow">{t('admin')}</p><h1>{route === 'overview' ? t('workspace') : t(route)}</h1><p>{t(descriptions[route])}</p></div>
            <Badge>{route === 'directory' ? t('publicOnly') : identityReady(config) ? t('deployment') : t('setupRequired')}</Badge></div>
          {authError !== null && <ErrorNotice error={authError} />}
          {route === 'directory' ? <Directory /> : route === 'setup' ? <Connection /> :
            !signedIn ? <>{route === 'overview' && <Welcome />}<Gate /><FeatureCards /></> :
              me.isPending ? <Loading /> :
                me.error ? <><ErrorNotice error={me.error} /><button onClick={() => void me.refetch()}>{t('retry')}</button></> :
                  !permitted || !api || !user ? <div className="panel empty"><LockKeyhole /><h2>{t('noAccess')}</h2><p>{t('noAccessBody')}</p></div> :
                    <Authorized route={route} user={user} selectedClub={selectedClub} onSelectClub={setSelectedClub} />}
          <footer><span>© OpenTraining+</span><span><ShieldCheck size={14} />{t('local')}</span></footer>
        </main>
      </div>
    </div>
  </>;
}

function Authorized({ route, user, selectedClub, onSelectClub }: { route: Route; user: Me; selectedClub?: Club; onSelectClub: (club: Club) => void }) {
  const { api } = useSession();
  const { t } = useLocale();
  if (!api) return null;
  const club = selectedClub ?? user.ownedClubs[0];
  if (route === 'overview') return <><Welcome /><div className="panel"><h2>{user.displayName}</h2><p>{t('role')}: {t(user.isPlatformAdmin ? 'platformAdmin' : 'owner')}</p><a className="primary link-button" href="#clubs">{t('clubs')}<ArrowRight size={18} /></a></div><FeatureCards /></>;
  if ((route === 'users' || route === 'audit') && !user.isPlatformAdmin) return <p role="alert">{t('denied')}</p>;
  if (route === 'clubs') return <ClubsScreen api={api} user={user} onSelect={onSelectClub} />;
  if (route === 'users') return <UsersScreen api={api} />;
  if (route === 'audit') return <AuditScreen api={api} />;
  return <>
    <div className="panel club-context"><Building2 size={24} /><div><small>{t('selected')}</small><strong>{club?.name ?? t('chooseClub')}</strong>{club && <small>{club.timeZone} · {club.city}</small>}</div><a href="#clubs">{t('chooseClub')}<ArrowRight size={16} /></a></div>
    {!club ? <div className="empty panel"><p>{t('noClub')}</p><a href="#clubs">{t('clubs')}</a></div> :
      club.status !== 'ACTIVE' ? <p className="notice">{t('archived')}</p> :
        route === 'members' ? <MembersScreen key={club.id} api={api} club={club} /> :
          <ProgrammingScreen key={club.id} api={api} club={club} />}
  </>;
}
function Welcome() {
  const { t } = useLocale();
  return <section className="hero"><div><span className="hero-kicker"><Dumbbell size={17} />OPEN TRAINING. STRONGER TOGETHER.</span><h2>{t('welcome')}</h2><p>{t('welcomeBody')}</p><a href="#wods">{t('wods')}<ArrowRight size={18} /></a></div><div className="hero-art" aria-hidden="true"><span className="orbit orbit-one" /><span className="orbit orbit-two" /><img src="/brand/mark_reversed.svg" alt="" /><span className="art-caption">TRAIN / CONNECT / GROW</span></div></section>;
}
function Gate() {
  const { t } = useLocale();
  const configured = identityReady(config);
  return <section className="panel gate"><div className="gate-icon"><LockKeyhole size={26} /></div><div><p className="eyebrow">{t(configured ? 'signedOut' : 'waiting')}</p><h2>{t(configured ? 'signedOut' : 'setupRequired')}</h2><p>{t(configured ? 'signInBody' : 'gateBody')}</p><a href="#setup">{t('configure')}<ArrowRight size={16} /></a></div></section>;
}
function FeatureCards() {
  const { t } = useLocale();
  return <div className="feature-grid">{(['clubs', 'members', 'wods'] as const).map((item, index) => {
    const Icon = icons[item];
    return <a className="feature-card" href={`#${item}`} key={item}><span className="card-number">0{index + 1}</span><Icon size={25} /><h3>{t(item)}</h3><p>{t(descriptions[item])}</p><ArrowRight size={19} /></a>;
  })}</div>;
}
export function Connection() {
  const { t } = useLocale();
  const query = useQuery({ queryKey: ['connection'], queryFn: async ({ signal }) => { await checkApi(config.apiUrl, signal); return true; }, enabled: false, retry: false });
  return <div className="connection-layout"><section className="panel"><div className="section-heading"><h2>{t('setup')}</h2><Radio size={22} /></div>
    <div className="connection-row"><div><strong>{t('identity')}</strong><small>{t('configuredLater')}</small></div><Badge>{t(identityReady(config) ? 'identityConfigured' : 'identityMissing')}</Badge></div>
    <div className="connection-row"><div><strong>{t('api')}</strong><small>{config.apiUrl}</small></div><Badge>{t(query.isFetching ? 'checking' : query.isError ? 'apiUnavailable' : query.isSuccess ? 'apiAvailable' : 'apiUnknown')}</Badge></div>
    <p>{t('apiExplanation')}</p>{query.error && <ErrorNotice error={query.error} />}
    <button className="primary" disabled={query.isFetching} onClick={() => void query.refetch()}><Radio size={17} />{t(query.isFetching ? 'checking' : 'refresh')}</button>
  </section><aside className="panel setup-help"><CircleHelp size={26} /><h2>{t('setupRequired')}</h2><p>{t('settingsHelp')}</p><div className="privacy-note"><ShieldCheck size={20} /><p>{t('local')}</p></div></aside></div>;
}
