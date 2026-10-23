# Single-app cost model and P2 gate

**Label: CloudFinOps · P0 · 2026-10-22 · NO Azure writes.**

## Decision

Target **€0**, strict **€5/month maximum across the whole footprint**,
including migration overlap and independently metered dependencies. An RG
budget is **notification only, never a spending cap**. **P2 cost gate is
NOT SATISFIED.** This is not a blocker for P1 local implementation/CI;
phase completion and deployment approval remain the Lead/owner's decisions.
No assumed unused free grants, tax/exchange-rate assumptions, reaction-time
shutdown promise, paid fallback or auto-upgrade is accepted as proof.

This file covers the new one-ZIP Node target, not the superseded
ASP.NET + retained SWA design in `cost-model.md`. Its twelve same-day sources
were reused where relevant; ACA/SWA are not candidate target hosts.

Latest owner decision: **do not set up a local DB**. No Docker/local SQL is
available according to reported command/service/path checks. Once the Lead
marks P0 complete, P1 builds and tests **not requiring SQL** proceed; SQL
execution, integration and restore tests remain explicitly **unverified**.
No fake DB evidence and no old Azure SQL proxy are acceptable. Indifference
to old RG does not waive backups or authorize teardown.

## Exact proposed footprint — not provisioned

| Item | Required configuration | Cost position / unverified input |
|---|---|---|
| RG `rg-opentrainingplus` | Human-created only; fresh exact GET returned 404 | RG itself has no app compute meter; name/region owner approval outstanding. |
| One App Service plan | **F1 Free, Linux, code hosting**, no paid scale/upgrade | F1 compute is free [1,2]. Exact subscription/region capacity unverified. Existing FC1 is unrelated. |
| One Web App | Node **24 LTS**, TypeScript compiled ahead of deployment, Fastify serves SPA + `/api` from **one ZIP/same origin** | No second SPA/API host. Default-domain HTTPS, enforce HTTPS-only later; no custom domain/certificate purchase. Build/dependency compatibility and Linux working set must pass P1. |
| System-assigned managed identity | Platform-created with the Web App in approved P2 | No separate identity resource or External ID. Creates a platform-managed Entra service principal [5]; not end-user identity, and no Graph/directory mutation by team. SQL authorization is separate. |
| SQL logical server + one DB | GeneralPurpose serverless Gen5, proposed 2 vCore max / 0.5 min, 32 GB; **`useFreeLimit=true`, `freeLimitExhaustionBehavior=AutoPause`**, seven-day PITR/LRS within offer | New free-offer eligibility/slot/region not checked subscription-wide. No SQL copy/restore as a “free deployment”: free offer applies to newly created DB only [6,7]. Use reviewed schema/data import after P2 authorization. |
| One RG budget | Required EUR5/month, 50/80/100% notifications | Currency must be confirmed; a numeric 5 in another billing currency is not €5. No currency override presumed. Recipient/channel proof pending. Budget stops nothing [8]. |

Explicitly **no** Functions/Function Apps, SWA, DAB, Container Apps, External ID,
Application Insights, Log Analytics, Key Vault, storage accounts, registry,
CDN/Front Door, private endpoints or paid monitoring in target. Logos are SQL
data; no SQLite on App Service filesystem. Any new independently billable
alert/action-group resource needs explicit scope/cost approval; do not
silently add it to satisfy a warning requirement.

## Current verified product support and hard stops

Public sources checked **2026-10-22**; not a live F1 deployment test:

| Fact | Validated source / operational consequence |
|---|---|
| Linux F1 + Node24 | Official Node quickstart's **Deploy to Linux / VS Code** steps recommend **Node 24 LTS** and **Free (F1)** [1]. CLI runtime is `NODE:24-lts`, but quickstart CLI plan is **paid P0v3: DO NOT COPY**. Platform-managed Linux runtime containers do not mean this app needs a custom image or registry. No runtime/capacity endpoint outside authorized RG was queried. |
| CPU | F1 **3 CPU minutes per 5-minute window**, **60 CPU minutes/day** [3]. CPU is not uptime. Password hashing, build/startup and all work require headroom. CPU excess stops requests with **403 until quota reset** [4]; no paid upgrade is authorized. |
| RAM / filesystem | **1,024 MB per plan**, row titled Memory (1 hour); **1 GB plan storage** [3]. Memory excess stops app temporarily; filesystem excess makes writes fail, including logs [4]. Prebuilt ZIP plus dependencies must fit; log output must be bounded, no user files here. |
| Bandwidth | **165 MB**, outgoing **per app per day**, resets midnight UTC [3,4]. Excess stops requests with 403 until reset. Does not prove SQL/network/other meters are covered. |
| Availability / scale | One shared instance; **no Always On, no slots, no scale-out, no SLA** on F1 [3]. Idle unloading/cold start and quota downtime are expected; Free is development/testing, not evidence of a supported production SLA. No keepalives to defeat idle sleep. |
| HTTPS | Free has zero custom domains, default `azurewebsites.net` domain and platform wildcard TLS [3]. HTTPS-only is a future approved configuration, not enabled by this report. |
| Architecture | Generic limits table lists Free **32-bit** [3]; Node Linux compatibility/native-module architecture must be checked, not inferred from a Windows row or assumed blocked despite Linux Node24 quickstart. P1 Linux packaging/runtime test and P2 platform verification required. |
| Managed identity | System-assigned identity lifetime follows Web App; app deletion deletes identity [5]. No secret required for workload identity; identity is not a SQL grant. Contributor cannot grant Azure roles [10]. Owner/authorized DBA must arrange least-privilege SQL contained-user access without giving deployment identity broad data rights. |
| ZIP | App Service ZIP deploy supports Linux; ZIP UI does not [9]. ZIP contains app contents at root, compiled API + built SPA + Linux-compatible production dependencies, not an extra enclosing folder. 2,048 MB ZIP API limit does **not** override smaller F1 content quota. Bind Fastify to platform `PORT` and `0.0.0.0`; no deployment now. |
| SQL allowance | Per free DB/month **100,000 vCore-seconds, 32 GB data, 32 GB backup**, up to ten free DBs/subscription [6]. Remaining slot and offer eligibility are unknown; do not delete another DB or inspect unrelated resources to free a slot. |
| SQL hard stop | **AutoPause at free exhaustion until next calendar month**, distinct from ordinary idle auto-pause [6,7]. No `BillOverUsage`/paid continuation, no auto-upgrade. Once converted paid, cannot revert to free [7]. Seven-day PITR, LRS and no LTR under AutoPause [7]. |
| SQL idle behavior | Existing old DB: 60-minute idle delay, min 0.5/max 2 vCore. Keeping connections/tools open prevents pause [7]. Use min pool 0, short idle release; health/readiness/keepalive paths must never query SQL. Old DB currently Online is not a measured monthly burn rate. |
| SQL warnings | Prior old alert at 30,000 vCore-seconds remaining = 70% consumed; preserve unchanged. Warning is not enforcement. New design must provide 70% warning without forbidden telemetry or an unapproved paid resource. Official free-offer alert is documented no-cost [6]; notification-channel eligibility/cost still must be proven. |
| Budget | Costs generally arrive 8–24h later; evaluation every 24h; resources are not stopped [8]. A delayed budget action cannot establish a strict pre-consumption €5 bound. |

Allowing the requested platform-managed identity does not authorize Graph calls,
new end-user Entra registration, External ID or tenant changes.

## Whole-footprint money ledger and open P2 proof obligations

| Meter / risk | What is established | What must close before P2 |
|---|---|---|
| F1 compute | Free SKU, enforced host quotas | Approved region/offer capacity and workload fit; no paid fallback. |
| SQL compute/data | Documented free offer with AutoPause | Verify new DB can receive offer, hard-stop configuration in reviewed plan, then resource metadata at authorized P2. No keepalive/probe to establish this in P0. |
| SQL backup storage / retention / recovery | 32 GB backup allowance; seven-day/LRS limits | Offer-specific proof of overage prevention for all backup/recovery meters. General backup documentation [11] alone does not prove free-offer overage behavior. Import/restores must not create paid Azure DBs or storage. |
| Network / outbound / inter-region | F1 daily egress stop; proposed co-location North Europe | Every applicable SQL/transfer meter and pre-consumption stop/non-billable term. No assumption of unused subscription transfer grant. |
| Notifications / budget | EUR5/50-80-100 target, alerts are not caps | Confirm real billing currency, approved non-billable delivery channels and recipient handling without publishing personal addresses. No paid channels or hidden action group additions. |
| Identity / SQL authorization | Target system MI, no application auth service | Owner-managed SQL admin/grant/access path; no tenant/Graph changes or secret-store resources. New-RG Contributor is management-plane only. |
| Old + new overlap | Old FC1, storage, telemetry and monitor resources remain | Their actual amounts are unknown; no enforceable entire-footprint bound established. **Do not disable/delete early to make forecast fit.** |
| CI / ZIP / dependencies / external services | One artifact, no registry or deployment storage account required | Identify CI/artifact/backup/notification costs and who pays; excluded-from-RG is not excluded-from-footprint. No unapproved service. |
| Currency / tax | Strict requirement EUR5, existing USD10 budget unrelated | Authoritative applicable EUR/tax basis or immutable bound; do not force a financial assumption or silently reinterpret limit. |

**No numeric whole-footprint upper bound can currently be certified.**
Conditional new-host/DB €0 is a product-configuration target, **not a measured
bill or whole-footprint cap**. If proof remains unavailable, **do not deploy**;
return unresolved evidence to owner without recommending paid upgrades or
asking them to accept a weaker cap.

## Actual cost evidence

[singleapp-inventory.json](singleapp-inventory.json) records a fresh
RG-only actual last-30-day query, 2026-09-22T21:02:30Z to
2026-10-22T21:02:30Z. One 429 then successful bounded retry.
Columns `Cost, ResourceId, Currency`, rows `[]`, nextLink null.
**Total, per-resource amounts and currency UNKNOWN**, not zero.
No outside-RG billing or subscription budget was queried.

## Gates and handoff

- **P0:** scoped inventory and documented unknowns supplied for Lead review.
- **P1 local/CI:** can implement and test one Linux-compatible Node24 ZIP,
  quotas/error UX after Lead marks P0 done. SQL pooling/integration validation
  requires a later approved DB and remains unverified; no local setup required
  now and no substitution with old Azure SQL.
  No Azure deployment, old SQL access, paid fallback or cloud cost proof implied.
- **P2:** require P0/P1 completion, explicit owner P2 approval, human-created
  RG and exact-RG-only Contributor principal, plus all money/identity/network/
  eligibility proof above. Existing broad operator role is not deploy consent.
- **P3:** authorized new-system E2E and cost/quota observation **48h** minimum.
- **P4:** [teardown-plan.md](teardown-plan.md) all gates and written owner
  approval. Old backups/settings/restore evidence currently **NOT DONE**.

## Sources checked 2026-10-22

1. [Node24, Linux and F1 quickstart](https://learn.microsoft.com/en-us/azure/app-service/quickstart-nodejs)
2. [App Service plan billing](https://learn.microsoft.com/en-us/azure/app-service/overview-hosting-plans)
3. [App Service limits, default-domain TLS, quotas and features](https://learn.microsoft.com/en-us/azure/azure-resource-manager/management/azure-subscription-service-limits#azure-app-service-limits)
4. [Quota periods and enforcement](https://learn.microsoft.com/en-us/azure/app-service/web-sites-monitor#quota-enforcement)
5. [App Service managed identity and lifetime](https://learn.microsoft.com/en-us/azure/app-service/overview-managed-identity)
6. [SQL free tier, monthly allowance, CLI flags and warning](https://learn.microsoft.com/en-us/azure/azure-sql/database/free-tier?view=azuresql)
7. [SQL free FAQ: exhaustion, new DB only, no paid-to-free reversal](https://learn.microsoft.com/en-us/azure/azure-sql/database/free-tier-faq?view=azuresql)
8. [Budgets do not stop resources, delays and currency](https://learn.microsoft.com/en-us/azure/cost-management-billing/costs/tutorial-acm-create-budgets)
9. [ZIP deployment and Linux limitations](https://learn.microsoft.com/en-us/azure/app-service/deploy-zip)
10. [Contributor permissions](https://learn.microsoft.com/en-us/azure/role-based-access-control/built-in-roles/privileged#contributor)
11. [SQL automated backups, general terms, not free-cap proof](https://learn.microsoft.com/en-us/azure/azure-sql/database/automated-backups-overview?view=azuresql)
12. [Resource-group lifecycle, locks and deletion dependencies](https://learn.microsoft.com/en-us/azure/azure-resource-manager/management/delete-resource-group)

Sources 2/11 also reuse today's prior `cost-model.md` review; relevant fresh
checks include 1, 3–10. Source 12 is lifecycle guidance, not a verified deletion
permission, restore or orphan scan. No public example authorizes execution.
