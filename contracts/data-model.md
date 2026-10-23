# Clubs v1 relational model

Role: Tech Lead. P0 logical/constraint design; not an applied SQL migration.
Identifiers are UUIDs. Mutable aggregates carry SQL `rowversion`, encoded as an
opaque quoted strong ETag. UTC instants use `datetime2`; local WOD dates use `date`.

| Entity | Required fields / constraints |
| --- | --- |
| Users | Id, trusted Issuer/TenantId, EntraObjectId, DisplayName, Email, EmailVerifiedAssurance, Status ACTIVE/DISABLED/DELETING, IsPlatformAdmin, FavouriteClubId nullable, HasEverApproved, CreatedAt, UpdatedAt, Version. Unique trusted issuer + oid. |
| Clubs | Id, Name, Slug, Description, LogoBlobKey nullable, City, Country, IanaTimeZone, Listed, Status ACTIVE/ARCHIVED, RejectionCooldownDays default 7, CreatedAt, UpdatedAt, Version. Unique normalized slug. |
| ClubOwners | ClubId + UserId unique pair, GrantedBy, GrantedAt. Foreign keys to club/user; grants do not imply membership. |
| OwnerInvites | Id, ClubId, EmailNormalized, TokenHash, ExpiresAt, Status QUEUED/SENT/DELIVERY_FAILED/ACCEPTED/EXPIRED/REVOKED, InvitedBy, AcceptedBy nullable, Version. Unique token digest. Never store raw token. |
| Memberships | Id, ClubId, UserId, UsernameDisplay, UsernameNormalized (binary comparison), Status PENDING/APPROVED/REJECTED/LEFT/REMOVED, Message, RejectionReason, RequestedAt, DecidedAt, DecidedBy, ReapplyAfter, UpdatedAt, Version. |
| Wods | Id, ClubId, LocalDate, Track, SortOrder, Title, Notes, WorkoutJson, Status DRAFT/SCHEDULED/PUBLISHED/ARCHIVED, PublishAtUtc nullable, CreatedBy, UpdatedAt, Version. Index ClubId/LocalDate/Track/SortOrder/Id. WorkoutJson validated against canonical schema and domain invariants. |
| AuditLog | Id, ClubId nullable, opaque ActorAuditId, Action, EntityType/Id, safe changed-field list, OccurredAt. Append-only runtime permission. No email, usernames, oid, invite token or arbitrary request dump. |
| IdempotencyReceipts | Environment + actor + operation + resource scope + Key unique, RequestHash including If-Match, StatusCode, safe response, ExpiresAt. Successful mutation/audit/receipt commit atomically. |
| ChangeLog | Monotonic sequence, ClubId, EntityId/Kind, Version, deletion/visibility tombstone, OccurredAt. Retain 45 days; tokens expire after 7 days and bind authorized window/filters. |
| PrivacyJobs | Id, subject digest, request kind/status, requested/completed times and safe error code. Durable retries; identity deletion may require separately approved Graph permissions. |
| IdentitySuppressions | Issuer + keyed SHA-256 subject digest unique, reason, created/expiry policy. Prevent JIT resurrection after deletion. No raw oid/email. Privacy/legal retention approval required before deploy. |
| Outbox | Id, kind, encrypted provider payload/reference, status, retry time, expiry; deletion scrubs contact payload. No successful mail claim before provider confirmation. |
| RateLimits | Account + operation + bounded time bucket/expiry; distributed enforcement for request/availability limits, without persisting searched usernames. |

## Enforced uniqueness and transaction order

Use two unique filtered indexes on Memberships while Status is PENDING or
APPROVED: `(ClubId, UsernameNormalized)` and `(ClubId, UserId)`.
Availability is only a hint; the insert/transition transaction and indexes are
the authority. Rejected/left/removed rows release the active reservation while
retaining bounded history/cooldown. Add owner-pair and identity unique indexes.
Validate filtered-index syntax/behavior with real SQL Server in P1/P3.

FavouriteClubId is a single nullable field: at most one favourite. The transaction
must verify an APPROVED membership in that club and active user/club. Approval
locks the user first and sets favourite only if `HasEverApproved == false`,
then permanently sets that flag. Explicit null stays null on later approvals.
Concurrent first approvals serialize on that user. Leave/remove/archive and
delete clear favourites atomically. Never infer approval from ownership.

All related mutations lock user aggregates before membership/club relationships
in deterministic ID order; document/retry deadlock victims as entire idempotent
transactions. Authorization is evaluated inside the write transaction.
Revocation committed before the authorization check denies the request; a write
already authorized under locks may commit before the serialized revocation.

## Canonical inputs and limits

Username: Trim, NFKC, invariant lowercase, then exact ASCII
`^[a-z0-9][a-z0-9._-]{2,19}$`. Normalization-produced invalid characters/whitespace
are rejected, not silently removed. Store original display input separately only
after validation. Use an explicit binary SQL collation on normalized usernames.
Email follows the tenant/provider's documented verified-address policy; never
collapse plus-addressing or dots globally. It is not an identity key.

Ten successful new PENDING requests per user over a rolling 24 hours, across
clubs; 60 availability calls per user over rolling 60 seconds. Replays do not
consume a second membership request. Return 429 with Retry-After; apply separate
coarse anonymous/invalid-request abuse limits. Reapply after REJECTED waits the
club cooldown, initially 7 days, measured from decision UTC time.

Request mutation If-Match is mandatory; approval/rejection also require it.
Missing = 428; stale = 412; uniqueness/cooldown/idempotency mismatch = 409.
Receipts live 24 hours, scoped to actor/operation/resource/environment, and are
reauthorized before replay. Expired keys may execute again; natural uniqueness
and state-transition checks must still prevent duplicate grants/results.

## Visibility, privacy and retention

Anonymous users see only ACTIVE listed profiles. Unlisted profiles are visible
to current owner/admin/approved members only; other callers receive 404.
Archived clubs are hidden from members/public; admins may inspect them, owners
may inspect their own archived management view but cannot mutate it. No new
membership/WOD writes against archived clubs. A disabled user cannot use normal
protected endpoints even with former admin/owner roles.

Published/effectively-published WODs are member-readable; privileged management
reads include draft/scheduled/archive. Publication/visibility removal creates a
tombstone for the appropriate feed; cache validation incorporates role and
visibility changes, not merely a WOD's rowversion.

Deletion immediately marks DELETING/revokes relationships, then removes online
profile/contacts/messages and schedules External ID deletion. Same-subject privacy
status/export paths bypass ACTIVE only for that narrow purpose. Local training
is outside the service and remains under the user's explicit local controls.
Audit is pseudonymous, not magically anonymous; retain 90 days as a proposed
policy subject to controller approval. Purge operational receipts after 24 h,
expired invite/contact payloads after 7 days, and change logs after 45 days.
Backup retention is at most 7 days; a restricted erasure ledger must be replayed
after restore. Suppression/erasure-ledger retention and lawful basis remain a
deployment gate, not an invented legal conclusion.
# 2026-10-23 data-model authority

Producer: Lead Architect / Orchestrator.
The latest Build & Deploy specification and
[ADR 0019](../docs/adr/0019-web-sessions-and-android-app-keys.md) supersede
historical provider/transport assumptions below. Runtime storage is Azure SQL;
use additive migrations under `apps/web/db`, not SQLite on App Service.

New required security data:

| Entity | Required invariants |
| --- | --- |
| Web sessions | Opaque random identifier stored only as SHA-256 digest, user/security version, session-bound CSRF, 12-hour sliding inactivity, server revocation |
| Android token families | Existing SQL session/family plus hashed, single-use 30-day refresh tokens; replay commits whole-family revocation |
| AppKeys | ID, label, HMAC-SHA256 digest with app-setting pepper, ACTIVE/REVOKED, creation/revocation/last-use timestamps, maximum two active keys |
| AuthEvents | Login successes/failures, lockouts and password changes; never credential/token bodies |
| Status settings | Singleton minimum Android version and supported feature flags, cached without status-triggered SQL |

Retain platform-wide normalized username uniqueness, separate NFKC/lowercase
per-club handles, filtered active-handle/user-club uniqueness, rowversion WOD
concurrency, approved-only favourites and explicit club-local dates.

Internal legacy names (`enabled`, normalized `username`, token-family
`Sessions`) are not proof of complete target parity. Explicitly verify or
migrate UsernameNormalized/Status/LastLoginAt, club Country/Slug/LogoETag,
membership DecidedBy/RejectReason, WOD CreatedBy/UpdatedAt/ARCHIVED and the
135-row SQL LibraryWorkouts import before closing P1. Application-side JSON
library reuse alone does not satisfy the SQL seed requirement.

The remaining document is historical design context, not migration execution
or current schema acceptance evidence.
