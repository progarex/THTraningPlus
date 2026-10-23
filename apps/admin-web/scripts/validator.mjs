import Ajv from 'ajv';
import standaloneCode from 'ajv/dist/standalone/index.js';
import { readFile, writeFile, mkdir } from 'node:fs/promises';
import { fileURLToPath } from 'node:url';
import path from 'node:path';

const root = path.resolve(path.dirname(fileURLToPath(import.meta.url)), '../../..');
const schema = JSON.parse(await readFile(path.join(root, 'contracts', 'workout.schema.json'), 'utf8'));
const ajv = new Ajv({ strict: true, allowUnionTypes: true, code: { source: true, esm: true } });
const validate = ajv.compile(schema);
const destination = path.join(root, 'apps', 'admin-web', 'src', 'generated');
await mkdir(destination, { recursive: true });
await writeFile(path.join(destination, 'workout-validator.js'), standaloneCode(ajv, validate));
