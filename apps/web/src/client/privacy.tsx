import { useState } from 'react';
import type { Api } from './api';
import { useLocale } from './locale';
import { ErrorNotice, Field } from './ui';

export function AccountPrivacy({ api }: { api: Api }) {
  const { t } = useLocale(); const [confirmation, setConfirmation] = useState('');
  const [busy, setBusy] = useState(false); const [error, setError] = useState<unknown>(null);
  async function run(remove: boolean) {
    setBusy(true); setError(null);
    try {
      if (remove) await api.deleteAccount();
      else {
        const data = await api.request('/me/export');
        const url = URL.createObjectURL(new Blob([JSON.stringify(data, null, 2)], { type: 'application/json' }));
        const link = document.createElement('a'); link.href = url; link.download = 'opentraining-personal-data.json';
        link.click(); setTimeout(() => URL.revokeObjectURL(url), 1000);
      }
    } catch (failure) { setError(failure); } finally { setBusy(false); }
  }
  return <section className="panel"><h2>{t('Your personal data', 'Tus datos personales')}</h2><ErrorNotice error={error} />
    <button disabled={busy} onClick={() => void run(false)}>{t('Export personal data', 'Exportar datos personales')}</button>
    <p>{t('Deleting your account is permanent. Memberships and sessions are removed. Club-owned programming remains.', 'Eliminar tu cuenta es permanente. Se eliminan membresías y sesiones. La programación del club permanece.')}</p>
    <Field label={t('Type DELETE to confirm account deletion', 'Escribe DELETE para confirmar la eliminación')}><input value={confirmation} onChange={event => setConfirmation(event.target.value)} autoComplete="off" /></Field>
    <button className="danger" disabled={busy || confirmation !== 'DELETE'} onClick={() => void run(true)}>{t('Delete account permanently', 'Eliminar cuenta permanentemente')}</button>
  </section>;
}
