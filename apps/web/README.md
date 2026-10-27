# OpenTraining+ single-origin application

Producer: Migration Lead / Architect. Current phase: local P1 implementation.

React SPA and Fastify REST API share one package, process and origin. Production
targets Linux App Service F1 and Azure SQL free offer. This package does not use
Functions, Static Web Apps, DAB, Entra, a storage account or local SQLite.

## Local build

Use Node 24 LTS, then from this directory:

```powershell
npm.cmd ci
npm.cmd run build
npm.cmd run typecheck
npm.cmd test
npm.cmd start
```

Open `http://127.0.0.1:8080`. `npm run dev` builds first and watches the server;
after client changes run `npm run build:client` to update the same-origin SPA.

The source-mode server resolves the SPA under `dist/public`; the compiled
`dist/server` entry resolves its sibling `public` directory. Deployment smoke
checks must exercise the compiled entry and verify `/` and its hashed assets,
not just source-mode API tests.
Copy `.env.example` to the ignored `.env` only when configuration is needed.

**No database is required to serve the login shell, static assets and
the app-key gate on `GET /api/app/v1/status`.** A valid-key status response also
uses memory only; cache readiness is required and an empty cache fails closed.
Database-backed authentication/business operations fail
explicitly if SQL is absent. There are no demo accounts, default passwords,
JSON-file persistence or successful-looking fake API responses.

A local SQL Server 2025 Developer instance (default instance, TCP 1433, mixed
auth) now exists on the owner's workstation for the real SQL lane (`npm run
test:sql`) and disposable sample databases. Never use the Azure database for tests.
Local unit/HTTP/component tests alone are not evidence of real SQL transaction,
migration, permission or restore behavior.

## Test boundaries

- `npm test`: server unit/injected-HTTP tests, SPA component tests and canonical
  asset/native-module tests. Test doubles are not a production repository.
- `npm run test:sql`: explicit integration lane; missing `SQL_TEST_*` must fail.
- `npm run measure`: three local compiled-process starts with no SQL,
  missing-app-key rejection, retired API rejection, same-process HTML and
  bundle/font/memory targets.
  This is not an Azure cold-start or 48-hour quota measurement.
- `npm run generate:openapi`: OpenAPI derived from route schemas.
- `/api/docs`: development API documentation only; disabled in production.

## One deployable artifact

`npm run package` must run on Linux x64 after build and all required tests.
It assembles built SPA/server/shared code, canonical data, migrations and
production-only dependencies into one ZIP, plus an external SHA256 checksum.
It intentionally refuses Windows so native Argon2/sharp modules cannot be
accidentally shipped to Linux.

The primary pipeline is
[`azure-pipelines.singleapp.yml`](../../azure-pipelines.singleapp.yml).
It requires the human-created secret pipeline variable `SqlTestPassword`,
starts one isolated pinned SQL Server Developer container and runs the real SQL
lane before publishing. No service connection or Azure deployment is configured
and no remote pipeline run is claimed.

## Safety and release status

See [phase gates](../../docs/milestones/singleapp-phase-gates.md),
[integration contract](../../docs/migration/singleapp-contract.md) and
[outside-scope actions](../../docs/handoffs/outside-scope-actions.md).
The owner reports prior resources deleted; no current inventory or replacement
deployment is claimed. Bootstrap, data import, Android cutover, 48-hour
observation, backup restore and QA/security sign-off remain separate gated
work. Existing native offline training is unchanged.

## Web and Android credentials

See [ADR 0019](../../docs/adr/0019-web-sessions-and-android-app-keys.md).
The SPA calls `/api/web/v1`, resumes through `GET /me` and sends its
session-bound `X-CSRF-Token` on writes. It never receives Android app keys or
uses browser JWT/refresh-token storage. Web login is for Admins and Club Owners;
Members receive Android-app guidance plus account export/deletion controls.

Android calls `/api/app/v1` with `X-OT-App-Key` and `X-OT-App-Version`.
User-specific operations additionally require user authentication. Refresh
uses the app key and rotated refresh token, without requiring an unexpired JWT.
Keys are extractable from APKs and never replace per-request SQL authorization.

## Blocker remediation — 2026-10-23

### Fresh database baseline and startup

All existing data (including seed/app/user data) is disposable. **Drop and recreate
existing databases before using this release**; do not apply this squashed baseline
on top of the retired `001_initial.sql` / `002_transport_auth.sql` schema.
`db/001_baseline.sql` is the only migration, including library tables. Run
`npm.cmd run build` and `npm.cmd run migrate` against a newly created database.
The runner transaction, exclusive migration lock and checksum ledger make repeated
runs safe. Asset preparation removes obsolete packaged SQL files before copying
only versioned migrations.

With SQL and `APP_KEY_PEPPER` configured, the server hydrates app keys/settings
before listening; failed hydration fails startup rather than serving an unusable
app API. Without SQL configuration the local static/login shell still starts.
A syntactically valid unknown key can trigger one coalesced reload per 30 seconds
(including failed attempts). Missing/malformed keys and known revoked keys never
trigger SQL. Known-key status stays memory-only; ordinary app requests refresh
snapshots after ten minutes. Manual admin refresh remains available, not required
after restart.

### Personal data and retention

Both transports support:

| Method and relative path | Request | Response |
| --- | --- | --- |
| `GET /me/export` | No body | JSON attachment: `exportedAt`, `user`, `account`, `memberships`, `ownedClubs`, `sessions`, `webSessions`, `refreshTokens`, `auditEvents` |
| `DELETE /me` | `{ "confirmation": "DELETE" }`, `If-Match: "<user.version>"` from `GET /me` | `204`, no body |
| `GET /library/metadata` | No body | `{ version, workoutCount, movementCount, sourceHash, updatedAt }` |

App paths start with `/api/app/v1`; all three require `X-OT-App-Key`,
`X-OT-App-Version` and `Authorization: Bearer <accessToken>`. Web paths start with
`/api/web/v1`, use the opaque session cookie, and deletion additionally requires
exact same-origin `Origin` and session-bound `X-CSRF-Token`. Members can use these
account endpoints. Export/delete remain available for forced-password-change
accounts. Export never contains password hashes, token hashes/plaintext tokens or
CSRF secrets and is served `private, no-store` with a JSON download filename.
It covers server-held personal records, not Android offline-only training data.

Deletion is transactional: remove memberships, ownership links, sessions and every
refresh token; anonymize audit user references; hard-delete the user. Existing
bearer tokens immediately fail SQL authorization. Club records/programming remain
club-owned (there is no per-user workout authorship in this schema); admins can
reassign orphaned clubs. The EN/ES account panel downloads JSON and requires typing
`DELETE` before permanent deletion; the web session is cleared on success.

After building, schedule `npm.cmd run purge-retention` daily in the operational
scheduler. This is an explicit SQL CLI command, **not an automatically installed
background job**. It removes expired/revoked sessions and related refresh tokens,
expired refresh tokens, and old audit rows. Configurable positive day counts:

- `RETENTION_AUDIT_DAYS=90`.
- `RETENTION_NEVER_LOGGED_IN_DAYS=30`: member accounts never successfully signed in.
- `RETENTION_STALE_ACCOUNT_DAYS=730`: members whose last successful sign-in is older.

This username/password product has no email-verification state; never-signed-in
accounts are its abandoned-account retention cohort. Admin/club-owner accounts
are excluded from automatic stale-account deletion. Retention uses the same
transactional erasure routine as self-service deletion.

### Library import and moderation

Run `npm.cmd run import-library` after building/migrating, or as a web admin call
`POST /api/web/v1/admin/library/import` with `{}` and cookie/Origin/CSRF. The command
reads packaged `dist/data/workout-library.json` (copied from the canonical source),
validates every workout, upserts workout/movement JSON by stable ID, removes stale
canonical IDs and records the exact source SHA256, source version (hash fallback),
counts and import timestamp. Unchanged imports preserve the metadata timestamp.
Metadata returns `503 LIBRARY_NOT_IMPORTED` until the first import. The static
library picker continues using the packaged canonical JSON; SQL metadata describes
the last successful SQL import.

Existing WOD moderation states are `DRAFT`, `SCHEDULED`, `PUBLISHED` (no submitted
state). Admin `GET /api/web/v1/admin/wods/pending` lists up to 100 drafts;
`POST /api/web/v1/admin/wods/approve` accepts
`{ "items": [{ "id": "<uuid>", "version": "<rowversion-base64>" }] }`
(1–100 unique IDs), validates each prescription and publishes all atomically.
Missing/stale/non-draft rows fail the entire batch; response is `{ "approved": N }`.
The admin Library approval tab offers selection, confirmation and import actions.
Tests and picker wording derive from the loaded library, without fixed seed IDs
or benchmark counts.

`npm.cmd run generate:openapi` now writes this package's `openapi.yaml` (61
operations); it intentionally does not overwrite the separate `contracts/` tree.
Local validation: typecheck, 37 server + 25 client + 7 tooling tests, production
build. Real SQL integration remains a separate mandatory lane; missing
`SQL_TEST_*` prerequisites fail explicitly rather than silently skipping. That
lane now covers baseline repeatability, import idempotency, export/erasure and
retention in addition to transport/session behavior.

Still open: operational retention scheduling and the 48-hour cost/availability
observation. The real SQL lane passed (1/1) against local SQL Server 2025.

## Azure deployment — 2026-10-23

Deployed from `infra/main.bicep` into `rg-opentrainingplus` (subscription
Visual Studio Enterprise):

| Resource | Name | Region |
|---|---|---|
| App Service plan (Linux F1) | `plan-opentrainingplus-myc54bm7r6-r2` | westeurope |
| Web App (Node 24, system MI) | `app-opentrainingplus-myc54bm7r6-r2` | westeurope |
| SQL server (Entra-only admin) | `sql-opentrainingplus-kl7w3lb5a3` | northeurope |
| Database (GP_S_Gen5 free offer, AutoPause) | `opentrainingplus` | northeurope |
| Budget | `opentrainingplus-monthly-eur` (EUR 5) | — |

URL: <https://app-opentrainingplus-myc54bm7r6-r2.azurewebsites.net>

Region notes: North Europe has 0 F1 quota in this subscription; Spain Central does
not support the SQL free-limit offer; West Europe restricts new SQL servers. Hence
`sqlLocation=northeurope` (new optional template parameter; when it differs from
`location` the SQL server name gets a region-specific suffix).

Operator sequence used (secrets generated at deploy time and kept outside the repo):

1. `az deployment group create -g rg-opentrainingplus -f infra/main.bicep -p @<params> -p sqlLocation=northeurope`.
   The SQL firewall lists the operator IP plus every `possibleOutboundIpAddresses`
   of the Web App (no Allow-Azure-Services wildcard).
2. As the Entra SQL admin: `CREATE USER [app-opentrainingplus-…] FROM EXTERNAL PROVIDER`
   with `db_datareader` + `db_datawriter` only (DDL stays with the operator).
3. `SQL_AUTHENTICATION=access-token SQL_ACCESS_TOKEN=$(az account get-access-token --resource https://database.windows.net/ …)`
   then `node dist/server/cli.js migrate`, `import-library` and `create-admin`.
4. Package: without Linux CI, stage `dist` + `package*.json`, run
   `npm ci --omit=dev --os=linux --cpu=x64 --libc=glibc` (installs Linux sharp/argon2
   binaries on Windows) and zip with forward-slash entry names; then
   `az webapp deploy --type zip`. `npm run package` on Linux CI remains the preferred path.
5. Sample data (disposable): `OTP_BASE_URL=… OTP_ADMIN_USERNAME=… OTP_ADMIN_PASSWORD=…
   OTP_SAMPLE_CREDENTIALS_FILE=<outside repo> node scripts/sample-data.mjs` creates an
   Android app key, two clubs with owners, eight published WODs per club from the
   library (past 3 days to 4 days ahead) and four members (three approved, one pending).
   All passwords are random; the admin's forced password change is performed and the
   final credentials are written only to the credentials file.

F1 caveat: crash/restart loops exhaust the F1 quota and App Service then stops the
site (`QuotaExceeded`, Kudu included) until midnight UTC. The first web app hit this
after a corrupt ZIP left `wwwroot` empty, so the web tier was replaced with
`webRevision=-r2` (SQL untouched; old contained user dropped, new MI user created).
To avoid repeating it, before the first ZIP deploy of a new web app: allow its
outbound IPs in the SQL firewall, create its contained user, wake the serverless
database (first connection after auto-pause can be slow; connection timeout is now 60 s),
then deploy immediately.

Verified 2026-10-23: SPA 200; admin/owner web login; library metadata 61 workouts /
66 movements; Android app-key status 200; member login and today's club WOD.

## Connected Android releases

The deployment lane is GitHub Actions:
[`Connected web and Android release`](../../.github/workflows/release.yml).
Run it manually from the repository's **Actions** tab on `main` or `master`.
Other refs are rejected; pull requests cannot trigger it. Production runs are
serialized without cancelling an in-flight deployment. Existing Android debug
CI remains offline verification, not a deployment.

Configure the GitHub **production** environment before the first run:

- Restrict deployment branches to protected `main`/`master` and configure required
  reviewers where the repository plan supports them. Do not permit untrusted
  workflow changes on deployment branches.
- Use an Azure workload-federated identity with issuer
  `https://token.actions.githubusercontent.com`, audience `api://AzureADTokenExchange`
  and subject `repo:progarex/THTraningPlus:environment:production`. No Azure client
  secret or publish profile is used.
- Environment variables: `AZURE_CLIENT_ID`, `AZURE_TENANT_ID`,
  `AZURE_SUBSCRIPTION_ID`, `ANDROID_KEY_ALIAS`. Optional `AZURE_RESOURCE_GROUP`
  and `AZURE_WEB_APP` default to the existing `rg-opentrainingplus` and
  `app-opentrainingplus-myc54bm7r6-r2`.
- Environment secrets: `ANDROID_KEYSTORE_BASE64` (base64 of the existing signing
  keystore), `ANDROID_STORE_PASSWORD`, `ANDROID_KEY_PASSWORD`. Back up the signing
  identity: later Android updates must use the same signing key. Do not paste
  secrets into workflow YAML or commit the keystore. The disposable CI SQL
  password is generated and masked per run, not a production database secret.
- Access to the existing web app deployment/configuration and SQL server firewall
  operations for the federated identity. Scope Azure RBAC to these resources,
  not subscription Owner. No paid plan or new resource group is created.
- A contained Azure SQL user for that federated operator with `SELECT, INSERT` on
  `dbo.AppKeys` (not database owner). Bootstrap migrations remain a separate DBA task.

Set the workflow's `ANDROID_VERSION` together with the Android app's version.
Increase Android `versionCode` for each distributed update. A run label includes
the GitHub run ID and attempt; reruns generate a new key, not an implicit rotation.
At the two-active-key limit, deliberately retire an unsupported release in the
admin UI before running again. The lane never automatically revokes supported
installed builds. The obsolete Azure DevOps release YAML has been removed;
the historical `azure-pipelines.singleapp.yml` remains verification-only.

Release order: real-SQL/web verification and Linux package -> web deployment ->
read the actual `defaultHostName` -> generate an Android key -> build/sign APK and
AAB with that key and `/api/app/v1` URL -> register the exact key -> verify `/status`
with it -> publish the signed artifact and public release manifest. Pull requests
and ordinary offline verification builds do not register production keys.
The release lane verifies the APK signature and checks the compiled DEX for the
exact configured endpoint/key before registration; the web ZIP/checksum is
published alongside the Android artifact for reproducible rollback.

The workflow obtains a short-lived Entra SQL token and the server pepper through
its Azure authorization, masks them, and temporarily allows only its public IPv4
for registration. An `always()` step removes the named firewall rule even if
registration fails; cleanup failure prevents publication. Another `always()` step
removes the private build config and decoded keystore. Ephemeral GitHub-hosted
runners are required; forced runner termination can bypass cleanup, so remove any
orphan `github-release-<runId>-<attempt>` firewall rule after a cancelled/lost run.
Raw keys, tokens, signing passwords and pepper are never published as artifacts.
The embedded Android key is extractable; user authorization is still mandatory.
Gradle caching is disabled for the connected lane to avoid retaining generated
build identities in shared caches.

Only after backend acceptance and firewall cleanup does **Actions > run >
Artifacts** contain `verified-web-android-release-<runId>-<attempt>`: signed APK,
AAB, public release manifest, Android checksums, Linux web ZIP and its checksum.
This is a workflow artifact, not an automatic Play Store or GitHub Release upload.
No hosted run is implied by local workflow tests; the workflow must be committed/
pushed and the protected environment/OIDC/signing configuration supplied first.

Configured for `progarex/THTraningPlus` on 2026-10-23:

- GitHub `production` environment, with deployment branches limited to
  `main`/`master`; all six variables and three encrypted signing secrets above.
  The existing local Android signing identity was reused, not replaced.
- Azure identity `id-opentrainingplus-github-release`, with the exact production
  environment OIDC subject above. Website Contributor is scoped to the existing
  web app. Custom role `OpenTrainingPlus GitHub SQL Firewall` is scoped to the
  existing SQL server and allows only server read and firewall-rule read/write/
  delete; it cannot delete the server or alter databases.
- SQL external user `github-opentrainingplus-release` maps to that identity and
  has only `SELECT, INSERT` on `dbo.AppKeys`; its locking query was verified using
  SQL impersonation. Temporary bootstrap firewall access was removed.
- GitHub rejected required-reviewer protection with HTTP 422 because the current
  repository billing plan does not support it. No billing upgrade was made.
  Manual dispatch and the main/master environment/workflow restrictions apply;
  a mandatory second-person approval is **not** configured.

The workflow and current app changes remain uncommitted/unpushed. No GitHub
deployment has run, so federated token exchange from an actual runner is not yet
runtime acceptance. Both production key slots are currently occupied: explicitly
retire an unsupported release before generating another one.

`node scripts/android-release.mjs` generates one 32-byte random build key plus
validated release metadata. Inputs: `OTP_WEB_ORIGIN`, `OTP_ANDROID_VERSION`,
`OTP_ENVIRONMENT`, `OTP_BUILD_ID`, `OTP_RELEASE_CONFIG_FILE` (private), and
`OTP_RELEASE_MANIFEST_FILE` (public). It refuses to overwrite a private key file.
The local release signing/configuration files are kept outside the repository.

Register a supplied key with `node dist/server/cli.js register-app-key`, setting
`OTPLUS_APP_KEY_LABEL`, `OTPLUS_APP_KEY` and operator SQL/pepper configuration.
Both `POST /api/web/v1/admin/app-keys/register` and the original
`POST /api/web/v1/admin/app-keys` now require `{label,key}` and return metadata only.
The web UI is manual registration/revocation, not key generation. SQL stores only
the HMAC digest. Registration is idempotent for the same key/label; revoked keys
cannot be reactivated. Two supported release keys may coexist. A third registration
fails explicitly: retire an unsupported release deliberately, never revoke an
installed release automatically on every CI run.
Operator registration is out of process, so verification allows the existing
30-second unknown-key cache throttle to expire (at most two 31-second waits).
Other authorization/version errors fail immediately; failed acceptance never
publishes the Android artifact.

Web directory regression: the browser sent `query=` on initial Clubs/Owners loads,
which returned empty SQL result sets even with existing rows. The shared directory
schema now trims searches and normalizes blanks to no filter. Real-SQL tests cover
empty/whitespace/named searches; browser checks confirmed initial lists and clearing
a search. Owner bodyless POST actions now send `{}` as their schemas require.

Club logos can be downloaded through both authenticated transports; the missing
web-session read route is now present. Owner uploads retain WebP decoding, byte and
dimension limits, ownership checks and row-version protection. Live sample owners
successfully uploaded/read their logos without changing user-created clubs.

Migration `002_username_hyphens.sql` corrects both SQL username/club-handle
constraints: SQL Server needs the literal hyphen first in the negated LIKE set.
The former trailing-hyphen pattern rejected valid API usernames such as
`integration-native-a1`, surfacing registration as a dependency error. Apply
versioned migrations with the DBA operator before activating a release that
needs schema changes; the registration-only CI operator deliberately cannot
alter schema. The original baseline checksum and existing accounts are preserved.
Real-SQL tests cover registration and join requests with hyphens/underscores,
and rejection of characters outside the supported alphabet.
