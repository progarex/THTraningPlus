param(
    [Parameter(Mandatory = $true)][string]$SubscriptionId,
    [string]$ResourceGroup = 'rg-opentrainingplus-dev',
    [string]$AppName = 'swa-opentraining-qyp4vgtbdj',
    [string]$AzureCli = 'az'
)

$ErrorActionPreference = 'Stop'
$admin = [System.IO.Path]::GetFullPath((Join-Path $PSScriptRoot '..\..\apps\admin-web'))
$appJson = & $AzureCli staticwebapp show --subscription $SubscriptionId --resource-group $ResourceGroup --name $AppName --output json
if ($LASTEXITCODE -ne 0) { throw 'Cannot inspect the existing Static Web App.' }
$app = $appJson | ConvertFrom-Json
if ($app.tags.app -ne 'OpenTrainingPlus' -or $app.sku.name -ne 'Free') {
    throw 'Refusing to deploy to a non-app-owned or non-Free Static Web App.'
}
& npm.cmd --prefix $admin run build
if ($LASTEXITCODE -ne 0) { throw 'Admin production build failed; nothing deployed.' }
$previous = $env:SWA_CLI_DEPLOYMENT_TOKEN
try {
    $token = & $AzureCli staticwebapp secrets list --subscription $SubscriptionId --resource-group $ResourceGroup --name $AppName --query properties.apiKey --output tsv
    if ($LASTEXITCODE -ne 0 -or [string]::IsNullOrWhiteSpace($token)) { throw 'Cannot acquire the deployment credential.' }
    $env:SWA_CLI_DEPLOYMENT_TOKEN = $token.Trim()
    $token = $null
    & (Join-Path $admin 'node_modules\.bin\swa.cmd') deploy (Join-Path $admin 'dist') --env production --no-use-keychain
    if ($LASTEXITCODE -ne 0) { throw 'Static Web Apps deployment failed.' }
    Write-Output "Admin published to https://$($app.defaultHostname)"
} finally {
    $token = $null
    $env:SWA_CLI_DEPLOYMENT_TOKEN = $previous
}
