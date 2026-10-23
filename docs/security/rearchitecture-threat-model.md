# Replacement-stack threat model

## Current design: 2026-10-23

Producer: Lead Architect / Orchestrator, incorporating scoped Security Reviewer
recommendations. Status: design controls, not complete implementation or release
sign-off. ADR 0019 supersedes the historical ASP.NET/DAB discussion below.

Assets include passwords/hashes, opaque web sessions and CSRF bindings, Android
access/refresh credentials, app-key digests and pepper, unpublished WODs,
memberships, personal export/deletion data, encrypted backups and the Azure
cost envelope. SPA, Android, request headers and APK contents are untrusted.
Only server SQL state establishes current account/club authorization.

| Threat | Required control and acceptance evidence |
| --- | --- |
| Extracted APK app key | A shipped key **can be extracted**. It identifies an app, never a user or role. Every user-specific request still requires a token and current SQL authorization. Play Integrity is future hardening, not a substitute. |
| Unkeyed/legacy route bypass | App-key gate runs before routing/body parsing/token/SQL on every `/api/app/v1` path, including unknown routes. Retired `/api/v1` must not remain usable. Test invalid and revoked keys distinctly. |
| Hash theft/offline guessing | At least 32 random key bytes, HMAC-SHA256 under an app-setting pepper, fixed-size constant-time comparison and no recoverable SQL/plaintext log copy. Plaintext is shown once on creation. |
| Stale revocation/cold cache | Cache ACTIVE and REVOKED digests; immediate same-process admin refresh after commit. Lazy non-status refresh, no SQL from status/invalid keys. Empty cache fails closed; explicit readiness and maximum-staleness tests are mandatory. |
| CSRF/session fixation | New opaque random cookie session at login/change, hashed SQL ID, HttpOnly/Secure/SameSite=Strict, 12-hour idle expiry, server logout. Exact Origin plus session-bound X-CSRF-Token on authenticated writes; no Origin-based native fallback. |
| Browser token/key disclosure | Web uses cookie-only auth, no app key or browser JWT persistence. Strict CSP/security headers, EN/ES login-first UI, MEMBER Android guidance. Scan built assets; prohibit secret-bearing request/response logs. |
| Credential stuffing/lockout abuse | Argon2id, common-password rejection, bounded IP/username rate limits, generic failures, 10 attempts/15-minute account lockout and password-free AuthEvents. Test unknown/disabled/wrong-password behavior. |
| Refresh replay/privilege persistence | Fifteen-minute JWTs, hashed 30-day refresh rotation, transactional whole-family revocation on replay, SQL security-version/status checks and forced-change restrictions in both transports. |
| Cross-club/owner escalation | Fresh role/ownership/membership checks on every endpoint, including ETag/304, child IDs and member password resets. Exhaustive endpoint x role x client matrix, not UI visibility. |
| Availability/cost amplification | No SQL probes or ten-minute polling timer; small zero-minimum pool, bounded retries, F1 quotas and free-SQL hard stop. Cold-cache and quota failures remain explicit. Budgets alert; they do not cap spend. |
| Bootstrap/secret-store escalation | Owner-run RG bootstrap, RG-only federated Contributor, separate SQL migration/contained-runtime grants, no runtime DDL or subscription-wide deployment authority. Only app-setting token keys/pepper; no new paid secret service. |
| Privacy/backup restoration | Authorized export/anonymization, membership/session revocation, protected bacpac custody and tested restore that reapplies erasure/revocation history. No silent personal-workout upload. |

Scoped read-only review of the **pre-change authentication implementation**
reported no confirmed exploitable vulnerabilities. That result does not review
the new implementation, complete OWASP coverage, SQL behavior, Azure deployment
or Android storage. Application dependency audits returned zero known
advisories; final Security sign-off remains open.

A subsequent independent review of the new implementation confirmed one
MEDIUM app-key/Origin boundary bypass through encoded static URL prefixes.
The correction rejects noncanonical authentication namespaces and uses resolved
router metadata, including low-level router errors. Final regression groups
and a separate Lead replay of the original attack URLs rejected the requests
with zero repository calls. See [the QA report](../qa/platform-20261023.md).
This scoped correction is not an OWASP/deployed/SQL release sign-off.

The owner was unavailable to decide the extra SQL metric-alert/action-group
resource allowance. Leave the optional 70% warning disabled and the deployment
gate open rather than assuming scope or no-cost notification approval.

## Historical design context (superseded)

Role: Lead Architect, P0 design.
Date: 2026-10-22.
Status: **Design draft; not a security review or release sign-off.**

The owner selected one ASP.NET Core API without DAB in ADR 0017, retaining
database-backed username/password access without an External ID tenant.
Hosting remains blocked on the enforceable EUR 5 ceiling; no replacement is
deployed. JWT/DAB-specific threats below apply only if that decision is reopened.

## Trust boundaries and assets

The SPA and Android clients are untrusted presentation surfaces. HTTPS server-side
authentication establishes an actor; only the trusted server/DAB connection may
map that actor to SQL session context. SQL constraints, RLS and procedures enforce
business authority. Runtime SQL permissions are distinct from migration/operator
privileges. Tokens, password hashes, memberships, unpublished programming, user
contacts, audit, backups and the Azure billing envelope are protected assets.

## Required mitigations and evidence

| Threat | Required boundary/evidence |
|---|---|
| SPA/database credential disclosure | No database connection/password/private signing key in client bundles, build variables or static metadata |
| Password theft/brute force | Adaptive salted hashes, bounded input, constant-cost generic failures, durable rate limits/lockout, HTTPS; no password telemetry |
| Token forgery/issuer confusion | Supported verified token/session mechanism; exact issuer/audience/key/lifetime for JWT variants; no client-asserted admin |
| Logout/disable/role revocation lag | Current SQL session/status/role verification for every protected data path, not only JWT expiration |
| Context/connection-pool impersonation | Caller context set/reset only by trusted infrastructure; no exposed context setter or spoofable actor parameter |
| RLS/procedure bypass | Narrow runtime grants, no direct table writes/DDL, schema-bound predicates, explicit actor checks and adversarial role matrix |
| Private cross-club disclosure | Club-scoped child lookups; RLS for joins/counts/pages; safe error and projection shapes; public directory explicitly separated |
| Username/approval races | Filtered unique indexes, transactions, current-role authorization and race tests |
| Invalid WOD/logo writes | Full authoritative nested validation and byte/content bounds, not browser-only validation or `ISJSON` alone |
| Invitation/account takeover | Verified email proof and unambiguous binding before invites; never trust an unverified password-account email |
| Replay/lost update/partial copy | Rowversion preconditions, scoped idempotency and transactional audit/action boundaries |
| XSS/cache/account crossover | Strict CSP, output encoding, account-isolated caches, no persistent browser bearer, no sensitive public/service-worker caching |
| Cold-start retry amplification | Bounded visible backoff; no infinite retries, health queries or background keep-alive |
| Cost/availability abuse | SQL free hard-stop, no paid continuation, scale-zero bounds and measured costs; budget is notification, not a spending cap |
| Excess Azure authority/destructive cleanup | RG-only deployment identity, read-only P0, exact written deletion approval, verified restore and staged cool-off |
| Backup/diagnostic secret leakage | Approved protected exports, no plaintext config snapshots in source/chat, allowlisted diagnostics, bounded retention |

## Design contradictions that must be closed before P1

- Configuration-only DAB cannot by itself provide custom database-password
  authentication. A supported custom authentication/server exception is required.
- A SQL scalar user-ID function cannot create a user row; JIT provisioning must
  be an explicit controlled procedure.
- Trusting a JWT admin role without current database status/session checks leaves
  a revocation gap. The approved architecture must close it.
- Client NFKC, email verification and image resizing are not SQL authority.
- A EUR 5 budget does not implement a hard ceiling; shared grants and autonomous
  consumption mean EUR 0 cannot be promised without measured assumptions.

No exploitability findings are asserted here. The actual chosen SQL, service/DAB
configuration, clients and infrastructure require review and tested evidence
before security sign-off.
