SET XACT_ABORT ON;
BEGIN TRANSACTION;
IF NOT EXISTS(SELECT 1 FROM app.SchemaVersions WHERE Version=1)
    THROW 51000,'Apply migration 001 first',1;
IF DATABASE_PRINCIPAL_ID(N'clubs_runtime') IS NULL
    CREATE ROLE clubs_runtime AUTHORIZATION dbo;
GRANT SELECT,INSERT,UPDATE,DELETE ON SCHEMA::app TO clubs_runtime;
GRANT SELECT,INSERT ON SCHEMA::audit TO clubs_runtime;
DENY UPDATE,DELETE ON SCHEMA::audit TO clubs_runtime;
DENY ALTER ON SCHEMA::app TO clubs_runtime;
DENY ALTER ON SCHEMA::audit TO clubs_runtime;
DENY CREATE TABLE,CREATE PROCEDURE,CREATE VIEW,CREATE FUNCTION TO clubs_runtime;
DENY INSERT,UPDATE,DELETE ON app.SchemaVersions TO clubs_runtime;
DENY INSERT,UPDATE,DELETE ON app.IdentitySuppressions TO clubs_runtime;
DENY INSERT,UPDATE,DELETE ON app.AuthorizationLock TO clubs_runtime;
IF NOT EXISTS(SELECT 1 FROM app.SchemaVersions WHERE Version=2)
    INSERT app.SchemaVersions(Version) VALUES(2);
COMMIT;
