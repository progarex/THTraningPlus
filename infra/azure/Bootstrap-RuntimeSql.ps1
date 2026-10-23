param(
    [Parameter(Mandatory = $true)][string]$SubscriptionId,
    [Parameter(Mandatory = $true)][string]$ServerName,
    [Parameter(Mandatory = $true)][string]$RuntimeName,
    [Parameter(Mandatory = $true)][guid]$RuntimePrincipalId,
    [string]$ResourceGroup = 'rg-opentrainingplus-dev',
    [string]$Database = 'opentraining',
    [string]$AzureCli = 'az'
)

$ErrorActionPreference = 'Stop'
if ($RuntimeName -notmatch '^[a-zA-Z0-9-]{1,128}$') { throw 'Invalid runtime SQL principal name.' }
if ($ServerName -notmatch '^sql-opentraining-[a-z0-9]+$') { throw 'Server is not an OpenTraining+ deployment server.' }

function Invoke-Azure {
    param([string[]]$Arguments)
    $result = & $AzureCli @Arguments
    if ($LASTEXITCODE -ne 0) { throw "Azure CLI failed: $($Arguments[0]) $($Arguments[1])" }
    return $result
}

Add-Type -AssemblyName System.Data
$token = Invoke-Azure -Arguments @(
    'account', 'get-access-token', '--subscription', $SubscriptionId,
    '--resource', 'https://database.windows.net/', '--query', 'accessToken', '--output', 'tsv'
)
if ([string]::IsNullOrWhiteSpace($token)) { throw 'No SQL access token was acquired.' }
$ip = (Invoke-RestMethod -Uri 'https://api.ipify.org?format=json').ip
$address = [System.Net.IPAddress]::Parse($ip)
if ($address.AddressFamily -ne [System.Net.Sockets.AddressFamily]::InterNetwork) { throw 'Bootstrap needs a public IPv4 address.' }
$ruleName = 'TemporaryOperatorBootstrap-' + [guid]::NewGuid().ToString('N').Substring(0, 8)
$firewall = @('--subscription', $SubscriptionId, '--resource-group', $ResourceGroup, '--server', $ServerName, '--name', $ruleName)
$firewallCreated = $false
$connection = New-Object System.Data.SqlClient.SqlConnection
try {
    Invoke-Azure -Arguments (@('sql', 'server', 'firewall-rule', 'create') + $firewall + @('--start-ip-address', $ip, '--end-ip-address', $ip, '--output', 'none'))
    $firewallCreated = $true
    $connection.ConnectionString = "Server=tcp:$ServerName.database.windows.net,1433;Initial Catalog=$Database;Encrypt=True;TrustServerCertificate=False;Pooling=False;Connect Timeout=30;"
    $connection.AccessToken = $token.Trim()
    $connection.Open()
    $sid = '0x' + (($RuntimePrincipalId.ToByteArray() | ForEach-Object { $_.ToString('x2') }) -join '')
    $command = $connection.CreateCommand()
    $command.CommandTimeout = 60
    $command.CommandText = @"
SET XACT_ABORT ON;
BEGIN TRANSACTION;
IF SCHEMA_ID(N'app') IS NULL EXEC(N'CREATE SCHEMA app AUTHORIZATION dbo');
IF SCHEMA_ID(N'audit') IS NULL EXEC(N'CREATE SCHEMA audit AUTHORIZATION dbo');
IF DATABASE_PRINCIPAL_ID(N'ot_runtime') IS NULL CREATE ROLE ot_runtime AUTHORIZATION dbo;
IF DATABASE_PRINCIPAL_ID(N'$RuntimeName') IS NULL CREATE USER [$RuntimeName] WITH SID = $sid, TYPE = E;
IF NOT EXISTS (SELECT 1 FROM sys.database_principals WHERE name = N'$RuntimeName' AND sid = $sid AND type = 'E')
    THROW 51000, 'Runtime principal identity does not match the approved managed identity.', 1;
GRANT SELECT, INSERT, UPDATE, DELETE ON SCHEMA::app TO ot_runtime;
GRANT SELECT, INSERT ON SCHEMA::audit TO ot_runtime;
ALTER ROLE ot_runtime ADD MEMBER [$RuntimeName];
COMMIT;
SELECT CONVERT(uniqueidentifier, sid) FROM sys.database_principals WHERE name = N'$RuntimeName';
"@
    $actual = $command.ExecuteScalar()
    if ([guid]$actual -ne $RuntimePrincipalId) { throw 'Contained SQL identity verification failed.' }
    $command.CommandText = @"
EXECUTE AS USER = N'$RuntimeName';
DECLARE @valid bit = CASE WHEN
    HAS_PERMS_BY_NAME(N'app', N'SCHEMA', N'SELECT') = 1 AND
    HAS_PERMS_BY_NAME(N'app', N'SCHEMA', N'INSERT') = 1 AND
    HAS_PERMS_BY_NAME(N'app', N'SCHEMA', N'UPDATE') = 1 AND
    HAS_PERMS_BY_NAME(N'app', N'SCHEMA', N'DELETE') = 1 AND
    HAS_PERMS_BY_NAME(N'audit', N'SCHEMA', N'SELECT') = 1 AND
    HAS_PERMS_BY_NAME(N'audit', N'SCHEMA', N'INSERT') = 1 AND
    HAS_PERMS_BY_NAME(N'audit', N'SCHEMA', N'UPDATE') = 0 AND
    HAS_PERMS_BY_NAME(N'audit', N'SCHEMA', N'DELETE') = 0 AND
    HAS_PERMS_BY_NAME(DB_NAME(), N'DATABASE', N'CREATE TABLE') = 0 AND
    HAS_PERMS_BY_NAME(DB_NAME(), N'DATABASE', N'ALTER ANY USER') = 0
    THEN 1 ELSE 0 END;
REVERT;
SELECT @valid;
"@
    if (-not [bool]$command.ExecuteScalar()) { throw 'Runtime SQL least-privilege checks failed.' }
    Write-Output 'PASS: runtime MI mapped to SQL; scoped application DML and append-only audit permissions granted.'
} finally {
    $connection.Dispose()
    $token = $null
    if ($firewallCreated) {
        Invoke-Azure -Arguments (@('sql', 'server', 'firewall-rule', 'delete') + $firewall + @('--output', 'none'))
    }
}
