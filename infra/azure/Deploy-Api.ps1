param(
    [Parameter(Mandatory = $true)][string]$SubscriptionId,
    [Parameter(Mandatory = $true)][string]$ProjectFile,
    [Parameter(Mandatory = $true)][string]$OutputDirectory,
    [string]$ResourceGroup = 'rg-opentrainingplus-dev',
    [string]$AppName = 'func-opentraining-qyp4vgtbdj',
    [string]$Dotnet = (Join-Path $env:USERPROFILE '.dotnet\dotnet.exe'),
    [string]$AzureCli = 'az'
)

$ErrorActionPreference = 'Stop'
$appJson = & $AzureCli resource show --ids "/subscriptions/$SubscriptionId/resourceGroups/$ResourceGroup/providers/Microsoft.Web/sites/$AppName" --api-version 2024-04-01 --output json
if ($LASTEXITCODE -ne 0) { throw 'Cannot inspect the existing Function App.' }
$app = $appJson | ConvertFrom-Json
if ($app.tags.app -ne 'OpenTrainingPlus' -or $app.properties.functionAppConfig.runtime.name -ne 'dotnet-isolated') { throw 'Refusing deployment to an unexpected Function App.' }
$output = [System.IO.Path]::GetFullPath($OutputDirectory)
if (Test-Path -LiteralPath $output) {
    throw 'Choose a new empty publish directory to avoid packaging stale application files.'
}
New-Item -ItemType Directory -Path $output | Out-Null
& $Dotnet publish $ProjectFile --configuration Release --output $output --no-self-contained -p:UseAppHost=false
if ($LASTEXITCODE -ne 0) { throw 'API publish failed; nothing deployed.' }
if (-not (Test-Path -LiteralPath (Join-Path $output 'host.json'))) { throw 'Publish did not produce a Functions host package.' }
if (-not (Test-Path -LiteralPath (Join-Path $output '.azurefunctions'))) { throw 'Publish did not produce the required Functions extensions.' }
$zip = $output + '.zip'
if (Test-Path -LiteralPath $zip) { throw 'Archive already exists; choose a new publish directory.' }
Add-Type -AssemblyName System.IO.Compression.FileSystem
Add-Type -AssemblyName System.IO.Compression
$archive = [System.IO.Compression.ZipFile]::Open($zip, [System.IO.Compression.ZipArchiveMode]::Create)
try {
    foreach ($file in (Get-ChildItem -LiteralPath $output -Recurse -File -Force)) {
        $entry = $file.FullName.Substring($output.TrimEnd('\').Length + 1).Replace('\', '/')
        [System.IO.Compression.ZipFileExtensions]::CreateEntryFromFile($archive, $file.FullName, $entry, [System.IO.Compression.CompressionLevel]::Optimal) | Out-Null
    }
} finally { $archive.Dispose() }
$previousId = & $AzureCli functionapp log deployment list --subscription $SubscriptionId --resource-group $ResourceGroup --name $AppName --query 'sort_by(@, &received_time)[-1].id' --output tsv --only-show-errors
if ($LASTEXITCODE -ne 0) { throw 'Cannot establish the previous deployment before publishing.' }
& $AzureCli functionapp deployment source config-zip --subscription $SubscriptionId --resource-group $ResourceGroup --name $AppName --src $zip --build-remote false --timeout 600 --only-show-errors --output none
$deploymentExitCode = $LASTEXITCODE
if ($deploymentExitCode -ne 0) { Write-Warning 'Deployment CLI returned an error. Checking the actual deployment record and HTTP health; upload success is not assumed.' }
$recordJson = & $AzureCli functionapp log deployment list --subscription $SubscriptionId --resource-group $ResourceGroup --name $AppName --query 'sort_by(@, &received_time)[-1].{id:id,status:status,active:active}' --output json --only-show-errors
if ($LASTEXITCODE -ne 0) { throw 'Cannot confirm the actual deployment result.' }
$record = $recordJson | ConvertFrom-Json
if ($record.id -eq $previousId -or $record.status -ne 4 -or -not $record.active) { throw 'The new API deployment is not confirmed successful and active.' }
$health = Invoke-WebRequest -UseBasicParsing -Uri ("https://" + $app.properties.defaultHostName + '/api/v1/meta') -TimeoutSec 90
if ($health.StatusCode -ne 200 -or $health.Headers['Content-Type'] -notmatch 'application/json' -or ($health.Content | ConvertFrom-Json).apiVersion -ne '1') {
    throw 'The activated API package did not pass its SQL-free HTTP health check.'
}
Write-Output "PASS: new deployment $($record.id) is successful/active and the real versioned API responds. Verify SQL-backed routes separately."
