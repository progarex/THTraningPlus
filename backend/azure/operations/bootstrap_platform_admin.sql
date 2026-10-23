-- Run only as an approved operator with CONTROL DATABASE.
-- Supply GUID parameters via sp_set_session_context in the same SQL connection:
-- BootstrapUserId = the exact already-registered account's UserId.
-- OperatorAuditId = a separately recorded, opaque operator audit UUID.
-- This script contains no username, password, default administrator or login bypass.
SET XACT_ABORT ON;
IF HAS_PERMS_BY_NAME(DB_NAME(),N'DATABASE',N'CONTROL')<>1
    THROW 51400,'PRIVILEGED_OPERATOR_REQUIRED',1;
DECLARE @user uniqueidentifier=TRY_CONVERT(uniqueidentifier,SESSION_CONTEXT(N'BootstrapUserId'));
DECLARE @operator uniqueidentifier=TRY_CONVERT(uniqueidentifier,SESSION_CONTEXT(N'OperatorAuditId'));
IF @user IS NULL OR @operator IS NULL
    THROW 51401,'EXPLICIT_ACCOUNT_AND_OPERATOR_IDS_REQUIRED',1;
BEGIN TRANSACTION;
SELECT Id FROM app.AuthorizationLock WITH(UPDLOCK,HOLDLOCK) WHERE Id=1;
IF NOT EXISTS(SELECT 1 FROM app.Users u JOIN app.PasswordCredentials c ON c.UserId=u.Id
    WHERE u.Id=@user AND u.Status='ACTIVE' AND u.AuthenticationKind='PASSWORD')
BEGIN
    ROLLBACK;
    THROW 51402,'ACTIVE_REGISTERED_PASSWORD_ACCOUNT_REQUIRED',1;
END;
IF EXISTS(SELECT 1 FROM app.Users WHERE Id=@user AND IsPlatformAdmin=0)
BEGIN
    UPDATE app.Users SET IsPlatformAdmin=1,UpdatedAt=SYSUTCDATETIME() WHERE Id=@user;
    INSERT audit.Entries(Id,ActorAuditId,Action,EntityType,EntityId,ChangedFields)
        VALUES(NEWID(),@operator,'OPERATOR_BOOTSTRAP_ADMIN','users',CONVERT(varchar(36),@user),N'["isPlatformAdmin"]');
END;
COMMIT;
SELECT Id AS userId,IsPlatformAdmin FROM app.Users WHERE Id=@user;
