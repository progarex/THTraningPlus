import { useEffect, useRef, useState, type FormEvent } from 'react';
import type { Api } from './api';
import type { Club, Membership, Page, Self } from './models';
import { useLocale } from './locale';
import { PageHeading, Search } from './admin';
import { DataState, ErrorNotice, Field, Pager, Secret, useAction, useResource } from './ui';
import { Programming } from './programming';

export function Owner({ api, self, reloadSelf }: { api: Api; self: Self; reloadSelf: () => void }) {
  const { t } = useLocale(); const [clubId, setClubId] = useState(self.ownedClubs[0]?.id ?? ''); const [tab, setTab] = useState('requests');
  const club = self.ownedClubs.find(item => item.id === clubId) ?? self.ownedClubs[0];
  return <><PageHeading eyebrow={t('CLUB WORKSPACE', 'ESPACIO DEL CLUB')} title={t('Build your better.', 'Construye tu mejor versión.')} description={t('Your community. Your programming. One place to move forward.', 'Tu comunidad. Tu programación. Un lugar para avanzar.')} />
    <div className="toolbar"><Field label={t('Active club', 'Club activo')}><select value={club?.id ?? ''} onChange={event => setClubId(event.target.value)}>{self.ownedClubs.map(item => <option key={item.id} value={item.id}>{item.name}</option>)}</select></Field><span className="badge">{t('OWNER WORKSPACE', 'GESTIÓN DEL CLUB')}</span></div>
    {!club ? <section className="panel empty"><h2>{t('No assigned clubs', 'Sin clubes asignados')}</h2><p>{t('Ask an administrator to assign you to a club.', 'Pide al administrador que te asigne un club.')}</p><button onClick={reloadSelf}>{t('Refresh assignments', 'Actualizar asignaciones')}</button></section> :
      <><nav className="tabs" aria-label={t('Club sections', 'Secciones del club')}>{[['requests', t('Requests', 'Solicitudes')], ['members', t('Members', 'Miembros')], ['wods', t('Workouts', 'Entrenamientos')], ['profile', t('Club profile', 'Perfil del club')]].map(([key, label]) => <button key={key} aria-current={tab === key ? 'page' : undefined} onClick={() => setTab(key!)}>{label}</button>)}</nav><div key={`${club.id}:${tab}`}>{tab === 'requests' ? <People api={api} club={club} requests /> : tab === 'members' ? <People api={api} club={club} requests={false} /> : tab === 'wods' ? <Programming api={api} club={club} /> : <Profile api={api} club={club} onUpdated={reloadSelf} />}</div></>}
  </>;
}
function People({ api, club, requests }: { api: Api; club: Club; requests: boolean }) {
  const { t } = useLocale(); const [query, setQuery] = useState(''); const [cursor, setCursor] = useState<string | null>(null); const [secret, setSecret] = useState<string | null>(null);
  const people = useResource(() => api.request<Page<Membership>>(`/owner/clubs/${club.id}/${requests ? 'requests' : 'members'}?query=${encodeURIComponent(query)}${cursor ? `&cursor=${encodeURIComponent(cursor)}` : ''}`), [api, club.id, requests, query, cursor]);
  const action = useAction(people.reload);
  return <section className="panel"><div className="section-heading"><div><h2>{requests ? t('Membership requests', 'Solicitudes de membresía') : t('Your members', 'Tus miembros')}</h2><p>{requests ? t('Welcome the next part of your community.', 'Da la bienvenida a tu comunidad.') : t('Manage access within this club only.', 'Gestiona el acceso solo dentro de este club.')}</p></div>{!requests && <Search label={t('Search members', 'Buscar miembros')} onSearch={value => { setQuery(value); setCursor(null); }} />}</div>{action.notice}
    <DataState loading={people.loading} error={people.error} empty={!people.data?.items.length} retry={people.reload}><div className="rows">{people.data?.items.map(person => <article className="person-row" key={person.id}><div className="avatar" aria-hidden="true">{person.username.slice(0, 1).toUpperCase()}</div><div className="person-info"><h3>{person.displayName ?? person.username}</h3><p>@{person.username} {person.accountUsername && <small>· {t('Account', 'Cuenta')}: {person.accountUsername}</small>}</p>{requests && <><small>{new Date(person.createdAt).toLocaleDateString()}</small>{person.message && <p className="request-message">{person.message}</p>}</>}</div><div className="row-actions">
      {requests ? <><button className="primary" disabled={action.pending} onClick={() => void action.run(() => api.write(`/owner/requests/${person.id}/approve`, 'POST', undefined, person.version))}>{t('Approve', 'Aprobar')}</button><button className="danger" disabled={action.pending} onClick={() => action.ask(`${t('Reject request from', 'Rechazar solicitud de')} @${person.username}? ${t('They will wait 7 days to request again.', 'Deberá esperar 7 días para volver a solicitar.')}`, () => api.write(`/owner/requests/${person.id}/reject`, 'POST', {}, person.version))}>{t('Reject', 'Rechazar')}</button></> :
        <><button disabled={action.pending} onClick={() => action.ask(`${t('Reset member password for', 'Restablecer contraseña del miembro')} @${person.username}? ${t('This signs them out everywhere. Owner and admin accounts cannot be reset here.', 'Se cerrarán todas sus sesiones. No se pueden restablecer propietarios ni administradores aquí.')}`, async () => { const result = await api.write<{ temporaryPassword: string }>(`/owner/clubs/${club.id}/members/${person.userId}/reset-password`, 'POST', undefined, person.version); setSecret(result.temporaryPassword); })}>{t('Reset password', 'Restablecer contraseña')}</button><button className="danger" disabled={action.pending} onClick={() => action.ask(`${t('Remove', 'Eliminar')} @${person.username} ${t('from this club?', 'de este club?')}`, () => api.write(`/owner/clubs/${club.id}/members/${person.userId}`, 'DELETE', undefined, person.version))}>{t('Remove', 'Eliminar')}</button></>}
    </div></article>)}</div></DataState><Pager page={people.data} cursor={cursor} setCursor={setCursor} />{secret && <Secret value={secret} onClose={() => setSecret(null)} />}</section>;
}
export function ClubLogo({ api, club }: { api: Api; club: Club }) {
  const [url, setUrl] = useState<string | null>(null);
  const [error, setError] = useState<unknown>(null);
  useEffect(() => {
    let active = true; let objectUrl: string | undefined;
    setUrl(null); setError(null);
    if (club.hasLogo) api.request<Blob>(`/clubs/${club.id}/logo`).then(blob => {
      if (active) { objectUrl = URL.createObjectURL(blob); setUrl(objectUrl); }
    }).catch(failure => { if (active) { setUrl(null); setError(failure); } });
    return () => { active = false; if (objectUrl) URL.revokeObjectURL(objectUrl); };
  }, [api, club.id, club.version, club.hasLogo]);
  return <>{url ? <img className="club-logo" src={url} alt="" /> : <div className="club-mark" aria-hidden="true">{club.name.slice(0, 2).toUpperCase()}</div>}<ErrorNotice error={error} /></>;
}
export async function prepareLogo(file: File): Promise<Blob> {
  if (!['image/jpeg', 'image/png', 'image/webp'].includes(file.type) || file.size > 10 * 1024 * 1024) throw new Error('INVALID_IMAGE');
  const bitmap = await createImageBitmap(file);
  try {
    if (bitmap.width > 12000 || bitmap.height > 12000 || bitmap.width * bitmap.height > 24_000_000) throw new Error('INVALID_IMAGE');
    const scale = Math.min(1, 512 / Math.max(bitmap.width, bitmap.height));
    const canvas = document.createElement('canvas'); canvas.width = Math.max(1, Math.round(bitmap.width * scale)); canvas.height = Math.max(1, Math.round(bitmap.height * scale));
    const context = canvas.getContext('2d'); if (!context) throw new Error('INVALID_IMAGE');
    context.drawImage(bitmap, 0, 0, canvas.width, canvas.height);
    for (const quality of [0.85, 0.7, 0.55, 0.4, 0.25]) {
      const blob = await new Promise<Blob | null>(resolve => canvas.toBlob(resolve, 'image/webp', quality));
      if (blob?.type === 'image/webp' && blob.size <= 100 * 1024) return blob;
    }
    throw new Error('INVALID_IMAGE');
  } finally { bitmap.close(); }
}
function Profile({ api, club, onUpdated }: { api: Api; club: Club; onUpdated: () => void }) {
  const { t } = useLocale(); const [busy, setBusy] = useState(false); const [error, setError] = useState<unknown>(null); const [imageError, setImageError] = useState(false);
  const [preview, setPreview] = useState<string | null>(null); const [logo, setLogo] = useState<Blob | null>(null); const [converting, setConverting] = useState(false); const conversion = useRef(0);
  useEffect(() => () => { conversion.current++; }, []);
  useEffect(() => () => { if (preview) URL.revokeObjectURL(preview); }, [preview]);
  async function select(file?: File) {
    const revision = ++conversion.current; setLogo(null); setPreview(null); setImageError(false);
    if (!file) return; setConverting(true);
    try { const blob = await prepareLogo(file); if (revision === conversion.current) { setLogo(blob); setPreview(URL.createObjectURL(blob)); } }
    catch { if (revision === conversion.current) setImageError(true); } finally { if (revision === conversion.current) setConverting(false); }
  }
  async function saveDescription(event: FormEvent<HTMLFormElement>) {
    event.preventDefault(); const data = new FormData(event.currentTarget); setBusy(true); setError(null);
    try { await api.write(`/owner/clubs/${club.id}`, 'PATCH', { description: String(data.get('description')) }, club.version); onUpdated(); }
    catch (failure) { setError(failure); } finally { setBusy(false); }
  }
  async function upload() {
    if (!logo) return; setBusy(true); setError(null);
    try {
      const base64 = await new Promise<string>((resolve, reject) => { const reader = new FileReader(); reader.onerror = reject; reader.onload = () => resolve(String(reader.result).split(',')[1]!); reader.readAsDataURL(logo); });
      await api.write(`/owner/clubs/${club.id}/logo`, 'PUT', { webpBase64: base64 }, club.version); onUpdated();
    } catch (failure) { setError(failure); } finally { setBusy(false); }
  }
  return <div className="profile-grid"><section className="panel"><h2>{t('Club identity', 'Identidad del club')}</h2><p>{t('Make your club instantly recognizable.', 'Haz que tu club sea reconocible.')}</p>{preview ? <img className="logo-preview" src={preview} alt={t('New logo preview', 'Vista previa del nuevo logo')} /> : <ClubLogo api={api} club={club} />}
    <Field label={t('Choose a logo', 'Elegir un logo')} hint={t('PNG, JPEG or WebP · up to 10 MB source. Converted to WebP, max 512 × 512 and 100 KB.', 'PNG, JPEG o WebP · original hasta 10 MB. Se convierte a WebP, máximo 512 × 512 y 100 KB.')}><input type="file" accept="image/png,image/jpeg,image/webp" disabled={busy} onChange={event => void select(event.target.files?.[0])} /></Field>
    {converting && <p role="status">{t('Preparing image…', 'Preparando imagen…')}</p>}{imageError && <p role="alert" className="notice error">{t('Could not prepare image. Choose a smaller PNG, JPEG or WebP.', 'No se pudo preparar la imagen. Elige un PNG, JPEG o WebP más pequeño.')}</p>}{logo && <p>{Math.ceil(logo.size / 1024)} KB · WebP</p>}<button className="primary" disabled={!logo || busy || converting} onClick={() => void upload()}>{t('Upload logo', 'Subir logo')}</button></section>
    <section className="panel"><h2>{t('Your club story', 'La historia de tu club')}</h2><p>{club.name} · {club.city}</p><ErrorNotice error={error} /><form onSubmit={saveDescription}><fieldset disabled={busy}><Field label={t('Description', 'Descripción')}><textarea name="description" rows={8} maxLength={4000} defaultValue={club.description} /></Field><button className="primary">{busy ? t('Saving…', 'Guardando…') : t('Save description', 'Guardar descripción')}</button></fieldset></form></section></div>;
}
