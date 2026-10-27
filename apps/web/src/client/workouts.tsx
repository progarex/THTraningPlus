import { z } from 'zod';
import validate from '../generated/workout-validator.js';
import { workoutSchema } from '../shared';
import type { Block, Format, Library, Movement, Score, Workout } from './models';
import { useLocale } from './locale';

export const formatScores: Record<Format, Score[]> = {
  FOR_TIME: ['TIME', 'TIME_OR_REPS'], AMRAP: ['ROUNDS_REPS', 'REPS', 'CALORIES', 'ROUNDS'],
  EMOM: ['ROUNDS', 'COMPLETION'], INTERVALS: ['EACH_ROUND_REPS', 'EACH_ROUND_TIME', 'REPS'],
  TABATA: ['EACH_ROUND_REPS', 'EACH_ROUND_TIME', 'REPS'], STRENGTH: ['LOAD', 'LOAD_SETS'],
  MAX_REPS: ['REPS'], DEATH_BY: ['ROUNDS_REPS'], ENDURANCE: ['DISTANCE', 'DISTANCE_TIME', 'TIME'],
};
const movementSchema = z.object({ key: z.string(), nameEn: z.string(), nameEs: z.string(),
  measure: z.enum(['REPS', 'DISTANCE', 'CALORIES', 'TIME']), category: z.string() });
const librarySchema = z.object({ workouts: z.array(workoutSchema), movements: z.array(movementSchema) });
let libraryPromise: Promise<Library> | undefined;
export function loadLibrary(): Promise<Library> {
  libraryPromise ??= fetch('/data/workout-library.json', { credentials: 'same-origin' })
    .then(async response => { if (!response.ok) throw new Error('LIBRARY_UNAVAILABLE'); return librarySchema.parse(await response.json()); })
    .catch(error => { libraryPromise = undefined; throw error; });
  return libraryPromise;
}
export const measureFields = { REPS: 'reps', DISTANCE: 'distanceM', CALORIES: 'calories', TIME: 'durationSec' } as const;
export function validWorkout(value: unknown, movements: Movement[]): value is Workout {
  if (!validate(value) || !workoutSchema.safeParse(value).success) return false;
  const workout = value as Workout;
  return workout.blocks.every(block => {
    if (!formatScores[block.format].includes(block.scoreType)) return false;
    if (block.format === 'FOR_TIME' && block.scoreType === 'TIME_OR_REPS' && !block.timeCapSec) return false;
    if (block.format === 'AMRAP' && !block.durationSec) return false;
    if (block.repScheme?.length && block.rounds != null && block.rounds !== block.repScheme.length) return false;
    if ((['EMOM', 'INTERVALS', 'TABATA'].includes(block.format) || ['LOAD_SETS', 'EACH_ROUND_REPS', 'EACH_ROUND_TIME'].includes(block.scoreType)) && !block.rounds) return false;
    return block.items.every(item => {
      const movement = movements.find(entry => entry.key === item.movement);
      if (!movement) return false;
      const present = Object.values(measureFields).filter(field => item[field] != null);
      if (present.length > 1 || (present.length === 1 && item[measureFields[movement.measure]] == null) || (item.rxLoadKg && item.relativeLoad)) return false;
      if (movement.measure === 'REPS' && ((block.scoreType === 'ROUNDS_REPS' && block.format !== 'DEATH_BY') || block.scoreType === 'LOAD_SETS') && !item.reps && !block.repScheme?.length) return false;
      return true;
    });
  });
}
export function newBlock(format: Format = 'FOR_TIME'): Block {
  return { format, scoreType: formatScores[format][0]!, items: [{ movement: 'air_squat', reps: 10 }],
    ...(format === 'AMRAP' ? { durationSec: 600 } : {}),
    ...(['EMOM', 'INTERVALS', 'TABATA'].includes(format) ? { rounds: 8, intervalSec: 60 } : {}) };
}
export function newWorkout(): Workout {
  return { id: crypto.randomUUID(), name: 'Custom workout', category: 'CUSTOM', tags: [], blocks: [newBlock()] };
}
export function addDays(date: string, days: number): string {
  const value = new Date(`${date}T12:00:00Z`); value.setUTCDate(value.getUTCDate() + days);
  return value.toISOString().slice(0, 10);
}
export function clubToday(timeZone: string, now = new Date()): string {
  const parts = new Intl.DateTimeFormat('en', { timeZone, year: 'numeric', month: '2-digit', day: '2-digit' }).formatToParts(now);
  const part = (name: string) => parts.find(item => item.type === name)?.value;
  return `${part('year')}-${part('month')}-${part('day')}`;
}
export function WorkoutSummary({ workout }: { workout: Workout }) {
  const { t } = useLocale();
  return <div className="workout-summary">{workout.blocks.map((block, index) => <div key={index}><strong>{block.label || block.format.replaceAll('_', ' ')} <small>· {block.scoreType.replaceAll('_', ' ')}</small></strong><p>{block.rounds ? `${block.rounds} ${t('rounds', 'rondas')} · ` : ''}{block.durationSec ? `${block.durationSec / 60} min` : ''}{block.timeCapSec ? `${t('Cap', 'Límite')}: ${block.timeCapSec / 60} min` : ''}{block.repScheme?.join(' – ')}</p><ul>{block.items.map((item, itemIndex) => <li key={itemIndex}>{item.reps && `${item.reps} × `}{item.distanceM && `${item.distanceM} m `}{item.calories && `${item.calories} cal `}{item.durationSec && `${item.durationSec} s `}{item.movement.replaceAll('_', ' ')}{item.rxLoadKg && ` · ${item.rxLoadKg.male}/${item.rxLoadKg.female} kg`}{item.rxBoxCm && ` · ${item.rxBoxCm.male}/${item.rxBoxCm.female} cm`}{item.relativeLoad && ` · ${item.relativeLoad.factor} × ${item.relativeLoad.of}`}{item.note && <small> — {item.note}</small>}</li>)}</ul>{block.note && <p>{block.note}</p>}</div>)}</div>;
}
