using System.Text.RegularExpressions;
using Xunit;

namespace OpenTraining.Clubs.Tests;

public sealed class MigrationTests
{
    [Fact]
    public void PasswordMigrationDefersExistingTableNewColumnBindingUntilAfterAlter()
    {
        var sql = File.ReadAllText(Path.Combine(AppContext.BaseDirectory, "migrations", "003_password_auth.sql"));
        Assert.Contains("EXEC sys.sp_executesql N'", sql);
        var addColumn = sql.IndexOf("ALTER TABLE app.Users ADD AuthenticationKind", StringComparison.Ordinal);
        var deferredConstraint = sql.IndexOf("EXEC sys.sp_executesql", StringComparison.Ordinal);
        Assert.True(addColumn >= 0 && deferredConstraint > addColumn);
        var outerBatch = Regex.Replace(sql, @"N'(?:''|[^'])*'", "", RegexOptions.Singleline);
        Assert.DoesNotMatch(@"(?i)\bAuthenticationKind\s*=", outerBatch);
        Assert.Contains("AuthenticationKind=''PASSWORD''", sql);
        Assert.Contains("AuthenticationKind=''EXTERNAL_ID''", sql);
    }

    [Fact]
    public void PasswordMigrationKeepsLedgerAndDdlAtomicWithoutClientBatchSeparators()
    {
        var sql = File.ReadAllText(Path.Combine(AppContext.BaseDirectory, "migrations", "003_password_auth.sql"));
        Assert.Contains("SET XACT_ABORT ON", sql);
        Assert.Contains("BEGIN TRY", sql);
        Assert.Contains("BEGIN TRANSACTION", sql);
        Assert.Contains("IF @@TRANCOUNT>0 ROLLBACK", sql);
        Assert.Contains("THROW;", sql);
        Assert.DoesNotMatch(@"(?im)^\s*GO\s*(?:--.*)?$", sql);
        var ledger = sql.IndexOf("INSERT app.SchemaVersions(Version) VALUES(3)", StringComparison.Ordinal);
        Assert.True(ledger > sql.IndexOf("CREATE TABLE app.AuthRateLimitEvents", StringComparison.Ordinal));
        Assert.True(sql.IndexOf("COMMIT;", StringComparison.Ordinal) > ledger);
    }

    [Fact]
    public void IntegrationCleanupRequiresExactSyntheticAccountAndNeverDeletesData()
    {
        var sql = File.ReadAllText(Path.Combine(AppContext.BaseDirectory, "operations", "cleanup_integration_account.sql"));
        var statements = Regex.Replace(sql, @"(?m)--[^\r\n]*", "");
        Assert.Contains("SESSION_CONTEXT(N'BootstrapUserId')", statements);
        Assert.Contains("SESSION_CONTEXT(N'OperatorAuditId')", statements);
        Assert.Contains("HAS_PERMS_BY_NAME(DB_NAME(),N'DATABASE',N'CONTROL')", statements);
        Assert.Contains("WHERE u.Id=@user AND u.AuthenticationKind='PASSWORD'", statements);
        Assert.Contains("u.DisplayName COLLATE Latin1_General_100_BIN2=N'Development integration account'", statements);
        Assert.Contains("c.UsernameNormalized COLLATE Latin1_General_100_BIN2 LIKE 'integration-%'", statements);
        Assert.Contains("SET Status='DISABLED',IsPlatformAdmin=0", statements);
        Assert.Contains("WHERE UserId=@user AND RevokedAt IS NULL", statements);
        Assert.Contains("'OPERATOR_CLEANUP_INTEGRATION_ACCOUNT'", statements);
        Assert.Contains("WITH(UPDLOCK,HOLDLOCK)", statements);
        Assert.Contains("IF @@TRANCOUNT>0 ROLLBACK", statements);
        Assert.DoesNotMatch(@"(?i)\b(DELETE|TRUNCATE|DROP)\b", statements);
    }

    [Fact]
    public void PasswordStorageVerificationReturnsCountsRatherThanSecretValues()
    {
        var sql = File.ReadAllText(Path.Combine(AppContext.BaseDirectory, "operations", "verify_password_storage.sql"));
        Assert.Contains("COUNT_BIG(*) AS credentialRows", sql);
        Assert.Contains("COUNT_BIG(*) AS sessionRows", sql);
        Assert.Contains("AS validPbkdf2Sha512Rows", sql);
        Assert.Contains("CONVERT(int,SUBSTRING(HashBytes,6,4))>=210000", sql);
        Assert.Contains("AS forbiddenPlaintextCredentialColumns", sql);
        Assert.DoesNotMatch(@"(?im)^\s*SELECT\s+(?:c\.)?(?:PasswordHash|TokenHash|UsernameNormalized)\b", sql);
        Assert.DoesNotMatch(@"(?im)^\s*(?:INSERT|UPDATE|DELETE|ALTER|CREATE|DROP)\s", sql);
    }

    [Fact]
    public void DependencyQueryAvoidsReservedKindIdentifierAndRawMessageProjection()
    {
        var query = File.ReadAllText(Path.Combine(AppContext.BaseDirectory, "operations", "safe_dependency_diagnostics.kql"));
        var statements = Regex.Replace(query, @"(?m)//[^\r\n]*", "");
        Assert.Contains("failureKind = extract", statements);
        Assert.Contains("| where failureKind in (", statements);
        Assert.Contains("| project timestamp, traceId, stage, failureKind,", statements);
        Assert.DoesNotMatch(@"\bkind\b", statements);
        var projection = Assert.Single(statements.Split('\n'), line => line.TrimStart().StartsWith("| project ", StringComparison.Ordinal));
        Assert.DoesNotMatch(@"\b(message|customDimensions|operation_Id)\b", projection);
    }
}
