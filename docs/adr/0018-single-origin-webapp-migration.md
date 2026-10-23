# ADR 0018: One same-origin web application

Role: Migration Lead / Architect.
Date: 2026-10-22.
Status: P0 complete for local P1 entry; P1 implementation in progress.
No deployment or teardown approval.

## Latest instruction takes precedence

The owner now requests one codebase, build and ZIP serving the React SPA and
REST API from the same App Service origin. This supersedes ADR 0017's separate
SPA/API hosting proposal. The target has no Functions, SWA, DAB, Container Apps,
MSAL or External ID.

Use the requested Node.js LTS / TypeScript / Fastify default, React/Vite, shared
Zod route validation, Argon2id password hashes, SQL constraints/transactions and
the existing canonical workout schema/library. The proposed application root
is `apps/web`; existing Android source stays in `apps/android`. Do not create a
second copy of the native application.

## Phase boundaries

| Phase | Gate | Current authorization |
|---|---|---|
| P0 | Repository/cloud inventory and QA plan, before implementation | Complete; evidence in singleapp-phase-gates.md |
| P1 | Lead marks P0 complete | Authorized and in progress: local implementation, tests and CI preparation only |
| P2 | Owner creates new RG and supplies RG-only deployment identity; cost/dependency gates resolved | Not authorized yet |
| P3 | Actual deployed matrix/E2E and 48 measured hours | Not started |
| P4 | Both backup forms test-restored, redacted config backup, P3 passed, itemized teardown approved in writing | Not authorized |
| P5 | Actual cost/runbook/QA/security evidence | Not started |

The owner declined local database setup and instructed the team to continue
everything else. Therefore absence of a local SQL Server/container must not
block unrelated P1 code/build/unit work. SQL-dependent execution and restore
verification remain explicitly unverified; a mock, SQLite or the old Azure
database is not substituted as a passing SQL acceptance test.

“I don't care about the old resource group” is not itemized teardown approval
or proof of a restorable backup. Preserve it unchanged while building the
replacement; do not repeatedly ask for old-stack decisions that are not needed
for local development.

## Authentication and data boundaries

- All roles use one platform account: ADMIN, CLUB_OWNER or MEMBER.
- Platform usernames and per-club handles are separate normalized identifiers.
- Members self-register; only admins create owners. No default/first-user admin.
- Owner temporary passwords are shown only once and force password change.
- Argon2id, common-password rejection, generic credential failures and bounded
  IP/username limits; lock after ten failures for fifteen minutes.
- Fifteen-minute JWT access tokens plus hashed, rotated thirty-day refresh
  tokens. Reuse revokes the whole family. Current SQL role/status/session checks
  govern every protected request, not JWT roles supplied by a client.
- Browser refresh tokens are HttpOnly/Secure/SameSite=Strict cookies with exact
  Origin checks. Android receives encrypted-at-rest refresh credentials.
- Forced-change sessions cannot access normal business endpoints.
- An owner may reset only an eligible MEMBER of their own club, never an ADMIN
  or CLUB_OWNER through a membership relationship.
- Logo bytes live in SQL; browser resizing is not a substitute for server-side
  type/size/decompression checks.
- `/api/v1/status` and static assets never acquire a SQL connection.

## Cloud and financial boundaries

Only the old `rg-opentrainingplus-dev` and proposed new `rg-opentrainingplus` are
in scope. The team reads the old RG and, only after P4 approval, deletes it.
The human creates the new RG and grants the deployment identity appropriate
permissions on that RG only. No tenant, external DNS or subscription changes
are performed by the team.

Target F1 Linux Web App plus free-hard-stop SQL and a scoped budget. No telemetry
workspace, storage, Key Vault, registry or paid upgrade is added by default.
The EUR 0 target/EUR 5 ceiling is not proven merely by choosing F1 or creating a
budget. Financial proof gaps block P2 cloud deployment, not zero-cloud-cost P1
local work. No old resources are deleted to manufacture a cost estimate.

## Explicit verification limits

P1 must report SQL tests separately from passing unit/HTTP/static tests.
Generated OpenAPI comes from the new route schemas, not a renamed legacy
contract. Legacy source removal is mapped, staged and limited to code actually
replaced; unrelated dirty Android/training changes are preserved.

The latest specification's SQL Edge option is not adopted: use a supported SQL
Server Developer container/local instance when available. A CI SQL service is
prepared without claiming it has run. Forty-eight hours, a successful restore,
cloud cutover and final security/QA sign-off cannot be compressed into an
immediate successful build.
