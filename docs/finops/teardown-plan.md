# Old RG teardown plan — NOT APPROVED / DO NOT EXECUTE

**Label: CloudFinOps · P0 · 2026-10-22 UTC.**

Exact deletion boundary:
`/subscriptions/96db13cc-0d0b-45b7-816b-db6851d0be92/resourceGroups/rg-opentrainingplus-dev`.
Inventory: [singleapp-inventory.json](singleapp-inventory.json).
Everything remains **unchanged**. This plan grants no deletion, export,
database connection, secret-settings retrieval or configuration permission.
Latest owner rule overrides earlier seven-day cleanup suggestions: all P4
gates below, including new P3 **48h**, are required; no invented substitute.

Owner has declined local DB setup and expressed indifference to the old RG.
**That is neither itemized teardown approval nor a backup waiver.** Old RG
stays read-only and kept. No Docker/local SQL is currently available per
reported checks; SQL executions and both local test restores remain
**unverified**, never substituted with old Azure SQL or invented evidence.
After the Lead marks P0 done, continue P1 work/tests not requiring SQL;
missing old backups/restores block P4, **not new local development**.

## Mandatory all-of gate ledger

| Gate | Evidence required | Current status |
|---|---|---|
| SQL `.bacpac` | Complete export, local protected path/hash/time/source, successful local test restore and schema/constraint/data validation | **NOT DONE** |
| Scripted per-table JSON/CSV data export | Table manifest/counts/checksums; separate local test restoration including schema/relationships; reconcile with bacpac restoration | **NOT DONE** |
| Redacted configuration/settings backup | Sanitized settings names/non-secret values, redacted secret entries, deployment/runtime/network/identity reference manifest; protected owner-only recovery source for actual credentials, never committed | **NOT DONE** |
| Other durable data | Logos and any needed host/deployment state preserved and validated; retention/privacy decisions for telemetry documented by owner | **NOT DONE**, contents never queried |
| New platform P3 | Authorized new environment E2E, auth/authorization/Android tests and **48h cost/quota observation** passed; no old dependencies/writes relied on | **NOT DONE** |
| Approval | Human owner approves **this exact plan/version and exact resource IDs** in writing after reviewing restore evidence, loss/rollback and external dependencies | **NOT DONE** |
| Permissions and controls | Owner confirms appropriate old-RG delete authority, all locks/deny/provider controls, and zero unauthorized writes; never reuse broad operator role as consent | **NOT DONE** |

An Azure retention-policy metadata record is **not** a verified backup.
Neither export success alone nor one restore standing in for both export
formats clears the gate. Keep sensitive exports off Git and restricted; report
only hashes/counts/results, no raw PII. P0 has made none of these exports.

## Hard control-plane boundary and backup access

Team permission in old RG is **read, then approved deletion only**.
**No temporary firewall allowlist, AllowAzureServices change, public-network
enablement, SQL auth/admin switch, role grant, lock removal, app setting edit,
stop/restart, monitoring disablement or retention change by the team.**
This remains true when a tool/export recipe says to open a firewall.

If backup access requires any configuration, the **human owner must perform
and record it separately**, including approved scope, duration and restoration
of original access. The owner must also arrange any required SQL data-plane
rights or private access; Azure Contributor does not grant SQL access.
No team Graph/tenant mutations or ad-hoc credential retrieval to bypass
Azure-AD-only authentication. P0 may not wake SQL even if it is currently
Online; exports need later explicit owner authorization.

Fresh RG locks returned `[]`; inherited subscription locks, deny assignments
and provider restrictions were **not exhaustively verified**. Owner resolves
any lock/control changes; the team may not remove them. New-RG Contributor
does not authorize deleting old RG, granting roles or creating the new RG.
Owner can execute final deletion directly rather than widening team access.

## Itemized deletion/preservation ledger

Every row is part of the eventual whole-old-RG deletion, **not an instruction
to individually delete it now**. Full IDs/SKUs are in the inventory JSON.

| Resource | Preserve / verify before loss | Dependency / deletion caution |
|---|---|---|
| `sql-opentraining-7s4tvvgebg/opentraining` GP_S_Gen5 | Both export formats locally restored; app migration reconciled | New app must use new DB, never this rollback source. No proof of tables/bytes yet. |
| `sql-opentraining-7s4tvvgebg/master` GP_SYSTEM | Owner-controlled needed security/system configuration manifest, sanitized | System DB follows logical server; not a user-data export substitute. |
| `sql-opentraining-7s4tvvgebg` logical server | Auth/network references and DBA recovery procedure | Firewall/admin/AD-only/retention children are lost with parent. Owner-only configuration if needed. |
| `stotlogoqyp4vgtbdj` Standard_LRS | Validated logo export/import to new SQL; ownership/privacy manifest | Private `logos` contents unknown; cannot presume empty. No target storage account. |
| `stothostqyp4vgtbdj` Standard_LRS | Owner retains needed deployment/host rollback material securely | `azure-webjobs-hosts`, `azure-webjobs-secrets`, `deployments`; no secret blobs read. |
| `func-opentraining-qyp4vgtbdj` Linux Function | Sanitized config and recoverable code artifact | Prior FC1 + deployment storage links. System MI disappears with app; do not manipulate directory objects manually. |
| `plan-opentraining-qyp4vgtbdj` FC1 | Historical runtime/SKU manifest | Retire only with old Function; not the new F1 plan. |
| `swa-opentraining-qyp4vgtbdj` Free | SPA source/build/config recovery and no active old API dependency | Empty linked-backend metadata does not prove clients migrated. DNS, if any, owner-only. |
| `appi-opentraining-qyp4vgtbdj` | Owner-approved telemetry retention/disposal decision | Prior workspace link. Do not retrieve telemetry/PII merely for teardown. |
| `log-opentraining-qyp4vgtbdj` PerGB2018 | Owner-approved retention/compliance decision | 30-day retention/0.1 GB cap not a restore/export proof or money cap. |
| `Failure Anomalies - appi-opentraining-qyp4vgtbdj` | Record external action-group reference | Detector inside RG may be deleted with RG; external group must remain untouched. |
| `opentraining-sql-free-70-percent-used` | Record existing 70% warning config | Preserve while old DB remains; delete only as part of final approved RG loss. |
| `ag-opentraining-owners` | Owner checks whether any external consumers rely on it | In-RG group unlike external smart-detection group. No orphan/consumer absence proven. Recipient PII not exported. |

Supplemental ledger: four blob containers, SQL firewall/admin/AD-only/
seven-day-retention children, six in-RG role assignments (exact IDs in prior
`rg-inventory.json`). Owner reviews how provider-scoped assignments/identities
are removed with parents and any surviving references; no separate IAM cleanup
or directory writes by the team. Unknown children/consumers must be acknowledged
at approval, not labeled absent.

## Future approved P4 sequence — not executed

1. Revalidate exact scope/inventory and owner approvals; compare resource drift
   against this ledger. Reconfirm both local restores, sanitized settings
   backup and durable-data coverage. Preserve evidence outside the old RG.
2. Confirm new P3 pass/48h, all clients on same-origin new app/new API, no
   dependency on old SQL/logos/host/identity. Read-only evidence only until
   deletion approval. Owner handles DNS/access/control changes separately.
3. Owner verifies/delete authorizes controls and RBAC; approval explicitly
   records irreversible data loss and new system's independent access.
4. **Only after all gates**, owner or explicitly authorized old-RG deleter
   requests **whole-group deletion** using `az group delete` with the exact
   subscription and `rg-opentrainingplus-dev`. Do not run under current P0.
   No force flags, implicit yes, side cleanup or paid resource creation.
5. Verify terminal deletion success and exact old RG GET returns 404; if
   deletion fails, capture failed resource IDs and stop for owner resolution.
   Do not silently change locks/firewalls/roles to retry.
6. Reconcile deleted resources against inventory and record remaining
   references/unknowns. **RG 404 is not proof of no orphans elsewhere.**
   Owner supplies outside-boundary verification; team cannot broaden scope.
7. Record final actual cost when billing ingestion catches up; residual
   billed usage/deletion-time charges can arrive later. No zero-cost claim
   from empty rows or group absence.

## External dependencies: explicitly leave untouched

- External action group in `terrahybrid-rg`:
  `/subscriptions/96db13cc-0d0b-45b7-816b-db6851d0be92/resourcegroups/terrahybrid-rg/providers/microsoft.insights/actiongroups/application insights smart detection`.
  Known from prior in-RG detector reference only; destination not inspected.
- Existing **USD10 subscription budget**, prior handoff only; not read,
  modified, deleted or represented as the new EUR5 RG budget.
- Tenant/External ID/app registrations, subscription-level IAM/locks, DNS and
  anything else outside exact old/new boundaries are **human-only**.

Do not delete these to manufacture “zero orphans.” Owner report is required
to resolve external leftovers, never an agent's unsupported zero claim.

## Recovery and rollback

**Before deletion:** rollback means preserving old stack/config unchanged;
new-system switchback/DNS actions remain owner-controlled. No presumed access
or data synchronization is established by this report.

**After deletion:** rollback is **not instant and not guaranteed**. Locally
verified bacpac and scripted restores are the recovery basis, not assurance
that original names, managed identity, endpoints or permissions can be
recreated. SQL free offer cannot be applied to an Azure restore/copy [SQL FAQ](https://learn.microsoft.com/en-us/azure/azure-sql/database/free-tier-faq?view=azuresql);
recovery to a fresh eligible free DB would require reviewed schema/data import
and separate approval. No paid restore target/backup storage or tenant
recreation is authorized. Owner must accept this before written approval.
