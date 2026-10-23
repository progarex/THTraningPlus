# Online platform threat model — P0

Role: Tech Lead, incorporating the independent security review.
Scope: proposed clubs design. **No Azure implementation was penetration-tested;
no verified exploitable vulnerability was reported by this design review.**
This is not security sign-off for legacy code, the dirty worktree or future code.

## Assets and trust boundaries

Assets: identity tokens, current DB roles, member contact data, unpublished WODs,
invitation secrets, logos, audit integrity, local training and cloud budget.
Boundaries: browser/native client → External ID → standalone API → SQL/blobs;
workforce CI/migration identity → resources; local Room → account-scoped cache.

| Threat | Required control | Evidence still required |
| --- | --- | --- |
| Spoofed identity/token | Trusted discovery, exact issuer/audience/scope, supported signature validation, expiry; never trust token-controlled discovery URLs or ID tokens | Wrong tenant/audience/algorithm/signature, ID-token and app-only negative tests |
| Stale privileges/disabled admin | Current ACTIVE SQL user and resource relationships on every normal protected call, private 304 and receipt replay; fail closed | Disable/revoke races with cold/warm caches |
| Cross-club IDOR/mass assignment | Scope child ID and club together; closed allow-listed write schemas; /me from validated identity | Own/other-club matrix and forbidden-field tests |
| JIT privilege escalation/resurrection | Unique issuer+oid, normal-user defaults, no email merging, guarded bootstrap, privacy suppression | Concurrent first login, disabled/deleted re-login |
| Invite theft/replay/email confusion | 256-bit random token, hash only, expiry, verified address assurance, authenticated explicit POST; consume and grant atomically | Revoked/expired/forwarded/scanner visit, mismatch and concurrent accept tests |
| Membership reservation race | Canonical NFKC/invariant ASCII normalization plus two active filtered unique indexes | Real SQL parallel insert/approve/reapply tests |
| Duplicate/ambiguous write | Actor/operation/resource-scoped idempotency, canonical request hash + If-Match, transactional receipt/audit, 24 h TTL | Duplicate concurrent key, different body/precondition, lost response tests |
| Cursor/cache disclosure | MAC with rotation, bound filters/actor/window/expiry, no PII in token; no shared private cache | Tamper/replay/account-change/visibility-delta tests |
| Android account leakage | Account-scoped cache/work/queue/token; verify account before send and commit; discard late responses | A→B/logout during every synchronization stage |
| Excess retention/PII telemetry | Redact bodies, auth/search/invite data; safe audit projections, scoped privacy jobs and restore erasure | Export/delete across SQL/outbox/identity/backups/device cache |
| Script/active logo payload | Text rendering, restrictive CSP, exact CORS, private upload/quarantine, image decode/re-encode; no SVG/HTML promotion | Deployed headers, malicious upload, direct native access tests |
| Runtime overprivilege/SQL outage | MI with separate migration principal and custom narrow SQL role; no runtime audit UPDATE/DELETE; bounded retries, no success fallback | Permission-negative tests, paused/quota SQL tests, restore/bootstrap drill |

## Mandatory implementation constraints

- PKCE public clients have no client secret. Never use email/name as identity.
  Token roles or cached `/me` cannot authorize backend work.
- Admission/role decisions and writes serialize with revocation in transactions.
  Bulk approval/copy-week must validate every source/target club and item.
- Invite landing removes token from URL before analytics/other loads. Never
  consume on GET; never log raw token or return it in idempotency receipts.
  Missing verified-email assurance is an explicit blocked operation, not a grant.
- Runtime SQL cannot rewrite audit, grant admins, create users or run migrations.
  A custom runtime role supersedes broad reader/writer where audit/suppression
  protection requires it; reviewed exception is necessary for any broader grant.
- Owners never receive athlete results/routes/history or unrestricted user
  records. Member contact projections mask emails; administrator access is
  narrow, audited and no-store.
- Private cache validation remains database-backed. An offline imported workout
  cannot be remotely erased; communicate this limitation honestly.
- Deployment headers: CSP default/script/object/base/frame/form restrictions,
  explicit Entra/API connect sources, no unsafe-eval/unsafe-inline by default;
  HSTS, nosniff and restrictive Referrer-Policy. Validate actual hosting output.
- Logo finalization must inspect uploaded bytes, enforce size/dimensions and
  promote a re-encoded raster. Untrusted upload keys are not public profile URLs.
- Alert/cap configuration is cost defense, not an absolute spend guarantee.
  Log no bearer headers, search strings, request bodies, SQL parameters or
  unredacted exception context.

## Unresolved release gates

Verified-email tenant flow/provider, privileged MFA capability/licensing,
suppression/retention legal approval, External ID erasure permissions, residency,
deployed CORS/CSP, real SQL constraints and real auth matrix. See
[open questions](../open-questions.md) and [test plan](../../tests/online/test-plan.md).
P4 requires a fresh implementation security review and tested remediation.
