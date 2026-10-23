import { useState } from 'react';
import { useQuery } from '@tanstack/react-query';
import { Building2, Search, ShieldCheck } from 'lucide-react';
import { createPublicApi } from './api';
import { config } from './config';
import { useLocale } from './i18n';
import { Badge, Modal, Pager, usePagination } from './ui';
import { DataPanel } from './Management';

const api = createPublicApi(config.apiUrl);
export function Directory() {
  const { t } = useLocale();
  const [search, setSearch] = useState('');
  return <>
    <div className="toolbar"><form className="search-form" role="search" onSubmit={event => {
      event.preventDefault(); setSearch(String(new FormData(event.currentTarget).get('q') ?? '').trim());
    }}><Search size={18} /><label className="sr-only" htmlFor="public-search">{t('search')}</label><input id="public-search" name="q" maxLength={100} placeholder={t('search')} /><button>{t('search')}</button></form>
      <Badge>{t('publicOnly')}</Badge></div>
    <DirectoryList key={search} search={search} />
  </>;
}
function DirectoryList({ search }: { search: string }) {
  const { t } = useLocale();
  const pagination = usePagination();
  const [selected, setSelected] = useState<string | null>(null);
  const query = useQuery({ queryKey: ['directory', search, pagination.cursor], queryFn: ({ signal }) => api.clubs(search, pagination.cursor, signal) });
  return <section className="panel"><DataPanel loading={query.isPending} error={query.error} empty={!query.data?.items.length} retry={() => void query.refetch()}>
    <div className="club-grid">{query.data?.items.map(club => <article className="club-card" key={club.id}>
      <div className="club-card-icon"><Building2 size={26} /></div><Badge>{club.kind}</Badge><h2>{club.name}</h2><p>{club.city} · {club.country}</p><small>{club.timeZone}</small>
      <p>{club.description}</p><div className="club-card-actions"><button onClick={() => setSelected(club.id)}>{t('showMore')}</button></div>
    </article>)}</div>
  </DataPanel><Pager pagination={pagination} nextCursor={query.data?.nextCursor} />{selected && <ClubDetail id={selected} onClose={() => setSelected(null)} />}</section>;
}
function ClubDetail({ id, onClose }: { id: string; onClose: () => void }) {
  const { t } = useLocale();
  const query = useQuery({ queryKey: ['public-club', id], queryFn: ({ signal }) => api.club(id, signal) });
  return <Modal title={query.data?.name ?? t('club')} onClose={onClose}>
    <DataPanel loading={query.isPending} error={query.error} empty={false} retry={() => void query.refetch()}>{query.data && <>
      <p>{query.data.city} · {query.data.country} · {query.data.timeZone}</p><p>{query.data.description}</p><Badge>{query.data.kind}</Badge>
      <div className="notice"><ShieldCheck size={20} /><p>{t('directoryPrivacy')}</p></div>
    </>}</DataPanel>
  </Modal>;
}
