using System.Text.Json.Nodes;

namespace OpenTraining.Clubs.Api;

public sealed partial class ClubsService
{
    private async Task<ApiResult> Admin(SqlSession db, Row actor, string method, string[] p,
        Dictionary<string, string> query, JsonObject body, string? ifMatch)
    {
        if (p.Length < 2) throw new ApiException(404, "NOT_FOUND");
        if (p[1] == "clubs" && p.Length == 2)
        {
            if (method == "GET") return await ClubList(db, query, actor);
            if (method == "POST")
            {
                Input.Club(body, true, true);
                var id = Guid.NewGuid();
                await db.Execute("""
                    INSERT app.Clubs(Id,Slug,Name,Kind,City,Country,Description,IanaTimeZone,Listed,RejectionCooldownDays)
                    VALUES(@id,@slug,@name,@kind,@city,@country,@description,@zone,@listed,@cooldown)
                    """, ("id", id), ("slug", Input.Text(body, "slug", 80)), ("name", Input.Text(body, "name", 120)),
                    ("kind", Input.Text(body, "kind", 30)), ("city", Input.Text(body, "city", 100, false)),
                    ("country", Input.Text(body, "country", 2)), ("description", body["description"]?.GetValue<string>() ?? ""),
                    ("zone", Input.Text(body, "timeZone", 100)), ("listed", Input.Boolean(body, "isListed")),
                    ("cooldown", body["cooldownDays"]?.GetValue<int>() ?? 7));
                return Versioned(201, await db.One($"SELECT {Projections.Club} FROM app.Clubs WHERE Id=@id", ("id", id)));
            }
        }
        if (p[1] == "clubs" && p.Length >= 3)
        {
            var clubId = Input.GuidValue(p[2]);
            if (p.Length == 3 && method == "PATCH") return await EditClub(db, clubId, body, ifMatch, true);
            if (p.Length >= 4 && p[3] == "owners")
            {
                await db.One("SELECT Id id FROM app.Clubs WHERE Id=@id", ("id", clubId));
                if (p.Length == 4 && method == "GET")
                {
                    var paging = Paging(query, actor.Id() + ":owners:" + clubId);
                    var rows = await db.Query("""
                        SELECT clubId,userId,status,inviteId,emailMasked,version,expiresAt FROM
                        (
                          SELECT o.ClubId clubId,o.UserId userId,'GRANTED' status,CAST(NULL AS uniqueidentifier) inviteId,
                            CAST(NULL AS nvarchar(254)) emailMasked,CAST(NULL AS binary(8)) version,
                            CAST(NULL AS datetime2) expiresAt,o.UserId sortId
                          FROM app.ClubOwners o WHERE o.ClubId=@club
                          UNION ALL
                          SELECT i.ClubId,NULL,CASE WHEN i.Status='QUEUED' THEN 'INVITE_QUEUED' ELSE i.Status END,
                            i.Id,NULL,i.Version,i.ExpiresAt,i.Id
                          FROM app.OwnerInvites i WHERE i.ClubId=@club
                        ) grants
                        ORDER BY sortId OFFSET @offset ROWS FETCH NEXT @count ROWS ONLY
                        """, ("club", clubId), ("offset", paging.Offset), ("count", paging.Limit + 1));
                    return new ApiResult(200, Page(rows, paging));
                }
                if (p.Length == 4 && method == "POST")
                {
                    Input.Fields(body, "email");
                    var email = Input.Text(body, "email", 254).Trim().ToLowerInvariant();
                    var targets = await db.Query("""
                        SELECT Id id FROM app.Users WHERE EmailNormalized=@email AND EmailVerifiedAssurance=1 AND Status='ACTIVE'
                        """, ("email", email));
                    if (targets.Count > 1) throw new ApiException(409, "AMBIGUOUS_VERIFIED_EMAIL");
                    var target = targets.SingleOrDefault();
                    if (target is null) throw new ApiException(503, "INVITES_NOT_CONFIGURED");
                    await db.Execute("""
                        IF NOT EXISTS(SELECT 1 FROM app.ClubOwners WHERE ClubId=@club AND UserId=@user)
                        INSERT app.ClubOwners(ClubId,UserId,GrantedBy) VALUES(@club,@user,@actor)
                        """, ("club", clubId), ("user", target.Id()), ("actor", actor.Id()));
                    return new ApiResult(201, new { clubId, userId = target.Id(), status = "GRANTED" });
                }
                if (p.Length == 5 && method == "DELETE")
                {
                    var removed = await db.Execute("DELETE app.ClubOwners WHERE ClubId=@club AND UserId=@user",
                        ("club", clubId), ("user", Input.GuidValue(p[4])));
                    if (removed == 0) throw new ApiException(404, "NOT_FOUND");
                    return new ApiResult(204);
                }
            }
        }
        if (p[1] == "users" && p.Length == 2 && method == "GET")
        {
            var paging = Paging(query, actor.Id() + ":users");
            var rows = await db.Query($"""
                SELECT {Projections.User} FROM app.Users WHERE Status<>'DELETING'
                AND (@query='' OR CHARINDEX(@query,DisplayName)>0 OR CHARINDEX(@query,Email)>0)
                ORDER BY CreatedAt,Id OFFSET @offset ROWS FETCH NEXT @count ROWS ONLY
                """, ("query", query.GetValueOrDefault("query") ?? ""), ("offset", paging.Offset), ("count", paging.Limit + 1));
            return new ApiResult(200, Page(rows, paging));
        }
        if (p[1] == "users" && p.Length == 3)
        {
            var id = Input.GuidValue(p[2]);
            if (method == "GET") return new ApiResult(200, await Me(db, id));
            if (method == "PATCH")
            {
                Input.Fields(body, "status", "isPlatformAdmin");
                if (body.Count == 0) throw new ApiException(400, "VALIDATION_FAILED");
                var user = await db.One($"SELECT {Projections.User} FROM app.Users WHERE Id=@id AND Status<>'DELETING'", ("id", id));
                Wire.Match(ifMatch, user["version"]);
                var status = body.ContainsKey("status") ? Input.Text(body, "status", 20) : user.Text("status");
                if (status is not ("ACTIVE" or "DISABLED")) throw new ApiException(400, "VALIDATION_FAILED");
                var admin = body.ContainsKey("isPlatformAdmin") ? Input.Boolean(body, "isPlatformAdmin") : user.Flag("isPlatformAdmin");
                if (user.Flag("isPlatformAdmin") && user.Text("status") == "ACTIVE" && (!admin || status != "ACTIVE") &&
                    (int)(await db.Scalar("SELECT COUNT(*) FROM app.Users WHERE Status='ACTIVE' AND IsPlatformAdmin=1"))! <= 1)
                    throw new ApiException(409, "LAST_ADMIN");
                await db.Execute("""
                    UPDATE app.Users SET Status=@status,IsPlatformAdmin=@admin,UpdatedAt=SYSUTCDATETIME() WHERE Id=@id
                    """, ("status", status), ("admin", admin), ("id", id));
                return Versioned(200, await db.One($"SELECT {Projections.User} FROM app.Users WHERE Id=@id", ("id", id)));
            }
        }
        if (p[1] == "audit" && p.Length == 2 && method == "GET")
        {
            var paging = Paging(query, actor.Id() + ":audit");
            Guid? club = query.TryGetValue("clubId", out var c) ? Input.GuidValue(c) : null;
            Guid? auditActor = query.TryGetValue("actor", out var a) ? Input.GuidValue(a) : null;
            DateTime? from = ParseInstant(query.GetValueOrDefault("from"));
            DateTime? to = ParseInstant(query.GetValueOrDefault("to"));
            var rows = await db.Query("""
                SELECT Id id,ClubId clubId,CONVERT(varchar(36),ActorAuditId) actorUserId,Action action,
                EntityType entityType,EntityId entityId,OccurredAt at,ChangedFields details
                FROM audit.Entries WHERE (@club IS NULL OR ClubId=@club) AND (@actor IS NULL OR ActorAuditId=@actor)
                AND (@from IS NULL OR OccurredAt>=@from) AND (@to IS NULL OR OccurredAt<=@to)
                ORDER BY OccurredAt DESC,Id OFFSET @offset ROWS FETCH NEXT @count ROWS ONLY
                """, ("club", club), ("actor", auditActor), ("from", from), ("to", to),
                ("offset", paging.Offset), ("count", paging.Limit + 1));
            foreach (var row in rows) row["details"] = new { changedFields = JsonNode.Parse(row.Text("details")) };
            return new ApiResult(200, Page(rows, paging));
        }
        throw new ApiException(404, "NOT_FOUND");
    }

    private async Task<ApiResult> EditClub(SqlSession db, Guid id, JsonObject body, string? ifMatch, bool admin)
    {
        Input.Club(body, false, admin);
        var club = await db.One($"SELECT {Projections.Club} FROM app.Clubs WHERE Id=@id", ("id", id));
        if (!admin && club.Text("status") != "ACTIVE") throw new ApiException(404, "NOT_FOUND");
        Wire.Match(ifMatch, club["version"]);
        var columns = new Dictionary<string, string>
        {
            ["name"] = "Name", ["kind"] = "Kind", ["city"] = "City", ["country"] = "Country", ["description"] = "Description",
            ["timeZone"] = "IanaTimeZone", ["isListed"] = "Listed", ["cooldownDays"] = "RejectionCooldownDays",
            ["status"] = "Status", ["logoBlobId"] = "LogoBlobKey"
        };
        var parameters = new List<(string Name, object? Value)> { ("id", id) };
        foreach (var pair in body)
            parameters.Add((pair.Key, pair.Value is JsonValue value ? value.GetValueKind() switch
            {
                System.Text.Json.JsonValueKind.String => value.GetValue<string>(),
                System.Text.Json.JsonValueKind.True or System.Text.Json.JsonValueKind.False => value.GetValue<bool>(),
                System.Text.Json.JsonValueKind.Number => value.GetValue<int>(),
                _ => null
            } : null));
        await db.Execute("UPDATE app.Clubs SET " + string.Join(",", body.Select(pair => columns[pair.Key] + "=@" + pair.Key)) +
            ",UpdatedAt=SYSUTCDATETIME() WHERE Id=@id", parameters.ToArray());
        if (body["status"]?.GetValue<string>() == "ARCHIVED")
        {
            await db.Execute("UPDATE app.Users SET FavouriteClubId=NULL,UpdatedAt=SYSUTCDATETIME() WHERE FavouriteClubId=@id", ("id", id));
            await db.Execute("""
                INSERT app.ChangeLog(ClubId,EntityId,Kind,Version,IsDeleted)
                SELECT ClubId,Id,'WOD',Version,1 FROM app.Wods WHERE ClubId=@id
                """, ("id", id));
        }
        return Versioned(200, await db.One($"SELECT {Projections.Club} FROM app.Clubs WHERE Id=@id", ("id", id)));
    }

    private static DateTime? ParseInstant(string? value)
    {
        if (value is null) return null;
        if (!DateTimeOffset.TryParse(value, System.Globalization.CultureInfo.InvariantCulture,
            System.Globalization.DateTimeStyles.None, out var instant) || !value.EndsWith('Z'))
            throw new ApiException(400, "VALIDATION_FAILED");
        return instant.UtcDateTime;
    }
}
