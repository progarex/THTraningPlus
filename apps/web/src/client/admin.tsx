import { AdminLibrary } from './admin-library';
import { useState, type FormEvent } from 'react';
import type { Api } from './api';
import type { AppKey, Club, ClubWrite, Page, StatusSettings, User } from './models';
import { clubWriteSchema } from '../shared';
import { useLocale } from './locale';
import { DataState, ErrorNotice, Field, Modal, Pager, Secret, useAction, useResource } from './ui';

export function Admin({ api }: { api: Api }) {
  const [tab, setTab] = useState<'clubs' | 'owners' | 'keys' | 'settings' | 'library'>('clubs'); const { t } = useLocale();
  return <><PageHeading title={t('A stronger community.', 'Una comunidad más fuerte.')} description={t('Manage clubs and the people who lead them.', 'Gestiona los clubes y a quienes los lideran.')} eyebrow={t('PLATFORM', 'PLATAFORMA')} />
    <nav className="tabs" aria-label={t('Administration', 'Administración')}><button aria-current={tab === 'clubs' ? 'page' : undefined} onClick={() => setTab('clubs')}>{t('Clubs', 'Clubes')}</button><button aria-current={tab === 'owners' ? 'page' : undefined} onClick={() => setTab('owners')}>{t('Owners', 'Propietarios')}</button><button aria-current={tab === 'keys' ? 'page' : undefined} onClick={() => setTab('keys')}>{t('App keys', 'Claves de aplicación')}</button><button aria-current={tab === 'settings' ? 'page' : undefined} onClick={() => setTab('settings')}>{t('Status settings', 'Configuración de estado')}</button><button aria-current={tab === 'library' ? 'page' : undefined} onClick={() => setTab('library')}>{t('Library approval', 'Aprobaci?n de biblioteca')}</button></nav>
    {tab === 'clubs' ? <AdminClubs api={api} /> : tab === 'owners' ? <AdminOwners api={api} /> : tab === 'keys' ? <AdminAppKeys api={api} /> : tab === 'library' ? <AdminLibrary api={api} /> : <AdminStatusSettings api={api} />}</>;
}
export function AdminAppKeys({ api }: { api: Api }) {
  const { t } = useLocale(); const [cursor, setCursor] = useState<string | null>(null);
  const keys = useResource(() => api.request<Page<AppKey>>(`/admin/app-keys${cursor ? `?cursor=${encodeURIComponent(cursor)}` : ''}`), [api, cursor]);
  const [busy, setBusy] = useState(false); const [error, setError] = useState<unknown>(null);
  const [refreshed, setRefreshed] = useState(false);
  const action = useAction(keys.reload);
  async function create(event: FormEvent<HTMLFormElement>) {
    event.preventDefault(); const form = event.currentTarget; const data = new FormData(form);
    const label = String(data.get('label')).trim(), key = String(data.get('key')).trim();
    setBusy(true); setError(null);
    try {
      await api.write<AppKey>('/admin/app-keys/register', 'POST', { label, key });
      form.reset(); keys.reload();
    } catch (failure) { setError(failure); } finally { setBusy(false); }
  }
  const timestamp = (value: string | null) => value ? new Date(value).toLocaleString() : t('Never', 'Nunca');
  return <section className="panel"><h2>{t('App keys', 'Claves de aplicación')}</h2><p>{t('Android release builds generate their keys. Register a build key here only for manual recovery. At most two keys can be active; keys identify builds, not users.', 'Las versiones Android generan sus claves. Registra una clave aqu\u00ed solo para recuperaci\u00f3n manual. Puede haber dos claves activas; identifican versiones, no usuarios.')}</p>
    <p>{t('The Android configuration cache loads automatically at startup. Refresh manually after external configuration changes.', 'La cach\u00e9 se carga autom\u00e1ticamente al iniciar. Actual\u00edzala tras cambios externos.')}</p><button disabled={busy || action.pending} onClick={() => { setRefreshed(false); void action.run(async () => { await api.write('/admin/app-keys/refresh', 'POST', {}); setRefreshed(true); }); }}>{t('Refresh Android configuration cache', 'Actualizar caché de configuración de Android')}</button>{refreshed && <p role="status">{t('Android configuration cache refreshed.', 'Caché de configuración de Android actualizada.')}</p>}
    <form onSubmit={create}><fieldset disabled={busy || action.pending}><Field label={t('Release label', 'Etiqueta de versi\u00f3n')}><input name="label" required maxLength={100} autoComplete="off" /></Field><Field label={t('Android build key', 'Clave de compilaci\u00f3n Android')}><input name="key" type="password" required minLength={43} maxLength={43} pattern="[A-Za-z0-9_-]{43}" autoComplete="off" /></Field><button className="primary" disabled={keys.loading || !!keys.error || (keys.data?.items.filter(key => key.status === 'ACTIVE').length ?? 0) >= 2}>{busy ? t('Registering\u2026', 'Registrando\u2026') : t('Register build key', 'Registrar clave de versi\u00f3n')}</button></fieldset></form><ErrorNotice error={error} />{action.notice}
    <DataState loading={keys.loading} error={keys.error} empty={!keys.data?.items.length} retry={keys.reload}><div className="rows">{keys.data?.items.map(key => <article className="person-row" key={key.id}><div className="person-info"><h3>{key.label}</h3><dl><dt>{t('ID', 'ID')}</dt><dd>{key.id}</dd><dt>{t('Status', 'Estado')}</dt><dd>{key.status === 'ACTIVE' ? t('Active', 'Activa') : t('Revoked', 'Revocada')}</dd><dt>{t('Created', 'Creada')}</dt><dd>{timestamp(key.createdAt)}</dd><dt>{t('Revoked', 'Revocada')}</dt><dd>{timestamp(key.revokedAt)}</dd><dt>{t('Last used', 'Último uso')}</dt><dd>{timestamp(key.lastUsedAt)}</dd></dl></div>{key.status === 'ACTIVE' && <button className="danger" disabled={busy || action.pending} onClick={() => action.ask(`${t('Revoke this key? Android builds using it will lose online access:', '¿Revocar esta clave? Las versiones de Android que la usan perderán acceso en línea:')} ${key.label}`, () => api.write(`/admin/app-keys/${encodeURIComponent(key.id)}/revoke`, 'POST', {}))}>{t('Revoke', 'Revocar')}</button>}</article>)}</div></DataState><Pager page={keys.data} cursor={cursor} setCursor={setCursor} />
  </section>;
}
export function AdminStatusSettings({ api }: { api: Api }) {
  const { t } = useLocale(); const settings = useResource(() => api.request<StatusSettings>('/admin/status-settings'), [api]);
  const [busy, setBusy] = useState(false); const [error, setError] = useState<unknown>(null); const [saved, setSaved] = useState(false);
  async function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault(); const data = new FormData(event.currentTarget); setBusy(true); setError(null); setSaved(false);
    try {
      await api.write<StatusSettings>('/admin/status-settings', 'PUT', { minAppVersion: String(data.get('minAppVersion')).trim(), features: { clubs: data.get('clubs') === 'on' } });
      setSaved(true); settings.reload();
    } catch (failure) { setError(failure); } finally { setBusy(false); }
  }
  return <section className="panel"><h2>{t('Status settings', 'Configuración de estado')}</h2><p>{t('These settings control Android online club features.', 'Estos ajustes controlan las funciones de clubes en línea de Android.')}</p><ErrorNotice error={error} />{saved && <p role="status">{t('Settings saved.', 'Configuración guardada.')}</p>}<DataState loading={settings.loading} error={settings.error} retry={settings.reload}>{settings.data && <form onSubmit={submit}><fieldset disabled={busy}><Field label={t('Minimum app version', 'Versión mínima de la aplicación')}><input name="minAppVersion" required maxLength={50} defaultValue={settings.data.minAppVersion} /></Field><label className="check"><input name="clubs" type="checkbox" defaultChecked={settings.data.features.clubs} />{t('Enable clubs', 'Activar clubes')}</label><button className="primary">{busy ? t('Saving…', 'Guardando…') : t('Save settings', 'Guardar configuración')}</button></fieldset></form>}</DataState></section>;
}
export function PageHeading({ title, description, eyebrow }: { title: string; description: string; eyebrow: string }) {
  return <div className="page-heading"><p className="eyebrow">{eyebrow}</p><h1>{title}</h1><p>{description}</p></div>;
}
export function Search({ onSearch, label }: { onSearch: (value: string) => void; label: string }) {
  const { t } = useLocale();
  return <form className="search-form" onSubmit={event => { event.preventDefault(); onSearch(String(new FormData(event.currentTarget).get('query'))); }}><label className="sr-only" htmlFor="search">{label}</label><input id="search" name="query" type="search" placeholder={label} maxLength={100} /><button>{t('Search', 'Buscar')}</button></form>;
}
function AdminClubs({ api }: { api: Api }) {
  const { t } = useLocale(); const [query, setQuery] = useState(''); const [cursor, setCursor] = useState<string | null>(null);
  const [editing, setEditing] = useState<Club | 'new' | null>(null); const [assigning, setAssigning] = useState<Club | null>(null);
  const clubs = useResource(() => api.request<Page<Club>>(`/admin/clubs?query=${encodeURIComponent(query)}${cursor ? `&cursor=${encodeURIComponent(cursor)}` : ''}`), [api, query, cursor]);
  const action = useAction(clubs.reload);
  return <><div className="toolbar"><Search label={t('Search clubs', 'Buscar clubes')} onSearch={value => { setQuery(value); setCursor(null); }} /><button className="primary" onClick={() => setEditing('new')}>＋ {t('New club', 'Nuevo club')}</button></div>
    <section className="panel">{action.notice}<DataState loading={clubs.loading} error={clubs.error} empty={!clubs.data?.items.length} retry={clubs.reload}><div className="card-grid">{clubs.data?.items.map(club => <article className="club-card" key={club.id}><div className="club-mark" aria-hidden="true">{club.name.slice(0, 2).toUpperCase()}</div><div><span className="badge">{club.archived ? t('Archived', 'Archivado') : club.isListed ? t('Listed', 'Visible') : t('Unlisted', 'Oculto')}</span><h2>{club.name}</h2><p>{club.city} · {club.timeZone}</p></div><div className="row-actions"><button onClick={() => setEditing(club)}>{t('Edit', 'Editar')}</button><button onClick={() => setAssigning(club)}>{t('Assign owners', 'Asignar propietarios')}</button><button className="danger" disabled={action.pending} onClick={() => action.ask(`${club.archived ? t('Restore', 'Restaurar') : t('Archive', 'Archivar')}: ${club.name}?`, () => api.write(`/admin/clubs/${club.id}`, 'PATCH', { archived: !club.archived }, club.version))}>{club.archived ? t('Restore', 'Restaurar') : t('Archive', 'Archivar')}</button></div></article>)}</div></DataState><Pager page={clubs.data} cursor={cursor} setCursor={setCursor} /></section>
    {editing && <ClubEditor api={api} club={editing === 'new' ? undefined : editing} onClose={() => setEditing(null)} onSaved={() => { setEditing(null); clubs.reload(); }} />}
    {assigning && <AssignOwners api={api} club={assigning} onClose={() => setAssigning(null)} onSaved={() => { setAssigning(null); clubs.reload(); }} />}</>;
}
function ClubEditor({ api, club, onClose, onSaved }: { api: Api; club?: Club | undefined; onClose: () => void; onSaved: () => void }) {
  const { t } = useLocale(); const [busy, setBusy] = useState(false); const [error, setError] = useState<unknown>(null); const [invalid, setInvalid] = useState(false);
  async function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault(); const data = new FormData(event.currentTarget);
    const body: ClubWrite = { name: String(data.get('name')).trim(), city: String(data.get('city')).trim(), timeZone: String(data.get('timeZone')).trim(), description: String(data.get('description')), isListed: data.get('isListed') === 'on' };
    if (!clubWriteSchema.safeParse(body).success) { setInvalid(true); return; }
    setInvalid(false); setBusy(true); setError(null);
    try { await api.write(club ? `/admin/clubs/${club.id}` : '/admin/clubs', club ? 'PATCH' : 'POST', body, club?.version); onSaved(); }
    catch (failure) { setError(failure); } finally { setBusy(false); }
  }
  return <Modal title={club ? t('Edit club', 'Editar club') : t('Create a club', 'Crear un club')} onClose={onClose} busy={busy}><form onSubmit={submit}><fieldset disabled={busy}><div className="form-grid">
    <Field label={t('Club name', 'Nombre del club')}><input name="name" required maxLength={120} defaultValue={club?.name} /></Field>
    <Field label={t('City', 'Ciudad')}><input name="city" maxLength={100} defaultValue={club?.city} /></Field>
    <Field label={t('IANA time zone', 'Zona horaria IANA')} hint="Europe/Madrid · America/Santiago · UTC"><input name="timeZone" required maxLength={100} defaultValue={club?.timeZone ?? Intl.DateTimeFormat().resolvedOptions().timeZone} /></Field></div>
    <Field label={t('Description', 'Descripción')}><textarea name="description" maxLength={4000} rows={4} defaultValue={club?.description} /></Field>
    <label className="check"><input type="checkbox" name="isListed" defaultChecked={club?.isListed ?? true} />{t('Visible in club discovery', 'Visible en el directorio de clubes')}</label>
    {invalid && <p role="alert" className="notice error">{t('Check the name and use a valid IANA time zone.', 'Revisa el nombre y usa una zona horaria IANA válida.')}</p>}<ErrorNotice error={error} /><div className="form-actions"><button type="button" onClick={onClose}>{t('Cancel', 'Cancelar')}</button><button className="primary">{busy ? t('Saving…', 'Guardando…') : t('Save club', 'Guardar club')}</button></div></fieldset></form></Modal>;
}
function AssignOwners({ api, club, onClose, onSaved }: { api: Api; club: Club; onClose: () => void; onSaved: () => void }) {
  const { t } = useLocale(); const [query, setQuery] = useState(''); const [cursor, setCursor] = useState<string | null>(null); const [chosen, setChosen] = useState<User[]>([]);
  const owners = useResource(() => api.request<Page<User>>(`/admin/owners?query=${encodeURIComponent(query)}${cursor ? `&cursor=${encodeURIComponent(cursor)}` : ''}`), [api, query, cursor]);
  const [confirm, setConfirm] = useState(false); const action = useAction(onSaved);
  return <Modal title={`${t('Assign owners', 'Asignar propietarios')} · ${club.name}`} onClose={onClose} busy={action.pending}>
    <p>{t('This replaces the complete owner list. Select every owner who should retain access, then confirm. Existing assignments are not preselected.', 'Esto reemplaza la lista completa. Selecciona a todos los propietarios que deben conservar acceso y confirma. No se preseleccionan asignaciones actuales.')}</p>
    <Search label={t('Search owners', 'Buscar propietarios')} onSearch={value => { setQuery(value); setCursor(null); }} />
    <DataState loading={owners.loading} error={owners.error} empty={!owners.data?.items.length} retry={owners.reload}>{owners.data?.items.filter(user => user.enabled).map(user => <label key={user.id} className="check selection"><input type="checkbox" checked={chosen.some(item => item.id === user.id)} onChange={event => { setConfirm(false); setChosen(value => event.target.checked ? [...value, user] : value.filter(item => item.id !== user.id)); }} />{user.displayName} <small>@{user.username}</small></label>)}</DataState><Pager page={owners.data} cursor={cursor} setCursor={setCursor} />
    <p>{t('Selected', 'Seleccionados')}: {chosen.map(user => user.username).join(', ') || t('None', 'Ninguno')}</p><label className="check"><input type="checkbox" checked={confirm} onChange={event => setConfirm(event.target.checked)} />{t('I confirm this complete replacement, including removing unselected owners.', 'Confirmo este reemplazo completo, incluida la retirada de propietarios no seleccionados.')}</label>{action.notice}
    <div className="form-actions"><button disabled={action.pending} onClick={onClose}>{t('Cancel', 'Cancelar')}</button><button className="primary" disabled={!confirm || action.pending} onClick={() => void action.run(() => api.write(`/admin/clubs/${club.id}/owners`, 'PUT', { userIds: chosen.map(user => user.id) }, club.version))}>{t('Save assignments', 'Guardar asignaciones')}</button></div>
  </Modal>;
}
function AdminOwners({ api }: { api: Api }) {
  const { t } = useLocale(); const [query, setQuery] = useState(''); const [cursor, setCursor] = useState<string | null>(null); const [creating, setCreating] = useState(false); const [secret, setSecret] = useState<string | null>(null);
  const owners = useResource(() => api.request<Page<User>>(`/admin/owners?query=${encodeURIComponent(query)}${cursor ? `&cursor=${encodeURIComponent(cursor)}` : ''}`), [api, query, cursor]);
  const action = useAction(owners.reload);
  return <><div className="toolbar"><Search label={t('Search owners', 'Buscar propietarios')} onSearch={value => { setQuery(value); setCursor(null); }} /><button className="primary" onClick={() => setCreating(true)}>＋ {t('Create owner', 'Crear propietario')}</button></div><section className="panel">{action.notice}
    <DataState loading={owners.loading} error={owners.error} empty={!owners.data?.items.length} retry={owners.reload}><div className="rows">{owners.data?.items.map(user => <article className="person-row" key={user.id}><div className="avatar" aria-hidden="true">{user.displayName.slice(0, 1)}</div><div className="person-info"><h2>{user.displayName}</h2><p>@{user.username} · {user.enabled ? t('Enabled', 'Activo') : t('Disabled', 'Desactivado')}</p></div><div className="row-actions"><button disabled={action.pending} onClick={() => action.ask(`${t('Reset password for', 'Restablecer contraseña de')} @${user.username}?`, async () => { const response = await api.write<{ temporaryPassword: string }>(`/admin/owners/${user.id}/reset-password`, 'POST', undefined, user.version); setSecret(response.temporaryPassword); })}>{t('Reset password', 'Restablecer contraseña')}</button><button className="danger" disabled={action.pending} onClick={() => action.ask(`${user.enabled ? t('Disable', 'Desactivar') : t('Enable', 'Activar')} @${user.username}?`, () => api.write(`/admin/owners/${user.id}`, 'PATCH', { enabled: !user.enabled }, user.version))}>{user.enabled ? t('Disable', 'Desactivar') : t('Enable', 'Activar')}</button></div></article>)}</div></DataState><Pager page={owners.data} cursor={cursor} setCursor={setCursor} /></section>
    {creating && <CreateOwner api={api} onClose={() => setCreating(false)} onCreated={value => { setCreating(false); setSecret(value); owners.reload(); }} />}{secret && <Secret value={secret} onClose={() => setSecret(null)} />}</>;
}
function CreateOwner({ api, onClose, onCreated }: { api: Api; onClose: () => void; onCreated: (secret: string) => void }) {
  const { t } = useLocale(); const [busy, setBusy] = useState(false); const [error, setError] = useState<unknown>(null);
  async function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault(); const data = new FormData(event.currentTarget); setBusy(true); setError(null);
    try { const result = await api.write<{ user: User; temporaryPassword: string }>('/admin/owners', 'POST', { username: String(data.get('username')), displayName: String(data.get('displayName')).trim() }); onCreated(result.temporaryPassword); }
    catch (failure) { setError(failure); } finally { setBusy(false); }
  }
  return <Modal title={t('Create owner', 'Crear propietario')} onClose={onClose} busy={busy}><form onSubmit={submit}><fieldset disabled={busy}><Field label={t('Platform username', 'Usuario de plataforma')}><input name="username" autoComplete="off" autoCapitalize="none" pattern={'[A-Za-z0-9._\\-]{3,30}'} required minLength={3} maxLength={30} /></Field><Field label={t('Display name', 'Nombre visible')}><input name="displayName" maxLength={100} required /></Field><p>{t('A temporary password is generated securely and shown once after creation.', 'Se genera una contraseña temporal segura y se muestra una sola vez.')}</p><ErrorNotice error={error} /><div className="form-actions"><button type="button" onClick={onClose}>{t('Cancel', 'Cancelar')}</button><button className="primary">{busy ? t('Creating…', 'Creando…') : t('Create owner', 'Crear propietario')}</button></div></fieldset></form></Modal>;
}
