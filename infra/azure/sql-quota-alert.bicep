targetScope = 'resourceGroup'

param databaseResourceId string
param databaseLocation string = 'northeurope'

resource owners 'Microsoft.Insights/actionGroups@2023-01-01' = {
  name: 'ag-opentraining-owners'
  location: 'global'
  properties: {
    groupShortName: 'OTPlus'
    enabled: true
    armRoleReceivers: [
      {
        name: 'ResourceOwners'
        roleId: '8e3af657-a8ff-443c-a75c-2fe8c4bcb635'
        useCommonAlertSchema: true
      }
    ]
  }
}
resource quota 'Microsoft.Insights/metricAlerts@2018-03-01' = {
  name: 'opentraining-sql-free-70-percent-used'
  location: 'global'
  properties: {
    description: 'At least 70% of the monthly SQL free vCore-seconds consumed. Free-limit hard stop remains enabled.'
    severity: 2
    enabled: true
    scopes: [databaseResourceId]
    targetResourceType: 'Microsoft.Sql/servers/databases'
    targetResourceRegion: databaseLocation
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
    actions: [{ actionGroupId: owners.id }]
  }
}
