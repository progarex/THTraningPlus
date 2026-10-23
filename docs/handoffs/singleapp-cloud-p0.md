# Single-app Cloud P0 handoff

**Label: CloudFinOps · 2026-10-22 UTC · P0 read-only Azure only.**

## Delivered evidence

- [Machine inventory](..\finops\singleapp-inventory.json)
- [Inventory, actual-cost result and data unknowns](..\finops\singleapp-inventory.md)
- [Node24/F1/Linux product facts and P2 money gate](..\finops\singleapp-cost-model.md)
- [Itemized owner-gated teardown plan](..\finops\teardown-plan.md)

No other agent's cost model, index, architecture or outside-scope handoff
was edited. Parent/Lead consolidates references.

**Latest owner clarification:** local DB setup declined; no Docker/local SQL
available per reported command/service/path checks. **After Lead marks P0 done,
continue P1 builds/tests not requiring SQL.** SQL execution/integration and
both restores remain explicitly unverified, never faked or proxied through
old Azure SQL. Indifference to `rg-opentrainingplus-dev` is not itemized
teardown consent or a backup waiver: keep it read-only, without blocking local
development.

## Fresh facts

Subscription **96db13cc-0d0b-45b7-816b-db6851d0be92**.
ARM batch started **2026-10-22T21:02:03.5145080Z** using
`C:\Users\CristianLiberona\.azure-tools\cli-2.91.0\bin\az.cmd`.

- Old RG `rg-opentrainingplus-dev`: **13 current listed resources**, exact
  SKUs and data-known/not-queried ledger supplied. Existing plan is FC1,
  **not F1**.
- Proposed `rg-opentrainingplus`: **404 ResourceGroupNotFound**.
- Old SQL current ARM status **Online**, unlike prior Paused report.
  `useFreeLimit=true`, `AutoPause`, 60-minute idle delay, 0.5 min/2 max
  vCore, 32 GiB max data. Cause of status change unknown; **no SQL probe,
  wake request, export or health call was made**.
- RG locks endpoint `[]`; inherited/control-plane obstacles not exhaustively
  verified. Workspace SKU freshly confirmed PerGB2018.
- Fresh last-30-day **old-RG-only ActualCost** read: one 429, bounded retry
  succeeded; 2026-09-22T21:02:30Z to 2026-10-22T21:02:30Z;
  `Cost/ResourceId/Currency` columns, **rows `[]`, nextLink null**.
  Actual total, per-resource amount and currency **unknown, not zero**.

No Azure changes, secret settings retrieval, SQL/data contents, Graph/tenant,
unrelated resources or outside-RG billing reads.

## Target handoff contract

One **Linux F1 plan + one Web App**, Node **24 LTS** / TypeScript / Fastify,
SPA + REST API from one ZIP and same origin, default-domain HTTPS-only,
system MI, fresh eligible SQL free-limit DB with exhaustion **AutoPause**,
RG budget **EUR5**, notifications 50/80/100%.
No Functions/SWA/DAB/Container Apps/External ID/telemetry resources/Key Vault/
storage account/registry. Current Microsoft Linux quickstart explicitly
recommends Node24 + F1. Its paid P0v3 CLI example is **not authorized**.

System MI's platform-created Entra service principal is the requested
workload identity, not end-user authentication or Graph-change permission.
New-RG Contributor is not a SQL user grant and cannot grant Azure roles.

## Human-only RG and identity actions — instructions, NOT EXECUTED

**Do not run as part of P0.** Owner confirms final name, North Europe (proposed
co-location, capacity/offer eligibility still unverified), principal and P2
approval sequence. Existing broad operator role does **not** authorize team
deployment. Team must not create the RG or grant itself permissions.

After required phase/owner clearance, the human uses their own authorized
session to create the RG and grant **an existing owner-supplied deployment
service principal** Contributor at **only the exact new RG scope**:

```powershell
# OWNER ONLY, FUTURE APPROVED ACTIONS. No commands below were executed.
$az = 'C:\Users\CristianLiberona\.azure-tools\cli-2.91.0\bin\az.cmd'
$subscription = '96db13cc-0d0b-45b7-816b-db6851d0be92'
$newRg = 'rg-opentrainingplus'
$region = 'northeurope' # owner must confirm approved region/capacity first
$deploymentPrincipalObjectId = '<OWNER-SUPPLIED-EXISTING-SERVICE-PRINCIPAL-OBJECT-ID>'
$scope = "/subscriptions/$subscription/resourceGroups/$newRg"
& $az group create --subscription $subscription --name $newRg --location $region
if ($LASTEXITCODE -ne 0) { throw 'RG creation failed; stop.' }
& $az role assignment create --subscription $subscription --assignee-object-id $deploymentPrincipalObjectId --assignee-principal-type ServicePrincipal --role 'b24988ac-6180-42a0-ab88-20f7382dd24c' --scope $scope
if ($LASTEXITCODE -ne 0) { throw 'RG-scoped Contributor assignment failed; stop.' }
```

Using object ID + principal type avoids a Graph lookup. This snippet does
not create a directory identity, remove wider grants or set subscription-wide
RBAC. Owner must supply proof the chosen deployment identity has **no broader
effective authority**, not just proof one scoped assignment exists; if it
already has inherited broad access, do not use it. Owner handles identity/
tenant prerequisites outside agent scope. Never grant Owner, User Access
Administrator, subscription Contributor or data-owner rights as a shortcut.

Owner returns: approved RG ID/location; assignment role/scope and redacted
effective-access verification; approved principal reference; authentication/
CI mechanism with no secrets in artifacts; explicit P2 approval and cost-gate
evidence. No credentials, recipient PII or access tokens in handoff.
Missing provider registration or capacity outside RG is owner-only, not
permission for the deployment identity to broaden scope.

Owner/authorized DBA must separately supply approved new SQL authentication,
least-privilege system-MI contained-user grant/bootstrap and connectivity
design. **No team temporary old SQL firewall rule/auth change** is allowed
for backups. If backup access needs configuration, owner performs it and
records original state and reversal; no SQL probe/export in P0.

## Phase separation / open inputs

| Gate | Outcome / required input |
|---|---|
| Cloud P0 evidence | Supplied for Lead review, not a declaration all-team P0 is complete. |
| Local P1 | Cost proof is **not** a local-build blocker. After Lead marks P0 done, build/test Linux Node24 ZIP, native dependencies, bounded resources and DB-free status code paths without requiring SQL. DB behavior/integration and restores are **unverified**; local DB setup declined, no old Azure SQL proxy. No Azure creation. |
| P2 | **BLOCKED**: P0/P1 completion + explicit approval; human RG + exact-RG Contributor identity; region/runtime/free-SQL eligibility; new SQL MI access; currency/notification/backup/transfer/old-overlap **strict whole-footprint EUR5 bound** all outstanding. Budget is never a cap. |
| P3 | New-platform authorized E2E/auth/Android and **48h** cost/quota observation **NOT DONE**. |
| P4 | Both SQL export forms **each locally test-restored**, redacted settings backup, logos/data preservation, P3 pass/48h and written owner approval of exact teardown plan **NOT DONE**. |

No paid upgrade, SQL paid continuation, weakened cap or forced currency/tax
assumption is recommended. If whole-footprint pre-consumption cap proof
cannot be supplied, do not deploy; owner receives the unresolved gate.

External smart-detection action group in `terrahybrid-rg` and prior USD10
subscription budget are known dependencies, **unqueried and untouched**.
Owner handles external review/DNS/tenant work. No “zero orphan” assertion.
