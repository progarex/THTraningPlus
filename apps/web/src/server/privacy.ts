import type { Config } from './config.js';
import type { Row, Unit } from './database.js';
import type { Actor } from './auth.js';
import { userDto } from './auth.js';
import { precondition, membershipDto, clubDto } from './services.js';

export async function exportAccount(unit: Unit, actor: Actor) {
  const uid = actor.user.id;
  const [account] = await unit.query(`SELECT createdAt,lastLoginAt,hasApprovedMembership,failedAttempts,lockedUntil,deletedAt FROM dbo.Users WHERE id=@uid`, { uid });
  return {
    exportedAt: new Date().toISOString(), user: userDto(actor.user), account: account ?? {},
    memberships: (await unit.query('SELECT * FROM dbo.Memberships WHERE userId=@uid ORDER BY createdAt,id', { uid })).map(membershipDto),
    ownedClubs: (await unit.query('SELECT * FROM dbo.Clubs WHERE id IN (SELECT clubId FROM dbo.ClubOwners WHERE userId=@uid)', { uid })).map(clubDto),
    sessions: await unit.query('SELECT id,createdAt,expiresAt,revokedAt FROM dbo.Sessions WHERE userId=@uid', { uid }),
    webSessions: await unit.query('SELECT createdAt,lastSeenAt,expiresAt,revokedAt FROM dbo.WebSessions WHERE userId=@uid', { uid }),
    refreshTokens: await unit.query(`SELECT r.createdAt,r.expiresAt,r.usedAt FROM dbo.RefreshTokens r JOIN dbo.Sessions s ON s.id=r.sessionId WHERE s.userId=@uid`, { uid }),
    auditEvents: await unit.query('SELECT event,createdAt FROM dbo.AuthEvents WHERE userId=@uid ORDER BY createdAt,id', { uid }),
  };
}
export async function eraseAccount(unit: Unit, uid: string): Promise<void> {
  // Club programming is club-owned, not attributed to individual authors in this schema.
  await unit.query(`DELETE dbo.RefreshTokens WHERE sessionId IN (SELECT id FROM dbo.Sessions WHERE userId=@uid);
    DELETE dbo.Sessions WHERE userId=@uid;
    DELETE dbo.WebSessions WHERE userId=@uid;
    UPDATE dbo.Users SET favouriteClubId=NULL WHERE id=@uid;
    DELETE dbo.Memberships WHERE userId=@uid;
    DELETE dbo.ClubOwners WHERE userId=@uid;
    UPDATE dbo.AuthEvents SET userId=NULL WHERE userId=@uid;
    DELETE dbo.Users WHERE id=@uid`, { uid });
}
export async function deleteAccount(unit: Unit, actor: Actor, match?: string): Promise<void> {
  precondition(actor.user, match);
  await eraseAccount(unit, actor.user.id);
}
export async function purgeRetention(unit: Unit, config: Config): Promise<{ deletedAccounts: number }> {
  await unit.query(`DELETE dbo.RefreshTokens WHERE expiresAt<=SYSUTCDATETIME() OR sessionId IN
      (SELECT id FROM dbo.Sessions WHERE expiresAt<=SYSUTCDATETIME() OR revokedAt IS NOT NULL);
    DELETE dbo.Sessions WHERE expiresAt<=SYSUTCDATETIME() OR revokedAt IS NOT NULL;
    DELETE dbo.WebSessions WHERE expiresAt<=SYSUTCDATETIME() OR revokedAt IS NOT NULL;
    DELETE dbo.AuthEvents WHERE createdAt<DATEADD(day,-@auditDays,SYSUTCDATETIME())`, { auditDays: config.retention.auditDays });
  const stale = await unit.query<Row>(`SELECT id FROM dbo.Users WITH(UPDLOCK,HOLDLOCK) WHERE role='MEMBER' AND
    ((lastLoginAt IS NULL AND createdAt<DATEADD(day,-@neverDays,SYSUTCDATETIME())) OR
     lastLoginAt<DATEADD(day,-@staleDays,SYSUTCDATETIME()) OR deletedAt IS NOT NULL)`,
  { neverDays: config.retention.neverLoggedInDays, staleDays: config.retention.staleAccountDays });
  for (const user of stale) await eraseAccount(unit, user.id);
  return { deletedAccounts: stale.length };
}
