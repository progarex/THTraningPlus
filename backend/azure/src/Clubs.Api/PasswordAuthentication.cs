using System.Security.Cryptography;
using System.Text;
using System.Text.Json.Nodes;
using System.Text.RegularExpressions;
using Microsoft.AspNetCore.Identity;
using Microsoft.Extensions.Options;

namespace OpenTraining.Clubs.Api;

public sealed record PasswordAccount(Guid Id);
public sealed record PasswordSession(string AccessToken, string TokenType, DateTime ExpiresAt, Guid UserId, string Username);

public sealed partial class PasswordSecurity
{
    public const int Iterations = 210_000;
    private readonly PasswordHasher<PasswordAccount> hasher = new(Options.Create(new PasswordHasherOptions
    {
        CompatibilityMode = PasswordHasherCompatibilityMode.IdentityV3,
        IterationCount = Iterations
    }));
    private static readonly PasswordAccount DummyAccount = new(Guid.Empty);
    private readonly string dummyHash;

    public PasswordSecurity() => dummyHash = hasher.HashPassword(DummyAccount, Convert.ToBase64String(RandomNumberGenerator.GetBytes(32)));

    [GeneratedRegex("^[a-z0-9][a-z0-9._-]{2,31}$", RegexOptions.CultureInvariant)]
    private static partial Regex UsernamePattern();
    [GeneratedRegex("^[A-Za-z0-9_-]{43}$", RegexOptions.CultureInvariant)]
    private static partial Regex TokenPattern();

    public static string Username(string input)
    {
        var normalized = input.Trim().ToLowerInvariant();
        if (input.Length > 128 || !input.All(c => c <= 127) || !UsernamePattern().IsMatch(normalized))
            throw new ApiException(400, "VALIDATION_FAILED");
        return normalized;
    }
    public static string Password(JsonObject body, bool registration)
    {
        if (body["password"] is not JsonValue value || !value.TryGetValue<string>(out var password) ||
            password.EnumerateRunes().Count() < (registration ? 12 : 1) || password.EnumerateRunes().Count() > 128)
            throw new ApiException(400, "VALIDATION_FAILED");
        return password;
    }
    public string Hash(Guid userId, string password) => hasher.HashPassword(new PasswordAccount(userId), password);
    public PasswordVerificationResult Verify(Guid userId, string hash, string password)
    {
        try { return hasher.VerifyHashedPassword(new PasswordAccount(userId), hash, password); }
        catch (Exception ex) when (ex is FormatException or ArgumentException)
        {
            DummyVerify(password);
            return PasswordVerificationResult.Failed;
        }
    }
    public void DummyVerify(string password) => hasher.VerifyHashedPassword(DummyAccount, dummyHash, password);
    public static (string Token, byte[] Hash) NewToken()
    {
        var token = Convert.ToBase64String(RandomNumberGenerator.GetBytes(32)).TrimEnd('=').Replace('+', '-').Replace('/', '_');
        return (token, SHA256.HashData(Encoding.ASCII.GetBytes(token)));
    }
    public static byte[] ParseBearer(string? authorization)
    {
        if (authorization is null || !authorization.StartsWith("Bearer ", StringComparison.OrdinalIgnoreCase))
            throw new ApiException(401, "AUTHENTICATION_REQUIRED");
        var token = authorization[7..];
        if (!TokenPattern().IsMatch(token)) throw new ApiException(401, "AUTHENTICATION_REQUIRED");
        try
        {
            var bytes = Convert.FromBase64String(token.Replace('-', '+').Replace('_', '/') + "=");
            if (bytes.Length != 32 || Convert.ToBase64String(bytes).TrimEnd('=').Replace('+', '-').Replace('/', '_') != token)
                throw new FormatException();
        }
        catch (FormatException) { throw new ApiException(401, "AUTHENTICATION_REQUIRED"); }
        return SHA256.HashData(Encoding.ASCII.GetBytes(token));
    }
    public static byte[] Digest(string value) => SHA256.HashData(Encoding.UTF8.GetBytes(value));
}

public sealed class PasswordAuthentication(SqlStore store, ApiSettings settings, PasswordSecurity security)
{
    public async Task<ApiResult> Handle(string method, string path, JsonObject body, Subject? subject)
    {
        if (!settings.PasswordConfigured) throw new ApiException(503, "AUTH_NOT_CONFIGURED");
        if (method != "POST") throw new ApiException(404, "NOT_FOUND");
        if (path == "auth/logout")
        {
            Input.Fields(body);
            if (subject?.SessionHash is not byte[] hash) throw new ApiException(401, "AUTHENTICATION_REQUIRED");
            await using var db = await store.Open(true);
            var user = await SessionUser(db, hash, true);
            await db.Execute("UPDATE app.PasswordSessions SET RevokedAt=SYSUTCDATETIME() WHERE TokenHash=@hash", ("hash", hash));
            await Audit(db, user.Id(), "LOGOUT");
            await db.Commit();
            return new ApiResult(204);
        }
        if (path is not ("auth/register" or "auth/login")) throw new ApiException(404, "NOT_FOUND");
        var registration = path == "auth/register";
        Input.Fields(body, registration ? ["username", "password", "displayName"] : ["username", "password"]);
        var username = PasswordSecurity.Username(Input.Text(body, "username", 128));
        var password = PasswordSecurity.Password(body, registration);
        var displayName = registration ? Input.Text(body, "displayName", 120).Trim() : null;
        await using var session = await store.Open(true);
        // Without a transport-authenticated client address, all callers share this
        // conservative bucket. Forwarded/IP request headers cannot evade admission.
        await Admit(session, registration ? "register-global" : "login-global", PasswordSecurity.Digest("global"),
            registration ? 10 : 60, registration ? 3600 : 60);
        await Admit(session, registration ? "register-account" : "login-account", PasswordSecurity.Digest(username),
            registration ? 3 : 30, registration ? 3600 : 900);
        var credential = (await session.Query("""
            SELECT c.UserId userId,c.PasswordHash passwordHash,u.Status status
            FROM app.PasswordCredentials c JOIN app.Users u ON u.Id=c.UserId
            WHERE c.UsernameNormalized=@username AND u.AuthenticationKind='PASSWORD'
            """, ("username", username))).SingleOrDefault();
        if (registration)
        {
            if (credential is not null)
            {
                security.DummyVerify(password);
                await session.Commit();
                throw new ApiException(409, "ACCOUNT_UNAVAILABLE");
            }
            var userId = Guid.NewGuid();
            var passwordHash = security.Hash(userId, password);
            await session.Execute("""
                INSERT app.Users(Id,AuthenticationKind,Issuer,TenantId,EntraObjectId,DisplayName,IsPlatformAdmin)
                VALUES(@id,'PASSWORD',NULL,NULL,NULL,@name,0);
                INSERT app.PasswordCredentials(UserId,UsernameNormalized,PasswordHash) VALUES(@id,@username,@hash);
                """, ("id", userId), ("name", displayName), ("username", username), ("hash", passwordHash));
            var result = await Issue(session, userId, username, 201);
            await Audit(session, userId, "REGISTER");
            await session.Commit();
            return result;
        }
        var digest = PasswordSecurity.Digest(username);
        var locked = await session.Scalar("""
            SELECT 1 FROM app.PasswordLoginAttempts WHERE UsernameDigest=@digest AND LockedUntil>SYSUTCDATETIME()
            """, ("digest", digest)) is not null;
        var verification = PasswordVerificationResult.Failed;
        if (credential is not null && !locked && credential.Text("status") == "ACTIVE")
            verification = security.Verify(credential.Id("userId"), credential.Text("passwordHash"), password);
        else security.DummyVerify(password);
        if (verification == PasswordVerificationResult.Failed)
        {
            await FailedAttempt(session, digest);
            // Failed attempts and admission counters must survive the generic error.
            await session.Commit();
            throw new ApiException(401, "INVALID_CREDENTIALS");
        }
        var id = credential!.Id("userId");
        if (verification == PasswordVerificationResult.SuccessRehashNeeded)
            await session.Execute("""
                UPDATE app.PasswordCredentials SET PasswordHash=@hash,UpdatedAt=SYSUTCDATETIME() WHERE UserId=@id
                """, ("hash", security.Hash(id, password)), ("id", id));
        await session.Execute("DELETE app.PasswordLoginAttempts WHERE UsernameDigest=@digest", ("digest", digest));
        var authenticated = await Issue(session, id, username, 200);
        await Audit(session, id, "LOGIN");
        await session.Commit();
        return authenticated;
    }
    private static async Task Admit(SqlSession db, string operation, byte[] digest, int limit, int seconds)
    {
        if ((int)(await db.Scalar("""
            SELECT COUNT(*) FROM app.AuthRateLimitEvents WHERE BucketDigest=@digest AND Operation=@operation
            AND OccurredAt>DATEADD(second,-@seconds,SYSUTCDATETIME())
            """, ("digest", digest), ("operation", operation), ("seconds", seconds)))! >= limit)
        {
            await db.Commit();
            throw new ApiException(429, "RATE_LIMITED");
        }
        await db.Execute("""
            INSERT app.AuthRateLimitEvents(Id,BucketDigest,Operation,ExpiresAt)
            VALUES(NEWID(),@digest,@operation,DATEADD(second,@seconds,SYSUTCDATETIME()))
            """, ("digest", digest), ("operation", operation), ("seconds", seconds));
    }
    private static Task<int> FailedAttempt(SqlSession db, byte[] digest) => db.Execute("""
        IF NOT EXISTS(SELECT 1 FROM app.PasswordLoginAttempts WHERE UsernameDigest=@digest)
          INSERT app.PasswordLoginAttempts(UsernameDigest,FailedCount,WindowStartedAt)
          VALUES(@digest,1,SYSUTCDATETIME());
        ELSE
          UPDATE app.PasswordLoginAttempts SET
            FailedCount=CASE WHEN WindowStartedAt<=DATEADD(minute,-15,SYSUTCDATETIME()) THEN 1
              WHEN FailedCount<5 THEN FailedCount+1 ELSE 5 END,
            LockedUntil=CASE WHEN WindowStartedAt<=DATEADD(minute,-15,SYSUTCDATETIME()) THEN NULL
              WHEN FailedCount>=4 THEN DATEADD(minute,15,SYSUTCDATETIME()) ELSE NULL END,
            WindowStartedAt=CASE WHEN WindowStartedAt<=DATEADD(minute,-15,SYSUTCDATETIME())
              THEN SYSUTCDATETIME() ELSE WindowStartedAt END, UpdatedAt=SYSUTCDATETIME()
          WHERE UsernameDigest=@digest AND (LockedUntil IS NULL OR LockedUntil<=SYSUTCDATETIME());
        """, ("digest", digest));
    private static async Task<ApiResult> Issue(SqlSession db, Guid userId, string username, int status)
    {
        var (token, hash) = PasswordSecurity.NewToken();
        var row = await db.One("""
            DECLARE @now datetime2(7)=SYSUTCDATETIME();
            INSERT app.PasswordSessions(TokenHash,UserId,CreatedAt,ExpiresAt)
            OUTPUT inserted.ExpiresAt expiresAt VALUES(@hash,@user,@now,DATEADD(hour,1,@now))
            """, ("hash", hash), ("user", userId));
        return new ApiResult(status, new PasswordSession(token, "Bearer", (DateTime)row["expiresAt"]!, userId, username));
    }
    private static Task<int> Audit(SqlSession db, Guid userId, string action) => db.Execute("""
        INSERT audit.Entries(Id,ActorAuditId,Action,EntityType,EntityId,ChangedFields)
        SELECT NEWID(),ActorAuditId,@action,'users',CONVERT(varchar(36),Id),N'[]' FROM app.Users WHERE Id=@id
        """, ("action", action), ("id", userId));
    public static async Task<Row> SessionUser(SqlSession db, byte[] hash, bool allowDisabled)
    {
        var user = (await db.Query($"""
            SELECT {Projections.User},ActorAuditId auditId FROM app.Users
            WHERE AuthenticationKind='PASSWORD' AND Id IN
            (SELECT UserId FROM app.PasswordSessions WHERE TokenHash=@hash AND RevokedAt IS NULL AND ExpiresAt>SYSUTCDATETIME())
            """, ("hash", hash))).SingleOrDefault();
        if (user is null) throw new ApiException(401, "AUTHENTICATION_REQUIRED");
        if (!allowDisabled && user.Text("status") != "ACTIVE") throw new ApiException(403, "USER_DISABLED");
        return user;
    }
}
