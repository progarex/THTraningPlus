import { describe, it, expect } from 'vitest';
import { addDays, clubToday, parseWorkout, workouts } from './workouts';
import { identityReady, validateConfig } from './config';

describe('canonical workout and dates', () => {
  it('accepts every bundled original prescription', () => {
    expect(workouts.length).toBeGreaterThan(0);
    for (const workout of workouts) expect(parseWorkout(JSON.stringify(workout))).toEqual(workout);
  });
  it('rejects unknown fields, missing blocks and malformed JSON', () => {
    expect(() => parseWorkout(JSON.stringify({ ...workouts[0], admin: true }))).toThrow();
    expect(() => parseWorkout(JSON.stringify({ ...workouts[0], blocks: [] }))).toThrow();
    expect(() => parseWorkout('{')).toThrow();
  });
  it('uses the club date instead of the computer date', () => {
    const now = new Date('2026-01-01T00:30:00Z');
    expect(clubToday('America/Santiago', now)).toBe('2025-12-31');
    expect(clubToday('Europe/Madrid', now)).toBe('2026-01-01');
  });
  it('adds calendar dates across DST and year boundaries in UTC', () => {
    expect(addDays('2026-03-28', 7)).toBe('2026-04-04');
    expect(addDays('2026-12-28', 7)).toBe('2027-01-04');
  });
});
describe('identity configuration gate', () => {
  const empty = { apiUrl: 'https://example.test/api/v1', clientId: '', authority: '', scope: '' };
  it('enables password access with the API URL and no external tenant', () => {
    expect(() => validateConfig(empty)).not.toThrow();
    expect(identityReady(empty)).toBe(true);
  });
  it('rejects partial identity configuration and insecure non-local API', () => {
    expect(() => validateConfig({ ...empty, clientId: 'partial' })).toThrow();
    expect(() => validateConfig({ ...empty, apiUrl: 'http://example.test' })).toThrow();
  });
});
