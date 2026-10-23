import { useEffect, useRef, useState, type ReactNode, type DependencyList } from 'react';
import * as Dialog from '@radix-ui/react-dialog';
import { useErrorText, useLocale } from './locale';
import type { Page } from './models';

export function Field({ label, children, hint }: { label: string; children: ReactNode; hint?: string }) {
  return <label className="field"><span>{label}</span>{children}{hint && <small>{hint}</small>}</label>;
}
export function ErrorNotice({ error }: { error: unknown }) {
  const text = useErrorText();
  return error ? <p className="notice error" role="alert">{text(error)}</p> : null;
}
export function Modal({ title, children, onClose, busy = false }: { title: string; children: ReactNode; onClose: () => void; busy?: boolean }) {
  const { t } = useLocale();
  const previousFocus = useRef(document.activeElement instanceof HTMLElement ? document.activeElement : null);
  return <Dialog.Root open onOpenChange={open => { if (!open && !busy) onClose(); }}><Dialog.Portal><Dialog.Overlay className="dialog-overlay" /><Dialog.Content className="dialog-content" aria-describedby={undefined} onEscapeKeyDown={event => { if (busy) event.preventDefault(); }} onPointerDownOutside={event => event.preventDefault()}>
    <header className="dialog-header"><Dialog.Title>{title}</Dialog.Title><button type="button" aria-label={t('Close dialog', 'Cerrar diálogo')} disabled={busy} onClick={onClose}>×</button></header>{children}
  </Dialog.Content></Dialog.Portal></Dialog.Root>;
}
export function useResource<T>(load: () => Promise<T>, deps: DependencyList) {
  const [state, setState] = useState<{ data?: T; error?: unknown; loading: boolean }>({ loading: true });
  const [revision, setRevision] = useState(0);
  useEffect(() => {
    let active = true; setState({ loading: true });
    load().then(data => { if (active) setState({ data, loading: false }); },
      error => { if (active) setState({ error, loading: false }); });
    return () => { active = false; };
    // The explicit dependency list identifies the resource; requests never poll.
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [...deps, revision]);
  return { ...state, reload: () => setRevision(value => value + 1) };
}
export function DataState({ loading, error, empty, retry, children }: { loading: boolean; error?: unknown; empty?: boolean; retry: () => void; children: ReactNode }) {
  const { t } = useLocale();
  if (loading) return <p className="loading" role="status">{t('Loading…', 'Cargando…')}</p>;
  if (error) return <div><ErrorNotice error={error} /><button onClick={retry}>{t('Try again', 'Reintentar')}</button></div>;
  if (empty) return <div className="empty"><span aria-hidden="true">＋</span><h3>{t('Nothing here yet', 'Todavía no hay elementos')}</h3><p>{t('New activity will appear here.', 'La nueva actividad aparecerá aquí.')}</p></div>;
  return <>{children}</>;
}
export function Pager({ page, cursor, setCursor }: { page?: Page<unknown> | undefined; cursor: string | null; setCursor: (value: string | null) => void }) {
  const { t } = useLocale();
  return <div className="pager">{cursor && <button onClick={() => setCursor(null)}>{t('First page', 'Primera página')}</button>}{page?.nextCursor && <button onClick={() => setCursor(page.nextCursor)}>{t('Next page', 'Página siguiente')} →</button>}</div>;
}
export function useAction(onSuccess: () => void) {
  const { t } = useLocale();
  const [pending, setPending] = useState(false); const [error, setError] = useState<unknown>(null);
  const [question, setQuestion] = useState<{ title: string; execute: () => Promise<unknown> } | null>(null);
  async function run(execute: () => Promise<unknown>) {
    setPending(true); setError(null);
    try { await execute(); setQuestion(null); onSuccess(); }
    catch (failure) { setError(failure); } finally { setPending(false); }
  }
  return { pending, run, ask: (title: string, execute: () => Promise<unknown>) => { setError(null); setQuestion({ title, execute }); },
    notice: <><ErrorNotice error={question ? null : error} />{question && <Modal title={t('Confirm action', 'Confirmar acción')} onClose={() => setQuestion(null)} busy={pending}>
      <p>{question.title}</p><ErrorNotice error={error} /><div className="form-actions"><button disabled={pending} onClick={() => setQuestion(null)}>{t('Cancel', 'Cancelar')}</button><button className="danger" disabled={pending} onClick={() => void run(question.execute)}>{pending ? t('Working…', 'Procesando…') : t('Confirm', 'Confirmar')}</button></div>
    </Modal>}</> };
}
export function Secret({ value, onClose }: { value: string; onClose: () => void }) {
  const { t } = useLocale(); const [copied, setCopied] = useState(false); const [failed, setFailed] = useState(false);
  return <Modal title={t('Temporary password', 'Contraseña temporal')} onClose={onClose}>
    <p>{t('Shown once. Share securely with the account holder. They must change it at next sign-in.', 'Se muestra una sola vez. Compártela de forma segura. Debe cambiarse al iniciar sesión.')}</p>
    <output className="secret">{value}</output><div className="form-actions"><button onClick={() => void navigator.clipboard.writeText(value).then(() => setCopied(true), () => setFailed(true))}>{copied ? t('Copied', 'Copiada') : t('Copy password', 'Copiar contraseña')}</button><button className="primary" onClick={onClose}>{t('Done', 'Listo')}</button></div>
    {failed && <p role="alert">{t('Clipboard unavailable. Select and copy the password manually.', 'Portapapeles no disponible. Selecciona y copia la contraseña manualmente.')}</p>}
  </Modal>;
}
