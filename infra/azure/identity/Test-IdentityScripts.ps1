[CmdletBinding()]
param()
. (Join-Path $PSScriptRoot 'Identity.Common.ps1')
$checks = 0
function Assert-IdentityTest {
    param([bool]$Condition, [string]$Name)
    if (-not $Condition) { throw "FAILED: $Name" }
    $script:checks++
}
function Assert-IdentityRejects {
    param([scriptblock]$Action, [string]$Name)
    $rejected = $false
    try { & $Action | Out-Null } catch { $rejected = $true }
    Assert-IdentityTest $rejected $Name
}
foreach ($file in Get-ChildItem -LiteralPath $PSScriptRoot -Filter '*.ps1') {
    $tokens = $null
    $parseErrors = $null
    [System.Management.Automation.Language.Parser]::ParseFile($file.FullName, [ref]$tokens, [ref]$parseErrors) | Out-Null
    Assert-IdentityTest (@($parseErrors).Count -eq 0) "$($file.Name) parses"
}
$customerId = [guid]'11111111-2222-4333-8444-555555555555'
Assert-CustomerTenant -Organization @{ id = $customerId.ToString(); tenantType = 'CIAM' } -TenantId $customerId
Assert-IdentityTest $true 'Exact CIAM tenant accepted'
Assert-IdentityRejects { Assert-CustomerTenant -Organization @{ id = $customerId.ToString(); tenantType = 'AAD' } -TenantId $customerId } 'Workforce type rejected'
Assert-IdentityRejects { Assert-CustomerTenant -Organization @{ id = $customerId.ToString(); tenantType = 'AAD B2C' } -TenantId $customerId } 'Legacy B2C rejected'
Assert-IdentityRejects { Assert-CustomerTenant -Organization @{ id = [guid]::Empty.ToString(); tenantType = 'CIAM' } -TenantId $customerId } 'Different tenant rejected'
Assert-IdentityRejects { Assert-CustomerTenant -Organization @{ id = 'b2d42847-620c-4247-8b50-f871e819963f'; tenantType = 'CIAM' } -TenantId 'b2d42847-620c-4247-8b50-f871e819963f' } 'Known workforce tenant always rejected'
$inputs = @{
    SpaRedirectUri = @('https://example.invalid/auth', 'http://localhost:5173/')
    AndroidPackageName = 'com.example.opentrainingplus'
    AndroidSignatureHash = [Convert]::ToBase64String([byte[]](0..19))
    ScopeId = [guid]'22222222-3333-4444-8555-666666666666'
    ApiAppId = [guid]'33333333-4444-4555-8666-777777777777'
}
$manifest = New-CustomerIdentityManifest @inputs
Assert-IdentityTest ($manifest.api.api.requestedAccessTokenVersion -eq 2) 'API requests v2 access tokens'
Assert-IdentityTest ($manifest.api.api.oauth2PermissionScopes[0].type -eq 'Admin') 'Custom scope requires admin consent'
Assert-IdentityTest ($manifest.spa.requiredResourceAccess[0].resourceAccess[0].type -eq 'Scope') 'SPA uses delegated permission'
Assert-IdentityTest ($manifest.android.requiredResourceAccess[0].resourceAppId -eq $inputs.ApiAppId.ToString()) 'Android targets exact API'
Assert-IdentityTest ($manifest.spa.spa.redirectUris.Count -eq 2) 'Exact SPA redirects retained'
Assert-IdentityTest ($manifest.android.publicClient.redirectUris[0] -eq "msauth://com.example.opentrainingplus/$([uri]::EscapeDataString($inputs.AndroidSignatureHash))") 'Android callback uses encoded certificate hash'
$json = $manifest | ConvertTo-Json -Depth 30
Assert-IdentityTest ($json -notmatch 'passwordCredentials|keyCredentials|clientSecret|implicitGrantSettings|"Role"') 'No secrets, implicit flow or app-only permissions'
foreach ($kind in @('api', 'spa', 'android')) {
    Assert-IdentityTest ($manifest[$kind].signInAudience -eq 'AzureADMyOrg') "$kind is customer-single-tenant"
}
$invalidRedirects = @('http://example.invalid/auth', 'https://example.invalid/*', 'https://example.invalid/#token', 'https://user:password@example.invalid/auth')
foreach ($redirect in $invalidRedirects) {
    $bad = $inputs.Clone()
    $bad.SpaRedirectUri = @($redirect)
    Assert-IdentityRejects { New-CustomerIdentityManifest @bad } "Unsafe SPA callback rejected: $redirect"
}
$bad = $inputs.Clone()
$bad.AndroidSignatureHash = 'not-a-certificate-hash'
Assert-IdentityRejects { New-CustomerIdentityManifest @bad } 'Malformed Android signature rejected'
$bad = $inputs.Clone()
$bad.AndroidSignatureHash = [Convert]::ToBase64String([byte[]](0..31))
Assert-IdentityRejects { New-CustomerIdentityManifest @bad } 'SHA-256 instead of Android SHA-1 rejected'
$bad = $inputs.Clone()
$bad.AndroidPackageName = '*'
Assert-IdentityRejects { New-CustomerIdentityManifest @bad } 'Wildcard Android package rejected'
Assert-IdentityRejects {
    & (Join-Path $PSScriptRoot 'New-CustomerAppRegistrations.ps1') -TenantId $customerId `
        -TenantSubdomain 'example' -SpaRedirectUri $inputs.SpaRedirectUri -AndroidPackageName $inputs.AndroidPackageName `
        -AndroidSignatureHash $inputs.AndroidSignatureHash -Apply
} 'Apply without approval rejects before any CLI call'
Write-Output "PASS: $checks offline identity checks; no Azure calls or writes."
