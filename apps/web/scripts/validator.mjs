import { mkdir, readFile, writeFile } from 'node:fs/promises';
import { fileURLToPath } from 'node:url';
import path from 'node:path';
import Ajv from 'ajv';
import addFormats from 'ajv-formats';
import standaloneCode from 'ajv/dist/standalone/index.js';
import { build } from 'esbuild';

const root = fileURLToPath(new URL('..', import.meta.url));
const schemaPath = path.resolve(root, '..', '..', 'contracts', 'workout.schema.json');
const schema = JSON.parse(await readFile(schemaPath, 'utf8'));
const ajv = new Ajv({ strict: true, allErrors: true, code: { source: true } });
addFormats(ajv);
const validate = ajv.compile(schema);
const generated = path.join(root, 'src', 'generated');
await mkdir(generated, { recursive: true });
await build({
  stdin: {
    contents: standaloneCode(ajv, validate),
    sourcefile: 'canonical-workout-validator.cjs',
    resolveDir: root,
    loader: 'js',
  },
  outfile: path.join(generated, 'workout-validator.js'),
  bundle: true,
  format: 'esm',
  platform: 'browser',
  target: 'es2022',
  minify: true,
  legalComments: 'inline',
});
await writeFile(path.join(generated, 'workout-validator.d.ts'), `import type { ErrorObject } from 'ajv';
declare function validate(data: unknown): boolean;
declare namespace validate { let errors: ErrorObject[] | null; }
export default validate;
`);
console.log('Canonical validator generated as bundled CSP-safe ESM (no runtime compilation).');
