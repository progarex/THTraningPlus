// Cloud & FinOps Engineer — provisioned 2026-10-23 into rg-opentrainingplus (westeurope web, northeurope SQL); see apps/web/README.md.
targetScope = 'resourceGroup'

@description('ADR-approved EU co-location. Owner must verify Linux F1 capacity and the subscription SQL free-region selection.')
@allowed([
  'spaincentral'
  'westeurope'
  'northeurope'
  'francecentral'
  'germanywestcentral'
  'italynorth'
  'polandcentral'
  'swedencentral'
  'austriaeast'
  'belgiumcentral'
])
param location string

@description('Azure SQL region. Defaults to location; set when the subscription cannot provision SQL/free-offer databases there.')
@allowed([
  'spaincentral'
  'westeurope'
  'northeurope'
  'francecentral'
  'germanywestcentral'
  'italynorth'
  'polandcentral'
  'swedencentral'
  'austriaeast'
  'belgiumcentral'
])
param sqlLocation string = location

@description('Existing owner/DBA Entra administrator object ID; not the CI deployment principal.')
@minLength(36)
@maxLength(36)
param sqlAdministratorObjectId string
param sqlAdministratorLogin string

@allowed(['User', 'Group'])
param sqlAdministratorPrincipalType string = 'Group'

@description('Owner-confirmed billing currency. This is an attestation, not an API currency override.')
@allowed(['EUR'])
param confirmedBillingCurrency string

@description('First day of the approved current budget month: YYYY-MM-01.')
@minLength(10)
@maxLength(10)
param budgetStartDate string

@minLength(1)
param notificationEmails array

@description('JSON map of key IDs to canonical base64 signing keys of at least 32 random bytes; inject securely, never commit.')
@secure()
param jwtSigningKeys string
param jwtActiveKeyId string

@description('Canonical base64 of at least 32 random bytes; inject securely, never commit.')
@secure()
param appKeyPepper string

@description('Explicit approved IPv4 egress/DBA addresses. Empty fails closed; no Allow Azure Services wildcard.')
param sqlAllowedIpv4Addresses array = []

@description('Empty disables extra resources. Set only to an owner-approved ADR permitting a SQL metric alert and email-only action group, with notification-cost proof.')
param sqlQuotaAlertAdr string = ''

@description('Optional web/plan name revision (for example -r2) to replace the web tier without touching SQL.')
@maxLength(6)
param webRevision string = ''

var approvedScope = resourceGroup().name == 'rg-opentrainingplus'
var enableQuotaAlert = approvedScope && !empty(sqlQuotaAlertAdr)
var suffix = take(uniqueString(resourceGroup().id), 10)
var sqlSuffix = sqlLocation == location ? suffix : take(uniqueString(resourceGroup().id, sqlLocation), 10)
var webName = 'app-opentrainingplus-${suffix}${webRevision}'
var tags = {
  app: 'OpenTrainingPlus'
  managedBy: 'bicep'
  producer: 'Cloud & FinOps Engineer'
}

resource plan 'Microsoft.Web/serverfarms@2024-11-01' = if (approvedScope) {
  name: 'plan-opentrainingplus-${suffix}${webRevision}'
  location: location
  tags: tags
  kind: 'linux'
  sku: {
    name: 'F1'
    tier: 'Free'
    capacity: 1
  }
  properties: {
    reserved: true
  }
}

resource sqlServer 'Microsoft.Sql/servers@2023-08-01' = if (approvedScope) {
  name: 'sql-opentrainingplus-${sqlSuffix}'
  location: sqlLocation
  tags: tags
  properties: {
    version: '12.0'
    minimalTlsVersion: '1.2'
    publicNetworkAccess: 'Enabled'
    administrators: {
      administratorType: 'ActiveDirectory'
      azureADOnlyAuthentication: true
      principalType: sqlAdministratorPrincipalType
      sid: sqlAdministratorObjectId
      login: sqlAdministratorLogin
      tenantId: tenant().tenantId
    }
  }
}

resource database 'Microsoft.Sql/servers/databases@2023-08-01' = if (approvedScope) {
  parent: sqlServer
  name: 'opentrainingplus'
  location: sqlLocation
  tags: tags
  sku: {
    name: 'GP_S_Gen5'
    tier: 'GeneralPurpose'
    family: 'Gen5'
    capacity: 2
  }
  properties: {
    createMode: 'Default'
    autoPauseDelay: 60
    minCapacity: json('0.5')
    maxSizeBytes: 34359738368
    useFreeLimit: true
    freeLimitExhaustionBehavior: 'AutoPause'
    requestedBackupStorageRedundancy: 'Local'
    zoneRedundant: false
  }
}

resource retention 'Microsoft.Sql/servers/databases/backupShortTermRetentionPolicies@2023-08-01' = if (approvedScope) {
  parent: database
  name: 'default'
  properties: {
    retentionDays: 7
  }
}

resource sqlFirewall 'Microsoft.Sql/servers/firewallRules@2023-08-01' = [for (address, index) in sqlAllowedIpv4Addresses: if (approvedScope && address != '0.0.0.0') {
  parent: sqlServer
  name: 'approved-ip-${index}'
  properties: {
    startIpAddress: address
    endIpAddress: address
  }
}]

resource web 'Microsoft.Web/sites@2024-11-01' = if (approvedScope) {
  name: webName
  location: location
  tags: tags
  kind: 'app,linux'
  identity: {
    type: 'SystemAssigned'
  }
  properties: {
    serverFarmId: plan!.id
    httpsOnly: true
    clientAffinityEnabled: false
    publicNetworkAccess: 'Enabled'
    siteConfig: {
      linuxFxVersion: 'NODE|24-lts'
      appCommandLine: 'node dist/server/index.js'
      alwaysOn: false
      ftpsState: 'Disabled'
      minTlsVersion: '1.2'
      scmMinTlsVersion: '1.2'
      webSocketsEnabled: false
    }
  }
}

resource appSettings 'Microsoft.Web/sites/config@2024-11-01' = if (approvedScope) {
  parent: web
  name: 'appsettings'
  properties: {
    NODE_ENV: 'production'
    HOST: '0.0.0.0'
    PUBLIC_ORIGIN: 'https://${web!.properties.defaultHostName}'
    SQL_SERVER: sqlServer!.properties.fullyQualifiedDomainName
    SQL_DATABASE: database!.name
    SQL_AUTHENTICATION: 'managed-identity'
    SQL_ENCRYPT: 'true'
    SQL_TRUST_SERVER_CERTIFICATE: 'false'
    JWT_SIGNING_KEYS: jwtSigningKeys
    JWT_ACTIVE_KEY_ID: jwtActiveKeyId
    APP_KEY_PEPPER: appKeyPepper
    SCM_DO_BUILD_DURING_DEPLOYMENT: 'false'
    ENABLE_ORYX_BUILD: 'false'
  }
}

resource budget 'Microsoft.Consumption/budgets@2024-08-01' = if (approvedScope) {
  name: 'opentrainingplus-monthly-${toLower(confirmedBillingCurrency)}'
  properties: {
    category: 'Cost'
    amount: 5
    timeGrain: 'Monthly'
    timePeriod: {
      startDate: '${budgetStartDate}T00:00:00Z'
    }
    notifications: {
      actual50: {
        enabled: true
        operator: 'GreaterThanOrEqualTo'
        threshold: 50
        thresholdType: 'Actual'
        contactEmails: notificationEmails
      }
      actual80: {
        enabled: true
        operator: 'GreaterThanOrEqualTo'
        threshold: 80
        thresholdType: 'Actual'
        contactEmails: notificationEmails
      }
      actual100: {
        enabled: true
        operator: 'GreaterThanOrEqualTo'
        threshold: 100
        thresholdType: 'Actual'
        contactEmails: notificationEmails
      }
    }
  }
}

resource quotaRecipients 'Microsoft.Insights/actionGroups@2023-01-01' = if (enableQuotaAlert) {
  name: 'ag-opentrainingplus-sql'
  location: 'global'
  tags: union(tags, { approval: sqlQuotaAlertAdr })
  properties: {
    groupShortName: 'OTPlusSQL'
    enabled: true
    emailReceivers: [for (email, index) in notificationEmails: {
      name: 'approved-email-${index}'
      emailAddress: email
      useCommonAlertSchema: true
    }]
  }
}

resource quotaWarning 'Microsoft.Insights/metricAlerts@2018-03-01' = if (enableQuotaAlert) {
  name: 'opentrainingplus-sql-free-70-percent'
  location: 'global'
  tags: union(tags, { approval: sqlQuotaAlertAdr })
  properties: {
    description: '70% free compute consumed; warning only. SQL free-limit AutoPause remains the enforcement.'
    severity: 2
    enabled: true
    scopes: [database!.id]
    targetResourceType: 'Microsoft.Sql/servers/databases'
    targetResourceRegion: location
    evaluationFrequency: 'PT5M'
    windowSize: 'PT15M'
    autoMitigate: true
    criteria: {
      'odata.type': 'Microsoft.Azure.Monitor.SingleResourceMultipleMetricCriteria'
      allOf: [
        {
          name: 'MonthlyFreeComputeRemaining'
          metricNamespace: 'Microsoft.Sql/servers/databases'
          metricName: 'free_amount_remaining'
          operator: 'LessThanOrEqual'
          threshold: 30000
          timeAggregation: 'Minimum'
          criterionType: 'StaticThresholdCriterion'
        }
      ]
    }
    actions: [{ actionGroupId: quotaRecipients!.id }]
  }
}

output scopeAccepted bool = approvedScope
output webAppName string = approvedScope ? web!.name : ''
output webAppPrincipalId string = approvedScope ? web!.identity.principalId : ''
output sqlServerName string = approvedScope ? sqlServer!.name : ''
output databaseName string = approvedScope ? database!.name : ''
output quotaAlertConfigured bool = enableQuotaAlert
output readiness string = approvedScope
  ? 'NOT VERIFIED: owner/DBA SQL contained-user grants, reviewed firewall egress, migrations/seeds, ZIP deployment, cache warm-up and cost/quotas remain required.'
  : 'REFUSED: this template creates no resources outside rg-opentrainingplus.'
