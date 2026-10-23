CREATE TABLE dbo.Users (
 id uniqueidentifier NOT NULL CONSTRAINT PK_Users PRIMARY KEY,
 username nvarchar(30) COLLATE Latin1_General_100_BIN2 NOT NULL,
 displayName nvarchar(100) NOT NULL,
 role varchar(12) NOT NULL CONSTRAINT CK_Users_Role CHECK (role IN ('ADMIN','CLUB_OWNER','MEMBER')),
 passwordHash varchar(512) NOT NULL,
 mustChangePassword bit NOT NULL CONSTRAINT DF_Users_Change DEFAULT 0,
 enabled bit NOT NULL CONSTRAINT DF_Users_Enabled DEFAULT 1,
 securityVersion int NOT NULL CONSTRAINT DF_Users_Security DEFAULT 1,
 failedAttempts int NOT NULL CONSTRAINT DF_Users_Failures DEFAULT 0,
 lockedUntil datetime2 NULL,
 favouriteClubId uniqueidentifier NULL,
 hasApprovedMembership bit NOT NULL CONSTRAINT DF_Users_Approved DEFAULT 0,
 createdAt datetime2 NOT NULL CONSTRAINT DF_Users_Created DEFAULT SYSUTCDATETIME(),
 deletedAt datetime2 NULL,
 lastLoginAt datetime2 NULL,
 version rowversion NOT NULL,
 CONSTRAINT UQ_Users_Username UNIQUE(username),
 CONSTRAINT CK_Users_Username CHECK (LEN(username) BETWEEN 3 AND 30 AND username NOT LIKE '%[^a-z0-9._-]%' COLLATE Latin1_General_100_BIN2),
 CONSTRAINT CK_Users_Failures CHECK (failedAttempts >= 0)
);
CREATE TABLE dbo.Clubs (
 id uniqueidentifier NOT NULL CONSTRAINT PK_Clubs PRIMARY KEY,
 name nvarchar(120) NOT NULL,
 city nvarchar(100) NOT NULL,
 timeZone nvarchar(100) NOT NULL,
 description nvarchar(4000) NOT NULL CONSTRAINT DF_Clubs_Description DEFAULT '',
 isListed bit NOT NULL,
 archived bit NOT NULL CONSTRAINT DF_Clubs_Archived DEFAULT 0,
 logo varbinary(max) NULL,
 version rowversion NOT NULL,
 CONSTRAINT CK_Clubs_Logo CHECK (logo IS NULL OR DATALENGTH(logo) <= 102400)
);
ALTER TABLE dbo.Users ADD CONSTRAINT FK_Users_Favourite FOREIGN KEY(favouriteClubId) REFERENCES dbo.Clubs(id);
CREATE TABLE dbo.ClubOwners (
 clubId uniqueidentifier NOT NULL REFERENCES dbo.Clubs(id),
 userId uniqueidentifier NOT NULL REFERENCES dbo.Users(id),
 CONSTRAINT PK_ClubOwners PRIMARY KEY(clubId,userId)
);
CREATE INDEX IX_ClubOwners_User ON dbo.ClubOwners(userId,clubId);
CREATE TABLE dbo.Sessions (
 id uniqueidentifier NOT NULL CONSTRAINT PK_Sessions PRIMARY KEY,
 userId uniqueidentifier NOT NULL REFERENCES dbo.Users(id),
 securityVersion int NOT NULL,
 createdAt datetime2 NOT NULL CONSTRAINT DF_Sessions_Created DEFAULT SYSUTCDATETIME(),
 expiresAt datetime2 NOT NULL,
 revokedAt datetime2 NULL
);
CREATE INDEX IX_Sessions_User ON dbo.Sessions(userId);
CREATE TABLE dbo.RefreshTokens (
 tokenHash binary(32) NOT NULL CONSTRAINT PK_RefreshTokens PRIMARY KEY,
 sessionId uniqueidentifier NOT NULL REFERENCES dbo.Sessions(id),
 expiresAt datetime2 NOT NULL,
 usedAt datetime2 NULL,
 createdAt datetime2 NOT NULL CONSTRAINT DF_RefreshTokens_Created DEFAULT SYSUTCDATETIME()
);
CREATE INDEX IX_RefreshTokens_Session ON dbo.RefreshTokens(sessionId);
CREATE TABLE dbo.Memberships (
 id uniqueidentifier NOT NULL CONSTRAINT PK_Memberships PRIMARY KEY,
 clubId uniqueidentifier NOT NULL REFERENCES dbo.Clubs(id),
 userId uniqueidentifier NOT NULL REFERENCES dbo.Users(id),
 username nvarchar(20) COLLATE Latin1_General_100_BIN2 NOT NULL,
 status varchar(10) NOT NULL CONSTRAINT CK_Memberships_Status CHECK (status IN ('PENDING','APPROVED','REJECTED','LEFT','REMOVED')),
 message nvarchar(1000) NULL,
 createdAt datetime2 NOT NULL CONSTRAINT DF_Memberships_Created DEFAULT SYSUTCDATETIME(),
 decidedAt datetime2 NULL,
 retryAt datetime2 NULL,
 version rowversion NOT NULL,
 CONSTRAINT CK_Memberships_Handle CHECK (LEN(username) BETWEEN 3 AND 20 AND username NOT LIKE '%[^a-z0-9._-]%' COLLATE Latin1_General_100_BIN2)
);
CREATE UNIQUE INDEX UX_Memberships_Handle ON dbo.Memberships(clubId,username) WHERE status IN ('PENDING','APPROVED');
CREATE UNIQUE INDEX UX_Memberships_User ON dbo.Memberships(clubId,userId) WHERE status IN ('PENDING','APPROVED');
CREATE INDEX IX_Memberships_UserHistory ON dbo.Memberships(userId,createdAt) INCLUDE(clubId,status,retryAt);
CREATE TABLE dbo.Wods (
 id uniqueidentifier NOT NULL CONSTRAINT PK_Wods PRIMARY KEY,
 clubId uniqueidentifier NOT NULL REFERENCES dbo.Clubs(id),
 date date NOT NULL,
 title nvarchar(120) NOT NULL,
 track nvarchar(60) NOT NULL,
 sortOrder int NOT NULL CONSTRAINT CK_Wods_Sort CHECK (sortOrder BETWEEN 0 AND 10000),
 workout nvarchar(max) NOT NULL CONSTRAINT CK_Wods_JSON CHECK (ISJSON(workout)=1),
 notes nvarchar(4000) NOT NULL CONSTRAINT DF_Wods_Notes DEFAULT '',
 status varchar(10) NOT NULL CONSTRAINT CK_Wods_Status CHECK(status IN ('DRAFT','SCHEDULED','PUBLISHED')),
 publishAt datetime2 NULL,
 version rowversion NOT NULL,
 CONSTRAINT CK_Wods_Schedule CHECK(status <> 'SCHEDULED' OR publishAt IS NOT NULL)
);
CREATE INDEX IX_Wods_ClubDate ON dbo.Wods(clubId,date,sortOrder,id);
GO
CREATE TRIGGER dbo.TR_Users_Favourite ON dbo.Users AFTER INSERT,UPDATE AS
BEGIN
 SET NOCOUNT ON;
 IF EXISTS (
   SELECT 1 FROM inserted i WHERE i.favouriteClubId IS NOT NULL AND NOT EXISTS (
     SELECT 1 FROM dbo.Memberships m WHERE m.userId=i.id AND m.clubId=i.favouriteClubId AND m.status='APPROVED'
   )
 ) THROW 51001, 'Approved membership required', 1;
END;
GO
CREATE TRIGGER dbo.TR_Memberships_Favourite ON dbo.Memberships AFTER UPDATE,DELETE AS
BEGIN
 SET NOCOUNT ON;
 UPDATE u SET favouriteClubId=NULL FROM dbo.Users u
 JOIN deleted d ON d.userId=u.id AND d.clubId=u.favouriteClubId
 WHERE NOT EXISTS (SELECT 1 FROM dbo.Memberships m WHERE m.userId=u.id AND m.clubId=u.favouriteClubId AND m.status='APPROVED');
END;
GO
CREATE ROLE otplus_runtime;
GRANT SELECT,INSERT,UPDATE,DELETE ON dbo.Users TO otplus_runtime;
GRANT SELECT,INSERT,UPDATE,DELETE ON dbo.Clubs TO otplus_runtime;
GRANT SELECT,INSERT,UPDATE,DELETE ON dbo.ClubOwners TO otplus_runtime;
GRANT SELECT,INSERT,UPDATE,DELETE ON dbo.Memberships TO otplus_runtime;
GRANT SELECT,INSERT,UPDATE,DELETE ON dbo.Wods TO otplus_runtime;
GRANT SELECT,INSERT,UPDATE,DELETE ON dbo.Sessions TO otplus_runtime;
GRANT SELECT,INSERT,UPDATE,DELETE ON dbo.RefreshTokens TO otplus_runtime;

GO
CREATE TABLE dbo.WebSessions (
 tokenHash binary(32) NOT NULL CONSTRAINT PK_WebSessions PRIMARY KEY,
 userId uniqueidentifier NOT NULL REFERENCES dbo.Users(id),
 securityVersion int NOT NULL,
 csrfToken varchar(43) NOT NULL,
 createdAt datetime2 NOT NULL CONSTRAINT DF_WebSessions_Created DEFAULT SYSUTCDATETIME(),
 lastSeenAt datetime2 NOT NULL CONSTRAINT DF_WebSessions_Seen DEFAULT SYSUTCDATETIME(),
 expiresAt datetime2 NOT NULL,
 revokedAt datetime2 NULL
);
CREATE INDEX IX_WebSessions_User ON dbo.WebSessions(userId);
CREATE TABLE dbo.AppKeys (
 id uniqueidentifier NOT NULL CONSTRAINT PK_AppKeys PRIMARY KEY,
 label nvarchar(100) NOT NULL,
 keyHash binary(32) NOT NULL CONSTRAINT UQ_AppKeys_Hash UNIQUE,
 status varchar(7) NOT NULL CONSTRAINT CK_AppKeys_Status CHECK(status IN ('ACTIVE','REVOKED')),
 activeSlot tinyint NULL CONSTRAINT CK_AppKeys_Slot CHECK(activeSlot IN (1,2)),
 createdAt datetime2 NOT NULL CONSTRAINT DF_AppKeys_Created DEFAULT SYSUTCDATETIME(),
 revokedAt datetime2 NULL,
 lastUsedAt datetime2 NULL,
 CONSTRAINT CK_AppKeys_State CHECK(
   (status='ACTIVE' AND activeSlot IS NOT NULL AND revokedAt IS NULL) OR
   (status='REVOKED' AND activeSlot IS NULL AND revokedAt IS NOT NULL))
);
CREATE UNIQUE INDEX UX_AppKeys_ActiveSlot ON dbo.AppKeys(activeSlot) WHERE activeSlot IS NOT NULL;
CREATE TABLE dbo.StatusSettings (
 id tinyint NOT NULL CONSTRAINT PK_StatusSettings PRIMARY KEY CONSTRAINT CK_StatusSettings_Singleton CHECK(id=1),
 minAppVersion varchar(32) NOT NULL,
 clubsEnabled bit NOT NULL
);
INSERT dbo.StatusSettings(id,minAppVersion,clubsEnabled) VALUES(1,'1.0.0',1);
CREATE TABLE dbo.AuthEvents (
 id bigint IDENTITY NOT NULL CONSTRAINT PK_AuthEvents PRIMARY KEY,
 userId uniqueidentifier NULL REFERENCES dbo.Users(id),
 event varchar(24) NOT NULL CONSTRAINT CK_AuthEvents_Event CHECK(event IN ('LOGIN_SUCCESS','LOGIN_FAILURE','LOCKOUT','PASSWORD_CHANGE')),
 createdAt datetime2 NOT NULL CONSTRAINT DF_AuthEvents_Created DEFAULT SYSUTCDATETIME()
);
CREATE INDEX IX_AuthEvents_UserTime ON dbo.AuthEvents(userId,createdAt);

GRANT SELECT,INSERT,UPDATE,DELETE ON dbo.WebSessions TO otplus_runtime;
GRANT SELECT,INSERT,UPDATE,DELETE ON dbo.AppKeys TO otplus_runtime;
GRANT SELECT,INSERT,UPDATE ON dbo.StatusSettings TO otplus_runtime;
GRANT SELECT,INSERT,UPDATE,DELETE ON dbo.AuthEvents TO otplus_runtime;

CREATE TABLE dbo.LibraryWorkouts (id nvarchar(128) NOT NULL PRIMARY KEY, workout nvarchar(max) NOT NULL CHECK(ISJSON(workout)=1));
CREATE TABLE dbo.LibraryMovements (id nvarchar(128) NOT NULL PRIMARY KEY, movement nvarchar(max) NOT NULL CHECK(ISJSON(movement)=1));
CREATE TABLE dbo.LibraryMetadata (
 id tinyint NOT NULL PRIMARY KEY CHECK(id=1), version nvarchar(100) NOT NULL,
 workoutCount int NOT NULL, movementCount int NOT NULL, sourceHash char(64) NOT NULL,
 updatedAt datetime2 NOT NULL DEFAULT SYSUTCDATETIME()
);
GRANT SELECT,INSERT,UPDATE,DELETE ON dbo.LibraryWorkouts TO otplus_runtime;
GRANT SELECT,INSERT,UPDATE,DELETE ON dbo.LibraryMovements TO otplus_runtime;
GRANT SELECT,INSERT,UPDATE,DELETE ON dbo.LibraryMetadata TO otplus_runtime;
