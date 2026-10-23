-- Run separately as the migration/operator identity after 001 and 002.
-- This script rolls back every fixture, including when an assertion fails.
SET XACT_ABORT OFF;
SET NOCOUNT ON;
BEGIN TRANSACTION;
BEGIN TRY
    IF NOT EXISTS(SELECT 1 FROM app.SchemaVersions WHERE Version=2)
        THROW 51100,'SCHEMA_VERSION_MISSING',1;
    IF NOT EXISTS(SELECT 1 FROM app.AuthorizationLock WHERE Id=1)
        THROW 51101,'AUTHORIZATION_LOCK_MISSING',1;
    IF NOT EXISTS(SELECT 1 FROM sys.indexes WHERE object_id=OBJECT_ID('app.Memberships')
        AND name='UX_Memberships_ActiveUsername' AND is_unique=1 AND has_filter=1)
        THROW 51102,'ACTIVE_USERNAME_INDEX_MISSING',1;
    IF NOT EXISTS(SELECT 1 FROM sys.indexes WHERE object_id=OBJECT_ID('app.Memberships')
        AND name='UX_Memberships_ActiveUser' AND is_unique=1 AND has_filter=1)
        THROW 51103,'ACTIVE_USER_INDEX_MISSING',1;
    DECLARE @club uniqueidentifier=NEWID(), @user uniqueidentifier=NEWID(), @other uniqueidentifier=NEWID(),
        @tenant uniqueidentifier=NEWID(), @oid uniqueidentifier=NEWID(), @membership uniqueidentifier=NEWID(),
        @wod uniqueidentifier=NEWID(), @key uniqueidentifier=NEWID(), @issuer varchar(256)='https://sql-fixture.invalid/v2.0';
    INSERT app.Clubs(Id,Slug,Name,Kind,City,Country,IanaTimeZone,Listed)
        VALUES(@club,'sql-check-'+CONVERT(varchar(36),@club),N'SQL verification','BOX',N'Madrid','ES','Europe/Madrid',1);
    INSERT app.Users(Id,Issuer,TenantId,EntraObjectId,DisplayName)
        VALUES(@user,@issuer,@tenant,@oid,N'SQL fixture'),
              (@other,@issuer,@tenant,NEWID(),N'SQL fixture');
    INSERT app.Memberships(Id,ClubId,UserId,UsernameDisplay,UsernameNormalized)
        VALUES(@membership,@club,@user,N'athlete','athlete');
    DECLARE @blocked bit=0;
    BEGIN TRY
        INSERT app.Memberships(Id,ClubId,UserId,UsernameDisplay,UsernameNormalized)
            VALUES(NEWID(),@club,@other,N'athlete','athlete');
    END TRY BEGIN CATCH
        IF ERROR_NUMBER() NOT IN(2601,2627) THROW;
        SET @blocked=1;
    END CATCH;
    IF @blocked=0 THROW 51104,'DUPLICATE_ACTIVE_USERNAME_ALLOWED',1;
    SET @blocked=0;
    BEGIN TRY
        INSERT app.Memberships(Id,ClubId,UserId,UsernameDisplay,UsernameNormalized)
            VALUES(NEWID(),@club,@user,N'another_name','another_name');
    END TRY BEGIN CATCH
        IF ERROR_NUMBER() NOT IN(2601,2627) THROW;
        SET @blocked=1;
    END CATCH;
    IF @blocked=0 THROW 51105,'DUPLICATE_ACTIVE_USER_ALLOWED',1;
    DECLARE @old binary(8)=(SELECT Version FROM app.Memberships WHERE Id=@membership);
    UPDATE app.Memberships SET Status='REJECTED',DecidedAt=SYSUTCDATETIME(),ReapplyAfter=DATEADD(day,7,SYSUTCDATETIME())
        WHERE Id=@membership;
    UPDATE app.Memberships SET Status='APPROVED' WHERE Id=@membership AND Version=@old;
    IF @@ROWCOUNT<>0 THROW 51106,'ROWVERSION_STALE_WRITE_ALLOWED',1;
    INSERT app.Memberships(Id,ClubId,UserId,UsernameDisplay,UsernameNormalized)
        VALUES(NEWID(),@club,@other,N'athlete','athlete');
    SET @blocked=0;
    BEGIN TRY
        INSERT app.Users(Id,Issuer,TenantId,EntraObjectId,DisplayName)
            VALUES(NEWID(),@issuer,@tenant,@oid,N'Duplicate identity');
    END TRY BEGIN CATCH
        IF ERROR_NUMBER() NOT IN(2601,2627) THROW;
        SET @blocked=1;
    END CATCH;
    IF @blocked=0 THROW 51107,'DUPLICATE_IDENTITY_ALLOWED',1;
    INSERT app.Wods(Id,ClubId,LocalDate,Track,SortOrder,Title,WorkoutJson,Status,PublishAtUtc,CreatedBy)
        VALUES(@wod,@club,'2026-10-25','RX',0,N'Scheduled fixture',N'{"id":"fixture"}',
            'SCHEDULED',DATEADD(hour,1,SYSUTCDATETIME()),@user);
    IF EXISTS(SELECT 1 FROM app.Wods WHERE Id=@wod AND
        (Status='PUBLISHED' OR (Status='SCHEDULED' AND PublishAtUtc<=SYSUTCDATETIME())))
        THROW 51108,'FUTURE_WOD_VISIBLE',1;
    UPDATE app.Wods SET PublishAtUtc=DATEADD(second,-1,SYSUTCDATETIME()) WHERE Id=@wod;
    IF NOT EXISTS(SELECT 1 FROM app.Wods WHERE Id=@wod AND LocalDate='2026-10-25'
        AND Status='SCHEDULED' AND PublishAtUtc<=SYSUTCDATETIME())
        THROW 51109,'EFFECTIVE_PUBLICATION_BROKEN',1;
    INSERT app.IdempotencyReceipts(Environment,ActorId,Operation,[Key],RequestHash,StatusCode,ResponseJson,ExpiresAt)
        VALUES('sql-check',@user,'POST:fixture',@key,REPLICATE('0',64),201,N'{}',DATEADD(hour,24,SYSUTCDATETIME()));
    SET @blocked=0;
    BEGIN TRY
        INSERT app.IdempotencyReceipts(Environment,ActorId,Operation,[Key],RequestHash,StatusCode,ResponseJson,ExpiresAt)
            VALUES('sql-check',@user,'POST:fixture',@key,REPLICATE('1',64),201,N'{}',DATEADD(hour,24,SYSUTCDATETIME()));
    END TRY BEGIN CATCH
        IF ERROR_NUMBER() NOT IN(2601,2627) THROW;
        SET @blocked=1;
    END CATCH;
    IF @blocked=0 THROW 51110,'DUPLICATE_RECEIPT_ALLOWED',1;
    ROLLBACK;
    SELECT 'PASS' AS Result, 'Uniqueness, reservation release, identity, rowversion, local date, server-UTC publication and receipts' AS Verified;
END TRY
BEGIN CATCH
    IF @@TRANCOUNT>0 ROLLBACK;
    THROW;
END CATCH;
