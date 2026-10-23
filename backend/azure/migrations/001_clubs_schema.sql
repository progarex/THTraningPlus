SET XACT_ABORT ON;
BEGIN TRANSACTION;
IF SCHEMA_ID(N'app') IS NULL EXEC(N'CREATE SCHEMA app AUTHORIZATION dbo');
IF SCHEMA_ID(N'audit') IS NULL EXEC(N'CREATE SCHEMA audit AUTHORIZATION dbo');
IF OBJECT_ID(N'app.SchemaVersions',N'U') IS NULL
    CREATE TABLE app.SchemaVersions(Version int NOT NULL PRIMARY KEY, AppliedAt datetime2(7) NOT NULL DEFAULT SYSUTCDATETIME());
IF NOT EXISTS(SELECT 1 FROM app.SchemaVersions WHERE Version=1)
BEGIN
    CREATE TABLE app.AuthorizationLock(Id int NOT NULL PRIMARY KEY CHECK(Id=1));
    INSERT app.AuthorizationLock(Id) VALUES(1);
    CREATE TABLE app.Clubs(
        Id uniqueidentifier NOT NULL PRIMARY KEY,
        Slug varchar(80) COLLATE Latin1_General_100_BIN2 NOT NULL UNIQUE,
        Name nvarchar(120) NOT NULL,
        Kind varchar(20) NOT NULL CHECK(Kind IN('CLUB','ORGANIZATION','BOX','GYM')),
        Description nvarchar(4000) NOT NULL DEFAULT N'',
        LogoBlobKey nvarchar(512) NULL,
        City nvarchar(100) NOT NULL,
        Country char(2) NOT NULL,
        IanaTimeZone varchar(100) NOT NULL,
        Listed bit NOT NULL,
        Status varchar(20) NOT NULL DEFAULT 'ACTIVE' CHECK(Status IN('ACTIVE','ARCHIVED')),
        RejectionCooldownDays int NOT NULL DEFAULT 7 CHECK(RejectionCooldownDays BETWEEN 0 AND 365),
        CreatedAt datetime2(7) NOT NULL DEFAULT SYSUTCDATETIME(),
        UpdatedAt datetime2(7) NOT NULL DEFAULT SYSUTCDATETIME(),
        Version rowversion NOT NULL
    );
    CREATE INDEX IX_Clubs_Public ON app.Clubs(Status,Listed,Name,Id);
    CREATE TABLE app.Users(
        Id uniqueidentifier NOT NULL PRIMARY KEY,
        Issuer varchar(256) COLLATE Latin1_General_100_BIN2 NOT NULL,
        TenantId uniqueidentifier NOT NULL,
        EntraObjectId uniqueidentifier NOT NULL,
        DisplayName nvarchar(120) NOT NULL,
        Email nvarchar(254) NULL,
        EmailNormalized AS LOWER(LTRIM(RTRIM(Email))) PERSISTED,
        EmailVerifiedAssurance bit NOT NULL DEFAULT 0,
        Status varchar(20) NOT NULL DEFAULT 'ACTIVE' CHECK(Status IN('ACTIVE','DISABLED','DELETING')),
        IsPlatformAdmin bit NOT NULL DEFAULT 0,
        FavouriteClubId uniqueidentifier NULL REFERENCES app.Clubs(Id),
        HasEverApproved bit NOT NULL DEFAULT 0,
        ActorAuditId uniqueidentifier NOT NULL DEFAULT NEWID() UNIQUE,
        CreatedAt datetime2(7) NOT NULL DEFAULT SYSUTCDATETIME(),
        UpdatedAt datetime2(7) NOT NULL DEFAULT SYSUTCDATETIME(),
        Version rowversion NOT NULL,
        CONSTRAINT UQ_Users_Identity UNIQUE(Issuer,EntraObjectId)
    );
    CREATE INDEX IX_Users_Email ON app.Users(EmailNormalized) INCLUDE(EmailVerifiedAssurance,Status);
    CREATE TABLE app.ClubOwners(
        ClubId uniqueidentifier NOT NULL REFERENCES app.Clubs(Id),
        UserId uniqueidentifier NOT NULL REFERENCES app.Users(Id),
        GrantedBy uniqueidentifier NOT NULL REFERENCES app.Users(Id),
        GrantedAt datetime2(7) NOT NULL DEFAULT SYSUTCDATETIME(),
        CONSTRAINT PK_ClubOwners PRIMARY KEY(ClubId,UserId)
    );
    CREATE TABLE app.Memberships(
        Id uniqueidentifier NOT NULL PRIMARY KEY,
        ClubId uniqueidentifier NOT NULL REFERENCES app.Clubs(Id),
        UserId uniqueidentifier NOT NULL REFERENCES app.Users(Id),
        UsernameDisplay nvarchar(100) NULL,
        UsernameNormalized varchar(20) COLLATE Latin1_General_100_BIN2 NULL,
        Status varchar(20) NOT NULL DEFAULT 'PENDING' CHECK(Status IN('PENDING','APPROVED','REJECTED','LEFT','REMOVED')),
        Message nvarchar(1000) NULL,
        RejectionReason nvarchar(1000) NULL,
        RequestedAt datetime2(7) NOT NULL DEFAULT SYSUTCDATETIME(),
        DecidedAt datetime2(7) NULL,
        DecidedBy uniqueidentifier NULL REFERENCES app.Users(Id),
        ReapplyAfter datetime2(7) NULL,
        UpdatedAt datetime2(7) NOT NULL DEFAULT SYSUTCDATETIME(),
        Version rowversion NOT NULL,
        CONSTRAINT CK_Membership_ActiveUsername CHECK(Status NOT IN('PENDING','APPROVED') OR UsernameNormalized IS NOT NULL),
        CONSTRAINT CK_Membership_Username CHECK(UsernameNormalized IS NULL OR
            (LEN(UsernameNormalized) BETWEEN 3 AND 20 AND LEFT(UsernameNormalized,1) LIKE '[a-z0-9]'
            AND UsernameNormalized NOT LIKE '%[^a-z0-9._-]%'))
    );
    CREATE UNIQUE INDEX UX_Memberships_ActiveUsername ON app.Memberships(ClubId,UsernameNormalized)
        WHERE Status IN('PENDING','APPROVED');
    CREATE UNIQUE INDEX UX_Memberships_ActiveUser ON app.Memberships(ClubId,UserId)
        WHERE Status IN('PENDING','APPROVED');
    CREATE INDEX IX_Memberships_UserDate ON app.Memberships(UserId,RequestedAt) INCLUDE(Status,ClubId,ReapplyAfter);
    CREATE TABLE app.Wods(
        Id uniqueidentifier NOT NULL PRIMARY KEY,
        ClubId uniqueidentifier NOT NULL REFERENCES app.Clubs(Id),
        LocalDate date NOT NULL,
        Track nvarchar(50) NOT NULL,
        SortOrder int NOT NULL CHECK(SortOrder BETWEEN 0 AND 1000),
        Title nvarchar(120) NOT NULL,
        Notes nvarchar(4000) NULL,
        WorkoutJson nvarchar(max) NOT NULL CHECK(ISJSON(WorkoutJson)=1),
        Status varchar(20) NOT NULL CHECK(Status IN('DRAFT','SCHEDULED','PUBLISHED','ARCHIVED')),
        PublishAtUtc datetime2(7) NULL,
        CreatedBy uniqueidentifier NOT NULL REFERENCES app.Users(Id),
        UpdatedAt datetime2(7) NOT NULL DEFAULT SYSUTCDATETIME(),
        Version rowversion NOT NULL,
        CONSTRAINT CK_Wods_Scheduled CHECK(Status<>'SCHEDULED' OR PublishAtUtc IS NOT NULL)
    );
    CREATE INDEX IX_Wods_ClubDate ON app.Wods(ClubId,LocalDate,SortOrder,Id) INCLUDE(Status,PublishAtUtc,Track);
    CREATE TABLE audit.Entries(
        Id uniqueidentifier NOT NULL PRIMARY KEY,
        ClubId uniqueidentifier NULL,
        ActorAuditId uniqueidentifier NOT NULL,
        Action varchar(200) NOT NULL,
        EntityType varchar(40) NOT NULL,
        EntityId varchar(100) NOT NULL,
        ChangedFields nvarchar(2000) NOT NULL DEFAULT N'[]' CHECK(ISJSON(ChangedFields)=1),
        OccurredAt datetime2(7) NOT NULL DEFAULT SYSUTCDATETIME()
    );
    CREATE INDEX IX_Audit_Date ON audit.Entries(OccurredAt DESC,Id) INCLUDE(ClubId,ActorAuditId);
    CREATE TABLE app.IdempotencyReceipts(
        Environment varchar(40) NOT NULL,
        ActorId uniqueidentifier NOT NULL REFERENCES app.Users(Id),
        Operation varchar(400) NOT NULL,
        [Key] uniqueidentifier NOT NULL,
        RequestHash char(64) NOT NULL,
        StatusCode int NOT NULL CHECK(StatusCode BETWEEN 200 AND 299),
        ResponseJson nvarchar(max) NOT NULL CHECK(ISJSON(ResponseJson)=1),
        ETag varchar(100) NULL,
        ExpiresAt datetime2(7) NOT NULL,
        CONSTRAINT PK_Idempotency PRIMARY KEY(Environment,ActorId,Operation,[Key])
    );
    CREATE INDEX IX_Receipts_Expiry ON app.IdempotencyReceipts(ExpiresAt);
    CREATE TABLE app.ChangeLog(
        Sequence bigint IDENTITY NOT NULL PRIMARY KEY,
        ClubId uniqueidentifier NOT NULL,
        EntityId uniqueidentifier NOT NULL,
        Kind varchar(20) NOT NULL,
        Version binary(8) NOT NULL,
        IsDeleted bit NOT NULL,
        OccurredAt datetime2(7) NOT NULL DEFAULT SYSUTCDATETIME()
    );
    CREATE INDEX IX_ChangeLog_Club ON app.ChangeLog(ClubId,Sequence);
    CREATE TABLE app.IdentitySuppressions(
        Issuer varchar(256) COLLATE Latin1_General_100_BIN2 NOT NULL,
        SubjectDigest binary(32) NOT NULL,
        Reason varchar(40) NOT NULL,
        CreatedAt datetime2(7) NOT NULL DEFAULT SYSUTCDATETIME(),
        ExpiresAt datetime2(7) NULL,
        CONSTRAINT PK_Suppressions PRIMARY KEY(Issuer,SubjectDigest)
    );
    CREATE TABLE app.RateLimits(
        Id uniqueidentifier NOT NULL PRIMARY KEY,
        UserId uniqueidentifier NOT NULL REFERENCES app.Users(Id),
        Operation varchar(40) NOT NULL,
        OccurredAt datetime2(7) NOT NULL,
        ExpiresAt datetime2(7) NOT NULL
    );
    CREATE INDEX IX_RateLimits_User ON app.RateLimits(UserId,Operation,OccurredAt);
    CREATE TABLE app.OwnerInvites(
        Id uniqueidentifier NOT NULL PRIMARY KEY,
        ClubId uniqueidentifier NOT NULL REFERENCES app.Clubs(Id),
        EmailNormalized nvarchar(254) NOT NULL,
        TokenHash binary(32) NOT NULL UNIQUE,
        ExpiresAt datetime2(7) NOT NULL,
        Status varchar(30) NOT NULL CHECK(Status IN('QUEUED','SENT','DELIVERY_FAILED','ACCEPTED','EXPIRED','REVOKED')),
        InvitedBy uniqueidentifier NOT NULL REFERENCES app.Users(Id),
        AcceptedBy uniqueidentifier NULL REFERENCES app.Users(Id),
        Version rowversion NOT NULL
    );
    CREATE TABLE app.PrivacyJobs(
        Id uniqueidentifier NOT NULL PRIMARY KEY,
        SubjectDigest binary(32) NOT NULL,
        Kind varchar(20) NOT NULL,
        Status varchar(30) NOT NULL,
        RequestedAt datetime2(7) NOT NULL DEFAULT SYSUTCDATETIME(),
        CompletedAt datetime2(7) NULL,
        SafeErrorCode varchar(60) NULL
    );
    CREATE TABLE app.Outbox(
        Id uniqueidentifier NOT NULL PRIMARY KEY,
        Kind varchar(30) NOT NULL,
        EncryptedPayload varbinary(max) NULL,
        Status varchar(30) NOT NULL,
        RetryAt datetime2(7) NULL,
        ExpiresAt datetime2(7) NOT NULL
    );
    INSERT app.SchemaVersions(Version) VALUES(1);
END;
COMMIT;
