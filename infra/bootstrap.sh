#!/usr/bin/env bash
# Cloud & FinOps Engineer — owner-run bootstrap only; never invoked by CI.
set +x
set -euo pipefail

usage() {
  cat <<'USAGE'
Cloud & FinOps Engineer — P0 bootstrap preparation, not deployment approval.
Owner prerequisites: Bash, Azure CLI, Python 3, own az login --tenant TENANT,
subscription RG-creation and RG role-assignment rights, tenant app-creation
rights, and approval of the EU region/SQL free-offer eligibility.

Stage 1: create the fixed RG and a secretless single-tenant application/SP:
  bash infra/bootstrap.sh --stage identity --subscription UUID --tenant UUID \
    --location APPROVED_EU_REGION [--apply]
Record the returned application object ID before continuing.

Stage 2: create an Azure DevOps manual workload identity service connection
draft with the returned client/tenant IDs and rg-opentrainingplus scope.
Copy its exact issuer and subject (do NOT construct them), then run:
  bash infra/bootstrap.sh --stage federation --subscription UUID --tenant UUID \
    --location APPROVED_EU_REGION --application-object-id UUID \
    --issuer HTTPS_ISSUER --subject EXACT_SUBJECT [--apply]
Then finish/verify the draft, authorizing only the intended deployment pipeline.

Without --apply: print a plan, with NO Azure calls. No app secrets, passwords,
tokens, resource deployment, provider registration or subscription RBAC.
See docs/finops/cost-model.md for scope exceptions, costs and remaining gates.
USAGE
}

die() { printf 'Cloud & FinOps Engineer: %s\n' "$*" >&2; exit 1; }
subscription='' tenant='' location='' stage='' app_object_id=''
issuer='' subject='' apply=false
while (($#)); do
  case "$1" in
    --help|-h) usage; exit 0 ;;
    --apply) apply=true; shift; continue ;;
    --subscription|--tenant|--location|--stage|--application-object-id|--issuer|--subject)
      (($# >= 2)) && [[ -n "$2" && "$2" != --* ]] || die "Missing value for $1."
      case "$1" in
        --subscription) subscription=$2 ;;
        --tenant) tenant=$2 ;;
        --location) location=$2 ;;
        --stage) stage=$2 ;;
        --application-object-id) app_object_id=$2 ;;
        --issuer) issuer=$2 ;;
        --subject) subject=$2 ;;
      esac
      shift 2 ;;
    *) die "Unknown argument: $1" ;;
  esac
done

uuid='^[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}$'
[[ "$subscription" =~ $uuid && "$tenant" =~ $uuid ]] || die 'Explicit subscription and tenant UUIDs required.'
case "$location" in
  spaincentral|westeurope|northeurope|francecentral|germanywestcentral|italynorth|polandcentral|swedencentral|austriaeast|belgiumcentral) ;;
  *) die 'Select an approved EU Azure region from the documented candidate allowlist; availability is not inferred.' ;;
esac
case "$stage" in
  identity)
    [[ -z "$app_object_id$issuer$subject" ]] || die 'Identity stage does not accept federation/reuse parameters.' ;;
  federation)
    [[ "$app_object_id" =~ $uuid ]] || die 'Federation stage requires the recorded application object UUID.'
    [[ "$issuer" == https://* && -n "$subject" ]] || die 'Copy the exact HTTPS issuer and nonempty subject from the DevOps draft.' ;;
  *) die 'Select --stage identity or --stage federation.' ;;
esac

rg='rg-opentrainingplus'
scope="/subscriptions/$subscription/resourceGroups/$rg"
app_name="opentrainingplus-cicd-$subscription"
credential_name='opentrainingplus-ado'
contributor='b24988ac-6180-42a0-ab88-20f7382dd24c'
printf 'Cloud & FinOps Engineer — owner-only %s plan; scope=%s; region=%s\n' "$stage" "$scope" "$location"
if [[ "$apply" != true ]]; then
  printf 'No Azure calls. Add --apply only after owner/Lead P2 clearance and prerequisites.\n'
  exit 0
fi
command -v az >/dev/null || die 'Azure CLI is required.'
command -v python3 >/dev/null || die 'Python 3 is required.'
python3 --version >/dev/null 2>&1 || die 'A working Python 3 executable, not an installer alias, is required.'
# Prevent Git Bash from rewriting ARM IDs into local Windows filesystem paths.
export MSYS_NO_PATHCONV=1
export MSYS2_ARG_CONV_EXCL='*'
az_cli() { az "$@" --only-show-errors; }
actual_tenant=$(az_cli account show --subscription "$subscription" --query tenantId -o tsv)
[[ "${actual_tenant,,}" == "${tenant,,}" ]] || die 'Signed-in subscription tenant differs; owner must sign in correctly.'
directory_tenant=$(az_cli account show --query tenantId -o tsv)
[[ "${directory_tenant,,}" == "${tenant,,}" ]] || die 'Default CLI directory tenant differs; owner must select the intended tenant before bootstrap.'

if [[ "$stage" == identity ]]; then
  exists=$(az_cli group exists --subscription "$subscription" --name "$rg" -o tsv)
  case "$exists" in
    false) az_cli group create --subscription "$subscription" --name "$rg" --location "$location" \
      --tags app=OpenTrainingPlus managedBy=owner-bootstrap -o none ;;
    true) ;;
    *) die 'Could not establish whether the exact target RG exists.' ;;
  esac
fi
actual_location=$(az_cli group show --subscription "$subscription" --name "$rg" --query location -o tsv)
[[ "$actual_location" == "$location" ]] || die 'RG location differs; do not retag, move or recreate it.'

if [[ "$stage" == identity ]]; then
  app_object_id=$(az_cli ad app create --display-name "$app_name" --sign-in-audience AzureADMyOrg --query id -o tsv)
  [[ "$app_object_id" =~ $uuid ]] || die 'Application creation returned no valid object ID; owner must investigate without rerunning blindly.'
  printf 'ApplicationObjectId=%s\n' "$app_object_id"
fi
app=$(az_cli ad app show --id "$app_object_id" -o json)
client_id=$(printf '%s' "$app" | python3 -c '
import json, sys
a = json.load(sys.stdin)
if (a.get("displayName") != sys.argv[1] or a.get("signInAudience") != "AzureADMyOrg"
    or a.get("passwordCredentials") or a.get("keyCredentials") or a.get("requiredResourceAccess")):
    sys.exit("Refusing an application with unexpected ownership marker, audience, credentials or API permissions.")
print(a["appId"])
' "$app_name")
[[ "$client_id" =~ $uuid ]] || die 'No valid application client ID.'
# The directory query is filtered to this exact app; never enumerate the tenant.
principal_id=$(az_cli ad sp list --filter "appId eq '$client_id'" --query '[0].id' -o tsv)
if [[ -z "$principal_id" ]]; then
  principal_id=$(az_cli ad sp create --id "$client_id" --query id -o tsv)
fi
[[ "$principal_id" =~ $uuid ]] || die 'Service principal is not ready; retry federation with the recorded application object ID.'
printf 'TenantId=%s\nClientId=%s\nApplicationObjectId=%s\nPrincipalObjectId=%s\n' \
  "$tenant" "$client_id" "$app_object_id" "$principal_id"
if [[ "$stage" == identity ]]; then
  printf 'INCOMPLETE: create the DevOps draft, then run federation stage with this application object ID. No role granted yet.\n'
  exit 0
fi

credentials=$(az_cli ad app federated-credential list --id "$app_object_id" -o json)
credential_state=$(printf '%s' "$credentials" | python3 -c '
import json, sys
items = json.load(sys.stdin)
if not items:
    print("create")
elif (len(items) == 1 and items[0].get("name") == sys.argv[1]
      and items[0].get("issuer") == sys.argv[2] and items[0].get("subject") == sys.argv[3]
      and items[0].get("audiences") == ["api://AzureADTokenExchange"]):
    print("exists")
else:
    sys.exit("Refusing additional or changed federation trust; owner review required.")
' "$credential_name" "$issuer" "$subject")
if [[ "$credential_state" == create ]]; then
  parameters=$(python3 -c 'import json,sys; print(json.dumps(dict(name=sys.argv[1],issuer=sys.argv[2],subject=sys.argv[3],audiences=["api://AzureADTokenExchange"])))' \
    "$credential_name" "$issuer" "$subject")
  az_cli ad app federated-credential create --id "$app_object_id" --parameters "$parameters" -o none
fi
assignment_name=$(python3 -c 'import sys,uuid; print(uuid.uuid5(uuid.NAMESPACE_URL, "|".join(sys.argv[1:]).lower()))' \
  "$scope" "$principal_id" "$contributor")
az_cli role assignment create --subscription "$subscription" --name "$assignment_name" \
  --assignee-object-id "$principal_id" --assignee-principal-type ServicePrincipal \
  --role "$contributor" --scope "$scope" -o none
printf 'Requested only RG-scoped Contributor. Finish/verify the DevOps draft; allow RBAC/federation propagation.\n'
printf 'Owner must separately attest no broader effective access. No deployment, runtime, SQL access or cost sign-off implied.\n'
