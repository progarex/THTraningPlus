import assert from 'node:assert/strict';
import { readFile } from 'node:fs/promises';
import test from 'node:test';
import { parseDocument } from 'yaml';

test('the Azure DevOps lane parses, requires real SQL before publishing and cannot deploy', async () => {
  const source = await readFile(new URL('../../../../azure-pipelines.singleapp.yml', import.meta.url), 'utf8');
  const document = parseDocument(source, { uniqueKeys: true });
  assert.deepEqual(document.errors, []);
  const pipeline = document.toJS();
  assert.equal(pipeline.jobs.length, 1);
  const job = pipeline.jobs[0];
  assert.equal(job.job, 'BuildAndVerify');
  assert.match(pipeline.variables.sqlImage, /^mcr\.microsoft\.com\/mssql\/server@sha256:[a-f0-9]{64}$/);
  const testIndex = job.steps.findIndex((step) => step.bash?.includes('npm run test:sql'));
  const artifactIndex = job.steps.findIndex((step) => step.task === 'PublishPipelineArtifact@1');
  assert.ok(testIndex >= 0 && artifactIndex > testIndex);
  assert.equal(job.steps[artifactIndex].condition, 'succeeded()');
  assert.ok(job.steps.some((step) => step.env?.SQL_TEST_PASSWORD === '$(SqlTestPassword)'));
  const gates = job.steps[testIndex].bash;
  assert.match(gates, /npm run generate:openapi/);
  assert.match(gates, /npm --prefix \.\.\/\.\.\/contracts run check:target/);
  assert.match(gates, /npm --prefix \.\.\/\.\.\/contracts run generate/);
  assert.ok(job.steps.some((step) => step.condition === 'always()' && step.bash?.includes('docker rm --force otplus-ci-sql')));
  assert.doesNotMatch(source, /\bAzureCLI@|\baz\s+(?:group|webapp|sql|role|ad|deployment)\b/);
});
