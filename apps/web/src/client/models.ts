import type { Workout, WorkoutBlock, Wod } from '../shared';
export type { User, Club, Membership, Wod, Workout, Role, AppKey, StatusSettings } from '../shared';
export type { WebAuthResult as AuthResult, WebMe as Self, List as Page, WorkoutItem as MovementItem, WorkoutBlock as Block } from '../shared';
export type Format = WorkoutBlock['format'];
export type Score = WorkoutBlock['scoreType'];
export interface Movement { key: string; nameEn: string; nameEs: string; measure: 'REPS' | 'DISTANCE' | 'CALORIES' | 'TIME'; category: string }
export interface Library { workouts: Workout[]; movements: Movement[] }
export type WodWrite = Omit<Wod, 'id' | 'clubId' | 'version'>;
export type ClubWrite = Pick<import('../shared').Club, 'name' | 'city' | 'timeZone' | 'description' | 'isListed'>;
