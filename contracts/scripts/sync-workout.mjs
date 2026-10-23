// Lead Architect: regenerate from route schemas; never patch the generated contract.
import { spawnSync } from 'node:child_process';
import { fileURLToPath } from 'node:url';
import path from 'node:path';

const root = path.resolve(path.dirname(fileURLToPath(import.meta.url)), '..');
const npmCli = process.env.npm_execpath;
if (!npmCli) {
  throw new Error('Run through npm run sync:workout or npm run check.');
}
const checking = process.argv.includes('--check');
const result = checking
  ? spawnSync(process.execPath, [path.join(root, 'scripts', 'validate.mjs')], { cwd: root, stdio: 'inherit' })
  : spawnSync(process.execPath, [npmCli, 'run', 'generate:openapi'], {
    cwd: path.join(root, '..', 'apps', 'web'), stdio: 'inherit',
  });
if (result.error) throw result.error;
if (result.signal) throw new Error(`Contract command terminated with ${result.signal}.`);
process.exitCode = result.status ?? 1;
