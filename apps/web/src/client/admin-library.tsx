import { useState } from 'react';
import type { Api } from './api';
import type { Page, Wod } from './models';
import { useLocale } from './locale';
import { DataState, useAction, useResource } from './ui';

export function AdminLibrary({ api }: { api: Api }) {
  const { t } = useLocale(); const [selected, setSelected] = useState<string[]>([]);
  const pending = useResource(() => api.request<Page<Wod>>('/admin/wods/pending'), [api]);
  const action = useAction(() => { setSelected([]); pending.reload(); });
  return <section className="panel"><h2>{t('Library and workout approval', 'Biblioteca y aprobación de entrenamientos')}</h2>{action.notice}
    <button disabled={action.pending} onClick={() => action.ask(t('Import the packaged canonical library?', '¿Importar la biblioteca canónica incluida?'), () => api.write('/admin/library/import', 'POST', {}))}>{t('Import canonical library', 'Importar biblioteca canónica')}</button>
    <h3>{t('Pending draft workouts (up to 100)', 'Entrenamientos en borrador pendientes (hasta 100)')}</h3>
    <DataState loading={pending.loading} error={pending.error} retry={pending.reload} empty={!pending.data?.items.length}>
      {pending.data?.items.map(wod => <label key={wod.id}><input type="checkbox" checked={selected.includes(wod.id)} disabled={action.pending} onChange={event => setSelected(ids => event.target.checked ? [...ids, wod.id] : ids.filter(id => id !== wod.id))} />{wod.title} · {wod.date}</label>)}
    </DataState>
    <button disabled={action.pending || !selected.length} onClick={() => action.ask(t('Publish all selected drafts to club members?', '¿Publicar todos los borradores seleccionados para los miembros?'), () => api.write('/admin/wods/approve', 'POST', { items: pending.data?.items.filter(wod => selected.includes(wod.id)).map(({ id, version }) => ({ id, version })) }))}>{t('Approve selected workouts', 'Aprobar entrenamientos seleccionados')}</button>
  </section>;
}
