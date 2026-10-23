using System.Security.Cryptography;
using System.Text;
using System.Text.Json;
using System.Text.Json.Nodes;

namespace OpenTraining.Clubs.Api;

public sealed partial class ClubsService(SqlStore store, ApiSettings settings, CursorCodec cursors, WorkoutValidator workouts,
    PasswordAuthentication? authentication = null)
{
    private static readonly string[] PrivacyPaths = ["me/privacy", "me/export"];
    private readonly PasswordAuthentication passwordAuthentication = authentication ?? new PasswordAuthentication(store, settings, new PasswordSecurity());
    public async Task<ApiResult> Handle(string method, string path, Uri url, JsonObject body, string? ifMatch,
        string? idempotencyKey, Subject? subject)
    {
        if (path == "meta" && method == "GET")
        {
            var metadata = new Dictionary<string, object>
            {
                ["apiVersion"] = "1", ["minimumAppVersion"] = 1,
                ["features"] = new { clubs = settings.PasswordConfigured || settings.IdentityConfigured }
            };
            if (BuildIdentity.Id is string buildId) metadata["buildId"] = buildId;
            return new ApiResult(200, metadata);
        }
        if (path.StartsWith("auth/", StringComparison.Ordinal))
            return await passwordAuthentication.Handle(method, path, body, subject);
        var parts = path.Split('/');
        var query = ParseQuery(url);
        if (method == "GET" && path == "clubs")
        {
            await using var db = await store.Open(false);
            var result = await ClubList(db, query, null);
            await db.Commit();
            return result;
        }
        var publicDetail = method == "GET" && parts.Length == 2 && parts[0] == "clubs" && subject is null;
        if (publicDetail)
        {
            await using var db = await store.Open(false);
            var club = await db.One($"SELECT {Projections.Club} FROM app.Clubs WHERE Id=@id AND Listed=1 AND Status='ACTIVE'",
                ("id", Input.GuidValue(parts[1])));
            await db.Commit();
            return Versioned(200, club);
        }
        if (subject is null) throw new ApiException(401, "AUTHENTICATION_REQUIRED");
        if (PrivacyPaths.Contains(path) || (path == "me" && method == "DELETE"))
        {
            if (subject.SessionHash is not null)
            {
                await using var privacySession = await store.Open(true);
                await PasswordAuthentication.SessionUser(privacySession, subject.SessionHash, true);
                await privacySession.Commit();
            }
            throw new ApiException(503, "PRIVACY_NOT_CONFIGURED");
        }
        await using var session = await store.Open(true);
        var actor = await Actor(session, subject, method == "GET" && path == "me");
        await AuthorizeRoute(session, actor, parts, method);
        if (parts.Contains("owner-invites") || parts.Contains("logo-upload"))
            throw new ApiException(503, parts.Contains("logo-upload") ? "LOGO_STORAGE_NOT_CONFIGURED" : "INVITES_NOT_CONFIGURED");
        var operation = method + ":" + path;
        var requestHash = Wire.Hash(Canonical(body) + "\n" + ifMatch);
        Guid key = default;
        if (method == "POST")
        {
            key = Input.GuidValue(idempotencyKey);
            var receipt = (await session.Query("""
                SELECT RequestHash requestHash, StatusCode statusCode, ResponseJson responseJson, ETag etag
                FROM app.IdempotencyReceipts WHERE Environment=@environment AND ActorId=@actor
                AND Operation=@operation AND [Key]=@key AND ExpiresAt>SYSUTCDATETIME()
                """, ("environment", settings.EnvironmentName), ("actor", actor.Id()), ("operation", operation), ("key", key))).SingleOrDefault();
            if (receipt is not null)
            {
                if (receipt.Text("requestHash") != requestHash) throw new ApiException(409, "IDEMPOTENCY_CONFLICT");
                await session.Commit();
                return new ApiResult((int)receipt["statusCode"]!, JsonNode.Parse(receipt.Text("responseJson")), receipt["etag"] as string);
            }
            await session.Execute("""
                DELETE FROM app.IdempotencyReceipts WHERE Environment=@environment AND ActorId=@actor
                AND Operation=@operation AND [Key]=@key AND ExpiresAt<=SYSUTCDATETIME()
                """, ("environment", settings.EnvironmentName), ("actor", actor.Id()), ("operation", operation), ("key", key));
        }
        var resultValue = await Dispatch(session, actor, method, parts, query, body, ifMatch);
        if (method != "GET")
        {
            var entityId = parts.LastOrDefault(segment => Guid.TryParse(segment, out _)) ??
                (resultValue.Body is Row row && row.ContainsKey("id") ? row.Id().ToString() : actor.Id().ToString());
            Guid? clubId = null;
            if (parts[0] == "clubs" && parts.Length > 1) clubId = Input.GuidValue(parts[1]);
            if (parts.Length > 2 && parts[0] == "admin" && parts[1] == "clubs") clubId = Input.GuidValue(parts[2]);
            await session.Execute("""
                INSERT audit.Entries(Id,ClubId,ActorAuditId,Action,EntityType,EntityId,ChangedFields,OccurredAt)
                VALUES(NEWID(),@club,@actor,@action,@entity,@id,@fields,SYSUTCDATETIME())
                """, ("club", clubId), ("actor", actor.Id("auditId")), ("action", AuditAction(method, parts)),
                ("entity", parts[0] == "admin" ? parts.ElementAtOrDefault(1) ?? "self" : parts[0]),
                ("id", entityId), ("fields", JsonSerializer.Serialize(body.Select(pair => pair.Key).Order().ToArray())));
        }
        if (method == "POST")
            await session.Execute("""
                INSERT app.IdempotencyReceipts(Environment,ActorId,Operation,[Key],RequestHash,StatusCode,ResponseJson,ETag,ExpiresAt)
                VALUES(@environment,@actor,@operation,@key,@hash,@status,@response,@etag,DATEADD(hour,24,SYSUTCDATETIME()))
                """, ("environment", settings.EnvironmentName), ("actor", actor.Id()), ("operation", operation),
                ("key", key), ("hash", requestHash), ("status", resultValue.Status),
                ("response", JsonSerializer.Serialize(resultValue.Body, Wire.Json)), ("etag", resultValue.ETag));
        await session.Commit();
        return resultValue;
    }

    private static string AuditAction(string method, string[] parts) =>
        method + ":" + string.Join("/", parts.Select(part => Guid.TryParse(part, out _) ? "{id}" : part));
    private static string Canonical(JsonNode? node) => node switch
    {
        JsonObject obj => "{" + string.Join(",", obj.OrderBy(pair => pair.Key, StringComparer.Ordinal)
            .Select(pair => JsonSerializer.Serialize(pair.Key) + ":" + Canonical(pair.Value))) + "}",
        JsonArray array => "[" + string.Join(",", array.Select(Canonical)) + "]",
        _ => node?.ToJsonString() ?? "null"
    };
    private static Dictionary<string, string> ParseQuery(Uri url)
    {
        var result = new Dictionary<string, string>(StringComparer.Ordinal);
        foreach (var item in url.Query.TrimStart('?').Split('&', StringSplitOptions.RemoveEmptyEntries))
        {
            var pair = item.Split('=', 2);
            var name = Uri.UnescapeDataString(pair[0].Replace('+', ' '));
            var value = pair.Length == 2 ? Uri.UnescapeDataString(pair[1].Replace('+', ' ')) : "";
            if (result.ContainsKey(name) || value.Length > (name is "cursor" or "delta" ? 2048 : 100))
                throw new ApiException(400, "VALIDATION_FAILED");
            result[name] = value;
        }
        return result;
    }
    private async Task<Row> Actor(SqlSession db, Subject subject, bool provision)
    {
        if (subject.SessionHash is not null)
            return await PasswordAuthentication.SessionUser(db, subject.SessionHash, false);
        var actor = (await db.Query($"""
            SELECT {Projections.User}, ActorAuditId auditId FROM app.Users
            WHERE Issuer=@issuer AND TenantId=@tenant AND EntraObjectId=@oid
            """, ("issuer", subject.Issuer), ("tenant", subject.TenantId), ("oid", subject.ObjectId))).SingleOrDefault();
        if (actor is null && provision)
        {
            byte[] secret;
            try
            {
                secret = Convert.FromBase64String(settings.SubjectDigestKey ?? "");
                if (secret.Length < 32) throw new FormatException();
            }
            catch (FormatException) { throw new ApiException(503, "JIT_NOT_CONFIGURED"); }
            var digest = HMACSHA256.HashData(secret, Encoding.UTF8.GetBytes(subject.Issuer + "\n" + subject.ObjectId));
            if (await db.Scalar("SELECT 1 FROM app.IdentitySuppressions WHERE Issuer=@issuer AND SubjectDigest=@digest",
                ("issuer", subject.Issuer), ("digest", digest)) is not null)
                throw new ApiException(403, "USER_DISABLED");
            var id = Guid.NewGuid();
            await db.Execute("""
                INSERT app.Users(Id,Issuer,TenantId,EntraObjectId,DisplayName) VALUES(@id,@issuer,@tenant,@oid,@name)
                """, ("id", id), ("issuer", subject.Issuer), ("tenant", subject.TenantId), ("oid", subject.ObjectId),
                ("name", subject.DisplayName));
            actor = await db.One($"SELECT {Projections.User}, ActorAuditId auditId FROM app.Users WHERE Id=@id", ("id", id));
            await db.Execute("""
                INSERT audit.Entries(Id,ActorAuditId,Action,EntityType,EntityId,ChangedFields)
                VALUES(NEWID(),@actor,'JIT_PROVISION','users',@id,N'[]')
                """, ("actor", actor.Id("auditId")), ("id", id.ToString()));
        }
        if (actor is null) throw new ApiException(403, "USER_NOT_PROVISIONED");
        if (actor.Text("status") != "ACTIVE") throw new ApiException(403, "USER_DISABLED");
        return actor;
    }
    private static async Task AuthorizeRoute(SqlSession db, Row actor, string[] parts, string method)
    {
        if (parts[0] == "admin")
        {
            if (!actor.Flag("isPlatformAdmin")) throw new ApiException(403, "FORBIDDEN");
            if (parts.Length >= 4 && parts[1] == "clubs" && parts[3] == "owners" && method == "POST")
                await db.One("SELECT Id id FROM app.Clubs WHERE Id=@id AND Status='ACTIVE'", ("id", Input.GuidValue(parts[2])));
            return;
        }
        if (parts[0] != "clubs" || parts.Length < 2) return;
        var clubId = Input.GuidValue(parts[1]);
        var club = await db.One("SELECT Id id, Status status, Listed listed FROM app.Clubs WHERE Id=@id", ("id", clubId));
        var owner = actor.Flag("isPlatformAdmin") || await db.Scalar(
            "SELECT 1 FROM app.ClubOwners WHERE ClubId=@club AND UserId=@user", ("club", clubId), ("user", actor.Id())) is not null;
        var approved = await db.Scalar("""
            SELECT 1 FROM app.Memberships WHERE ClubId=@club AND UserId=@user AND Status='APPROVED'
            """, ("club", clubId), ("user", actor.Id())) is not null;
        if (parts.Length == 2 && method == "GET")
        {
            if (club.Text("status") == "ARCHIVED" ? !owner : !club.Flag("listed") && !owner && !approved)
                throw new ApiException(404, "NOT_FOUND");
            return;
        }
        if (club.Text("status") != "ACTIVE") throw new ApiException(404, "NOT_FOUND");
        var join = parts.Length == 3 &&
            ((parts[2] == "membership-requests" && method == "POST") || parts[2] == "username-availability");
        if (join)
        {
            if (!club.Flag("listed") && !owner && !approved) throw new ApiException(404, "NOT_FOUND");
            return;
        }
        var wodRead = parts.Length >= 3 && parts[2] == "wods" && method == "GET";
        if (wodRead)
        {
            if (!owner && !approved) throw new ApiException(403, "NOT_A_MEMBER");
            return;
        }
        if (!owner) throw new ApiException(404, "NOT_FOUND");
    }
    private async Task<ApiResult> Dispatch(SqlSession db, Row actor, string method, string[] p,
        Dictionary<string, string> query, JsonObject body, string? ifMatch)
    {
        if (p[0] == "admin") return await Admin(db, actor, method, p, query, body, ifMatch);
        if (p[0] == "me") return await Self(db, actor, method, p, query, body, ifMatch);
        if (p[0] != "clubs" || p.Length < 2) throw new ApiException(404, "NOT_FOUND");
        var clubId = Input.GuidValue(p[1]);
        if (p.Length == 2)
        {
            if (method == "PATCH") return await EditClub(db, clubId, body, ifMatch, false);
            if (method == "GET")
            {
                var club = await db.One($"SELECT {Projections.Club} FROM app.Clubs WHERE Id=@id", ("id", clubId));
                club["membership"] = (await db.Query($"SELECT {Projections.Membership} FROM app.Memberships m WHERE m.ClubId=@club AND m.UserId=@user ORDER BY m.RequestedAt DESC",
                    ("club", clubId), ("user", actor.Id()))).FirstOrDefault();
                return Versioned(200, club);
            }
        }
        if (p.Length >= 3 && p[2] == "wods") return await Wods(db, actor, method, p, query, body, ifMatch, clubId);
        return await Memberships(db, actor, method, p, query, body, ifMatch, clubId);
    }
    private async Task<Row> Me(SqlSession db, Guid id)
    {
        var me = await db.One($"SELECT {Projections.User} FROM app.Users WHERE Id=@id AND Status<>'DELETING'", ("id", id));
        me["memberships"] = await db.Query($"""
            SELECT {Projections.Membership} FROM app.Memberships m
            JOIN app.Clubs c ON c.Id=m.ClubId WHERE m.UserId=@id AND c.Status='ACTIVE' ORDER BY m.RequestedAt,m.Id
            """, ("id", id));
        me["ownedClubs"] = await db.Query($"SELECT {Projections.Club} FROM app.Clubs WHERE Id IN (SELECT ClubId FROM app.ClubOwners WHERE UserId=@id) ORDER BY Name,Id", ("id", id));
        return me;
    }
    private static ApiResult Versioned(int status, Row row) => new(status, row, $"\"{row.Text("version")}\"");
    private (int Limit, int Offset, string Binding) Paging(Dictionary<string, string> query, string scope)
    {
        var limit = 25;
        if (query.TryGetValue("limit", out var raw) && (!int.TryParse(raw, out limit) || limit is < 1 or > 100))
            throw new ApiException(400, "VALIDATION_FAILED");
        var binding = settings.EnvironmentName + "\n" + scope + "\n" +
            string.Join("&", query.Where(pair => pair.Key != "cursor").OrderBy(pair => pair.Key).Select(pair => pair.Key + "=" + pair.Value));
        return (limit, cursors.Decode(query.GetValueOrDefault("cursor"), binding), binding);
    }
    private object Page(List<Row> rows, (int Limit, int Offset, string Binding) page)
    {
        var more = rows.Count > page.Limit;
        return new { items = rows.Take(page.Limit), nextCursor = more ? cursors.Encode(page.Binding, page.Offset + page.Limit) : null };
    }
    private async Task<ApiResult> ClubList(SqlSession db, Dictionary<string, string> query, Row? actor)
    {
        var paging = Paging(query, actor is null ? "public:clubs" : actor.Id() + ":admin:clubs");
        var rows = await db.Query($"""
            SELECT {Projections.Club} FROM app.Clubs WHERE (@admin=1 OR (Listed=1 AND Status='ACTIVE'))
            AND (@query='' OR CHARINDEX(@query,Name)>0 OR CHARINDEX(@query,City)>0)
            AND (@city='' OR City=@city) ORDER BY Name,Id OFFSET @offset ROWS FETCH NEXT @count ROWS ONLY
            """, ("admin", actor is not null), ("query", query.GetValueOrDefault("query") ?? ""),
            ("city", query.GetValueOrDefault("city") ?? ""), ("offset", paging.Offset), ("count", paging.Limit + 1));
        return new ApiResult(200, Page(rows, paging));
    }
}
