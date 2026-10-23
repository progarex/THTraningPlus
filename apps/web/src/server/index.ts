import { createApp } from './app.js';
import { loadConfig } from './config.js';
import { SqlRepository } from './database.js';
import { AppKeyCache } from './app-keys.js';

try {
  const config = loadConfig();
  const repository = new SqlRepository(config);
  const appKeyCache = new AppKeyCache(config, repository);
  if (config.sql && config.appKeyPepper) await appKeyCache.hydrate();
  const app = await createApp(config, { repository, appKeyCache });
  const shutdown = async () => { await app.close(); process.exit(0); };
  process.once('SIGTERM', shutdown);
  process.once('SIGINT', shutdown);
  await app.listen({ host: config.host, port: config.port });
  console.info(JSON.stringify({ code: 'SERVER_READY', port: config.port, appKeyCacheReady: appKeyCache.ready }));
} catch {
  console.error(JSON.stringify({ code: 'SERVER_START_FAILED' }));
  process.exitCode = 1;
}
