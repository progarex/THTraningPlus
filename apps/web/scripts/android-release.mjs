import { randomBytes, createHash } from 'node:crypto';
import { writeFile } from 'node:fs/promises';
import { pathToFileURL } from 'node:url';

export function releaseConfiguration(origin, version, environment, buildId) {
  const url = new URL(origin);
  if (url.origin !== origin || url.protocol !== 'https:' || url.username || url.password)
    throw new Error('A deployed HTTPS origin without a path is required');
  if (!/^\d+\.\d+\.\d+$/.test(version) || !/^[a-zA-Z0-9._-]{1,32}$/.test(environment) ||
    !/^[a-zA-Z0-9._-]{1,40}$/.test(buildId)) throw new Error('Invalid release metadata');
  const key = randomBytes(32).toString('base64url');
  return { baseUrl: `${origin}/api/app/v1`, key, version, environment, buildId,
    label: `${environment}:${version}:${buildId}` };
}

export async function verifyRelease(config) {
  for (let attempt = 0; attempt < 3; attempt++) {
    const response = await fetch(`${config.baseUrl}/status`, {
      headers: { 'X-OT-App-Key': config.key, 'X-OT-App-Version': config.version },
      signal: AbortSignal.timeout(90000),
    });
    if (!response.ok) {
      const problem = await response.json().catch(() => null);
      if (response.status === 401 && problem?.code === 'APP_KEY_INVALID' && attempt < 2) {
        console.warn('Waiting for the bounded backend key-cache reload window');
        await new Promise(resolve => setTimeout(resolve, 31000));
        continue;
      }
      throw new Error(`Release key verification failed: HTTP ${response.status}`);
    }
    const status = await response.json();
    if (status.status !== 'ok' || typeof status.features?.clubs !== 'boolean')
      throw new Error('Invalid deployed status contract');
    return status;
  }
  throw new Error('Release key verification exhausted its retry window');
}

if (process.argv[1] && import.meta.url === pathToFileURL(process.argv[1]).href) {
  try {
    const config = releaseConfiguration(process.env.OTP_WEB_ORIGIN, process.env.OTP_ANDROID_VERSION,
      process.env.OTP_ENVIRONMENT, process.env.OTP_BUILD_ID);
    if (!process.env.OTP_RELEASE_CONFIG_FILE || !process.env.OTP_RELEASE_MANIFEST_FILE)
      throw new Error('Release config and public manifest output paths are required');
    await writeFile(process.env.OTP_RELEASE_CONFIG_FILE, JSON.stringify(config), { mode: 0o600, flag: 'wx' });
    const { key, ...metadata } = config;
    await writeFile(process.env.OTP_RELEASE_MANIFEST_FILE, JSON.stringify({
      ...metadata, keyFingerprint: createHash('sha256').update(key).digest('hex'),
    }, null, 2));
    console.info('ANDROID_RELEASE_PREPARED');
  } catch (error) {
    console.error(error instanceof Error ? error.message : 'ANDROID_RELEASE_PREPARATION_FAILED');
    process.exitCode = 1;
  }
}
