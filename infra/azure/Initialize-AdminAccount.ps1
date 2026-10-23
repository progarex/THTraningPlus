param(
    [Parameter(Mandatory = $true)][string]$SubscriptionId,
    [switch]$ExistingAccount,
    [string]$AzureCli = 'az',
    [string]$ApiUrl = 'https://func-opentraining-qyp4vgtbdj.azurewebsites.net/api/v1'
)

$ErrorActionPreference = 'Stop'
$username = (Read-Host 'OpenTraining+ username').Trim()
$displayName = if (-not $ExistingAccount) { (Read-Host 'Display name').Trim() } else { $null }
$secure = Read-Host 'Password (12-128 characters for a new account)' -AsSecureString
$pointer = [IntPtr]::Zero
$session = $null
try {
    $pointer = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
    $password = [Runtime.InteropServices.Marshal]::PtrToStringBSTR($pointer)
    $body = @{ username = $username; password = $password }
    $route = if ($ExistingAccount) { '/auth/login' } else { '/auth/register' }
    if (-not $ExistingAccount) { $body.displayName = $displayName }
    try {
        $session = Invoke-RestMethod -Uri ($ApiUrl.TrimEnd('/') + $route) -Method POST -ContentType 'application/json' -Body ($body | ConvertTo-Json -Compress) -TimeoutSec 90
    } catch [System.Net.WebException] {
        if ($_.Exception.Response) { throw ('Account request failed with HTTP ' + [int]$_.Exception.Response.StatusCode + '. No administrator privilege was granted.') }
        throw 'Account request could not reach the deployed API. No administrator privilege was granted.'
    }
    if (-not $session.userId -or -not $session.accessToken) { throw 'Invalid account response; no administrator privilege was granted.' }
    & powershell.exe -NoProfile -ExecutionPolicy RemoteSigned -File (Join-Path $PSScriptRoot 'Invoke-AppSql.ps1') -SubscriptionId $SubscriptionId -AzureCli $AzureCli -BootstrapUserId $session.userId -OperatorAuditId ([guid]::NewGuid().ToString()) -ScriptFiles (Join-Path $PSScriptRoot '..\..\backend\azure\operations\bootstrap_platform_admin.sql')
    if ($LASTEXITCODE -ne 0) { throw 'Operator promotion failed; the account remains subject to its current database permissions.' }
    $me = Invoke-RestMethod -Uri ($ApiUrl.TrimEnd('/') + '/me') -Headers @{ Authorization = ('Bearer ' + $session.accessToken) } -TimeoutSec 90
    if (-not $me.isPlatformAdmin -or $me.status -ne 'ACTIVE') { throw 'Administrator verification failed.' }
    Write-Output "PASS: $username is an active platform administrator. Sign in on the deployed website with your chosen password."
} finally {
    $body = $null
    $password = $null
    $secure.Dispose()
    if ($pointer -ne [IntPtr]::Zero) { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($pointer) }
    if ($session -and $session.accessToken) {
        try {
            Invoke-RestMethod -Uri ($ApiUrl.TrimEnd('/') + '/auth/logout') -Method POST -Headers @{ Authorization = ('Bearer ' + $session.accessToken) } -TimeoutSec 90 | Out-Null
        } catch [System.Net.WebException] { Write-Warning 'Bootstrap-session logout was not confirmed. The one-hour session must be revoked or allowed to expire.' }
    }
    $session = $null
}
