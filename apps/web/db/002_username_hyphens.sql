ALTER TABLE dbo.Users DROP CONSTRAINT CK_Users_Username;
ALTER TABLE dbo.Users WITH CHECK ADD CONSTRAINT CK_Users_Username
 CHECK (LEN(username) BETWEEN 3 AND 30 AND username NOT LIKE '%[^-a-z0-9._]%' COLLATE Latin1_General_100_BIN2);

ALTER TABLE dbo.Memberships DROP CONSTRAINT CK_Memberships_Handle;
ALTER TABLE dbo.Memberships WITH CHECK ADD CONSTRAINT CK_Memberships_Handle
 CHECK (LEN(username) BETWEEN 3 AND 20 AND username NOT LIKE '%[^-a-z0-9._]%' COLLATE Latin1_General_100_BIN2);
