import { cp, mkdir, mkdtemp, readFile, rm, writeFile } from 'node:fs/promises';
import { createReadStream } from 'node:fs';
import { createHash } from 'node:crypto';
import { spawn } from 'node:child_process';
import path from 'node:path';
import { fileURLToPath } from 'node:url';

const root = fileURLToPath(new URL('..', import.meta.url));
if (process.platform !== 'linux' || process.arch !== 'x64') {
  throw new Error('Deployment ZIP must be built on Linux x64 CI so Argon2/sharp native modules match App Service. Local Windows builds remain supported.');
}
const npmCli = process.env.npm_execpath;
if (!npmCli) throw new Error('Run this command with npm run package.');
const artifacts = path.join(root, '.artifacts');
await mkdir(artifacts, { recursive: true });
const staging = await mkdtemp(path.join(artifacts, 'package-'));
const metadata = JSON.parse(await readFile(path.join(root, 'package.json'), 'utf8'));
const stamp = new Date().toISOString().replace(/[:.]/g, '-');
const archive = path.join(artifacts, `opentrainingplus-${metadata.version}-${stamp}.zip`);
function run(executable, args, cwd) {
  return new Promise((resolve, reject) => {
    const child = spawn(executable, args, { cwd, stdio: 'inherit' });
    child.once('error', reject);
    child.once('exit', (code) => code === 0 ? resolve() : reject(new Error(`${executable} exited ${code}`)));
  });
}
try {
  await cp(path.join(root, 'dist'), path.join(staging, 'dist'), { recursive: true });
  await Promise.all(['package.json', 'package-lock.json'].map((name) =>
    cp(path.join(root, name), path.join(staging, name)),
  ));
  await run(process.execPath, [npmCli, 'ci', '--omit=dev', '--no-audit', '--no-fund'], staging);
  await run('zip', ['-q', '-r', archive, '.'], staging);
  const digest = createHash('sha256');
  for await (const chunk of createReadStream(archive)) digest.update(chunk);
  await writeFile(`${archive}.sha256`, `${digest.digest('hex')}  ${path.basename(archive)}\n`);
  console.log(`Single Linux deployment artifact: ${archive}`);
} finally {
  // This is the exact fresh directory created by mkdtemp above, never a supplied path.
  await rm(staging, { recursive: true, force: true });
}
