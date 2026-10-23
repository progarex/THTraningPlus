import { writeFile, mkdir } from 'node:fs/promises';
import { createApp } from '../src/server/app.js';
import { loadConfig } from '../src/server/config.js';
import { resolve } from 'node:path';
import { stringify } from 'yaml';
import { fileURLToPath } from 'node:url';

const app = await createApp(loadConfig({ NODE_ENV: 'test' }), { exposeOpenApi: true });
try {
  const destination = process.argv[2] ? resolve(process.argv[2]) : fileURLToPath(new URL('../openapi.yaml', import.meta.url));
  await mkdir(resolve(destination, '..'), { recursive: true });
  await writeFile(destination, stringify(app.swagger()), 'utf8');
} finally {
  await app.close();
}
