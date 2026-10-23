import { z } from 'zod';

export interface Config {
  nodeEnv: string; host: string; port: number; publicOrigin?: string | undefined; version: string; minAppVersion: string;
  sql?: { server: string; database: string; port: number; authentication: 'managed-identity' | 'password' | 'access-token';
    user?: string | undefined; password?: string | undefined; accessToken?: string | undefined;
    encrypt: boolean; trustServerCertificate: boolean; clientId?: string | undefined } | undefined;
  signingKeys: Record<string, Uint8Array>; activeKeyId?: string | undefined;
  appKeyPepper?: Buffer | undefined;
  retention: { auditDays: number; neverLoggedInDays: number; staleAccountDays: number };
}
const boolean = (value: string | undefined, fallback: boolean) => {
  if (value === undefined) return fallback;
  if (value !== 'true' && value !== 'false') throw new Error('Invalid boolean configuration');
  return value === 'true';
};
export function loadConfig(env: NodeJS.ProcessEnv = process.env): Config {
  const nodeEnv = env.NODE_ENV ?? 'development';
  const encrypt = boolean(env.SQL_ENCRYPT, true);
  const trustServerCertificate = boolean(env.SQL_TRUST_SERVER_CERTIFICATE, false);
  // access-token is for operator CLIs (migrate/import/create-admin) using a short-lived Entra token; never production.
  const authentication = z.enum(['managed-identity', 'password', 'access-token']).parse(env.SQL_AUTHENTICATION ?? 'managed-identity');
  if (nodeEnv === 'production' && (!encrypt || trustServerCertificate || authentication !== 'managed-identity'))
    throw new Error('Unsafe production SQL configuration');
  let publicOrigin: string | undefined;
  if (env.PUBLIC_ORIGIN) {
    const url = new URL(env.PUBLIC_ORIGIN);
    if (url.origin !== env.PUBLIC_ORIGIN || !['http:', 'https:'].includes(url.protocol) ||
      (nodeEnv === 'production' && url.protocol !== 'https:')) throw new Error('Invalid PUBLIC_ORIGIN');
    publicOrigin = url.origin;
  }
  const signingKeys: Record<string, Uint8Array> = {};
  if (env.JWT_SIGNING_KEYS) {
    const values = z.record(z.string().regex(/^[a-zA-Z0-9_-]{1,80}$/), z.string()).parse(JSON.parse(env.JWT_SIGNING_KEYS));
    for (const [kid, value] of Object.entries(values)) {
      const key = Buffer.from(value, 'base64');
      if (key.length < 32 || key.toString('base64') !== value) throw new Error('Invalid signing key configuration');
      signingKeys[kid] = key;
    }
  }
  if (env.JWT_ACTIVE_KEY_ID && !signingKeys[env.JWT_ACTIVE_KEY_ID]) throw new Error('Active signing key missing');
  const appKeyPepper = env.APP_KEY_PEPPER ? Buffer.from(env.APP_KEY_PEPPER, 'base64') : undefined;
  if (appKeyPepper && (appKeyPepper.length < 32 || appKeyPepper.toString('base64') !== env.APP_KEY_PEPPER))
    throw new Error('Invalid app-key pepper configuration');
  const credentialsPresent = authentication === 'password' ? Boolean(env.SQL_USER && env.SQL_PASSWORD)
    : authentication === 'access-token' ? Boolean(env.SQL_ACCESS_TOKEN) : true;
  const sql = env.SQL_SERVER && env.SQL_DATABASE && credentialsPresent ? {
    server: env.SQL_SERVER, database: env.SQL_DATABASE, port: z.coerce.number().int().min(1).max(65535).parse(env.SQL_PORT ?? '1433'),
    authentication, user: env.SQL_USER, password: env.SQL_PASSWORD, accessToken: env.SQL_ACCESS_TOKEN,
    encrypt, trustServerCertificate, clientId: env.SQL_MANAGED_IDENTITY_CLIENT_ID,
  } : undefined;
  return { nodeEnv, host: env.HOST ?? '127.0.0.1', port: z.coerce.number().int().min(1).max(65535).parse(env.PORT ?? '8080'),
    publicOrigin, version: env.APP_VERSION ?? '0.1.0', minAppVersion: env.MIN_APP_VERSION ?? '1.0.0',
    retention: {
      auditDays: z.coerce.number().int().min(1).max(3650).parse(env.RETENTION_AUDIT_DAYS ?? '90'),
      neverLoggedInDays: z.coerce.number().int().min(1).max(3650).parse(env.RETENTION_NEVER_LOGGED_IN_DAYS ?? '30'),
      staleAccountDays: z.coerce.number().int().min(1).max(3650).parse(env.RETENTION_STALE_ACCOUNT_DAYS ?? '730'),
    },
    sql, signingKeys, activeKeyId: env.JWT_ACTIVE_KEY_ID, appKeyPepper };
}
export function insecureLoopback(config: Config): boolean {
  if (config.nodeEnv === 'production' || !config.publicOrigin) return false;
  const url = new URL(config.publicOrigin);
  return url.protocol === 'http:' && ['localhost', '127.0.0.1', '[::1]'].includes(url.hostname);
}
