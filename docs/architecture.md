# Online platform architecture

Role: Tech Lead. Status: P0 design, not deployed architecture.

```mermaid
flowchart LR
  Admin["React SPA / SWA Free"] -->|MSAL PKCE| ID["External ID customer tenant"]
  Android["Existing native Android"] -->|MSAL PKCE, optional link| ID
  Admin -->|API bearer token| API["Standalone Functions 4 / .NET 10 isolated"]
  Android -->|API bearer token| API
  API -->|MI, no password; current authorization| SQL["Azure SQL serverless free offer"]
  API -->|MI / restricted SAS| Blob["Private logos / LRS"]
  API -->|Redacted, sampled| Monitor["Workspace App Insights"]
  CI["Azure DevOps OIDC"] -->|Separate migration identity| SQL
  CI -->|Reviewed infrastructure deployment| API
  Android --> Local["Independent local profile, Room, GPS, results"]
```

## Trust and failure boundaries

Customer tokens never authenticate to SQL. Resource identities and migration
permissions belong to the workforce tenant. Runtime cannot migrate schema,
bootstrap administrators or rewrite audit history. SQL connectivity uses managed
identity, encryption and `Pooling=false`; connections are short-lived/disposed.

Public directory responses contain only currently public profile fields.
Membership overlays, contact fields and WODs are never shared-cache responses.
Protected endpoints validate identity and consult SQL before any success,
conditional response or receipt replay. An unavailable DB returns a retryable
RFC 7807 `503`, not an empty feed or cached authorization decision.

Cold-start policy: cap each API SQL connect/retry attempt group to 20 seconds,
with cancellation and transient-only retry; return `503 SERVICE_WAKING` with
`Retry-After: 15` when appropriate. Clients back off with jitter, retain visible
offline data and stop foreground automatic retries after two minutes. Monthly
quota exhaustion is `503 SERVICE_QUOTA_EXHAUSTED`, not endless waking retries.
Exact driver/host timeouts must be tested in P1/P3 before claiming these bounds.

## Android integration boundary

Linking MSAL augments the mandatory local profile; it does not replace it.
No result, route, PR or personal workout upload endpoint exists. New online cache
tables/migrations must be additive. Account keys are trusted issuer/tenant + oid.

WorkManager jobs, cache rows, cursors and pending mutations carry this key.
Verify it before token acquisition, sending, and transactional cache commit;
discard late responses after switch/logout. Cancel old work and clear private
online caches on logout; never delete local training or imported WOD copies.

Never-signed-in users see no club cache. Offline signed-in users see a clearly
stale last-known cache. Online revocation clears restricted fetched content;
already imported local workout copies cannot be remotely "unseen".
Refresh `/meta` on startup/after six hours; connected app-open/pull refresh and
conservative periodic work fetch past 30/next 7 club-local dates. No minute polls.
Persist delta rows, tombstones and synchronization tokens in one transaction.
An expired token requires full authorized refresh, not an empty-success reset.

## Club time and WOD provenance

Store IANA zone IDs and UTC publish instants. The server derives "today" from
club zone, never device time. Scheduling accepts UTC instants: the UI must prompt
for ambiguous DST local times and reject nonexistent local times rather than
guess. A time-zone edit does not silently rewrite saved publish instants/dates.
Copies freeze source club/WOD/version with the workout. Re-import same WOD is
idempotent per local profile; later online changes never mutate recorded results.

## Contract and operations

See [ADR 0013](adr/0013-online-platform-contract-and-boundaries.md),
[data model](../contracts/data-model.md), [threat model](security/online-threat-model.md),
[test plan](../tests/online/test-plan.md), [cost model](cost-model.md)
and [runbook](runbook.md). These documents specify future behavior; real dev
auth, SQL races, device caching and production readiness remain unverified.
