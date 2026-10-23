-- Read-only operator verification. Returns aggregate counts only, never hashes,
-- passwords, session tokens, usernames, display names or external identities.
SET NOCOUNT ON;
IF ISNULL(HAS_PERMS_BY_NAME(DB_NAME(),N'DATABASE',N'CONTROL'),0)<>1
    THROW 51510,'PRIVILEGED_OPERATOR_REQUIRED',1;
IF NOT EXISTS(SELECT 1 FROM app.SchemaVersions WHERE Version=3)
    THROW 51511,'PASSWORD_SCHEMA_VERSION_MISSING',1;
BEGIN TRY
    DECLARE @xml xml=N'';
    ;WITH Decoded AS(
        SELECT @xml.value('xs:base64Binary(sql:column("c.PasswordHash"))','varbinary(max)') AS HashBytes
        FROM app.PasswordCredentials c
    ), Validated AS(
        SELECT CASE WHEN SUBSTRING(HashBytes,1,1)=0x01
            AND SUBSTRING(HashBytes,2,4)=0x00000002
            AND CONVERT(int,SUBSTRING(HashBytes,6,4))>=210000
            AND CONVERT(int,SUBSTRING(HashBytes,10,4)) BETWEEN 16 AND 128
            AND CONVERT(bigint,DATALENGTH(HashBytes))-13>=CONVERT(bigint,CONVERT(int,SUBSTRING(HashBytes,10,4)))+32
            THEN CONVERT(bigint,1) ELSE CONVERT(bigint,0) END AS ValidHash
        FROM Decoded
    )
    SELECT COUNT_BIG(*) AS credentialRows,
        COALESCE(SUM(ValidHash),0) AS validPbkdf2Sha512Rows,
        COUNT_BIG(*)-COALESCE(SUM(ValidHash),0) AS invalidPasswordHashRows
    FROM Validated;
    SELECT COUNT_BIG(*) AS sessionRows,
        COALESCE(SUM(CASE WHEN DATALENGTH(TokenHash)<>32 OR ExpiresAt<=CreatedAt OR ExpiresAt>DATEADD(hour,1,CreatedAt)
            THEN CONVERT(bigint,1) ELSE CONVERT(bigint,0) END),0) AS invalidSessionRows
    FROM app.PasswordSessions;
    SELECT COUNT_BIG(*) AS passwordUserRows,
        COALESCE(SUM(CASE WHEN Issuer IS NOT NULL OR TenantId IS NOT NULL OR EntraObjectId IS NOT NULL
            THEN CONVERT(bigint,1) ELSE CONVERT(bigint,0) END),0) AS passwordUsersWithExternalIdentity
    FROM app.Users WHERE AuthenticationKind='PASSWORD';
    SELECT COUNT_BIG(*) AS verifiedHashColumnDefinitions
    FROM sys.columns c JOIN sys.types t ON t.user_type_id=c.user_type_id
    WHERE (c.object_id=OBJECT_ID(N'app.PasswordCredentials') AND c.name=N'PasswordHash' AND t.name=N'nvarchar' AND c.max_length=1024)
       OR (c.object_id=OBJECT_ID(N'app.PasswordSessions') AND c.name=N'TokenHash' AND t.name=N'binary' AND c.max_length=32);
    SELECT COUNT_BIG(*) AS forbiddenPlaintextCredentialColumns
    FROM sys.columns WHERE object_id IN(OBJECT_ID(N'app.PasswordCredentials'),OBJECT_ID(N'app.PasswordSessions'))
        AND LOWER(name) IN(N'password',N'plaintextpassword',N'token',N'rawtoken',N'accesstoken');
END TRY
BEGIN CATCH
    THROW 51512,'PASSWORD_STORAGE_STRUCTURE_VERIFICATION_FAILED',1;
END CATCH;
