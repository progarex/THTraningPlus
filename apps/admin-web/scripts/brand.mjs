import { mkdir, copyFile, writeFile } from 'node:fs/promises';
import { fileURLToPath } from 'node:url';
import path from 'node:path';

const root = path.resolve(path.dirname(fileURLToPath(import.meta.url)), '../../..');
const destination = path.join(root, 'apps', 'admin-web', 'public', 'brand');
await mkdir(destination, { recursive: true });
const files = [
  'logo/svg/lockup_horizontal_dark.svg',
  'logo/svg/lockup_horizontal_light.svg',
  'logo/svg/mark_reversed.svg',
  'logo/svg/app_icon_dark.svg',
  'android/res/font/inter_regular.ttf',
  'android/res/font/inter_semibold.ttf',
  'android/res/font/archivo_extrabold.ttf',
  'licenses/OFL_Archivo.txt',
  'licenses/OFL_Inter.txt',
];
await Promise.all(files.map(file => copyFile(path.join(root, 'assets', ...file.split('/')), path.join(destination, path.basename(file)))));
await writeFile(path.join(destination, '..', 'release.json'), JSON.stringify({ app: 'OpenTraining+ Admin', version: '0.1.0', builtAt: new Date().toISOString() }) + '\n');
