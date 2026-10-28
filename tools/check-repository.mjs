import assert from 'node:assert/strict';
import { execFileSync } from 'node:child_process';
import { existsSync, readFileSync, readdirSync, statSync } from 'node:fs';
import path from 'node:path';
import { fileURLToPath } from 'node:url';
import { parse } from 'yaml';

const root = fileURLToPath(new URL('../', import.meta.url));
const read = (file) => readFileSync(path.resolve(root, file), 'utf8').replace(/^\uFEFF/, '');
const files = execFileSync('git', ['ls-files', '--cached', '--others', '--exclude-standard', '-z'], {
  cwd: root,
  encoding: 'utf8',
}).split('\0').filter((file) => file && existsSync(path.resolve(root, file)));
const workflows = files.filter((file) => /\.ya?ml$/i.test(file)).sort();
assert.deepEqual(workflows, [
  '.github/workflows/android-dev.yml',
  '.github/workflows/android-release.yml',
], 'Only Android development and release YAML should remain');

const bash = process.platform === 'win32'
  ? path.join(process.env.ProgramFiles || 'C:\\Program Files', 'Git', 'bin', 'bash.exe')
  : 'bash';
let shellChecks = 0;
for (const file of workflows) {
  const source = read(file);
  const workflow = parse(source, { uniqueKeys: true });
  assert.equal(workflow.permissions.contents, 'read', `${file}: read-only repository permission`);
  assert.equal(workflow.defaults.run['working-directory'], 'apps/android', `${file}: Android directory`);
  assert(!/apps\/(?:web|admin|mobile)|azure|supabase|flutter|register-app-key|trainingplus\.online=true/i.test(source),
    `${file}: retired platform must not be required`);
  assert(Object.hasOwn(workflow.on, 'workflow_dispatch'), `${file}: manual trigger missing`);
  if (file.endsWith('android-release.yml')) {
    assert.deepEqual(Object.keys(workflow.on), ['workflow_dispatch'], 'Release must be manual-only');
    assert.equal(workflow.jobs.release.environment, 'production', 'Release must use protected environment');
    assert(source.includes('apksigner') && source.includes('jarsigner') && source.includes('keytool'),
      'Release must verify both signing certificates and signatures');
  }
  for (const job of Object.values(workflow.jobs)) {
    assert(!job.services, `${file}: external service not permitted`);
    for (const step of job.steps) {
      const directory = step['working-directory'] ?? workflow.defaults.run['working-directory'];
      assert(existsSync(path.resolve(root, directory)), `${file}: missing directory ${directory}`);
      const command = step.run ?? (step.uses?.startsWith('reactivecircus/android-emulator-runner@')
        ? step.with.script : null);
      if (command) {
        execFileSync(bash, ['-n'], { input: command, encoding: 'utf8' });
        shellChecks++;
      }
    }
  }
}

const errors = [];
const markdown = files.filter((file) => file.endsWith('.md') && !file.startsWith('apps/android/'));
for (const file of markdown) {
  const source = read(file).replace(/^```[^\n]*\n[\s\S]*?^```[^\n]*$/gm, '');
  for (const match of source.matchAll(/!?\[[^\]]*\]\((<[^>]+>|[^)\s]+)(?:\s+"[^"]*")?\)/g)) {
    const target = match[1].replace(/^<|>$/g, '').split(/[?#]/)[0];
    if (!target || /^[a-z][a-z0-9+.-]*:/i.test(target) || target.startsWith('//')) continue;
    const resolved = path.resolve(root, path.dirname(file), decodeURIComponent(target));
    const relative = path.relative(root, resolved).split(path.sep).join('/');
    // Historical local release artifacts are intentionally not committed.
    if (/^apps\/android\/(?:[^/]+\/)*build\/outputs\//.test(relative)) continue;
    if (!existsSync(resolved)) errors.push(`${file}: missing Markdown target ${target}`);
  }
}

const site = path.resolve(root, 'apps', 'site');
let pages = 0;
const inspectSite = (directory) => {
  for (const entry of readdirSync(directory)) {
    const file = path.join(directory, entry);
    if (statSync(file).isDirectory()) {
      inspectSite(file);
    } else if (file.endsWith('.html')) {
      pages++;
      for (const match of readFileSync(file, 'utf8').matchAll(/\b(?:href|src)="([^"]+)"/g)) {
        const target = match[1].split(/[?#]/)[0];
        if (!target || /^[a-z][a-z0-9+.-]*:/i.test(target) || target.startsWith('//')) continue;
        const resolved = target.startsWith('/')
          ? path.resolve(site, `.${target}`)
          : path.resolve(path.dirname(file), target);
        if (![resolved, `${resolved}.html`, path.join(resolved, 'index.html')].some(existsSync)) {
          errors.push(`${path.relative(root, file)}: missing site asset/link ${target}`);
        }
      }
    }
  }
};
inspectSite(site);
assert.equal(errors.length, 0, errors.join('\n'));
console.log(`Repository checks passed: ${workflows.length} Android workflows, ${shellChecks} Bash syntax checks, ${markdown.length} Markdown files, ${pages} static HTML pages. No Android build/test executed.`);
