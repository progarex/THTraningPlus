export type AdminConfig = {
  apiUrl: string;
  clientId: string;
  authority: string;
  scope: string;
};

export const config: AdminConfig = {
  apiUrl: import.meta.env.VITE_API_URL || 'https://func-opentraining-qyp4vgtbdj.azurewebsites.net/api/v1',
  clientId: import.meta.env.VITE_ENTRA_CLIENT_ID || '',
  authority: import.meta.env.VITE_ENTRA_AUTHORITY || '',
  scope: import.meta.env.VITE_ENTRA_API_SCOPE || '',
};

export function identityReady(value: AdminConfig): boolean {
  return Boolean(value.apiUrl);
}

export function validateConfig(value: AdminConfig): void {
  const api = new URL(value.apiUrl);
  if (api.protocol !== 'https:' && !(['localhost', '127.0.0.1'].includes(api.hostname) && api.protocol === 'http:')) {
    throw new Error('API URL must use HTTPS (except loopback development).');
  }
  if (value.clientId || value.authority || value.scope) throw new Error('External ID configuration is no longer supported. Use database username/password access.');
}
