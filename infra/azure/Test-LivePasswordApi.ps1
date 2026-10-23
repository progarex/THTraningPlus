param(
    [Parameter(Mandatory = $true)][string]$SubscriptionId,
    [string]$AzureCli = 'az',
    [string]$ApiUrl = 'https://func-opentraining-qyp4vgtbdj.azurewebsites.net/api/v1'
)

$ErrorActionPreference = 'Stop'
function Assert-Live {
    param([bool]$Condition, [string]$Message)
    if (-not $Condition) { throw "FAIL: $Message" }
    Write-Output "PASS: $Message"
}
function Call-Api {
    param([string]$Path, [string]$Method = 'GET', $Body, [string]$Token, [string]$Key)
    $parameters = @{ Uri = $ApiUrl.TrimEnd('/') + $Path; Method = $Method; UseBasicParsing = $true; TimeoutSec = 90; Headers = @{ Accept = 'application/json' } }
    if ($Token) { $parameters.Headers.Authorization = "Bearer $Token" }
    if ($Key) { $parameters.Headers['Idempotency-Key'] = $Key }
    if ($null -ne $Body) { $parameters.Body = $Body | ConvertTo-Json -Compress -Depth 10; $parameters.ContentType = 'application/json' }
    try {
        $response = Invoke-WebRequest @parameters
        $data = if ($response.Content) { $response.Content | ConvertFrom-Json } else { $null }
        return @{ Status = [int]$response.StatusCode; Data = $data; Headers = $response.Headers }
    } catch [System.Net.WebException] {
        $response = $_.Exception.Response
        if (-not $response) { throw 'Live API network request failed.' }
        $reader = New-Object System.IO.StreamReader($response.GetResponseStream())
        try { $content = $reader.ReadToEnd() } finally { $reader.Dispose() }
        $problem = if ($content) { $content | ConvertFrom-Json } else { $null }
        return @{ Status = [int]$response.StatusCode; Headers = $response.Headers; Data = $problem }
    }
}

$bytes = New-Object byte[] 32
$random = [System.Security.Cryptography.RandomNumberGenerator]::Create()
try { $random.GetBytes($bytes); $password = [Convert]::ToBase64String($bytes) }
finally { $random.Dispose(); [Array]::Clear($bytes, 0, $bytes.Length) }
$username = 'integration-' + [guid]::NewGuid().ToString('N').Substring(0, 12)
$session = $null
$userId = $null
$auditId = [guid]::NewGuid().ToString()
try {
    $created = Call-Api '/auth/register' 'POST' @{ username = $username; password = $password; displayName = 'Development integration account' }
    Assert-Live ($created.Status -eq 201 -and $created.Data.accessToken -and $created.Data.userId) 'Real database username/password registration'
    Assert-Live ($created.Headers['Cache-Control'] -match 'no-store') 'Credential response is not cacheable'
    $session = $created.Data.accessToken
    $userId = $created.Data.userId
    $me = Call-Api '/me' -Token $session
    Assert-Live ($me.Status -eq 200 -and $me.Data.status -eq 'ACTIVE' -and -not $me.Data.isPlatformAdmin -and @($me.Data.ownedClubs).Count -eq 0) 'Registration cannot grant administration or ownership'
    $invalid = Call-Api '/auth/login' 'POST' @{ username = $username; password = 'not the actual passphrase' }
    Assert-Live ($invalid.Status -eq 401) 'Wrong password denied by the deployed password verifier'
    $unknown = Call-Api '/auth/login' 'POST' @{ username = ('absent-' + [guid]::NewGuid().ToString('N').Substring(0, 12)); password = 'not the actual passphrase' }
    Assert-Live ($unknown.Status -eq 401) 'Unknown username receives the same denial status'
    $login = Call-Api '/auth/login' 'POST' @{ username = $username.ToUpperInvariant(); password = $password }
    Assert-Live ($login.Status -eq 200 -and $login.Data.userId -eq $userId -and $login.Data.accessToken -ne $session) 'Normalized username and correct password create a distinct real session'
    $extraSession = $login.Data.accessToken
    $logout = Call-Api '/auth/logout' 'POST' -Token $extraSession
    Assert-Live ($logout.Status -eq 204) 'Server-side logout succeeds'
    $revoked = Call-Api '/me' -Token $extraSession
    Assert-Live ($revoked.Status -eq 401) 'Logged-out session is actually revoked in SQL'
    & powershell.exe -NoProfile -ExecutionPolicy RemoteSigned -File (Join-Path $PSScriptRoot 'Invoke-AppSql.ps1') -SubscriptionId $SubscriptionId -AzureCli $AzureCli -BootstrapUserId $userId -OperatorAuditId $auditId -ScriptFiles (Join-Path $PSScriptRoot '..\..\backend\azure\operations\bootstrap_platform_admin.sql')
    if ($LASTEXITCODE -ne 0) { throw 'Explicit operator bootstrap failed.' }
    $admin = Call-Api '/me' -Token $session
    Assert-Live ($admin.Status -eq 200 -and $admin.Data.isPlatformAdmin) 'Current database role is observed by an already-issued session'
    $clubs = @(
        @{ slug = 'opentraining-madrid-dev'; name = 'OpenTraining+ Madrid'; kind = 'CLUB'; city = 'Madrid'; country = 'ES'; timeZone = 'Europe/Madrid'; isListed = $true; description = 'Development test club for OpenTraining+ app and web integration.' },
        @{ slug = 'opentraining-santiago-dev'; name = 'OpenTraining+ Santiago'; kind = 'CLUB'; city = 'Santiago'; country = 'CL'; timeZone = 'America/Santiago'; isListed = $true; description = 'Development test club for OpenTraining+ app and web integration.' }
    )
    foreach ($club in $clubs) {
        $public = Call-Api ('/clubs?query=' + [uri]::EscapeDataString($club.name))
        $existing = @($public.Data.items | Where-Object { $_.slug -eq $club.slug })
        if ($existing.Count -eq 1) {
            Assert-Live ($existing[0].name -eq $club.name) "Existing real integration club retained: $($club.name)"
            continue
        }
        $key = [guid]::NewGuid().ToString()
        $result = Call-Api '/admin/clubs' 'POST' $club -Token $session -Key $key
        Assert-Live ($result.Status -eq 201 -and $result.Data.id -and $result.Data.name -eq $club.name) "Authenticated API creates real club: $($club.name)"
        $replay = Call-Api '/admin/clubs' 'POST' $club -Token $session -Key $key
        Assert-Live ($replay.Status -eq 201 -and $replay.Data.id -eq $result.Data.id) 'Idempotent replay does not create a duplicate club'
        Write-Output ("CLUB: " + $result.Data.name + ' / ' + $result.Data.id)
    }
} finally {
    if ($session) {
        $result = Call-Api '/auth/logout' 'POST' -Token $session
        if ($result.Status -notin @(204, 401)) { Write-Warning 'Server logout was not confirmed; revoke the development integration account sessions explicitly.' }
    }
    if ($userId) {
        & powershell.exe -NoProfile -ExecutionPolicy RemoteSigned -File (Join-Path $PSScriptRoot 'Invoke-AppSql.ps1') -SubscriptionId $SubscriptionId -AzureCli $AzureCli -BootstrapUserId $userId -OperatorAuditId $auditId -ScriptFiles (Join-Path $PSScriptRoot '..\..\backend\azure\operations\cleanup_integration_account.sql')
        if ($LASTEXITCODE -ne 0) { throw "Explicit cleanup of development integration account $userId failed." }
    }
    $password = $null
    $session = $null
    $extraSession = $null
    $created = $null
    $login = $null
}
