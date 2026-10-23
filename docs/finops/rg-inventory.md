# P0 resource-group inventory

**Role: Cloud & FinOps Engineer**  
Observed: 2026-10-22 UTC. Status: read-only discovery; cleanup approval **NOT_APPROVED**.

## Scope and evidence

Only subscription `96db13cc-0d0b-45b7-816b-db6851d0be92`, resource group
`rg-opentrainingplus-dev`, was targeted. The RG is in West Europe, tagged
`app=OpenTrainingPlus`, `environment=dev`, `purpose=exclusive-app-resources`.
Its creation date was not exposed.

[rg-inventory.json](rg-inventory.json) is the machine-readable evidence: full
IDs, provider types, SKUs, tags, timestamps, dependency provenance and exact
Cost Management request/result. Null means unexposed/not applicable, not zero.
Generic ARM `createdTime` and provider-specific creation dates are retained
separately where they differ; all thirteen listed resources were created today.

Read operations used the existing logged-in CLI at
`C:\Users\CristianLiberona\.azure-tools\cli-2.91.0\bin\az.cmd`:
RG-scoped resource list, projected resource metadata, selected child metadata,
RG-scoped assignment metadata, diagnostic destinations and one Cost Management
semantic-read POST. No application settings, keys, SQL queries, blob contents,
credential-store files, tenant/Graph or unrelated RG contents were inspected.
Container names, including `azure-webjobs-secrets`, are metadata only; their
contents were not opened. No deployments, provider changes or role changes.

## Actual resources

For the nine application-tagged resources, tags are
`app=OpenTrainingPlus; environment=dev; managedBy=bicep`.
The smart detector has `{}` tags; the two SQL alert resources and `master`
expose null tags. Full timestamps and tags are per resource in JSON.

| Name | Provider type | Actual SKU | Location | Proposed disposition |
| --- | --- | --- | --- | --- |
| `swa-opentraining-qyp4vgtbdj` | Microsoft.Web/staticSites | Free | westeurope | **KEEP** |
| `sql-opentraining-7s4tvvgebg` | Microsoft.Sql/servers | Unexposed / logical server | northeurope | **KEEP** |
| `sql-opentraining-7s4tvvgebg/master` | Microsoft.Sql/servers/databases | GP_SYSTEM, System | northeurope | **KEEP** |
| `sql-opentraining-7s4tvvgebg/opentraining` | Microsoft.Sql/servers/databases | GP_S_Gen5, GeneralPurpose, Gen5, capacity 2 | northeurope | **KEEP** |
| `ag-opentraining-owners` | Microsoft.Insights/actiongroups | Unexposed | global | **KEEP** |
| `opentraining-sql-free-70-percent-used` | Microsoft.Insights/metricalerts | Unexposed | global | **KEEP** |
| `func-opentraining-qyp4vgtbdj` | Microsoft.Web/sites | Inherited plan; site SKU unexposed | westeurope | Conditional candidate, never approved |
| `plan-opentraining-qyp4vgtbdj` | Microsoft.Web/serverFarms | FC1, FlexConsumption | westeurope | Conditional candidate |
| `stothostqyp4vgtbdj` | Microsoft.Storage/storageAccounts | Standard_LRS | westeurope | Conditional candidate |
| `stotlogoqyp4vgtbdj` | Microsoft.Storage/storageAccounts | Standard_LRS | westeurope | Conditional candidate **only after logo migration proof** |
| `appi-opentraining-qyp4vgtbdj` | Microsoft.Insights/components | Unexposed | westeurope | Conditional candidate |
| `log-opentraining-qyp4vgtbdj` | Microsoft.OperationalInsights/workspaces | PerGB2018 | westeurope | Conditional candidate |
| `Failure Anomalies - appi-opentraining-qyp4vgtbdj` | microsoft.alertsmanagement/smartDetectorAlertRules | Unexposed | global | Conditional candidate; external dependency |

There are **13 generic-list resources**, plus **14 supplemental child/extension
records**, not 27 independent billable services:

- Four private blob containers: host `azure-webjobs-hosts`,
  `azure-webjobs-secrets`, `deployments`; logo `logos`.
- SQL `AllowAzureServices` firewall rule, existing `ActiveDirectory`
  administrator, `Default` Azure-AD-only authentication setting, and
  `opentraining` short-term retention policy `default`.
- Six in-RG role assignments under host storage (three), logos storage/container
  (two), and App Insights (one). Names/IDs and creation dates are in JSON.
  Principal identities and inherited assignments are not exported or resolved.

Selected child list endpoints do not expose tags, SKU, location or creation
dates; JSON's supplemental defaults explicitly record those fields as unknown.
This is not an exhaustive provider-internal child-resource, SQL-content,
data-plane consumer, DNS or external-dependency audit.

## Live dependency facts versus declarations

1. **Function → Flex plan** is live `serverFarmId`. The app reports Linux
   `.NET isolated 10.0`, `Running`, and `alwaysReady=[]`; this is control-plane
   metadata, not a successful endpoint or SQL-connectivity test.
2. **Function → host `deployments`** is live
   `functionAppConfig.deployment.storage.value`; ARM confirms the container.
   Preserve the entire host account while the old runtime is rollback material.
3. **App Insights → workspace** is live `WorkspaceResourceId`. Workspace has
   30-day retention and a 0.1 GB/day quota; neither establishes a currency cap.
4. **Smart detector → App Insights** is live scope metadata. Its action-group
   reference points to
   `/subscriptions/96db13cc-0d0b-45b7-816b-db6851d0be92/resourcegroups/terrahybrid-rg/providers/microsoft.insights/actiongroups/application insights smart detection`.
   This external destination was **not queried**, and must remain untouched.
   Its existence/consumers beyond the reference are unverified. Human review
   must acknowledge the reference before any future in-RG detector retirement.
5. **SQL alert → application database + `ag-opentraining-owners`** is live.
   It is enabled, uses `free_amount_remaining <= 30000`, aggregation `Minimum`.
   Keep both guardrails; cost is not assumed zero from SKU absence.
6. **SWA linked backends: none returned**, independently checked through its
   linkedBackends endpoint. This does not disprove browser-configured API URLs.
7. No diagnostic settings were returned for Function, application SQL database,
   both storage accounts or SWA. This does **not** disprove telemetry configured
   in code/settings or other consumers.
8. `infra\azure\main.bicep` declares Function use of SQL, logos, host services
   and App Insights, and corresponding identity assignments. This is
   **repository-declared**, not live runtime verification: no settings were read.
   The six scoped assignments themselves were confirmed via ARM.

## SQL preservation and auth boundary

Live SQL metadata: `useFreeLimit=true`,
`freeLimitExhaustionBehavior=AutoPause`, `autoPauseDelay=60` minutes,
`minCapacity=0.5`, maximum data size 32 GiB; observed status **Paused**.
No SQL connection or keepalive was attempted. The seven-day retention policy
exists, but **backup existence, completeness and restoreability were not tested**.

The existing Azure-AD-only SQL setting is `true` and an administrator metadata
record exists. These are existing resources, not authorization to create Entra
identities. Keeping **application users' database-backed username/password**
does not imply switching the database engine to SQL password authentication.
The Lead Architect owns the existing backend-to-SQL identity/auth decision and
must preserve access without new Entra creation; no auth settings were changed.

## Actual last-30-day cost result

- Scope: this RG only; `ActualCost`, `Custom`,
  `2026-09-22T19:41:44Z` through `2026-10-22T19:41:44Z`.
- Aggregate `Sum(Cost)`, grouping `Dimension: ResourceId`, granularity `None`;
  API `2025-03-01`.
- Query **authorized and succeeded**. Columns `Cost`, `ResourceId`, `Currency`;
  **rows `[]`**, `nextLink=null`.
- **Actual total, per-resource amounts and currency: UNKNOWN.**
  No rows are not evidence of zero spend. Resources were created today;
  billing ingestion lag is plausible, not established.
- Existing **USD 10 subscription budget**: known handoff only, outside scope,
  not read or modified; it does not prove this query's currency.

See [cost-model.md](cost-model.md), [deletion-plan.md](deletion-plan.md) and
[cleanup-report.md](cleanup-report.md). Nothing deleted; P3 not started.
