param(
    [Parameter(Mandatory = $true)][string]$SubscriptionId,
    [Parameter(Mandatory = $true)][string]$SqlAdministratorObjectId,
    [Parameter(Mandatory = $true)][string]$SqlAdministratorName,
    [string]$ResourceGroup = 'rg-opentrainingplus-dev',
    [string]$Location = 'westeurope',
    [string]$SqlLocation = 'northeurope',
    [string]$AzureCli = 'az',
    [switch]$Apply
)

$ErrorActionPreference = 'Stop'
function Invoke-Azure {
    param([string[]]$Arguments)
    & $AzureCli @Arguments
    if ($LASTEXITCODE -ne 0) { throw "Azure CLI failed: $($Arguments[0]) $($Arguments[1])" }
}

$group = Invoke-Azure -Arguments @('group', 'show', '--name', $ResourceGroup, '--subscription', $SubscriptionId, '--output', 'json') | ConvertFrom-Json
if ($group.tags.app -ne 'OpenTrainingPlus') {
    throw 'Refusing to deploy into a resource group not tagged exclusively for OpenTrainingPlus.'
}
$common = @(
    '--subscription', $SubscriptionId, '--resource-group', $ResourceGroup,
    '--template-file', (Join-Path $PSScriptRoot 'main.bicep'),
    '--parameters', "location=$Location", "sqlLocation=$SqlLocation",
    "sqlAdministratorObjectId=$SqlAdministratorObjectId", "sqlAdministratorName=$SqlAdministratorName"
)
Invoke-Azure -Arguments (@('deployment', 'group', 'what-if') + $common)
if (-not $Apply) {
    Write-Output 'Preview only. Add -Apply to deploy the reviewed changes.'
    return
}
Invoke-Azure -Arguments (@('deployment', 'group', 'create', '--name', 'opentraining-foundation-v2') + $common)
$monthStart = (Get-Date -Day 1).ToString('yyyy-MM-01')
Invoke-Azure -Arguments @(
    'deployment', 'group', 'create', '--name', 'opentraining-cost-budget',
    '--subscription', $SubscriptionId, '--resource-group', $ResourceGroup,
    '--template-file', (Join-Path $PSScriptRoot 'budget.bicep'),
    '--parameters', "startDate=$monthStart"
)
$outputs = Invoke-Azure -Arguments @(
    'deployment', 'group', 'show', '--name', 'opentraining-foundation-v2',
    '--subscription', $SubscriptionId, '--resource-group', $ResourceGroup,
    '--query', 'properties.outputs', '--output', 'json'
) | ConvertFrom-Json
Invoke-Azure -Arguments @(
    'deployment', 'group', 'create', '--name', 'opentraining-sql-quota-alert',
    '--subscription', $SubscriptionId, '--resource-group', $ResourceGroup,
    '--template-file', (Join-Path $PSScriptRoot 'sql-quota-alert.bicep'),
    '--parameters', "databaseResourceId=$($outputs.databaseId.value)", "databaseLocation=$SqlLocation"
)
