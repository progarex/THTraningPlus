import { z } from 'zod';

export const roleSchema = z.enum(['ADMIN', 'CLUB_OWNER', 'MEMBER']);
export const idSchema = z.uuid();
export const versionSchema = z.string();
export const normalizeUsername = (value: string) => value.normalize('NFKC').trim().toLowerCase();
export const usernameSchema = z.string().max(100).transform(normalizeUsername).pipe(z.string().regex(/^[a-z0-9._-]{3,30}$/));
export const handleSchema = z.string().max(100).transform(normalizeUsername).pipe(z.string().regex(/^[a-z0-9._-]{3,20}$/));
export const passwordSchema = z.string().min(10).max(128);
export const dateSchema = z.string().regex(/^\d{4}-\d{2}-\d{2}$/).refine(value => {
  const date = new Date(`${value}T00:00:00Z`);
  return Number.isFinite(date.getTime()) && date.toISOString().slice(0, 10) === value;
});
export const timeZoneSchema = z.string().max(100).refine(value => {
  if (value !== 'UTC' && !value.includes('/')) return false;
  try { new Intl.DateTimeFormat('en', { timeZone: value }); return true; } catch { return false; }
});
export const userSchema = z.strictObject({
  id: idSchema, username: z.string(), displayName: z.string(), role: roleSchema,
  mustChangePassword: z.boolean(), favouriteClubId: idSchema.nullable(), enabled: z.boolean(), version: versionSchema,
});
export const clubSchema = z.strictObject({
  id: idSchema, name: z.string(), city: z.string(), timeZone: z.string(), description: z.string(),
  isListed: z.boolean(), archived: z.boolean(), version: versionSchema, hasLogo: z.boolean(),
});
export const membershipSchema = z.strictObject({
  id: idSchema, clubId: idSchema, userId: idSchema, username: z.string(),
  status: z.enum(['PENDING', 'APPROVED', 'REJECTED', 'LEFT', 'REMOVED']),
  message: z.string().nullable(), createdAt: z.string(), decidedAt: z.string().nullable(),
  retryAt: z.string().nullable(), version: versionSchema,
  displayName: z.string().optional(), accountUsername: z.string().optional(),
});
const pair = z.strictObject({ male: z.number().positive(), female: z.number().positive() });
const positiveInt = z.number().int().positive();
const seconds = positiveInt.max(359999).nullable().optional();
export const workoutItemSchema = z.strictObject({
  movement: z.string().min(1).max(100), reps: positiveInt.max(100000).nullable().optional(),
  distanceM: z.number().positive().nullable().optional(), calories: positiveInt.nullable().optional(),
  durationSec: seconds, rxLoadKg: pair.nullable().optional(), rxBoxCm: pair.nullable().optional(),
  relativeLoad: z.strictObject({ of: z.string().min(1).max(100), factor: z.number().positive() }).nullable().optional(),
  note: z.string().max(2000).nullable().optional(),
});
export const workoutBlockSchema = z.strictObject({
  format: z.enum(['FOR_TIME', 'AMRAP', 'EMOM', 'INTERVALS', 'TABATA', 'STRENGTH', 'MAX_REPS', 'DEATH_BY', 'ENDURANCE']),
  scoreType: z.enum(['TIME', 'TIME_OR_REPS', 'ROUNDS_REPS', 'ROUNDS', 'REPS', 'LOAD', 'LOAD_SETS', 'DISTANCE', 'DISTANCE_TIME', 'CALORIES', 'EACH_ROUND_REPS', 'EACH_ROUND_TIME', 'COMPLETION']),
  items: z.array(workoutItemSchema).min(1).max(100), rounds: positiveInt.max(1000).nullable().optional(),
  repScheme: z.array(positiveInt.max(100000)).min(1).max(1000).nullable().optional(), timeCapSec: seconds, durationSec: seconds, intervalSec: seconds,
  restBetweenRoundsSec: z.number().int().min(0).max(359999).nullable().optional(),
  splitsOptional: z.boolean().optional(), autoFillFromGps: z.boolean().optional(),
  label: z.string().max(100).nullable().optional(), note: z.string().max(2000).nullable().optional(),
});
export const workoutSchema = z.strictObject({
  id: z.string().min(1).max(128), name: z.string().min(1).max(100), category: z.string().min(1).max(50),
  benchmarkKey: z.string().max(100).nullable().optional(), blocks: z.array(workoutBlockSchema).min(1).max(50),
  tags: z.array(z.string().max(100)).max(50), description: z.string().max(10000).nullable().optional(),
  optionalVestKg: pair.nullable().optional(), gpsTracking: z.boolean().optional(),
});
export const wodSchema = z.strictObject({
  id: idSchema, clubId: idSchema, date: dateSchema, title: z.string(), track: z.string(),
  sortOrder: z.number().int(), workout: workoutSchema, notes: z.string(),
  status: z.enum(['DRAFT', 'SCHEDULED', 'PUBLISHED']), publishAt: z.string().nullable(), version: versionSchema,
});
export const clubWriteSchema = z.strictObject({
  name: z.string().trim().min(1).max(120), city: z.string().trim().max(100), timeZone: timeZoneSchema,
  description: z.string().max(4000).optional(), isListed: z.boolean(),
});
export const clubPatchSchema = clubWriteSchema.partial().extend({ archived: z.boolean().optional() }).refine(value => Object.keys(value).length > 0);
export const wodWriteSchema = z.strictObject({
  date: dateSchema, title: z.string().trim().min(1).max(120), track: z.string().max(60), sortOrder: z.number().int().min(0).max(10000),
  workout: workoutSchema, notes: z.string().max(4000).optional(), status: z.enum(['DRAFT', 'SCHEDULED', 'PUBLISHED']),
  publishAt: z.iso.datetime({ offset: true }).nullable().optional(),
}).refine(value => value.status !== 'SCHEDULED' || Boolean(value.publishAt));
export const wodDuplicateSchema = z.strictObject({ date: dateSchema });
export const wodCopyWeekSchema = z.strictObject({
  sourceFrom: dateSchema, targetFrom: dateSchema,
  sourceVersions: z.array(z.strictObject({ id: idSchema, version: versionSchema })).max(100)
    .refine(values => new Set(values.map(value => value.id.toLowerCase())).size === values.length),
});
export const clientSchema = z.enum(['web', 'android']).optional();
export const loginSchema = z.strictObject({ username: usernameSchema, password: z.string().min(1).max(128), client: clientSchema });
export const registerSchema = z.strictObject({ username: usernameSchema, password: passwordSchema, displayName: z.string().trim().min(1).max(100), client: clientSchema });
export const refreshSchema = z.strictObject({ refreshToken: z.string().regex(/^[A-Za-z0-9_-]{43}$/).optional(), client: clientSchema });
export const changePasswordSchema = z.strictObject({ currentPassword: z.string().min(1).max(128), newPassword: passwordSchema, client: clientSchema });
export const authResultSchema = z.strictObject({ accessToken: z.string(), expiresIn: z.literal(900), user: userSchema, refreshToken: z.string().optional() });
export const listSchema = <T extends z.ZodType>(schema: T) => z.strictObject({ items: z.array(schema), nextCursor: z.string().nullable() });
export const meSchema = userSchema.extend({ memberships: z.array(membershipSchema), ownedClubs: z.array(clubSchema) });
export const webAuthResultSchema = z.strictObject({ user: userSchema, csrfToken: z.string() });
export const webMeSchema = meSchema.extend({ csrfToken: z.string() });
export const appKeySchema = z.strictObject({
  id: idSchema, label: z.string(), status: z.enum(['ACTIVE', 'REVOKED']), createdAt: z.string(),
  revokedAt: z.string().nullable(), lastUsedAt: z.string().nullable(),
});
export const appKeyWriteSchema = z.strictObject({ label: z.string().trim().min(1).max(100) });
export const appKeyRegistrationSchema = appKeyWriteSchema.extend({
  key: z.string().regex(/^[A-Za-z0-9_-]{43}$/),
});
export const statusSettingsSchema = z.strictObject({
  minAppVersion: z.string().regex(/^\d{1,9}(?:\.\d{1,9}){0,2}$/), features: z.strictObject({ clubs: z.boolean() }),
});
export const problemSchema = z.strictObject({ type: z.string(), title: z.string(), status: z.number(), code: z.string(), traceId: z.string(), retryable: z.boolean().optional() });
export const statusSchema = z.strictObject({ status: z.literal('ok'), version: z.string(), minAppVersion: z.string(), features: z.strictObject({ clubs: z.boolean() }), serverTime: z.string() });
export const todaySchema = z.strictObject({ club: clubSchema.nullable(), date: z.string().nullable(), items: z.array(wodSchema) });
export const availabilitySchema = z.strictObject({ available: z.boolean(), normalizedUsername: z.string(), reason: z.string().nullable() });
export const ownerCredentialsSchema = z.strictObject({ user: userSchema, temporaryPassword: z.string() });
export const idParamsSchema = z.strictObject({ id: idSchema });
export const memberParamsSchema = z.strictObject({ id: idSchema, userId: idSchema });
export const directoryQuerySchema = z.strictObject({
  query: z.string().max(100).transform(value => value.trim() || undefined).optional(),
  cursor: idSchema.optional(), limit: z.coerce.number().int().min(1).max(100).default(50),
});
export const dateQuerySchema = z.strictObject({ from: dateSchema, to: dateSchema, cursor: idSchema.optional(), limit: z.coerce.number().int().min(1).max(100).default(50) }).refine(value => {
  const days = (Date.parse(value.to) - Date.parse(value.from)) / 86400000;
  return days >= 0 && days <= 93;
});
export type Role = z.infer<typeof roleSchema>;
export type User = z.infer<typeof userSchema>;
export type Club = z.infer<typeof clubSchema>;
export type Membership = z.infer<typeof membershipSchema>;
export type Wod = z.infer<typeof wodSchema>;
export type Workout = z.infer<typeof workoutSchema>;
export type WorkoutBlock = z.infer<typeof workoutBlockSchema>;
export type WorkoutItem = z.infer<typeof workoutItemSchema>;
export type AuthResult = z.infer<typeof authResultSchema>;
export type Me = z.infer<typeof meSchema>;
export type Problem = z.infer<typeof problemSchema>;
export type ClubWrite = z.infer<typeof clubWriteSchema>;
export type WodWrite = z.infer<typeof wodWriteSchema>;
export type Status = z.infer<typeof statusSchema>;
export type List<T> = { items: T[]; nextCursor: string | null };
export type WebAuthResult = z.infer<typeof webAuthResultSchema>;
export type WebMe = z.infer<typeof webMeSchema>;
export type AppKey = z.infer<typeof appKeySchema>;
export type StatusSettings = z.infer<typeof statusSettingsSchema>;
export type WodCopyWeek = z.infer<typeof wodCopyWeekSchema>;
