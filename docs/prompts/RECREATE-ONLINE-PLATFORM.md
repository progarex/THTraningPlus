# Reconstruction prompt: optional OpenTraining+ online platform

## Mission, authority and non-negotiable boundaries

You are rebuilding the **retired, optional external online platform**, not replacing the native application or the public static website. Implement a working, tested reconstruction from this specification, using the retained canonical assets and, when available, the Git recovery baseline **`5d26a7e`** for exact source recovery. This document preserves the latest functional and technical direction inspected on **2026-10-28**. It is an implementation prompt, not proof that any server is currently running.

**Current owner decision:** native Android remains offline by default. Its existing online integration is **dormant, retained and reconnectable**, not removed. Everything under `apps\android` must remain byte-for-byte unchanged during repository cleanup: source, Gradle configuration, module documentation, version declarations, generated files and existing build outputs. Do not read or write that tree under the cleanup authorization. Do not build, test, sign, publish, release or deploy anything as part of cleanup. Future reconstruction and reconnection must be explicitly **opt-in**, with separate owner approval; preserving these instructions is not permission to reactivate networking or provision resources.

Keep the offline generator, original catalog, movement definitions, canonical workout schema, shared brand/font assets and licenses. Keep `docs\online-feature.md` as the short retained explanation/pointer because dormant native integration comments refer to it. Do not delete the native integration to make external cleanup easier.

During a future approved implementation:

1. Establish the reconstruction scope and local-only acceptance plan first.
2. Recreate one same-origin web/API package; do not resurrect every historical stack.
3. Implement and verify the SQL, transport, authorization, privacy and UI rules below.
4. Report unmet requirements and evidence levels honestly.
5. Seek separate approval for production data access, migration, cloud resources, deployment, Android reconnection or releases. Never silently perform them.

Use placeholders such as `<PUBLIC_HTTPS_ORIGIN>`, `<SQL_SERVER>`, `<SQL_DATABASE>`, `<JWT_KEY_ID>`, `<RANDOM_BASE64_SIGNING_KEY>`, `<RANDOM_BASE64_PEPPER>` and `<APP_BUILD_KEY>`. This prompt contains no usable credentials, signing identity, private user data, account list or production backup. Recovering a code baseline does not recover private server data or credentials.

## 1. Which architecture to reconstruct

### Latest implementation authority

Reconstruct the implementation previously under `apps\web`:

- **Node 24 LTS**, TypeScript, ESM, **React 19**, Vite, Fastify 5, Zod 4.
- One Node process serves the built React SPA, brand/fonts/catalog resources and REST API from **one origin** and **one deployable Linux ZIP**.
- Latest transport namespaces are **`/api/web/v1`** and **`/api/app/v1`**. There is **no usable `/api/v1` compatibility alias**.
- SQL Server/Azure SQL through `mssql`; no runtime JSON-file store, SQLite-on-host, demo database, successful fake responses or default accounts.
- React uses relative same-origin web URLs, not a configurable cross-origin API. No browser Android key, browser JWT or browser refresh-token store.
- Use Zod route schemas for validation, serializers and generated OpenAPI; use the retained JSON Schema plus domain validation for workout payloads.
- Native dependencies include **Argon2** and **sharp**. Assemble and smoke-test Linux-compatible binaries, not a Windows dependency tree copied into a Linux package.

The inspected package pinned Node `>=24 <25`; representative pins were Fastify `5.12.7`, React/React DOM `19.3.1`, TypeScript `5.9.3`, Vite `8.3.5`, Zod `4.6.7`, mssql `12.7.11`, jose `6.2.13`, argon2 `0.45.1`, sharp `0.35.5`, Ajv `8.20.0` and Vitest `5.0.5`. Recover lockfiles from Git for exact reproduction; do not assume future versions remain compatible or secure.

### Historical alternatives: reference only

Do not confuse these with the latest runtime:

| Retired scope | Historical purpose; what may be reused |
| --- | --- |
| `apps\admin`, `backend\migrations\001_initial.sql`, `infra\bootstrap.sh` | Flutter Web/Supabase/PostgreSQL community administration prototype. Supabase client configuration is not the latest platform's authentication contract. |
| `apps\mobile`, `packages\training_domain` | Separate Flutter offline journal/domain prototype: snapshots, results, records, backups and timers. It is not the native Android app and is not the replacement online server. `apps\mobile` depended on the Dart package; `apps\admin` also depended on it and on `supabase_flutter`. |
| `apps\admin-web`, `backend\azure`, `infra\azure` | React/Vite SPA on Static Web Apps plus .NET isolated Azure Functions and Azure SQL. Earlier External ID/Entra user auth was replaced by database username/password auth, with older opaque bearer sessions. Useful business-rule/history reference, not a second production service to recreate. |
| ADR 0017 and older rearchitecture documents | ASP.NET Core/Container Apps direction and discussion of DAB. Superseded, not permission to build DAB, a separate token issuer or Container Apps. |
| ADR 0018 | Single Node same-origin app, but its shared `/api/v1` browser-bearer transport is superseded by ADR 0019. |
| ADR 0019 + latest source/tests | Cookie/CSRF web sessions, app-key-gated native transport, database authority. Later source adds library import, privacy controls, moderation, WOD copying, startup key hydration and a username SQL fix. |

Old documents describe proposed country/slug fields, owner email invitations, full audit/change feeds, idempotency receipts, deletion jobs, suppression tables and `ARCHIVED` WOD status. **Those are not present in the latest SQL schema or routes below.** Do not claim them as implemented. Any addition is a new requirement requiring its own migration/contract.

## 2. Product boundaries and user journeys

### ADMIN

- Login-first administrative SPA; no public bootstrap endpoint.
- Bootstrap the first admin through a privileged, operator-run CLI, with no default password or “first registered user becomes admin.”
- Create/edit clubs: name, city, IANA time zone, description, listed/unlisted and archived state.
- Search/page clubs and club owners; create owner accounts using normalized platform usernames and display names.
- Return random temporary owner credentials only in the creation/reset response and transient UI. Require password replacement before business access.
- Enable/disable owners, reset passwords, assign a complete set of up to 20 distinct enabled owners to a club.
- Admin is a manager of all clubs and can use owner programming/membership flows.
- Manage Android app-key registrations/revocation/cache refresh and minimum app version/`features.clubs` settings.
- View library metadata, import the canonical library and bulk-approve selected draft WODs.
- Do not reintroduce broad global member-management, arbitrary SQL, telemetry/audit dashboards or email invitation screens just because old prototypes contained them.

### CLUB_OWNER

- Login, change temporary password, manage only currently assigned clubs.
- Club switcher; scoped programming, membership requests, approved members and profile/logo screens.
- Search/page pending requests and members; approve/reject requests, remove approved members.
- Reset a password **only for an enabled MEMBER with an approved membership in that owned club**, never an admin or another owner.
- Edit description, upload logo, compose/edit/delete/duplicate/publish/schedule WODs and copy a reviewed seven-day snapshot.
- Owner grants do not imply approved membership or a favourite club.

### MEMBER

- Native transport supports registration/login, directory, club details, per-club handle availability/request, membership history/leave, favourite selection and authorized published WOD consumption.
- Browser login may authenticate a member but shows **Android guidance**, password change/logout and account export/deletion, not a browser club-management application.
- Native imported club WODs become local workout snapshots; local training logs/results/PRs/GPS/health records/timers/media are **not uploaded to this platform**.
- A server account and the local personal journal are separate lifecycles. Losing service, deleting an account, switching online accounts or retiring the platform must not erase the local journal.

### Web experience

- EN/ES; light/dark preferences, self-hosted Archivo/Inter fonts and authorized OpenTraining+ SVG assets with OFL notices.
- Login, visible bounded startup state, forced-change form, role-scoped navigation, loading/empty/error states.
- Keyboard-accessible controls/dialogs, focus handling, destructive confirmations, desktop/tablet layouts, readable contrast and a skip link. Accessibility is a test obligation, not a blanket compliance claim.
- Programming: date ranges, ordered tracks/WODs, canonical-library search/paging, structured block/movement editor, manual quantity/load/score fields appropriate to selected format, explicit draft/published/scheduled state.
- Duplicate: choose destination date and confirm; do not write on opening/cancel.
- Copy week: freshly review the **complete** source week, reject paginated/incomplete snapshots, include every source ID/version, confirm before mutation; stale results require a fresh review, not blind retry.
- Logo UI accepts PNG/JPEG/WebP source up to 10 MiB, converts via canvas to WebP up to 512×512 and 100 KiB, decreasing quality as necessary; preview/object URLs are revoked when no longer used. Server limits remain independently authoritative.
- Account export downloads JSON. Account deletion requires typing `DELETE`; clear the web session after success.
- Auth client serializes login/password/logout requests and uses a session-generation guard so stale responses cannot revive a previous account or contaminate new-session state. No persistent bearer/cache crossover.

## 3. Persistence: implement this SQL model, not the old logical proposal

Use `dbo`, UUID `uniqueidentifier` IDs, UTC `datetime2` instants, local WOD `date`, explicit foreign keys and SQL `rowversion`. Encode rowversion bytes as opaque base64 strings in DTO `version`, not editable integers. Return strong quoted ETags.

The following is an equivalent compact reconstruction of the inspected **fresh baseline plus `002_username_hyphens.sql`**, not a safe migration to apply over an unknown existing database. It intentionally uses the repaired hyphen character class. The historical baseline had a character-class bug, corrected by migration 002. If recovering a database with a migration ledger, restore the original migration files/checksums from Git and apply migration 002 rather than rewriting an already-applied baseline.

```sql
CREATE TABLE dbo.Users (
 id uniqueidentifier NOT NULL PRIMARY KEY,
 username nvarchar(30) COLLATE Latin1_General_100_BIN2 NOT NULL UNIQUE,
 displayName nvarchar(100) NOT NULL,
 role varchar(12) NOT NULL CHECK(role IN ('ADMIN','CLUB_OWNER','MEMBER')),
 passwordHash varchar(512) NOT NULL,
 mustChangePassword bit NOT NULL DEFAULT 0,
 enabled bit NOT NULL DEFAULT 1,
 securityVersion int NOT NULL DEFAULT 1,
 failedAttempts int NOT NULL DEFAULT 0 CHECK(failedAttempts>=0),
 lockedUntil datetime2 NULL,
 favouriteClubId uniqueidentifier NULL,
 hasApprovedMembership bit NOT NULL DEFAULT 0,
 createdAt datetime2 NOT NULL DEFAULT SYSUTCDATETIME(),
 deletedAt datetime2 NULL,
 lastLoginAt datetime2 NULL,
 version rowversion NOT NULL,
 CHECK(LEN(username) BETWEEN 3 AND 30
   AND username NOT LIKE '%[^-a-z0-9._]%' COLLATE Latin1_General_100_BIN2)
);
CREATE TABLE dbo.Clubs (
 id uniqueidentifier NOT NULL PRIMARY KEY,
 name nvarchar(120) NOT NULL, city nvarchar(100) NOT NULL,
 timeZone nvarchar(100) NOT NULL,
 description nvarchar(4000) NOT NULL DEFAULT '',
 isListed bit NOT NULL, archived bit NOT NULL DEFAULT 0,
 logo varbinary(max) NULL CHECK(logo IS NULL OR DATALENGTH(logo)<=102400),
 version rowversion NOT NULL
);
ALTER TABLE dbo.Users ADD FOREIGN KEY(favouriteClubId) REFERENCES dbo.Clubs(id);
CREATE TABLE dbo.ClubOwners (
 clubId uniqueidentifier NOT NULL REFERENCES dbo.Clubs(id),
 userId uniqueidentifier NOT NULL REFERENCES dbo.Users(id),
 PRIMARY KEY(clubId,userId)
);
CREATE INDEX IX_ClubOwners_User ON dbo.ClubOwners(userId,clubId);
CREATE TABLE dbo.Sessions (
 id uniqueidentifier NOT NULL PRIMARY KEY,
 userId uniqueidentifier NOT NULL REFERENCES dbo.Users(id),
 securityVersion int NOT NULL,
 createdAt datetime2 NOT NULL DEFAULT SYSUTCDATETIME(),
 expiresAt datetime2 NOT NULL, revokedAt datetime2 NULL
);
CREATE INDEX IX_Sessions_User ON dbo.Sessions(userId);
CREATE TABLE dbo.RefreshTokens (
 tokenHash binary(32) NOT NULL PRIMARY KEY,
 sessionId uniqueidentifier NOT NULL REFERENCES dbo.Sessions(id),
 expiresAt datetime2 NOT NULL, usedAt datetime2 NULL,
 createdAt datetime2 NOT NULL DEFAULT SYSUTCDATETIME()
);
CREATE INDEX IX_RefreshTokens_Session ON dbo.RefreshTokens(sessionId);
CREATE TABLE dbo.Memberships (
 id uniqueidentifier NOT NULL PRIMARY KEY,
 clubId uniqueidentifier NOT NULL REFERENCES dbo.Clubs(id),
 userId uniqueidentifier NOT NULL REFERENCES dbo.Users(id),
 username nvarchar(20) COLLATE Latin1_General_100_BIN2 NOT NULL,
 status varchar(10) NOT NULL
   CHECK(status IN ('PENDING','APPROVED','REJECTED','LEFT','REMOVED')),
 message nvarchar(1000) NULL,
 createdAt datetime2 NOT NULL DEFAULT SYSUTCDATETIME(),
 decidedAt datetime2 NULL, retryAt datetime2 NULL,
 version rowversion NOT NULL,
 CHECK(LEN(username) BETWEEN 3 AND 20
   AND username NOT LIKE '%[^-a-z0-9._]%' COLLATE Latin1_General_100_BIN2)
);
CREATE UNIQUE INDEX UX_Memberships_Handle ON dbo.Memberships(clubId,username)
 WHERE status IN ('PENDING','APPROVED');
CREATE UNIQUE INDEX UX_Memberships_User ON dbo.Memberships(clubId,userId)
 WHERE status IN ('PENDING','APPROVED');
CREATE INDEX IX_Memberships_UserHistory ON dbo.Memberships(userId,createdAt)
 INCLUDE(clubId,status,retryAt);
CREATE TABLE dbo.Wods (
 id uniqueidentifier NOT NULL PRIMARY KEY,
 clubId uniqueidentifier NOT NULL REFERENCES dbo.Clubs(id),
 date date NOT NULL, title nvarchar(120) NOT NULL, track nvarchar(60) NOT NULL,
 sortOrder int NOT NULL CHECK(sortOrder BETWEEN 0 AND 10000),
 workout nvarchar(max) NOT NULL CHECK(ISJSON(workout)=1),
 notes nvarchar(4000) NOT NULL DEFAULT '',
 status varchar(10) NOT NULL CHECK(status IN ('DRAFT','SCHEDULED','PUBLISHED')),
 publishAt datetime2 NULL, version rowversion NOT NULL,
 CHECK(status<>'SCHEDULED' OR publishAt IS NOT NULL)
);
CREATE INDEX IX_Wods_ClubDate ON dbo.Wods(clubId,date,sortOrder,id);
CREATE TABLE dbo.WebSessions (
 tokenHash binary(32) NOT NULL PRIMARY KEY,
 userId uniqueidentifier NOT NULL REFERENCES dbo.Users(id),
 securityVersion int NOT NULL, csrfToken varchar(43) NOT NULL,
 createdAt datetime2 NOT NULL DEFAULT SYSUTCDATETIME(),
 lastSeenAt datetime2 NOT NULL DEFAULT SYSUTCDATETIME(),
 expiresAt datetime2 NOT NULL, revokedAt datetime2 NULL
);
CREATE INDEX IX_WebSessions_User ON dbo.WebSessions(userId);
CREATE TABLE dbo.AppKeys (
 id uniqueidentifier NOT NULL PRIMARY KEY,
 label nvarchar(100) NOT NULL,
 keyHash binary(32) NOT NULL UNIQUE,
 status varchar(7) NOT NULL CHECK(status IN ('ACTIVE','REVOKED')),
 activeSlot tinyint NULL CHECK(activeSlot IN (1,2)),
 createdAt datetime2 NOT NULL DEFAULT SYSUTCDATETIME(),
 revokedAt datetime2 NULL, lastUsedAt datetime2 NULL,
 CHECK((status='ACTIVE' AND activeSlot IS NOT NULL AND revokedAt IS NULL)
    OR (status='REVOKED' AND activeSlot IS NULL AND revokedAt IS NOT NULL))
);
CREATE UNIQUE INDEX UX_AppKeys_ActiveSlot ON dbo.AppKeys(activeSlot)
 WHERE activeSlot IS NOT NULL;
CREATE TABLE dbo.StatusSettings (
 id tinyint NOT NULL PRIMARY KEY CHECK(id=1),
 minAppVersion varchar(32) NOT NULL, clubsEnabled bit NOT NULL
);
INSERT dbo.StatusSettings VALUES(1,'1.0.0',1);
CREATE TABLE dbo.AuthEvents (
 id bigint IDENTITY NOT NULL PRIMARY KEY,
 userId uniqueidentifier NULL REFERENCES dbo.Users(id),
 event varchar(24) NOT NULL
   CHECK(event IN ('LOGIN_SUCCESS','LOGIN_FAILURE','LOCKOUT','PASSWORD_CHANGE')),
 createdAt datetime2 NOT NULL DEFAULT SYSUTCDATETIME()
);
CREATE INDEX IX_AuthEvents_UserTime ON dbo.AuthEvents(userId,createdAt);
CREATE TABLE dbo.LibraryWorkouts (
 id nvarchar(128) NOT NULL PRIMARY KEY,
 workout nvarchar(max) NOT NULL CHECK(ISJSON(workout)=1)
);
CREATE TABLE dbo.LibraryMovements (
 id nvarchar(128) NOT NULL PRIMARY KEY,
 movement nvarchar(max) NOT NULL CHECK(ISJSON(movement)=1)
);
CREATE TABLE dbo.LibraryMetadata (
 id tinyint NOT NULL PRIMARY KEY CHECK(id=1),
 version nvarchar(100) NOT NULL, workoutCount int NOT NULL,
 movementCount int NOT NULL, sourceHash char(64) NOT NULL,
 updatedAt datetime2 NOT NULL DEFAULT SYSUTCDATETIME()
);
```

Also reconstruct these two database triggers, which are essential to favourite integrity:

```sql
-- Separate SQL batches are required for CREATE TRIGGER.
CREATE TRIGGER dbo.TR_Users_Favourite ON dbo.Users AFTER INSERT,UPDATE AS
BEGIN
 SET NOCOUNT ON;
 IF EXISTS(SELECT 1 FROM inserted i WHERE i.favouriteClubId IS NOT NULL
   AND NOT EXISTS(SELECT 1 FROM dbo.Memberships m
     WHERE m.userId=i.id AND m.clubId=i.favouriteClubId AND m.status='APPROVED'))
   THROW 51001,'Approved membership required',1;
END;
GO
CREATE TRIGGER dbo.TR_Memberships_Favourite ON dbo.Memberships AFTER UPDATE,DELETE AS
BEGIN
 SET NOCOUNT ON;
 UPDATE u SET favouriteClubId=NULL FROM dbo.Users u
 JOIN deleted d ON d.userId=u.id AND d.clubId=u.favouriteClubId
 WHERE NOT EXISTS(SELECT 1 FROM dbo.Memberships m
   WHERE m.userId=u.id AND m.clubId=u.favouriteClubId AND m.status='APPROVED');
END;
```

Runtime SQL role **`otplus_runtime`** has SELECT/INSERT/UPDATE/DELETE on Users, Clubs, ClubOwners, Memberships, Wods, Sessions, RefreshTokens, WebSessions, AppKeys, AuthEvents and all three library tables; StatusSettings has SELECT/INSERT/UPDATE, not DELETE. Runtime cannot create schema, grant privileges or administer identities. The trusted server enforces role/scoping in transactions; the latest implementation does not have the old PostgreSQL RLS/procedure model. Keep migration/DBA authority separate and prefer the narrow runtime role to broad database-writer grants described in historical deployment notes.

### Transactions, migrations and errors

- Parameterized queries; serialize business transactions with SQL `SERIALIZABLE`, appropriate `UPDLOCK,HOLDLOCK`, and deterministic locking where multiple rows are involved.
- `mssql` pool minimum 0, maximum 4, idle timeout 10 s; connection timeout 60 s and request timeout 15 s were the implemented values.
- A missing SQL config is `503 DATABASE_NOT_CONFIGURED`, not a successful empty business response.
- Driver details and SQL messages must not leak. Duplicate-key errors 2601/2627 map to `409 CONFLICT`; deadlock/lock timeout 1205/1222 map to retryable `409 CONCURRENT_MODIFICATION`; other dependency failures map to retryable `503 DEPENDENCY_UNAVAILABLE`.
- Migration runner sorts versioned SQL files, splits standalone `GO` batches, takes exclusive transaction-owned `sp_getapplock` named `otplus-schema-migration` with 15 s timeout, and creates `SchemaMigrations(name nvarchar(200) PRIMARY KEY, checksum char(64), appliedAt datetime2 DEFAULT SYSUTCDATETIME())`.
- Hash migration text with SHA256 after CRLF→LF normalization. Applied files must match the ledger; mismatch fails. Migration effects and ledger inserts commit together. Repeat runs do not reapply migrations.
- Historical docs saying “only 001_baseline.sql exists” became stale: **002_username_hyphens.sql also exists**. Package only actual versioned migrations and remove stale generated SQL copies during asset preparation.
- The old baseline was squashed for a fresh/disposable database; do not apply it over old Functions/Supabase schemas. A destructive fresh-start choice must be separately explicit, never inferred from old sample-data comments.

## 4. Authentication, transports and authorization

### Shared account policy

- Normalize platform usernames by Unicode NFKC, trim and lowercase; then exact ASCII `^[a-z0-9._-]{3,30}$`. Per-club handles use the same normalization but length **3–20**. These are separate namespaces.
- Strict request objects reject extra privilege fields. Self-registration always creates MEMBER.
- New passwords length 10–128, reject common product/password/keyboard/numeric choices and repeated-character passwords. Recover the exact denylist from Git if exact parity matters.
- Argon2id parameters: memoryCost 19456 KiB, timeCost 2, parallelism 1. Store only salted hashes.
- Unknown username, wrong password, disabled/deleted/locked account all return generic `401 INVALID_CREDENTIALS`; use an Argon2 dummy hash to avoid cheap unknown-user checks.
- Ten failed attempts lock an account for 15 minutes; reset failed count at threshold, clear lock/count on successful login/password reset.
- In-memory 15-minute coarse limiter: 100 attempts/IP and 20/normalized username; usernames are hashed in limiter keys; prune expired buckets and bound the map at 10,000 entries. This is not a distributed limiter.
- `trustProxy=false` in inspected code: do not trust arbitrary forwarded IP headers. Any production proxy change needs an explicit trust model.
- Record password-free LOGIN_SUCCESS/LOGIN_FAILURE/LOCKOUT/PASSWORD_CHANGE audit events. Do not log request bodies, passwords, bearer/refresh credentials, cookies, CSRF, app keys, pepper or database secrets.
- Every protected operation reads current SQL user, enabled/deleted state, security version and current relationships inside its transaction. JWT claims/UI controls are not current authorization.
- Password reset/change increments securityVersion, revokes all app and web sessions, resets failures/lockout and audits. Password change issues a replacement session for the successful caller; owner/admin reset sets `mustChangePassword=true`.
- Owner disable changes securityVersion and revokes sessions. Deleted users cannot authenticate even with a still-unexpired JWT.
- Forced-change users can inspect self, change password/logout and use narrow account export/deletion; never business operations. Library metadata is not a forced-change bypass.

### Browser `/api/web/v1`

- Opaque random **32-byte base64url** cookie value; SQL stores its SHA256 digest, not recoverable cookie material.
- Production cookie **`__Secure-otplus-session`**, HttpOnly, Secure, SameSite=Strict, Path `/`, Max-Age 12 hours. Development HTTP exception only for loopback with distinct `otplus-dev-session` name.
- SQL session has user/security version, independently random 43-character CSRF token, lastSeenAt/expiresAt/revokedAt. Successful authenticated activity slides expiry by 12 hours.
- Every unsafe web request, **including login**, requires exact `Origin == PUBLIC_ORIGIN`, checked before credential processing. Authenticated writes additionally require the correct session-bound `X-CSRF-Token`.
- Login/password change returns `{user,csrfToken}`; cookie is set server-side. `GET /me` resumes the cookie session and returns flattened User fields plus memberships, ownedClubs and csrfToken.
- No web registration or refresh route; bearer/app key must not substitute for the cookie.
- Browser CSRF/user state lives in memory; no browser JWT/refresh token in localStorage/sessionStorage. Noncredential preferences may persist.
- Browser member allowlist is `/me`, `/me/export`, `/library/metadata`, `/auth/change-password`, `/auth/logout`; DELETE `/me` is also covered by its path. Member club management remains forbidden.
- Logout revokes the SQL WebSession and clears the cookie; deletion and successful password change also handle cookie lifecycle explicitly.

### Native `/api/app/v1`

- Require `X-OT-App-Key` and numeric `X-OT-App-Version` on **all** app namespace requests, including unknown routes, malformed JSON and router errors, before body validation/user authentication/request-triggered business SQL.
- App key is extractable from an APK and is only client identification, never user authorization.
- Generate 32 random bytes, base64url encoding (canonical creation/registration length 43). Store HMAC-SHA256 with a separate random ≥32-byte base64 pepper. Constant-time compare fixed-size digests.
- Cache ACTIVE **and** REVOKED records. At most **two active keys**, enforced by active slots 1/2 plus filtered unique index. Allow explicit transition/rotation; do not automatically revoke another supported installed build.
- Missing/malformed/unknown: `401 APP_KEY_INVALID`; known revoked: `401 APP_KEY_REVOKED`. Missing/malformed/older version: `426 APP_UPDATE_REQUIRED`. Version syntax allows 1–3 numeric components of up to nine digits; compare missing components as zero.
- Login/register issue **900-second JWT** plus random **32-byte/43-character refresh token**. JWT HS256 with `kid`, `typ=JWT`, subject user ID, `sid`, `sv`, `iat`, `exp`, issuer PUBLIC_ORIGIN, audience `opentraining-api`. Validate algorithm, key ID, issuer, audience, required claims and maximum 15-minute age.
- Sessions/token families live 30 days. Persist only SHA256 refresh digests; rotation marks previous token used and issues a new token in the same family with the family's existing expiry.
- Refresh requires app key + refresh token **without an unexpired access JWT**. Logout similarly revokes the family by refresh token without requiring a current JWT.
- Replay of an already-used refresh token commits revocation of the entire session family **before** returning generic invalid credentials. Do not throw inside the transaction in a way that rolls back revocation.
- User-specific native operations additionally require `Authorization: Bearer <JWT>` and current SQL authorization.

### Canonical URL boundary

Require literal authentication namespaces `/api/app/v1` and `/api/web/v1`. Reject encoded/noncanonical namespace aliases with **`400 NON_CANONICAL_API_PATH` before credentials, key-cache refresh, last-use writes or SQL**. The previously fixed bypass was Fastify resolving encoded static route segments while raw-prefix checks selected no security boundary.

Classify known requests from Fastify resolved route metadata, and unknown/malformed router paths from a carefully bounded ASCII-decoded namespace. Test whole/single-byte namespace encodings, encoded separators, malformed suffixes and oversized router parameters. Encoded segments *below* a canonical namespace remain guarded normally; do not assume a few denylisted URL examples constitute a fix.

### Key cache: latest behavior and known design/source discrepancy

- `createApp()` itself does not connect to SQL. The actual executable entrypoint **does hydrate** keys/settings before listening when SQL + pepper are configured; hydration failure fails startup, emitting only a safe failure code. No-SQL mode can serve static/login shell, with database-backed operations failing explicitly.
- Cache refreshes on a valid non-status request after ten minutes; last-used writes are throttled to ten minutes. Admin key/settings mutations publish cache updates only after SQL commit, with epoch protection against an in-flight older snapshot replacing a committed mutation.
- Syntactically valid unknown keys can cause a coalesced SQL reload, throttled to once per 30 seconds, including failed attempts. Missing/malformed keys and already-known revoked keys do not trigger this refresh.
- **Important discrepancy:** ADR/test-plan prose says `/status` never queries SQL and invalid keys never refresh. The inspected `AppKeyCache.validate` performs the unknown-key miss reload **before** checking its `status` argument. Consequently a cold/unknown syntactically valid key **can cause hydration even on `/status`**. Known cached valid-key status is memory-only even when stale; empty cache never authorizes a request.
- Reconstruct the intended availability/cost contract deliberately: document and test whether status must be absolutely SQL-free, and fix that discrepancy if adopting the strict original contract. Do not silently repeat “all status/invalid-key requests are SQL-free” as a fact about the retired source.
- Old `.env.example`/handoff claims of “startup never queries SQL; admin manual warmup always required” are also superseded by the actual entrypoint. Keep explicit admin refresh as a recovery tool, not the only initialization path.
- Pepper change invalidates all stored app-key HMACs; plan replacement keys. Cache revocation in another process is not instantly global; document the freshness bound. No periodic SQL keepalive/background refresh timer.

## 5. Membership and club authorization rules

- Directory contains listed, nonarchived clubs; native access is authenticated/app-keyed, **not an anonymous endpoint**, unlike the older Functions directory.
- For club detail/logo: admin/assigned owner may manage; approved member may access unlisted nonarchived club; other authenticated users can inspect listed nonarchived profiles only. Inaccessible/archived member profiles return 404, avoiding existence disclosure.
- A feed requires approved membership or management rights even for a listed club. Authorization must precede ETag/304 responses and logo delivery.
- Availability is only a hint; authoritative insert uses SQL filtered unique indexes. Only one active PENDING/APPROVED handle per club, and one active user/club relationship.
- A new request creates PENDING; message ≤1000; reject new request against archived club.
- Max ten request rows created by that user in rolling 24 h; rejected history with future retryAt prevents reapplication until seven days after rejection.
- Approval/rejection only from PENDING, with current manager and enabled/nondeleted target user. Rejection sets retryAt = decision UTC +7 days. The inspected reject route accepts `reason`, but the latest service does **not** persist a separate rejection-reason field; do not promise retained reasons without adding schema/service support.
- Approval sets favourite only on **first-ever** approval (`hasApprovedMembership=false`), then permanently sets that flag. Later approvals must not overwrite an explicitly selected or explicitly cleared favourite.
- Favourite selection requires an approved membership, even for an owner/admin; accepts null. Leave cancels PENDING or APPROVED to LEFT. Owner removal changes APPROVED to REMOVED. Leave/remove clear message and set decidedAt; favourite trigger clears favourite when no approved relationship remains.
- `/me` projects current PENDING/APPROVED memberships; `/me/memberships` returns history. Owner membership lists additionally project account username/display name, not password/user-security internals.
- Clubs can be archived; no new membership approvals/WOD writes/copies against archived clubs. The inspected source still allowed some profile/logo/member-management operations on archived clubs and did not proactively clear favourites on archive. Decide any stronger archive semantics explicitly rather than claiming the older logical model already implemented them.

## 6. Workout, programming and logo contracts

### Canonical data source

Retain **`assets\opentraining_workout_library.json`**, **`tools\seed\generate-library.mjs`**, **`tools\seed\movements.json`** and **`contracts\workout.schema.json`**. Actual inspected canonical counts are **61 workouts and 66 movements**, not the stale 135-workout claims in several earlier docs. Preserve the actual catalog/IDs, not a reconstruction from count alone.

`tools\seed\generate-library.mjs` deterministically constructs the catalog and supports `--check`; it writes only the canonical root JSON. **It currently resolves Ajv through `createRequire(path.join(root, 'apps/admin-web/package.json'))`.** Therefore deleting `apps\admin-web` without retargeting the offline generator's dependency resolution breaks retained offline tooling. During authorized cleanup, move that dependency to retained tooling/package ownership; do not regenerate catalog/native output just to retire the SPA.

The canonical workout schema is shared wire/offline infrastructure, **not disposable online-only documentation**. It must remain even if all other old `contracts` files are retired. This conclusion comes from external imports; no Android file was inspected to assert a direct Gradle dependency.

### Wire shape: strict objects at every level

Implement equivalent validation to the retained draft-07 `LibraryWorkout v1` schema:

```text
Workout {
  id: string[1..128], name: string[1..100], category: string[1..50],
  benchmarkKey?: string[max100] | null,
  blocks: Block[1..50], tags: string[max100][0..50],
  description?: string[max10000] | null,
  optionalVestKg?: {male: positive number, female: positive number} | null,
  gpsTracking?: boolean
}
Block {
  format: FOR_TIME|AMRAP|EMOM|INTERVALS|TABATA|STRENGTH|MAX_REPS|DEATH_BY|ENDURANCE,
  scoreType: TIME|TIME_OR_REPS|ROUNDS_REPS|ROUNDS|REPS|LOAD|LOAD_SETS|
             DISTANCE|DISTANCE_TIME|CALORIES|EACH_ROUND_REPS|EACH_ROUND_TIME|COMPLETION,
  items: Item[1..100],
  rounds?: integer[1..1000] | null,
  repScheme?: integer[1..100000][1..1000] | null,
  timeCapSec?,durationSec?,intervalSec?: integer[1..359999] | null,
  restBetweenRoundsSec?: integer[0..359999] | null,
  splitsOptional?,autoFillFromGps?: boolean,
  label?: string[max100] | null, note?: string[max2000] | null
}
Item {
  movement: string[1..100],
  reps?: integer[1..100000] | null,
  distanceM?: positive number | null, calories?: positive integer | null,
  durationSec?: integer[1..359999] | null,
  rxLoadKg?,rxBoxCm?: {male: positive number, female: positive number} | null,
  relativeLoad?: {of: string[1..100], factor: positive number} | null,
  note?: string[max2000] | null
}
```

Absent vs nullable fields must round-trip; reject unknown fields rather than stripping them. Items are ordered **occurrences** and may repeat the same movement ID. `repScheme` supplies ordered per-round reps, e.g. `[21,15,9]` or `[3,6,9]`, to rep-based items; distance/calorie/timed quantities remain unchanged. Preserve schemes and repeated chipper rows without flattening/deduplicating. If rounds is present with a scheme it must equal scheme length.

Domain validation beyond JSON Schema:

| Format | Allowed score types |
| --- | --- |
| FOR_TIME | TIME; TIME_OR_REPS only with timeCapSec |
| AMRAP | ROUNDS_REPS, REPS, CALORIES, ROUNDS; durationSec required |
| EMOM | ROUNDS, COMPLETION |
| TABATA | EACH_ROUND_REPS, EACH_ROUND_TIME, REPS |
| INTERVALS | EACH_ROUND_REPS, EACH_ROUND_TIME, REPS, DISTANCE, DISTANCE_TIME, COMPLETION |
| STRENGTH | LOAD, LOAD_SETS |
| MAX_REPS | REPS |
| DEATH_BY | ROUNDS_REPS |
| ENDURANCE | DISTANCE, DISTANCE_TIME, TIME |

Require rounds for EMOM/INTERVALS/TABATA or LOAD_SETS/EACH_ROUND_* unless source-equivalent implicit rounds apply: EMOM duration evenly divisible by interval, or INTERVALS with multiple station items. Validate movement IDs against the canonical movement map; historical server additionally recognized `outdoor-hike`, `outdoor-bike`, `outdoor-walk`, `outdoor-trail-run` as DISTANCE.

An item carries at most one quantity among reps/distanceM/calories/durationSec, matching its movement measure; a duration is permitted for a timed station in INTERVALS/TABATA/EMOM/ENDURANCE/AMRAP. Unknown movement/measure is invalid. No simultaneous rxLoadKg and relativeLoad. Rep-unit rows for ROUNDS_REPS (except DEATH_BY) or LOAD_SETS need fixed reps unless a scheme supplies them; distance rows must not invent reps. Mixed-unit AMRAPs may score completed ROUNDS without fabricating partial-rep totals.

### Club WOD envelope and operations

```json
{
  "date": "2026-11-02",
  "title": "Club session",
  "track": "Main",
  "sortOrder": 0,
  "workout": {
    "id": "club-session-example",
    "name": "Club session",
    "category": "CLASSIC",
    "blocks": [
      {"format":"FOR_TIME","scoreType":"TIME","rounds":3,
       "items":[{"movement":"air_squat","reps":10}]}
    ],
    "tags": []
  },
  "notes": "",
  "status": "DRAFT",
  "publishAt": null
}
```

This is an illustrative schema-valid request shape, not a real club record or a replacement for retained catalog content. WOD response adds UUID id, clubId and opaque version. `date` must be a real `YYYY-MM-DD` calendar date, not just a regex match. Club timezone must be valid IANA with `/`, or UTC.

- Multiple WODs/day; ordering `(date,sortOrder,id)`; track ≤60, title 1–120, notes ≤4000, sortOrder 0–10000.
- States **DRAFT, SCHEDULED, PUBLISHED** only. Schedule requires ISO offset-aware publishAt. Member queries treat scheduled entries with publishAt ≤ SQL UTC now as effectively PUBLISHED without a background publishing job.
- Manager reads include drafts/future schedules; member reads show only published/effectively published.
- `today` reads SQL UTC clock then calculates local club date with Node ICU/IANA, including DST. No favourite returns `{club:null,date:null,items:[]}`.
- Date-range queries inclusive, 0–93 days difference, limit default50/max100; cursor ordering must match `(date,sortOrder,id)`.
- Mutations require manager ownership in SQL; edits/deletes/publish/duplicate require source strong If-Match.
- Duplicate creates a new UUID at target date, same club/title/track/order/workout JSON/notes, **DRAFT**, publishAt null. Original untouched.
- Copy-week request `{sourceFrom,targetFrom,sourceVersions:[{id,version}]}` uses arbitrary seven-day starts, not mandatory Mondays. Snapshot at most 100 source rows; require exact complete ID/version set (case-normalized IDs), preserve day offsets, copy every row as new DRAFT. Extra/missing/stale versions give 412; >100 source rows gives `409 COPY_LIMIT_EXCEEDED`. Overlapping dates copy only the original locked snapshot. One failed insert rolls back every copy.
- Admin pending endpoint returns at most100 DRAFT WODs. Bulk approval accepts 1–100 distinct `{id,version}`, verifies all and validates every workout, then publishes atomically with publishAt null. No partial success.
- Latest DELETE WOD is hard deletion, not an archived WOD/tombstone feed.

### Library persistence and serving

- Import validates every canonical workout before writes, upserts workouts/movements by stable ID, deletes SQL library IDs absent from the source and computes SHA256 of the **exact raw canonical source string**.
- Singleton metadata is `{version,workoutCount,movementCount,sourceHash,updatedAt}`. Version uses source `version` if present, otherwise first12 source-hash characters. Unchanged import preserves metadata timestamp; changed hash updates metadata.
- Import is transactional and repeatable. Missing metadata is `503 LIBRARY_NOT_IMPORTED`.
- Latest `/library/workouts` lists from the packaged in-memory canonical catalog, **not mutable SQL library rows**; it searches names case-insensitively, uses workout-ID cursor, max/default150. Metadata/import remains SQL-backed.
- Frontend validator is Ajv standalone bundled as browser ESM by esbuild: **no runtime eval/new Function** under CSP. Server validates both strict shape and domain semantics.

### Logos

PUT accepts `{webpBase64}` with encoded length ≤136536. Require canonical base64, decoded size12–102400 bytes, RIFF/WEBP signature, actual sharp decode, one page/frame, dimensions ≤1024 each, ≤1,048,576 pixels. Decoder limitInputPixels enforces decompression bounds; reject invalid/truncated/animated/oversized content as `400 INVALID_LOGO`.

Store bytes in SQL, never in App Service writable disk or a newly invented blob service. Authorized GET returns image/webp with private/no-cache and an ETag based on current club version; authorize even on conditional requests. Missing/inaccessible image is 404.

## 7. REST surface and examples

### Common rules and projections

- All API JSON/error responses private/no-store by default; logo has private/no-cache.
- Strict schemas reject unknown body/query fields. Request body maximum512 KiB.
- Success usually200; creations201; logout/delete204. Lists `{items:[...],nextCursor:string|null}`.
- Entity versions travel as raw base64 `version`; writes send **`If-Match: "<version>"`**, including surrounding quotes. Missing428 PRECONDITION_REQUIRED; stale412 VERSION_MISMATCH. Copy-week/bulk approval carry version arrays instead of a single aggregate header.
- GET conditional reads return ETag/304 only **after authorization**. For computed/list DTOs use hash of serialized result; changing visible content/authorization must not leak a stale 304.
- Directory query `{query?:string[max100],cursor?:UUID,limit?:1..100}`; trim empty search to absent; default50.
- User projection: `{id,username,displayName,role,mustChangePassword,favouriteClubId,enabled,version}`.
- Club: `{id,name,city,timeZone,description,isListed,archived,hasLogo,version}`; no embedded binary logo.
- Membership: `{id,clubId,userId,username,status,message,createdAt,decidedAt,retryAt,version}`; owner list can add displayName/accountUsername. Request uses `handle`, while response/storage field is `username`.

### Native endpoints: prefix `/api/app/v1`

All require app key/version; protected rows additionally require JWT.

| Method/path | Request / result |
| --- | --- |
| GET `/status` | `{status:"ok",version,minAppVersion,features:{clubs:boolean},serverTime}`; see cache caveat above |
| POST `/auth/register` | `{username,password,displayName}` →201 `{accessToken,expiresIn:900,user,refreshToken}` |
| POST `/auth/login` | `{username,password}` → auth result |
| POST `/auth/refresh` | `{refreshToken}` → rotated auth result; no JWT required |
| POST `/auth/logout` | `{refreshToken}` →204; no JWT required |
| POST `/auth/change-password` | `{currentPassword,newPassword}` + JWT → replacement auth result |
| GET `/me` | Flattened User + `{memberships,ownedClubs}` |
| PUT `/me/favourite-club` | `{clubId:UUID|null}` + user If-Match →self |
| GET `/me/export` | Private JSON attachment |
| DELETE `/me` | `{confirmation:"DELETE"}` + user If-Match →204 |
| GET `/me/memberships` | Membership history list |
| DELETE `/me/memberships/:clubId` | Current membership If-Match →204 |
| GET `/me/wods/today` | Favourite club's local date and published WODs |
| GET `/clubs` | Directory list/search/page |
| GET `/clubs/:id` | Authorized club detail |
| GET `/clubs/:id/logo` | Authorized WebP/conditional response |
| GET `/clubs/:id/handle-availability?handle=...` | `{available,normalizedHandle,reason:null|"HANDLE_TAKEN"}` |
| POST `/clubs/:id/membership-requests` | `{handle,message?}` →201 membership |
| GET `/clubs/:id/wods?from=...&to=...` | Authorized published feed |
| GET `/library/metadata` | Imported metadata; not library list |

Legacy schemas allow an optional `client:"web"|"android"` on some auth bodies, but **do not use that spoofable field to choose transport/security**; route namespace is authoritative.

### Browser endpoints: prefix `/api/web/v1`

All business endpoints use cookie; unsafe authenticated operations add CSRF and exact Origin. Login requires Origin but has no prior cookie/CSRF.

| Method/path | Request / result |
| --- | --- |
| POST `/auth/login` | `{username,password}` → `{user,csrfToken}` + session cookie |
| POST `/auth/change-password` | `{currentPassword,newPassword}` → replacement `{user,csrfToken}` + cookie |
| POST `/auth/logout` | `{}` →204 |
| GET `/me` | Flattened User + memberships,ownedClubs,csrfToken |
| GET `/me/export` | Private JSON attachment |
| DELETE `/me` | `{confirmation:"DELETE"}` + user If-Match →204 |
| GET `/library/metadata` | Metadata (MEMBER allowed if not forced-change) |
| GET `/library/workouts` | `{query?,cursor?,limit?}` canonical list (manager roles) |
| GET `/clubs/:id/logo` | Authorized WebP; browser member management restrictions still apply |
| GET `/owner/clubs` | Current assigned clubs; admin sees all |
| GET `/owner/clubs/:id/requests` | Search/page pending members |
| POST `/owner/requests/:id/approve` | `{}` + membership If-Match →membership |
| POST `/owner/requests/:id/reject` | `{reason?}` + membership If-Match →membership; reason persistence caveat above |
| GET `/owner/clubs/:id/members` | Search/page approved members |
| DELETE `/owner/clubs/:id/members/:userId` | Membership If-Match →204 |
| POST `/owner/clubs/:id/members/:userId/reset-password` | `{}` + membership If-Match → `{temporaryPassword}` |
| GET `/owner/clubs/:id/wods` | Date-range management feed |
| POST `/owner/clubs/:id/wods` | WOD write →201 WOD |
| PUT `/owner/wods/:id` | Complete WOD write + WOD If-Match →WOD |
| DELETE `/owner/wods/:id` | WOD If-Match →204 |
| POST `/owner/wods/:id/publish` | `{publishAt?:ISO|null}` + WOD If-Match →WOD |
| POST `/owner/wods/:id/duplicate` | `{date}` + source WOD If-Match →201 new draft |
| POST `/owner/clubs/:id/wods/copy-week` | Complete snapshot body described above →list |
| PUT `/owner/clubs/:id/logo` | `{webpBase64}` + club If-Match →Club |
| PATCH `/owner/clubs/:id` | `{description}` + club If-Match →Club |
| GET `/admin/clubs` | Full club directory/search/page |
| POST `/admin/clubs` | `{name,city,timeZone,description?,isListed}` →201 Club |
| PATCH `/admin/clubs/:id` | Nonempty subset of name/city/timeZone/description/isListed/archived + club If-Match |
| GET `/admin/owners` | Owner account list/search/page |
| POST `/admin/owners` | `{username,displayName}` →201 `{user,temporaryPassword}` |
| POST `/admin/owners/:id/reset-password` | `{}` + owner User If-Match →temporaryPassword |
| PATCH `/admin/owners/:id` | `{enabled}` + owner User If-Match →User |
| PUT `/admin/clubs/:id/owners` | `{userIds:[UUID...]}` + club If-Match →owner list |
| GET `/admin/app-keys` | Key metadata, never recoverable key/digest |
| POST `/admin/app-keys` or `/admin/app-keys/register` | `{label,key}` →201 key metadata |
| POST `/admin/app-keys/:id/revoke` | `{}` →key metadata |
| POST `/admin/app-keys/refresh` | `{}` →204, reload snapshot after commit |
| GET `/admin/status-settings` | `{minAppVersion,features:{clubs}}` |
| PUT `/admin/status-settings` | Same shape →settings |
| GET `/admin/wods/pending` | Up to100 draft WODs |
| POST `/admin/wods/approve` | `{items:[{id,version}]}` → `{approved:number}` |
| POST `/admin/library/import` | `{}` →metadata |

Key label1–100 characters. Register an externally generated key; the latest browser UI **does not generate/return an app key**. Re-registering the same active key and label is idempotent; another label gives409 APP_KEY_LABEL_MISMATCH, revoked key409 APP_KEY_REVOKED, full active slots409 APP_KEY_LIMIT_REACHED. “Show plaintext once” in older prose refers to generation/provisioning, not a GET/list capability.

### HTTP examples

```http
POST /api/web/v1/auth/login
Origin: <PUBLIC_HTTPS_ORIGIN>
Content-Type: application/json

{"username":"<NORMALIZED_USERNAME>","password":"<PASSWORD>"}
```

```http
POST /api/web/v1/owner/requests/<MEMBERSHIP_UUID>/approve
Origin: <PUBLIC_HTTPS_ORIGIN>
Cookie: __Secure-otplus-session=<OPAQUE_COOKIE>
X-CSRF-Token: <SESSION_BOUND_CSRF>
If-Match: "<MEMBERSHIP_VERSION>"
Content-Type: application/json

{}
```

```http
GET /api/app/v1/me/wods/today
X-OT-App-Key: <APP_BUILD_KEY>
X-OT-App-Version: 1.2.3
Authorization: Bearer <USER_ACCESS_JWT>
```

Problem response (application/problem+json):

```json
{
  "type": "urn:opentraining:problem:version_mismatch",
  "title": "VERSION_MISMATCH",
  "status": 412,
  "code": "VERSION_MISMATCH",
  "traceId": "<SERVER_GENERATED_UUID>"
}
```

Generate trace IDs server-side, do not trust a caller request-ID header. Optional `retryable:true` only when appropriate. Other stable codes include VALIDATION_FAILED, INVALID_WORKOUT, WEAK_PASSWORD, AUTHENTICATION_REQUIRED, PASSWORD_CHANGE_REQUIRED, FORBIDDEN, ORIGIN_NOT_ALLOWED, CSRF_INVALID, NOT_FOUND, USERNAME_TAKEN, HANDLE_TAKEN, COOLDOWN_ACTIVE, RATE_LIMITED, CLUB_ARCHIVED, INVALID_TRANSITION, INVALID_OWNER, INVALID_WORKOUT_STATE and SIGNING_NOT_CONFIGURED. Do not expose raw stack traces or SQL details.

## 8. Privacy, account erasure, retention and backups

### Export and deletion

Both transports provide own-account controls, including narrow forced-change access:

- Export response attachment filename `opentraining-personal-data.json`.
- Shape `{exportedAt,user,account,memberships,ownedClubs,sessions,webSessions,refreshTokens,auditEvents}`.
- Account metadata includes createdAt,lastLoginAt,hasApprovedMembership,failedAttempts,lockedUntil,deletedAt.
- Sessions expose timestamps and app family ID only; web sessions expose timestamps only; refresh entries expose createdAt/expiresAt/usedAt only; audit entries expose event/time.
- Never export password hashes, app-key hashes/pepper, refresh/cookie token hashes/plaintext or CSRF secrets.
- DELETE requires own current User If-Match and exact confirmation `"DELETE"`, plus transport credentials and browser Origin/CSRF.
- Transaction order: delete user's refresh tokens, app sessions and web sessions; clear favourite; delete memberships and owner relationships; null AuthEvents.userId; hard-delete User.
- Club records and programming remain club-owned; latest schema has no per-user WOD authorship to erase. Admin can reassign orphaned clubs.
- Revocation/SQL authorization immediately prevents subsequent use of old credentials.
- This is server-account erasure, **not local Android journal/health deletion**.

### Operational retention

Provide explicit `purge-retention` CLI; schedule daily only after separate operations approval. Source did **not** automatically install a scheduler.

- Default `RETENTION_AUDIT_DAYS=90`: delete old AuthEvents.
- Remove expired/revoked web/app sessions and related refresh tokens; remove expired refresh tokens.
- `RETENTION_NEVER_LOGGED_IN_DAYS=30`: MEMBER never successfully logged in and older than cutoff.
- `RETENTION_STALE_ACCOUNT_DAYS=730`: MEMBER last successful login older than cutoff; deletedAt-flagged member rows also eligible.
- Day configs positive integers1–3650. Automatically purge only eligible MEMBER accounts, not ADMIN/CLUB_OWNER.
- Use the same credential-first transactional erasure routine. There is no email verification state; “never logged in” is the abandoned cohort, not unverified email.

### Migration and backup discipline

Past documents contain both “no old data discard approved” and later fresh/disposable baseline decisions. They reflect different dates and **do not authorize new data destruction**.

For any future real-data restoration/migration:

1. Establish owner/controller-approved retention, source access, restore location and legal basis.
2. Protect encrypted `.bacpac` plus per-table JSON/CSV and **redacted** configuration exports outside Git/public artifacts.
3. Record deterministic row order/canonical encoding, IDs, counts, null/date/binary handling and SHA256 comparisons before/after import.
4. Map old schema explicitly: old Entra IDs/invites/opaque sessions do not become usable new password accounts. Recreate owners through approved admin workflows; require appropriate member credential reset; do not carry active legacy sessions.
5. Restore into an approved isolated local/CI SQL instance; prove integrity, filtered uniqueness, permissions, authorization, catalog checks and repeatability.
6. Restore revocation/erasure history before reopening traffic. The latest simple schema has no complete durable erasure ledger; design protected ledger/restore procedure if restoring historical personal-data backups.
7. Intended SQL free-offer backup policy was seven-day PITR, LRS, no LTR; verify current platform eligibility and controller policy before provision. A source comment is not restore evidence.

Do not claim code/Git/sample scripts recover private data. No live table exports/counts/credentials were read to create this prompt.

## 9. Packaging, security headers and future infrastructure

### Package structure and commands to recreate

Preserve the following responsibilities even if reorganizing code:

```text
apps\web\
  src\client\  React shell, api, locale, admin, owner, programming, builder, privacy
  src\shared\  strict DTO/Zod schemas
  src\server\  app/routes, config, auth, app-keys, database, services,
               workouts, library, privacy, migrations, CLI
  db\          001_baseline.sql, 002_username_hyphens.sql
  scripts\     assets, validator, package, measurement, OpenAPI
  tests\       server HTTP/unit/real-SQL, client, tooling
  dist\        compiled server/shared/data/db + public SPA
```

Future approved package scripts should cover `prepare:assets`, `generate:validator`, build server/client, typecheck, unit/injected HTTP, component/tooling, explicit real-SQL lane, OpenAPI, migrate, create-admin, import-library, purge-retention, register-app-key, measure and Linux package. These are reconstruction requirements, **not commands to run during cleanup**.

- Build copies root catalog/schema into server data and public data, brand SVGs, original font files converted to WOFF2, and OFL notices.
- Dev source entry serves `dist/public`; compiled `dist/server` serves sibling `public`. Test the compiled entry/root/hashed assets, not only injected source-mode API.
- Static hashed assets: public max-age31536000 immutable; HTML/nonhashed assets no-cache.
- Unknown `/api` paths return JSON404, never SPA HTML. SPA fallback only GET accepting text/html on extensionless non-API paths. Missing build gives503 SPA_NOT_BUILT, not demo markup.
- Helmet CSP: default/script/style/font/connect self; images self/blob/data; objects none; base/form self; frame ancestors none; no unsafe-inline/eval. Production HSTS, nosniff and no-referrer. No permissive CORS.
- `/api/docs` exposes generated OpenAPI in development only; no production API documentation by default.
- Package one ZIP with app contents at its root, production dependencies, migrations/data and SPA, plus external SHA256; exclude config secrets, sample credentials, signing material, development dependencies and tests as appropriate.
- Packaging must refuse incompatible Windows-native artifacts for Linux release. Historical one-off cross-platform install workarounds are not the preferred reproducible lane.

### Configuration contract

Runtime names:

```text
NODE_ENV, HOST, PORT, PUBLIC_ORIGIN, APP_VERSION
JWT_SIGNING_KEYS={"<KID>":"<BASE64_RANDOM_32_OR_MORE_BYTES>"}
JWT_ACTIVE_KEY_ID=<KID>
APP_KEY_PEPPER=<SEPARATE_BASE64_RANDOM_32_OR_MORE_BYTES>
SQL_SERVER, SQL_DATABASE, SQL_PORT
SQL_AUTHENTICATION=managed-identity|password|access-token
SQL_MANAGED_IDENTITY_CLIENT_ID
SQL_ENCRYPT=true
SQL_TRUST_SERVER_CERTIFICATE=false
SQL_USER, SQL_PASSWORD          # approved local/CI password mode only
SQL_ACCESS_TOKEN               # short-lived operator CLI mode only
RETENTION_AUDIT_DAYS, RETENTION_NEVER_LOGGED_IN_DAYS, RETENTION_STALE_ACCOUNT_DAYS
```

Production requires HTTPS exact origin and encrypted managed-identity SQL, no trust-server-certificate bypass or password/access-token mode. Signing-key values are canonical base64, ≥32 bytes; active key ID must exist. Web cookie login does not require Android JWT signing config; native login/refresh does. Minimum app version/feature flags are SQL settings, not merely an env default.

Bind approved cloud runtime to platform PORT and `0.0.0.0`; loopback default8080 for local use. Populate private environment only through protected operator processes.

### Hosting direction, not present deployment status

Latest intended minimal footprint: one Linux **F1** App Service plan, one Node24 Web App/system-assigned managed identity, one SQL logical server/free-offer database, EUR5 RG budget. No Functions/SWA/Container Apps/DAB/registry/storage/External ID/paid telemetry is inherent to this reconstruction.

- Historical resource names/URLs/region constraints in deleted docs are not current inventory; do not probe/redeploy them automatically.
- Runtime SQL grants distinct from Azure RBAC/DBA authority. Managed identity does not automatically grant database access.
- SQL free-limit exhaustion must **AutoPause**, not paid continuation. No paid fallback/auto-upgrade; recheck current regional/offer capacity and full meter exposure.
- F1 has cold starts, quota downtime, no Always On/slots/SLA. Historical quotas included60 CPU minutes/day,3 CPU minutes/5min,165 MB outbound/day and1 GB content storage; verify current published limits before making commitments.
- Target EUR0, strict prior owner envelope EUR5/month; **budget alerts are not spending caps**. A template/budget is not enforceable proof of the whole-footprint cap.
- No keepalive/health queries to defeat SQL/host sleeping. Status cached contract and connection idle release are cost controls.
- Separate 48-hour actual availability/quota/cost observation from local timing tests; no instant cloud-cost sign-off.
- Firewall rules must be narrow, no broad allow-all-Azure-services wildcard. Temporary operator rules must be removed even on failure. No production bootstrap via broad persistent credentials.

Historical connected release workflow deployed web, generated a key, signed native outputs with matching endpoint/key, registered exactly that key and published only after acceptance/firewall cleanup. It is a **retirement candidate**, not current authorization. Future native reconnect/release must be a separate owner-approved effort preserving signing identity and monotonically appropriate versions. Do not recreate connected releases simply to rebuild the web service.

## 10. Verification and deployment gates

Do not claim inherited test names, historic counts or documentation statements as newly executed proof. After future explicit local validation approval, implement:

1. **Static/type/build:** strict TS, client+server builds, generated OpenAPI parity, deterministic canonical asset validation and dependency/license review. No secret in client output or public release metadata.
2. **Fast unit/injected HTTP:** username normalization vs club handle, unknown-field/role injection, generic login/lockout/audit, Argon2 policy, tokens, fixed-size digests, cache freshness/startup/miss coalescing, semantic workout catalog, schemes/repeated rows, timezone/DST, rowversion and real WebP decode.
3. **Transport matrix:** every declared/unknown/malformed app route with missing/invalid/revoked/valid keys; supported/missing/old version; encoded namespace aliases; zero forbidden SQL calls; cookie-only web authentication; exact Origin before login; CSRF; 12h inactivity; forced-change/member allowlists.
4. **Credential lifecycle:** atomic refresh rotation/concurrency/replay and committed family revocation; no unexpired JWT needed for refresh; logout/reset/disable/delete invalidation; new session/csrf on password change; no client-supplied role authority.
5. **Authorization matrix:** anonymous, MEMBER, assigned owner, other-club owner, ADMIN, disabled/deleted/forced accounts against every route, child ID, logo and conditional read. Owner reset cannot take over owner/admin.
6. **Real isolated SQL:** fail explicitly if `SQL_TEST_*` missing; never silently skip and call it a pass. Test migration twice/checksum mismatch/lock, username hyphens, unique races, favourite triggers/first approval, rollback, permissions, app/web revocation, library import repeatability, export/erasure/retention and restore. Test doubles are not production repositories or SQL evidence.
7. **React/component/browser:** login only/no registration, EN/ES member guidance, forced guard, owner creation/reset copy-once UI, key registration without storage/echo, cache refresh/settings, account download/confirmation, bulk moderation, copy/duplicate cancellation/version conflict, logo handling, session races and inaccessible navigation.
8. **Packaging/runtime:** start compiled ZIP layout on Linux-compatible runtime; root200, hashed assets real content/cache headers, unknown API404, CSP, missing SQL explicit failure, secrets absent. Existing local measurement targets: JS gzip≤250 KiB, CSS gzip≤35 KiB, fonts≤350 KiB, three local starts≤5s and RSS≤256 MiB. These are not Azure/SQL cold-start measurements.
9. **Deployed/real-data gates:** only after separate authorization, verify current infrastructure/cost cap, narrow runtime grants/firewall, backup/restore/count/checksum, no secret logs, actual server startup/cache readiness, deployed browser/native contract and48h cost/quota observation.
10. **Native gate:** reconnection/Android/device testing requires new explicit approval. Current cleanup must not run or modify Android at all. Offline journal/profile/library/PR/GPS/share/health regressions are a future release obligation, not evidence produced by this document.

Historical CI used a disposable pinned SQL Server Developer container and an explicit real-SQL lane before Linux package publication. GitHub connected release was manual, protected branch/environment, serialized production runs, OIDC rather than client secret/publish profile, same signing key and ephemeral runner, secret masking and always-cleanup steps. Preserve these lessons, not live permissions or obsolete job references.

## 11. Cleanup recommendations and retained dependencies

These are recommendations to the cleanup coordinator, not deletion commands:

| Item | Disposition / dependency |
| --- | --- |
| `apps\android\**` | **Keep every byte and existing output.** Dormant online integration stays; reconnection remains possible. No Android read/build/test was used to prepare this prompt. |
| `assets\opentraining_workout_library.json`, `tools\seed\generate-library.mjs`, `tools\seed\movements.json` | Keep as offline canonical inputs/tooling. Generator currently resolves Ajv from **`apps\admin-web\package.json`**: coordinator must decouple this before removing that package; merely retaining JSON is not preserving generator functionality. |
| `contracts\workout.schema.json` | **Keep in place** for offline generator and canonical wire compatibility. Removing the rest of the online contracts tree is not permission to delete this file. |
| `assets\logo`, `assets\android\res\font`, `assets\licenses` and other canonical/native/static-site assets | Keep shared originals. The path `assets\android` is root shared assets, not `apps\android`; nevertheless no asset removal/regeneration is needed for platform cleanup. |
| `docs\online-feature.md` | Keep a short accurate retained pointer/offline-dormant explanation for native comment links. Do not include an implicit build/release instruction to reconnect during cleanup. |
| `apps\web`, `apps\admin-web`, `apps\admin`, `apps\mobile`, `backend`, `infra`, legacy Dart-only `packages` | External platform/prototype removal candidates after preserving this prompt and generator dependency repair. Latest runtime lived in apps\web; superseded stacks should not linger merely as active-looking alternatives. Git baseline is exact recovery. |
| Old contracts OpenAPI/generated TS/scripts/package | Retirement candidates except canonical workout schema and any retained tool that still imports it. Latest API OpenAPI was generated inside apps\web, separate from old contracts OpenAPI. |
| Root `.env.example` | Contains only legacy `SUPABASE_URL`/`SUPABASE_ANON_KEY` placeholders for Flutter `--dart-define`; **not needed by latest Node web runtime or inspected offline seed generator**. Candidate for removal with Supabase prototype. Never treat its blank anon-key example as server secret backup. |
| `apps\web\scripts\assets.mjs` / validator | Online consumers of retained root assets/schema; deleting these consumers does not require deleting the assets. Root seed has no inspected import of apps\web server code. |
| `.github\workflows\build-app.yml` | Mixed web/legacy-Flutter/native verification references: remove obsolete external jobs/references only as authorized by parent, preserve native configuration and do not execute workflow. |
| `.github\workflows\release.yml` | Connected web/native cloud-release workflow depends on apps\web scripts/dist/SQL and native signing; stale/broken after platform retirement. Disable/remove external connected-release lane as authorized; do not run it or change Android versions/signing/output files. |
| `azure-pipelines.singleapp.yml` / other external pipeline files if retained | Historical external verification/release references need coordinator cleanup; no execution during retirement. |
| Static website | Preserve independently. External platform source inspected here does not establish a static-site runtime import of the API; do not assert independence from uninspected site code. Coordinator should remove dead platform navigation/config/download links while retaining static content, canonical assets and existing native download artifacts. |

### Private/ignored-file preservation warning

Names-only inspection of permitted external source roots found the tracked examples `apps\web\.env.example`, `apps\admin-web\.env.example` and `backend\azure\local.settings.example.json`; **no populated `.env`, `local.settings.json`, credential file, keystore or `.bacpac`/`.bak` was identified in the inspected non-build source paths**. Names containing `UserSecrets` under .NET dependency/publish caches were library files, not discovered private user credentials.

This is **not** an inventory of `apps\android`, root private files, external folders, hosted secret stores, pipeline secrets or production backups. Ignore rules covered .NET local.settings, build/publish caches and generated identity output. Absence from Git is not a deletion waiver.

Before any coordinator-owned directory removal, inventory ignored file **names** locally and preserve any genuine unique configuration, protected backup/export, uncommitted content or operator record through approved private custody. Never paste secrets into this prompt/Git. Do not preserve disposable node_modules/dist/build/.nuget/publish caches as though they were source or credential backups. Native signing/configuration and all Android outputs remain untouched under the hard boundary.

## 12. Recovery map and completion definition

For exact old implementation recover the relevant **external** paths from Git baseline **`5d26a7e`** using a separate approved recovery location/worktree; do not overwrite retained native work. This prompt's embedded SQL/DTO/routes/behavior enables fresh reconstruction, but exact original catalog contents, source formatting, lockfile tree, brand files and test fixtures belong to the baseline/retained canonical assets.

Key prior evidence locations were:

- `apps\web\src\server\{app,auth,app-keys,services,database,migrations,workouts,library,privacy,config}.ts`
- `apps\web\src\shared\schemas.ts`; `apps\web\db\001_baseline.sql`, `002_username_hyphens.sql`
- `apps\web\tests\server\{http,unit,remediation,wod-copy,workout-schemes}.test.ts`, `sql.integration.ts`
- `apps\web\tests\client`, `apps\web\tests\tooling`, scripts and README
- `contracts\workout.schema.json`, retained catalog/generator/movement assets
- ADR0013–0019; online/platform/singleapp handoffs; migration/security/finops docs; `tests\online`, `tests\rearchitecture`, `tests\singleapp`

Prefer executable source/tests over dated handoff prose. Specifically resolve the catalog-count, migration-count, app-key registration, startup-hydration, status unknown-key SQL and old-cookie/JWT discrepancies called out above rather than blindly copying stale descriptions.

A future implementation is complete only when functional contracts persist, appropriate local evidence passes, unmet real-SQL/cloud/device/restore gates are explicit, secret/private-data handling is sound, retained static/offline assets remain intact, and no native networking is re-enabled without opt-in approval. **Retirement itself leaves native online code dormant and unchanged.**
