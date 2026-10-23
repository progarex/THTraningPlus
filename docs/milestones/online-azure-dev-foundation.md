# OpenTraining+ Azure development foundation

Role: Tech Lead. Verified 2026-10-22. **Infrastructure deployed; clubs applications
and customer authentication are not deployed. Not a production release.**

Subsequent update: the [React admin UI](online-admin-web.md) is now deployed with
the user-approved setup/sign-in gate. The API/customer authentication are still
not deployed. Provider-page observations below describe infrastructure creation
before the admin UI deployment, not the current static admin page.

## Approved scope and placement

- Subscription: Visual Studio Enterprise Subscription
  (`96db13cc-0d0b-45b7-816b-db6851d0be92`).
- Exclusive resource group: **rg-opentrainingplus-dev**, West Europe.
- Hosting, storage and monitoring: West Europe.
- SQL: **North Europe**, explicitly approved after the subscription rejected
  new SQL server creation in West Europe. No unrelated resources were changed.
- Successful ARM deployment: `opentraining-foundation-v2`.
- [Open the resource group in Azure Portal](https://portal.azure.com/#@/resource/subscriptions/96db13cc-0d0b-45b7-816b-db6851d0be92/resourceGroups/rg-opentrainingplus-dev/overview).

## Actual deployed resources

| Resource | Name / configuration |
| --- | --- |
| Function hosting | `func-opentraining-qyp4vgtbdj`, .NET 10 isolated, Linux Flex on-demand, 2 GB, no always-ready, HTTPS-only, system-assigned MI |
| Flex plan | `plan-opentraining-qyp4vgtbdj`, FC1, maximum 40 instances, HTTP concurrency 16/instance |
| Static admin hosting | `swa-opentraining-qyp4vgtbdj`, Free tier |
| SQL server | `sql-opentraining-7s4tvvgebg`, Entra-only, signed-in operator as development SQL administrator |
| SQL database | `opentraining`, GP_S_Gen5 serverless, 0.5–2 vCores, 32 GiB, free offer enabled, AutoPause on free-limit exhaustion |
| Host/deployment blobs | `stothostqyp4vgtbdj`, private Standard LRS Hot, shared keys disabled |
| Logo blobs | `stotlogoqyp4vgtbdj`, private Standard LRS Hot, shared keys disabled |
| Monitoring | `appi-opentraining-qyp4vgtbdj` + `log-opentraining-qyp4vgtbdj`, 30 days, 0.1-GB/day workspace ingestion cap |
| Budget | `opentraining-monthly`: **USD 10/month**, actual-spend notifications at 50/80/100% to Owners |
| SQL metric alert | `opentraining-sql-free-70-percent-used`: `free_amount_remaining <= 30000`, Minimum, every 5 minutes; owner-role action group |

SQL free-offer deployment rejected a 15-minute idle delay. Its required
**60-minute** default is configured and independently verified. This matters:
100,000 vCore-seconds buys at most 55.6 online hours/month at the minimum floor;
each isolated one-hour idle tail consumes at least 1,800 before useful work.
Repeated wakes can exhaust the grant. Hard stop then protects against SQL
overage but makes the database unavailable until the allowance resets.

The budget is **notifications, not a spending cap**. USD is the actual
subscription billing currency, not EUR. Storage, transfer, monitoring/alerts and
Functions beyond shared grants remain metered. A zero reported spend immediately
after creation is not an invoice or a guaranteed monthly price.

## Security/bootstrap evidence

Runtime MI: `740fd11d-1bcd-4f5e-84fe-f745f2ed945f`.
A real SQL connection using the operator's Entra token created its contained
external user and custom `ot_runtime` role. Verified the exact SID and ten
effective permission conditions by SQL impersonation:

- `app` schema SELECT/INSERT/UPDATE/DELETE allowed.
- `audit` schema SELECT/INSERT allowed; UPDATE/DELETE denied.
- CREATE TABLE and ALTER ANY USER denied.

Connections use encryption, no passwords, and no pooling. The temporary
single-operator IP firewall rule was removed in `finally` and verified absent.
Azure-services network access remains enabled as the documented low-cost public
SQL networking trade-off; authorized Entra SQL authentication is still required.
This is **not** an end-to-end Function MI token/login test.

Storage is HTTPS/TLS1.2-only, no anonymous blobs or account keys. Host and logo
permissions are separately scoped. Customer clubs remain feature-disabled.

## Verification performed

1. Bicep compile and Azure-side validation passed.
2. ARM what-if contained only creates in the dedicated group.
3. Final deployment and budget/quota deployments succeeded.
4. `infra/azure/Verify.ps1`: **20 live assertions passed**, including current
   SQL free settings, Entra-only auth, storage protections, scale-to-zero
   configuration, notification thresholds, quota metric and monitoring cap.
5. Both hosting roots returned HTTPS HTTP 200:
   - https://func-opentraining-qyp4vgtbdj.azurewebsites.net
   - https://victorious-sky-0879fb503.3.azurestaticapps.net
6. Real SQL identity/permission bootstrap passed; temporary firewall cleanup
   passed. All three provisioning PowerShell scripts parsed successfully.
7. Design contract: 38 operations, resolvable references, explicit authorization
   labels, request concurrency/idempotency conventions, 135 authorized workout
   fixtures and negative schema fixtures passed. OpenAPI lint passed with
   documentation warnings; typed declarations were generated.

Hosting-root HTTP 200 is **Azure's default hosting page**, not API/Admin E2E
acceptance. No `/me`, club management, membership or WOD feature is live.
No synthetic seed or real customer identity/auth matrix has been run.

## Reproduce safely

Azure CLI 2.91.0 and Bicep 0.48.1 were used. Deployment templates/scripts are
under [infra/azure](../../infra/azure/); no account keys, passwords, bearer tokens
or deployment secrets were added to source.

Use `Deploy.ps1` with explicit subscription and SQL administrator identity.
It refuses a group without the app ownership tag and previews changes by
default; `-Apply` provisions. `Bootstrap-RuntimeSql.ps1` performs the separate
audited SQL setup; `Verify.ps1` checks actual resources. Local execution used
process-only `RemoteSigned`, without changing machine/user policy.
Azure CLI was installed user-locally, not machine-globally.

## Still required before application use

External ID customer tenant/registrations, exact redirect/audience/scope and
verified-email policy; approved migration/CI identity and pipeline; application
schema/migrations; API/Admin/Android clubs implementation; privacy/retention
approval; synthetic 14-day seed; real JWT/role/SQL race/offline/E2E tests.
P1 is not closed and P2 is not authorized by infrastructure-only success.
Production also needs operator-group SQL administration, residency review,
deployed application CSP/CORS, measured cold starts/cost and security acceptance.
