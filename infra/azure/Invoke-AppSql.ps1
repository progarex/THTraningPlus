param(
    [Parameter(Mandatory = $true)][string]$SubscriptionId,
    [Parameter(Mandatory = $true)][string[]]$ScriptFiles,
    [string]$ResourceGroup = 'rg-opentrainingplus-dev',
    [string]$DeploymentName = 'opentraining-foundation-v2',
    [string]$AzureCli = 'az',
    [guid]$BootstrapUserId = [guid]::Empty,
    [guid]$OperatorAuditId = [guid]::Empty
)

$ErrorActionPreference = 'Stop'
function Invoke-Azure {
    param([string[]]$Arguments)
    $output = & $AzureCli @Arguments
    if ($LASTEXITCODE -ne 0) { throw "Azure CLI failed: $($Arguments[0]) $($Arguments[1])" }
    return $output
}
$group = Invoke-Azure -Arguments @('group', 'show', '--subscription', $SubscriptionId, '--name', $ResourceGroup, '--output', 'json') | ConvertFrom-Json
if ($group.tags.app -ne 'OpenTrainingPlus') { throw 'This resource group is not owned by OpenTrainingPlus.' }
$outputs = Invoke-Azure -Arguments @('deployment', 'group', 'show', '--subscription', $SubscriptionId, '--resource-group', $ResourceGroup, '--name', $DeploymentName, '--query', 'properties.outputs', '--output', 'json') | ConvertFrom-Json
$server = $outputs.sqlServerName.value
$database = $outputs.databaseName.value
if ($server -notmatch '^sql-opentraining-[a-z0-9]+$' -or $database -ne 'opentraining') { throw 'Unexpected deployment SQL target.' }
$resolved = @($ScriptFiles | ForEach-Object { (Resolve-Path -LiteralPath $_).Path })
foreach ($file in $resolved) {
    if ([System.IO.Path]::GetExtension($file) -ne '.sql') { throw 'Only explicitly selected SQL scripts can run.' }
}
Add-Type -AssemblyName System.Data
$token = Invoke-Azure -Arguments @('account', 'get-access-token', '--subscription', $SubscriptionId, '--resource', 'https://database.windows.net/', '--query', 'accessToken', '--output', 'tsv')
if ([string]::IsNullOrWhiteSpace($token)) { throw 'No operator SQL token was acquired.' }
$ip = (Invoke-RestMethod -Uri 'https://api.ipify.org?format=json').ip
if ([System.Net.IPAddress]::Parse($ip).AddressFamily -ne [System.Net.Sockets.AddressFamily]::InterNetwork) { throw 'A public IPv4 address is required.' }
$rule = 'TemporaryAppMigration-' + [guid]::NewGuid().ToString('N').Substring(0, 8)
$firewall = @('--subscription', $SubscriptionId, '--resource-group', $ResourceGroup, '--server', $server, '--name', $rule)
$created = $false
$connection = New-Object System.Data.SqlClient.SqlConnection
try {
    Invoke-Azure -Arguments (@('sql', 'server', 'firewall-rule', 'create') + $firewall + @('--start-ip-address', $ip, '--end-ip-address', $ip, '--output', 'none'))
    $created = $true
    $connection.ConnectionString = "Server=tcp:$server.database.windows.net,1433;Initial Catalog=$database;Encrypt=True;TrustServerCertificate=False;Pooling=False;Connect Timeout=60;"
    $connection.AccessToken = $token.Trim()
    for ($attempt = 1; $attempt -le 4; $attempt++) {
        try {
            $connection.Open()
            break
        } catch [System.Data.SqlClient.SqlException] {
            if ($attempt -eq 4 -or $_.Exception.Number -notin @(40613, 40197, 40501)) { throw }
            Write-Output "SQL dependency is waking or transiently unavailable; retry $attempt of 3."
            Start-Sleep -Seconds ($attempt * 3)
        }
        if ($BootstrapUserId -ne [guid]::Empty) {
            if ($OperatorAuditId -eq [guid]::Empty) { throw 'Bootstrap requires an explicit operator audit identifier.' }
            $context = $connection.CreateCommand()
            try {
                $context.CommandText = "EXEC sys.sp_set_session_context @key=N'BootstrapUserId', @value=@UserId; EXEC sys.sp_set_session_context @key=N'OperatorAuditId', @value=@OperatorId;"
                $context.Parameters.Add('@UserId', [System.Data.SqlDbType]::UniqueIdentifier).Value = $BootstrapUserId
                $context.Parameters.Add('@OperatorId', [System.Data.SqlDbType]::UniqueIdentifier).Value = $OperatorAuditId
                $context.ExecuteNonQuery() | Out-Null
            } finally { $context.Dispose() }
        }
    }
    foreach ($file in $resolved) {
        $script = [System.IO.File]::ReadAllText($file)
        $batches = [regex]::Split($script, '(?im)^\s*GO\s*(?:--[^\r\n]*)?\r?$')
        foreach ($batch in $batches) {
            if ([string]::IsNullOrWhiteSpace($batch)) { continue }
            $command = $connection.CreateCommand()
            try {
                $command.CommandText = $batch
                $command.CommandTimeout = 120
                $reader = $command.ExecuteReader()
                try {
                    do {
                        while ($reader.Read()) {
                            $row = [ordered]@{}
                            for ($index = 0; $index -lt $reader.FieldCount; $index++) {
                                $value = $reader.GetValue($index)
                                $row[$reader.GetName($index)] = if ($value -is [System.DBNull]) { $null } else { $value }
                            }
                            [pscustomobject]$row | ConvertTo-Json -Compress -Depth 5
                        }
                    } while ($reader.NextResult())
                } finally { $reader.Dispose() }
            } finally { $command.Dispose() }
        }
        Write-Output "PASS: applied selected SQL script $([System.IO.Path]::GetFileName($file))"
    }
} finally {
    $connection.Dispose()
    $token = $null
    if ($created) { Invoke-Azure -Arguments (@('sql', 'server', 'firewall-rule', 'delete') + $firewall + @('--output', 'none')) }
}
