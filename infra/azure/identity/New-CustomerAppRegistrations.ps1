[CmdletBinding()]
param(
    [Parameter(Mandatory)][guid]$TenantId,
    [Parameter(Mandatory)][ValidatePattern('^[a-z0-9][a-z0-9-]*$')][string]$TenantSubdomain,
    [Parameter(Mandatory)][string[]]$SpaRedirectUri,
    [Parameter(Mandatory)][string]$AndroidPackageName,
    [Parameter(Mandatory)][string]$AndroidSignatureHash,
    [string]$ApprovalReference,
    [switch]$Apply,
    [string]$AzPath = 'C:\Users\CristianLiberona\.azure-tools\cli-2.91.0\bin\az.cmd',
    [string]$OutputPath = (Join-Path $PSScriptRoot 'generated\customer-identity.json')
)
. (Join-Path $PSScriptRoot 'Identity.Common.ps1')

if ($Apply -and [string]::IsNullOrWhiteSpace($ApprovalReference)) {
    throw '-Apply requires a parent/admin-approved change reference. This script never grants consent.'
}
$account = Invoke-IdentityAz -AzPath $AzPath -Arguments @('account', 'show', '--query', '{tenant:tenantId,userType:user.type}')
if ($account.userType -ne 'user' -or $account.tenant -ne $TenantId.ToString()) {
    throw 'Sign in interactively to the approved customer tenant first; implicit tenant switching and app-only identities are forbidden.'
}
$organization = Invoke-IdentityGraph -AzPath $AzPath -Path 'organization?$select=id,tenantType,verifiedDomains'
if (@($organization.value).Count -ne 1) { throw 'Expected exactly one current organization.' }
Assert-CustomerTenant -Organization $organization.value[0] -TenantId $TenantId
$domain = "$TenantSubdomain.onmicrosoft.com"
if (-not @($organization.value[0].verifiedDomains | Where-Object { $_.name -eq $domain -and $_.isInitial }).Count) {
    throw 'The approved subdomain must match the customer tenant initial verified domain.'
}
$authority = "https://$TenantSubdomain.ciamlogin.com/$TenantId"
$discovery = Invoke-RestMethod -Method Get -Uri "$authority/v2.0/.well-known/openid-configuration"
if ([string]::IsNullOrWhiteSpace($discovery.issuer) -or
    $discovery.issuer -notmatch "^https://$([regex]::Escape($TenantSubdomain))\.ciamlogin\.com/$TenantId/v2\.0/?$" -or
    ([uri]$discovery.jwks_uri).Host -ne "$TenantSubdomain.ciamlogin.com") {
    throw 'Customer OIDC discovery issuer/JWKS did not match the exact approved tenant.'
}
$scopeId = [guid]::NewGuid()
$manifests = New-CustomerIdentityManifest -SpaRedirectUri $SpaRedirectUri -AndroidPackageName $AndroidPackageName `
    -AndroidSignatureHash $AndroidSignatureHash -ScopeId $scopeId -ApiAppId ([guid]::Empty)
foreach ($name in @($manifests.api.displayName, $manifests.spa.displayName, $manifests.android.displayName)) {
    $filter = [uri]::EscapeDataString("displayName eq '$name'")
    $existing = Invoke-IdentityGraph -AzPath $AzPath -Path "applications?`$filter=$filter&`$select=id,appId,displayName"
    if (@($existing.value).Count -gt 0) {
        throw "Registration already exists: $name. Refusing to modify it or create duplicates. Reconcile the recorded object IDs with the administrator."
    }
}
$state = [ordered]@{
    tenantId = $TenantId.ToString()
    tenantType = 'CIAM'
    authority = $authority
    issuer = $discovery.issuer
    jwksUri = $discovery.jwks_uri
    scopeId = $scopeId.ToString()
    apiApplicationIdUri = 'api://<API_CLIENT_ID_ASSIGNED_ON_APPLY>'
    delegatedScope = 'api://<API_CLIENT_ID_ASSIGNED_ON_APPLY>/access_as_user'
    approvalReference = $ApprovalReference
    applied = $false
    completed = $false
    registrations = @()
    manifests = $manifests
    remainingHumanSteps = @('Grant delegated access_as_user admin consent for SPA and Android', 'Create approved sign-up/sign-in user flow and associate both public clients', 'Verify actual user PKCE login/API authorization before enabling deployed configuration')
}
if (-not $Apply) { $state | ConvertTo-Json -Depth 30; return }
if (Test-Path -LiteralPath $OutputPath) { throw 'Output journal already exists; review it rather than overwriting a potentially partial deployment.' }
$parent = Split-Path ([IO.Path]::GetFullPath($OutputPath)) -Parent
New-Item -ItemType Directory -Path $parent -Force | Out-Null
function Save-IdentityJournal {
    [IO.File]::WriteAllText([IO.Path]::GetFullPath($OutputPath), ($state | ConvertTo-Json -Depth 30), [Text.UTF8Encoding]::new($false))
}
$state.applied = $true
Save-IdentityJournal
foreach ($kind in @('api', 'spa', 'android')) {
    $created = Invoke-IdentityGraph -AzPath $AzPath -Method post -Path 'applications' -Body $state.manifests[$kind]
    # Persist each successful write before the next call, so partial completion is recoverable.
    $record = [ordered]@{ kind = $kind; displayName = $created.displayName; objectId = $created.id; clientId = $created.appId; servicePrincipalId = $null }
    $state.registrations += $record
    Save-IdentityJournal
    if ($kind -eq 'api') {
        $state.apiApplicationIdUri = "api://$($created.appId)"
        $state.delegatedScope = "$($state.apiApplicationIdUri)/access_as_user"
        Invoke-IdentityGraph -AzPath $AzPath -Method patch -Path "applications/$($created.id)" -Body @{ identifierUris = @($state.apiApplicationIdUri) } | Out-Null
        $state.manifests = New-CustomerIdentityManifest -SpaRedirectUri $SpaRedirectUri -AndroidPackageName $AndroidPackageName `
            -AndroidSignatureHash $AndroidSignatureHash -ScopeId $scopeId -ApiAppId ([guid]$created.appId)
        Save-IdentityJournal
    }
    $servicePrincipal = Invoke-IdentityGraph -AzPath $AzPath -Method post -Path 'servicePrincipals' -Body @{ appId = $created.appId }
    $record.servicePrincipalId = $servicePrincipal.id
    Save-IdentityJournal
}
$state.completed = $true
Save-IdentityJournal
$state | ConvertTo-Json -Depth 30
