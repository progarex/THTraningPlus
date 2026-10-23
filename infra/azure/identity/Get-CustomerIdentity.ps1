[CmdletBinding()]
param(
    [string]$AzPath = 'C:\Users\CristianLiberona\.azure-tools\cli-2.91.0\bin\az.cmd',
    [guid]$PrincipalId = '0b34946d-fb3e-4fc8-a579-5cb48b9da89e'
)
. (Join-Path $PSScriptRoot 'Identity.Common.ps1')

$account = Invoke-IdentityAz -AzPath $AzPath -Arguments @('account', 'show', '--query', '{subscription:id,tenant:tenantId,userType:user.type}')
if ($account.userType -ne 'user') { throw 'Discovery requires a signed-in human, not an app-only identity.' }
$tenants = Invoke-IdentityAz -AzPath $AzPath -Arguments @(
    'rest', '--method', 'get', '--url', 'https://management.azure.com/tenants?api-version=2022-12-01',
    '--query', 'value[].{tenantId:tenantId,tenantType:tenantType,defaultDomain:defaultDomain}'
)
$organization = Invoke-IdentityGraph -AzPath $AzPath -Path 'organization?$select=id,tenantType,verifiedDomains'
$filter = [uri]::EscapeDataString("startswith(displayName,'OpenTrainingPlus')")
$applications = Invoke-IdentityGraph -AzPath $AzPath -Path "applications?`$filter=$filter&`$select=id,appId,displayName,signInAudience&`$top=100"
$principals = Invoke-IdentityGraph -AzPath $AzPath -Path "servicePrincipals?`$filter=$filter&`$select=id,appId,displayName,servicePrincipalType&`$top=100"
if ($applications.PSObject.Properties['@odata.nextLink'] -or $principals.PSObject.Properties['@odata.nextLink']) {
    throw 'Prefix discovery exceeds 100 objects; narrow the approved prefix rather than broadening directory access.'
}
$roleFilter = [uri]::EscapeDataString("principalId eq '$PrincipalId'")
$roles = Invoke-IdentityGraph -AzPath $AzPath -Path "roleManagement/directory/roleAssignments?`$filter=$roleFilter&`$select=roleDefinitionId,directoryScopeId"
$policy = Invoke-IdentityGraph -AzPath $AzPath -Path 'policies/authorizationPolicy?$select=defaultUserRolePermissions'
[ordered]@{
    checkedAtUtc = [DateTime]::UtcNow.ToString('o')
    account = $account
    accessibleArmTenants = @($tenants)
    currentOrganization = @($organization.value | ForEach-Object {
        @{ id = $_.id; tenantType = $_.tenantType; initialDomains = @($_.verifiedDomains | Where-Object isInitial | ForEach-Object name) }
    })
    exactPrefix = 'OpenTrainingPlus'
    applications = @($applications.value)
    servicePrincipals = @($principals.value)
    directRolesForSpecifiedPrincipal = @($roles.value)
    defaultUserPolicy = @{
        allowedToCreateApps = $policy.defaultUserRolePermissions.allowedToCreateApps
        allowedToCreateTenants = $policy.defaultUserRolePermissions.allowedToCreateTenants
    }
    limitations = 'ARM results only describe directories accessible to this signed-in account. Direct roles exclude group-inherited roles and inactive PIM eligibility. No claim that other tenants do not exist.'
} | ConvertTo-Json -Depth 15
