targetScope = 'resourceGroup'

@description('Keep SQL in its approved free-offer region.')
param location string = resourceGroup().location
@description('May differ from hosting when the subscription restricts SQL provisioning.')
param sqlLocation string = location
param sqlAdministratorObjectId string
param sqlAdministratorName string

@allowed([512, 2048, 4096])
param functionMemoryMB int = 2048

var suffix = take(uniqueString(resourceGroup().id), 10)
var tags = {
  app: 'OpenTrainingPlus'
  environment: 'dev'
  managedBy: 'bicep'
}
var hostName = 'stothost${suffix}'
var logoName = 'stotlogo${suffix}'
var functionName = 'func-opentraining-${suffix}'
var sqlSuffix = take(uniqueString(resourceGroup().id, sqlLocation), 10)
var blobOwner = subscriptionResourceId('Microsoft.Authorization/roleDefinitions', 'b7e6dc6d-f1e8-4753-8033-0f276bb0955b')
var blobContributor = subscriptionResourceId('Microsoft.Authorization/roleDefinitions', 'ba92f5b4-2d11-453d-a403-e96b0029c9fe')

resource hostStorage 'Microsoft.Storage/storageAccounts@2023-05-01' = {
  name: hostName
  location: location
  tags: tags
  kind: 'StorageV2'
  sku: { name: 'Standard_LRS' }
  properties: {
    accessTier: 'Hot'
    allowBlobPublicAccess: false
    allowSharedKeyAccess: false
    minimumTlsVersion: 'TLS1_2'
    supportsHttpsTrafficOnly: true
  }
}
resource hostBlobs 'Microsoft.Storage/storageAccounts/blobServices@2023-05-01' = {
  parent: hostStorage
  name: 'default'
}
resource packages 'Microsoft.Storage/storageAccounts/blobServices/containers@2023-05-01' = {
  parent: hostBlobs
  name: 'deployments'
  properties: { publicAccess: 'None' }
}
resource logos 'Microsoft.Storage/storageAccounts@2023-05-01' = {
  name: logoName
  location: location
  tags: tags
  kind: 'StorageV2'
  sku: { name: 'Standard_LRS' }
  properties: {
    accessTier: 'Hot'
    allowBlobPublicAccess: false
    allowSharedKeyAccess: false
    minimumTlsVersion: 'TLS1_2'
    supportsHttpsTrafficOnly: true
  }
}
resource logoBlobs 'Microsoft.Storage/storageAccounts/blobServices@2023-05-01' = {
  parent: logos
  name: 'default'
}
resource logoContainer 'Microsoft.Storage/storageAccounts/blobServices/containers@2023-05-01' = {
  parent: logoBlobs
  name: 'logos'
  properties: { publicAccess: 'None' }
}
resource workspace 'Microsoft.OperationalInsights/workspaces@2023-09-01' = {
  name: 'log-opentraining-${suffix}'
  location: location
  tags: tags
  properties: {
    sku: { name: 'PerGB2018' }
    retentionInDays: 30
    workspaceCapping: { dailyQuotaGb: json('0.1') }
    features: { disableLocalAuth: true }
  }
}
resource insights 'Microsoft.Insights/components@2020-02-02' = {
  name: 'appi-opentraining-${suffix}'
  location: location
  tags: tags
  kind: 'web'
  properties: {
    Application_Type: 'web'
    WorkspaceResourceId: workspace.id
    DisableLocalAuth: true
    SamplingPercentage: 20
  }
}
resource plan 'Microsoft.Web/serverfarms@2024-04-01' = {
  name: 'plan-opentraining-${suffix}'
  location: location
  tags: tags
  sku: { name: 'FC1', tier: 'FlexConsumption' }
  properties: { reserved: true }
}
resource api 'Microsoft.Web/sites@2024-04-01' = {
  name: functionName
  location: location
  tags: tags
  kind: 'functionapp,linux'
  identity: { type: 'SystemAssigned' }
  properties: {
    serverFarmId: plan.id
    httpsOnly: true
    publicNetworkAccess: 'Enabled'
    functionAppConfig: {
      runtime: { name: 'dotnet-isolated', version: '10.0' }
      deployment: {
        storage: {
          type: 'blobContainer'
          value: '${hostStorage.properties.primaryEndpoints.blob}${packages.name}'
          authentication: { type: 'SystemAssignedIdentity' }
        }
      }
      scaleAndConcurrency: {
        instanceMemoryMB: functionMemoryMB
        maximumInstanceCount: 40
        alwaysReady: []
        triggers: { http: { perInstanceConcurrency: 16 } }
      }
    }
    siteConfig: {
      alwaysOn: false
      minTlsVersion: '1.2'
      scmMinTlsVersion: '1.2'
      ftpsState: 'Disabled'
      cors: { allowedOrigins: ['https://${admin.properties.defaultHostname}'], supportCredentials: false }
      appSettings: [
        { name: 'AzureWebJobsStorage__credential', value: 'managedidentity' }
        { name: 'AzureWebJobsStorage__blobServiceUri', value: hostStorage.properties.primaryEndpoints.blob }
        { name: 'AzureWebJobsStorage__queueServiceUri', value: hostStorage.properties.primaryEndpoints.queue }
        { name: 'AzureWebJobsStorage__tableServiceUri', value: hostStorage.properties.primaryEndpoints.table }
        { name: 'APPLICATIONINSIGHTS_CONNECTION_STRING', value: insights.properties.ConnectionString }
        { name: 'APPLICATIONINSIGHTS_AUTHENTICATION_STRING', value: 'Authorization=AAD' }
        { name: 'CLUBS_API_ENABLED', value: 'false' }
        { name: 'Sql__ConnectionString', value: 'Server=tcp:${sql.properties.fullyQualifiedDomainName},1433;Initial Catalog=${database.name};Authentication=Active Directory Managed Identity;Encrypt=True;TrustServerCertificate=False;Pooling=False;Connect Timeout=15;' }
        { name: 'Logos__AccountUri', value: logos.properties.primaryEndpoints.blob }
        { name: 'Logos__Container', value: logoContainer.name }
      ]
    }
  }
}
resource hostBlobRole 'Microsoft.Authorization/roleAssignments@2022-04-01' = {
  name: guid(hostStorage.id, api.id, blobOwner)
  scope: hostStorage
  properties: { principalId: api.identity.principalId, principalType: 'ServicePrincipal', roleDefinitionId: blobOwner }
}
resource hostQueueRole 'Microsoft.Authorization/roleAssignments@2022-04-01' = {
  name: guid(hostStorage.id, api.id, 'queue')
  scope: hostStorage
  properties: {
    principalId: api.identity.principalId
    principalType: 'ServicePrincipal'
    roleDefinitionId: subscriptionResourceId('Microsoft.Authorization/roleDefinitions', '974c5e8b-45b9-4653-ba55-5f855dd0fb88')
  }
}
resource hostTableRole 'Microsoft.Authorization/roleAssignments@2022-04-01' = {
  name: guid(hostStorage.id, api.id, 'table')
  scope: hostStorage
  properties: {
    principalId: api.identity.principalId
    principalType: 'ServicePrincipal'
    roleDefinitionId: subscriptionResourceId('Microsoft.Authorization/roleDefinitions', '0a9a7e1f-b9d0-4cc4-a60d-0319b160aaa3')
  }
}
resource logoDataRole 'Microsoft.Authorization/roleAssignments@2022-04-01' = {
  name: guid(logoContainer.id, api.id, blobContributor)
  scope: logoContainer
  properties: { principalId: api.identity.principalId, principalType: 'ServicePrincipal', roleDefinitionId: blobContributor }
}
resource logoDelegationRole 'Microsoft.Authorization/roleAssignments@2022-04-01' = {
  name: guid(logos.id, api.id, 'delegator')
  scope: logos
  properties: {
    principalId: api.identity.principalId
    principalType: 'ServicePrincipal'
    roleDefinitionId: subscriptionResourceId('Microsoft.Authorization/roleDefinitions', 'db58b8e5-c6ad-4a2a-8342-4190687cbf4a')
  }
}
resource monitoringRole 'Microsoft.Authorization/roleAssignments@2022-04-01' = {
  name: guid(insights.id, api.id, 'metrics')
  scope: insights
  properties: {
    principalId: api.identity.principalId
    principalType: 'ServicePrincipal'
    roleDefinitionId: subscriptionResourceId('Microsoft.Authorization/roleDefinitions', '3913510d-42f4-4e42-8a64-420c390055eb')
  }
}
resource sql 'Microsoft.Sql/servers@2023-08-01' = {
  name: 'sql-opentraining-${sqlSuffix}'
  location: sqlLocation
  tags: tags
  properties: {
    version: '12.0'
    minimalTlsVersion: '1.2'
    publicNetworkAccess: 'Enabled'
    administrators: {
      administratorType: 'ActiveDirectory'
      principalType: 'User'
      login: sqlAdministratorName
      sid: sqlAdministratorObjectId
      tenantId: subscription().tenantId
      azureADOnlyAuthentication: true
    }
  }
}
resource azureSqlFirewall 'Microsoft.Sql/servers/firewallRules@2023-08-01' = {
  parent: sql
  name: 'AllowAzureServices'
  properties: { startIpAddress: '0.0.0.0', endIpAddress: '0.0.0.0' }
}
resource database 'Microsoft.Sql/servers/databases@2023-08-01' = {
  parent: sql
  name: 'opentraining'
  location: sqlLocation
  tags: tags
  sku: { name: 'GP_S_Gen5', tier: 'GeneralPurpose', family: 'Gen5', capacity: 2 }
  properties: {
    minCapacity: json('0.5')
    autoPauseDelay: 60
    maxSizeBytes: 34359738368
    requestedBackupStorageRedundancy: 'Local'
    useFreeLimit: true
    freeLimitExhaustionBehavior: 'AutoPause'
    zoneRedundant: false
  }
}
resource backupRetention 'Microsoft.Sql/servers/databases/backupShortTermRetentionPolicies@2023-08-01' = {
  parent: database
  name: 'default'
  properties: { retentionDays: 7 }
}
resource admin 'Microsoft.Web/staticSites@2024-04-01' = {
  name: 'swa-opentraining-${suffix}'
  location: location
  tags: tags
  sku: { name: 'Free', tier: 'Free' }
  properties: {
    stagingEnvironmentPolicy: 'Disabled'
    allowConfigFileUpdates: true
    publicNetworkAccess: 'Enabled'
  }
}

output apiName string = api.name
output apiUrl string = 'https://${api.properties.defaultHostName}'
output runtimePrincipalId string = api.identity.principalId
output sqlServerName string = sql.name
output databaseId string = database.id
output databaseName string = database.name
output adminName string = admin.name
output adminUrl string = 'https://${admin.properties.defaultHostname}'
output workspaceName string = workspace.name
output logoStorageName string = logos.name
