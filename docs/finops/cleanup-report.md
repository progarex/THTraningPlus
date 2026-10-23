# P0 cleanup status — no cleanup executed

**Role: Cloud & FinOps Engineer**  
Date: 2026-10-22 UTC. **Nothing deleted. P3 not started.**

## Outcome

- Azure resources created/modified/deleted: **0 / 0 / 0**.
- Deployments, permission/role/provider changes, budget changes: **0**.
- Backups/exports created and restore rehearsals performed: **0**.
- SQL probes, keepalives, blob-content reads and secret retrieval/export: **0**.
- Existing credential-store files and Entra/Graph: **not accessed**.
- Phase: **P0 discovery/design only**; P1/P2/P3 not authorized by these documents.
- All proposed retirements: **NOT_APPROVED**.

## Evidence delivered

| Artifact | Evidence / result |
| --- | --- |
| [rg-inventory.json](rg-inventory.json) | 13 generic RG resources + 14 supplemental child/extension records; names/full IDs/types/SKUs/locations/tags/creation dates where exposed, non-secret dependencies and exact actual-cost request/result |
| [rg-inventory.md](rg-inventory.md) | Human-readable preservation inventory, observed versus declared dependencies, scope/coverage limitations |
| [deletion-plan.md](deletion-plan.md) | Per-resource dependency/backup/rollback/approval gates, P2 preservation and ≥7-day data cool-off; no execution commands |
| [cost-model.md](cost-model.md) | Keep SWA + SQL; design scale-to-zero Consumption container API with logging none; official source facts, shared grants, unknown actuals and non-guaranteed €0/€5 objective |

The RG-scoped last-30-day `ActualCost` query was authorized and returned columns
`Cost`, `ResourceId`, `Currency`, **no rows**, and no next page, for
**2026-09-22T19:41:44Z–2026-10-22T19:41:44Z**. Actual total, per-resource spend
and currency are **UNKNOWN, not zero**. Resources were created today; ingestion
lag is plausible but not proven. No subscription-wide costs were read.

Keep existing SWA Free, SQL server/`master`/`opentraining`, SQL alert/action group
and SQL child security/retention configuration. The database metadata reported
**Paused**, `useFreeLimit=true`, free-limit `AutoPause`, 60-minute idle delay,
0.5 minimum vCore. No database connection was opened. A seven-day configured
retention policy **does not establish an existing recoverable backup**.

## Scope issue reported, not traversed

The in-RG smart detector references an action group in `terrahybrid-rg`.
Only that reference was read from the in-scope resource. **No request was made
to the external action group or unrelated RG contents**, and no external
resource was changed. Future in-RG detector retirement requires explicit human
acknowledgement; the external target remains untouched.

The existing **USD 10 subscription budget** is **known handoff information
only**, outside scope, **not read or modified**. Budget notifications are not
an enforced cap; the missing cost currency was not inferred from this budget.

## Unmet gates / next permitted handoff

1. Lead Architect records the revised “no custom backend” decision while
   retaining DB username/password application accounts; no new Entra creation.
   Existing SQL engine Azure-AD-only authentication is distinct from application
   accounts and must not be casually switched to password engine auth.
2. Human separately authorizes any future P1 mutation; resolve API packaging,
   existing SQL access, image distribution, actual pricing and security design.
3. QA/Lead verifies P2 and data parity; old stack remains intact. Start a
   minimum seven-day data/dependency cool-off only after that verification and
   last old dependency/write; restart if evidence invalidates the window.
4. Obtain per-ID written human approval with child/role effects and explicit
   backup/restore or informed loss evidence. **No approval currently exists.**
5. Only then may a separately authorized P3 occur. Later cost verification must
   use returned actual amounts/currencies, account for billing lag and avoid
   fabricated zeroes. **P3 remains not started.**

€0/month is an optimization target and €5/month a planning ceiling, **not a
guaranteed billing cap**. SQL paid continuation cannot be promised manually
reversible to free-limit auto-pause. Nothing was provisioned to test the model.
