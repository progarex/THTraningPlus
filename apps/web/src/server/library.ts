import { createHash } from 'node:crypto';
import type { Unit } from './database.js';
import { canonicalLibrary, canonicalSource } from './workouts.js';
import { validateWorkout } from './workouts.js';
import { fail } from './errors.js';

export async function libraryMetadata(unit: Unit) {
  const [metadata] = await unit.query('SELECT version,workoutCount,movementCount,sourceHash,updatedAt FROM dbo.LibraryMetadata WHERE id=1');
  if (!metadata) fail(503, 'LIBRARY_NOT_IMPORTED');
  return { ...metadata, updatedAt: new Date(metadata.updatedAt).toISOString() };
}
export async function importLibrary(unit: Unit) {
  for (const workout of canonicalLibrary.workouts) validateWorkout(workout);
  const sourceHash = createHash('sha256').update(canonicalSource).digest('hex');
  for (const [table, column, items] of [
    ['LibraryWorkouts', 'workout', canonicalLibrary.workouts.map(workout => ({ id: workout.id, data: workout }))],
    ['LibraryMovements', 'movement', canonicalLibrary.movements.map(movement => ({ id: movement.key, data: movement }))],
  ] as const) {
    for (const item of items) await unit.query(`UPDATE dbo.${table} WITH(UPDLOCK,HOLDLOCK) SET ${column}=@json WHERE id=@id;
      IF @@ROWCOUNT=0 INSERT dbo.${table}(id,${column}) VALUES(@id,@json)`, { id: item.id, json: JSON.stringify(item.data) });
    await unit.query(`DELETE dbo.${table} WHERE id NOT IN (SELECT [value] FROM OPENJSON(@ids))`, { ids: JSON.stringify(items.map(item => item.id)) });
  }
  const version = String((canonicalLibrary as { version?: unknown }).version ?? sourceHash.slice(0, 12));
  await unit.query(`IF NOT EXISTS(SELECT id FROM dbo.LibraryMetadata WITH(UPDLOCK,HOLDLOCK) WHERE id=1)
    INSERT dbo.LibraryMetadata(id,version,workoutCount,movementCount,sourceHash) VALUES(1,@version,@workouts,@movements,@hash);
    ELSE UPDATE dbo.LibraryMetadata SET version=@version,workoutCount=@workouts,movementCount=@movements,sourceHash=@hash,updatedAt=SYSUTCDATETIME()
      WHERE id=1 AND sourceHash<>@hash`, { version, workouts: canonicalLibrary.workouts.length, movements: canonicalLibrary.movements.length, hash: sourceHash });
  return libraryMetadata(unit);
}
