# Current P0 cloud cost assessment and historical feasibility

**Produced by: Cloud & FinOps Engineer — 2026-10-23 — P0 only.**
Authority: the latest full “Build & Deploy” specification, sections 0–8.
No Azure resource reads or mutations, directory calls, deployments, SQL probes,
cost observations or sign-offs were performed for this update. Public Microsoft
documentation was checked using Azure documentation tools and linked pages.
The owner reports previous resources deleted; this is not a verified inventory.
Do not reread the old RG or treat its historical measurements as current facts.

The active target is **from scratch** in **`rg-opentrainingplus` only**:
one Linux F1 plan, one Node/React Web App serving SPA and API from one ZIP,
one SQL logical server/free-offer database, and one RG budget. Default-domain
HTTPS, system-assigned Web App identity for SQL, logos in SQL, built-in log
stream, no SQLite. No Functions, SWA, Container Apps, External ID, telemetry
resources, Key Vault, Storage, registry, CDN or Front Door.

**Cost position: €0 target, €5/month RG budget with 50/80/100% alerts.
Not a verified €0 bill, hard currency cap, or deployment approval.**
The latest specification asks for a 48-hour cost/quota observation in P4;
none exists yet. Earlier demands for a mathematically enforceable whole-RG
€5 ceiling and retained old infrastructure below are **historical, not new
requirements imported into this specification**. The Lead decides phase gates.

## Official current product limits — not subscription acceptance

Checked 2026-10-23. Quotas are not measurements or guaranteed launch capacity.

| Service / limit | Verified guidance and required design response |
|---|---|
| Linux F1 and Node | Microsoft's [Node quickstart][p0-node], **VS Code / Deploy to Linux**, explicitly recommends **Node 24 LTS** and **Free (F1)**. Its Azure CLI example is **paid P0v3**, not permission to copy it. Use precompiled code and Linux-compatible production dependencies; bind to platform `PORT` on `0.0.0.0`. |
| F1 CPU | [Limits][limits]: **3 CPU minutes per 5-minute window; 60 CPU minutes/day**. [Enforcement][quotas]: CPU excess stops the app with HTTP 403 until reset; daily reset midnight UTC. CPU minutes are not uptime minutes. Password hashing, deployment/startup and app-key cache refresh require headroom. Build in CI rather than consuming host quota. |
| F1 RAM / disk | **1,024 MB per plan** (table row “Memory (1 hour)”), **1 GB total plan content**. Memory excess temporarily stops the app; disk excess makes writes, including logs, fail. Measure whole-process RSS and unpacked app/dependencies, not just ZIP bytes. Bound log files. |
| F1 outbound | **165 MB per app/day**, reset midnight UTC; excess causes quota HTTP 403 until reset. Hash/cache static assets, compress fonts, use ETags and bounded payloads. This host quota does not establish a cap on every Azure transfer meter. |
| F1 availability / scale | One shared instance; no Always On, slots, scale-out or SLA. Default `*.azurewebsites.net` wildcard TLS; no custom domain/TLS on Free. Idle/cold starts and quota downtime are expected. No keepalives or automatic paid upgrades. F1 is documented for development/testing. |
| F1 architecture | Generic limits table says **32-bit**; the explicit Linux Node quickstart establishes product availability, not this application's native-module architecture compatibility. Test the actual Linux package; do not infer Linux runtime ABI solely from the generic table. |
| SQL allowance | [Free tier][sql]: **100,000 vCore-seconds/month, 32 GB data, 32 GB backup per database**, up to **10 free databases/subscription**, for subscription lifetime. No carry-forward. At a sustained 0.5 vCore compute floor, 100,000 / 0.5 / 3,600 ≈ **55.6 awake hours/month** before considering memory-based billing/higher activity: illustrative upper envelope, not a measured usage forecast. |
| SQL hard stop | Explicit **`useFreeLimit=true`** and **`freeLimitExhaustionBehavior=AutoPause`** are mandatory. Omitting the free flag creates a billable serverless DB. At free exhaustion DB is inaccessible until next calendar month. Never select `BillOverUsage` automatically; switching to paid continuation cannot be undone to free [sqlfaq]. Exhaustion pause differs from ordinary idle auto-pause. |
| SQL backup / restore | With free-limit AutoPause: **up to 4 vCores, 32 GB**, **seven-day PITR**, **locally redundant** backup, **no LTR** [sqlfaq]. Free applies only to a **new** DB, not restore/conversion; copying requires conversion to paid. A `.bacpac` export/import/restore drill is not covered merely by declaring the source free; owner must approve tooling, secure local destination, temporary target and any charges first. No Storage resource may be silently added. |
| SQL sleep | Open connections/SSMS Object Explorer prevent idle pause. Pool minimum **0**, short idle timeout, no DB-backed status/health/readiness/keepalive. [ADR 0019](../adr/0019-web-sessions-and-android-app-keys.md) records the owner's accepted **lazy key-cache refresh on non-status requests**, at most every ten minutes, **not a background timer**. Empty/expired cache status must not acquire SQL; prove fail-closed behavior and explicit warm-up in later tests. |
| SQL 70% warning | Official free-offer page documents a **no-cost metric alert**. Use **Free amount remaining ≤30,000 vCore-seconds** (70% consumed), not its example 10,000 threshold. Delivery channel/action-group cost and allowed extra-resource scope require an ADR/cost justification because the spec's resource allowlist has no alert/action group. Warning is not enforcement; do not wake/query SQL to monitor it. |
| RG budget | [Budgets][budget] notify, **do not stop resources**. Cost data normally arrives 8–24h late; evaluation every 24h. Confirm scope's billing currency: amount `5` in USD is not €5. EUR thresholds are **€2.50/€4/€5**. Confirm recipients and delivery; never promise a spending cap. |

### Region and offer prerequisites — still unresolved

**No region has been selected or capacity verified by this assessment.**
`spaincentral` and `westeurope` are spec examples, not proven available for
this subscription. Record one approved EU co-location in an ADR **before**
owner bootstrap. F1 Linux regional capacity and SQL offer eligibility are
separate from the RG's metadata location; do not silently put SQL elsewhere
or fall back to B1/P0v3/paid SQL.

Current [SQL guidance][sql] says most subscription types qualify, but
**Microsoft Azure for Students Starter does not**. The first free database's
region selected through Advanced configuration applies to all free databases
in that subscription and cannot be changed. Deleting old resources must **not**
be assumed to reset that selection. [FAQ][sqlfaq] says a deleted free database
slot can take **up to one hour** to become available. The owner must supply
offer/slot/region evidence without the team enumerating other RGs; if the
locked region conflicts with EU co-location, stop for a Lead/owner decision.
No subscription-wide provider, capacity, billing or other-RG reads are
authorized by this document. Provider registration, subscription-policy/deny
constraints and quotas need owner-supplied confirmation; bootstrap does not
register providers or change subscription settings.

## Owner-run bootstrap, not executed

[`infra/bootstrap.sh`](../../infra/bootstrap.sh) was absent at assessment
start and is supplied as an explicit **two-stage owner-only** tool. Without
`--apply`, it validates inputs and prints a plan with **no Azure calls**.
Run with Bash, Azure CLI and Python 3 after the owner's own tenant sign-in.
No account secrets, client secret, certificate, bearer token or SQL password
is generated or printed. Returned tenant/client/object IDs are identifiers.

Prerequisites are **distinct permissions**, not “subscription Contributor
is enough”: subscription-level RG creation, role-assignment write on the
new RG (Owner or suitably scoped RBAC administrator), Entra permission to
create/manage this app/SP/federated credential, and Azure DevOps permission
to create/manage the service connection. If app registration is disabled,
an authorized directory administrator/Application Developer is needed.
No permission escalation, broad role grant or existing credential reuse
is automated.

1. After Lead/owner P2 clearance, run the `identity` stage with explicit
   subscription UUID, tenant UUID and ADR-approved EU region. It creates
   **only** the fixed RG and a **single-tenant secretless app registration +
   service principal**. It grants no role yet. Save the emitted application
   object ID immediately; don't blindly rerun identity stage after partial
   failure (display names are not unique; it would create another app).
2. Create a **manual Azure Resource Manager / workload identity federation**
   service connection draft in Azure DevOps using returned client/tenant IDs,
   targeting **`rg-opentrainingplus`**. Do not authorize all pipelines.
   Copy the exact **issuer and subject identifier** from that draft.
   [Current DevOps guidance][p0-wif] uses Microsoft Entra issuers by default;
   old `vstoken.dev.azure.com` issuers retire **2027-07-01**. Do not construct
   an issuer or `sc://...` subject from an old example.
3. Run `federation` stage with the **same application object ID**, exact
   issuer/subject and `--apply`. It checks the existing app has no secret,
   certificate or requested API permissions; refuses other/changed federated
   trust; uses audience **`api://AzureADTokenExchange`**; grants built-in
   **Contributor** (`b24988ac-6180-42a0-ab88-20f7382dd24c`) only at
   `/subscriptions/<id>/resourceGroups/rg-opentrainingplus`.
   Its deterministic assignment name and exact credential comparison permit
   a safe federation-stage retry after propagation/partial failure.
4. Owner finishes **Verify and save**, authorizes only the reviewed pipeline,
   and supplies evidence the identity has **no broader direct, inherited,
   group-based or directory authority**. The script creates no broad grants,
   but cannot prove absence of them without forbidden wider inspection.
   Wait/retry after propagation; do not add subscription Contributor to fix
   a failure. No actual federation/token exchange was tested in P0.

The owner bootstrap is the **explicit exception** for subscription RG creation
and creation of this deployment identity in the directory. Its exact account/
app/SP/credential operations are owner-only; these are not permission for
the agent or later pipeline to inspect the tenant or other resources.
App registration avoids adding a user-assigned managed identity ARM resource
outside the specification's allowed footprint. It is CI workload identity,
**not end-user Entra authentication** and not the Web App's system identity.
After bootstrap, deployment uses that RG-only service connection; every
resource read/write stays in this RG. RG Contributor cannot grant Azure RBAC,
does not grant SQL data access, and is powerful enough to provision paid
resources **within** the RG: reviewed IaC/pipeline controls, not RBAC alone,
must prevent them.

## Whole-footprint cost proof and later observation

| Item | Conditional cost position | Evidence still needed before acceptance |
|---|---|---|
| F1 plan + Web App | €0 compute while F1 stays selected; default TLS included | Exact approved Linux F1 region/capacity, runtime/package/RSS fit, no upgrade/build automation/extra services. |
| SQL server + free DB | €0 within documented free limits with exhaustion AutoPause | Eligibility/slot/region evidence, deployed free flags/max size/idle delay/backup retention, managed-identity contained-user connection. Owner/DBA Entra administrator setup and least-privilege runtime grants are separate from CI Contributor. |
| Backup / transfer | Included allowances are documented, not unlimited transfer/restore grants | Offer-specific backup behavior, same-region network path and any independently metered outbound/inter-region traffic; no assumption of unused shared grants. Secure `.bacpac` procedure and separately approved test target/cost. |
| Budget + warning | Budget notifications; free-offer metric rule documented no-cost | EUR billing basis/recipients, allowed alert resources and notification costs. No paid SMS/voice/telemetry dependency added by implication. |
| CI, artifacts, local SQL | Outside F1 hosting; not assumed free | Owner's Azure DevOps entitlement/agent/artifact retention limits; SQL Server Developer container for nonproduction only; no cloud SQL proxy for local tests. |
| Actual new-RG cost | **Unknown, not zero** | RG-scoped ActualCost rows, period, currency, ingestion delay, per-resource meters. Empty rows/no deployment are not €0 proof. |

At authorized P4, attach **48 h** of light-use observations with UTC start/end,
exact RG/resource IDs/SKUs, cost scope and billing currency, lag-aware actuals,
F1 short/daily CPU, memory/content/outbound quota headroom, cold-start/resume
retry timings, SQL free remaining/consumed and pause state. Demonstrate
`/api/app/v1/status` leaves SQL paused and no keepalive wakes it; distinguish
quota 403 from application auth failures. Separate observed cost from a
monthly extrapolation and from any contractual cap. No report, restore,
runtime acceptance, QA/Security approval or deployment is claimed here.

Upgrade paths are documentation only: F1 → **B1** for CPU/custom-domain needs;
SQL free → paid serverless only after owner-approved ADR/current regional
quote and budget review. SQL paid continuation is **irreversible to free**.
Do not build automatic fallback or treat a budget email as authorization.

## Prepared single-app IaC — not provisioned

Under the Lead's extended ownership authorization,
[`infra/main.bicep`](../../infra/main.bicep) is a new **RG-scoped** template,
not a change to legacy `infra/azure`. Every resource is conditional on the
exact RG name `rg-opentrainingplus`; another scope produces no resources and
an explicit refusal output. Deployment code must also check subscription/RG
before invoking it; a matching name alone does not establish subscription
authorization.

It declares F1 Linux/Node24, one HTTPS-only Web App/system identity, explicit
managed-identity SQL settings, secure signing-key/pepper parameters, disabled
Oryx/server-side build, one Entra-only SQL server/new free DB (2 max/0.5 min
vCore, 60-minute idle pause, 32 GiB, free-limit AutoPause, local backup,
seven-day retention), and a monthly amount-5 budget with email alerts at
50/80/100%. `PUBLIC_ORIGIN` uses the actual platform-returned default hostname,
not an assumed hostname pattern. The required `confirmedBillingCurrency=EUR` input is **owner
attestation only**, not an API currency conversion.

The SQL firewall defaults **closed** (no allowed IPs; no blanket “Allow Azure
Services”). Owner/DBA must review the Web App's outbound IPs after authorized
provisioning, redeploy the same template with `sqlAllowedIpv4Addresses`, and
separately authorize migration/DBA access. F1 lacks private networking; do not
assume firewall rules confer SQL data rights. Owner/DBA must create/grant the
Web App identity's least-privilege contained user, separately bootstrap the
migration principal, then migrate/seed/deploy and warm the key cache. Empty IPs
and absent contained-user grants deliberately leave connectivity unready.

An **optional**, default-off `sqlQuotaAlertAdr` parameter enables only
`Microsoft.Insights/metricAlerts` and an email-only
`Microsoft.Insights/actionGroups` in the same RG, with no workspace,
Application Insights, Log Analytics, SMS/voice or other compute. Rule:
`free_amount_remaining` / Minimum / **≤30,000**, 5-minute evaluation,
15-minute window, one DB. Set this parameter **only after** an approved ADR
allows these extra resource types and proves channel costs. An ADR string is
an approval record supplied by the owner, not a technical validation of it.
Leaving it empty creates neither extra resource; it also means the mandatory
70% warning is **not configured** and its acceptance gate remains open.

Exact deployment inputs: approved `location`; existing DBA Entra object ID,
login and User/Group type; billing-currency confirmation; valid current-month
`budgetStartDate` (`YYYY-MM-01`); nonempty verified recipient email array;
secure JSON `jwtSigningKeys` (base64 values ≥32 random bytes), matching
`jwtActiveKeyId`, secure base64 `appKeyPepper` (≥32 random bytes); approved
IPv4 list when connectivity is needed; separately approved quota-alert ADR.
Never put secure values in committed parameter files, command examples,
outputs or CI logs. Bootstrap does not supply application secrets or SQL
data-plane permissions. The template does not install code or prove runtime,
offer eligibility, notification delivery or cost.

## Changes needed outside this assessment's ownership

Only this file, `infra/bootstrap.sh` and the newly authorized
`infra/main.bicep` are changed.

- `infra/azure/main.bicep` remains the old **FC1 Functions + two Storage +
  Application Insights/Log Analytics** design; do not deploy it into the new
  RG. Use the separately reviewed new template in approved P2, not this one.
- `infra/azure/Deploy.ps1` defaults to old `rg-opentrainingplus-dev`, including
  different host/SQL regions; old verification/configuration scripts must
  not be run against deleted resources. New exact-RG guarded deployment and
  MI/SQL admin/migration grants need reviewed implementation.
- `infra/azure/budget.bicep` defaults to **10 billing-currency units**, not
  verified EUR5; retain 50/80/100 notifications but fix amount/recipient
  proof in its owner's change. Review SQL alert threshold/channel footprint.
- `azure-pipelines.singleapp.yml` currently tests/builds/publishes a Linux ZIP
  using isolated CI SQL; it has **no Azure WIF service connection, provision,
  ZIP deployment, migration or seed stages**. Those require P2 approval,
  reviewed ordering and protected secrets; don't claim continuous deployment.
- Lead-owned ADRs/handoffs and `singleapp-cost-model.md` still contain old
  retained-RG, strict-cap or “no local DB” decisions. Reconcile them with this
  latest from-scratch/local-container spec, without rereading deleted RGs.
  SQL managed-identity provisioning, no-DB status/key refresh, cost observation
  and `.bacpac`/paid-upgrade runbooks remain explicit owner deliverables.

## Local validation evidence — Cloud & FinOps Engineer

On 2026-10-23, **Bash `-n` passed** for `infra/bootstrap.sh`. **Twelve
mock-only CLI checks passed**: help/no-call planning; invalid UUID, non-EU
region and missing federation-input refusals; identity stage without RBAC;
federation stage with exact RG Contributor; wrong subscription tenant,
wrong default directory tenant and wrong RG location refusals; matching
credential retry and changed-trust refusal. The real Azure CLI was not
invoked. Runtime owner prerequisites remain real Bash/Azure CLI/Python 3;
a Windows Store Python alias is not sufficient.

**Bicep CLI 0.48.1 offline compilation passed**, with no compiler diagnostics.
Compiled ARM assertions checked all ten resource declarations against the
allowed type set and scope guards, Linux F1, SQL free-limit AutoPause/32 GiB,
secure signing/pepper parameters, amount-5 budget/notifications, and the
default-disabled optional 30,000-vCore-second warning. These are static/mock
checks only, **not Azure what-if, provider acceptance, deployment, working
SQL access, notification delivery, cost proof or QA/Security sign-off**.
Project-local validation tool downloads were removed after checking.

### Current official references (checked 2026-10-23)

[p0-node]: https://learn.microsoft.com/en-us/azure/app-service/quickstart-nodejs?tabs=linux
[p0-wif]: https://learn.microsoft.com/en-us/azure/devops/pipelines/release/configure-workload-identity?view=azure-devops

Also used below: [App Service limits][limits], [quota enforcement][quotas],
[SQL free tier][sql], [SQL FAQ][sqlfaq] and [Cost Management budgets][budget].
The following historical assessment is preserved, **not active instructions,
current inventory, acceptance evidence or authority to touch old resources**.

## Historical ADR 0017 assessment (superseded target)

**Role: Cloud & FinOps Engineer**  
Updated: 2026-10-22, after the owner's follow-up decisions.
Scope: read-only P0; **no Azure writes, deployments or SQL probes**.

## Binding owner decisions and result

- **One small ASP.NET Core API**, with the existing database-backed
  username/password accounts and session/authorization protections.
- **No DAB, no Functions in the replacement, no Entra identity platform.**
  Retain the existing **SWA Free** and **SQL free-limit database**.
- **Strict, enforceable €5/month ceiling for the entire RG**; €0 remains the
  desired outcome. A conditional estimate, budget alert, delayed shutdown or
  assumption about unused subscription grants is **not acceptable**.
- **Result: BLOCKED. No studied host currently proves that entire-RG ceiling.**
  ACA Consumption does not provide the required hard currency stop. App Service
  Free **F1 code hosting** is a better *host-only candidate* because its compute
  is a free SKU with enforced quotas, not a shared-consumption free grant.
  It is **not yet a verified whole-RG cap** or an approved hosting change.

This revision supersedes this file's earlier “€5 planning ceiling” acceptance
language and ACA recommendation. It does **not** grant P1/P2/P3 permission,
approve any deletion, alter the existing inventory, or claim completion of the
Lead Architect's ADR/auth work. No alternative below silently relaxes the cap.

## Why ACA Consumption fails the strict requirement

[Official ACA billing][aca] gives monthly free grants of **180,000 vCPU-s**,
**360,000 GiB-s** and **2 million external HTTP requests**, **per subscription**.
Unused grant capacity is unknown and must not be relied on. After the grants,
consumption is billed. `minReplicas=0` eliminates compute consumption only while
zero replicas are running; `maxReplicas=1` limits concurrent allocation, not
monthly operating time, requests or data-transfer charges.

No supported ACA Consumption **€5 hard currency cap** was established.
Logging destination `none`, a single revision, concurrency limits and bounded
application work do not add one. A Cost Management budget is notification-only:
[Microsoft explicitly states][budget] that resources are not affected and
consumption is not stopped. Meter/data/alert delays also preclude treating a
post-billing stop as a strict ceiling.

**ACA is rejected for this requirement unless a separately verified,
pre-consumption enforcement mechanism covers every applicable meter and the
owner explicitly approves it.** No such mechanism is proposed as working here.
The earlier hypothetical “200 replica-hours within fully unused grants” is
withdrawn as an acceptance argument.

## Host-only alternative: App Service Free F1, code deployment

Proposed change **for approval only**: host the same single ASP.NET Core API as
compiled **code** on one **Free F1 App Service plan**, not a container, DAB or
another Function. Keep direct browser/native API access, existing SWA Free and
existing SQL. No custom API domain, paid TLS certificate, registry, extra
storage, paid plan, paid monitoring or new external service is part of this
candidate. Use the platform `https://<app>.azurewebsites.net` domain.

### Verified public facts and limits

Sources were read on 2026-10-22. These are product facts, **not a provisioned
F1 instance, subscription capacity check, compatibility test or SLA**.

| Topic | Verified fact | Meaning / limitation |
| --- | --- | --- |
| Fixed free compute | [App Service plan billing][plans] says the Free tier is the exception to compute charges. [Windows pricing][pricing] explicitly lists **F1 Free**, shared compute, 60 CPU minutes/day, 1 GB RAM and 1 GB storage. | This is a **free SKU**, not “free if this subscription has remaining ACA/egress credits.” Dynamic `$-` price placeholders elsewhere are not interpreted as zero. No paid upgrade/auto-upgrade is authorized. |
| .NET 10 code hosting | The [official ASP.NET quickstart][dotnet] explicitly selects **.NET 10 (LTS)**, **Windows or Linux**, and **Free (F1)** in its VS Code advanced creation path; it instructs skipping Application Insights. Its CLI path names `DOTNETCORE:10.0` for Linux and `DOTNET:10` for Windows. | **Documented product support: yes.** The CLI example chooses paid P0v3, so it must **not** be copied as an F1 deployment. Runtime installation, architecture and regional F1 capacity for this exact subscription remain unverified; no app exists to inspect. |
| Short CPU quota | [App Service limits][limits]: **3 CPU minutes per 5-minute interval** for Free. | [Quota enforcement][quotas]: app stops after excess; incoming requests return **HTTP 403** until quota reset. Not a billable CPU-overage upgrade. |
| Daily CPU quota | **60 CPU minutes/day**. | Stops with **HTTP 403** until daily quota resets at **midnight UTC**. Password hashing, startup and deployment/build work can consume quota; 60 CPU minutes is not 60 minutes of uptime or a request-count allowance. |
| Memory | Limits table: **1,024 MB per App Service plan**, row titled “Memory (1 hour).” | Quota documentation says memory excess **temporarily stops** the app. This is not a guaranteed 1 GiB available exclusively to managed application objects; validate full working set. |
| Process architecture | The [service-limits table][limits] lists **32-bit** application architecture for Free. | Verify the chosen OS/runtime/published binary combination; generic .NET 10 support does not prove that this API's build/native dependencies fit F1. |
| Filesystem | **1 GB total content per plan**. | Writes fail at the limit, including log writes; this is not automatic paid storage expansion. Keep only bounded deployed code and ephemeral operational data; do not store durable user data/logos here. |
| Outgoing bandwidth | Limits table: **165 MB**. Quota documentation specifies outgoing bandwidth quota **per app per day**, resetting at midnight UTC. | Excess **stops the app with HTTP 403 until reset**. This is a host traffic quota, **not proof that all Azure transfer meters for SQL/storage/other resources are included or stopped**. |
| Default-domain HTTPS | [Limits table][limits]: Free has **zero custom domains**, `azurewebsites.net` only, and wildcard `*.azurewebsites.net` TLS available by default. | Default-domain HTTPS is available without buying a certificate. “No custom-domain SSL” in pricing is not “no HTTPS on the default domain.” HTTPS-only configuration needs separate future authorization. |
| Availability / scale | Free is shared compute, **one shared instance**, no Always On, no autoscale, no deployment slots or SLA in the [limits table][limits]. [Quota documentation][quotas] calls Free/Shared development/testing tiers. [Pricing][pricing] says production workloads on Free/Shared are **not supported**. | Candidate is **dev / bounded proof-of-concept only**, not a supported production launch host. Owner must explicitly accept idle unloading/cold starts, quota shutdown and no SLA; a production requirement blocks F1 independently of cost. |
| Network integration | No F1 VNet integration or private endpoints in [limits][limits]. | Existing public SQL networking needs a separately approved safe connection design; do not add paid NAT/private endpoints to make the proof appear complete. No networking settings changed. |
| Backups / observability | Free does not include the custom scheduled backup feature in [limits][limits]. [Plan billing][plans] warns integrations may have their own charges. | No new backup storage, workspace, App Insights, external log drain, paid notification or availability test is proposed. Local filesystem quota does not cap external logging/backup bills. No backup or restore was performed. |

**Region/capacity status:** existing SQL is **North Europe**; current SWA and old
Function resources are **West Europe**. A future F1 candidate would prefer
North Europe co-location, subject to supported runtime/OS/region, residency and
available Free capacity. [App Service plan documentation][plans] states that
tier availability depends on OS, region and other factors. **Availability in
this exact subscription/region is unknown.** No subscription-wide region/provider
query, trial provisioning or plan creation was performed; none is necessary to
establish the current cost blocker. No substitution to a paid SKU is allowed.

### System-assigned managed identity: support and approval are different

[App Service's managed-identity documentation][mi] supports system-assigned
identities on web apps and specifies no paid-tier prerequisite in its documented
setup; it is not an explicit F1-by-runtime/region support matrix. **F1-specific
operation and SQL access have not been tested** and must not be reported as a
successful connection or a verified deployment capability for this subscription.

The same official page explicitly says enabling system-assigned identity creates
a **new Microsoft Entra service principal**, tied to that app, and deletion of
the app deletes the identity. Consequently:

- Do **not** conflate “no end-user Entra auth platform/app registrations” with
  “no new Entra object of any kind.” Under a literal no-new-Entra-object rule,
  enabling a new F1 system-assigned identity is **not permitted**.
- The current Function's system-assigned identity cannot simply be attached to
  a different App Service app. No existing reusable user-assigned identity was
  established in the inventory.
- Existing SQL ARM metadata is **Azure-AD-only authentication = true**.
  Application username/password accounts are **not** SQL engine credentials.
  Do not silently enable SQL password engine auth or create a login.
- The Lead must document a permitted backend-to-SQL access path, including
  whether the existing no-Entra decision explicitly permits Azure-created
  workload identity. Without that permission/proof, **host connectivity is
  blocked**. No identity, SQL permission, role or auth setting was changed,
  queried through Graph, or tested with SQL.

### Proposed bounded dev envelope — not a money-cap proof

Only if the owner authorizes further work: compile/publish the one API outside
the service under an approved CI allowance; use a single F1 plan/app and no
background jobs/SQL keepalives. Validate that the *whole process* stays below
1,024 MB and *all plan content* below 1 GB. CPU work must stay below **both**
3 minutes/5 minutes and 60 minutes/day; outgoing host traffic below 165 MB/day.
Keep operational headroom rather than sizing a user count exactly to quotas.

Set bounded requests/payloads, durable login throttling/lockout, bounded SQL
work/connections and no persistent polling; abuse may still exhaust CPU/egress.
Use direct clients with explicit CORS, default HTTPS and honest unavailable
states. Treat platform **403 quota shutdown** separately from an application's
authorization-denied response. SQL free-limit exhaustion can block service
until the next month even if F1 still has quota.

Neither “small launch usage” nor an application's rate limiter proves a strict
currency ceiling: deployment traffic, database backups, existing resources and
non-API callers can consume meters outside that limiter. No launch user-count,
password-hashing throughput or .NET 10 working-set capacity was measured.

## Whole-RG proof obligations: why F1 alone does not clear €5

The retained RG is not only the new host. Old resources remain preserved under
[deletion-plan.md](deletion-plan.md); **nothing in this host investigation approves
their deletion or early disablement**.

| Meter / obligation | Established | Missing proof / required gate |
| --- | --- | --- |
| F1 host CPU/memory/filesystem/response bandwidth | Free compute SKU; enforced stop/failure behavior documented above. Independent of shared ACA free grants. | Exact subscription/region/runtime and F1 identity behavior not tested. No new plan is authorized. Quotas are resource limits, not an RG-wide euro control. |
| Existing SWA Free | [SWA quotas][swaquotas]: 100 GB included monthly bandwidth at subscription level; **overage unavailable** on Free. Free app content limits apply. | Do not infer a paid overage meter from a shared allowance, and do not promise uninterrupted service if allowance is consumed elsewhere. No paid plan upgrade or extra service allowed. This does not cap other RG meters. |
| SQL free hard stop | Prior live ARM read: `useFreeLimit=true`, `freeLimitExhaustionBehavior=AutoPause`, 60-minute idle delay, minimum 0.5 vCore, 32 GiB max data; observed Paused. [Free tier][sql] includes 100,000 vCore-s, 32 GB data + 32 GB backup/month. | Hard-stop behavior is established for that free-tier database, **not every RG charge**. Never opt into paid continuation; [official limits][sqlfaq] say it cannot be reverted to free tier. No new SQL probe or keepalive. |
| SQL backups, retention and restores | [Free-tier FAQ][sqlfaq]: AutoPause tier limits PITR retention to seven days, uses locally redundant backups, no long-term retention. Existing policy reports seven days. | **No backup usage, recovery readiness or explicit >32-GB-backup exhaustion behavior was verified.** Generic [backup documentation][backup] describes storage consumption/charges; do not assume its general paid-tier rules automatically prove or disprove a free-tier backup cap. Obtain authoritative offer-specific overage/stop proof before accepting. Restore/copy targets can create paid resources and are not authorized. |
| SQL transfer / other networking | F1 has a daily host egress quota; North Europe co-location is only proposed. | Need exact applicability of inter-region/outbound/SQL transfer meters and whether any can bill independently despite the F1 stop. **No shared subscription “first N GB free” assumption may clear this gate.** No network price or hard stop across those meters verified. |
| Existing SQL metric alert/action group | [SQL free-tier documentation][sql] explicitly describes creating its free-amount metric alert **at no cost**. Existing alert is enabled. | Do not fabricate a paid rule fee; separately prove notification-channel eligibility/usage and all other action-group/monitor costs without relying on unused subscription notification grants. Delivery, channel configuration and actual billed amounts not verified here. Alerting is not the enforcement mechanism. |
| Old Function/Flex, host/logo storage, App Insights/workspace, smart detector | Inventoried live; preservation/cool-off still required. Workspace has 30-day retention/0.1 GB daily quota. | Actual cost and volume **unknown**. A logging cap is not a euro cap, storage has independent meters, and old telemetry/traffic can continue. No whole-RG ceiling can be certified during overlap without an independent enforceable bound. **No deletion/disablement authorization assumed.** |
| New monitoring/backups/third parties | None created/proposed as required host dependencies. Code hosting avoids a new registry. | CI/artifacts, email/SMS, external logging/backup, domains/certificates and existing third parties may charge independently. Excluding them from F1 compute pricing does not make them free. Do not add them without explicit cost/enforcement proof and approval. |
| Currency/taxes | Strict requirement is **EUR 5/month**. | Actual billing currency/amount remains unknown. No exchange-rate/tax basis or applicable immutable euro maximum verified. The known USD 10 subscription budget is neither an EUR quote nor enforcement. |

Even under genuinely bounded dev use, the facts above prove **zero F1 compute
charges while F1 is retained**, not a contractual **≤€5 whole-RG bill**.
Until every residual meter is either demonstrably non-billable or bounded by
pre-consumption enforcement whose worst case totals ≤€5 on the applicable
currency/tax basis, the result remains **BLOCKED**.

## Actual cost evidence retained — no refresh or invented zero

The previous exact RG-scoped `ActualCost` request succeeded:

| Evidence | Recorded result |
| --- | --- |
| Scope | Only `rg-opentrainingplus-dev`, subscription `96db13cc-0d0b-45b7-816b-db6851d0be92` |
| Period | 2026-09-22T19:41:44Z → 2026-10-22T19:41:44Z |
| Aggregation / grouping | `Sum(Cost)` / `ResourceId`; granularity `None` |
| Response | Columns `Cost`, `ResourceId`, `Currency`; `rows=[]`; `nextLink=null` |
| Actual total / per-resource costs / currency | **UNKNOWN**, not zero |

[rg-inventory.json](rg-inventory.json) persists that request/result. Same-day
resource creation makes ingestion lag plausible, not established. This follow-up
did **not** refresh Azure costs or inspect resources: only public documentation
and this owned cost-model artifact were used. No unrelated RG, tenant/Graph,
credential-store content, SQL/data-plane endpoint, subscription-wide cost or
region/provider-capacity endpoint was read.

Existing **USD 10 subscription budget**: known handoff only, **outside scope,
not read/modified**. A later permitted RG-cost observation could improve
measurement but **measurement is not enforcement**.

## Approval and exit gates

1. **Owner/Lead host decision:** consider F1 **only for dev/proof of concept**;
   accept quota-triggered HTTP 403, memory stops, filesystem failures, cold
   starts and no SLA. Do not claim production support. No host change approved.
2. **Auth/compatibility proof:** document the permitted SQL access path under
   “no Entra”; resolve workload-identity object creation explicitly. Later
   authorized tests must prove .NET 10 architecture/memory, F1 region capacity,
   password/session security and end-to-end SQL access without paid fallback.
3. **Strict-cost proof:** close every residual-meter/currency/backup/transfer/
   notification/old-stack-overlap gap above with authoritative hard-stop or
   non-billable terms. Use **zero assumed remaining shared grants**. A workload
   forecast, budget email or operator promise to react is insufficient.
4. **No implied cleanup:** preserve old resources until P2 verification and
   at least seven days after the last old dependency/write, then obtain separate
   exact-ID human approval with data/backup/rollback evidence. Nothing deleted;
   no P3 permission, backup or restore claim is made by this file.
5. **If proof cannot be supplied:** retain **BLOCKED** status. Do not provision
   ACA/F1, select a paid SKU, create an identity, opt into paid SQL continuation,
   delete resources to make an estimate fit, or label an unenforced estimate an
   “absolute cap.” Any different ceiling/scope needs a new explicit owner decision.

### Official references (retrieved 2026-10-22)

[aca]: https://learn.microsoft.com/en-us/azure/container-apps/billing
[budget]: https://learn.microsoft.com/en-us/azure/cost-management-billing/costs/tutorial-acm-create-budgets
[plans]: https://learn.microsoft.com/en-us/azure/app-service/overview-hosting-plans
[pricing]: https://azure.microsoft.com/en-us/pricing/details/app-service/windows/
[dotnet]: https://learn.microsoft.com/en-us/azure/app-service/quickstart-dotnetcore
[limits]: https://learn.microsoft.com/en-us/azure/azure-resource-manager/management/azure-subscription-service-limits#azure-app-service-limits
[quotas]: https://learn.microsoft.com/en-us/azure/app-service/web-sites-monitor#quota-enforcement
[mi]: https://learn.microsoft.com/en-us/azure/app-service/overview-managed-identity
[sql]: https://learn.microsoft.com/en-us/azure/azure-sql/database/free-tier?view=azuresql
[sqlfaq]: https://learn.microsoft.com/en-us/azure/azure-sql/database/free-tier-faq?view=azuresql
[backup]: https://learn.microsoft.com/en-us/azure/azure-sql/database/automated-backups-overview?view=azuresql
[swaquotas]: https://learn.microsoft.com/en-us/azure/static-web-apps/quotas
