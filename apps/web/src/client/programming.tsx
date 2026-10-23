import { useState, type FormEvent } from 'react';
import { ApiError, type Api } from './api';
import type { Club, Page, Wod, WodWrite, Workout } from './models';
import { useLocale } from './locale';
import { DataState, ErrorNotice, Field, Modal, Pager, useAction, useResource } from './ui';
import { WorkoutBuilder } from './builder';
import { addDays, clubToday, loadLibrary, newWorkout, validWorkout, WorkoutSummary } from './workouts';

export function Programming({ api, club }: { api: Api; club: Club }) {
  const { t } = useLocale(); const [range, setRange] = useState(() => { const from = clubToday(club.timeZone); return { from, to: addDays(from, 6) }; });
  const [invalid, setInvalid] = useState(false); const [editing, setEditing] = useState<Wod | 'new' | null>(null); const [cursor, setCursor] = useState<string | null>(null);
  const [duplicating, setDuplicating] = useState<Wod | null>(null);
  const [copyingWeek, setCopyingWeek] = useState(false);
  const [copiedTo, setCopiedTo] = useState<{ from: string; to: string; count: number } | null>(null);
  const list = useResource(() => api.request<Page<Wod>>(`/owner/clubs/${club.id}/wods?from=${range.from}&to=${range.to}${cursor ? `&cursor=${encodeURIComponent(cursor)}` : ''}`), [api, club.id, range.from, range.to, cursor]);
  const action = useAction(list.reload);
  return <><div className="toolbar"><form className="range-form" onSubmit={event => { event.preventDefault(); const data = new FormData(event.currentTarget); const from = String(data.get('from')); const to = String(data.get('to')); if (from > to || to > addDays(from, 93)) { setInvalid(true); return; } setInvalid(false); setRange({ from, to }); setCursor(null); }}><Field label={t('From', 'Desde')}><input type="date" name="from" defaultValue={range.from} required /></Field><Field label={t('To', 'Hasta')}><input type="date" name="to" defaultValue={range.to} required /></Field><button>{t('Show workouts', 'Mostrar entrenamientos')}</button></form><button className="primary" onClick={() => setEditing('new')}>＋ {t('New workout', 'Nuevo entrenamiento')}</button></div>
    <div className="toolbar"><button disabled={action.pending} onClick={() => { setCopiedTo(null); setCopyingWeek(true); }}>{t('Copy week', 'Copiar semana')}</button></div>
    {invalid && <p role="alert" className="notice error">{t('Choose an ordered date range of at most 94 days.', 'Elige un intervalo ordenado de hasta 94 días.')}</p>}<p className="muted">{t('Club dates use', 'Las fechas del club usan')} {club.timeZone} · {t('Publishing times use UTC.', 'La hora de publicación usa UTC.')}</p>
    {copiedTo && <p role="status">{t('New draft copies created', 'Nuevas copias en borrador creadas')}: {copiedTo.count} · {copiedTo.from}{copiedTo.to !== copiedTo.from ? ` – ${copiedTo.to}` : ''}. {t('Review before publishing.', 'Revisa antes de publicar.')}</p>}
    <section className="panel">{action.notice}<DataState loading={list.loading} error={list.error} empty={!list.data?.items.length} retry={list.reload}><div className="wod-grid">{list.data?.items.map(wod => <article className="wod-card" key={wod.id}><div className="wod-meta"><span className="badge">{wod.status === 'DRAFT' ? t('Draft', 'Borrador') : wod.status === 'SCHEDULED' ? t('Scheduled', 'Programado') : t('Published', 'Publicado')}</span><small>{wod.date} · {wod.track} · #{wod.sortOrder}</small></div><h2>{wod.title}</h2>{wod.publishAt && <p>{t('Publishes', 'Se publica')}: {new Date(wod.publishAt).toLocaleString()} ({t('your local time', 'tu hora local')})</p>}<WorkoutSummary workout={wod.workout} />{wod.notes && <p>{wod.notes}</p>}<div className="row-actions"><button onClick={() => setEditing(wod)}>{t('Edit', 'Editar')}</button><button disabled={action.pending} aria-label={`${t('Duplicate workout', 'Duplicar entrenamiento')}: ${wod.title}`} onClick={() => { setCopiedTo(null); setDuplicating(wod); }}>{t('Duplicate', 'Duplicar')}</button>{wod.status !== 'PUBLISHED' && <button disabled={action.pending} onClick={() => action.ask(`${t('Publish now', 'Publicar ahora')}: ${wod.title}?`, () => api.write(`/owner/wods/${wod.id}/publish`, 'POST', { publishAt: null }, wod.version))}>{t('Publish now', 'Publicar ahora')}</button>}<button className="danger" disabled={action.pending} onClick={() => action.ask(`${t('Delete workout', 'Eliminar entrenamiento')}: ${wod.title}?`, () => api.write(`/owner/wods/${wod.id}`, 'DELETE', undefined, wod.version))}>{t('Delete', 'Eliminar')}</button></div></article>)}</div></DataState><Pager page={list.data} cursor={cursor} setCursor={setCursor} /></section>
    {duplicating && <DuplicateWod api={api} club={club} wod={duplicating} onClose={() => setDuplicating(null)} onSaved={date => { setDuplicating(null); setCursor(null); setRange({ from: date, to: date }); setCopiedTo({ from: date, to: date, count: 1 }); list.reload(); }} />}
    {copyingWeek && <CopyWeek api={api} club={club} initialFrom={range.from} onClose={() => setCopyingWeek(false)} onSaved={(from, count) => { const to = addDays(from, 6); setCopyingWeek(false); setCursor(null); setRange({ from, to }); setCopiedTo({ from, to, count }); list.reload(); }} />}
    {editing && <WodEditor api={api} club={club} row={editing === 'new' ? undefined : editing} onClose={() => setEditing(null)} onSaved={() => { setEditing(null); list.reload(); }} />}</>;
}
function CopyWeek({ api, club, initialFrom, onClose, onSaved }: { api: Api; club: Club; initialFrom: string; onClose: () => void; onSaved: (from: string, count: number) => void }) {
  const { t } = useLocale(); const [sourceFrom, setSourceFrom] = useState(initialFrom); const [targetFrom, setTargetFrom] = useState(() => addDays(initialFrom, 7));
  const [snapshot, setSnapshot] = useState<Wod[] | null>(null); const [busy, setBusy] = useState(false); const [error, setError] = useState<unknown>(null);
  async function review(event: FormEvent<HTMLFormElement>) {
    event.preventDefault(); setBusy(true); setError(null); setSnapshot(null);
    try {
      const page = await api.request<Page<Wod>>(`/owner/clubs/${encodeURIComponent(club.id)}/wods?from=${sourceFrom}&to=${addDays(sourceFrom, 6)}&limit=100`);
      if (page.nextCursor !== null || page.items.length > 100) throw new ApiError(422, 'COPY_WEEK_LIMIT_EXCEEDED');
      setSnapshot(page.items);
    } catch (failure) { setError(failure); } finally { setBusy(false); }
  }
  async function copy() {
    if (!snapshot) return;
    setBusy(true); setError(null);
    try {
      const result = await api.write<Page<Wod>>(`/owner/clubs/${encodeURIComponent(club.id)}/wods/copy-week`, 'POST', { sourceFrom, targetFrom, sourceVersions: snapshot.map(({ id, version }) => ({ id, version })) });
      onSaved(targetFrom, result.items.length);
    } catch (failure) { setError(failure); setSnapshot(null); } finally { setBusy(false); }
  }
  return <Modal title={t('Copy week', 'Copiar semana')} onClose={onClose} busy={busy}><p>{t('Choose any seven consecutive club dates, then review a fresh source snapshot before confirming. Every copy is a new draft with no publication schedule. Existing workouts are not replaced.', 'Elige siete fechas consecutivas del club y revisa una instantánea actualizada antes de confirmar. Cada copia será un nuevo borrador sin publicación programada. No se reemplazan entrenamientos existentes.')}</p><p>{t('Club dates use', 'Las fechas del club usan')} {club.timeZone}. {t('Maximum 100 source workouts per copy.', 'Máximo 100 entrenamientos de origen por copia.')}</p>
    <form onSubmit={review}><fieldset disabled={busy}><div className="form-grid"><Field label={t('Source seven-day start', 'Inicio de siete días de origen')}><input type="date" required value={sourceFrom} onChange={event => { setSourceFrom(event.target.value); setSnapshot(null); setError(null); }} /></Field><Field label={t('Destination seven-day start', 'Inicio de siete días de destino')}><input type="date" required value={targetFrom} onChange={event => { setTargetFrom(event.target.value); setSnapshot(null); setError(null); }} /></Field></div><button>{busy ? t('Loading…', 'Cargando…') : t('Review seven-day copy', 'Revisar copia de siete días')}</button></fieldset></form>
    {snapshot && <section aria-label={t('Copy review', 'Revisión de copia')}><p><strong>{t('Source', 'Origen')}: {sourceFrom} – {addDays(sourceFrom, 6)}</strong></p><p><strong>{t('Destination', 'Destino')}: {targetFrom} – {addDays(targetFrom, 6)}</strong></p><p>{t('Draft copies to create', 'Copias en borrador por crear')}: {snapshot.length}</p>{!snapshot.length && <p>{t('The source week is empty. No workouts will be created.', 'La semana de origen está vacía. No se crearán entrenamientos.')}</p>}<ul>{snapshot.map(wod => <li key={wod.id}>{wod.date} · {wod.title} → {addDays(targetFrom, Math.round((Date.parse(wod.date) - Date.parse(sourceFrom)) / 86400000))} · {t('Draft', 'Borrador')}</li>)}</ul><p>{t('If the source week changes, copying is refused. Review it again; nothing is automatically retried.', 'Si cambia la semana de origen, se rechazará la copia. Revísala de nuevo; no se reintenta automáticamente.')}</p></section>}
    <ErrorNotice error={error} /><div className="form-actions"><button disabled={busy} onClick={onClose}>{t('Cancel', 'Cancelar')}</button>{snapshot && <button className="primary" disabled={busy} onClick={() => void copy()}>{busy ? t('Copying…', 'Copiando…') : t('Copy week as drafts', 'Copiar semana como borradores')}</button>}</div></Modal>;
}
function DuplicateWod({ api, club, wod, onClose, onSaved }: { api: Api; club: Club; wod: Wod; onClose: () => void; onSaved: (date: string) => void }) {
  const { t } = useLocale(); const [date, setDate] = useState(() => addDays(wod.date, 7));
  const [busy, setBusy] = useState(false); const [error, setError] = useState<unknown>(null);
  async function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault(); setBusy(true); setError(null);
    try { await api.write<Wod>(`/owner/wods/${encodeURIComponent(wod.id)}/duplicate`, 'POST', { date }, wod.version); onSaved(date); }
    catch (failure) { setError(failure); } finally { setBusy(false); }
  }
  return <Modal title={t('Duplicate workout', 'Duplicar entrenamiento')} onClose={onClose} busy={busy}><p>{wod.title} · {wod.date}</p><p>{t('A new draft will be created. The original and any existing destination workouts are unchanged. Review and publish the copy separately.', 'Se creará un nuevo borrador. El original y los entrenamientos existentes en destino no cambian. Revisa y publica la copia por separado.')}</p><p>{t('Club dates use', 'Las fechas del club usan')} {club.timeZone}.</p><form onSubmit={submit}><fieldset disabled={busy}><Field label={t('Destination club date', 'Fecha de destino del club')}><input type="date" required value={date} onChange={event => setDate(event.target.value)} /></Field><ErrorNotice error={error} /><div className="form-actions"><button type="button" onClick={onClose}>{t('Cancel', 'Cancelar')}</button><button className="primary">{busy ? t('Copying…', 'Copiando…') : t('Create draft copy', 'Crear copia en borrador')}</button></div></fieldset></form></Modal>;
}
export function WodEditor({ api, club, row, onClose, onSaved }: { api: Api; club: Club; row?: Wod | undefined; onClose: () => void; onSaved: () => void }) {
  const { t } = useLocale(); const library = useResource(loadLibrary, []);
  const [workout, setWorkout] = useState<Workout>(() => row?.workout ?? newWorkout()); const [title, setTitle] = useState(row?.title ?? '');
  const [search, setSearch] = useState(''); const [status, setStatus] = useState<Wod['status']>(row?.status ?? 'DRAFT');
  const [busy, setBusy] = useState(false); const [error, setError] = useState<unknown>(null); const [invalid, setInvalid] = useState<'workout' | 'schedule' | null>(null);
  async function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault(); if (!library.data || !validWorkout(workout, library.data.movements)) { setInvalid('workout'); return; }
    const data = new FormData(event.currentTarget); const raw = String(data.get('publishAt') ?? '');
    const instant = status === 'SCHEDULED' && raw ? new Date(`${raw}Z`) : null;
    if (status === 'SCHEDULED' && (!instant || !Number.isFinite(instant.getTime()) || instant.getTime() <= Date.now())) { setInvalid('schedule'); return; }
    const body: WodWrite = { date: String(data.get('date')), title: title.trim(), track: String(data.get('track')).trim(), sortOrder: Number(data.get('sortOrder')),
      workout, notes: String(data.get('notes')), status, publishAt: instant?.toISOString() ?? null };
    setBusy(true); setError(null); setInvalid(null);
    try { await api.write(row ? `/owner/wods/${row.id}` : `/owner/clubs/${club.id}/wods`, row ? 'PUT' : 'POST', body, row?.version); onSaved(); }
    catch (failure) { setError(failure); } finally { setBusy(false); }
  }
  return <Modal title={row ? t('Edit workout', 'Editar entrenamiento') : t('Create a workout', 'Crear un entrenamiento')} onClose={onClose} busy={busy}><form onSubmit={submit}><fieldset disabled={busy}><div className="form-grid">
    <Field label={t('Title', 'Título')}><input required value={title} maxLength={120} onChange={event => setTitle(event.target.value)} /></Field>
    <Field label={t('Club date', 'Fecha del club')}><input name="date" type="date" required defaultValue={row?.date ?? clubToday(club.timeZone)} /></Field>
    <Field label={t('Track', 'Línea de entrenamiento')}><input name="track" required maxLength={60} defaultValue={row?.track ?? 'WOD'} /></Field>
    <Field label={t('Display order', 'Orden de visualización')}><input name="sortOrder" type="number" required min={0} max={10000} defaultValue={row?.sortOrder ?? 0} /></Field></div>
    <div className="library-picker"><div className="section-heading"><div><h3>{t('Start from the library.', 'Empieza desde la biblioteca.')}</h3><p>{t(`${library.data?.workouts.length ?? 0} library workouts, or create your own prescription below.`, `${library.data?.workouts.length ?? 0} entrenamientos de biblioteca, o crea tu propia receta abajo.`)}</p></div><button type="button" onClick={() => { setWorkout(newWorkout()); setTitle(''); }}>{t('Start custom', 'Crear desde cero')}</button></div>
      <DataState loading={library.loading} error={library.error} retry={library.reload}><Field label={t('Filter library', 'Filtrar biblioteca')}><input type="search" value={search} onChange={event => setSearch(event.target.value)} /></Field><Field label={t('Choose from library', 'Elegir de la biblioteca')}><select value="" onChange={event => { const chosen = library.data?.workouts.find(item => item.id === event.target.value); if (chosen) { setWorkout(structuredClone(chosen)); setTitle(chosen.name); setInvalid(null); } }}><option value="">{t('Choose a workout…', 'Elige un entrenamiento…')}</option>{library.data?.workouts.filter(item => `${item.name} ${item.category}`.toLowerCase().includes(search.toLowerCase())).map(item => <option key={item.id} value={item.id}>{item.name} · {item.category}</option>)}</select></Field></DataState>
    </div>{library.data && <WorkoutBuilder workout={workout} onChange={setWorkout} library={library.data} />}
    <Field label={t('Workout notes', 'Notas del entrenamiento')}><textarea name="notes" rows={3} maxLength={4000} defaultValue={row?.notes} /></Field><div className="form-grid">
    <Field label={t('Publication', 'Publicación')}><select value={status} onChange={event => setStatus(event.target.value as Wod['status'])}><option value="DRAFT">{t('Save as draft', 'Guardar borrador')}</option><option value="PUBLISHED">{t('Publish now', 'Publicar ahora')}</option><option value="SCHEDULED">{t('Schedule for later', 'Programar para después')}</option></select></Field>
    {status === 'SCHEDULED' && <Field label={t('Publish at (UTC)', 'Publicar a las (UTC)')} hint={t('UTC, not the club’s local time.', 'UTC, no la hora local del club.')}><input name="publishAt" type="datetime-local" required defaultValue={row?.publishAt?.slice(0, 16)} /></Field>}</div>
    {status === 'PUBLISHED' && <p className="notice">{t('Saving publishes immediately to approved club members. Review the date and prescription before continuing.', 'Al guardar se publica inmediatamente para los miembros aprobados. Revisa fecha y prescripción antes de continuar.')}</p>}
    {invalid && <p role="alert" className="notice error">{invalid === 'workout' ? t('Review the prescription: format, score, rounds, duration and movement measurements must agree.', 'Revisa la prescripción: formato, puntuación, rondas, duración y medidas deben ser coherentes.') : t('Choose a future publication time in UTC.', 'Elige una hora futura de publicación en UTC.')}</p>}<ErrorNotice error={error} /><div className="form-actions"><button type="button" onClick={onClose}>{t('Cancel', 'Cancelar')}</button><button className="primary" disabled={!library.data}>{busy ? t('Saving…', 'Guardando…') : status === 'DRAFT' ? t('Save draft', 'Guardar borrador') : status === 'SCHEDULED' ? t('Schedule workout', 'Programar entrenamiento') : t('Publish workout', 'Publicar entrenamiento')}</button></div></fieldset></form></Modal>;
}
