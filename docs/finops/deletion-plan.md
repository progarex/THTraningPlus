# P0 conditional retirement register — NOT APPROVED

**Role: Cloud & FinOps Engineer**  
Date: 2026-10-22. **P3 NOT STARTED. Nothing deleted.**

This is a dependency-aware proposal, not an execution instruction or deletion
authorization. No deletion command, deployment or resource change is included.
Full exact candidate IDs resolve from [rg-inventory.json](rg-inventory.json).
Only `rg-opentrainingplus-dev` in subscription
`96db13cc-0d0b-45b7-816b-db6851d0be92` is eligible for any later separately
approved work. Never delete the RG as a unit.

## Non-negotiable gates

**G0 — P0 decision.** Lead Architect records an explicit revision of “no custom
backend” while retaining database username/password application accounts and
forbidding new Entra creation. Keep the existing SWA and SQL. Design choice alone
does not authorize P1, P2 or P3.

**G1 — P1 authorization and recoverability plan.** Separate human permission is
required before any build/deployment or Azure mutation. The new ACA
Consumption environment/apps do not exist yet. Require exact in-RG ownership,
current inventory, dependencies including children/assignments and external
references, an approved backup/retention plan and restore rehearsal evidence.
No backup/export was created by this P0 work. The SQL retention-policy metadata
is not a backup verification or rollback guarantee.

**G2 — P2 verified.** QA and the Lead must verify real Admin + Android
registration/login/logout, expiry/revocation/lockout, non-escalation, cross-club
authorization, WOD/membership/logo parity, offline Android behavior, cold starts,
SQL hard-stop user experience, retries and data parity. Verify no remaining
clients or releases require old endpoints. Preserve the old Function, plan,
host storage, telemetry, configurations and required identity bindings intact
until P2 is signed off. No decommissioning to “save a little” during validation.

**G3 — minimum seven-day data cool-off.** After P2 verification **and** the last
old data write/client dependency has ended, retain old resources and data for
at least seven full days; restart this clock if rollback, old writes, missed
consumers, migration discrepancy or shared dependencies appear. The interval
must include owner-approved reconciliation and cost observation; do not run
keepalives or SQL-probing monitors to manufacture evidence. Seven days is a
minimum preservation window, not proof of a backup or a contractual RPO/RTO.
If evidence is missing, wait longer rather than delete.

**G4 — exact written human approval.** For each row below require owner name,
UTC approval, full resource ID (including child/role effects), retained-data
disposition, backup/restore evidence or explicit informed acceptance of loss,
rollback limits, external-reference acknowledgement and an execution window.
Approval cannot be inferred from the original mission, a P2 pass or this file.
All rows are **NOT_APPROVED**, with approver/date/evidence absent. Re-inventory
immediately before any future action; stop on a scope or dependency mismatch.

**G5 — future P3 and P4 only.** A separately authorized operator would retire in
dependency order, record actual outcomes, check preserved resources and repeat
RG-scoped cost checks once data is available. No such work is authorized now.

## Per-resource conditional register

“Backup unknown” below means none was taken, exported or restore-tested in P0.
Do not copy secrets into repository artifacts. Retained live resources are the
current rollback mechanism; recreating deleted IDs, identities, endpoints,
packages or telemetry is **not** guaranteed.

| Exact resource name | Dependency / retirement precondition | Backup/data evidence required; current status | Rollback before / after deletion | Human approval |
| --- | --- | --- | --- | --- |
| `func-opentraining-qyp4vgtbdj` | Live references to Flex plan and host deployment storage. Declared SQL/logo/telemetry dependencies must be revalidated without assuming current settings. Keep old app until G2 + G3; all clients including older Android releases must be accounted for. | Approved recoverable package/configuration and identity/access plan, no secrets in docs. **Unknown; not created/tested.** | Before: switch clients back only after compatibility checks, without destructive schema reversal. After: rebuild/rebind may fail or change identity/URL; no assured immediate rollback. | **NOT_APPROVED**; G0–G5 |
| `plan-opentraining-qyp4vgtbdj` | Keep while Function or any other site uses it; verify no remaining consumers after separately approved Function retirement. | Configuration reconstruction and dependency sign-off. **Unknown.** | Before: existing plan retained. After: new provisioning requires separate permission; same behavior/capacity not promised. | **NOT_APPROVED**; G0–G5 |
| `stothostqyp4vgtbdj` | Function deployment URL points to `deployments`; also hosts runtime containers. Do not detach/delete while rollback depends on Function. Inspect queue/table consumers later under separate authority. | Recoverability of necessary runtime/deployment data and privileged configuration; contents **not inspected**. Never export `azure-webjobs-secrets` here. | Before: retain account intact. After: host state/packages/secret material may be unrecoverable; Function rollback blocked. | **NOT_APPROVED**; G0–G5 |
| `stotlogoqyp4vgtbdj` | Declared logo backend; `logos` container exists. **Keep unless** all required logos and client paths are migrated and reconciled; zero blobs never assumed. SQL image storage is only a proposal requiring schema/size/cost testing. | Item counts/checksums, owner-approved data retention, destination parity, restore rehearsal and privacy review. **All unverified.** | Before: retain original blobs and URL behavior. After: restoration/old links not guaranteed; DNS/name reuse not guaranteed. | **NOT_APPROVED**; G0–G5; independent data-owner approval |
| `Failure Anomalies - appi-opentraining-qyp4vgtbdj` | Depends on App Insights and **references external action group in `terrahybrid-rg`**. Human must acknowledge loss of old alert coverage. Never read/change/delete external target. | Alert configuration and required audit evidence; no data backup claimed. **Unknown.** | Before: rule remains enabled. After: recreate in-RG only with future authorization; no historic alert fidelity guarantee. | **NOT_APPROVED**; G0–G5; external reference acknowledged |
| `appi-opentraining-qyp4vgtbdj` | Live link to workspace; old Function use declared in Bicep, not runtime-verified. Keep through P2/cool-off; settle all detector/telemetry consumers first. | Privacy-approved telemetry retention/export decision and required evidence preservation; **none exported/tested**. | Before: old instrumentation remains. After: recreated component may have different identifiers/configuration; past telemetry not promised. | **NOT_APPROVED**; G0–G5 |
| `log-opentraining-qyp4vgtbdj` | Live App Insights destination. Remove only after App Insights and all other consumers are cleared; selected empty diagnostic-setting lists do not prove global non-use. | Owner-approved retention/legal-hold decision and restoreable archive if required; **not inspected/exported/tested**. 30-day retention/0.1 GB cap are metadata, not backups. | Before: retain workspace. After: deletion can make historic logs unavailable; recovery period or permanent retention not assumed. | **NOT_APPROVED**; G0–G5; last telemetry resource |

### Children and scoped access: no implicit approval

These exact child resources are separately covered by G2/G3/G4 and must be named
in any parent-deletion impact approval. All have **NOT_APPROVED** deletion state.

| Resource / parent | Actual dependency | Backup / rollback gate |
| --- | --- | --- |
| `azure-webjobs-hosts` / `stothostqyp4vgtbdj` | Runtime host state; contents unknown | Preserve host account; no state recovery claim; only retire with approved old-host retirement |
| `azure-webjobs-secrets` / `stothostqyp4vgtbdj` | Runtime secret container by name; contents unknown/unread | Never inspect/export secrets in P0; preserve intact; no post-delete credential restoration claim |
| `deployments` / `stothostqyp4vgtbdj` | Live Function package-container URI | Preserve until recoverable package and client rollback verified; no package backup taken |
| `logos` / `stotlogoqyp4vgtbdj` | Logo data location, contents unknown | Independent data approval, parity + seven-day cool-off; no backup taken or blobs inspected |
| `98c430c8-0535-5a59-82df-6202998b90b1` / host storage | Scoped role GUID `0a9a7e1f-b9d0-4cc4-a60d-0319b160aaa3` | No role changes; retain through rollback; future principal/scope/role restoration evidence required |
| `70ae2f87-b916-5455-969d-542e029dc248` / host storage | Scoped role GUID `974c5e8b-45b9-4653-ba55-5f855dd0fb88` | Same separate approval; principal not resolved in P0 |
| `f4ff0e12-809d-560b-a019-b16e0acbb3d0` / host storage | Scoped role GUID `b7e6dc6d-f1e8-4753-8033-0f276bb0955b` | Same separate approval; never remove early |
| `a8c45ee0-7d5f-544f-b9ce-35fc0ebc6446` / App Insights | Scoped role GUID `3913510d-42f4-4e42-8a64-420c390055eb` | Same separate approval; preserve old monitoring access |
| `d3047d25-8746-53d1-8b43-7e93afa29ac0` / logo storage | Scoped role GUID `db58b8e5-c6ad-4a2a-8342-4190687cbf4a` | Same separate approval plus data-owner sign-off |
| `5bde4b04-18af-51a8-8d58-5b5acf448b1e` / `logos` | Scoped role GUID `ba92f5b4-2d11-453d-a403-e96b0029c9fe` | Same separate approval; preserve old logo-access rollback |

No role removal is proposed for P0. The JSON records live assignment scopes;
principal relationships are Bicep declarations only. Parent deletion can affect
scoped assignments even without a separate role-delete operation, so its approval
must acknowledge those effects. Do not assume deleted Function identity can be
recreated with the same principal.

## Explicit preservation list

- `swa-opentraining-qyp4vgtbdj` (Free): keep the SPA host and current behavior
  until separately approved P2 changes.
- `sql-opentraining-7s4tvvgebg`, `master`, `opentraining`, existing administrator,
  Azure-AD-only setting, firewall and seven-day retention policy: **keep**.
  No SQL data mutation, engine-auth switch or new Entra identity.
- `opentraining-sql-free-70-percent-used` and `ag-opentraining-owners`: **keep**
  while SQL is retained. Do not discard cost guardrails as obsolete Functions
  resources. Network hardening remains a later approved design/security matter.
- External smart-detection action group: **outside scope; untouched**.
- Existing **USD 10 subscription budget**: **outside scope; known handoff only;
  not read or modified**. Never delete an in-RG action group without separately
  checking authorized dependency evidence; outside-RG consumers remain unknown.

## Approval record

Owner: **not supplied**. Approval UTC: **not supplied**.
Approved resource IDs: **none**. Backup/restore evidence: **none**.
P2 sign-off: **absent**. Seven-day cool-off completion: **not started**.
P3 execution authorization: **NOT_APPROVED**.
