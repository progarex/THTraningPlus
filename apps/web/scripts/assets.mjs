import { copyFile, mkdir, readFile, writeFile } from 'node:fs/promises';
import path from 'node:path';
import { fileURLToPath } from 'node:url';
import wawoff2 from 'wawoff2';

const root = fileURLToPath(new URL('..', import.meta.url));
const repository = path.resolve(root, '..', '..');
const publicRoot = path.join(root, 'public');
const dataRoot = path.join(root, 'dist', 'data');
const migrationRoot = path.join(root, 'dist', 'db');
await Promise.all([
  mkdir(path.join(publicRoot, 'brand', 'fonts'), { recursive: true }),
  mkdir(path.join(publicRoot, 'data'), { recursive: true }),
  mkdir(dataRoot, { recursive: true }),
  mkdir(migrationRoot, { recursive: true }),
]);

const logos = [
  'app_icon_dark.svg', 'app_icon_light.svg', 'app_icon_signal.svg',
  'lockup_horizontal_dark.svg', 'lockup_horizontal_light.svg',
  'mark_mono_ink.svg', 'mark_mono_white.svg', 'mark_color.svg',
];
await Promise.all(logos.map((name) => copyFile(
  path.join(repository, 'assets', 'logo', 'svg', name),
  path.join(publicRoot, 'brand', name),
)));
await Promise.all(['OFL_Archivo.txt', 'OFL_Inter.txt'].map((name) => copyFile(
  path.join(repository, 'assets', 'licenses', name),
  path.join(publicRoot, 'brand', name),
)));
const fonts = [
  ['archivo_extrabold.ttf', 'archivo-extrabold.woff2'],
  ['archivo_medium.ttf', 'archivo-medium.woff2'],
  ['inter_regular.ttf', 'inter-regular.woff2'],
  ['inter_semibold.ttf', 'inter-semibold.woff2'],
];
for (const [source, target] of fonts) {
  const input = await readFile(path.join(repository, 'assets', 'android', 'res', 'font', source));
  const output = await wawoff2.compress(input);
  await writeFile(path.join(publicRoot, 'brand', 'fonts', target), output);
}
const canonical = [
  [path.join(repository, 'assets', 'opentraining_workout_library.json'), 'workout-library.json'],
  [path.join(repository, 'contracts', 'workout.schema.json'), 'workout.schema.json'],
];
await Promise.all(canonical.flatMap(([source, name]) => [
  copyFile(source, path.join(publicRoot, 'data', name)),
  copyFile(source, path.join(dataRoot, name)),
]));

// Copy only migration files, never credentials or an arbitrary directory tree.
const { readdir, unlink } = await import('node:fs/promises');
await Promise.all((await readdir(migrationRoot)).filter(name => /^\d+_[a-z0-9_-]+\.sql$/i.test(name)).map(name => unlink(path.join(migrationRoot, name))));
const migrations = await readdir(path.join(root, 'db'));
await Promise.all(migrations.filter((name) => /^\d+_[a-z0-9_-]+\.sql$/i.test(name)).map((name) =>
  copyFile(path.join(root, 'db', name), path.join(migrationRoot, name)),
));
console.log('Brand fonts/logos, canonical data and versioned SQL migrations prepared.');
