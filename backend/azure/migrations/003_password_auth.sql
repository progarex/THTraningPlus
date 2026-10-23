SET XACT_ABORT ON;
BEGIN TRY
BEGIN TRANSACTION;
IF NOT EXISTS(SELECT 1 FROM app.SchemaVersions WHERE Version=2)
    THROW 51300,'Apply migrations 001 and 002 first',1;
IF NOT EXISTS(SELECT 1 FROM app.SchemaVersions WHERE Version=3)
BEGIN
    ALTER TABLE app.Users DROP CONSTRAINT UQ_Users_Identity;
    ALTER TABLE app.Users ALTER COLUMN Issuer varchar(256) COLLATE Latin1_General_100_BIN2 NULL;
    ALTER TABLE app.Users ALTER COLUMN TenantId uniqueidentifier NULL;
    ALTER TABLE app.Users ALTER COLUMN EntraObjectId uniqueidentifier NULL;
    ALTER TABLE app.Users ADD AuthenticationKind varchar(20) NOT NULL
        CONSTRAINT DF_Users_AuthenticationKind DEFAULT 'EXTERNAL_ID';
    CREATE UNIQUE INDEX UX_Users_ExternalIdentity ON app.Users(Issuer,EntraObjectId)
        WHERE Issuer IS NOT NULL AND EntraObjectId IS NOT NULL;
    -- Compile against the altered table only after ADD has executed.
    EXEC sys.sp_executesql N'
        ALTER TABLE app.Users ADD CONSTRAINT CK_Users_AuthenticationKind CHECK(
            (AuthenticationKind=''PASSWORD'' AND Issuer IS NULL AND TenantId IS NULL AND EntraObjectId IS NULL)
            OR (AuthenticationKind=''EXTERNAL_ID'' AND Issuer IS NOT NULL AND TenantId IS NOT NULL AND EntraObjectId IS NOT NULL));';
    CREATE TABLE app.PasswordCredentials(
        UserId uniqueidentifier NOT NULL PRIMARY KEY REFERENCES app.Users(Id),
        UsernameNormalized varchar(32) COLLATE Latin1_General_100_BIN2 NOT NULL UNIQUE,
        PasswordHash nvarchar(512) NOT NULL,
        UpdatedAt datetime2(7) NOT NULL DEFAULT SYSUTCDATETIME(),
        Version rowversion NOT NULL,
        CONSTRAINT CK_PasswordCredentials_Username CHECK(LEN(UsernameNormalized) BETWEEN 3 AND 32
            AND LEFT(UsernameNormalized,1) LIKE '[a-z0-9]'
            AND UsernameNormalized NOT LIKE '%[^a-z0-9._-]%')
    );
    CREATE TABLE app.PasswordSessions(
        TokenHash binary(32) NOT NULL PRIMARY KEY,
        UserId uniqueidentifier NOT NULL REFERENCES app.Users(Id),
        CreatedAt datetime2(7) NOT NULL DEFAULT SYSUTCDATETIME(),
        ExpiresAt datetime2(7) NOT NULL,
        RevokedAt datetime2(7) NULL,
        CONSTRAINT CK_PasswordSessions_Expiry CHECK(ExpiresAt>CreatedAt AND ExpiresAt<=DATEADD(hour,1,CreatedAt))
    );
    CREATE INDEX IX_PasswordSessions_User ON app.PasswordSessions(UserId,ExpiresAt) INCLUDE(RevokedAt);
    CREATE TABLE app.PasswordLoginAttempts(
        UsernameDigest binary(32) NOT NULL PRIMARY KEY,
        FailedCount int NOT NULL CHECK(FailedCount BETWEEN 0 AND 5),
        WindowStartedAt datetime2(7) NOT NULL,
        LockedUntil datetime2(7) NULL,
        UpdatedAt datetime2(7) NOT NULL DEFAULT SYSUTCDATETIME()
    );
    CREATE TABLE app.AuthRateLimitEvents(
        Id uniqueidentifier NOT NULL PRIMARY KEY,
        BucketDigest binary(32) NOT NULL,
        Operation varchar(30) NOT NULL,
        OccurredAt datetime2(7) NOT NULL DEFAULT SYSUTCDATETIME(),
        ExpiresAt datetime2(7) NOT NULL
    );
    CREATE INDEX IX_AuthRateLimits_Bucket ON app.AuthRateLimitEvents(BucketDigest,Operation,OccurredAt);
    INSERT app.SchemaVersions(Version) VALUES(3);
END;
COMMIT;
END TRY
BEGIN CATCH
    IF @@TRANCOUNT>0 ROLLBACK;
    THROW;
END CATCH;
