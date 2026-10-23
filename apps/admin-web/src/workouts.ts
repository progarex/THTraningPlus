import validate from './generated/workout-validator.js';
import library from '../../../assets/opentraining_workout_library.json';
import type { Workout } from './api';

function isWorkout(value: unknown): value is Workout { return validate(value); }
export function parseWorkout(text: string): Workout {
  const value: unknown = JSON.parse(text);
  if (!isWorkout(value)) throw new Error('Invalid workout schema');
  return value;
}
export const workouts: Workout[] = library.workouts.map(item => parseWorkout(JSON.stringify(item)));

export function addDays(date: string, days: number): string {
  const value = new Date(`${date}T12:00:00Z`);
  if (!Number.isFinite(value.getTime())) throw new Error('Invalid date');
  value.setUTCDate(value.getUTCDate() + days);
  return value.toISOString().slice(0, 10);
}
export function clubToday(timeZone: string, now = new Date()): string {
  const parts = new Intl.DateTimeFormat('en', { timeZone, year: 'numeric', month: '2-digit', day: '2-digit' }).formatToParts(now);
  const part = (name: Intl.DateTimeFormatPartTypes) => parts.find(item => item.type === name)?.value;
  return `${part('year')}-${part('month')}-${part('day')}`;
}
