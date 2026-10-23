import test from 'node:test';
import assert from 'node:assert/strict';
import { access, readFile } from 'node:fs/promises';
import { parseDocument } from 'yaml';
import { releaseConfiguration, verifyRelease } from '../../scripts/android-release.mjs';

test('Android release derives endpoint and unique key from validated deployment metadata', () => {
  const config = releaseConfiguration('https://deployment.example.test', '1.0.0', 'production', '42');
  assert.equal(config.baseUrl, 'https://deployment.example.test/api/app/v1');
  assert.match(config.key, /^[A-Za-z0-9_-]{43}$/);
  assert.equal(Buffer.from(config.key, 'base64url').length, 32);
  assert.equal(config.label, 'production:1.0.0:42');
  assert.notEqual(config.key, releaseConfiguration('https://deployment.example.test', '1.0.0', 'production', '43').key);
  for (const origin of ['http://example.test', 'https://example.test/path', 'https://user:pass@example.test', 'https://example.test/'])
    assert.throws(() => releaseConfiguration(origin, '1.0.0', 'production', '42'));
  assert.throws(() => releaseConfiguration('https://example.test', 'bad', 'production', '42'));
});

test('release verification requires actual backend acceptance of the exact generated key', async () => {
  const original = globalThis.fetch;
  const config = releaseConfiguration('https://example.test', '1.0.0', 'production', '42');
  try {
    globalThis.fetch = async (url, init) => {
      assert.equal(url, `${config.baseUrl}/status`);
      assert.equal(init.headers['X-OT-App-Key'], config.key);
      assert.equal(init.headers['X-OT-App-Version'], '1.0.0');
      return Response.json({ status: 'ok', features: { clubs: true } });
    };
    assert.equal((await verifyRelease(config)).features.clubs, true);
    globalThis.fetch = async () => new Response(null, { status: 401 });
    await assert.rejects(verifyRelease(config), /HTTP 401/);
  } finally { globalThis.fetch = original; }
});

test('release verification waits through the 30-second cache miss throttle, without hiding failure', async context => {
  context.mock.timers.enable({ apis: ['setTimeout'] });
  const original = globalThis.fetch;
  let calls = 0;
  try {
    globalThis.fetch = async () => ++calls === 1
      ? Response.json({ code: 'APP_KEY_INVALID' }, { status: 401 })
      : Response.json({ status: 'ok', features: { clubs: true } });
    const pending = verifyRelease(releaseConfiguration('https://example.test', '1.0.0', 'production', '42'));
    await new Promise(setImmediate);
    context.mock.timers.tick(30999);
    assert.equal(calls, 1);
    context.mock.timers.tick(1);
    assert.equal((await pending).status, 'ok');
    assert.equal(calls, 2);
  } finally { globalThis.fetch = original; context.mock.timers.reset(); }
});

test('release verification stops after two cache-window waits when the key stays invalid', async context => {
  context.mock.timers.enable({ apis: ['setTimeout'] });
  const original = globalThis.fetch;
  let calls = 0;
  try {
    globalThis.fetch = async () => {
      calls++;
      return Response.json({ code: 'APP_KEY_INVALID' }, { status: 401 });
    };
    const rejected = assert.rejects(
      verifyRelease(releaseConfiguration('https://example.test', '1.0.0', 'production', '42')),
      /HTTP 401/,
    );
    await new Promise(setImmediate);
    for (let attempt = 0; attempt < 2; attempt++) {
      context.mock.timers.tick(31000);
      await new Promise(setImmediate);
    }
    await rejected;
    assert.equal(calls, 3);
  } finally { globalThis.fetch = original; context.mock.timers.reset(); }
});

async function releaseWorkflow() {
  const source = await readFile(new URL('../../../../.github/workflows/release.yml', import.meta.url), 'utf8');
  const document = parseDocument(source, { uniqueKeys: true });
  assert.deepEqual(document.errors, []);
  return { source, workflow: document.toJS() };
}

test('reconciled build workflow retains all verification surfaces without duplicate workflows', async () => {
  const root = new URL('../../../../.github/workflows/', import.meta.url);
  const document = parseDocument(await readFile(new URL('build-app.yml', root), 'utf8'), { uniqueKeys: true });
  assert.deepEqual(document.errors, []);
  const workflow = document.toJS();
  assert.deepEqual(Object.keys(workflow.jobs).sort(), ['admin', 'android', 'android-device-tests', 'backend', 'web']);
  assert.deepEqual(workflow.jobs['android-device-tests'].strategy.matrix['api-level'], [26, 30, 34, 35]);
  const android = JSON.stringify(workflow.jobs.android.steps);
  assert.match(android, /jacocoTestCoverageVerification/);
  assert.match(android, /ktlintCheck/);
  assert.match(android, /Require the single committed Room baseline/);
  const web = workflow.jobs.web.steps.map(step => step.run).filter(Boolean);
  assert.ok(web.indexOf('npm run build') < web.indexOf('npm test'));
  assert.ok(web.includes('npm run typecheck'));
  for (const name of ['android.yml', 'admin.yml', 'backend.yml'])
    await assert.rejects(access(new URL(name, root)), { code: 'ENOENT' });
  assert.deepEqual(workflow.permissions, { contents: 'read' });
  assert.ok(workflow.on.pull_request === null);
});

test('protected GitHub release uses environment-scoped OIDC and never deploys pull requests', async () => {
  const { source, workflow } = await releaseWorkflow();
  assert.deepEqual(Object.keys(workflow.on), ['workflow_dispatch']);
  assert.deepEqual(workflow.permissions, { contents: 'read' });
  assert.equal(workflow.concurrency['cancel-in-progress'], false);
  const job = workflow.jobs.release;
  assert.equal(job.if, "github.ref == 'refs/heads/main' || github.ref == 'refs/heads/master'");
  assert.equal(job.environment, 'production');
  assert.deepEqual(job.permissions, { contents: 'read', 'id-token': 'write' });
  assert.ok(job.steps.some(step => step.uses === 'azure/login@v2' &&
    step.with['client-id'] === '${{ vars.AZURE_CLIENT_ID }}' &&
    step.with['tenant-id'] === '${{ vars.AZURE_TENANT_ID }}' &&
    step.with['subscription-id'] === '${{ vars.AZURE_SUBSCRIPTION_ID }}'));
  assert.doesNotMatch(source, /client-secret|AZURE_CREDENTIALS|publish-profile|pull_request_target/);
  assert.equal(job.steps[0].with['persist-credentials'], false);
  assert.match(source, /cache-disabled: true/);
  const firewallCleanup = job.steps.find(step => step.name === 'Remove temporary SQL firewall access');
  assert.equal(firewallCleanup.if, 'always()');
  assert.match(firewallCleanup.run, /firewall-rule delete/);
  const secretCleanup = job.steps.at(-1);
  assert.equal(secretCleanup.if, 'always()');
  assert.match(secretCleanup.run, /rm -f "\$OTP_RELEASE_CONFIG_FILE" "\$ANDROID_KEYSTORE_FILE"/);
});

test('GitHub release deploys web, builds Android, registers, verifies, then publishes only public artifacts', async () => {
  const { source, workflow } = await releaseWorkflow();
  const steps = workflow.jobs.release.steps;
  const index = text => steps.findIndex(step => JSON.stringify(step).includes(text));
  for (const text of ['npm run test:sql', 'az webapp deploy', 'node apps/web/scripts/android-release.mjs',
    ':app:assembleRelease', 'cli.js register-app-key', 'verifyRelease', 'actions/upload-artifact@'])
    assert.notEqual(index(text), -1, `Missing release gate: ${text}`);
  assert.ok(index('npm run test:sql') < index('az webapp deploy'));
  assert.ok(index('az webapp deploy') < index('node apps/web/scripts/android-release.mjs'));
  assert.ok(index('node apps/web/scripts/android-release.mjs') < index(':app:assembleRelease'));
  assert.ok(index(':app:assembleRelease') < index('cli.js register-app-key'));
  assert.ok(index('cli.js register-app-key') <= index('verifyRelease'));
  assert.ok(index('verifyRelease') < index('actions/upload-artifact@'));
  assert.ok(index('firewall-rule delete') < index('actions/upload-artifact@'));
  const publication = steps[index('actions/upload-artifact@')];
  assert.equal(publication.if, undefined, 'Publication must retain the default success-only gate');
  assert.equal(publication.with.path, '${{ runner.temp }}/verified-release/');
  assert.equal(publication.with['if-no-files-found'], 'error');
  assert.match(source, /defaultHostName/);
  assert.match(source, /--no-configuration-cache/);
  assert.match(source, /"\$apksigner" verify "\$apk"/);
  assert.match(source, /dex\.includes\(Buffer\.from\(process\.env\[name\]\)\)/);
  assert.match(source, /::add-mask::\$ORG_GRADLE_PROJECT_APP_API_KEY/);
  assert.match(source, /::add-mask::\$SQL_ACCESS_TOKEN/);
  assert.match(source, /::add-mask::\$APP_KEY_PEPPER/);
  assert.doesNotMatch(source, /app-keys\/.*revoke|cli\.js create-admin|az group create|az appservice plan create/);
  const android = await readFile(new URL('../../../android/app/build.gradle.kts', import.meta.url), 'utf8');
  assert.match(android, new RegExp(`versionName = "${workflow.jobs.release.env.ANDROID_VERSION.replaceAll('.', '\\.')}"`));
});
