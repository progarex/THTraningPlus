import { useEffect, useState, type FormEvent } from 'react';
import type { Api } from './api';
import type { Club, Membership, Page, Self, Wod } from './models';
import { useLocale } from './locale';
import { PageHeading, Search } from './admin';
import { ClubLogo } from './owner';
import { DataState, ErrorNotice, Field, Modal, Pager, useAction, useResource } from './ui';
import { WorkoutSummary, addDays, clubToday } from './workouts';

export function Member({ api, self, reloadSelf }: { api: Api; self: Self; reloadSelf: () => void }) {
  const { t } = useLocale(); const [tab, setTab] = useState('today');
  return <><PageHeading eyebrow={t('YOUR COMMUNITY', 'TU COMUNIDAD')} title={`${t('Ready when you are', 'Cuando tú quieras')}, ${self.displayName}.`} description={t('Find your people. Put in the work. Keep moving forward.', 'Encuentra a tu gente. Esfuérzate. Sigue avanzando.')} />
    <nav className="tabs" aria-label={t('Member sections', 'Secciones del miembro')}>{[['today', t('Today', 'Hoy')], ['discover', t('Discover clubs', 'Descubrir clubes')], ['memberships', t('My clubs', 'Mis clubes')]].map(([key, label]) => <button key={key} aria-current={tab === key ? 'page' : undefined} onClick={() => setTab(key!)}>{label}</button>)}</nav>
    {tab === 'today' ? <Today api={api} /> : tab === 'discover' ? <Discover api={api} self={self} reloadSelf={reloadSelf} /> : <MyClubs api={api} self={self} reloadSelf={reloadSelf} />}
  </>;
}
function Today({ api }: { api: Api }) {
  const { t } = useLocale();
  const today = useResource(() => api.request<{ club: Club | null; date: string | null; items: Wod[] }>('/me/wods/today'), [api]);
  return <section className="panel"><DataState loading={today.loading} error={today.error} retry={today.reload}>
    {today.data?.club ? <><div className="today-heading"><span className="eyebrow">{t('TODAY AT YOUR CLUB', 'HOY EN TU CLUB')}</span><h2>{today.data.club.name}</h2><p>{today.data.date} · {today.data.club.timeZone}</p></div>{!today.data.items.length && <p className="empty">{t('No published workouts for today. Check back when your coach publishes.', 'No hay entrenamientos publicados para hoy. Vuelve cuando publique tu entrenador.')}</p>}<div className="wod-grid">{today.data.items.map(wod => <article className="wod-card" key={wod.id}><span className="badge">{wod.track}</span><h2>{wod.title}</h2><WorkoutSummary workout={wod.workout} />{wod.notes && <p>{wod.notes}</p>}</article>)}</div></> : <div className="empty"><span aria-hidden="true">＋</span><h2>{t('Your next session starts here.', 'Tu próxima sesión empieza aquí.')}</h2><p>{t('Join a club, get approved and choose your favourite to see today’s programming.', 'Únete a un club, consigue la aprobación y elige tu favorito para ver la programación de hoy.')}</p></div>}
  </DataState></section>;
}
function Discover({ api, self, reloadSelf }: { api: Api; self: Self; reloadSelf: () => void }) {
  const { t } = useLocale(); const [query, setQuery] = useState(''); const [cursor, setCursor] = useState<string | null>(null); const [joining, setJoining] = useState<Club | null>(null);
  const clubs = useResource(() => api.request<Page<Club>>(`/clubs?query=${encodeURIComponent(query)}${cursor ? `&cursor=${encodeURIComponent(cursor)}` : ''}`), [api, query, cursor]);
  return <><div className="toolbar"><Search label={t('Find a club or city', 'Buscar club o ciudad')} onSearch={value => { setQuery(value); setCursor(null); }} /><p className="muted">{t('Find a place to belong.', 'Encuentra tu lugar.')}</p></div><section className="panel"><DataState loading={clubs.loading} error={clubs.error} empty={!clubs.data?.items.length} retry={clubs.reload}><div className="card-grid">{clubs.data?.items.map(club => {
    const membership = self.memberships.find(item => item.clubId === club.id && ['PENDING', 'APPROVED'].includes(item.status));
    const cooldown = self.memberships.find(item => item.clubId === club.id && item.retryAt && Date.parse(item.retryAt) > Date.now());
    return <article className="club-card" key={club.id}><ClubLogo api={api} club={club} /><div><h2>{club.name}</h2><p>{club.city}</p><p>{club.description}</p></div>{membership ? <span className="badge">{membership.status === 'APPROVED' ? t('Member', 'Miembro') : t('Request pending', 'Solicitud pendiente')}</span> : cooldown ? <p>{t('Request again after', 'Nueva solicitud a partir de')} {new Date(cooldown.retryAt!).toLocaleDateString()}</p> : <button onClick={() => setJoining(club)}>{t('Request to join', 'Solicitar unirme')} →</button>}</article>;
  })}</div></DataState><Pager page={clubs.data} cursor={cursor} setCursor={setCursor} /></section>{joining && <JoinClub api={api} club={joining} accountUsername={self.username} onClose={() => setJoining(null)} onSent={() => { setJoining(null); reloadSelf(); }} />}</>;
}
export function JoinClub({ api, club, accountUsername, onClose, onSent }: { api: Api; club: Club; accountUsername: string; onClose: () => void; onSent: () => void }) {
  const { t } = useLocale(); const [username, setUsername] = useState(accountUsername.slice(0, 20));
  const [availability, setAvailability] = useState<{ username: string; available: boolean } | null>(null); const [checking, setChecking] = useState(false); const [checkError, setCheckError] = useState<unknown>(null);
  const [busy, setBusy] = useState(false); const [error, setError] = useState<unknown>(null);
  const normalized = username.normalize('NFKC').trim().toLowerCase(); const valid = /^[a-z0-9._-]{3,20}$/.test(normalized);
  useEffect(() => {
    setAvailability(null); setCheckError(null);
    if (!valid) { setChecking(false); return; }
    const controller = new AbortController(); let active = true; setChecking(true);
    const timer = setTimeout(() => {
      api.request<{ available: boolean; normalizedUsername: string; reason: string | null }>(`/clubs/${club.id}/username-availability?username=${encodeURIComponent(normalized)}`, { signal: controller.signal })
        .then(result => { if (active) setAvailability({ username: normalized, available: result.available }); })
        .catch(failure => { if (active) setCheckError(failure); }).finally(() => { if (active) setChecking(false); });
    }, 450);
    return () => { active = false; clearTimeout(timer); controller.abort(); };
  }, [api, club.id, normalized, valid]);
  async function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault(); if (!valid || availability?.username !== normalized || !availability.available) return;
    setBusy(true); setError(null); const data = new FormData(event.currentTarget);
    try { await api.write(`/clubs/${club.id}/membership-requests`, 'POST', { username: normalized, message: String(data.get('message')).trim() }); onSent(); }
    catch (failure) { setError(failure); } finally { setBusy(false); }
  }
  return <Modal title={`${t('Join', 'Unirme a')} ${club.name}`} onClose={onClose} busy={busy}><p>{t('Your club handle is separate from your platform username. It is reserved while your request is pending or approved.', 'Tu nombre en el club es distinto del usuario de plataforma. Se reserva mientras tu solicitud esté pendiente o aprobada.')}</p><form onSubmit={submit}><fieldset disabled={busy}>
    <Field label={t('Club handle', 'Nombre en este club')} hint={t('3–20 letters, numbers, dots, hyphens or underscores.', '3–20 letras, números, puntos, guiones o guiones bajos.')}><input autoComplete="off" autoCapitalize="none" spellCheck={false} value={username} minLength={3} maxLength={20} pattern={'[A-Za-z0-9._\\-]{3,20}'} required onChange={event => setUsername(event.target.value)} aria-describedby="handle-status" aria-invalid={!valid || availability?.available === false} /></Field>
    <p id="handle-status" role="status">{checking ? t('Checking availability…', 'Comprobando disponibilidad…') : !valid ? t('Enter a valid handle.', 'Introduce un nombre válido.') : availability?.available ? t('Available', 'Disponible') : availability ? t('Already reserved. Choose another handle.', 'Ya está reservado. Elige otro nombre.') : ''}</p><ErrorNotice error={checkError} />
    <Field label={t('Message (optional)', 'Mensaje (opcional)')}><textarea name="message" rows={3} maxLength={1000} /></Field><p className="notice">{t('Up to 10 requests per day. A rejection starts a 7-day cooldown for this club.', 'Hasta 10 solicitudes al día. Un rechazo inicia una espera de 7 días para este club.')}</p><ErrorNotice error={error} /><div className="form-actions"><button type="button" onClick={onClose}>{t('Cancel', 'Cancelar')}</button><button className="primary" disabled={checking || !valid || availability?.username !== normalized || !availability?.available}>{busy ? t('Sending…', 'Enviando…') : t('Send request', 'Enviar solicitud')}</button></div></fieldset></form></Modal>;
}
function MyClubs({ api, self, reloadSelf }: { api: Api; self: Self; reloadSelf: () => void }) {
  const { t } = useLocale(); const action = useAction(reloadSelf); const [feed, setFeed] = useState<Club | null>(null);
  return <section className="panel">{action.notice}{!self.memberships.length && <div className="empty"><h2>{t('Find your community.', 'Encuentra tu comunidad.')}</h2><p>{t('Explore clubs and send your first request.', 'Explora clubes y envía tu primera solicitud.')}</p></div>}<div className="card-grid">{self.memberships.map(membership => <MembershipCard key={membership.id} api={api} membership={membership} favourite={self.favouriteClubId === membership.clubId} busy={action.pending} onFeed={setFeed} onFavourite={() => void action.run(() => api.write('/me/favourite-club', 'PUT', { clubId: membership.clubId }))} onLeave={() => action.ask(`${membership.status === 'PENDING' ? t('Cancel request', 'Cancelar solicitud') : t('Leave club', 'Salir del club')}: @${membership.username}?`, () => api.write(`/me/memberships/${membership.clubId}`, 'DELETE', undefined, membership.version))} />)}</div>{feed && <ClubFeed api={api} club={feed} onClose={() => setFeed(null)} />}</section>;
}
function MembershipCard({ api, membership, favourite, busy, onFeed, onFavourite, onLeave }: { api: Api; membership: Membership; favourite: boolean; busy: boolean; onFeed: (club: Club) => void; onFavourite: () => void; onLeave: () => void }) {
  const { t } = useLocale(); const club = useResource(() => api.request<Club>(`/clubs/${membership.clubId}`), [api, membership.clubId]);
  const labels = { PENDING: t('Pending', 'Pendiente'), APPROVED: t('Approved', 'Aprobada'), REJECTED: t('Rejected', 'Rechazada'), LEFT: t('Left', 'Abandonado'), REMOVED: t('Removed', 'Eliminado') };
  return <article className="club-card"><span className="badge">{labels[membership.status]}</span><h2>{club.data?.name ?? t('Club membership', 'Membresía de club')}</h2><p>@{membership.username}</p><ErrorNotice error={club.error} />{favourite && <p className="favourite">★ {t('Favourite club', 'Club favorito')}</p>}{membership.retryAt && <p>{t('Next request after', 'Próxima solicitud a partir de')}: {new Date(membership.retryAt).toLocaleDateString()}</p>}<div className="row-actions">
    {membership.status === 'APPROVED' && <><button disabled={!club.data} onClick={() => { if (club.data) onFeed(club.data); }}>{t('Workouts', 'Entrenamientos')}</button>{!favourite && <button disabled={busy} onClick={onFavourite}>☆ {t('Make favourite', 'Elegir favorito')}</button>}</>}{['APPROVED', 'PENDING'].includes(membership.status) && <button className="danger" disabled={busy} onClick={onLeave}>{membership.status === 'PENDING' ? t('Cancel request', 'Cancelar solicitud') : t('Leave club', 'Salir del club')}</button>}</div></article>;
}
function ClubFeed({ api, club, onClose }: { api: Api; club: Club; onClose: () => void }) {
  const { t } = useLocale(); const [date, setDate] = useState(clubToday(club.timeZone)); const [cursor, setCursor] = useState<string | null>(null);
  const feed = useResource(() => api.request<Page<Wod>>(`/clubs/${club.id}/wods?from=${date}&to=${addDays(date, 6)}${cursor ? `&cursor=${encodeURIComponent(cursor)}` : ''}`), [api, club.id, date, cursor]);
  return <Modal title={club.name} onClose={onClose}><Field label={t('Week starting', 'Semana desde')}><input type="date" value={date} onChange={event => { if (event.target.value) { setDate(event.target.value); setCursor(null); } }} /></Field><DataState loading={feed.loading} error={feed.error} empty={!feed.data?.items.length} retry={feed.reload}>{feed.data?.items.map(wod => <article className="wod-card" key={wod.id}><small>{wod.date} · {wod.track}</small><h3>{wod.title}</h3><WorkoutSummary workout={wod.workout} /></article>)}</DataState><Pager page={feed.data} cursor={cursor} setCursor={setCursor} /></Modal>;
}
