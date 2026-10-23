-- Approved operator only, in the same SQL connection used to set:
-- BootstrapUserId = exact registered synthetic account UserId.
-- OperatorAuditId = separately recorded opaque operator audit UUID.
-- Does not delete clubs/relationships or enforce the API's last-admin guard.
SET XACT_ABORT ON;
IF ISNULL(HAS_PERMS_BY_NAME(DB_NAME(),N'DATABASE',N'CONTROL'),0)<>1
    THROW 51500,'PRIVILEGED_OPERATOR_REQUIRED',1;
DECLARE @user uniqueidentifier=TRY_CONVERT(uniqueidentifier,SESSION_CONTEXT(N'BootstrapUserId'));
DECLARE @operator uniqueidentifier=TRY_CONVERT(uniqueidentifier,SESSION_CONTEXT(N'OperatorAuditId'));
IF @user IS NULL OR @operator IS NULL
    THROW 51501,'EXPLICIT_ACCOUNT_AND_OPERATOR_IDS_REQUIRED',1;
BEGIN TRY
    BEGIN TRANSACTION;
    DECLARE @lock int;
    SELECT @lock=Id FROM app.AuthorizationLock WITH(UPDLOCK,HOLDLOCK) WHERE Id=1;
    IF @lock IS NULL
        THROW 51502,'AUTHORIZATION_LOCK_MISSING',1;
    IF NOT EXISTS(
        SELECT 1 FROM app.Users u JOIN app.PasswordCredentials c ON c.UserId=u.Id
        WHERE u.Id=@user AND u.AuthenticationKind='PASSWORD' AND u.Status IN('ACTIVE','DISABLED')
          AND u.DisplayName COLLATE Latin1_General_100_BIN2=N'Development integration account'
          AND c.UsernameNormalized COLLATE Latin1_General_100_BIN2 LIKE 'integration-%')
        THROW 51503,'EXACT_SYNTHETIC_INTEGRATION_ACCOUNT_REQUIRED',1;
    DECLARE @changed int=0,@revoked int=0;
    UPDATE app.Users SET Status='DISABLED',IsPlatformAdmin=0,UpdatedAt=SYSUTCDATETIME()
        WHERE Id=@user AND (Status<>'DISABLED' OR IsPlatformAdmin<>0);
    SET @changed=@@ROWCOUNT;
    UPDATE app.PasswordSessions SET RevokedAt=SYSUTCDATETIME()
        WHERE UserId=@user AND RevokedAt IS NULL;
    SET @revoked=@@ROWCOUNT;
    IF @changed>0 OR @revoked>0
        INSERT audit.Entries(Id,ActorAuditId,Action,EntityType,EntityId,ChangedFields)
            VALUES(NEWID(),@operator,'OPERATOR_CLEANUP_INTEGRATION_ACCOUNT','users',CONVERT(varchar(36),@user),
                N'["status","isPlatformAdmin","sessions.revokedAt"]');
    IF EXISTS(SELECT 1 FROM app.Users WHERE Id=@user AND (Status<>'DISABLED' OR IsPlatformAdmin<>0))
        OR EXISTS(SELECT 1 FROM app.PasswordSessions WHERE UserId=@user AND RevokedAt IS NULL)
        THROW 51504,'INTEGRATION_CLEANUP_VERIFICATION_FAILED',1;
    COMMIT;
    SELECT @user AS userId,@changed AS changedAccounts,@revoked AS revokedSessions,
        (SELECT COUNT_BIG(*) FROM app.PasswordSessions WHERE UserId=@user AND RevokedAt IS NULL) AS unrevokedSessions;
END TRY
BEGIN CATCH
    IF @@TRANCOUNT>0 ROLLBACK;
    THROW;
END CATCH;
