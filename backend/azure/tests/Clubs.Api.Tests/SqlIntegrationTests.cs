using System.Security.Cryptography;
using System.Text.Json;
using System.Text.Json.Nodes;
using Microsoft.Data.SqlClient;
using OpenTraining.Clubs.Api;
using Xunit;

namespace OpenTraining.Clubs.Tests;

public sealed class SqlFactAttribute : FactAttribute
{
    public SqlFactAttribute()
    {
        if (Environment.GetEnvironmentVariable("CLUBS_SQL_TEST_ALLOW_SCHEMA") != "true" ||
            string.IsNullOrWhiteSpace(Environment.GetEnvironmentVariable("CLUBS_TEST_SQL_MIGRATOR")) ||
            string.IsNullOrWhiteSpace(Environment.GetEnvironmentVariable("CLUBS_TEST_SQL_RUNTIME")))
            Skip = "Real SQL integration requires an explicitly opted-in clubs_test_* database and separate migration/runtime connections.";
    }
}

[CollectionDefinition("Real SQL", DisableParallelization = true)]
public sealed class SqlCollection;

[Collection("Real SQL")]
public sealed class SqlIntegrationTests : IAsyncLifetime
{
    private readonly Guid adminId = Guid.NewGuid();
    private readonly Guid memberId = Guid.NewGuid();
    private readonly Guid otherId = Guid.NewGuid();
    private readonly Guid clubId = Guid.NewGuid();
    private readonly Guid secondClubId = Guid.NewGuid();
    private readonly Guid tenantId = Guid.NewGuid();
    private readonly Guid adminOid = Guid.NewGuid();
    private readonly Guid memberOid = Guid.NewGuid();
    private readonly Guid otherOid = Guid.NewGuid();
    private string migrationConnection = "";
    private ClubsService service = null!;
    private ClubsService? passwordService;
    private readonly List<Guid> passwordUsers = [];
    private readonly List<Guid> passwordClubs = [];
    private readonly List<byte[]> passwordNames = [];
    private readonly DateTime fixtureStartedAt = DateTime.UtcNow;
    private string Issuer => $"https://integration.ciamlogin.com/{tenantId}/v2.0";
    private Subject AdminSubject => new(Issuer, tenantId, adminOid, "Integration admin");
    private Subject MemberSubject => new(Issuer, tenantId, memberOid, "Integration member");
    private Subject OtherSubject => new(Issuer, tenantId, otherOid, "Integration other");

    public async Task InitializeAsync()
    {
        migrationConnection = Environment.GetEnvironmentVariable("CLUBS_TEST_SQL_MIGRATOR") ?? "";
        var runtimeConnection = Environment.GetEnvironmentVariable("CLUBS_TEST_SQL_RUNTIME") ?? "";
        if (string.IsNullOrWhiteSpace(migrationConnection) || string.IsNullOrWhiteSpace(runtimeConnection)) return;
        var migration = new SqlConnectionStringBuilder(migrationConnection);
        var runtime = new SqlConnectionStringBuilder(runtimeConnection);
        if (!migration.InitialCatalog.StartsWith("clubs_test_", StringComparison.Ordinal) ||
            migration.InitialCatalog != runtime.InitialCatalog || migration.DataSource != runtime.DataSource ||
            Environment.GetEnvironmentVariable("CLUBS_SQL_TEST_ALLOW_SCHEMA") != "true")
            throw new InvalidOperationException("Refusing SQL integration outside an explicitly opted-in matching clubs_test_* database.");
        foreach (var file in Directory.GetFiles(Path.Combine(AppContext.BaseDirectory, "migrations"), "*.sql").Order())
        {
            await Exec(File.ReadAllText(file));
            await Exec(File.ReadAllText(file));
        }
        await using (var connection = new SqlConnection(runtimeConnection))
        {
            await connection.OpenAsync();
            using var command = new SqlCommand("""
                SELECT CASE WHEN IS_ROLEMEMBER('clubs_runtime')=1 AND IS_ROLEMEMBER('db_owner')=0
                AND HAS_PERMS_BY_NAME('app','SCHEMA','ALTER')=0
                AND HAS_PERMS_BY_NAME('audit','SCHEMA','UPDATE')=0 THEN 1 ELSE 0 END
                """, connection);
            Assert.Equal(1, Convert.ToInt32(await command.ExecuteScalarAsync()));
        }
        var settings = new ApiSettings
        {
            SqlConnectionString = runtimeConnection, EnvironmentName = "integration",
            CursorKey = Convert.ToBase64String(RandomNumberGenerator.GetBytes(32)),
            SubjectDigestKey = Convert.ToBase64String(RandomNumberGenerator.GetBytes(32))
        };
        service = ContractTests.Service(settings);
        foreach (var (id, oid, admin) in new[] { (adminId, adminOid, true), (memberId, memberOid, false), (otherId, otherOid, false) })
            await Exec("""
                INSERT app.Users(Id,Issuer,TenantId,EntraObjectId,DisplayName,IsPlatformAdmin)
                VALUES(@id,@issuer,@tenant,@oid,N'Integration fixture',@admin)
                """, ("id", id), ("issuer", Issuer), ("tenant", tenantId), ("oid", oid), ("admin", admin));
        foreach (var club in new[] { clubId, secondClubId })
            await Exec("""
                INSERT app.Clubs(Id,Slug,Name,Kind,City,Country,IanaTimeZone,Listed)
                VALUES(@id,@slug,N'Integration club','BOX',N'Madrid','ES','Europe/Madrid',1)
                """, ("id", club), ("slug", "test-" + club.ToString("N")));
    }
    public async Task DisposeAsync()
    {
        if (service is null) return;
        foreach (var id in passwordClubs)
            await Exec("DELETE audit.Entries WHERE ClubId=@id; DELETE app.Clubs WHERE Id=@id", ("id", id));
        foreach (var id in passwordUsers)
            await Exec("""
                DELETE app.IdempotencyReceipts WHERE ActorId=@id;
                DELETE audit.Entries WHERE ActorAuditId IN(SELECT ActorAuditId FROM app.Users WHERE Id=@id);
                DELETE app.PasswordSessions WHERE UserId=@id;
                DELETE app.PasswordCredentials WHERE UserId=@id;
                DELETE app.Users WHERE Id=@id;
                """, ("id", id));
        foreach (var digest in passwordNames)
            await Exec("""
                DELETE app.PasswordLoginAttempts WHERE UsernameDigest=@digest;
                DELETE app.AuthRateLimitEvents WHERE BucketDigest=@digest;
                """, ("digest", digest));
        if (passwordService is not null)
            await Exec("DELETE app.AuthRateLimitEvents WHERE BucketDigest=@digest AND OccurredAt>=@start",
                ("digest", PasswordSecurity.Digest("global")), ("start", fixtureStartedAt));
        await Exec("""
            DELETE app.IdempotencyReceipts WHERE ActorId IN(@admin,@member,@other);
            DELETE app.RateLimits WHERE UserId IN(@admin,@member,@other);
            DELETE audit.Entries WHERE ActorAuditId IN(SELECT ActorAuditId FROM app.Users WHERE Id IN(@admin,@member,@other));
            DELETE app.ChangeLog WHERE ClubId IN(@club,@second);
            DELETE app.Wods WHERE ClubId IN(@club,@second);
            DELETE app.Memberships WHERE ClubId IN(@club,@second);
            DELETE app.ClubOwners WHERE ClubId IN(@club,@second);
            UPDATE app.Users SET FavouriteClubId=NULL WHERE Id IN(@admin,@member,@other);
            DELETE app.Users WHERE Id IN(@admin,@member,@other);
            DELETE app.Clubs WHERE Id IN(@club,@second);
            """, ("admin", adminId), ("member", memberId), ("other", otherId), ("club", clubId), ("second", secondClubId));
    }
    private async Task<int> Exec(string sql, params (string Name, object? Value)[] values)
    {
        await using var connection = new SqlConnection(migrationConnection);
        await connection.OpenAsync();
        using var command = new SqlCommand(sql, connection) { CommandTimeout = 60 };
        foreach (var (name, value) in values) command.Parameters.AddWithValue("@" + name, value ?? DBNull.Value);
        return await command.ExecuteNonQueryAsync();
    }
    private Task<ApiResult> Call(string method, string path, Subject? subject, JsonObject? body = null,
        string? etag = null, string? key = null, string query = "") =>
        service.Handle(method, path, new Uri("https://localhost/api/v1/" + path + query), body ?? new(), etag, key, subject);
    private static Row Row(ApiResult result) => Assert.IsType<Row>(result.Body);
    private static JsonElement Json(ApiResult result) => JsonSerializer.SerializeToElement(result.Body, Wire.Json);
    private Task<ApiResult> Request(Guid club, Subject? subject = null, string name = "athlete") =>
        Call("POST", $"clubs/{club}/membership-requests", subject ?? MemberSubject,
            new JsonObject { ["username"] = name }, key: Guid.NewGuid().ToString());
    private Task<ApiResult> Approve(Guid club, ApiResult membership) =>
        Call("POST", $"clubs/{club}/membership-requests/{Row(membership).Id()}/approve", AdminSubject,
            etag: membership.ETag, key: Guid.NewGuid().ToString());
    private ClubsService PasswordService => passwordService ??= ContractTests.Service(new ApiSettings
    {
        Enabled = true, AuthenticationMode = "password",
        SqlConnectionString = Environment.GetEnvironmentVariable("CLUBS_TEST_SQL_RUNTIME"),
        EnvironmentName = "integration",
        CursorKey = Convert.ToBase64String(RandomNumberGenerator.GetBytes(32))
    });
    private Task<ApiResult> PasswordCall(string method, string path, JsonObject? body = null,
        PasswordSession? session = null, string? key = null) =>
        PasswordService.Handle(method, path, new Uri("https://localhost/api/v1/" + path), body ?? new(), null, key,
            session is null ? null : new Subject(null, null, null, "", PasswordSecurity.ParseBearer("Bearer " + session.AccessToken)));
    private async Task<PasswordSession> Register(string username, string password)
    {
        passwordNames.Add(PasswordSecurity.Digest(username.Trim().ToLowerInvariant()));
        var response = await PasswordCall("POST", "auth/register",
            new JsonObject { ["username"] = username, ["password"] = password, ["displayName"] = "Password fixture" });
        Assert.Equal(201, response.Status);
        var session = Assert.IsType<PasswordSession>(response.Body);
        passwordUsers.Add(session.UserId);
        return session;
    }
    private static string NewUsername() => "test-" + Guid.NewGuid().ToString("N")[..24];
    private static string NewPassword() => Convert.ToBase64String(RandomNumberGenerator.GetBytes(32));
    private async Task<object?> Scalar(string sql, params (string Name, object? Value)[] values)
    {
        await using var connection = new SqlConnection(migrationConnection);
        await connection.OpenAsync();
        using var command = new SqlCommand(sql, connection);
        foreach (var (name, value) in values) command.Parameters.AddWithValue("@" + name, value ?? DBNull.Value);
        return await command.ExecuteScalarAsync();
    }

    [SqlFact]
    public async Task PasswordRegistrationIsNormalHashOnlyAndSupportsRealLoginLogout()
    {
        var password = NewPassword();
        var username = NewUsername();
        var session = await Register(" " + username.ToUpperInvariant() + " ", password);
        Assert.Equal(username, session.Username);
        Assert.InRange(session.ExpiresAt, DateTime.UtcNow.AddMinutes(59), DateTime.UtcNow.AddMinutes(61));
        var me = Row(await PasswordCall("GET", "me", session: session));
        Assert.False(me.Flag("isPlatformAdmin"));
        Assert.Empty(Assert.IsType<List<Row>>(me["ownedClubs"]));
        Assert.Equal(1, Convert.ToInt32(await Scalar("""
            SELECT COUNT(*) FROM app.Users WHERE Id=@id AND AuthenticationKind='PASSWORD'
            AND Issuer IS NULL AND TenantId IS NULL AND EntraObjectId IS NULL
            """, ("id", session.UserId))));
        var stored = (string)(await Scalar("SELECT PasswordHash FROM app.PasswordCredentials WHERE UserId=@id", ("id", session.UserId)))!;
        Assert.True(stored != password);
        var storedToken = (byte[])(await Scalar("SELECT TokenHash FROM app.PasswordSessions WHERE UserId=@id", ("id", session.UserId)))!;
        Assert.True(CryptographicOperations.FixedTimeEquals(storedToken, PasswordSecurity.ParseBearer("Bearer " + session.AccessToken)));
        var login = await PasswordCall("POST", "auth/login", new JsonObject { ["username"] = username, ["password"] = password });
        var signedIn = Assert.IsType<PasswordSession>(login.Body);
        Assert.Equal(session.UserId, signedIn.UserId);
        Assert.Equal(204, (await PasswordCall("POST", "auth/logout", session: signedIn)).Status);
        Assert.Equal(401, (await Assert.ThrowsAsync<ApiException>(() => PasswordCall("GET", "me", session: signedIn))).Status);
    }
    [SqlFact]
    public async Task PasswordLockoutIsDurableAndUnknownWrongDisabledFailuresAreGeneric()
    {
        var password = NewPassword();
        var username = NewUsername();
        var session = await Register(username, password);
        var unknown = NewUsername();
        passwordNames.Add(PasswordSecurity.Digest(unknown));
        async Task<string> Failure(string name, string supplied) =>
            (await Assert.ThrowsAsync<ApiException>(() => PasswordCall("POST", "auth/login",
                new JsonObject { ["username"] = name, ["password"] = supplied }))).Code;
        Assert.Equal("INVALID_CREDENTIALS", await Failure(unknown, password));
        for (var i = 0; i < 5; i++) Assert.Equal("INVALID_CREDENTIALS", await Failure(username, NewPassword()));
        Assert.Equal("INVALID_CREDENTIALS", await Failure(username, password));
        Assert.Equal(1, Convert.ToInt32(await Scalar("""
            SELECT COUNT(*) FROM app.PasswordLoginAttempts WHERE UsernameDigest=@digest
            AND FailedCount=5 AND LockedUntil>SYSUTCDATETIME()
            """, ("digest", PasswordSecurity.Digest(username)))));
        await Exec("""
            UPDATE app.PasswordLoginAttempts SET LockedUntil=DATEADD(minute,-1,SYSUTCDATETIME()),
            WindowStartedAt=DATEADD(minute,-16,SYSUTCDATETIME()) WHERE UsernameDigest=@digest;
            UPDATE app.Users SET Status='DISABLED' WHERE Id=@id;
            """, ("digest", PasswordSecurity.Digest(username)), ("id", session.UserId));
        Assert.Equal("INVALID_CREDENTIALS", await Failure(username, password));
        Assert.Equal(403, (await Assert.ThrowsAsync<ApiException>(() => PasswordCall("GET", "me", session: session))).Status);
        Assert.Equal(204, (await PasswordCall("POST", "auth/logout", session: session)).Status);
    }
    [SqlFact]
    public async Task PasswordSessionsExpireAndReauthorizeAdminMutationReplays()
    {
        var session = await Register(NewUsername(), NewPassword());
        Assert.Equal(403, (await Assert.ThrowsAsync<ApiException>(() => PasswordCall("GET", "admin/users", session: session))).Status);
        await Exec("UPDATE app.Users SET IsPlatformAdmin=1 WHERE Id=@id", ("id", session.UserId));
        var body = new JsonObject
        {
            ["slug"] = "password-" + Guid.NewGuid().ToString("N"), ["name"] = "Password authorization fixture",
            ["kind"] = "BOX", ["city"] = "Madrid", ["country"] = "ES", ["timeZone"] = "Europe/Madrid", ["isListed"] = true
        };
        var key = Guid.NewGuid().ToString();
        var created = await PasswordCall("POST", "admin/clubs", body, session, key);
        Assert.Equal(201, created.Status);
        passwordClubs.Add(Row(created).Id());
        await Exec("UPDATE app.Users SET IsPlatformAdmin=0 WHERE Id=@id", ("id", session.UserId));
        Assert.Equal(403, (await Assert.ThrowsAsync<ApiException>(() =>
            PasswordCall("POST", "admin/clubs", body, session, key))).Status);
        await Exec("""
            DECLARE @now datetime2(7)=SYSUTCDATETIME();
            UPDATE app.PasswordSessions SET CreatedAt=DATEADD(hour,-2,@now),
            ExpiresAt=DATEADD(hour,-1,@now) WHERE UserId=@id
            """, ("id", session.UserId));
        Assert.Equal(401, (await Assert.ThrowsAsync<ApiException>(() => PasswordCall("GET", "me", session: session))).Status);
    }
    [SqlFact]
    public async Task PasswordAdmissionLimitsAreSharedBetweenServiceInstancesAndNeverUseForwardedHeaders()
    {
        var session = await Register(NewUsername(), NewPassword());
        var digest = PasswordSecurity.Digest("global");
        await Exec("""
            INSERT app.AuthRateLimitEvents(Id,BucketDigest,Operation,ExpiresAt)
            SELECT NEWID(),@digest,'login-global',DATEADD(minute,1,SYSUTCDATETIME())
            FROM (SELECT TOP (60) ROW_NUMBER() OVER(ORDER BY (SELECT NULL)) n FROM sys.all_objects) capacity
            """, ("digest", digest));
        var anotherInstance = ContractTests.Service(new ApiSettings
        {
            Enabled = true, AuthenticationMode = "password",
            SqlConnectionString = Environment.GetEnvironmentVariable("CLUBS_TEST_SQL_RUNTIME")
        });
        var error = await Assert.ThrowsAsync<ApiException>(() => anotherInstance.Handle("POST", "auth/login",
            new Uri("https://localhost/api/v1/auth/login"), new JsonObject { ["username"] = session.Username, ["password"] = NewPassword() },
            null, null, null));
        Assert.Equal(429, error.Status);
        Assert.Equal("RATE_LIMITED", error.Code);
    }

    [SqlFact]
    public async Task PublicVisibilityAndFreshActiveDatabaseRoleChecks()
    {
        Assert.Equal(200, (await Call("GET", $"clubs/{clubId}", null)).Status);
        await Exec("UPDATE app.Clubs SET Listed=0 WHERE Id=@id", ("id", clubId));
        Assert.Equal(404, (await Assert.ThrowsAsync<ApiException>(() => Call("GET", $"clubs/{clubId}", null))).Status);
        Assert.Equal(403, (await Assert.ThrowsAsync<ApiException>(() => Call("GET", "admin/users", MemberSubject))).Status);
        Assert.Equal(200, (await Call("GET", "admin/users", AdminSubject)).Status);
        await Exec("UPDATE app.Users SET Status='DISABLED' WHERE Id=@id", ("id", adminId));
        Assert.Equal("USER_DISABLED", (await Assert.ThrowsAsync<ApiException>(() => Call("GET", "admin/users", AdminSubject))).Code);
    }
    [SqlFact]
    public async Task MembershipApprovalFavouritesNullAndLeaveAreAtomic()
    {
        var membership = await Request(clubId);
        await Approve(clubId, membership);
        var me = await Call("GET", "me", MemberSubject);
        Assert.Equal(clubId, Row(me).Id("favouriteClubId"));
        await Call("PUT", "me/favourite-club", MemberSubject, new JsonObject { ["clubId"] = null }, me.ETag);
        var second = await Request(secondClubId);
        var approved = await Approve(secondClubId, second);
        Assert.Null(Row(await Call("GET", "me", MemberSubject))["favouriteClubId"]);
        await Call("DELETE", $"me/memberships/{secondClubId}", MemberSubject, etag: approved.ETag);
        var released = await Request(secondClubId, OtherSubject);
        Assert.Equal(201, released.Status);
    }
    [SqlFact]
    public async Task ConcurrentFirstApprovalsSelectExactlyOneFavourite()
    {
        var first = await Request(clubId);
        var second = await Request(secondClubId);
        await Task.WhenAll(Approve(clubId, first), Approve(secondClubId, second));
        var me = Row(await Call("GET", "me", MemberSubject));
        Assert.Contains(me.Id("favouriteClubId"), new[] { clubId, secondClubId });
        var memberships = Assert.IsType<List<Row>>(me["memberships"]);
        Assert.Equal(2, memberships.Count(membership => membership.Text("status") == "APPROVED"));
    }
    [SqlFact]
    public async Task TodayUsesFavouriteClubIanaLocalDateAndPublishedTracks()
    {
        await Approve(clubId, await Request(clubId));
        var date = DateOnly.FromDateTime(TimeZoneInfo.ConvertTimeFromUtc(DateTime.UtcNow,
            TimeZoneInfo.FindSystemTimeZoneById("Europe/Madrid"))).ToString("yyyy-MM-dd");
        var body = ContractTests.Wod(date);
        body["status"] = "PUBLISHED";
        await Call("POST", $"clubs/{clubId}/wods", AdminSubject, body, key: Guid.NewGuid().ToString());
        var today = Json(await Call("GET", "me/wods/today", MemberSubject));
        Assert.Equal(date, today.GetProperty("date").GetString());
        Assert.Equal("Europe/Madrid", today.GetProperty("timeZone").GetString());
        Assert.Single(today.GetProperty("wods").EnumerateArray());
    }
    [SqlFact]
    public async Task ConcurrentCanonicalUsernameReservationsHaveExactlyOneWinner()
    {
        async Task<int> Attempt(Subject subject, string username)
        {
            try { return (await Request(clubId, subject, username)).Status; }
            catch (ApiException ex) { return ex.Status; }
        }
        var results = await Task.WhenAll(Attempt(MemberSubject, "ＡＴＨＬＥＴＥ"), Attempt(OtherSubject, "athlete"));
        Assert.Equal(new[] { 201, 409 }, results.Order());
    }
    [SqlFact]
    public async Task SqlFilteredUniqueIndexesEnforceReservationsWithoutApplicationLock()
    {
        async Task<int> Insert(Guid user)
        {
            try
            {
                await Exec("""
                    INSERT app.Memberships(Id,ClubId,UserId,UsernameDisplay,UsernameNormalized)
                    VALUES(NEWID(),@club,@user,'same_name','same_name')
                    """, ("club", clubId), ("user", user));
                return 201;
            }
            catch (SqlException ex) when (ex.Number is 2601 or 2627) { return 409; }
        }
        Assert.Equal(new[] { 201, 409 }, (await Task.WhenAll(Insert(memberId), Insert(otherId))).Order());
    }
    [SqlFact]
    public async Task IdempotentReplayIsBodyBoundAndReauthorized()
    {
        var key = Guid.NewGuid().ToString();
        var body = new JsonObject { ["username"] = "athlete" };
        var path = $"clubs/{clubId}/membership-requests";
        var first = await Call("POST", path, MemberSubject, body, key: key);
        var replay = await Call("POST", path, MemberSubject, body, key: key);
        Assert.Equal(Json(first).GetProperty("id").GetGuid(), Json(replay).GetProperty("id").GetGuid());
        Assert.Equal("IDEMPOTENCY_CONFLICT", (await Assert.ThrowsAsync<ApiException>(() =>
            Call("POST", path, MemberSubject, new JsonObject { ["username"] = "different" }, key: key))).Code);
        await Exec("UPDATE app.Users SET Status='DISABLED' WHERE Id=@id", ("id", memberId));
        Assert.Equal("USER_DISABLED", (await Assert.ThrowsAsync<ApiException>(() =>
            Call("POST", path, MemberSubject, body, key: key))).Code);
    }
    [SqlFact]
    public async Task RejectionCooldownAndStaleIfMatchAreEnforced()
    {
        var request = await Request(clubId);
        var path = $"clubs/{clubId}/membership-requests/{Row(request).Id()}/reject";
        Assert.Equal(428, (await Assert.ThrowsAsync<ApiException>(() => Call("POST", path, AdminSubject, key: Guid.NewGuid().ToString()))).Status);
        Assert.Equal(412, (await Assert.ThrowsAsync<ApiException>(() =>
            Call("POST", path, AdminSubject, etag: "\"stale\"", key: Guid.NewGuid().ToString()))).Status);
        await Call("POST", path, AdminSubject, new JsonObject { ["reason"] = "Club capacity" }, request.ETag, Guid.NewGuid().ToString());
        Assert.Equal("COOLDOWN_ACTIVE", (await Assert.ThrowsAsync<ApiException>(() => Request(clubId))).Code);
    }
    [SqlFact]
    public async Task WodsEnforceClubBoundariesPublicationSchedulingAndConcurrency()
    {
        var membership = await Request(clubId);
        await Approve(clubId, membership);
        var created = await Call("POST", $"clubs/{clubId}/wods", AdminSubject, ContractTests.Wod(), key: Guid.NewGuid().ToString());
        var wodId = Row(created).Id();
        Assert.Equal(404, (await Assert.ThrowsAsync<ApiException>(() =>
            Call("GET", $"clubs/{clubId}/wods/{wodId}", MemberSubject))).Status);
        Assert.Equal(404, (await Assert.ThrowsAsync<ApiException>(() =>
            Call("GET", $"clubs/{secondClubId}/wods/{wodId}", AdminSubject))).Status);
        Assert.Equal(412, (await Assert.ThrowsAsync<ApiException>(() =>
            Call("PUT", $"clubs/{clubId}/wods/{wodId}", AdminSubject, ContractTests.Wod(), "\"stale\""))).Status);
        var published = await Call("POST", $"clubs/{clubId}/wods/{wodId}/publish", AdminSubject, etag: created.ETag, key: Guid.NewGuid().ToString());
        Assert.Equal("PUBLISHED", Row(await Call("GET", $"clubs/{clubId}/wods/{wodId}", MemberSubject)).Text("status"));
        var schedule = ContractTests.Wod();
        schedule["status"] = "SCHEDULED";
        schedule["publishAt"] = DateTime.UtcNow.AddHours(1).ToString("O");
        var scheduled = await Call("PUT", $"clubs/{clubId}/wods/{wodId}", AdminSubject, schedule, published.ETag);
        Assert.Equal(404, (await Assert.ThrowsAsync<ApiException>(() =>
            Call("GET", $"clubs/{clubId}/wods/{wodId}", MemberSubject))).Status);
        await Exec("UPDATE app.Wods SET PublishAtUtc=DATEADD(second,-1,SYSUTCDATETIME()) WHERE Id=@id", ("id", wodId));
        Assert.Equal("PUBLISHED", Row(await Call("GET", $"clubs/{clubId}/wods/{wodId}", MemberSubject)).Text("status"));
        Assert.Equal("SCHEDULED", Row(await Call("GET", $"clubs/{clubId}/wods/{wodId}", AdminSubject)).Text("status"));
        Assert.NotNull(scheduled.ETag);
    }
    [SqlFact]
    public async Task RevokedOwnerCannotReplaySuccessfulWrite()
    {
        await Exec("INSERT app.ClubOwners(ClubId,UserId,GrantedBy) VALUES(@club,@user,@admin)",
            ("club", clubId), ("user", memberId), ("admin", adminId));
        var path = $"clubs/{clubId}/wods";
        var key = Guid.NewGuid().ToString();
        await Call("POST", path, MemberSubject, ContractTests.Wod(), key: key);
        await Call("DELETE", $"admin/clubs/{clubId}/owners/{memberId}", AdminSubject);
        Assert.Equal(404, (await Assert.ThrowsAsync<ApiException>(() =>
            Call("POST", path, MemberSubject, ContractTests.Wod(), key: key))).Status);
    }
    [SqlFact]
    public async Task RuntimeCannotRunDdlRewriteAuditOrModifySuppression()
    {
        await using var connection = new SqlConnection(Environment.GetEnvironmentVariable("CLUBS_TEST_SQL_RUNTIME"));
        await connection.OpenAsync();
        foreach (var sql in new[]
        {
            "CREATE TABLE app.ForbiddenRuntimeDdl(Id int)",
            "UPDATE audit.Entries SET Action='tamper' WHERE 1=0",
            "DELETE audit.Entries WHERE 1=0",
            "DELETE app.IdentitySuppressions WHERE 1=0",
            "UPDATE app.SchemaVersions SET AppliedAt=SYSUTCDATETIME() WHERE 1=0"
        })
        {
            using var command = new SqlCommand(sql, connection);
            await Assert.ThrowsAsync<SqlException>(() => command.ExecuteNonQueryAsync());
        }
    }
    [SqlFact]
    public async Task ClubArchiveClearsFavouriteAndRejectsOwnerMutations()
    {
        await Approve(clubId, await Request(clubId));
        var club = await Call("GET", $"clubs/{clubId}", AdminSubject);
        await Call("PATCH", $"admin/clubs/{clubId}", AdminSubject, new JsonObject { ["status"] = "ARCHIVED" }, club.ETag);
        Assert.Null(Row(await Call("GET", "me", MemberSubject))["favouriteClubId"]);
        Assert.Equal(404, (await Assert.ThrowsAsync<ApiException>(() =>
            Call("POST", $"clubs/{clubId}/wods", AdminSubject, ContractTests.Wod(), key: Guid.NewGuid().ToString()))).Status);
    }
}
