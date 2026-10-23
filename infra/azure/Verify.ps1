param(
    [Parameter(Mandatory = $true)][string]$SubscriptionId,
    [string]$ResourceGroup = 'rg-opentrainingplus-dev',
    [string]$DeploymentName = 'opentraining-foundation-v2',
    [string]$AzureCli = 'az'
)

$ErrorActionPreference = 'Stop'
function Get-Azure {
    param([string[]]$Arguments)
    $result = & $AzureCli @Arguments
    if ($LASTEXITCODE -ne 0) { throw "Azure check failed: $($Arguments[0]) $($Arguments[1])" }
    return ($result | ConvertFrom-Json)
}
function Assert-Check {
    param([bool]$Condition, [string]$Message)
    if (-not $Condition) { throw "FAIL: $Message" }
    Write-Output "PASS: $Message"
}

$scope = "/subscriptions/$SubscriptionId/resourceGroups/$ResourceGroup"
$deployment = Get-Azure -Arguments @('deployment', 'group', 'show', '--subscription', $SubscriptionId, '--resource-group', $ResourceGroup, '--name', $DeploymentName, '--output', 'json')
Assert-Check ($deployment.properties.provisioningState -eq 'Succeeded') 'ARM foundation deployment succeeded'
$outputs = $deployment.properties.outputs
$group = Get-Azure -Arguments @('group', 'show', '--subscription', $SubscriptionId, '--name', $ResourceGroup, '--output', 'json')
Assert-Check ($group.tags.app -eq 'OpenTrainingPlus') 'Dedicated app resource-group ownership tag'
$api = Get-Azure -Arguments @('resource', 'show', '--ids', "$scope/providers/Microsoft.Web/sites/$($outputs.apiName.value)", '--api-version', '2024-04-01', '--output', 'json')
$config = $api.properties.functionAppConfig
Assert-Check ($api.properties.state -eq 'Running' -and $api.properties.httpsOnly -and $api.identity.type -eq 'SystemAssigned') 'Running HTTPS-only managed-identity Function hosting'
Assert-Check ($config.runtime.name -eq 'dotnet-isolated' -and $config.runtime.version -eq '10.0' -and @($config.scaleAndConcurrency.alwaysReady).Count -eq 0) '.NET 10 isolated with no always-ready instances'
Assert-Check ($config.deployment.storage.authentication.type -eq 'SystemAssignedIdentity') 'Keyless Functions package storage'
$db = Get-Azure -Arguments @('resource', 'show', '--ids', $outputs.databaseId.value, '--api-version', '2023-08-01', '--output', 'json')
Assert-Check ($db.sku.name -eq 'GP_S_Gen5' -and $db.properties.useFreeLimit -and $db.properties.freeLimitExhaustionBehavior -eq 'AutoPause' -and $db.properties.autoPauseDelay -eq 60 -and $db.properties.maxSizeBytes -eq 34359738368) 'SQL free offer, no paid overage, 60-minute pause and 32-GiB limit'
$aadOnly = Get-Azure -Arguments @('resource', 'show', '--ids', "$scope/providers/Microsoft.Sql/servers/$($outputs.sqlServerName.value)/azureADOnlyAuthentications/Default", '--api-version', '2023-08-01', '--output', 'json')
Assert-Check ([bool]$aadOnly.properties.azureADOnlyAuthentication) 'SQL Entra-only authentication'
$firewalls = Get-Azure -Arguments @('sql', 'server', 'firewall-rule', 'list', '--subscription', $SubscriptionId, '--resource-group', $ResourceGroup, '--server', $outputs.sqlServerName.value, '--output', 'json')
Assert-Check (@($firewalls | Where-Object { $_.name -ne 'AllowAzureServices' }).Count -eq 0) 'No temporary operator SQL firewall rules remain'
$stores = Get-Azure -Arguments @('storage', 'account', 'list', '--subscription', $SubscriptionId, '--resource-group', $ResourceGroup, '--output', 'json')
Assert-Check (@($stores).Count -eq 2) 'Separate host and logo storage accounts'
foreach ($store in $stores) {
    Assert-Check ($store.sku.name -eq 'Standard_LRS' -and $store.allowBlobPublicAccess -eq $false -and $store.allowSharedKeyAccess -eq $false -and $store.enableHttpsTrafficOnly -and $store.minimumTlsVersion -eq 'TLS1_2') "Private keyless LRS HTTPS storage: $($store.name)"
}
$budget = Get-Azure -Arguments @('rest', '--method', 'get', '--url', "$scope/providers/Microsoft.Consumption/budgets/opentraining-monthly?api-version=2024-08-01", '--output', 'json')
Assert-Check ($budget.properties.amount -eq 10 -and $budget.properties.timeGrain -eq 'Monthly') 'Monthly 10-unit billing-currency notification budget (not a cap)'
foreach ($threshold in @(50, 80, 100)) {
    $notification = $budget.properties.notifications."actual$threshold"
    Assert-Check ($notification.enabled -and $notification.threshold -eq $threshold -and $notification.contactRoles -contains 'Owner') "Budget owner notification at $threshold percent"
}
$alert = Get-Azure -Arguments @('monitor', 'metrics', 'alert', 'show', '--subscription', $SubscriptionId, '--resource-group', $ResourceGroup, '--name', 'opentraining-sql-free-70-percent-used', '--output', 'json')
$criterion = $alert.criteria.allOf[0]
Assert-Check ($alert.enabled -and $criterion.metricName -eq 'free_amount_remaining' -and $criterion.threshold -eq 30000 -and $criterion.timeAggregation -eq 'Minimum' -and @($alert.actions).Count -gt 0) 'SQL 70-percent free-compute usage alert'
$workspace = Get-Azure -Arguments @('resource', 'show', '--ids', "$scope/providers/Microsoft.OperationalInsights/workspaces/$($outputs.workspaceName.value)", '--api-version', '2023-09-01', '--output', 'json')
Assert-Check ($workspace.properties.retentionInDays -eq 30 -and $workspace.properties.workspaceCapping.dailyQuotaGb -eq 0.1) 'Monitoring 30-day retention and 0.1-GB daily ingestion cap'
$admin = Get-Azure -Arguments @('staticwebapp', 'show', '--subscription', $SubscriptionId, '--resource-group', $ResourceGroup, '--name', $outputs.adminName.value, '--output', 'json')
Assert-Check ($admin.sku.name -eq 'Free') 'Static Web Apps Free hosting'
foreach ($url in @($outputs.apiUrl.value, $outputs.adminUrl.value)) {
    $response = Invoke-WebRequest -UseBasicParsing -Uri $url -TimeoutSec 90
    Assert-Check ($response.StatusCode -eq 200) "Provider hosting HTTPS response, not application acceptance: $url"
}
