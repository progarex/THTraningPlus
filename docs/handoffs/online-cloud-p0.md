# Online cloud P0 — evidence and deployment gates

**Owner:** Cloud engineer. **Checked:** 2026-10-22. **Status:** design recommendation, not deployment approval.

Read the supplied Online Platform spec. Only this handoff is owned/changed; Lead owns ADRs, contracts, open questions and phase completion. No infrastructure, identities, credentials, cloud sessions or billable resources were created/accessed. Research requests contained public documentation URLs only, not repository contents. Public documentation proves service behavior, **not this subscription's eligibility, regional capacity or permissions**.

## Proposed defaults for Lead approval

- Functions runtime **4.x, .NET 10 LTS, isolated worker**. .NET 10 is supported and LTS through November 14, 2028; .NET 8 support ends November 10, 2026. Do not start a new service on .NET 8. [1–2]
- Prefer **Linux Flex Consumption**, on-demand only, **zero always-ready instances**. Start the sizing experiment at 2,048 MB; compare 512 MB under load rather than assume it suffices. Fallback is **Windows classic Consumption**, not Linux classic: .NET 10 is not supported on Linux Consumption. Selection still depends on region, eligibility and measured cost. [1,3–4]
- Propose **West Europe** for SQL, API, storage and monitoring; **Spain Central** is an alternate candidate, not automatic failover. Both are **unverified for the actual subscription, free SQL configuration, Flex .NET 10 stack, quotas and capacity**. Use the same approved region for dev/prod, separate resource groups and databases. Do not create the first free SQL database until region choice is approved: current SQL documentation warns the first region chosen through Advanced configuration fixes the region for subsequent free databases in the subscription. [4–6]
- SWA **Free**, static React SPA only, direct HTTPS calls to standalone Functions; MSAL authorization-code/PKCE sign-in against an External ID customer tenant. No SWA managed API, API linking or built-in custom authentication. JWT validation and database-backed role checks remain API responsibilities; CORS is not authorization. [9]
- Azure SQL **General Purpose serverless free offer**, hard stop at free-limit exhaustion; private logo blobs, managed identity and short-lived user-delegation SAS; workspace-based App Insights. Production requires explicit acceptance of free SQL/SWA **no SLA**, cold starts and month-end SQL unavailability. [5–6,9]

**Residency qualification:** regional resources are an EU proposal, not a blanket GDPR guarantee. SWA globally distributes static assets; never embed personal data/tokens in its assets. External ID tenant geography, diagnostic destinations, backup redundancy and public read delivery must be separately approved. Strict “all data stays in EU” interpretation is a Lead/privacy gate.

## Verified allowances and cost model

| Service | Official allowance / boundary | Proposed operating assumption |
| --- | --- | --- |
| Flex Functions | 250,000 executions + 100,000 GB-s/month, **per subscription**, shared by apps; on-demand grants apply on eligible paid consumption subscriptions. Always-ready has no free grant. Minimum execution billing period 1,000 ms, then 100-ms rounding. [3–4] | dev + prod share these grants; no always-ready. Account for SQL-resume waits, retries and background triggers. |
| Classic Consumption | 1 million executions + 400,000 GB-s/month, per subscription across apps, eligible paid consumption subscriptions. Its memory/duration accounting differs from Flex. [3] | A genuine alternative on Windows if eligibility/availability and benchmarks favor it; not an extra per-environment allowance. |
| SQL free offer | **Per database:** 100,000 vCore-seconds + 32 GB data + 32 GB backup/month for subscription lifetime; up to **10 free databases/subscription**, no unused compute rollover. New databases only. Most subscription types supported; Students Starter excluded. [5–6] | One free database per environment, subject to unused slots and actual eligibility. Not 100,000 seconds per user or per resource group. |
| External ID core | First **50,000 monthly active users** free; unique authenticating users, not sign-ins. MAU aggregation includes linked workforce/external tenants; premium add-ons have no free tier. [7–8] | Fewer than 2,000 launch MAU; no paid SMS/M2M/go-local add-ons assumed. Tenant billing linkage must be configured. |
| SWA Free | Static hosting free, no SLA; managed APIs only, preconfigured built-in providers only. Published quotas include 100 GB monthly bandwidth, 250 MB/environment, 500 MB across environments, three preview environments and two custom domains. No Free bandwidth overage option. [9–10] | Separate dev/prod apps; never depend on Free supporting BYO Functions or custom built-in auth. |
| Storage | Standard LRS Hot is metered storage, transactions and applicable transfer; Functions host/deployment storage is also metered. [17] | Model 0.1 GB logos + 1 GB host/deployment data initially, 10,000 writes/100,000 reads monthly, 1 GB outbound; benchmark actual host traffic. No assumed perpetual free storage. |
| Monitoring | Workspace ingestion/retention and some alerts are billable; caps are not exact monetary limits. [11–12] | Sample host **and** isolated-worker telemetry; aim for 0.3 GB/month total, explicit short retention within included terms. Do not assume an unverified free ingestion allowance. |

**Illustration, not forecast:** 30,000 total dev/prod HTTP executions/month, 2-GB Flex instances, one billable second per nonoverlapping execution gives approximately **60,000 GB-s**, inside both Flex grants if other apps have not consumed them. Concurrency changes instance-active-time accounting; cold SQL waits can dominate. A more active launch of 2,000 users × four calls/day × 30 days = **240,000 executions / approximately 480,000 GB-s** under the same serial assumptions: execution grant nearly fits but duration grant does not. Five owners polling once/minute for eight hours × 22 days add **52,800 calls/month** before other traffic.

SQL is the main feasibility risk: at the 0.5-vCore idle billing floor, 100,000 vCore-seconds buys at most **55.6 online hours/month (1.85 hours/day over 30 days)**, less when CPU/memory billing rises. A 15-minute idle tail alone costs at least 450 vCore-seconds per wake; ten isolated wakes/day × 30 days costs at least **135,000**, before useful work. At a 60-minute tail, each wake costs at least 1,800. Continuous foreground polling or regular Android sync can keep SQL online even with very few users. “Fewer than 2,000 users” does not establish free-tier feasibility. [5–6,18]

**Monthly estimate formula:** Functions execution/duration overages at chosen region/currency rates + SQL overages (**zero by configuration, at the cost of availability**) + storage capacity/operations + transfer + monitoring/alerts + identity add-ons + optional DNS/domain/CI costs. Subtract applicable subscription-level grants only once. The published Functions pricing page returned dynamic `$-` rate placeholders, so no numeric EUR unit prices are asserted. Obtain a dated EUR calculator/export after subscription/region selection. **€0–5/month remains a target, not verified or guaranteed**, especially across both environments; taxes, custom-domain registration and CI parallelism are separate.

**Upgrade order:** first measure SQL wake frequency, memory/CPU and authorization-query cost. If free SQL does not fit, Lead chooses paid SQL availability versus an ADR-backed Cosmos evaluation; do not silently change datastore or billing. Tune caching/polling and Functions sizing next; Standard SWA only if its restrictions/SLA require it.

## SQL deployment contract and auto-pause correction

The following are design inputs for later Bicep, **not deployed infrastructure**. ARM reference `Microsoft.Sql/servers/databases@2023-08-01` exposes the required properties. Its old `useFreeLimit` description mentions one database; the current offer documentation states ten, so use current offer rules and validate the actual subscription. [5–6,13]

| Property / configuration | Proposed explicit value |
| --- | --- |
| SKU | `GP_S_Gen5`, tier `GeneralPurpose`, family `Gen5`, capacity `2` (serverless) |
| `properties.useFreeLimit` | `true`; without this, serverless is an ordinary **billable** database |
| `properties.freeLimitExhaustionBehavior` | `AutoPause`; paid alternative enum is **`BillOverUsage`** |
| `properties.minCapacity` | `0.5` vCore; validate numeric representation in selected IaC/API |
| `properties.maxSizeBytes` | `34359738368` (32 GiB) |
| `properties.autoPauseDelay` | Propose `15` minutes: current General Purpose documented minimum is 15, default 60. **Acceptance for the selected free-offer SKU is unverified**; confirm during P1 validation and update cost model if constrained. Never `-1`. |
| Backup / redundancy | `requestedBackupStorageRedundancy: Local`, at most seven-day PITR under hard-stop offer; no LTR, elastic pool or failover group |

Distinguish **idle auto-pause** (automatically resumes on a login attempt) from **monthly-limit pause** (unavailable until the next calendar month). `AutoPause` prevents SQL free-limit overage charges, not charges from other resources. A portal switch to “continue with additional charges” can restore access but is **irreversible back to free-limit AutoPause under current offer rules**; it is not a reversible incident toggle. Require Lead/cost-owner approval and a recorded estimate before selecting it. [5–6]

**Connection-pool gotcha:** recommend **`Pooling=false`** for this low-volume free-SQL workload, dispose connections promptly and use short-lived DbContexts. `Min Pool Size=0` is **insufficient as a deterministic pause guarantee**: Dispose normally returns the physical connection to a pool; idle cleanup is delayed (documented roughly 4–8 minutes), and reused pools/instances can keep sessions alive. Connection lifetime settings alone do not guarantee zero sessions either. Reintroduce pooling only after measured idle/pause tests prove the cost trade-off. SQL requires **zero sessions and zero user CPU for the full delay**. [14,19]

- `/meta`, uptime checks and availability probes must never query SQL. No warm-up SQL, open Object Explorer or recurring SQL keep-alives. Metrics alerts must use Azure Monitor, not a scheduled SELECT.
- Cache public directory responses with ETags. An `If-None-Match` request only saves SQL if the API has a valid cached representation; it is not inherently database-free. Cache eviction on scale-to-zero is expected.
- Private WOD responses/304s must still enforce current database-backed membership/role status per spec. Never use a shared private cache or stale authorization solely to save compute; reconcile revocation and polling behavior with Lead/Backend before approving the cost target.
- Resume is generally around a minute and can initially return SQL error 40613. Use bounded transient retries (`EnableRetryOnFailure`), idempotent write handling and a defined client/API retry budget; never retry month-limit exhaustion indefinitely. UI shows waking state; offline Android retains cached data. [19]
- Alert per database when **free amount remaining <30,000 vCore-seconds** (70% used), with a further critical threshold. Prefer platform metric alerts; verify actual available metric names/dimensions in P1. Monthly budget notifications are too delayed for this purpose.

## Identity, SQL bootstrap and explicit administrator inputs

Keep the **Azure resource/workforce tenant** (subscription, CI and managed identities) distinct from the **External ID customer tenant** (application users). Customer JWTs must not be treated as SQL credentials. Do not assume same-tenant IDs or cross-tenant directory privileges.

1. **Provisioning:** Azure DevOps ARM service connection using **OIDC workload identity federation**, restricted to approved pipelines/environments and narrow resource-group scope. Use the issuer/subject/audience generated by the current service-connection flow; do not hard-code historical issuer assumptions. Resource creation needs scoped Contributor-type permissions; role assignments additionally require an approved RBAC role-assignment privilege. Contributor alone cannot bootstrap all RBAC. Tenant app/federated-credential administration is separate from Azure RBAC. [15]
2. **SQL bootstrap:** configure an approved workforce-tenant Entra administrator **group** on the logical server, enable Entra-only authentication, establish approved network access, then have an authorized administrator create contained users for the runtime system-assigned MI and a separate migration identity. RBAC on the SQL resource **does not** create database users or grant SQL DDL/DML. Use `https://database.windows.net/` token audience. Never introduce a SQL password for convenience. [16,20]
3. **Directory lookup:** automated `CREATE USER ... FROM EXTERNAL PROVIDER` under a service principal can require the **logical SQL server's identity** to read Entra/Graph. This is not the Functions MI. Microsoft documents Directory Readers or more granular Graph permissions (`User.Read.All`, `GroupMember.Read.All`, `Application.Read.All`); directory-role assignment requires Privileged Role Administrator or higher. Choose minimum required permissions with the identity/security owner; do not give the runtime MI broad directory-read rights. If not approved, an authorized human SQL-admin bootstrap is a gate, not a silently bypassed step. [16]
4. **Runtime:** system-assigned Functions MI, encrypted SqlClient connection with `Authentication=Active Directory Managed Identity`, no SQL password and `Pooling=false`. Grant the requested `db_datareader`/`db_datawriter` only in the application database initially (schema-scoped equivalent preferred if approved), plus only required stored-procedure EXECUTE. No `db_owner`, schema migration, `ALTER ANY USER`, admin promotion endpoint or directory administration privileges.
5. **Migrations:** separate federated pipeline identity, contained SQL user and explicitly reviewed schema DDL grants for generated migration scripts. **EXECUTE alone cannot perform EF migrations**; migration requirements can include CREATE/ALTER/DROP and migration-history DML. No runtime-startup migrations. Temporary elevation, if unavoidable, must be separately approved, time-bound and revoked; use ordered deployment and rollback review.
6. **Storage:** runtime Blob Data Contributor scoped to logos container; user-delegation SAS issuance additionally needs `generateUserDelegationKey` at storage-account-or-higher scope (for example **Storage Blob Delegator** at account plus data rights at container). Container-only Contributor is insufficient for delegation-key issuance. Separate Functions host/deployment storage and its identity permissions from user-image access; no storage account keys in settings/pipelines. [21]

**Inputs required before any deployment/bootstrap** (values supplied/approved by owners, not discovered from credential stores):

- Azure subscription ID, workforce tenant ID, approved region/resource names, free-offer eligibility/slots, quota/capacity, provider-registration and Azure RBAC owner.
- SQL administrator group **object ID**, bootstrap operator, migration service principal **object ID and client ID**, CI federated service-connection configuration and network egress/firewall policy. Runtime MI principal ID is a deployment output; deletion/recreation requires a new SQL-user binding.
- External customer tenant ID/authority/issuer and geography; API application ID/audience/scopes; SPA and Android public-client IDs and exact redirect/logout URIs; tenant administrator/consent owner.
- First platform administrator's **External ID tenant ID + immutable user object ID**, environment, approval/ticket, expected existing application user and audit actor. The chosen user signs in once to create its JIT row; an approved one-shot, guarded transaction promotes **that exact identity**, verifies expected row count and records an audit event. Never auto-promote first registrant, email match, sample account or a public bootstrap endpoint. Repeat promotions require audited administrative authorization; define break-glass recovery with Lead/security.
- Admin custom domain/CORS origins, DNS owner, budget billing currency and recipients, SQL alert recipients, accepted cold-start/outage policy, production cost/SLA sign-off.

## Monitoring, local prerequisites and remaining deployment gates

Set both Application Insights and workspace daily caps; effective workspace-based cap is the lower value. Propose **0.1 GB/day per environment** initially, with 80% warning and cap-hit alert, then lower after measurement. This is a spike safety net, not the steady-state 0.3-GB/month target: 0.1 GB/day can admit about 3 GB/month **per environment**. Caps can overshoot and excess ingestion is billed; cap-hit monitoring gaps must be accepted. Filter/sanitize before ingestion, no emails/usernames/tokens/request bodies in telemetry, sample both host and worker, retain essential audit data separately. [11–12]

Propose **€10/month per resource-group** budget (or its approved billing-currency equivalent), notifications at 50/80/100%, and a subscription-level view covering both environments/shared grants. Budgets **do not stop or throttle resources**; usage may arrive 8–24 hours late and budgets evaluate daily. No automated resource deletion/shutdown is implied. [22]

**Local observations (PATH and .NET inventory only; no login/account/token/config/secret reads):**

| Tool | Observed | Required before relevant work |
| --- | --- | --- |
| .NET | `dotnet` exists; `--list-sdks` empty. Runtime `Microsoft.NETCore.App 8.0.32` and WindowsDesktop 8.0.32 only. | Install current patched **.NET 10 SDK**, not just runtime; pin approved SDK during P1. Cannot currently build the proposed API. |
| Azure CLI / Functions Core Tools | `az`, `func` not found | Current Azure CLI (Flex guide minimum 2.60.0; current SQL free-limit switches must exist), Core Tools v4 compatible with .NET 10. |
| Node / npm | Both not found | Supported Node LTS + npm for Vite, contract mocks and related tooling; not needed as the .NET API runtime. |
| Azurite / sqlcmd / Bicep | Not found | Azurite for local host storage; SQL tooling for approved migrations/bootstrap; Bicep via Azure CLI for P1 validation. An equivalent approved tool is acceptable. |
| Git | Present | No repository-wide changes, builds or dependency installs performed for this documentation-only task. |

**Unresolved blockers, explicitly not checked against Azure:** subscription access/eligibility and free grants already consumed by other apps; SQL free slots/region lock/SKU; Flex region, runtime and memory quota; tenant/Graph/SQL admin permissions; CI service connection/agent capacity; precise SQL network path. MI authenticates but does not bypass the firewall. Classic Consumption lacks Flex VNet integration; broad “Allow Azure services” is not a private network boundary. Lead/security must choose scoped public access versus paid/private-network controls.

**SWA CI caveat:** the official Azure DevOps `AzureStaticWebApp@0` task exposes a **deployment API token**, not an ARM OIDC service-connection input. ARM provisioning with federation does not by itself prove secretless SWA content deployment. P1 must validate a supported no-persisted-secret deployment path (for example authorized just-in-time token retrieval, masked and never persisted, only if Lead/security approves), or record the conflict with the “no secrets in pipelines” requirement. Do not fabricate OIDC-only task support or add a stored token. [23]

**Phase gates:** P0 handoff → Lead ADR/contract/security/test-plan approval → explicit P1 authorization → local tools and approved identity/region/cost inputs → IaC validation/what-if, then authorized dev deployment → verify SQL free flags, zero-session idle pause/resume, 70% metric alert, cold retry/idempotency, role separation and telemetry cap/budget behavior. Cost/availability acceptance must precede prod. No P1/P2 implementation is authorized by this note.

## Official sources

All accessed 2026-10-22; service/offer pages can change. Verify again before deployment.

1. [Functions isolated .NET supported versions](https://learn.microsoft.com/en-us/azure/azure-functions/dotnet-isolated-process-guide#supported-versions)
2. [.NET lifecycle](https://dotnet.microsoft.com/en-us/platform/support/policy/dotnet-core)
3. [Functions pricing: Flex and classic grants](https://azure.microsoft.com/en-us/pricing/details/functions/)
4. [Flex plan, billing, stack and quotas](https://learn.microsoft.com/en-us/azure/azure-functions/flex-consumption-plan) · [region/runtime prerequisite discovery](https://learn.microsoft.com/en-us/azure/azure-functions/flex-consumption-how-to)
5. [SQL free offer, eligibility, region and exhaustion behavior](https://learn.microsoft.com/en-us/azure/azure-sql/database/free-tier)
6. [SQL free-offer FAQ and limitations](https://learn.microsoft.com/en-us/azure/azure-sql/database/free-tier-faq)
7. [External ID FAQ: 50,000 free core MAU](https://learn.microsoft.com/en-us/entra/external-id/customers/faq-customers#external-id-pricing)
8. [External ID billing aggregation and add-ons](https://learn.microsoft.com/en-us/entra/external-id/external-identities-pricing)
9. [SWA plan restrictions](https://learn.microsoft.com/en-us/azure/static-web-apps/plans)
10. [SWA quotas](https://learn.microsoft.com/en-us/azure/static-web-apps/quotas)
11. [App Insights/workspace daily caps and overshoot](https://learn.microsoft.com/en-us/azure/azure-monitor/logs/daily-cap)
12. [Monitor ingestion and retention cost model](https://learn.microsoft.com/en-us/azure/azure-monitor/logs/cost-logs)
13. [SQL ARM/Bicep database property reference](https://learn.microsoft.com/en-us/azure/templates/microsoft.sql/2023-08-01/servers/databases)
14. [ADO.NET pool lifetime, Dispose and idle cleanup](https://learn.microsoft.com/en-us/dotnet/framework/data/adonet/sql-server-connection-pooling)
15. [Azure DevOps workload identity service connections and privileges](https://learn.microsoft.com/en-us/azure/devops/pipelines/release/configure-workload-identity)
16. [SQL service-principal user creation and server directory permissions](https://learn.microsoft.com/en-us/azure/azure-sql/database/authentication-aad-service-principal-tutorial)
17. [Functions pricing: separate storage billing](https://azure.microsoft.com/en-us/pricing/details/functions/)
18. [Serverless minimum compute, idle delay and billing](https://learn.microsoft.com/en-us/azure/azure-sql/database/serverless-tier-overview)
19. [SQL pause/resume conditions, latency and retries](https://learn.microsoft.com/en-us/azure/azure-sql/database/serverless-tier-auto-pause-resume)
20. [SQL Entra administrator configuration](https://learn.microsoft.com/en-us/azure/azure-sql/database/authentication-aad-configure)
21. [User-delegation key authorization and scope](https://learn.microsoft.com/en-us/rest/api/storageservices/get-user-delegation-key#authorization)
22. [Budgets: notifications, delay and no resource cutoff](https://learn.microsoft.com/en-us/azure/cost-management-billing/costs/tutorial-acm-create-budgets)
23. [Azure DevOps SWA deploy task authentication input](https://learn.microsoft.com/en-us/azure/devops/pipelines/tasks/reference/azure-static-web-app-v0)
