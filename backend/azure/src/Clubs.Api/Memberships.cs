using System.Text.Json.Nodes;

namespace OpenTraining.Clubs.Api;

public sealed partial class ClubsService
{
    private async Task<ApiResult> Memberships(SqlSession db, Row actor, string method, string[] p,
        Dictionary<string, string> query, JsonObject body, string? ifMatch, Guid clubId)
    {
        if (p.Length < 3) throw new ApiException(404, "NOT_FOUND");
        if (p.Length == 3 && p[2] == "username-availability" && method == "GET")
        {
            await RateLimit(db, actor.Id(), "availability", 60, 60);
            string username;
            try { username = Input.Username(query.GetValueOrDefault("username") ?? ""); }
            catch (ApiException) { return new ApiResult(200, new { status = "INVALID", reason = "INVALID_USERNAME" }); }
            var exists = await db.Scalar("""
                SELECT 1 FROM app.Memberships WHERE ClubId=@club AND UsernameNormalized=@username AND Status IN('PENDING','APPROVED')
                """, ("club", clubId), ("username", username));
            return new ApiResult(200, new { status = exists is null ? "AVAILABLE" : "TAKEN" });
        }
        if (p.Length == 3 && p[2] == "membership-requests" && method == "POST")
        {
            Input.Fields(body, "username", "message");
            var username = Input.Username(Input.Text(body, "username", 100));
            var message = body["message"] is null ? null : Input.Text(body, "message", 1000, false);
            if (await db.Scalar("SELECT 1 FROM app.Memberships WHERE ClubId=@club AND UserId=@user AND Status IN('PENDING','APPROVED')",
                ("club", clubId), ("user", actor.Id())) is not null)
                throw new ApiException(409, "ACTIVE_MEMBERSHIP_EXISTS");
            if (await db.Scalar("SELECT 1 FROM app.Memberships WHERE ClubId=@club AND UserId=@user AND Status='REJECTED' AND ReapplyAfter>SYSUTCDATETIME()",
                ("club", clubId), ("user", actor.Id())) is not null)
                throw new ApiException(409, "COOLDOWN_ACTIVE");
            if (await db.Scalar("SELECT 1 FROM app.Memberships WHERE ClubId=@club AND UsernameNormalized=@username AND Status IN('PENDING','APPROVED')",
                ("club", clubId), ("username", username)) is not null)
                throw new ApiException(409, "USERNAME_TAKEN");
            if ((int)(await db.Scalar("SELECT COUNT(*) FROM app.Memberships WHERE UserId=@user AND RequestedAt>DATEADD(hour,-24,SYSUTCDATETIME())",
                ("user", actor.Id())))! >= 10) throw new ApiException(429, "RATE_LIMITED");
            var id = Guid.NewGuid();
            await db.Execute("""
                INSERT app.Memberships(Id,ClubId,UserId,UsernameDisplay,UsernameNormalized,Message)
                VALUES(@id,@club,@user,@display,@username,@message)
                """, ("id", id), ("club", clubId), ("user", actor.Id()), ("display", Input.Text(body, "username", 100).Trim()),
                ("username", username), ("message", message));
            await TouchUser(db, actor.Id());
            return Versioned(201, await Membership(db, id, clubId));
        }
        if (p.Length == 3 && method == "GET" && p[2] is "members" or "membership-requests")
        {
            var status = p[2] == "members" ? "APPROVED" : query.GetValueOrDefault("status") ?? "PENDING";
            if (!new[] { "PENDING", "APPROVED", "REJECTED", "LEFT", "REMOVED" }.Contains(status))
                throw new ApiException(400, "VALIDATION_FAILED");
            var paging = Paging(query, actor.Id() + ":" + clubId + ":" + p[2] + ":" + status);
            var rows = await db.Query($"""
                SELECT {Projections.Membership},u.DisplayName displayName,CAST(NULL AS nvarchar(254)) emailMasked
                FROM app.Memberships m JOIN app.Users u ON u.Id=m.UserId
                WHERE m.ClubId=@club AND m.Status=@status AND (@query='' OR CHARINDEX(@query,m.UsernameNormalized)>0 OR CHARINDEX(@query,u.DisplayName)>0)
                ORDER BY m.RequestedAt,m.Id OFFSET @offset ROWS FETCH NEXT @count ROWS ONLY
                """, ("club", clubId), ("status", status), ("query", query.GetValueOrDefault("query") ?? ""),
                ("offset", paging.Offset), ("count", paging.Limit + 1));
            return new ApiResult(200, Page(rows, paging));
        }
        if (p.Length == 5 && p[2] == "membership-requests" && method == "POST" && p[4] is "approve" or "reject")
        {
            Input.Fields(body, p[4] == "reject" ? ["reason"] : []);
            var membership = await Membership(db, Input.GuidValue(p[3]), clubId);
            Wire.Match(ifMatch, membership["version"]);
            if (membership.Text("status") != "PENDING") throw new ApiException(409, "INVALID_TRANSITION");
            var user = await db.One("SELECT Id id,Status status FROM app.Users WHERE Id=@id", ("id", membership.Id("userId")));
            if (user.Text("status") != "ACTIVE") throw new ApiException(409, "USER_DISABLED");
            var approve = p[4] == "approve";
            var reason = body["reason"] is null ? null : Input.Text(body, "reason", 1000, false);
            await db.Execute("""
                UPDATE app.Memberships SET Status=@status,DecidedAt=SYSUTCDATETIME(),DecidedBy=@actor,
                RejectionReason=@reason,ReapplyAfter=CASE WHEN @status='REJECTED' THEN
                DATEADD(day,(SELECT RejectionCooldownDays FROM app.Clubs WHERE Id=@club),SYSUTCDATETIME()) ELSE NULL END,
                UpdatedAt=SYSUTCDATETIME() WHERE Id=@id AND ClubId=@club
                """, ("id", membership.Id()), ("club", clubId), ("actor", actor.Id()),
                ("status", approve ? "APPROVED" : "REJECTED"), ("reason", reason));
            if (approve)
                await db.Execute("""
                    UPDATE app.Users SET FavouriteClubId=CASE WHEN HasEverApproved=0 THEN @club ELSE FavouriteClubId END,
                    HasEverApproved=1,UpdatedAt=SYSUTCDATETIME() WHERE Id=@user
                    """, ("club", clubId), ("user", membership.Id("userId")));
            else await TouchUser(db, membership.Id("userId"));
            return Versioned(200, await Membership(db, membership.Id(), clubId));
        }
        if (p.Length == 4 && p[2] == "members" && method == "DELETE")
        {
            var userId = Input.GuidValue(p[3]);
            var membership = await db.One($"""
                SELECT {Projections.Membership} FROM app.Memberships m WHERE m.ClubId=@club AND m.UserId=@user AND m.Status='APPROVED'
                """, ("club", clubId), ("user", userId));
            Wire.Match(ifMatch, membership["version"]);
            await EndMembership(db, membership.Id(), userId, clubId, "REMOVED", actor.Id());
            return new ApiResult(204);
        }
        throw new ApiException(404, "NOT_FOUND");
    }
    private static Task<Row> Membership(SqlSession db, Guid id, Guid clubId) =>
        db.One($"SELECT {Projections.Membership} FROM app.Memberships m WHERE m.Id=@id AND m.ClubId=@club",
            ("id", id), ("club", clubId));
    private static Task<int> TouchUser(SqlSession db, Guid id) =>
        db.Execute("UPDATE app.Users SET UpdatedAt=SYSUTCDATETIME() WHERE Id=@id", ("id", id));
    private static async Task EndMembership(SqlSession db, Guid id, Guid userId, Guid clubId, string status, Guid actor)
    {
        await db.Execute("""
            UPDATE app.Memberships SET Status=@status,DecidedAt=SYSUTCDATETIME(),DecidedBy=@actor,UpdatedAt=SYSUTCDATETIME() WHERE Id=@id;
            UPDATE app.Users SET FavouriteClubId=CASE WHEN FavouriteClubId=@club THEN NULL ELSE FavouriteClubId END,
            UpdatedAt=SYSUTCDATETIME() WHERE Id=@user
            """, ("status", status), ("actor", actor), ("id", id), ("club", clubId), ("user", userId));
    }
    private static async Task RateLimit(SqlSession db, Guid actor, string operation, int limit, int seconds)
    {
        if ((int)(await db.Scalar("""
            SELECT COUNT(*) FROM app.RateLimits WHERE UserId=@user AND Operation=@operation
            AND OccurredAt>DATEADD(second,-@seconds,SYSUTCDATETIME())
            """, ("user", actor), ("operation", operation), ("seconds", seconds)))! >= limit)
            throw new ApiException(429, "RATE_LIMITED");
        await db.Execute("""
            INSERT app.RateLimits(Id,UserId,Operation,OccurredAt,ExpiresAt)
            VALUES(NEWID(),@user,@operation,SYSUTCDATETIME(),DATEADD(second,@seconds,SYSUTCDATETIME()))
            """, ("user", actor), ("operation", operation), ("seconds", seconds));
    }
    private async Task<ApiResult> Self(SqlSession db, Row actor, string method, string[] p,
        Dictionary<string, string> query, JsonObject body, string? ifMatch)
    {
        if (p.Length == 1 && method == "GET") return Versioned(200, await Me(db, actor.Id()));
        if (p.Length == 2 && p[1] == "favourite-club" && method == "PUT")
        {
            Input.Fields(body, "clubId");
            if (!body.ContainsKey("clubId")) throw new ApiException(400, "VALIDATION_FAILED");
            Wire.Match(ifMatch, actor["version"]);
            Guid? club = body["clubId"] is null ? null : Input.GuidValue(Input.Text(body, "clubId", 36));
            if (club is not null && await db.Scalar("""
                SELECT 1 FROM app.Memberships m JOIN app.Clubs c ON c.Id=m.ClubId
                WHERE m.ClubId=@club AND m.UserId=@user AND m.Status='APPROVED' AND c.Status='ACTIVE'
                """, ("club", club), ("user", actor.Id())) is null)
                throw new ApiException(403, "NOT_A_MEMBER");
            await db.Execute("UPDATE app.Users SET FavouriteClubId=@club,UpdatedAt=SYSUTCDATETIME() WHERE Id=@id", ("club", club), ("id", actor.Id()));
            return Versioned(200, await Me(db, actor.Id()));
        }
        if (p.Length == 3 && p[1] == "memberships" && method == "DELETE")
        {
            var club = Input.GuidValue(p[2]);
            var membership = await db.One($"""
                SELECT {Projections.Membership} FROM app.Memberships m
                WHERE m.ClubId=@club AND m.UserId=@user AND m.Status IN('PENDING','APPROVED')
                """, ("club", club), ("user", actor.Id()));
            Wire.Match(ifMatch, membership["version"]);
            await EndMembership(db, membership.Id(), actor.Id(), club, "LEFT", actor.Id());
            return new ApiResult(204);
        }
        if (p.Length == 3 && p[1] == "wods" && p[2] == "today" && method == "GET")
        {
            if (actor["favouriteClubId"] is not Guid clubId) return new ApiResult(204);
            var club = (await db.Query($"""
                SELECT {Projections.Club} FROM app.Clubs WHERE Id=@club AND Status='ACTIVE'
                AND EXISTS(SELECT 1 FROM app.Memberships WHERE ClubId=@club AND UserId=@user AND Status='APPROVED')
                """, ("club", clubId), ("user", actor.Id()))).SingleOrDefault();
            if (club is null) return new ApiResult(204);
            var zone = TimeZoneInfo.FindSystemTimeZoneById(club.Text("timeZone"));
            var date = DateOnly.FromDateTime(TimeZoneInfo.ConvertTimeFromUtc(DateTime.UtcNow, zone));
            var rows = await db.Query($"""
                SELECT {Projections.Wod} FROM app.Wods WHERE ClubId=@club AND LocalDate=@date
                AND (Status='PUBLISHED' OR (Status='SCHEDULED' AND PublishAtUtc<=SYSUTCDATETIME()))
                ORDER BY SortOrder,Id
                """, ("club", clubId), ("date", date.ToDateTime(TimeOnly.MinValue)));
            if (rows.Count == 0) return new ApiResult(204);
            DecodeWods(rows, false);
            return new ApiResult(200, new { club, date = date.ToString("yyyy-MM-dd"), timeZone = club.Text("timeZone"), wods = rows });
        }
        throw new ApiException(404, "NOT_FOUND");
    }
}
