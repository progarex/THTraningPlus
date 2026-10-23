# Backend Engineer + Database Engineer — P1 handoff

P1 local implementation only. No SQL service/install/cloud connection has been
attempted. No deployment, migration, restore or security acceptance is claimed.

## Build owner integration inputs

- Shared DTO/schema entry: `apps\web\src\shared\index.ts` (also `schemas.ts`).
  Exports `Role`, `User`, `Club`, `Membership`, `Wod`, `Workout`, `WorkoutBlock`,
  `WorkoutItem`, `Me`, `AuthResult`, `Problem`, `Status`, `List<T>`.
  `/me` is flat User plus memberships and ownedClubs, per contract.
- Artifact copies: canonical root schema to `dist\data\workout.schema.json`,
  canonical library to `dist\data\workout-library.json`, migrations to `dist\db`.
  Server has source-tree fallback for local TS tests, no root runtime import.
- Scripts: `migrate` -> `node dist/server/cli.js migrate`;
  `create-admin` -> `node dist/server/cli.js create-admin`.
  CLI uses `OTPLUS_ADMIN_USERNAME`, `OTPLUS_ADMIN_DISPLAY_NAME`,
  `OTPLUS_ADMIN_PASSWORD` (one-time secret), or `--password-stdin`.
  No password argument, default credential or public bootstrap route.
- NonSQL: `tsx --test tests/server/*.test.ts`.
  Explicit real SQL: `tsx --test tests/server/sql.integration.ts`.
  OpenAPI: `tsx scripts/generate-openapi.ts` (generated from live route schemas).
- Agreed dependencies suffice; installation belongs exclusively to Lead.

## Implementation and verification boundary

All contract routes are registered under `/api/v1`. Configuration is loaded
without SQL connection; only repository transactions lazily acquire a min-zero
pool. Auth/session, ownership/membership decisions, mutations and preconditions
are checked inside serializable SQL transactions. Refresh replay returns an
error only after committing family revocation. No credential receipt storage.
Scheduled visibility uses current SQL UTC; today uses SQL UTC plus Node ICU.

SQL migration creates unified accounts, SQL refresh families/hash-only tokens,
club-owner relations, filtered active handle/user reservations, WODs, SQL logo
storage, rowversions, favourite triggers, restricted runtime DML role and
checksum-ledger migration support. Application transactions enforce cooldown,
rolling daily limits, first approval and canonical/domain workout semantics.
Runtime role membership is a deployment/operator step, not granted at startup.

Version preconditions use the quoted returned base64 version. For membership
decisions/removal/member-reset use Membership.version; owner reset/enable uses
User.version; club logo/profile/owner assignment uses Club.version.
User favourite/deletion uses User.version. Writes to a new resource need none.
JSON and auth responses are private/no-store; logo permits private revalidation.

Tests/evidence will be updated after the Lead confirms dependencies installed.
SQL migration/race/replay/authorization tests require an explicitly disposable
database; absence of the required SQL_TEST configuration is a failure, not skip.
