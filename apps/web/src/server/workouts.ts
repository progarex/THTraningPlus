import { readFileSync, existsSync } from 'node:fs';
import { fileURLToPath } from 'node:url';
import { Ajv, type Plugin } from 'ajv';
import addFormats from 'ajv-formats';
import type { Workout } from '../shared/schemas.js';
import { fail } from './errors.js';

function dataPath(name: string, source: string): string {
  const artifact = fileURLToPath(new URL(`../data/${name}`, import.meta.url));
  return existsSync(artifact) ? artifact : fileURLToPath(new URL(`../../../../${source}`, import.meta.url));
}
const schema = JSON.parse(readFileSync(dataPath('workout.schema.json', 'contracts/workout.schema.json'), 'utf8'));
export const canonicalSource = readFileSync(dataPath('workout-library.json', 'assets/opentraining_workout_library.json'), 'utf8');
export const canonicalLibrary = JSON.parse(canonicalSource) as {
  workouts: Workout[]; movements: { key: string; measure: string }[];
};
const ajv = new Ajv({ strict: true, allErrors: false });
(addFormats as unknown as Plugin<unknown>)(ajv);
const validate = ajv.compile(schema);
const movements = new Map(canonicalLibrary.movements.map(item => [item.key, item.measure]));
for (const key of ['outdoor-hike', 'outdoor-bike', 'outdoor-walk', 'outdoor-trail-run']) movements.set(key, 'DISTANCE');
export function validateWorkout(value: Workout): void {
  if (!validate(value)) fail(400, 'INVALID_WORKOUT');
  for (const block of value.blocks) {
    const allowed: Record<string, string[]> = {
      FOR_TIME: block.timeCapSec ? ['TIME', 'TIME_OR_REPS'] : ['TIME'],
      AMRAP: ['ROUNDS_REPS', 'REPS', 'CALORIES', 'ROUNDS'], EMOM: ['ROUNDS', 'COMPLETION'],
      TABATA: ['EACH_ROUND_REPS', 'EACH_ROUND_TIME', 'REPS'],
      INTERVALS: ['EACH_ROUND_REPS', 'EACH_ROUND_TIME', 'REPS', 'DISTANCE', 'DISTANCE_TIME', 'COMPLETION'],
      STRENGTH: ['LOAD', 'LOAD_SETS'], MAX_REPS: ['REPS'], DEATH_BY: ['ROUNDS_REPS'], ENDURANCE: ['DISTANCE', 'DISTANCE_TIME', 'TIME'],
    };
    const implicitRounds = (block.format === 'EMOM' && block.durationSec && block.intervalSec &&
      block.durationSec % block.intervalSec === 0) || (block.format === 'INTERVALS' && block.items.length > 1);
    if (!allowed[block.format]?.includes(block.scoreType) || (block.format === 'AMRAP' && !block.durationSec) ||
      (block.repScheme?.length && block.rounds != null && block.rounds !== block.repScheme.length) ||
      ((['EMOM', 'INTERVALS', 'TABATA'].includes(block.format) || ['LOAD_SETS', 'EACH_ROUND_REPS', 'EACH_ROUND_TIME'].includes(block.scoreType)) && !block.rounds && !implicitRounds))
      fail(400, 'INVALID_WORKOUT');
    for (const item of block.items) {
      const fields = ['reps', 'distanceM', 'calories', 'durationSec'] as const;
      const present = fields.filter(key => item[key] != null);
      const field = ({ REPS: 'reps', DISTANCE: 'distanceM', CALORIES: 'calories', TIME: 'durationSec' } as const)[movements.get(item.movement) as 'REPS'];
      const timedStation = ['INTERVALS', 'TABATA', 'EMOM', 'ENDURANCE', 'AMRAP'].includes(block.format) && item.durationSec != null;
      if (!field || present.length > 1 || (present.length === 1 && item[field] == null && !timedStation) ||
        (item.rxLoadKg && item.relativeLoad) ||
        (((block.scoreType === 'ROUNDS_REPS' && block.format !== 'DEATH_BY') || block.scoreType === 'LOAD_SETS') &&
          field === 'reps' && item.reps == null && !(block.repScheme?.length && present.length === 0)))
        fail(400, 'INVALID_WORKOUT');
    }
  }
}
export function clubToday(timeZone: string, now: Date): string {
  const parts = new Intl.DateTimeFormat('en', { timeZone, year: 'numeric', month: '2-digit', day: '2-digit' }).formatToParts(now);
  const part = (name: string) => parts.find(value => value.type === name)!.value;
  return `${part('year')}-${part('month')}-${part('day')}`;
}
