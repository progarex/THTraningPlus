# Online API implementation handoff

Date: 2026-10-22. Implementation scope: `backend\azure` only, plus this handoff.
Native Android files, authoritative contracts, infrastructure, deployed resources,
seed data and identity registrations were not modified by the API implementer.

## PAUSED — superseded by new P0 architecture mission

The lead has paused this Functions implementation in favor of **P0 discovery/design
only** for a pure SPA, configuration-only Data API Builder on scale-to-zero
Container Apps, and SQL RLS/procedures. The historical implementation/deployment
instructions below are preserved as prior-stack evidence, **not authorization to
continue implementation or deployment**. No existing work was reverted.
No cloud/SQL actions were performed by this implementer.

The last atomic source edit persisted, but **was not built, tested, published or
deployed before the pause**:

- `src/Clubs.Api/BuildIdentity.cs`: cached SHA-256 of the actual API assembly file;
  `/meta` adds optional uppercase `buildId` without SQL or identity calls. File
  access failure omits the field rather than claiming a fingerprint.
- `Api.cs`, `DependencyDiagnostics.cs`, `SqlStore.cs`: final SQL exception boundary
  and disposal diagnostics, plus a default-off, once-per-process SQL-free logging
  probe controlled by `SafeDependencyDiagnosticsProbeEnabled=true`.
- `operations/safe_dependency_diagnostics.kql`: allows the added boundary/disposal
  stages. New `operations/safe_dependency_probe.kql` projects only timestamp,
  invocation GUID and assembly fingerprint.
- No additional tests were added for that final edit. Do not treat earlier
  successful test/publish results as validating it. The published output has not
  been refreshed for these changes.

Latest parent-reported live state remains `/meta` 200, anonymous `/me` 401, public
SQL-backed `/clubs` 503, registration unsuccessful, and diagnostic queries yielding
zero rows. No live root cause or recovery is claimed. The source trace excludes
subject digest/protected authorization locking on public club listing; absent SQL
or cursor configuration uses distinct error codes. SQL open/query/commit and
recognized connection dependency failures map to the generic dependency 503;
disposal/final-boundary logging gaps motivated the unvalidated last edit.

Any future work must follow the lead's new bounded P0 assignment. No Azure changes
outside `rg-opentrainingplus-dev`; Entra/outside changes are human-run only;
deletion requires written, itemized approval. No new cloud operation, configuration
switch or deployment is authorized by this historical handoff.

## Latest identity decision

The user now requires username/password access **without creating a new tenant**.
ADR 0016 is now implemented: POST `/auth/register`, `/auth/login`, `/auth/logout`,
using the supported ASP.NET Core Identity V3 PBKDF2-HMAC-SHA512 password hasher
with 210,000 iterations, salted hashes and rehash upgrades. Registration requires
12–128 password characters without trimming/normalization/composition rules,
a trimmed/lowercased 3–32 ASCII username and display name. Signup creates a
normal user, never the first administrator or an owner; client privilege fields
are rejected. Email is not required or inferred to be verified.

Responses contain exactly `accessToken`, `tokenType: Bearer`, `expiresAt`,
`userId`, `username`. Tokens are random 256-bit opaque base64url strings; only
their SHA-256 hashes are stored in SQL. Sessions expire after one hour and are
checked with current database user status/roles inside every protected
transaction, including cache/replay paths. Logout revokes the SQL session even
for a disabled user. Passwords/tokens never enter audit or idempotency receipts.

**Deployment now:** apply `001_clubs_schema.sql`, `002_runtime_permissions.sql`,
then **`backend\azure\migrations\003_password_auth.sql`**. Set
**`AuthenticationMode=password`**, **`CLUBS_API_ENABLED=true`**,
`ClubsSqlConnectionString`, `ClubsEnvironment` and `CursorSigningKey`.
Keep External ID settings unset; `SubjectDigestKey` is not needed in password
mode. Defaults remain explicitly disabled. Configured password mode with no
bearer returns **401**, before SQL; unconfigured/disabled authentication returns
`503 AUTH_NOT_CONFIGURED`. No tenant, workforce substitution, JWT signing secret,
default password, administrator header or public bootstrap route is used.

### Persistent public SQL 503: provider packaging correction and safe diagnostics

The parent reported `/meta` 200, anonymous `/me` 401 and persistent
`/clubs?limit=25` 503 after successful live schema/role checks. Read-only code
inspection found a concrete missing runtime dependency:
**SqlClient 7.x separates Entra/managed-identity authentication into
`Microsoft.Data.SqlClient.Extensions.Azure`**. The installed SqlClient 7.1.1
README explicitly requires this package for `Authentication=Active Directory
Managed Identity`; the initial API referenced only the base driver.
The API project now pins **both packages at 7.1.1**. Offline tests verify that
the MI/MSI providers are discovered and supported, **without token acquisition,
credential-store inspection, SQL connections or Azure access**.

The release publish has been regenerated and verified to contain
`Microsoft.Data.SqlClient.Extensions.Azure.dll`, `Azure.Identity.dll`,
`Microsoft.Identity.Client.dll`, and a `Clubs.Api.deps.json` dependency entry for
the extension. Parent must redeploy the freshly regenerated
`backend\azure\publish` contents. **No migration, SQL grant, tenant, connection
string, auth-mode change or credential fallback is required by this correction.**
It is the leading explanation for the reported pattern, not a claim that the
live HTTP dependency has already recovered. The parent must repeat the actual
HTTP request after deployment before marking the blocker resolved.

For remaining failures, warning console event **2101 / SqlDependencyFailure**
in category `OpenTraining.Clubs.Api.DependencyDiagnostics` emits **only**:
validated invocation GUID/`TraceId`, fixed stage/kind enums, numeric SQL
number/state/class, numeric HResult, fixed inner-kind/numeric inner-HResult and
numeric HTTP/socket status when available. It never passes an Exception object
to ILogger and never emits exception messages, stacks, Data, SQL text, parameters,
URLs, usernames, passwords, tokens, connection strings or provider response text.
Request/dependency auto-collection remains disabled. Logging is explicitly
Warning, single-line and without scopes; public errors remain sanitized 503.
Warnings are directed to stderr as well as the worker's structured logger so
the host's default Warning threshold need not be relaxed to expose them.
Known non-SQL credential/transport failures during connection setup also fail
closed as 503; unrelated exceptions are not broadly reclassified.

Parent's bounded next diagnostic branch:

- `Stage=ConnectionOpen`, credential/authentication kind, SQL number 0 or
  HTTP 400/401/403: inspect the approved function MI/provider configuration and
  Azure-side access using the parent's tools; never substitute a workforce
  login, CLI credentials or application admin header.
- SQL number 18456/4060/40615: independently verify exact runtime principal,
  database mapping and network/firewall configuration, without printing identities
  or connection strings in the API log.
- SQL number -2/40613/40197: investigate connection timeout/waking/transient SQL
  dependency behavior. Do not return an empty authorized success.
- `Stage=Query` with 102/207/208: investigate API SQL syntax/schema binding;
  229 indicates denied object permissions. The public query uses only
  `app.Clubs`, parameterized filters and ordered OFFSET/FETCH; it does not query
  users, audit or the protected authorization lock. Broad app SELECT grants and
  successful schema checks make these less likely, but only a live error number
  or successful deployed request distinguishes them.

Search the approved console/trace sink for the **new response's** trace GUID and
`SQL dependency failure`; the previous trace has no retroactive diagnostics.
Do not enable raw exception/request/dependency collection to troubleshoot.
The implementer has not run Azure or SQL operations during this investigation.
Parent-reported aggregate failed-connection code 40613 is not attributed to the
API's specific trace and may include earlier operator wake attempts. Connection
timeout 15 seconds, serverless/free-quota behavior, retries and hard-stop settings
are unchanged by this patch. Live correlation, not aggregate metrics or a longer
timeout, must establish the actual failure.

#### Retrieving event 2101 when host filtering suppressed it

Microsoft's [Functions monitoring category documentation](https://learn.microsoft.com/en-us/azure/azure-functions/configure-monitoring#configure-categories)
assigns forwarded user logs to `Function.<FUNCTION_NAME>.User`, and its
[log-level rules](https://learn.microsoft.com/en-us/azure/azure-functions/configure-monitoring#configure-log-levels)
prefer the most specific matching category. The existing broad `Function=None`
can therefore discard this warning even though the original ILogger category
has a Warning rule. A deployed default `Error` also drops warnings where no
specific rule wins. The earlier assumption that the original type-name rule
alone guaranteed host ingestion was incorrect.

For a bounded diagnostic window, parent can add these **application settings**
to the function app (not the web client; no new deployment/SQL grant required):

| Exact application-setting key | Temporary value |
| --- | --- |
| `AzureFunctionsJobHost__logging__logLevel__Function.ClubsV1.User` | `Warning` |
| `AzureFunctionsJobHost__logging__applicationInsights__samplingSettings__excludedTypes` | append `Trace` to the existing semicolon-separated value; if absent use `Trace` |

Keep `Function=None`, `Host.Results=None`, `Host.Aggregator=None`, dependency
tracking disabled and HTTP extended collection disabled. Do **not** change
`Function`/`default` to Information/Debug/Trace, enable SQL command collection,
or attach raw exception objects. The application source currently has exactly
one ILogger call: the fixed event-2101 allowlisted diagnostic; enabling this
function's User **Warning** category exposes that call, not request/body logging.
The Trace sampling exclusion prevents the existing one-item/second sampling
ceiling from randomly dropping this bounded investigation's warning. Preserve
any existing excluded types rather than overwriting them.

The host setting change restarts/reloads the function. Verify, using **nonsecret
predicates only**, that host Application Insights configuration is present and
targets the intended component: `APPLICATIONINSIGHTS_CONNECTION_STRING` or the
supported host instrumentation-key configuration. If Entra-only telemetry
ingestion was separately enforced, parent must verify its approved identity/
ingestion configuration; do not print keys/connection strings or add a different
credential. This app currently forwards logs through the host; it does not
register a direct worker Application Insights exporter.

Then issue **one fresh** bounded `/clubs?limit=25` request and retain only its
returned traceId/time. Previously filtered events cannot be recovered. Allow
normal ingestion delay, then run
`backend\azure\operations\safe_dependency_diagnostics.kql` in the **Application
Insights component's Logs context**. Set its `targetTraceId` to the **new**
response GUID, or leave empty to list recent diagnostics. It filters the fixed
message marker, validates stage/kind and projects only GUID/enum/numeric fields;
it does not select raw message, dimensions, exception details or URLs.
The response GUID is the invocation identifier embedded in the safe message;
it need not equal Application Insights `operation_Id`, so do not filter only
on `operation_Id`.

Live query syntax correction: the original query used reserved KQL identifier
`kind` and the parent's execution rejected it with SYN0002. The persisted query
now uses `failureKind` consistently in extend/filter/project. An offline guard
rejects the old bare identifier and raw-message projection; it is not a claim
that the corrected query has been executed against Azure by the implementer.

In a **Log Analytics workspace** context, use `AppTraces` instead of `traces`
and substitute `TimeGenerated` for `timestamp`, `Message` for `message` in that
same query. Zero rows in the wrong component/table are not proof of no failure.
If a `FunctionAppLogs` diagnostic sink was **already configured**, use that
existing sink with its `Message`/`TimeGenerated` fields and the same projection;
the host filter affects these sinks too. Do not create/enable broad diagnostic
exports or request/exception tables merely to find this single allowlisted event.

If still absent, separately verify the nonsecret host-category override,
Application Insights target/ingestion configuration and deployment content; do
not conclude that 503 is SQL wake/free quota from metrics alone. Remove the
temporary User-category override and restore the previous excludedTypes after
capturing the numeric root-cause evidence. No Azure/config/SQL change or live
ingestion verification was performed by the API implementer.

Durable lockout applies after five failures within 15 minutes, for 15 minutes.
Unknown, wrong-password, locked and disabled accounts get the same
`401 INVALID_CREDENTIALS`, with an equivalent-cost dummy verification when no
eligible hash can be checked. Durable quotas shared across worker instances
limit login to 60/minute globally and 30/15 minutes per normalized username;
registration to 10/hour globally and 3/hour per normalized username.
Unknown usernames have digest-keyed attempt state too. Failed-attempt counters
commit before returning errors. The isolated HTTP transport has no trustworthy
socket client address: **all forwarded/IP headers are ignored** and conservative
global admission substitutes for per-IP quotas. This accepted limitation is not
claimed to be true per-IP rate limiting.

Operator bootstrap is separately provided in
`backend\azure\operations\bootstrap_platform_admin.sql`: in a CONTROL DATABASE
operator connection, parameterize `sp_set_session_context` with
`BootstrapUserId=<the exact registered UserId>` and
`OperatorAuditId=<separately recorded opaque operator UUID>`, then execute the
script in that same connection. It verifies the active password account, takes
the authorization lock, promotes only that UserId and appends a safe audit entry.
No username/password is embedded in the script; it is not an HTTP endpoint.

After live testing, execute
`backend\azure\operations\cleanup_integration_account.sql` in the same CONTROL
DATABASE operator context with the exact `BootstrapUserId` and `OperatorAuditId`.
It refuses any account unless its exact binary-compared display name is
`Development integration account`, normalized username starts `integration-`,
and it is an ACTIVE/DISABLED PASSWORD account. Under the authorization lock it
disables the account, clears its platform-admin flag, revokes **all** unrevoked
SQL sessions (including expired ones) and appends an allowlisted operator audit
entry. Reruns are safe. It does not delete clubs, memberships, ownership or other
data. This deliberate operator cleanup does not enforce the HTTP API's
last-active-admin safeguard; verify the API's expected `409 LAST_ADMIN` first.
It returns only the scoped UserId and change/session counts, never credentials.

Optional read-only operator proof:
`backend\azure\operations\verify_password_storage.sql` returns aggregate counts
for Identity V3 PBKDF2-SHA512 headers/iterations/salt/subkey, 32-byte session hashes
and one-hour expiry bounds, null external identities for password users, expected
column definitions and absence of plaintext credential columns. Expected invalid
counts are zero; `verifiedHashColumnDefinitions` is two. It never returns hash,
token, password, username or display-name values. Columns being verified are
`app.PasswordCredentials.PasswordHash` (`nvarchar(512)`) and
`app.PasswordSessions.TokenHash` (`binary(32)`), with
`UserId/CreatedAt/ExpiresAt/RevokedAt` in the latter table.

## Buildable deliverable and entrypoint

- Functions 4, .NET 10 isolated worker, output assembly `Clubs.Api.dll`.
- Project: `backend\azure\src\Clubs.Api\Clubs.Api.csproj`.
- Root namespace: `OpenTraining.Clubs.Api`.
- Worker startup: `backend\azure\src\Clubs.Api\Program.cs`.
- Function: `ClubsV1`, entrypoint
  `OpenTraining.Clubs.Api.ApiFunction.Run`, HTTP route `api/v1/{*path}`.
- The HTTP trigger's Functions `Anonymous` transport setting is intentional:
  function keys are **not** user authentication. `IdentityMiddleware` performs
  bearer authentication before every protected invocation. Only POST
  `/auth/register`, POST `/auth/login`, GET `/meta`, GET `/clubs`, and public
  listed GET `/clubs/{id}` skip session authentication.
  An Authorization header on a club detail request selects the authenticated
  path, never a public fallback on invalid credentials.
- Project content links the actual root `contracts\workout.schema.json` and
  `assets\opentraining_workout_library.json`; it does not invent a replacement
  workout DTO/schema. Published assets are under `contracts` in the package.
  Domain checks use Android's format/score rules and canonical movement keys,
  including movement-measure consistency and required scoring rounds/reps.

Commands from repository root, using only the restored local SDK:

```powershell
$dotnet = 'C:\Users\CristianLiberona\.dotnet\dotnet.exe'
$env:DOTNET_CLI_HOME = "$PWD\backend\azure\.cli"
$env:NUGET_PACKAGES = "$PWD\backend\azure\.nuget"
$env:DOTNET_CLI_TELEMETRY_OPTOUT = '1'
& $dotnet build backend\azure\src\Clubs.Api\Clubs.Api.csproj --nologo
& $dotnet test backend\azure\tests\Clubs.Api.Tests\Clubs.Api.Tests.csproj --nologo
& $dotnet publish backend\azure\src\Clubs.Api\Clubs.Api.csproj -c Release -o backend\azure\publish --nologo
```

`global.json` selects SDK 10.0.402 with latest-patch roll-forward. Publish the
**contents** of `backend\azure\publish`, not its parent folder. Verified output
includes `functions.metadata`, `worker.config.json`, `host.json`,
`Clubs.Api.dll` and both linked canonical assets. No cloud publish was performed.
An explicit patched `System.Security.Cryptography.Pkcs` reference resolves the
NuGet advisory reported on the initial transitive dependency; audit warnings
remain errors rather than being suppressed.

## Implemented SQL-backed operations

- Public SQL-free `/meta`; listed ACTIVE club directory and detail.
- `/me` with password-session current-user lookup (no fake External ID or JIT
  for password users); own memberships,
  owned clubs, favourite selection/explicit clearing, leave/cancel, and
  favourite-club local-date published WOD tracks.
- Administrator club list/create/edit/archive/reactivate; user list/detail and
  status/platform-role edit with last-active-admin protection; owner list/revoke;
  existing ACTIVE, independently verified-email user ownership grants; audit list.
  Ambiguous verified addresses cannot select a user. A missing verified target
  returns `INVITES_NOT_CONFIGURED`, not a fictitious queued invitation.
- Owner/admin profile edit; club request/member lists; username availability;
  membership request, approval, rejection/cooldown, removal. Normalization is
  trim + NFKC + invariant lowercase + exact ASCII username validation.
- Club WOD create/detail/date-window list/update/archive/publish/duplicate.
  Scheduled visibility is evaluated at server UTC, without a publication timer.
  Members cannot request drafts. Every child lookup includes its club ID.
- Opaque bounded HMAC pagination bound to actor, environment, route and filters.
  Current pagination uses an ordered offset, not an immutable snapshot;
  refresh when concurrent edits change the collection.

All mutations use SQL transactions. Successful POST outcomes, their audit entries,
and actor/operation/resource/environment-scoped 24-hour idempotency receipts commit
together. Request hashes include canonical JSON and `If-Match`; a different-body
or different-precondition replay is a 409. Replays are authorized again first.
Mandatory strong rowversion preconditions return 428/412. Public representations
support conditional GET. Private responses deliberately return fresh 200 responses
rather than private 304s, are `private, no-store`, and always reauthorize.

The v1 low-volume concurrency design acquires
`app.AuthorizationLock(Id=1)` with `UPDLOCK,HOLDLOCK` for every protected
transaction. ACTIVE user, administrator/owner/member relationships, mutation and
receipt replay are evaluated under that same cross-instance lock. This serializes
revocation against writes and first-favourite approval; it is intentionally
conservative, not a high-throughput design. Missing lock state fails closed.
SQL filtered indexes independently enforce username and active-user reservations.
SQL deadlock/outage exceptions produce retryable 503, never an empty success;
clients retry the entire request with its original idempotency key.

## Settings and safe unconfigured behavior

Copy `backend\azure\local.settings.example.json` to the API project as ignored
`local.settings.json` only when running an approved local host. No secrets are
included. Required host settings:

| Setting | Purpose |
| --- | --- |
| `FUNCTIONS_WORKER_RUNTIME=dotnet-isolated` | Functions worker selection |
| `FUNCTIONS_EXTENSION_VERSION=~4` | Cloud Functions host selection |
| `AzureWebJobsStorage` or approved identity-based host-storage settings | Functions host storage, parent-owned |
| `ClubsSqlConnectionString` | SQL endpoint/database with runtime MI authentication in Azure |
| `ClubsEnvironment` | Stable environment namespace for receipts/cursors |
| `CursorSigningKey` | Secret base64 random key, at least 32 decoded bytes |
| `AuthenticationMode=password` | Explicitly select the approved DB password/session authentication |
| `CLUBS_API_ENABLED=true` | Enable approved password-backed protected operations after migrations |
| `SubjectDigestKey` | Legacy External ID JIT suppression only; not required for password mode |

For Azure SQL use Entra managed identity, encryption and certificate validation,
for example `Server=tcp:<server>.database.windows.net,1433;Database=<database>;Authentication=Active Directory Managed Identity;Encrypt=True;TrustServerCertificate=False;Connection Timeout=15`.
Do not use SQL passwords or a deployment administrator as the runtime identity.
Missing SQL is explicit `DATABASE_NOT_CONFIGURED`; a waking/failed dependency
returns retryable `DEPENDENCY_UNAVAILABLE`. Only `/meta` is a SQL-free probe.
Missing pagination signing material fails visibly if another page is needed.

Preserved, **currently unused** External ID settings are `ExternalId__Authority`,
`ExternalId__Issuer`, `ExternalId__TenantId`, `ExternalId__Audience`,
`ExternalId__Scope`. They require an exact configured HTTPS `*.ciamlogin.com`
tenant-v2 authority/issuer, trusted discovery, RSA signature, lifetime,
tenant/object ID, API audience and delegated scope. Token roles do not authorize
application operations. No email is inferred to be verified from an access-token
claim; JIT users have nullable email, no privileges and a bounded display name.
Do not fill these settings given the latest no-new-tenant decision.
Legacy validation now additionally requires the explicit `external-id`
authentication mode and cannot accidentally replace password mode.

Host success/access/request/dependency telemetry is disabled to avoid collecting
username query strings or SQL parameters. No bodies, bearer tokens, usernames,
emails or exception/SQL parameter dumps are logged by application code. Audit is
an allowlisted action/entity/changed-field-name projection with an opaque
`ActorAuditId`; rosters omit contact addresses (`emailMasked=null`).
The deployer must also prevent raw query capture in independent platform,
proxy/access-log or diagnostic settings and validate that deployed behavior.

## Separate migrations and runtime permissions

Apply in order using the separate migration/operator identity; **never at worker
startup**, with no application endpoint exposing migrations:

1. `backend\azure\migrations\001_clubs_schema.sql`
2. `backend\azure\migrations\002_runtime_permissions.sql`
3. `backend\azure\migrations\003_password_auth.sql`

Scripts are transactionally versioned in `app.SchemaVersions` and rerunnable.
They create `app` operational tables and append-only `audit.Entries`, including
real unique filtered membership indexes, identity/slug/owner/receipt uniqueness,
rowversion, UTC timestamps, local SQL dates, change tombstones and durable
privacy/invite/outbox storage foundations. The latter tables do not imply that
their provider-dependent workflows are implemented.

`002` creates the **custom database role** `clubs_runtime`: app DML, audit
SELECT/INSERT, no audit UPDATE/DELETE and no DDL. The migration/suppression/lock
metadata have additional DML denials. The parent maps the function MI to a
contained database user and adds only `clubs_runtime`; no `db_owner`,
`db_datareader`, `db_datawriter` or SQL administrator role is required.
The role is not an application administrator identity. Initial application
administrator/verified-user/club seed is separately parent-owned.

Migration 003 is additive to existing data: it changes external identity columns
to nullable, replaces the old UNIQUE constraint with a filtered external-identity
index and enforces `AuthenticationKind`: password users have **all three
Issuer/TenantId/EntraObjectId fields NULL**, while preserved external users have
all populated. It creates `PasswordCredentials`, `PasswordSessions`,
`PasswordLoginAttempts` and `AuthRateLimitEvents`. Existing app-schema runtime
DML grants cover these tables without DDL or additional runtime grants.

### Live SQL retry correction

The parent verified migrations 001/002, the runtime MI's narrow role/append-only
audit/no-DDL behavior, and `verify_schema.sql` against actual Azure SQL.
The initial live migration 003 attempt failed SQL Server's batch compilation:
its CHECK constraint referenced the newly added `AuthenticationKind` column on
the existing `app.Users` table before the ALTER was executed. The two comparisons
are now compiled through `sys.sp_executesql` **after** the ADD statement. The
ledger and all DDL remain in one transaction, with explicit TRY/CATCH rollback
and no `GO` splitter requirement. Remaining new columns occur in their own CREATE
TABLE statements; none reference an added existing-table column in the outer
batch. Offline migration guards cover this shape but are not SQL-engine proof.
The parent must retry the corrected **same**
`backend\azure\migrations\003_password_auth.sql`, verify version 3 and rerun it
to establish idempotence. The API implementer has not run SQL or claimed that the
corrected migration succeeded on live SQL.

Subsequent parent report: live migration 003 **applied and reran successfully**.
The deployed API returned `/meta` 200 with clubs enabled. The parent's deployment
CLI reported a host-key fetch failure, but deployment status 4/active and HTTP
responses are the live evidence; this is not an API implementer deployment claim.
No SQL execution was performed by the API implementer, including the cleanup
and optional storage-proof scripts above; parent execution remains required.
Focused offline migration/operator-script guards: **4 passed, zero failed**.
These verify script shape and safety guards, not live SQL execution.

## Tests and actual verification boundary

The restored SDK has built and release-published the API with zero warnings/errors.
Baseline result was 43 passed/12 SQL skipped. Current password-auth result:
**71 passed, 16 explicitly skipped real-SQL tests, zero failed**, 87 total;
`dotnet publish -c Release` also succeeded with zero warnings/errors.
Unit tests exercise public SQL-free configuration, fail-closed protected/unconfigured
behavior, canonical validation, cursor binding/tampering, preconditions and real
cryptographic JWT validation/negative cases (issuer/audience/tenant/scope/signature,
expiry, app-only/ID tokens, missing object ID, malformed tokens and workforce
authority rejection). They do not prove live customer identity or host deployment.
Password tests additionally inspect the Identity V3 hash header/PRF/iteration
count, randomized salt, verification and old-hash upgrades; username/password
policy; token entropy/format/hash lookup; exact session response fields; explicit
mode gating and registration mass-assignment rejection. Two offline migration
guards cover deferred column binding and transaction/ledger structure; live SQL
retry remains separate evidence.

Real-SQL tests are in
`backend\azure\tests\Clubs.Api.Tests\SqlIntegrationTests.cs`. They explicitly skip
unless all three operator-supplied environment variables are present:

```powershell
$env:CLUBS_SQL_TEST_ALLOW_SCHEMA = 'true'
$env:CLUBS_TEST_SQL_MIGRATOR = '<separate migration connection>'
$env:CLUBS_TEST_SQL_RUNTIME = '<narrow runtime connection>'
& $dotnet test backend\azure\tests\Clubs.Api.Tests\Clubs.Api.Tests.csproj --filter FullyQualifiedName~SqlIntegrationTests
```

Both connections must target the same pre-created, dedicated `clubs_test_*`
database/server. The fixture reruns migrations twice and rejects an
overprivileged runtime connection. It creates random, isolated fixture IDs and
cleans those fixtures only. Do **not** point this fixture at the application dev
database or production. Use an approved SQL Server/Azure SQL test database with
existing tooling; no container, shared SQL tools or new cloud resources are
installed/provisioned by these tests.

Tests cover fresh authorization/revocation, replay/body conflict, race-winning
reservations and raw SQL uniqueness, first approval/favourite/explicit null,
cooldown, stale/missing preconditions, cross-club WODs, server-UTC schedule
visibility, favourite local-date tracks, archive/favourite cleanup and denied
runtime DDL/audit rewrite/suppression modification.
Password SQL tests additionally cover normal registration with nullable external
identity, hash-only persistence, login/logout, durable lockout and generic errors,
disabled-user logout, expiry, current-role mutation replay, real authenticated
club creation following explicit SQL fixture promotion and cross-instance
admission quotas. Generated fixture passwords/tokens stay in process memory and
are never written as account credentials.

For the actual development database, the parent can separately run the
nonpersistent transaction/rollback smoke script
`backend\azure\tests\sql\verify_schema.sql` as the migration/operator identity.
It verifies schema/index presence and actual SQL uniqueness, reservation release,
identity uniqueness, rowversion, local date, publication and receipt behavior.
Run `backend\azure\tests\sql\verify_runtime_permissions.sql` on a connection
authenticated **as the runtime principal**, not as dbo. Neither script was run
against cloud SQL by the API implementer. Do not turn skipped tests into SQL,
identity, Functions-host or Android E2E sign-off.

## Explicit remaining work and contract recommendations

- Username/password registration/login/logout and opaque SQL sessions are now
  implemented under ADR 0016. Password reset/recovery, password change, session
  listing/revoke-all UI, MFA and verified email remain outstanding; there is no
  false claim of third-party identity assurance or production security sign-off.
- GET `/me/export`, GET `/me/privacy`, DELETE `/me` return
  `503 PRIVACY_NOT_CONFIGURED` after identity validation, including for disabled
  subjects. They do not provision users, enqueue imaginary erasures or fake export.
  Durable erase/export/External ID deprovisioning/restore-suppression lifecycle,
  legal retention approval and operational purging remain outstanding.
- Owner invitation acceptance/revocation/delivery returns
  `503 INVITES_NOT_CONFIGURED`; there is no mail provider or verified-email
  acquisition policy. Existing grants and stored invitation status can be listed,
  but nothing claims a message was sent. Only independently verified existing
  users can be directly granted ownership.
- Logo upload/promotion returns `503 LOGO_STORAGE_NOT_CONFIGURED`; non-null
  `logoBlobId` writes are not accepted. No SAS or fake public URL is generated.
- WOD pagination supports full refresh, not delta synchronization. No delta token
  is issued (`deltaCursor=null`); supplied delta requests return
  `400 CURSOR_EXPIRED`, requiring a full authorized refresh. Tombstones are stored
  for a future correctly bound incremental feed; they are not a completed feed.
- Parent-only OpenAPI recommendation: make favourite-club `clubId` nullable,
  matching the specified explicit-null invariant; implementation supports null.
  Add stable not-configured codes and `UNIQUENESS_CONFLICT`,
  `AMBIGUOUS_VERIFIED_EMAIL`, `INVALID_TRANSITION`, `INVALID_TIME_ZONE`,
  `INVALID_DATE_RANGE`, `INVALID_PUBLISH_TIME`, `INVALID_WORKOUT`,
  `USER_NOT_PROVISIONED`, `CURSOR_SIGNING_NOT_CONFIGURED`, `JIT_NOT_CONFIGURED`
  to the documented error vocabulary. Do not relax auth to align a UI demo.
- Public coarse abuse controls, exact deployed CORS/telemetry verification,
  live SQL/runtime permission evidence, Functions-host HTTP tests, password-auth
  deployed password-auth matrix, operational retention/purge/restore drills, full delta/privacy/invite/
  logo workflows, load/cost measurements and Android account-isolated integration
  are not established by this bounded backend delivery.
