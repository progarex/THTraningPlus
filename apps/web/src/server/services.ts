import { randomUUID } from 'node:crypto';
import sharp from 'sharp';
import type { Actor } from './auth.js';
import { Authentication, temporaryPassword, userDto, passwordOptions } from './auth.js';
import argon2 from 'argon2';
import type { Row, Unit } from './database.js';
import { dateSchema, type Club, type Membership, type Wod, type WodWrite, type WodCopyWeek } from '../shared/schemas.js';
import { ApiError, fail } from './errors.js';
import { clubToday, validateWorkout } from './workouts.js';

const iso = (value: unknown): string => value instanceof Date ? value.toISOString() : String(value);
const nullableIso = (value: unknown): string | null => value == null ? null : iso(value);
export const rowVersion = (row: Row): string => Buffer.from(row.version).toString('base64');
export function precondition(row: Row, match?: string): void {
  if (!match) fail(428, 'PRECONDITION_REQUIRED');
  if (match !== `"${rowVersion(row)}"`) fail(412, 'VERSION_MISMATCH');
}
export const clubDto = (row: Row): Club => ({
  id: row.id, name: row.name, city: row.city, timeZone: row.timeZone, description: row.description,
  isListed: Boolean(row.isListed), archived: Boolean(row.archived), hasLogo: Boolean(row.logo ?? row.hasLogo), version: rowVersion(row),
});
export const membershipDto = (row: Row): Membership => ({
  id: row.id, clubId: row.clubId, userId: row.userId, username: row.username, status: row.status,
  message: row.message ?? null, createdAt: iso(row.createdAt), decidedAt: nullableIso(row.decidedAt),
  retryAt: nullableIso(row.retryAt), version: rowVersion(row),
  ...(row.displayName !== undefined ? { displayName: row.displayName, accountUsername: row.accountUsername } : {}),
});
export const wodDto = (row: Row): Wod => ({
  id: row.id, clubId: row.clubId, date: iso(row.date).slice(0, 10), title: row.title, track: row.track,
  sortOrder: row.sortOrder, workout: JSON.parse(row.workout), notes: row.notes,
  status: row.effectiveStatus ?? row.status, publishAt: nullableIso(row.publishAt), version: rowVersion(row),
});
export const clubColumns = 'id,name,city,timeZone,description,isListed,archived,version,CAST(CASE WHEN logo IS NULL THEN 0 ELSE 1 END AS bit) AS hasLogo';
const list = <T>(rows: Row[], limit: number, map: (row: Row) => T) =>
  ({ items: rows.slice(0, limit).map(map), nextCursor: rows.length > limit ? rows[limit - 1]!.id : null });
const shiftDate = (date: string, days: number): string => {
  const shifted = new Date(Date.parse(`${date}T00:00:00Z`) + days * 86400000).toISOString().slice(0, 10);
  if (!dateSchema.safeParse(shifted).success) fail(400, 'VALIDATION_FAILED');
  return shifted;
};

export async function validateLogo(base64: string): Promise<Buffer> {
  if (!/^[A-Za-z0-9+/]+={0,2}$/.test(base64)) fail(400, 'INVALID_LOGO');
  const bytes = Buffer.from(base64, 'base64');
  if (bytes.length > 102400 || bytes.length < 12 || bytes.toString('base64') !== base64 ||
    bytes.toString('ascii', 0, 4) !== 'RIFF' || bytes.toString('ascii', 8, 12) !== 'WEBP') fail(400, 'INVALID_LOGO');
  try {
    const image = sharp(bytes, { limitInputPixels: 1048576, animated: false, failOn: 'warning' });
    const info = await image.metadata();
    if (info.format !== 'webp' || !info.width || !info.height || info.width > 1024 || info.height > 1024 ||
      info.width * info.height > 1048576 || (info.pages ?? 1) !== 1) fail(400, 'INVALID_LOGO');
    await image.raw().toBuffer();
    return bytes;
  } catch { fail(400, 'INVALID_LOGO'); }
}
export class Services {
  constructor(readonly auth: Authentication) {}
  admin(actor: Actor): void { if (actor.user.role !== 'ADMIN') fail(403, 'FORBIDDEN'); }
  async club(unit: Unit, id: string): Promise<Row> {
    const [club] = await unit.query('SELECT * FROM dbo.Clubs WITH(UPDLOCK,HOLDLOCK) WHERE id=@id', { id });
    if (!club) fail(404, 'NOT_FOUND');
    return club;
  }
  async manages(unit: Unit, actor: Actor, clubId: string): Promise<boolean> {
    if (actor.user.role === 'ADMIN') return true;
    return actor.user.role === 'CLUB_OWNER' && (await unit.query(
      'SELECT userId FROM dbo.ClubOwners WITH(HOLDLOCK) WHERE clubId=@clubId AND userId=@uid',
      { clubId, uid: actor.user.id })).length > 0;
  }
  async owner(unit: Unit, actor: Actor, clubId: string): Promise<Row> {
    const club = await this.club(unit, clubId);
    if (!await this.manages(unit, actor, clubId)) fail(403, 'FORBIDDEN');
    return club;
  }
  async accessible(unit: Unit, actor: Actor, clubId: string, feed = false): Promise<Row> {
    const club = await this.club(unit, clubId);
    const manager = await this.manages(unit, actor, clubId);
    const [membership] = await unit.query(`SELECT id FROM dbo.Memberships
      WHERE clubId=@clubId AND userId=@uid AND status='APPROVED'`, { clubId, uid: actor.user.id });
    if (!manager && (club.archived || (!membership && (feed || !club.isListed)))) fail(404, 'NOT_FOUND');
    return club;
  }
  async me(unit: Unit, actor: Actor) {
    const memberships = await unit.query(`SELECT * FROM dbo.Memberships WHERE userId=@uid AND status IN ('PENDING','APPROVED') ORDER BY createdAt`, { uid: actor.user.id });
    const ownedClubs = await unit.query(`SELECT ${clubColumns} FROM dbo.Clubs WHERE id IN
      (SELECT clubId FROM dbo.ClubOwners WHERE userId=@uid) ORDER BY name`, { uid: actor.user.id });
    const [user] = await unit.query('SELECT * FROM dbo.Users WHERE id=@id', { id: actor.user.id });
    return { ...userDto(user!), memberships: memberships.map(membershipDto), ownedClubs: ownedClubs.map(clubDto) };
  }
  async ownedClubs(unit: Unit, actor: Actor) {
    if (!['ADMIN', 'CLUB_OWNER'].includes(actor.user.role)) fail(403, 'FORBIDDEN');
    const rows = await unit.query(`SELECT ${clubColumns} FROM dbo.Clubs WHERE @admin=1 OR id IN
      (SELECT clubId FROM dbo.ClubOwners WHERE userId=@uid) ORDER BY name,id`,
    { admin: actor.user.role === 'ADMIN', uid: actor.user.id });
    return { items: rows.map(clubDto), nextCursor: null };
  }
  async favourite(unit: Unit, actor: Actor, clubId: string | null, match?: string) {
    precondition(actor.user, match);
    if (clubId && !(await unit.query(`SELECT id FROM dbo.Memberships WHERE clubId=@clubId AND userId=@uid AND status='APPROVED'`,
      { clubId, uid: actor.user.id })).length) fail(403, 'FORBIDDEN');
    await unit.query('UPDATE dbo.Users SET favouriteClubId=@clubId WHERE id=@uid', { clubId, uid: actor.user.id });
    return this.me(unit, actor);
  }
  async directory(unit: Unit, actor: Actor, query: { query?: string | undefined; cursor?: string | undefined; limit: number }, admin = false) {
    if (admin) this.admin(actor);
    const rows = await unit.query(`SELECT TOP(@take) ${clubColumns} FROM dbo.Clubs
      WHERE (@admin=1 OR (isListed=1 AND archived=0))
      AND (@cursor IS NULL OR id>CONVERT(uniqueidentifier,@cursor))
      AND (@query IS NULL OR CHARINDEX(@query,name)>0 OR CHARINDEX(@query,city)>0) ORDER BY id`,
    { admin, cursor: query.cursor, query: query.query, take: query.limit + 1 });
    return list(rows, query.limit, clubDto);
  }
  async availability(unit: Unit, actor: Actor, clubId: string, username: string) {
    await this.accessible(unit, actor, clubId);
    const rows = await unit.query(`SELECT id FROM dbo.Memberships WHERE clubId=@clubId AND username=@username AND status IN ('PENDING','APPROVED')`, { clubId, username });
    return { available: rows.length === 0, normalizedUsername: username, reason: rows.length ? 'USERNAME_TAKEN' : null };
  }
  async request(unit: Unit, actor: Actor, clubId: string, body: { username: string; message?: string }) {
    const club = await this.accessible(unit, actor, clubId);
    if (club.archived) fail(409, 'CLUB_ARCHIVED');
    const [counts] = await unit.query(`SELECT COUNT(*) AS count FROM dbo.Memberships WITH(UPDLOCK,HOLDLOCK)
      WHERE userId=@uid AND createdAt>DATEADD(day,-1,SYSUTCDATETIME())`, { uid: actor.user.id });
    if (counts!.count >= 10) fail(429, 'RATE_LIMITED');
    if ((await unit.query(`SELECT id FROM dbo.Memberships WHERE userId=@uid AND clubId=@clubId AND retryAt>SYSUTCDATETIME()`,
      { uid: actor.user.id, clubId })).length) fail(409, 'COOLDOWN_ACTIVE');
    if ((await unit.query(`SELECT id FROM dbo.Memberships WITH(UPDLOCK,HOLDLOCK) WHERE clubId=@clubId
      AND (username=@username OR userId=@uid) AND status IN ('PENDING','APPROVED')`, { clubId, username: body.username, uid: actor.user.id })).length)
      fail(409, 'HANDLE_TAKEN');
    const id = randomUUID();
    await unit.query(`INSERT dbo.Memberships(id,clubId,userId,username,status,message)
      VALUES(@id,@clubId,@uid,@username,'PENDING',@message)`, { id, clubId, uid: actor.user.id, username: body.username, message: body.message });
    const [membership] = await unit.query('SELECT * FROM dbo.Memberships WHERE id=@id', { id });
    return membershipDto(membership!);
  }
  async leave(unit: Unit, actor: Actor, clubId: string, match?: string): Promise<void> {
    const [membership] = await unit.query(`SELECT * FROM dbo.Memberships WITH(UPDLOCK,HOLDLOCK)
      WHERE clubId=@clubId AND userId=@uid AND status IN ('PENDING','APPROVED')`, { clubId, uid: actor.user.id });
    if (!membership) fail(404, 'NOT_FOUND');
    precondition(membership, match);
    await unit.query(`UPDATE dbo.Memberships SET status='LEFT',message=NULL,decidedAt=SYSUTCDATETIME() WHERE id=@id`, { id: membership.id });
  }
  async members(unit: Unit, actor: Actor, clubId: string, query: { query?: string | undefined; cursor?: string | undefined; limit: number }, pending: boolean) {
    await this.owner(unit, actor, clubId);
    const rows = await unit.query(`SELECT TOP(@take) m.*,u.displayName,u.username AS accountUsername FROM dbo.Memberships m
      JOIN dbo.Users u ON u.id=m.userId WHERE m.clubId=@clubId AND m.status=@status
      AND (@cursor IS NULL OR m.id>CONVERT(uniqueidentifier,@cursor))
      AND (@query IS NULL OR CHARINDEX(@query,m.username)>0 OR CHARINDEX(@query,u.displayName)>0) ORDER BY m.id`,
    { clubId, status: pending ? 'PENDING' : 'APPROVED', query: query.query, cursor: query.cursor, take: query.limit + 1 });
    return list(rows, query.limit, membershipDto);
  }
  async decide(unit: Unit, actor: Actor, id: string, approve: boolean, match?: string) {
    const [membership] = await unit.query('SELECT * FROM dbo.Memberships WITH(UPDLOCK,HOLDLOCK) WHERE id=@id', { id });
    if (!membership) fail(404, 'NOT_FOUND');
    const club = await this.owner(unit, actor, membership.clubId);
    if (club.archived) fail(409, 'CLUB_ARCHIVED');
    precondition(membership, match);
    if (membership.status !== 'PENDING') fail(409, 'INVALID_TRANSITION');
    const [user] = await unit.query('SELECT * FROM dbo.Users WITH(UPDLOCK,HOLDLOCK) WHERE id=@uid', { uid: membership.userId });
    if (!user?.enabled || user.deletedAt) fail(409, 'INVALID_TRANSITION');
    await unit.query(`UPDATE dbo.Memberships SET status=@status,decidedAt=SYSUTCDATETIME(),
      retryAt=CASE WHEN @approved=0 THEN DATEADD(day,7,SYSUTCDATETIME()) ELSE NULL END WHERE id=@id`,
    { id, status: approve ? 'APPROVED' : 'REJECTED', approved: approve });
    if (approve) await unit.query(`UPDATE dbo.Users SET
      favouriteClubId=CASE WHEN hasApprovedMembership=0 THEN @clubId ELSE favouriteClubId END,hasApprovedMembership=1 WHERE id=@uid`,
    { uid: membership.userId, clubId: membership.clubId });
    const [updated] = await unit.query('SELECT * FROM dbo.Memberships WHERE id=@id', { id });
    return membershipDto(updated!);
  }
  async remove(unit: Unit, actor: Actor, clubId: string, userId: string, match?: string): Promise<void> {
    await this.owner(unit, actor, clubId);
    const [membership] = await unit.query(`SELECT * FROM dbo.Memberships WITH(UPDLOCK,HOLDLOCK)
      WHERE userId=@userId AND clubId=@clubId AND status='APPROVED'`, { userId, clubId });
    if (!membership) fail(404, 'NOT_FOUND');
    precondition(membership, match);
    await unit.query(`UPDATE dbo.Memberships SET status='REMOVED',message=NULL,decidedAt=SYSUTCDATETIME() WHERE id=@id`, { id: membership.id });
  }
  async resetMember(unit: Unit, actor: Actor, clubId: string, userId: string, match?: string) {
    await this.owner(unit, actor, clubId);
    const [membership] = await unit.query(`SELECT * FROM dbo.Memberships WITH(UPDLOCK,HOLDLOCK)
      WHERE userId=@userId AND clubId=@clubId AND status='APPROVED'`, { userId, clubId });
    if (!membership) fail(404, 'NOT_FOUND');
    precondition(membership, match);
    const [user] = await unit.query('SELECT * FROM dbo.Users WITH(UPDLOCK,HOLDLOCK) WHERE id=@id', { id: userId });
    if (!user?.enabled || user.role !== 'MEMBER' || user.deletedAt) fail(403, 'FORBIDDEN');
    const password = temporaryPassword();
    await this.auth.reset(unit, userId, password);
    return { temporaryPassword: password };
  }
  async wods(unit: Unit, actor: Actor, clubId: string, query: { from: string; to: string; cursor?: string | undefined; limit: number }, owner = false) {
    if (owner) await this.owner(unit, actor, clubId); else await this.accessible(unit, actor, clubId, true);
    const privileged = owner || await this.manages(unit, actor, clubId);
    const rows = await unit.query(`SELECT TOP(@take) *,CASE WHEN status='SCHEDULED' AND publishAt<=SYSUTCDATETIME()
      THEN 'PUBLISHED' ELSE status END AS effectiveStatus FROM dbo.Wods
      WHERE clubId=@clubId AND date BETWEEN @from AND @to
      AND (@privileged=1 OR status='PUBLISHED' OR (status='SCHEDULED' AND publishAt<=SYSUTCDATETIME()))
      AND (@cursor IS NULL OR
        EXISTS(SELECT 1 FROM dbo.Wods c WHERE c.id=CONVERT(uniqueidentifier,@cursor) AND c.clubId=@clubId
          AND (dbo.Wods.date>c.date OR (dbo.Wods.date=c.date AND dbo.Wods.sortOrder>c.sortOrder)
          OR (dbo.Wods.date=c.date AND dbo.Wods.sortOrder=c.sortOrder AND dbo.Wods.id>c.id))))
      ORDER BY date,sortOrder,id`, { clubId, from: query.from, to: query.to, privileged, cursor: query.cursor, take: query.limit + 1 });
    return list(rows, query.limit, wodDto);
  }
  async today(unit: Unit, actor: Actor) {
    if (!actor.user.favouriteClubId) return { club: null, date: null, items: [] };
    const club = await this.accessible(unit, actor, actor.user.favouriteClubId, true);
    const [clock] = await unit.query('SELECT SYSUTCDATETIME() AS now');
    const date = clubToday(club.timeZone, new Date(clock!.now));
    const result = await this.wods(unit, actor, club.id, { from: date, to: date, limit: 100 });
    return { club: clubDto(club), date, items: result.items };
  }
  async writeWod(unit: Unit, actor: Actor, clubId: string | undefined, id: string | undefined, body: WodWrite, match?: string) {
    let existing: Row | undefined;
    if (id) {
      [existing] = await unit.query('SELECT * FROM dbo.Wods WITH(UPDLOCK,HOLDLOCK) WHERE id=@id', { id });
      if (!existing) fail(404, 'NOT_FOUND');
      clubId = existing.clubId;
    }
    const club = await this.owner(unit, actor, clubId!);
    if (club.archived) fail(409, 'CLUB_ARCHIVED');
    if (existing) precondition(existing, match);
    validateWorkout(body.workout);
    id ??= randomUUID();
    const values = { id, clubId, date: body.date, title: body.title, track: body.track, sortOrder: body.sortOrder,
      workout: JSON.stringify(body.workout), notes: body.notes ?? '', status: body.status,
      publishAt: body.status === 'SCHEDULED' ? new Date(body.publishAt!) : null };
    if (existing) await unit.query(`UPDATE dbo.Wods SET date=@date,title=@title,track=@track,sortOrder=@sortOrder,
      workout=@workout,notes=@notes,status=@status,publishAt=@publishAt WHERE id=@id`, values);
    else await unit.query(`INSERT dbo.Wods(id,clubId,date,title,track,sortOrder,workout,notes,status,publishAt)
      VALUES(@id,@clubId,@date,@title,@track,@sortOrder,@workout,@notes,@status,@publishAt)`, values);
    const [row] = await unit.query('SELECT * FROM dbo.Wods WHERE id=@id', { id });
    return wodDto(row!);
  }
  async mutateWod(unit: Unit, actor: Actor, id: string, publish: boolean, publishAt?: string | null, match?: string) {
    const [wod] = await unit.query('SELECT * FROM dbo.Wods WITH(UPDLOCK,HOLDLOCK) WHERE id=@id', { id });
    if (!wod) fail(404, 'NOT_FOUND');
    const club = await this.owner(unit, actor, wod.clubId);
    if (club.archived) fail(409, 'CLUB_ARCHIVED');
    precondition(wod, match);
    if (!publish) { await unit.query('DELETE dbo.Wods WHERE id=@id', { id }); return; }
    await unit.query(`UPDATE dbo.Wods SET status=CASE WHEN @at IS NULL OR @at<=SYSUTCDATETIME() THEN 'PUBLISHED' ELSE 'SCHEDULED' END,
      publishAt=@at WHERE id=@id`, { id, at: publishAt ? new Date(publishAt) : null });
    const [row] = await unit.query('SELECT * FROM dbo.Wods WHERE id=@id', { id });
    return wodDto(row!);
  }
  private async copyWod(unit: Unit, source: Row, date: string): Promise<Wod> {
    const id = randomUUID();
    await unit.query(`INSERT dbo.Wods(id,clubId,date,title,track,sortOrder,workout,notes,status,publishAt)
      VALUES(@id,@clubId,@date,@title,@track,@sortOrder,@workout,@notes,'DRAFT',NULL)`,
    { id, clubId: source.clubId, date, title: source.title, track: source.track, sortOrder: source.sortOrder,
      workout: source.workout, notes: source.notes });
    const [copy] = await unit.query('SELECT * FROM dbo.Wods WHERE id=@id', { id });
    if (!copy) fail(503, 'DEPENDENCY_UNAVAILABLE');
    return wodDto(copy);
  }
  async duplicateWod(unit: Unit, actor: Actor, id: string, date: string, match?: string): Promise<Wod> {
    const [source] = await unit.query('SELECT * FROM dbo.Wods WITH(UPDLOCK,HOLDLOCK) WHERE id=@id', { id });
    if (!source) fail(404, 'NOT_FOUND');
    const club = await this.owner(unit, actor, source.clubId);
    if (club.archived) fail(409, 'CLUB_ARCHIVED');
    precondition(source, match);
    return this.copyWod(unit, source, date);
  }
  async copyWeek(unit: Unit, actor: Actor, clubId: string, body: WodCopyWeek) {
    const club = await this.owner(unit, actor, clubId);
    if (club.archived) fail(409, 'CLUB_ARCHIVED');
    const to = shiftDate(body.sourceFrom, 6);
    shiftDate(body.targetFrom, 6);
    const rows = await unit.query(`SELECT TOP(101) * FROM dbo.Wods WITH(UPDLOCK,HOLDLOCK)
      WHERE clubId=@clubId AND date BETWEEN @from AND @to ORDER BY date,sortOrder,id`,
    { clubId, from: body.sourceFrom, to });
    if (rows.length > 100) fail(409, 'COPY_LIMIT_EXCEEDED');
    const versions = new Map(body.sourceVersions.map(item => [item.id.toLowerCase(), item.version]));
    if (versions.size !== rows.length || rows.some(row => versions.get(String(row.id).toLowerCase()) !== rowVersion(row)))
      fail(412, 'VERSION_MISMATCH');
    const items: Wod[] = [];
    for (const row of rows) {
      const offset = (Date.parse(`${iso(row.date).slice(0, 10)}T00:00:00Z`) - Date.parse(`${body.sourceFrom}T00:00:00Z`)) / 86400000;
      items.push(await this.copyWod(unit, row, shiftDate(body.targetFrom, offset)));
    }
    return { items, nextCursor: null };
  }
  async createClub(unit: Unit, actor: Actor, body: Row) {
    this.admin(actor);
    const id = randomUUID();
    await unit.query(`INSERT dbo.Clubs(id,name,city,timeZone,description,isListed) VALUES(@id,@name,@city,@timeZone,@description,@isListed)`,
      { id, name: body.name, city: body.city, timeZone: body.timeZone, description: body.description ?? '', isListed: body.isListed });
    return clubDto(await this.club(unit, id));
  }
  async patchClub(unit: Unit, actor: Actor, id: string, body: Row, admin: boolean, match?: string) {
    if (admin) this.admin(actor);
    const club = admin ? await this.club(unit, id) : await this.owner(unit, actor, id);
    precondition(club, match);
    const allowed = admin ? ['name', 'city', 'timeZone', 'description', 'isListed', 'archived'] : ['description'];
    const fields = allowed.filter(key => body[key] !== undefined);
    if (!fields.length) fail(400, 'VALIDATION_FAILED');
    await unit.query(`UPDATE dbo.Clubs SET ${fields.map(key => `${key}=@${key}`).join(',')} WHERE id=@id`,
      { id, ...Object.fromEntries(fields.map(key => [key, body[key]])) });
    return clubDto(await this.club(unit, id));
  }
  async logo(unit: Unit, actor: Actor, id: string, base64: string, match?: string) {
    const club = await this.owner(unit, actor, id);
    precondition(club, match);
    const logo = await validateLogo(base64);
    await unit.query('UPDATE dbo.Clubs SET logo=@logo WHERE id=@id', { id, logo });
    return clubDto(await this.club(unit, id));
  }
  async owners(unit: Unit, actor: Actor, query: { query?: string | undefined; cursor?: string | undefined; limit: number }) {
    this.admin(actor);
    const rows = await unit.query(`SELECT TOP(@take) * FROM dbo.Users WHERE role='CLUB_OWNER' AND deletedAt IS NULL
      AND (@cursor IS NULL OR id>CONVERT(uniqueidentifier,@cursor))
      AND (@query IS NULL OR CHARINDEX(@query,username)>0 OR CHARINDEX(@query,displayName)>0) ORDER BY id`,
    { take: query.limit + 1, cursor: query.cursor, query: query.query });
    return list(rows, query.limit, userDto);
  }
  async createOwner(unit: Unit, actor: Actor, body: { username: string; displayName: string }) {
    this.admin(actor);
    if ((await unit.query('SELECT id FROM dbo.Users WITH(UPDLOCK,HOLDLOCK) WHERE username=@name', { name: body.username })).length) fail(409, 'USERNAME_TAKEN');
    const password = temporaryPassword();
    const hash = await argon2.hash(password, passwordOptions);
    const id = randomUUID();
    await unit.query(`INSERT dbo.Users(id,username,displayName,role,passwordHash,mustChangePassword)
      VALUES(@id,@username,@displayName,'CLUB_OWNER',@hash,1)`, { id, ...body, hash });
    const [row] = await unit.query('SELECT * FROM dbo.Users WHERE id=@id', { id });
    return { user: userDto(row!), temporaryPassword: password };
  }
  async ownerAccount(unit: Unit, actor: Actor, id: string, enabled: boolean | undefined, match?: string) {
    this.admin(actor);
    const [user] = await unit.query(`SELECT * FROM dbo.Users WITH(UPDLOCK,HOLDLOCK) WHERE id=@id AND role='CLUB_OWNER' AND deletedAt IS NULL`, { id });
    if (!user) fail(404, 'NOT_FOUND');
    precondition(user, match);
    if (enabled === undefined) {
      const password = temporaryPassword();
      await this.auth.reset(unit, id, password);
      return { temporaryPassword: password };
    }
    await unit.query(`UPDATE dbo.Users SET enabled=@enabled,securityVersion=securityVersion+1 WHERE id=@id;
      UPDATE dbo.Sessions SET revokedAt=SYSUTCDATETIME() WHERE userId=@id;
      UPDATE dbo.WebSessions SET revokedAt=SYSUTCDATETIME() WHERE userId=@id`, { id, enabled });
    const [updated] = await unit.query('SELECT * FROM dbo.Users WHERE id=@id', { id });
    return userDto(updated!);
  }
  async assignOwners(unit: Unit, actor: Actor, id: string, ids: string[], match?: string) {
    this.admin(actor);
    const club = await this.club(unit, id);
    precondition(club, match);
    for (const uid of ids) if (!(await unit.query(`SELECT id FROM dbo.Users WITH(UPDLOCK,HOLDLOCK)
      WHERE id=@uid AND role='CLUB_OWNER' AND enabled=1 AND deletedAt IS NULL`, { uid })).length) fail(400, 'INVALID_OWNER');
    await unit.query('DELETE dbo.ClubOwners WHERE clubId=@id', { id });
    for (const uid of ids) await unit.query('INSERT dbo.ClubOwners(clubId,userId) VALUES(@id,@uid)', { id, uid });
    await unit.query('UPDATE dbo.Clubs SET name=name WHERE id=@id', { id });
    const owners = await unit.query('SELECT * FROM dbo.Users WHERE id IN (SELECT userId FROM dbo.ClubOwners WHERE clubId=@id) ORDER BY id', { id });
    return { items: owners.map(userDto), nextCursor: null };
  }
}
