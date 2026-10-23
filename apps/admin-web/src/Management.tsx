import { useState, type FormEvent, type ReactNode } from 'react';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { ArrowRight, Building2, Check, Plus, Search } from 'lucide-react';
import type { Api, Club, Me, Model, User } from './api';
import { useLocale } from './i18n';
import { Badge, Empty, ErrorNotice, Field, Loading, Modal, Pager, usePagination, useRequestKey } from './ui';

export function useAction() {
  const client = useQueryClient();
  const [action, setAction] = useState<{ title: string; run: () => Promise<unknown> } | null>(null);
  const [success, setSuccess] = useState(false);
  const mutation = useMutation({ mutationFn: async () => {
    if (!action) throw new Error('No action selected');
    return action.run();
  }, onSuccess: async () => {
    setAction(null); setSuccess(true);
    await client.invalidateQueries();
  } });
  const { t } = useLocale();
  return {
    ask: (title: string, run: () => Promise<unknown>) => { mutation.reset(); setSuccess(false); setAction({ title, run }); },
    notice: <>{success && <p role="status" className="notice success"><Check size={18} />{t('success')}</p>}
      {action && <Modal title={t('confirmChange')} busy={mutation.isPending} onClose={() => setAction(null)}><p>{action.title}</p><p>{t('destructive')}</p>
        {mutation.error && <ErrorNotice error={mutation.error} />}
        <div className="form-actions"><button disabled={mutation.isPending} onClick={() => setAction(null)}>{t('cancel')}</button><button className="primary" disabled={mutation.isPending} onClick={() => mutation.mutate()}>{t(mutation.isPending ? 'loading' : 'confirm')}</button></div>
      </Modal>}</>,
  };
}
function SearchBox({ onSearch }: { onSearch: (value: string) => void }) {
  const { t } = useLocale();
  return <form className="search-form" role="search" onSubmit={event => { event.preventDefault(); const value = new FormData(event.currentTarget).get('q'); onSearch(typeof value === 'string' ? value.trim() : ''); }}>
    <Search size={19} /><label className="sr-only" htmlFor="search-query">{t('search')}</label><input id="search-query" name="q" placeholder={t('search')} maxLength={100} /><button type="submit">{t('search')}</button>
  </form>;
}
export function DataPanel({ loading, error, empty, children, retry }: { loading: boolean; error: unknown; empty: boolean; children: ReactNode; retry: () => void }) {
  const { t } = useLocale();
  return <>{loading ? <Loading /> : error ? <><ErrorNotice error={error} /><button onClick={retry}>{t('retry')}</button></> : empty ? <Empty /> : children}</>;
}

export function ClubsScreen({ api, user, onSelect }: { api: Api; user: Me; onSelect: (club: Club) => void }) {
  const { t } = useLocale();
  const [search, setSearch] = useState('');
  const [editing, setEditing] = useState<Club | 'new' | null>(null);
  const [owners, setOwners] = useState<Club | null>(null);
  return <><div className="toolbar"><SearchBox onSearch={setSearch} />{user.isPlatformAdmin && <button className="primary" onClick={() => setEditing('new')}><Plus size={18} />{t('newClub')}</button>}</div>
    <ClubList key={search} api={api} user={user} search={search} onEdit={setEditing} onOwners={setOwners} onSelect={onSelect} />
    {editing && <ClubEditor api={api} club={editing === 'new' ? undefined : editing} admin={user.isPlatformAdmin} onClose={() => setEditing(null)} />}
    {owners && <OwnerEditor api={api} club={owners} onClose={() => setOwners(null)} />}
  </>;
}
function ClubList({ api, user, search, onEdit, onOwners, onSelect }: {
  api: Api; user: Me; search: string; onEdit: (club: Club) => void; onOwners: (club: Club) => void; onSelect: (club: Club) => void;
}) {
  const { t, locale } = useLocale();
  const pagination = usePagination();
  const query = useQuery({ queryKey: ['clubs', search, pagination.cursor], queryFn: ({ signal }) => api.clubs(true, search, pagination.cursor, signal), enabled: user.isPlatformAdmin });
  const action = useAction();
  const rows = user.isPlatformAdmin ? query.data?.items ?? [] : user.ownedClubs.filter(item => item.name.toLocaleLowerCase(locale).includes(search.toLocaleLowerCase(locale)));
  return <div className="panel">{action.notice}<DataPanel loading={user.isPlatformAdmin && query.isPending} error={user.isPlatformAdmin ? query.error : null} empty={!rows.length} retry={() => void query.refetch()}>
    <div className="club-grid">{rows.map(club => <article className="club-card" key={club.id}><div className="club-card-icon"><Building2 size={26} /></div><Badge>{club.status}</Badge><h2>{club.name}</h2><p>{club.city} · {club.country}</p><small>{club.timeZone}</small>
      <div className="club-card-actions"><button className="primary" onClick={() => { onSelect(club); window.location.hash = 'members'; }}>{t('members')}<ArrowRight size={16} /></button><button onClick={() => { onSelect(club); window.location.hash = 'wods'; }}>{t('wods')}</button></div>
      <div className="row-actions"><button onClick={() => onEdit(club)}>{t('edit')}</button>{user.isPlatformAdmin && <><button onClick={() => onOwners(club)}>{t('owners')}</button><button className="danger" onClick={() => action.ask(`${t(club.status === 'ACTIVE' ? 'archive' : 'active')}: ${club.name}`, () => api.updateClub(club, { status: club.status === 'ACTIVE' ? 'ARCHIVED' : 'ACTIVE' }, true))}>{t(club.status === 'ACTIVE' ? 'archive' : 'active')}</button></>}</div>
    </article>)}</div>
  </DataPanel>{user.isPlatformAdmin && !query.isError && <Pager pagination={pagination} nextCursor={query.data?.nextCursor} />}</div>;
}
function ClubEditor({ api, club, admin, onClose }: { api: Api; club?: Club; admin: boolean; onClose: () => void }) {
  const { t } = useLocale();
  const client = useQueryClient();
  const [validation, setValidation] = useState('');
  const receipt = useRequestKey();
  const mutation = useMutation({ mutationFn: (body: Model['ClubCreate']) => club ? api.updateClub(club, {
    name: body.name, kind: body.kind, city: body.city, country: body.country, description: body.description,
    timeZone: body.timeZone, isListed: body.isListed, cooldownDays: body.cooldownDays,
  }, admin) : api.createClub(body, receipt.forInput(body)), onSuccess: async () => { await client.invalidateQueries(); onClose(); } });
  function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault(); setValidation('');
    const form = new FormData(event.currentTarget);
    const text = (name: string) => String(form.get(name) ?? '').trim();
    try { new Intl.DateTimeFormat('en', { timeZone: text('timeZone') }).format(); } catch { setValidation(t('timeZone')); return; }
    const kind = text('kind');
    if (kind !== 'CLUB' && kind !== 'ORGANIZATION' && kind !== 'BOX' && kind !== 'GYM') { setValidation(t('kind')); return; }
    mutation.mutate({
      slug: club?.slug ?? text('slug'), name: text('name'), kind, city: text('city'), country: text('country').toUpperCase(),
      description: text('description'), timeZone: text('timeZone'), isListed: form.get('isListed') === 'on', cooldownDays: Number(text('cooldownDays')),
    });
  }
  return <Modal title={t(club ? 'editClub' : 'newClub')} onClose={onClose} busy={mutation.isPending}><form onSubmit={submit}>
    <fieldset disabled={mutation.isPending}><div className="form-grid">
      <Field label={t('name')}><input name="name" defaultValue={club?.name} required maxLength={120} /></Field>
      <Field label={t('slug')}><input name="slug" defaultValue={club?.slug} required disabled={Boolean(club)} pattern="[a-z0-9]+(-[a-z0-9]+)*" maxLength={80} /></Field>
      <Field label={t('kind')}><select name="kind" defaultValue={club?.kind ?? 'CLUB'}><option>CLUB</option><option>ORGANIZATION</option><option>BOX</option><option>GYM</option></select></Field>
      <Field label={t('city')}><input name="city" defaultValue={club?.city} required maxLength={100} /></Field>
      <Field label={t('country')}><input name="country" defaultValue={club?.country ?? 'ES'} pattern="[A-Za-z]{2}" maxLength={2} required /></Field>
      <Field label={t('timeZone')}><input name="timeZone" defaultValue={club?.timeZone ?? 'Europe/Madrid'} required maxLength={100} /></Field>
      <Field label={t('cooldown')}><input type="number" name="cooldownDays" defaultValue={club?.cooldownDays ?? 7} min={0} max={365} required /></Field>
      <label className="check-field"><input type="checkbox" name="isListed" defaultChecked={club?.isListed ?? true} />{t('listed')}</label>
    </div><Field label={t('description')}><textarea name="description" defaultValue={club?.description} maxLength={4000} rows={3} /></Field></fieldset>
    {validation && <p role="alert">{t('required')}: {validation}</p>}{mutation.error && <ErrorNotice error={mutation.error} />}
    <div className="form-actions"><button type="button" disabled={mutation.isPending} onClick={onClose}>{t('cancel')}</button><button className="primary" disabled={mutation.isPending}>{t(mutation.isPending ? 'loading' : club ? 'save' : 'create')}</button></div>
  </form></Modal>;
}
function OwnerEditor({ api, club, onClose }: { api: Api; club: Club; onClose: () => void }) {
  const { t } = useLocale();
  const client = useQueryClient();
  const pagination = usePagination();
  const query = useQuery({ queryKey: ['owners', club.id, pagination.cursor], queryFn: ({ signal }) => api.owners(club.id, pagination.cursor, signal) });
  const action = useAction();
  const receipt = useRequestKey();
  const mutation = useMutation({ mutationFn: (email: string) => api.grantOwner(club.id, email, receipt.forInput(email)), onSuccess: () => { receipt.reset(); return client.invalidateQueries({ queryKey: ['owners', club.id] }); } });
  return <Modal title={`${t('owners')} / ${club.name}`} onClose={onClose} busy={mutation.isPending}><form className="toolbar" onSubmit={event => { event.preventDefault(); const form = new FormData(event.currentTarget); mutation.mutate(String(form.get('email'))); }}>
    <Field label={t('email')}><input type="email" name="email" required maxLength={254} /></Field><button className="primary" disabled={mutation.isPending}>{t('inviteOwner')}</button></form>
    {mutation.error && <ErrorNotice error={mutation.error} />}{mutation.data && <p role="status" className="notice">{t(mutation.data.status === 'GRANTED' ? 'granted' : 'queued')}</p>}
    {action.notice}<DataPanel loading={query.isPending} error={query.error} empty={!query.data?.items.length} retry={() => void query.refetch()}>
      <ul className="record-list">{query.data?.items.map((row, index) => <li key={row.userId ?? row.inviteId ?? index}><div><strong>{row.emailMasked ?? row.userId ?? row.inviteId}</strong><Badge>{row.status}</Badge></div>
        {row.userId && <button className="danger" onClick={() => action.ask(t('revoke'), () => api.revokeOwner(club.id, row.userId!))}>{t('revoke')}</button>}
        {row.inviteId && row.version && ['INVITE_QUEUED', 'SENT', 'DELIVERY_FAILED'].includes(row.status) && <button className="danger" onClick={() => action.ask(t('revoke'), () => api.revokeInvite(row.inviteId!, row.version!))}>{t('revoke')}</button>}
      </li>)}</ul>
    </DataPanel><Pager pagination={pagination} nextCursor={query.data?.nextCursor} />
  </Modal>;
}
export function MembersScreen({ api, club }: { api: Api; club: Club }) {
  const { t } = useLocale();
  const [requests, setRequests] = useState(true);
  const [search, setSearch] = useState('');
  return <><div className="toolbar"><div className="segmented"><button aria-pressed={requests} onClick={() => setRequests(true)}>{t('pending')}</button><button aria-pressed={!requests} onClick={() => setRequests(false)}>{t('roster')}</button></div>{!requests && <SearchBox onSearch={setSearch} />}</div>
    <MemberList key={`${requests}:${search}`} api={api} club={club} requests={requests} search={search} /></>;
}
function MemberList({ api, club, requests, search }: { api: Api; club: Club; requests: boolean; search: string }) {
  const { t, locale } = useLocale();
  const pagination = usePagination();
  const query = useQuery({ queryKey: ['members', club.id, requests, search, pagination.cursor], queryFn: ({ signal }) => api.members(club.id, requests, search, pagination.cursor, signal) });
  const action = useAction();
  const [rejecting, setRejecting] = useState<Model['Member'] | null>(null);
  const client = useQueryClient();
  const rejection = useMutation({ mutationFn: (reason: string) => { if (!rejecting) throw new Error('No member selected'); return api.reject(rejecting, reason); }, onSuccess: async () => { setRejecting(null); await client.invalidateQueries(); } });
  return <section className="panel">{action.notice}<DataPanel loading={query.isPending} error={query.error} empty={!query.data?.items.length} retry={() => void query.refetch()}>
    <div className="table-wrap"><table><thead><tr><th>{t('name')}</th><th>{t('username')}</th><th>{t('email')}</th><th>{t('requested')}</th><th>{t('actions')}</th></tr></thead><tbody>{query.data?.items.map(row => <tr key={row.id}><td><strong>{row.displayName}</strong>{row.message && <small>{row.message}</small>}</td><td>{row.username}</td><td>{row.emailMasked}</td><td>{new Date(row.createdAt).toLocaleDateString(locale)}</td><td><div className="row-actions">{requests ? <><button onClick={() => action.ask(`${t('approve')}: ${row.displayName}`, () => api.approve(row))}>{t('approve')}</button><button className="danger" onClick={() => { rejection.reset(); setRejecting(row); }}>{t('reject')}</button></> : <button className="danger" onClick={() => action.ask(`${t('remove')}: ${row.displayName}`, () => api.remove(row))}>{t('remove')}</button>}</div></td></tr>)}</tbody></table></div>
  </DataPanel><Pager pagination={pagination} nextCursor={query.data?.nextCursor} />
    {rejecting && <Modal title={`${t('reject')}: ${rejecting.displayName}`} onClose={() => setRejecting(null)} busy={rejection.isPending}><form onSubmit={event => { event.preventDefault(); rejection.mutate(String(new FormData(event.currentTarget).get('reason') ?? '')); }}><Field label={t('reason')}><textarea name="reason" maxLength={1000} rows={3} disabled={rejection.isPending} /></Field>{rejection.error && <ErrorNotice error={rejection.error} />}<div className="form-actions"><button type="button" disabled={rejection.isPending} onClick={() => setRejecting(null)}>{t('cancel')}</button><button className="primary" disabled={rejection.isPending}>{t('reject')}</button></div></form></Modal>}
  </section>;
}
export function UsersScreen({ api }: { api: Api }) {
  const [search, setSearch] = useState('');
  return <><div className="toolbar"><SearchBox onSearch={setSearch} /></div><UserList key={search} api={api} search={search} /></>;
}
function UserList({ api, search }: { api: Api; search: string }) {
  const { t } = useLocale();
  const pagination = usePagination();
  const query = useQuery({ queryKey: ['users', search, pagination.cursor], queryFn: ({ signal }) => api.users(search, pagination.cursor, signal) });
  const action = useAction();
  function change(user: User, body: { status?: User['status']; isPlatformAdmin?: boolean }, label: string) { action.ask(`${label}: ${user.displayName}`, () => api.updateUser(user, body)); }
  return <section className="panel">{action.notice}<DataPanel loading={query.isPending} error={query.error} empty={!query.data?.items.length} retry={() => void query.refetch()}>
    <div className="table-wrap"><table><thead><tr><th>{t('name')}</th><th>{t('email')}</th><th>{t('status')}</th><th>{t('role')}</th><th>{t('actions')}</th></tr></thead><tbody>{query.data?.items.map(row => <tr key={row.id}><td>{row.displayName}</td><td>{row.email}</td><td><Badge>{row.status}</Badge></td><td>{row.isPlatformAdmin ? t('platformAdmin') : '—'}</td><td><div className="row-actions"><button onClick={() => change(row, { status: row.status === 'ACTIVE' ? 'DISABLED' : 'ACTIVE' }, t(row.status === 'ACTIVE' ? 'disable' : 'enable'))}>{t(row.status === 'ACTIVE' ? 'disable' : 'enable')}</button><button onClick={() => change(row, { isPlatformAdmin: !row.isPlatformAdmin }, t(row.isPlatformAdmin ? 'demote' : 'promote'))}>{t(row.isPlatformAdmin ? 'demote' : 'promote')}</button></div></td></tr>)}</tbody></table></div>
  </DataPanel><Pager pagination={pagination} nextCursor={query.data?.nextCursor} /></section>;
}
export function AuditScreen({ api }: { api: Api }) {
  const { t } = useLocale();
  const [filters, setFilters] = useState<{ clubId?: string; from?: string; to?: string }>({});
  return <><form className="toolbar" onSubmit={event => { event.preventDefault(); const form = new FormData(event.currentTarget); const value = (key: string) => String(form.get(key) ?? '') || undefined; setFilters({ clubId: value('clubId'), from: value('from') ? new Date(value('from')! + 'T00:00:00Z').toISOString() : undefined, to: value('to') ? new Date(value('to')! + 'T23:59:59Z').toISOString() : undefined }); }}>
    <Field label={`${t('club')} ID`}><input name="clubId" pattern="[a-fA-F0-9-]{36}" /></Field><Field label={t('from')}><input name="from" type="date" /></Field><Field label={t('to')}><input name="to" type="date" /></Field><button>{t('search')}</button>
  </form><AuditList key={JSON.stringify(filters)} api={api} filters={filters} /></>;
}
function AuditList({ api, filters }: { api: Api; filters: { clubId?: string; from?: string; to?: string } }) {
  const { t, locale } = useLocale();
  const pagination = usePagination();
  const query = useQuery({ queryKey: ['audit', filters, pagination.cursor], queryFn: ({ signal }) => api.audit(filters.clubId, filters.from, filters.to, pagination.cursor, signal) });
  return <section className="panel"><DataPanel loading={query.isPending} error={query.error} empty={!query.data?.items.length} retry={() => void query.refetch()}>
    <div className="table-wrap"><table><thead><tr><th>{t('when')}</th><th>{t('actor')}</th><th>{t('event')}</th><th>{t('entity')}</th></tr></thead><tbody>{query.data?.items.map(row => <tr key={row.id}><td>{new Date(row.at).toLocaleString(locale)}</td><td><code>{row.actorUserId}</code></td><td>{row.action}</td><td><code>{row.entityType} / {row.entityId}</code></td></tr>)}</tbody></table></div>
  </DataPanel><Pager pagination={pagination} nextCursor={query.data?.nextCursor} /></section>;
}
