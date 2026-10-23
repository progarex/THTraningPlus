# ADR 0017: SPA and scale-to-zero online layer with database passwords

Superseded by ADR 0018's single-origin Web App mission. Historical cost findings
remain evidence; they do not prohibit independent local P1 work under that mission.

Role: Lead Architect.
Status: **Single-API direction accepted; hosting/cost gate blocked; P0 incomplete.**
Date: 2026-10-22.

## Governing instructions

The latest re-architecture request replaces the Functions target with a pure
browser SPA, minimum-cost hosting, SQL-enforced authority and phased cleanup.
The owner subsequently selected:

> Keep database username/password: revise the no-custom-backend constraint first.

Therefore External ID is not an approved dependency. No tenant or registration
will be created, and no workforce login will be substituted. Database passwords
mean salted adaptive password hashes, never plaintext or browser-held database
credentials. The SPA remains static; authentication cannot safely be implemented
solely in its JavaScript or by publishing SQL credentials.

## Owner architecture decision

The owner selected **one small ASP.NET Core API + SQL rules, without DAB**.
The SPA remains browser-only. There will be no Azure Functions or Entra tenant
dependency. This explicitly supersedes the attachment's configuration-only/DAB
requirement, not its SQL authority, offline behavior or deletion safeguards.

The assessed alternatives were:

1. **DAB plus an authentication-only service.** Keep DAB as the business-data
   interface. A small custom service owns password verification, token issuance,
   discovery/signing keys and revocation. DAB must support the chosen issuer,
   claims and SQL session context; SQL must enforce active sessions and current
   roles for every protected view/procedure. This adds an identity service and
   is not configuration-only infrastructure.
2. **One small API on Container Apps, without DAB.** Retain a pure SPA and native
   client, but use a single server-side transport/authentication service with
   database-backed sessions. Constraints, RLS and stored procedures remain the
   authority. This avoids a separate token issuer/DAB pair but is a larger
   explicit exception to the requested DAB-only design.

Option 2 is selected, but no replacement is deployed or product-validated.
The public-source report explains why DAB cannot provide password verification
itself and why its default SQL-dependent `/health` is inappropriate for a
database-sleeping design. That report remains supporting research, not an
instruction to build DAB after the owner's decision.

## Strict cost gate

The owner separately selected:

> Keep EUR 5 as an enforceable hard ceiling; do not deploy until demonstrated.

Consumption scale limits and budget alerts do not establish a hard currency
ceiling. Therefore Container Apps is **not approved for deployment merely because
the expected launch usage might fit its free grants**. The actual RG billing
query returned no rows, so cost/currency is unknown rather than verified zero.

The completed public-source FinOps follow-up found that Free F1 App Service
supports .NET 10/default-domain HTTPS and enforced compute/outgoing-bandwidth
quotas. It is a development/testing tier, consistent with evaluating the single
`dev` environment, but it is not a production-supported hosting commitment.
Actual managed-identity operation on that target remains untested.

These hosting quotas do not certify a **whole-RG** currency ceiling. SQL
backup/transfer, notifications and retained old-stack resource charges also need
coverage. Existing resources cannot be deleted to manufacture a lower-cost
estimate before the required cutover, backups and written cleanup approval.
No verified enforceable EUR 5 configuration was demonstrated.

Therefore **P0 is blocked and P1 must not start**. The owner has not accepted
budget-alert-only controls or consumption-cost assumptions. This is an unmet
requirement, not permission to weaken it or deploy F1/Container Apps speculatively.
See the twelve official references and explicit proof gaps in
`../finops/cost-model.md`.

## Hard boundaries

- P0 performs Azure **read-only discovery**. Repository design artifacts are
  allowed; no replacement application, migrations or resource changes begin.
- All later Azure changes are confined to `rg-opentrainingplus-dev`.
  Deployment requires an identity whose effective deployment permissions are
  limited to that resource group. Existing broad operator privileges are not
  authorization to use them for the new deployment.
- Necessary outside-RG operations are documented for the human owner only.
- Nothing is deleted until the owner approves an exact, dependency-aware list
  in writing. Existing source, APKs, deployed resources and database data are
  preserved. No backup/export, cutover or cleanup is claimed.
- No keep-alive requests, SQL-backed health probes or database-waking discovery.
- The EUR 0 target / EUR 5 ceiling is a design goal, not a claim that an Azure
  budget enforces a spending cap. Shared free allowances and cold-start/resource
  consumption require evidence.

## Phase gates

| Phase | Entry/exit evidence | Current state |
|---|---|---|
| P0 | RG inventory/costs, supported architecture, approved auth exception, threat model, QA plan, enforceable cost requirement | Cost gate blocked |
| P1 | P0 explicitly complete; scoped identity; approved SQL/DAB-or-API contract | Not started |
| P2 | New-stack authorization/offline tests pass; migration/rollback proven; owner-approved cutover | Not started |
| P3 | Written itemized deletion approval, verified backups, staged rollback and cool-off | Not started |
| P4 | Post-cleanup inventory, full QA/security evidence and seven measured cost days | Not started |

## Preserved baseline and limitations

The previous Functions development attempt is not a successful replacement.
Its SQL migrations were applied and selected schema/storage checks passed, but
the deployed public clubs endpoint still returned `DEPENDENCY_UNAVAILABLE`.
The two development clubs were not successfully created. Native live acceptance
was compiled but not executed. Eight deterministic emulator UI tests passed;
that does not establish real SQL/API end-to-end connectivity.

The last Functions diagnostic/build-identity edits were left unbuilt/unpublished
when the owner redirected the task. The temporary narrow diagnostic overrides
were already present before P0; removing them would itself be an Azure write and
requires a later approved action. No ongoing old-stack fixes or cloud changes
are part of this read-only phase.
