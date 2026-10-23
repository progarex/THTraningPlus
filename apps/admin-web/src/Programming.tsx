import { useState, type FormEvent } from 'react';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { CalendarDays, Plus } from 'lucide-react';
import { type Api, type Club, type Model, type Wod } from './api';
import { useLocale } from './i18n';
import { Badge, ErrorNotice, Field, Modal, Pager, usePagination, useRequestKey } from './ui';
import { DataPanel, useAction } from './Management';
import { addDays, clubToday, parseWorkout, workouts } from './workouts';

export function ProgrammingScreen({ api, club }: { api: Api; club: Club }) {
  const { t } = useLocale();
  const [range, setRange] = useState(() => { const from = clubToday(club.timeZone); return { from, to: addDays(from, 6) }; });
  const [editing, setEditing] = useState<Wod | 'new' | null>(null);
  return <>
    <div className="toolbar"><form className="toolbar range-form" onSubmit={event => {
      event.preventDefault(); const data = new FormData(event.currentTarget);
      setRange({ from: String(data.get('from')), to: String(data.get('to')) });
    }}><Field label={t('from')}><input type="date" name="from" defaultValue={range.from} required /></Field><Field label={t('to')}><input type="date" name="to" defaultValue={range.to} required /></Field><button>{t('search')}</button></form>
      <button className="primary" onClick={() => setEditing('new')}><Plus size={18} />{t('newWod')}</button></div>
    <p className="muted">{t('clubDate')} <strong>{club.timeZone}</strong></p>
    {range.from > range.to || range.to > addDays(range.from, 61) ? <p role="alert" className="notice">{t('from')} / {t('to')}: 1–62 {t('date')}</p> :
      <WodList key={`${range.from}:${range.to}`} api={api} club={club} range={range} onEdit={setEditing} />}
    {editing && <WodEditor api={api} club={club} row={editing === 'new' ? undefined : editing} onClose={() => setEditing(null)} />}
  </>;
}
function WodList({ api, club, range, onEdit }: { api: Api; club: Club; range: { from: string; to: string }; onEdit: (row: Wod) => void }) {
  const { t } = useLocale();
  const pagination = usePagination();
  const query = useQuery({ queryKey: ['wods', club.id, range, pagination.cursor], queryFn: ({ signal }) => api.wods(club.id, range.from, range.to, pagination.cursor, signal) });
  const action = useAction();
  const [copying, setCopying] = useState<Wod | null>(null);
  const receipt = useRequestKey();
  const client = useQueryClient();
  const copy = useMutation({ mutationFn: async (date: string) => { if (!copying) throw new Error('Select a workout'); return api.duplicateWod(copying, date, receipt.forInput({ id: copying.id, version: copying.version, date })); }, onSuccess: async () => { receipt.reset(); setCopying(null); await client.invalidateQueries(); } });
  return <section className="panel">{action.notice}<DataPanel loading={query.isPending} error={query.error} empty={!query.data?.items.length} retry={() => void query.refetch()}>
    <div className="wod-list">{query.data?.items.map(row => <article className="wod-card" key={row.id}><div className="wod-date"><CalendarDays size={21} /><strong>{row.date}</strong><small>{row.track}</small></div><div className="wod-content"><Badge>{row.status}</Badge><h2>{row.title}</h2>{row.notes && <p>{row.notes}</p>}<div className="workout-summary">{row.workoutJson.blocks.map((block, index) => <div key={index}><strong>{block.format.replaceAll('_', ' ')} · {block.scoreType.replaceAll('_', ' ')}</strong>{block.items.map((item, itemIndex) => <span key={itemIndex}>{item.reps ? `${item.reps} × ` : ''}{item.movement}{item.distanceM ? ` · ${item.distanceM} m` : ''}</span>)}</div>)}</div>
      {row.status !== 'ARCHIVED' && <div className="row-actions"><button onClick={() => onEdit(row)}>{t('edit')}</button>{row.status !== 'PUBLISHED' && <button onClick={() => action.ask(`${t('publish')}: ${row.title}`, () => api.publishWod(row))}>{t('publish')}</button>}{row.status === 'PUBLISHED' && <button onClick={() => action.ask(`${t('unpublish')}: ${row.title}`, () => api.updateWod(row, { date: row.date, track: row.track, sortOrder: row.sortOrder, title: row.title, notes: row.notes, workoutJson: row.workoutJson, status: 'DRAFT', publishAt: null }))}>{t('unpublish')}</button>}
        <button onClick={() => { copy.reset(); setCopying(row); }}>{t('duplicate')}</button><button className="danger" onClick={() => action.ask(`${t('delete')}: ${row.title}`, () => api.deleteWod(row))}>{t('delete')}</button></div>}
    </div></article>)}</div>
  </DataPanel><Pager pagination={pagination} nextCursor={query.data?.nextCursor} />
    {copying && <Modal title={t('duplicate')} onClose={() => setCopying(null)} busy={copy.isPending}><form onSubmit={event => { event.preventDefault(); copy.mutate(String(new FormData(event.currentTarget).get('date'))); }}><p>{copying.title}</p><Field label={t('date')}><input type="date" name="date" required defaultValue={addDays(copying.date, 7)} disabled={copy.isPending} /></Field>{copy.error && <ErrorNotice error={copy.error} />}<div className="form-actions"><button type="button" disabled={copy.isPending} onClick={() => setCopying(null)}>{t('cancel')}</button><button className="primary" disabled={copy.isPending}>{t('duplicate')}</button></div></form></Modal>}
  </section>;
}
function WodEditor({ api, club, row, onClose }: { api: Api; club: Club; row?: Wod; onClose: () => void }) {
  const { t } = useLocale();
  const client = useQueryClient();
  const [search, setSearch] = useState('');
  const [prescription, setPrescription] = useState(row ? JSON.stringify(row.workoutJson, null, 2) : '');
  const [title, setTitle] = useState(row?.title ?? '');
  const [status, setStatus] = useState<Model['WodWrite']['status']>(row?.status === 'ARCHIVED' ? 'DRAFT' : row?.status ?? 'DRAFT');
  const [invalid, setInvalid] = useState<'schemaInvalid' | 'scheduleInvalid' | null>(null);
  const receipt = useRequestKey();
  const mutation = useMutation({ mutationFn: (body: Model['WodWrite']) => row ? api.updateWod(row, body) : api.createWod(club.id, body, receipt.forInput(body)), onSuccess: async () => { await client.invalidateQueries(); onClose(); } });
  function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault(); setInvalid(null);
    const data = new FormData(event.currentTarget);
    let workout: Model['Workout'];
    try { workout = parseWorkout(prescription); } catch { setInvalid('schemaInvalid'); return; }
    const publishAt = status === 'SCHEDULED' ? String(data.get('publishAt') ?? '') : '';
    const instant = publishAt ? new Date(`${publishAt}Z`) : null;
    if (status === 'SCHEDULED' && (!instant || !Number.isFinite(instant.getTime()) || instant.getTime() <= Date.now())) { setInvalid('scheduleInvalid'); return; }
    mutation.mutate({
      date: String(data.get('date')), title: title.trim(), track: String(data.get('track')).trim(), sortOrder: Number(data.get('sortOrder')),
      notes: String(data.get('notes') ?? '') || null, workoutJson: workout, status, publishAt: instant?.toISOString() ?? null,
    });
  }
  return <Modal title={t(row ? 'editWod' : 'newWod')} onClose={onClose} busy={mutation.isPending}><form onSubmit={submit}><fieldset disabled={mutation.isPending}>
    <div className="form-grid"><Field label={t('title')}><input required value={title} onChange={event => setTitle(event.target.value)} maxLength={120} /></Field><Field label={t('date')}><input type="date" name="date" required defaultValue={row?.date ?? clubToday(club.timeZone)} /></Field>
      <Field label={t('track')}><input name="track" required defaultValue={row?.track ?? 'WOD'} maxLength={50} /></Field><Field label={t('order')}><input type="number" name="sortOrder" required min={0} max={1000} defaultValue={row?.sortOrder ?? 0} /></Field>
      <Field label={t('status')}><select value={status} onChange={event => { const value = event.target.value; if (value === 'DRAFT' || value === 'SCHEDULED' || value === 'PUBLISHED') setStatus(value); }}><option value="DRAFT">{t('draft')}</option><option value="SCHEDULED">{t('scheduled')}</option><option value="PUBLISHED">{t('published')}</option></select></Field>
      {status === 'SCHEDULED' && <Field label={t('publishAt')}><input type="datetime-local" name="publishAt" required defaultValue={row?.publishAt?.slice(0, 16)} /></Field>}
    </div><Field label={t('notes')}><textarea name="notes" rows={2} maxLength={4000} defaultValue={row?.notes ?? ''} /></Field>
    <details open={!row}><summary>{t('library')}</summary><Field label={t('workoutSearch')}><input value={search} onChange={event => setSearch(event.target.value)} maxLength={100} /></Field><Field label={t('selectWorkout')}><select value="" onChange={event => {
      const workout = workouts.find(item => item.id === event.target.value);
      if (workout) { setPrescription(JSON.stringify(workout, null, 2)); if (!title) setTitle(workout.name); }
    }}><option value="">{t('selectWorkout')}</option>{workouts.filter(item => item.name.toLowerCase().includes(search.toLowerCase())).map(item => <option value={item.id} key={item.id}>{item.name} · {item.category}</option>)}</select></Field></details>
    <Field label={t('workoutJson')}><textarea className="code-input" rows={8} value={prescription} onChange={event => setPrescription(event.target.value)} required maxLength={100000} spellCheck={false} /></Field>
  </fieldset>{invalid && <p role="alert" className="notice error">{t(invalid)}</p>}{mutation.error && <ErrorNotice error={mutation.error} />}
    <div className="form-actions"><button type="button" disabled={mutation.isPending} onClick={onClose}>{t('cancel')}</button><button className="primary" disabled={mutation.isPending}>{t(mutation.isPending ? 'loading' : row ? 'save' : 'create')}</button></div>
  </form></Modal>;
}
