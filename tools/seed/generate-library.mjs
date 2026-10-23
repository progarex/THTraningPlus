import { readFileSync, writeFileSync } from 'node:fs';
import { fileURLToPath } from 'node:url';
import { createRequire } from 'node:module';
import path from 'node:path';

// Fixed provenance date keeps regeneration byte-for-byte deterministic.
const root = fileURLToPath(new URL('../../', import.meta.url));
const read = (file) => JSON.parse(readFileSync(path.join(root, file), 'utf8').replace(/^\uFEFF/, ''));
const movements = read('tools/seed/movements.json');
const catalog = new Map(movements.map((movement) => [movement.key, movement]));
const scoreTypes = ['TIME', 'TIME_OR_REPS', 'ROUNDS_REPS', 'ROUNDS', 'REPS', 'LOAD', 'LOAD_SETS', 'DISTANCE', 'DISTANCE_TIME', 'CALORIES', 'EACH_ROUND_REPS', 'EACH_ROUND_TIME', 'COMPLETION'];
const workouts = [];
const item = (movement, amount = 10, load) => {
  const measure = catalog.get(movement)?.measure;
  if (!measure) throw new Error(`Unknown movement: ${movement}`);
  const field = { REPS: 'reps', DISTANCE: 'distanceM', CALORIES: 'calories', TIME: 'durationSec' }[measure];
  return { movement, [field]: amount, ...(load ? { rxLoadKg: { male: load, female: load * 0.75 } } : {}) };
};
const add = (name, spanish, category, format, scoreType, items, options, tags) => {
  workouts.push({
    id: name.toLowerCase().replaceAll(' ', '-'), name, category,
    blocks: [{ format, scoreType, items, ...options }], tags,
    description: `${name} / ${spanish}. Choose a sustainable pace and scale load or complexity to your ability. / Elige un ritmo sostenible y adapta la carga o dificultad a tu capacidad.`,
  });
};
const circuit = (keys, reps = 10) => keys.map((key) => item(key, catalog.get(key).measure === 'DISTANCE' ? 200 : reps));
[
  ['Amber Circuit', 'Circuito ámbar', ['thruster', 'pull_up']],
  ['Cedar Steps', 'Pasos de cedro', ['box_step_up', 'kb_swing', 'sit_up']],
  ['Copper Crossing', 'Cruce de cobre', ['run', 'push_up', 'air_squat']],
  ['Pebble Carry', 'Porteo de guijarros', ['farmers_carry', 'burpee', 'db_squat_clean']],
  ['Ridge Relay', 'Relevo de cresta', ['row', 'wall_ball', 'box_jump']],
  ['Willow Rings', 'Anillas del sauce', ['ring_push_up', 'ring_dip', 'walking_lunge']],
  ['Dune Traverse', 'Travesía de dunas', ['sled_push', 'sled_pull', 'sandbag_lunge', 'burpee_broad_jump']],
  ['Harbor Ladder', 'Escalera del puerto', ['hang_power_clean', 't2b', 'double_under']],
  ['Slate Ascent', 'Ascenso de pizarra', ['power_snatch', 'bar_facing_burpee', 'overhead_squat', 'snatch']],
  ['Birch Passage', 'Paso del abedul', ['run_backwards', 'jumping_pull_up', 'back_extension']],
].forEach(([name, es, keys], i) => add(name, es, 'CLASSIC', 'FOR_TIME', i % 3 === 2 ? 'TIME_OR_REPS' : 'TIME',
  i === 0 ? [item('thruster', 12, 30), item('pull_up', 8)] : circuit(keys, 8 + i),
  i === 0 ? { rounds: 4 } : { rounds: 3 + i % 3, ...(i % 3 === 2 ? { timeCapSec: 900 + i * 60 } : {}) },
  [i < 3 ? 'short' : 'medium', 'circuit']));
[
  ['Meadow Loop', 'Vuelta de pradera', ['push_up', 'air_squat', 'sit_up']],
  ['Orchard Rhythm', 'Ritmo del huerto', ['kb_swing', 'box_jump', 'run']],
  ['Tidewheel', 'Rueda de marea', ['row_cal']],
  ['Fern Flow', 'Flujo de helecho', ['db_split_clean', 'burpee_box_jump', 'c2b_pull_up']],
  ['Quartz Pulse', 'Pulso de cuarzo', ['bike_cal']],
  ['Moss Circuit', 'Circuito de musgo', ['strict_pull_up', 'pistol', 'push_press']],
  ['Cloudmill', 'Molino de nubes', ['ski_cal']],
  ['Acorn Rounds', 'Rondas de bellota', ['sdhp', 'kte', 'box_step_up']],
  ['Summit Weave', 'Trama de cumbre', ['burpee_pull_up', 'db_burpee_deadlift', 'walking_lunge']],
  ['Lagoon Motion', 'Movimiento de laguna', ['ghd_sit_up', 'l_pull_up', 'plate_run', 'plate_oh_lunge']],
].forEach(([name, es, keys], i) => add(name, es, 'CLASSIC', 'AMRAP', keys.length === 1 ? 'CALORIES' : i % 3 === 0 ? 'ROUNDS_REPS' : 'REPS',
  circuit(keys), { durationSec: 600 + i * 120 }, [i < 3 ? 'short' : 'medium', 'circuit']));
[
  ['Pine Minutes', 'Minutos de pino', ['power_clean', 'push_up']],
  ['Reed Cadence', 'Cadencia de juncos', ['row_cal', 'air_squat']],
  ['Coral Clock', 'Reloj de coral', ['bike_cal', 'sit_up']],
  ['Flint Practice', 'Práctica de sílex', ['hspu', 'front_squat']],
  ['Cove Rotation', 'Rotación de cala', ['ski_cal', 'wall_ball']],
  ['Alder Balance', 'Equilibrio del aliso', ['ring_hspu', 'muscle_up']],
  ['Basin Tempo', 'Tempo de cuenca', ['rope_climb', 'power_clean_and_jerk']],
  ['Glade Turns', 'Giros del claro', ['jumping_jack', 'rest']],
].forEach(([name, es, keys], i) => add(name, es, 'ENGINE', 'EMOM', i % 2 ? 'ROUNDS' : 'COMPLETION', circuit(keys, 6),
  { durationSec: (12 + i * 2) * 60, intervalSec: 60, note: 'Alternate listed movements each minute; rest for the remainder. / Alterna los movimientos cada minuto y descansa el tiempo restante.' }, ['medium', 'pacing']));
[
  ['Estuary Repeats', 'Repeticiones del estuario', ['run']],
  ['Delta Drive', 'Impulso del delta', ['row']],
  ['Sandstone Bursts', 'Ráfagas de arenisca', ['bike_cal']],
  ['Hollow Sprints', 'Sprints de la hondonada', ['plate_run']],
  ['Cascade Sets', 'Series de cascada', ['ski']],
  ['Timber Waves', 'Olas de madera', ['burpee', 'kb_swing']],
].forEach(([name, es, keys], i) => add(name, es, 'ENGINE', 'INTERVALS', i % 2 ? 'EACH_ROUND_TIME' : 'EACH_ROUND_REPS',
  circuit(keys, 12), { rounds: 5 + i, intervalSec: 120, restBetweenRoundsSec: 60 }, ['medium', 'intervals']));
[
  ['Dawn Sparks', 'Chispas del alba', 'air_squat'], ['Twilight Push', 'Empuje del crepúsculo', 'push_up'],
  ['Leafbeat', 'Latido de hojas', 'sit_up'], ['Rainbeat', 'Latido de lluvia', 'bike_cal'],
].forEach(([name, es, key], i) => add(name, es, 'ENGINE', 'TABATA', i % 2 ? 'REPS' : 'EACH_ROUND_REPS',
  [item(key)], { rounds: 8, intervalSec: 20, restBetweenRoundsSec: 10 }, ['short', 'intervals']));
[
  ['Granite Foundation', 'Base de granito', 'back_squat'], ['Iron Horizon', 'Horizonte de hierro', 'deadlift'],
  ['Stone Arch', 'Arco de piedra', 'bench_press'], ['Oak Column', 'Columna de roble', 'strict_press'],
  ['Peak Balance', 'Equilibrio de cima', 'squat_snatch'], ['River Lift', 'Alzada del río', 'squat_clean'],
  ['Basalt Drive', 'Empuje de basalto', 'push_jerk'], ['Anchor Lift', 'Alzada del ancla', 'clean_and_jerk'],
].forEach(([name, es, key], i) => add(name, es, 'STRENGTH_TEST', 'STRENGTH', i % 2 ? 'LOAD' : 'LOAD_SETS',
  [item(key, 3 + i % 3)], { rounds: 5, restBetweenRoundsSec: 150, note: 'Build gradually with controlled technique; record working loads. / Aumenta progresivamente con técnica controlada y registra las cargas.' }, ['medium', 'strength', 'barbell']));
[
  ['Drift Press', 'Press a la deriva', 'push_up'], ['Canopy Reach', 'Alcance del dosel', 'pull_up'],
  ['Prairie Spring', 'Salto de pradera', 'burpee'], ['Brook Swing', 'Swing del arroyo', 'kb_swing'],
].forEach(([name, es, key], i) => add(name, es, 'CLASSIC', 'MAX_REPS', 'REPS', [item(key)], { durationSec: 120 + i * 60 }, ['short', 'capacity']));
[
  ['Ember Rise', 'Ascenso de brasa', 'thruster'], ['Spruce Rise', 'Ascenso de abeto', 'box_jump'],
  ['Valley Rise', 'Ascenso del valle', 'burpee'], ['Marsh Rise', 'Ascenso de marisma', 'air_squat'],
].forEach(([name, es, key]) => add(name, es, 'ENGINE', 'DEATH_BY', 'ROUNDS_REPS', [item(key, 1)],
  { intervalSec: 60, note: 'Start with one rep; add one rep each minute until unable to finish. / Empieza con una repetición y añade una cada minuto hasta no poder completar.' }, ['medium', 'ladder']));
[
  ['Coastal Stride', 'Zancada costera', 'run', 'TIME', 3000], ['Canal Glide', 'Deslizamiento del canal', 'row', 'DISTANCE_TIME', 2500],
  ['Open Horizon', 'Horizonte abierto', 'run', 'DISTANCE', 400], ['Lake Cruise', 'Crucero del lago', 'row', 'DISTANCE', 250],
  ['Windward Ride', 'Pedaleo a barlovento', 'bike_cal', 'DISTANCE_TIME', 60], ['Snowline Glide', 'Deslizamiento de nieve', 'ski', 'TIME', 2000],
].forEach(([name, es, key, score, amount], i) => add(name, es, key === 'run' ? 'RUNNING' : 'ENGINE', 'ENDURANCE', score,
  [item(key, amount)], score === 'DISTANCE' ? { durationSec: 1800 + i * 300 } : {}, ['long', 'endurance']));
// A bike calorie movement cannot express a distance result; use a timed calorie engine workout instead.
const ride = workouts.find((workout) => workout.id === 'windward-ride');
ride.blocks[0] = { format: 'AMRAP', scoreType: 'CALORIES', items: [item('bike_cal', 10)], durationSec: 2400 };
// One multi-block strength session keeps multi-block result, history and dashboard paths covered.
workouts.push({
  id: 'three-lift-ledger', name: 'Three Lift Ledger', category: 'STRENGTH_TEST',
  blocks: ['back_squat', 'strict_press', 'deadlift'].map((key) => ({
    format: 'STRENGTH', scoreType: 'LOAD', items: [item(key, 1)], rounds: 3, restBetweenRoundsSec: 180,
    note: 'Best single within three attempts. / Mejor repetición única en tres intentos.',
  })),
  tags: ['long', 'strength', 'barbell'],
  description: 'Three Lift Ledger / Registro de tres levantamientos. Record your best single on each lift; the session total is the sum. / Registra tu mejor repetición única en cada levantamiento; el total es la suma.',
});
const library = { schemaVersion: 1, units: { load: 'kg', distance: 'm', duration: 's', box: 'cm' },
  notes: 'Original library, generated 2026-10-23. No third-party benchmark names. English names and bilingual descriptions; localized movement names are retained. Scale prescriptions to ability.',
  scoreTypes, movements, workouts };
const require = createRequire(path.join(root, 'apps/admin-web/package.json'));
const Ajv = require('ajv');
const validate = new Ajv({ allErrors: true }).compile(read('contracts/workout.schema.json'));
for (const workout of workouts) {
  if (!validate(workout)) throw new Error(`${workout.id}: ${JSON.stringify(validate.errors)}`);
}
const output = `${JSON.stringify(library, null, 2)}\n`;
const destinations = ['assets/opentraining_workout_library.json'];
if (process.argv.includes('--check')) {
  for (const destination of destinations) {
    if (readFileSync(path.join(root, destination), 'utf8') !== output) throw new Error(`${destination} is not generated output`);
  }
} else {
  for (const destination of destinations) writeFileSync(path.join(root, destination), output);
}
const counts = (values) => Object.fromEntries([...new Set(values)].map((value) => [value, values.filter((entry) => entry === value).length]));
console.log(JSON.stringify({ workouts: workouts.length, movements: movements.length,
  formats: counts(workouts.map((workout) => workout.blocks[0].format)), categories: counts(workouts.map((workout) => workout.category)),
  scores: counts(workouts.map((workout) => workout.blocks[0].scoreType)) }, null, 2));
