# Single-app P0 inventory

**Label: CloudFinOps · 2026-10-22 UTC · Azure read-only, documentation writes only.**

Binding target: **one Linux F1 Web App + plan, one ZIP containing Node 24 /
TypeScript / Fastify REST API and SPA, same origin**, system-assigned managed
identity, new SQL server/free-limit database and RG-scoped budget. No Functions,
SWA, DAB, Container Apps, External ID, telemetry resources, Key Vault, storage
account or registry in the target. Existing resources remain untouched.
Earlier `cost-model.md`/`rg-inventory.*` architecture and KEEP decisions do not
override this mission; those files are reused as evidence only, not edited.

**Latest owner clarification:** local DB setup is declined; no Docker/local SQL
is available per reported command/service/path checks. After the Lead marks P0
done, continue P1 builds/tests **not requiring SQL**. SQL executions and both
restores remain **explicitly unverified**; never use old Azure SQL as a proxy
or fabricate a passing result. Owner indifference to old RG is **not** a backup
waiver or itemized teardown approval; keep it read-only, without blocking new
local development.

## Fresh evidence

CLI: `C:\Users\CristianLiberona\.azure-tools\cli-2.91.0\bin\az.cmd`.
Subscription: `96db13cc-0d0b-45b7-816b-db6851d0be92`.
ARM read batch started **2026-10-22T21:02:03.5145080Z**:

- Exact `rg-opentrainingplus-dev/resources` GET: **13 resources**; IDs/SKUs
  persisted in [singleapp-inventory.json](singleapp-inventory.json).
- Exact `rg-opentrainingplus` GET: **404 ResourceGroupNotFound**. Human must
  create it; no team creation or deployment is authorized.
- SQL database metadata: **Online**, `GP_S_Gen5`, Gen5, capacity 2,
  `useFreeLimit=true`, `freeLimitExhaustionBehavior=AutoPause`,
  `autoPauseDelay=60`, `minCapacity=0.5`, max data 34,359,738,368 bytes.
  The prior report said Paused. **State changed; cause unknown. No SQL
  connection, probe, export, health check or wake request was made here.**
- Exact RG locks endpoint: `[]`. This does not establish absence of inherited
  subscription locks, deny assignments or all provider deletion restrictions.
- Workspace provider GET confirms `PerGB2018`, 30-day retention,
  0.1 GB/day ingestion cap; generic list does not expose that SKU.

Only ARM metadata and RG-scoped Cost Management reads were made. No app
settings/listKeys, token output, SQL data-plane query, storage contents, raw
PII, Graph, tenant, outside-RG resources or subscription billing were read.

## Resource, SKU, data and dependency ledger

All below are **preserve unchanged until P4**, then candidates for whole-old-RG
deletion only after all gates. Null/unexposed SKU is not “free.”
WE = West Europe; NE = North Europe. Dependency evidence marked prior comes
from today's `rg-inventory.json` (19:42:56Z), not a fresh runtime test.

| Resource | Type / actual SKU | Region | Data held: known vs not queried; dependency |
|---|---|---|---|
| `stotlogoqyp4vgtbdj` | Storage account / Standard_LRS | WE | Prior private `logos` container; contents/count/bytes/PII unknown. Repository declares Function use. Logo preservation/migration needed. |
| `stothostqyp4vgtbdj` | Storage account / Standard_LRS | WE | Prior private `azure-webjobs-hosts`, `azure-webjobs-secrets`, `deployments`; contents never read. Prior live Function deployment URI points here. |
| `log-opentraining-qyp4vgtbdj` | Log Analytics / PerGB2018 | WE | Telemetry may exist; rows/volume not queried. Prior live App Insights workspace link. Retention/cap are not money caps. |
| `appi-opentraining-qyp4vgtbdj` | App Insights / unexposed | WE | Config/possible telemetry; no events read. Links workspace and smart detector. |
| `swa-opentraining-qyp4vgtbdj` | Static Web App / Free | WE | SPA/assets; deployed contents/settings not queried. Prior linkedBackends empty does not disprove browser API dependencies. |
| `plan-opentraining-qyp4vgtbdj` | App Service plan / **FC1 FlexConsumption**, capacity 0 | WE | Old Function plan, **not F1**. Config only. |
| `func-opentraining-qyp4vgtbdj` | Site / inherited FC1, `functionapp,linux` | WE | Code/runtime/config; secrets/settings not read. Prior live `.NET isolated 10.0`, plan and deployment-storage links. SQL/logo/telemetry links repository-declared, not runtime verified. |
| `sql-opentraining-7s4tvvgebg` | SQL logical server / unexposed | NE | Auth/network/control config. Prior Azure-AD-only true, administrator and `AllowAzureServices` firewall metadata; no principals/logins queried. |
| `sql-opentraining-7s4tvvgebg/master` | SQL system DB / GP_SYSTEM, SYSTEM, capacity 4 | NE | System metadata; contents not queried. |
| `sql-opentraining-7s4tvvgebg/opentraining` | SQL user DB / GP_S_Gen5, GeneralPurpose, Gen5, capacity 2 | NE | Repository-declared accounts/sessions/clubs/workouts; actual tables/rows/PII/bytes unknown. Fresh Online/free hard-stop settings above; prior seven-day retention does not prove any recoverable backup. |
| `ag-opentraining-owners` | Action group / unexposed | global | Notification config; recipient data not queried. Prior SQL alert destination. |
| `opentraining-sql-free-70-percent-used` | Metric alert / unexposed | global | Prior enabled `free_amount_remaining <= 30000`, Minimum, references DB and in-RG action group. Preserve guardrail until final deletion. |
| `Failure Anomalies - appi-opentraining-qyp4vgtbdj` | Smart detector rule / unexposed | global | Prior App Insights scope and external action-group reference; no recipient data queried. |

Prior supplemental inventory has **14 metadata records**, not 14 additional
independent billable services: four blob containers, SQL firewall/admin/
AD-only/retention children and six resource-scoped role assignments.
Exact IDs, tags and creation dates remain in `rg-inventory.json`; no principal
resolution was performed. Provider-internal children and external consumers
are not exhaustively inventoried. No data-has-been-migrated claim is made.

## Last 30 days: actual cost read, not estimate

Fresh `ActualCost` Custom query, exact old RG only, API `2025-03-01`:
**2026-09-22T21:02:30Z → 2026-10-22T21:02:30Z**, `Sum(Cost)`,
group `ResourceId`, granularity None. Initial request received HTTP 429;
one bounded retry succeeded (CLI exit 0).

Returned columns: `Cost`, `ResourceId`, `Currency`; **rows `[]`,
nextLink null**. Total, each resource's monthly actual amount and currency
are **UNKNOWN, not €0**. Prior same-day actual query also had no rows;
ingestion lag is plausible but unproven. Today's new resources cannot support
a measured full-month forecast. JSON contains exact request and result.

## Known external references: do not follow or alter

- Prior detector metadata references
  `/subscriptions/96db13cc-0d0b-45b7-816b-db6851d0be92/resourcegroups/terrahybrid-rg/providers/microsoft.insights/actiongroups/application insights smart detection`.
  Its existence, contents and other consumers were **not queried**.
- Prior handoff says a **USD10 subscription budget** exists. ID/current
  configuration not verified. Not queried or changed; not an EUR5 cap.
- Tenant identity/app-registration and DNS work belongs to the human only.
  No claim of “no orphans elsewhere” can be made from this bounded inventory.

## Gate outcome

**Local P1 is not blocked by the unproven cloud money cap**; the Lead must
close overall P0 and authorize local build/CI. **P2 remains blocked** pending
strict whole-footprint EUR5 enforcement evidence, human-created RG, exact
RG-scoped deployment identity and explicit deployment approval. Broad
operator credentials are not authorization.

Backups, restores, P3/48h and written P4 approval are **NOT DONE**.
See [cost gate](singleapp-cost-model.md),
[teardown plan](teardown-plan.md) and
[owner handoff](..\handoffs\singleapp-cloud-p0.md).
