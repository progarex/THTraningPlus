import { expect, it } from 'vitest';
import { validWorkout } from '../../src/client/workouts';
import type { Movement } from '../../src/client/models';

const movements = [
  { key: 'thruster', nameEn: 'Thruster', nameEs: 'Thruster', measure: 'REPS', category: 'WEIGHTLIFTING' },
  { key: 'pull_up', nameEn: 'Pull-up', nameEs: 'Dominada', measure: 'REPS', category: 'GYMNASTICS' },
  { key: 'plate_run', nameEn: 'Plate run', nameEs: 'Carrera con disco', measure: 'DISTANCE', category: 'MONOSTRUCTURAL' },
] as Movement[];
const workout = (block: Record<string, unknown>) => ({
  id: 'custom-ladder', name: 'Ladder', category: 'CUSTOM', tags: ['custom'],
  blocks: [{ items: [{ movement: 'thruster' }, { movement: 'pull_up' }, { movement: 'thruster' }], ...block }],
});

it('accepts 21-15-9, increasing and AMRAP ladder schemes with repeated rows and rejects rounds that differ from the scheme', () => {
  expect(validWorkout(workout({ format: 'FOR_TIME', scoreType: 'TIME', repScheme: [21, 15, 9], rounds: 3 }), movements)).toBe(true);
  expect(validWorkout(workout({ format: 'FOR_TIME', scoreType: 'TIME', repScheme: [3, 6, 9, 12] }), movements)).toBe(true);
  expect(validWorkout(workout({ format: 'AMRAP', scoreType: 'ROUNDS_REPS', durationSec: 720, repScheme: [3, 6, 9, 12, 15] }), movements)).toBe(true);
  expect(validWorkout(workout({ format: 'FOR_TIME', scoreType: 'TIME', repScheme: [21, 15, 9], rounds: 2 }), movements)).toBe(false);
  expect(validWorkout(workout({ format: 'AMRAP', scoreType: 'ROUNDS_REPS', durationSec: 720, repScheme: [3, 6], rounds: 3 }), movements)).toBe(false);
  expect(validWorkout(workout({ format: 'AMRAP', scoreType: 'ROUNDS_REPS', durationSec: 720 }), movements)).toBe(false);
});
it('requires reps only on rep-unit rows without a scheme for rounds+reps scores', () => {
  const amrap = (items: Record<string, unknown>[], repScheme?: number[]) => ({
    id: 'custom-reps', name: 'Reps', category: 'CUSTOM', tags: ['custom'],
    blocks: [{ format: 'AMRAP', scoreType: 'ROUNDS_REPS', durationSec: 600, ...(repScheme ? { repScheme } : {}), items }],
  });
  expect(validWorkout(amrap([{ movement: 'thruster', reps: 10 }, { movement: 'plate_run', distanceM: 200 }]), movements)).toBe(true);
  expect(validWorkout(amrap([{ movement: 'thruster' }, { movement: 'plate_run', distanceM: 200 }], [3, 6]), movements)).toBe(true);
  expect(validWorkout(amrap([{ movement: 'thruster' }, { movement: 'plate_run', distanceM: 200 }]), movements)).toBe(false);
});