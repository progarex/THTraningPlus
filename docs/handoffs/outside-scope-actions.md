# Human-only actions for the single-origin migration

## Current instructions: 2026-10-23

Producer: Lead Architect / Orchestrator.
ADR 0019 and the latest specification supersede the historical steps below.
The owner reports prior resources deleted. Do not read, alter, export or
delete any former resource group or subscription-level resource on that basis.
Only the replacement `rg-opentrainingplus` is in scope.

The owner must:

1. Run the reviewed `infra/bootstrap.sh` with their own `az login` and explicit
   subscription, EU location and CI federation claims. This creates the new RG
   and RG-only Contributor deployment identity; do not reuse the historical
   subscription ID or broad operator identity by assumption.
2. Configure the matching federated CI connection and secret variables.
   Contributor cannot assign RBAC or grant SQL database access; the owner/SQL
   administrator handles the reviewed one-time identity grants.
3. Provide an approved SQL test environment/CI execution. Local Docker/SQL is
   unavailable and was previously declined; test doubles are not SQL evidence.
4. Approve actual regional free-offer availability, hard-stop behavior and
   budget currency before provisioning. A budget does not enforce a cost cap.
5. Deliver initial administrator credentials and Android build secrets through
   approved private channels only. Never paste them into chat or source.

Follow [the current runbook](../runbook.md) and
[phase gates](../milestones/singleapp-phase-gates.md).
P1 completion precedes P2 provisioning; P3 Android cutover follows actual
deployment. Actual device/E2E, 48-hour observation and sign-offs remain pending.

## Historical instructions (superseded; do not execute as current scope)

Role: Migration Lead / Architect.
Date: 2026-10-22.
Status: Preparation only; no commands below have been executed by the team.

Latest target: one F1 Linux Web App serving React and the API, one SQL free-offer
database/server, and a budget in the proposed `rg-opentrainingplus`. No SWA,
Functions, DAB, Container Apps or External ID. ADR 0018 supersedes earlier designs.

## 1. Owner creates the new resource group

Creating the RG is explicitly reserved for the human owner. North Europe is
proposed to avoid the earlier SQL provisioning restriction in West Europe and
keep the app/database together. Availability must still be verified; no paid
tier or other region is silently substituted.

```powershell
$subscription = '96db13cc-0d0b-45b7-816b-db6851d0be92'
$newGroup = 'rg-opentrainingplus' # Owner may rename before running.

# HUMAN OWNER ONLY.
az group create --subscription $subscription --name $newGroup `
  --location northeurope `
  --tags app=OpenTrainingPlus environment=dev architecture=single-webapp `
  --output table
```

## 2. Owner provides a narrowly scoped deployment identity

Use an existing approved deployment principal or create/configure one through the
owner's identity/CI administration. Prefer workload federation. Do not paste any
password, signing key or service-principal secret into chat or source.

```powershell
$subscription = '96db13cc-0d0b-45b7-816b-db6851d0be92'
$newGroup = 'rg-opentrainingplus'
$principal = '<DEPLOYMENT_SERVICE_PRINCIPAL_OBJECT_ID>'
$scope = "/subscriptions/$subscription/resourceGroups/$newGroup"

# HUMAN OWNER ONLY. This does not create an app registration or client secret.
az role assignment create --subscription $subscription `
  --assignee-object-id $principal --assignee-principal-type ServicePrincipal `
  --role Contributor --scope $scope --output none

az role assignment list --subscription $subscription --assignee $principal `
  --scope $scope --include-inherited --output table
```

The owner must check group/PIM/inherited rights as well as direct assignments.
Do not use the existing broad operator account as the new deployment identity.
Contributor is not SQL database authorization: separately approve the one-time
migration/bootstrap identity and minimum database permissions.

Old-RG read access and eventual delete/lock permissions must be scoped to
`rg-opentrainingplus-dev` only and activated for the approved phase. The team
does not request subscription-wide deployment rights.

The requested system-assigned Web App identity necessarily creates an
Azure-managed service principal as part of that resource feature. No custom
Entra application/tenant/consent operation is performed by the team. If the
owner's tenant restrictions prohibit that managed-identity feature, report it
before P2 rather than substituting a database password.

## 3. Provider/policy restrictions

The abandoned Container Apps dependency `Microsoft.App: NotRegistered` is no
longer a prerequisite. **Do not register it for this migration.**

If Web/SQL provisioning is blocked by a provider, quota or subscription policy,
record the exact error for the owner. Only the human changes subscription-level
settings; no workaround changes another resource group or uses a paid tier.

## 4. DNS and optional identity cleanup

The target uses its HTTPS `*.azurewebsites.net` hostname. F1 custom-domain SSL is
not part of this deployment. Any later DNS operation is human-only and requires
the owner's domain/provider inputs.

No External ID tenant or registration was provisioned by the earlier work.
That does not prove none exists elsewhere. Do not enumerate/delete tenants or
registrations. The owner may decide separately whether any independently
identified identity objects should be retired.

## 5. Old resource group and backups

The owner's “I don't care about the old resource group” statement does not
establish verified exports, restoration or itemized teardown approval.
Keep it unchanged while building the replacement.

Before P4, the owner must approve the exact `docs/finops/teardown-plan.md` after:

1. SQL .bacpac **and** per-table JSON/CSV exports have been test-restored locally.
2. App configuration has a redacted export.
3. New-platform P3 authorization/E2E and 48-hour observations pass.
4. Lock removal and scoped deletion permissions are approved.

The latest scope permits reads/deletion, not configuration changes, in the old
RG. If export access needs a firewall/identity/configuration change, the human
must perform or explicitly authorize that prerequisite; the team will not
quietly reuse earlier temporary-firewall scripts.

An outside-RG smart-detector action-group reference and subscription-scoped
`opentraining-monthly` budget are historical dependencies, not permission to
delete/modify them. Do not claim “no orphans elsewhere” without dependency
evidence and owner review.

## 6. SQL execution and financial gates

The owner declined local database installation. Supported SQL Server tests and
backup restoration are therefore unverified until an approved local/CI database
is available; unrelated code/build work continues. SQL Edge is retired and is
not introduced as a workaround.

F1/SQL free quotas and a budget do not, by themselves, certify a strict EUR 5
whole-footprint ceiling. Actual cost/currency, backup/transfer/alert charges and
old/new overlap must be assessed before P2. Budgets alert; no automatic paid
continuation or B1 upgrade is authorized. The 48-hour evidence cannot be claimed
in advance.
