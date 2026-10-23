param(
    [Parameter(Mandatory = $true)][string]$SubscriptionId,
    [string]$ResourceGroup = 'rg-opentrainingplus-dev',
    [string]$AppName = 'func-opentraining-qyp4vgtbdj',
    [string]$AzureCli = 'az'
)

$ErrorActionPreference = 'Stop'
$target = @('--subscription', $SubscriptionId, '--resource-group', $ResourceGroup, '--name', $AppName)
$app = & $AzureCli resource show --ids "/subscriptions/$SubscriptionId/resourceGroups/$ResourceGroup/providers/Microsoft.Web/sites/$AppName" --api-version 2024-04-01 --output json
if ($LASTEXITCODE -ne 0) { throw 'Cannot inspect the deployment target.' }
if (($app | ConvertFrom-Json).tags.app -ne 'OpenTrainingPlus') { throw 'Unexpected application ownership.' }
$settingsJson = & $AzureCli functionapp config appsettings list @target --output json
if ($LASTEXITCODE -ne 0) { throw 'Cannot inspect existing application settings.' }
$settings = @{}
foreach ($item in ($settingsJson | ConvertFrom-Json)) { $settings[$item.name] = $item.value }
if (-not $settings['Sql__ConnectionString'] -or $settings['Sql__ConnectionString'] -notmatch 'Authentication=Active Directory Managed Identity') {
    throw 'Foundation managed-identity SQL connection setting is missing.'
}
$key = $settings['CursorSigningKey']
if (-not $key) {
    $bytes = New-Object byte[] 32
    $random = [System.Security.Cryptography.RandomNumberGenerator]::Create()
    try { $random.GetBytes($bytes); $key = [Convert]::ToBase64String($bytes) }
    finally { $random.Dispose(); [Array]::Clear($bytes, 0, $bytes.Length) }
}
if ([Convert]::FromBase64String($key).Length -lt 32) { throw 'Existing cursor key is too short.' }
$updates = @(
    'AuthenticationMode=password',
    'CLUBS_API_ENABLED=true',
    'ClubsEnvironment=dev',
    ('ClubsSqlConnectionString=' + $settings['Sql__ConnectionString']),
    ('CursorSigningKey=' + $key)
)
try {
    & $AzureCli functionapp config appsettings set @target --settings @updates --only-show-errors --output none
    if ($LASTEXITCODE -ne 0) { throw 'Password API configuration failed.' }
    Write-Output 'PASS: password authentication, existing managed-identity SQL and stable cursor key configured; no secrets printed.'
} finally {
    $key = $null
    $updates = $null
    $settingsJson = $null
    $settings = $null
}
