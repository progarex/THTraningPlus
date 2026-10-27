import { test } from 'node:test';
import assert from 'node:assert/strict';
import { canonicalLibrary, validateWorkout } from '../../src/server/workouts.js';
import { workoutSchema } from '../../src/shared/schemas.js';

test('offline imports can score mixed-unit AMRAPs as completed rounds without inventing partial reps', () => {
  const workout = workoutSchema.parse({
    id: 'custom-mixed-amrap', name: 'Mixed AMRAP', category: 'CUSTOM', tags: ['custom'],
    blocks: [{
      format: 'AMRAP', scoreType: 'ROUNDS', durationSec: 720,
      items: [{ movement: 'burpee', reps: 10 }, { movement: 'run', distanceM: 200 }],
    }],
  });
  validateWorkout(workout);
});

test('descending and increasing schemes and repeated chipper occurrences pass both wire validators unchanged', () => {
  const movements = canonicalLibrary.movements.filter(item => item.measure === 'REPS').slice(0, 2);
  assert.equal(movements.length, 2);
  for (const repScheme of [[21, 15, 9], [3, 6, 9, 12], null]) {
    const items = [
      { movement: movements[0]!.key, reps: 21 },
      { movement: movements[1]!.key, reps: 15 },
      { movement: movements[0]!.key, reps: 9 },
      { movement: movements[0]!.key, reps: 3 },
    ];
    const workout = workoutSchema.parse({
      id: 'custom-scheme', name: 'Scheme', category: 'CUSTOM', tags: ['custom'],
      blocks: [{ format: 'FOR_TIME', scoreType: 'TIME', repScheme, items }],
    });
    validateWorkout(workout);
    assert.deepEqual(workout.blocks[0]!.items, items);
    assert.deepEqual(workout.blocks[0]!.repScheme, repScheme);
    for (const invalid of [[], [0], [-1], [1.5], [100001], Array(1001).fill(1)]) {
      const candidate = { ...workout, blocks: [{ ...workout.blocks[0]!, repScheme: invalid }] };
      assert.equal(workoutSchema.safeParse(candidate).success, false);
      assert.throws(() => validateWorkout(candidate));
    }
  }
});

test('rounds must be absent or equal the scheme length, and AMRAP ladders accept scheme rows without fixed reps', () => {
  const [first, second] = canonicalLibrary.movements.filter(item => item.measure === 'REPS');
  const workout = (block: Record<string, unknown>) => workoutSchema.parse({
    id: 'custom-ladder', name: 'Ladder', category: 'CUSTOM', tags: ['custom'], blocks: [block],
  });
  const items = [{ movement: first!.key }, { movement: second!.key }, { movement: first!.key }];
  for (const block of [
    { format: 'FOR_TIME', scoreType: 'TIME', repScheme: [21, 15, 9], rounds: 3, items },
    { format: 'FOR_TIME', scoreType: 'TIME', repScheme: [3, 6, 9, 12], items },
    { format: 'AMRAP', scoreType: 'ROUNDS_REPS', durationSec: 720, repScheme: [3, 6, 9, 12, 15, 18], items },
  ]) validateWorkout(workout(block));
  for (const block of [
    { format: 'FOR_TIME', scoreType: 'TIME', repScheme: [21, 15, 9], rounds: 2, items },
    { format: 'FOR_TIME', scoreType: 'TIME', repScheme: [21, 15, 9], rounds: 4, items },
    { format: 'AMRAP', scoreType: 'ROUNDS_REPS', durationSec: 720, repScheme: [3, 6, 9], rounds: 1, items },
  ]) assert.throws(() => validateWorkout(workout(block)));
});
test('rep-unit rows need reps for rounds+reps and load sets unless a scheme supplies them; distance rows such as canonical lagoon-motion do not', () => {
  const lagoon = canonicalLibrary.workouts.find(item => item.id === 'lagoon-motion');
  assert.ok(lagoon);
  validateWorkout(lagoon);
  const block = { format: 'AMRAP', scoreType: 'ROUNDS_REPS', durationSec: 600 };
  const workout = (extra: Record<string, unknown>, items: Record<string, unknown>[]) => workoutSchema.parse({
    id: 'custom-reps', name: 'Reps', category: 'CUSTOM', tags: ['custom'], blocks: [{ ...block, ...extra, items }],
  });
  validateWorkout(workout({}, [{ movement: 'thruster', reps: 10 }, { movement: 'plate_run', distanceM: 200 }]));
  validateWorkout(workout({ repScheme: [3, 6, 9] }, [{ movement: 'thruster' }, { movement: 'plate_run', distanceM: 200 }]));
  validateWorkout(workout({ format: 'DEATH_BY', durationSec: undefined }, [{ movement: 'thruster' }]));
  assert.throws(() => validateWorkout(workout({}, [{ movement: 'thruster' }, { movement: 'plate_run', distanceM: 200 }])));
  assert.throws(() => validateWorkout(workout({ format: 'STRENGTH', scoreType: 'LOAD_SETS', durationSec: undefined, rounds: 5 }, [{ movement: 'thruster' }])));
  validateWorkout(workout({ format: 'STRENGTH', scoreType: 'LOAD_SETS', durationSec: undefined, rounds: 5 }, [{ movement: 'thruster', reps: 5 }]));
});