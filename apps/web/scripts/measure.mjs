import { fork } from 'node:child_process';
import { once } from 'node:events';
import { mkdir, readdir, readFile, stat, writeFile } from 'node:fs/promises';
import { createServer } from 'node:net';
import path from 'node:path';
import { fileURLToPath } from 'node:url';
import { gzipSync } from 'node:zlib';
import { setTimeout } from 'node:timers/promises';

const root = fileURLToPath(new URL('..', import.meta.url));
const publicRoot = path.join(root, 'dist', 'public');
const assets = [];
async function collect(directory) {
  for (const entry of await readdir(directory, { withFileTypes: true })) {
    const filename = path.join(directory, entry.name);
    if (entry.isDirectory()) await collect(filename);
    else {
      const bytes = await readFile(filename);
      assets.push({ path: path.relative(publicRoot, filename).replaceAll('\\', '/'), bytes: bytes.length, gzipBytes: gzipSync(bytes).length });
    }
  }
}
await collect(publicRoot);
async function reservePort() {
  const reservation = createServer();
  reservation.listen(0, '127.0.0.1');
  await once(reservation, 'listening');
  const address = reservation.address();
  if (!address || typeof address === 'string') throw new Error('Cannot reserve loopback measurement port.');
  await new Promise((resolve, reject) => reservation.close((error) => error ? reject(error) : resolve()));
  return address.port;
}
const runs = [];
for (let run = 0; run < 3; run++) {
  const port = await reservePort();
  const started = performance.now();
  const child = fork(path.join(root, 'dist', 'server', 'index.js'), [], {
    cwd: root,
    execArgv: ['--import', new URL('./measure-memory.mjs', import.meta.url).href],
    env: {
      ...process.env, NODE_ENV: 'development', HOST: '127.0.0.1', PORT: String(port),
      PUBLIC_ORIGIN: `http://127.0.0.1:${port}`, SQL_SERVER: '', SQL_DATABASE: '',
      JWT_SIGNING_KEYS: '{}', JWT_ACTIVE_KEY_ID: '',
    },
    stdio: ['ignore', 'pipe', 'pipe', 'ipc'],
  });
  const exited = once(child, 'exit');
  let output = '';
  child.stdout?.on('data', (chunk) => { output = (output + chunk).slice(-4_000); });
  child.stderr?.on('data', (chunk) => { output = (output + chunk).slice(-4_000); });
  try {
    let response;
    while (performance.now() - started < 15_000) {
      if (child.exitCode !== null) throw new Error(`Server exited before the SPA was ready: ${output}`);
      try {
        response = await fetch(`http://127.0.0.1:${port}/`, {
          headers: { Accept: 'text/html' }, signal: AbortSignal.timeout(1_000),
        });
      } catch (error) {
        if (!(error instanceof TypeError) && error.name !== 'TimeoutError') throw error;
      }
      if (response?.ok) break;
      await setTimeout(50);
    }
    if (!response?.ok) throw new Error('Local process SPA deadline exceeded; no SQL was configured.');
    const readyMs = Math.round(performance.now() - started);
    if (!(response.headers.get('content-type') ?? '').includes('text/html')) {
      throw new Error('Same-process SPA is not served.');
    }
    const statusResponse = await fetch(`http://127.0.0.1:${port}/api/app/v1/status`);
    const problem = await statusResponse.json();
    if (statusResponse.status !== 401 || problem.code !== 'APP_KEY_INVALID') {
      throw new Error('Android status must reject a missing app key before accessing SQL.');
    }
    const legacy = await fetch(`http://127.0.0.1:${port}/api/v1/status`);
    if (legacy.status !== 404) throw new Error('The retired unkeyed API is still exposed.');
    const memory = await new Promise((resolve, reject) => {
      const timeout = globalThis.setTimeout(() => reject(new Error('Memory measurement IPC deadline exceeded.')), 2_000);
      child.on('message', (message) => {
        if (message?.type === 'opentrainingplus:memory') {
          globalThis.clearTimeout(timeout);
          resolve(message.memory);
        }
      });
      child.send('opentrainingplus:measure');
    });
    runs.push({ readyMs, memory });
  } finally {
    if (child.exitCode === null) child.kill('SIGTERM');
    await exited;
  }
}
const totals = {
  javascriptGzipBytes: assets.filter((asset) => asset.path.endsWith('.js')).reduce((sum, asset) => sum + asset.gzipBytes, 0),
  cssGzipBytes: assets.filter((asset) => asset.path.endsWith('.css')).reduce((sum, asset) => sum + asset.gzipBytes, 0),
  fontBytes: assets.filter((asset) => asset.path.endsWith('.woff2')).reduce((sum, asset) => sum + asset.bytes, 0),
};
const targets = { javascriptGzipBytes: 250 * 1024, cssGzipBytes: 35 * 1024, fontBytes: 350 * 1024, localReadyMs: 5_000, localRssBytes: 256 * 1024 * 1024 };
const violations = [];
for (const name of ['javascriptGzipBytes', 'cssGzipBytes', 'fontBytes']) {
  if (totals[name] > targets[name]) violations.push(`${name} exceeds ${targets[name]}`);
}
for (const run of runs) {
  if (run.readyMs > targets.localReadyMs) violations.push('local process startup exceeds 5s');
  if (run.memory.rss > targets.localRssBytes) violations.push('local process RSS exceeds 256 MiB');
}
const report = {
  producer: 'Migration Lead / Performance & Optimization Engineer',
  measuredAt: new Date().toISOString(), node: process.version, platform: process.platform,
  scope: 'Local warm-machine SPA startup, SQL-free missing-key rejection and built asset sizes. Valid-key status shape is covered separately by HTTP tests. NOT Azure/F1 cold starts, SQL resume or a 48-hour quota observation.',
  databaseConfigured: false, assets, totals, targets, runs, violations,
};
await mkdir(path.join(root, '.artifacts'), { recursive: true });
await writeFile(path.join(root, '.artifacts', 'local-performance.json'), `${JSON.stringify(report, null, 2)}\n`);
console.log(JSON.stringify({ totals, runs, violations }, null, 2));
if (violations.length) process.exitCode = 1;
