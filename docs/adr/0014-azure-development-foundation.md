# ADR 0014: approved development Azure foundation

Role: Tech Lead. Status: accepted for development infrastructure and verified
in [the deployment record](../milestones/online-azure-dev-foundation.md).

The user explicitly approved provisioning, an exclusive resource group, the
provided Visual Studio Enterprise subscription, West Europe hosting, and a
North Europe SQL fallback after West Europe rejected SQL provisioning.

## Decisions from actual provider behavior

- Use only `rg-opentrainingplus-dev`; do not modify the existing unrelated app.
- West Europe SQL server creation returned `ProvisioningDisabled`. North Europe
  accepted a distinct new SQL server. Do not reuse the unrelated existing server.
- Free-limit SQL with AutoPause exhaustion **rejects 15-minute idle pause**;
  Azure requires its default 60 minutes. Configure 60 explicitly and retain
  `useFreeLimit=true` / `freeLimitExhaustionBehavior=AutoPause`.
- Use Flex on-demand/no always-ready, .NET 10 isolated, 2 GB as the supported
  baseline. It avoids Azure Files/storage account keys required by conventional
  hosting configurations. Right-size only after measured runtime tests.
- SWA Free is hosting only; no custom SWA authentication or linked paid backend.
- All storage is LRS Hot, HTTPS-only, private, shared keys disabled. Runtime MI
  gets host permissions and container-scoped logo data access plus delegation.
- SQL uses Entra-only authentication and the signed-in deploying user's immutable
  workforce identity as **development SQL administrator**, not platform admin.
  Move to an approved operator group before production. No SQL password.
- Public SQL networking plus Azure-services firewall access is a documented
  low-cost trade-off, not private networking: it permits network reachability
  from Azure, still requiring authorized Entra SQL authentication. Temporary
  operator IP access exists only during bootstrap and is removed in finally.
- Runtime SQL gets a custom role scoped to `app` DML and `audit` SELECT/INSERT,
  without DDL/audit UPDATE/DELETE/admin grants. Application tables/migrations
  and separate federated migration identity are still P1 work.
- Budget amount 10 uses the subscription billing currency; it is not necessarily
  EUR and not a spending cap. Notify resource owners at 50/80/100%.
  Workspace daily ingestion cap 0.1 GB and 30-day retention bound one meter;
  sampling must also be enforced/tested by future host and worker code.

## Gate boundary

Infrastructure deployment does not deploy the clubs API/Admin application or
create the External ID customer tenant/registrations. `CLUBS_API_ENABLED=false`
until supported identity configuration and real authorization tests exist.
No production readiness, cost guarantee, P1 closure or P2 permission is implied.
Actual resource/settings verification belongs in the deployment record.
