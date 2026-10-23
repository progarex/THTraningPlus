import { createRoot } from 'react-dom/client';
import { LocaleProvider } from './i18n';
import { PasswordSession } from './auth';
import { config, validateConfig } from './config';
import { App } from './App';
import './styles.css';

async function main() {
  validateConfig(config);
  const root = createRoot(document.getElementById('root')!);
  root.render(<LocaleProvider><PasswordSession><App /></PasswordSession></LocaleProvider>);
}
main().catch(() => {
  const root = document.getElementById('root');
  if (root) {
    root.textContent = 'OpenTraining+ could not start. Check the deployment configuration and reload. / No se pudo iniciar. Revisa la configuración y recarga.';
    root.setAttribute('role', 'alert');
  }
});
