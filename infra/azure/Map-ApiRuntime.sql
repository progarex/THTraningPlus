SET XACT_ABORT ON;
BEGIN TRANSACTION;
IF DATABASE_PRINCIPAL_ID(N'func-opentraining-qyp4vgtbdj') IS NULL
    THROW 51000, 'Expected managed-identity database user is missing.', 1;
IF DATABASE_PRINCIPAL_ID(N'clubs_runtime') IS NULL
    THROW 51000, 'Apply the versioned runtime-role migration first.', 1;
IF NOT EXISTS (
    SELECT 1 FROM sys.database_role_members m
    JOIN sys.database_principals r ON r.principal_id = m.role_principal_id
    JOIN sys.database_principals u ON u.principal_id = m.member_principal_id
    WHERE r.name = N'clubs_runtime' AND u.name = N'func-opentraining-qyp4vgtbdj'
)
    ALTER ROLE clubs_runtime ADD MEMBER [func-opentraining-qyp4vgtbdj];
IF EXISTS (
    SELECT 1 FROM sys.database_role_members m
    JOIN sys.database_principals r ON r.principal_id = m.role_principal_id
    JOIN sys.database_principals u ON u.principal_id = m.member_principal_id
    WHERE r.name = N'ot_runtime' AND u.name = N'func-opentraining-qyp4vgtbdj'
)
    ALTER ROLE ot_runtime DROP MEMBER [func-opentraining-qyp4vgtbdj];
COMMIT;
EXECUTE AS USER = N'func-opentraining-qyp4vgtbdj';
SELECT
    HAS_PERMS_BY_NAME(N'app', N'SCHEMA', N'SELECT') AS CanReadApp,
    HAS_PERMS_BY_NAME(N'app', N'SCHEMA', N'INSERT') AS CanInsertApp,
    HAS_PERMS_BY_NAME(N'audit.Entries', N'OBJECT', N'INSERT') AS CanAppendAudit,
    HAS_PERMS_BY_NAME(N'audit.Entries', N'OBJECT', N'UPDATE') AS CanRewriteAudit,
    HAS_PERMS_BY_NAME(DB_NAME(), N'DATABASE', N'CREATE TABLE') AS CanCreateTable,
    HAS_PERMS_BY_NAME(DB_NAME(), N'DATABASE', N'ALTER ANY USER') AS CanAlterUsers;
IF HAS_PERMS_BY_NAME(N'app', N'SCHEMA', N'SELECT') <> 1
    OR HAS_PERMS_BY_NAME(N'audit.Entries', N'OBJECT', N'INSERT') <> 1
    OR HAS_PERMS_BY_NAME(N'audit.Entries', N'OBJECT', N'UPDATE') <> 0
    OR HAS_PERMS_BY_NAME(DB_NAME(), N'DATABASE', N'CREATE TABLE') <> 0
    OR HAS_PERMS_BY_NAME(DB_NAME(), N'DATABASE', N'ALTER ANY USER') <> 0
BEGIN
    REVERT;
    THROW 51000, 'Runtime permissions differ from the required least-privilege model.', 1;
END;
REVERT;
