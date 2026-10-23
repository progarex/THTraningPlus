import { useEffect, useId, useRef, useState, type ReactNode } from 'react';
import { AlertCircle, Inbox, LoaderCircle, X } from 'lucide-react';
import { useLocale } from './i18n';
import { ApiError } from './api';

export function ErrorNotice({ error }: { error: unknown }) {
  const { t } = useLocale();
  return <div role="alert" className="notice error"><AlertCircle size={20} /><div>
    <strong>{t(error instanceof ApiError ? error.kind : 'unknown')}</strong>
    {error instanceof ApiError && error.reference && <small>{t('reference')}: {error.reference}</small>}
    {error instanceof ApiError && error.retryAfter && <small>Retry-After: {error.retryAfter}</small>}
  </div></div>;
}
export function Loading() {
  const { t } = useLocale();
  return <p className="loading" role="status"><LoaderCircle className="spin" size={20} />{t('loading')}</p>;
}
export function Empty() {
  const { t } = useLocale();
  return <div className="empty"><Inbox size={30} /><h3>{t('empty')}</h3><p>{t('emptyBody')}</p></div>;
}
export function Field({ label, children }: { label: string; children: ReactNode }) {
  return <label className="field"><span>{label}</span>{children}</label>;
}
export function Modal({ title, children, onClose, busy = false }: { title: string; children: ReactNode; onClose: () => void; busy?: boolean }) {
  const dialog = useRef<HTMLDialogElement>(null);
  const id = useId();
  const { t } = useLocale();
  useEffect(() => {
    const previous = document.activeElement;
    dialog.current?.showModal();
    return () => {
      dialog.current?.close();
      if (previous instanceof HTMLElement) previous.focus();
    };
  }, []);
  return <dialog ref={dialog} aria-labelledby={id} onCancel={event => { event.preventDefault(); if (!busy) onClose(); }}>
    <div className="dialog-heading"><h2 id={id}>{title}</h2><button type="button" className="icon-button" aria-label={t('close')} disabled={busy} onClick={onClose}><X size={22} /></button></div>
    {children}
  </dialog>;
}
export function usePagination() {
  const [cursors, setCursors] = useState<(string | undefined)[]>([undefined]);
  return {
    cursor: cursors.at(-1), index: cursors.length - 1,
    next: (cursor: string) => setCursors([...cursors, cursor]),
    previous: () => setCursors(cursors.slice(0, -1)),
  };
}
export function useRequestKey() {
  const receipt = useRef<{ input: string; key: string } | null>(null);
  return {
    forInput: (input: unknown) => {
      const fingerprint = JSON.stringify(input);
      if (!receipt.current || receipt.current.input !== fingerprint) receipt.current = { input: fingerprint, key: crypto.randomUUID() };
      return receipt.current.key;
    },
    reset: () => { receipt.current = null; },
  };
}
export function Pager({ nextCursor, pagination }: {
  nextCursor?: string | null; pagination: ReturnType<typeof usePagination>;
}) {
  const { t } = useLocale();
  return <div className="pager"><button disabled={pagination.index === 0} onClick={pagination.previous}>{t('previous')}</button>
    <button disabled={!nextCursor} onClick={() => { if (nextCursor) pagination.next(nextCursor); }}>{t('next')}</button></div>;
}
export function Badge({ children }: { children: ReactNode }) { return <span className="badge">{children}</span>; }
