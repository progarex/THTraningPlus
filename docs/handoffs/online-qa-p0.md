# Online QA handoff — P0 design only

## Delivered

- `tests/online/test-plan.md`: test-first QA design from the user attachment,
  including every listed endpoint's role/own-other/disabled/anonymous matrix,
  expected negative responses and P0 cross-boundary oracles.
- Designed username NFKC/race/real SQL filtered-index checks; favourite
  clear/auto-set races; club-local DST tests; WOD If-Match/idempotency;
  invitation/privacy lifecycle; cached/offline/account isolation; 135-entry
  workout library/schema and demo seed acceptance.

## Contract-first boundary

The Lead owns `contracts/openapi.yaml`, workout schema, ADRs, open questions
and phase approvals. Those contracts were absent at initial QA inspection.
This plan is provisional until reconciled to the Lead's frozen contract.
No guessed routes, executable tests, production code, Gradle/ADB/install,
dependency changes, agents, commits or deployment were made by this QA task.
Communication is through these two artifacts; no phase gate is advanced.

## Decisions requested from Lead

1. Add/specify invitation acceptance/completion and invite-status lifecycle;
   the supplied route list cannot execute the required invitation E2E.
2. Add/specify GDPR export and complete deletion semantics: disabled-user
   recovery, Entra erasure, audit anonymization/retention, ownership dependencies,
   caches/backups, asynchronous completion if any, and no JIT resurrection.
3. Freeze exact matrix statuses/codes and public/anonymous/disabled behaviour,
   unlisted/archived policies, owner/member shared WOD-list/detail semantics.
4. Freeze normalization order/length, supported Azure SQL filtered-index DDL,
   membership/cooldown/rate limits; independently enforce username and user
   active-row uniqueness.
5. Resolve favourite “first approval” versus later null-favourite approvals,
   explicit null clearing and serializable clear/auto-set/removal semantics.
6. Freeze DST ambiguous/nonexistent times, time-zone changes, If-Match action
   coverage, durable idempotency/replay rules, delta cursors and private ETags.
7. Define workout entry/envelope and catalog schema, seed date anchor/statuses,
   account-link merge/ownership and offline revocation/cache retention policy.

Full unresolved checklist and proposed—not ratified—negative HTTP expectations
are in test-plan sections 11–12. A missing route is a BLOCKED acceptance check,
not a passing mock or an assumed API addition.

## Evidence / execution status

| Area | Status |
| --- | --- |
| Requirements and existing Android validation baseline review | Completed, document inspection only |
| Seed shape/count inspection | 135 entries, schemaVersion 1; no schema-validation claim |
| P0 QA plan authored before implementation | Completed |
| Contract/schema reconciliation | Pending Lead contract publication/freeze |
| Azure deployment, costs, identity, real SQL indexes/races/cold start | NOT RUN — resources and phase approval required |
| Contract tests/generated-client compilation/mocks | NOT RUN — frozen contract and later-phase approval required |
| Web/Android E2E, invitations, export/delete | NOT RUN — routes, fixtures, identity and dev resources required |
| Android regression/build/device/installation | NOT RUN for this task; explicitly prohibited during P0 |

`docs/qa/share-studio-gps-verification.md` remains the Android baseline.
Its focused API26/API35 results do not establish a green full current suite:
broader Compose/capture failures and physical/device/locale/golden/release
gates remain open. No existing dirty Android or unrelated files were changed.

## Next gate

Lead publishes/finalizes the contract and records decisions, then QA reconciles
matrix and oracles. Only after explicit phase approval may executable tests and
resource-backed checks start. Release still requires no open P0/P1 defects,
reproducible evidence and explicit QA/Lead/security approval.
