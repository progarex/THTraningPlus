Set-StrictMode -Version Latest
$ErrorActionPreference = 'Stop'

function Invoke-IdentityAz {
    param(
        [Parameter(Mandatory)][string[]]$Arguments,
        [string]$AzPath = 'C:\Users\CristianLiberona\.azure-tools\cli-2.91.0\bin\az.cmd'
    )
    if (-not (Test-Path -LiteralPath $AzPath)) { throw "Azure CLI not found: $AzPath" }
    # The Windows cmd launcher reparses Graph filters/ampersands. Use its own official module entry point.
    $bundledPython = Join-Path (Split-Path (Split-Path $AzPath -Parent) -Parent) 'python.exe'
    if ($AzPath.EndsWith('.cmd') -and (Test-Path -LiteralPath $bundledPython)) {
        $output = & $bundledPython -IBm azure.cli @Arguments --only-show-errors --output json 2>$null
    } else {
        $output = & $AzPath @Arguments --only-show-errors --output json 2>$null
    }
    if ($LASTEXITCODE -ne 0) {
        throw "Azure CLI request failed (exit $LASTEXITCODE). Check the selected tenant, delegated CLI permissions and directory role. No grants were attempted."
    }
    $text = $output -join "`n"
    if ([string]::IsNullOrWhiteSpace($text)) { return $null }
    return $text | ConvertFrom-Json
}

function Invoke-IdentityGraph {
    param(
        [Parameter(Mandatory)][string]$Path,
        [ValidateSet('get', 'post', 'patch')][string]$Method = 'get',
        [object]$Body,
        [string]$AzPath = 'C:\Users\CristianLiberona\.azure-tools\cli-2.91.0\bin\az.cmd'
    )
    $arguments = @('rest', '--method', $Method, '--url', "https://graph.microsoft.com/v1.0/$Path")
    $requestFile = $null
    try {
        if ($null -ne $Body) {
            $directory = Join-Path $PSScriptRoot 'generated'
            New-Item -ItemType Directory -Path $directory -Force | Out-Null
            $requestFile = Join-Path $directory ("request-{0}.json" -f [guid]::NewGuid())
            [IO.File]::WriteAllText($requestFile, ($Body | ConvertTo-Json -Depth 30), [Text.UTF8Encoding]::new($false))
            $arguments += @('--headers', 'Content-Type=application/json', '--body', "@$requestFile")
        }
        return Invoke-IdentityAz -Arguments $arguments -AzPath $AzPath
    } finally {
        if ($requestFile -and (Test-Path -LiteralPath $requestFile)) { Remove-Item -LiteralPath $requestFile -Force }
    }
}

function Assert-CustomerTenant {
    param([Parameter(Mandatory)][object]$Organization, [Parameter(Mandatory)][guid]$TenantId)
    if ($TenantId -eq [guid]'b2d42847-620c-4247-8b50-f871e819963f') {
        throw 'The resource/workforce tenant is explicitly forbidden for customer registrations.'
    }
    if ($Organization.id -ne $TenantId.ToString() -or $Organization.tenantType -ne 'CIAM') {
        throw 'Expected the exact approved customer tenant with Graph organization.tenantType=CIAM.'
    }
}

function New-CustomerIdentityManifest {
    param(
        [Parameter(Mandatory)][string[]]$SpaRedirectUri,
        [Parameter(Mandatory)][string]$AndroidPackageName,
        [Parameter(Mandatory)][string]$AndroidSignatureHash,
        [Parameter(Mandatory)][guid]$ScopeId,
        [Parameter(Mandatory)][guid]$ApiAppId
    )
    if ($AndroidPackageName -notmatch '^[A-Za-z][A-Za-z0-9_]*(\.[A-Za-z][A-Za-z0-9_]*)+$') {
        throw 'An exact Android application ID/package name is required.'
    }
    try { $signatureBytes = [Convert]::FromBase64String($AndroidSignatureHash) } catch { throw 'Android signature must be a base64 SHA-1 certificate hash, not a key or fingerprint string.' }
    if ($signatureBytes.Length -ne 20) { throw 'Android signature must encode the 20-byte SHA-1 certificate hash.' }
    foreach ($redirect in $SpaRedirectUri) {
        $uri = $null
        if (-not [uri]::TryCreate($redirect, [UriKind]::Absolute, [ref]$uri) -or
            ($uri.Scheme -ne 'https' -and -not ($uri.Scheme -eq 'http' -and $uri.Host -eq 'localhost')) -or
            $uri.UserInfo -or $uri.Fragment -or $redirect.Contains('*')) {
            throw "SPA redirect must be exact HTTPS (HTTP localhost only), without wildcard, credentials or fragment: $redirect"
        }
    }
    $tag = @('OpenTrainingPlus.Identity.P1')
    $permission = @(@{
        resourceAppId = $ApiAppId.ToString()
        resourceAccess = @(@{ id = $ScopeId.ToString(); type = 'Scope' })
    })
    return [ordered]@{
        api = [ordered]@{
            displayName = 'OpenTrainingPlus-dev-api'
            signInAudience = 'AzureADMyOrg'
            tags = $tag
            api = @{
                requestedAccessTokenVersion = 2
                oauth2PermissionScopes = @(@{
                    id = $ScopeId.ToString()
                    value = 'access_as_user'
                    type = 'Admin'
                    isEnabled = $true
                    adminConsentDisplayName = 'Access OpenTrainingPlus as the signed-in user'
                    adminConsentDescription = 'Access OpenTrainingPlus using the signed-in user identity; application roles are enforced by the API.'
                })
            }
        }
        spa = [ordered]@{
            displayName = 'OpenTrainingPlus-dev-admin-spa'
            signInAudience = 'AzureADMyOrg'
            tags = $tag
            spa = @{ redirectUris = @($SpaRedirectUri) }
            isFallbackPublicClient = $false
            requiredResourceAccess = $permission
        }
        android = [ordered]@{
            displayName = 'OpenTrainingPlus-dev-android'
            signInAudience = 'AzureADMyOrg'
            tags = $tag
            publicClient = @{ redirectUris = @("msauth://$AndroidPackageName/$([uri]::EscapeDataString($AndroidSignatureHash))") }
            isFallbackPublicClient = $false
            requiredResourceAccess = $permission
        }
    }
}
