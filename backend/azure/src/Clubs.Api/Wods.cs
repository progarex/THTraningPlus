using System.Text.Json.Nodes;

namespace OpenTraining.Clubs.Api;

public sealed partial class ClubsService
{
    private async Task<ApiResult> Wods(SqlSession db, Row actor, string method, string[] p,
        Dictionary<string, string> query, JsonObject body, string? ifMatch, Guid clubId)
    {
        var management = actor.Flag("isPlatformAdmin") || await db.Scalar(
            "SELECT 1 FROM app.ClubOwners WHERE ClubId=@club AND UserId=@user", ("club", clubId), ("user", actor.Id())) is not null;
        if (p.Length == 3 && method == "GET")
        {
            if (query.ContainsKey("delta")) throw new ApiException(400, "CURSOR_EXPIRED");
            var from = Input.Date(query.GetValueOrDefault("from"));
            var to = Input.Date(query.GetValueOrDefault("to"));
            if (to < from || to.DayNumber - from.DayNumber >= 62) throw new ApiException(400, "INVALID_DATE_RANGE");
            var drafts = false;
            if (query.TryGetValue("includeDrafts", out var include) && !bool.TryParse(include, out drafts))
                throw new ApiException(400, "VALIDATION_FAILED");
            if (drafts && !management) throw new ApiException(403, "FORBIDDEN");
            var paging = Paging(query, actor.Id() + ":wods:" + clubId + ":" + drafts);
            var rows = await db.Query($"""
                SELECT {Projections.Wod} FROM app.Wods WHERE ClubId=@club AND LocalDate>=@from AND LocalDate<=@to
                AND (@drafts=1 OR Status='PUBLISHED' OR (Status='SCHEDULED' AND PublishAtUtc<=SYSUTCDATETIME()))
                ORDER BY LocalDate,SortOrder,Id OFFSET @offset ROWS FETCH NEXT @count ROWS ONLY
                """, ("club", clubId), ("from", from.ToDateTime(TimeOnly.MinValue)), ("to", to.ToDateTime(TimeOnly.MinValue)),
                ("drafts", drafts), ("offset", paging.Offset), ("count", paging.Limit + 1));
            DecodeWods(rows, drafts);
            return new ApiResult(200, new
            {
                items = rows.Take(paging.Limit),
                nextCursor = rows.Count > paging.Limit ? cursors.Encode(paging.Binding, paging.Offset + paging.Limit) : null,
                deltaCursor = (string?)null, removedIds = Array.Empty<Guid>()
            });
        }
        if (p.Length == 3 && method == "POST")
        {
            ValidateWod(body);
            var id = Guid.NewGuid();
            await WriteWod(db, body, id, clubId, actor.Id(), true);
            await Change(db, id, clubId);
            return Versioned(201, await Wod(db, id, clubId, true));
        }
        if (p.Length >= 4)
        {
            var id = Input.GuidValue(p[3]);
            var wod = await Wod(db, id, clubId, management);
            if (!management && wod.Text("status") != "PUBLISHED") throw new ApiException(404, "NOT_FOUND");
            if (p.Length == 4 && method == "GET") return Versioned(200, wod);
            if (p.Length == 4 && method == "PUT")
            {
                Wire.Match(ifMatch, wod["version"]);
                ValidateWod(body);
                await WriteWod(db, body, id, clubId, actor.Id(), false);
                await Change(db, id, clubId);
                return Versioned(200, await Wod(db, id, clubId, true));
            }
            if (p.Length == 4 && method == "DELETE")
            {
                Wire.Match(ifMatch, wod["version"]);
                await db.Execute("UPDATE app.Wods SET Status='ARCHIVED',UpdatedAt=SYSUTCDATETIME() WHERE Id=@id AND ClubId=@club",
                    ("id", id), ("club", clubId));
                await Change(db, id, clubId);
                return new ApiResult(204);
            }
            if (p.Length == 5 && p[4] == "publish" && method == "POST")
            {
                Input.Fields(body);
                Wire.Match(ifMatch, wod["version"]);
                if (wod.Text("status") == "ARCHIVED") throw new ApiException(409, "INVALID_TRANSITION");
                await db.Execute("""
                    UPDATE app.Wods SET Status='PUBLISHED',PublishAtUtc=SYSUTCDATETIME(),UpdatedAt=SYSUTCDATETIME()
                    WHERE Id=@id AND ClubId=@club
                    """, ("id", id), ("club", clubId));
                await Change(db, id, clubId);
                return Versioned(200, await Wod(db, id, clubId, true));
            }
            if (p.Length == 5 && p[4] == "duplicate" && method == "POST")
            {
                Input.Fields(body, "date");
                var date = Input.Date(Input.Text(body, "date", 10));
                var newId = Guid.NewGuid();
                await db.Execute("""
                    INSERT app.Wods(Id,ClubId,LocalDate,Track,SortOrder,Title,Notes,WorkoutJson,Status,CreatedBy)
                    SELECT @new,ClubId,@date,Track,SortOrder,Title,Notes,WorkoutJson,'DRAFT',@actor
                    FROM app.Wods WHERE Id=@id AND ClubId=@club
                    """, ("new", newId), ("date", date.ToDateTime(TimeOnly.MinValue)), ("actor", actor.Id()),
                    ("id", id), ("club", clubId));
                await Change(db, newId, clubId);
                return Versioned(201, await Wod(db, newId, clubId, true));
            }
        }
        throw new ApiException(404, "NOT_FOUND");
    }
    private void ValidateWod(JsonObject body)
    {
        Input.Fields(body, "date", "track", "sortOrder", "title", "notes", "workoutJson", "status", "publishAt");
        Input.Date(Input.Text(body, "date", 10));
        Input.Text(body, "track", 50);
        Input.Number(body, "sortOrder", 0, 1000);
        Input.Text(body, "title", 120);
        if (body["notes"] is not null) Input.Text(body, "notes", 4000, false);
        var status = Input.Text(body, "status", 20);
        if (status is not ("DRAFT" or "SCHEDULED" or "PUBLISHED")) throw new ApiException(400, "VALIDATION_FAILED");
        var publishAt = body["publishAt"] is null ? null : ParseInstant(Input.Text(body, "publishAt", 40));
        if (status == "SCHEDULED" && (publishAt is null || publishAt <= DateTime.UtcNow))
            throw new ApiException(400, "INVALID_PUBLISH_TIME");
        if (status == "DRAFT" && publishAt is not null) throw new ApiException(400, "INVALID_PUBLISH_TIME");
        workouts.Validate(body["workoutJson"]);
    }
    private static async Task WriteWod(SqlSession db, JsonObject body, Guid id, Guid clubId, Guid actor, bool create)
    {
        var status = Input.Text(body, "status", 20);
        DateTime? publishAt = status == "PUBLISHED" ? DateTime.UtcNow :
            body["publishAt"] is null ? null : ParseInstant(Input.Text(body, "publishAt", 40));
        var parameters = new (string Name, object? Value)[]
        {
            ("id", id), ("club", clubId), ("date", Input.Date(Input.Text(body, "date", 10)).ToDateTime(TimeOnly.MinValue)),
            ("track", Input.Text(body, "track", 50)), ("sort", Input.Number(body, "sortOrder", 0, 1000)),
            ("title", Input.Text(body, "title", 120)), ("notes", body["notes"]?.GetValue<string>()),
            ("workout", body["workoutJson"]!.ToJsonString()), ("status", status), ("publish", publishAt), ("actor", actor)
        };
        await db.Execute(create ? """
            INSERT app.Wods(Id,ClubId,LocalDate,Track,SortOrder,Title,Notes,WorkoutJson,Status,PublishAtUtc,CreatedBy)
            VALUES(@id,@club,@date,@track,@sort,@title,@notes,@workout,@status,@publish,@actor)
            """ : """
            UPDATE app.Wods SET LocalDate=@date,Track=@track,SortOrder=@sort,Title=@title,Notes=@notes,WorkoutJson=@workout,
            Status=@status,PublishAtUtc=@publish,UpdatedAt=SYSUTCDATETIME() WHERE Id=@id AND ClubId=@club
            """, parameters);
    }
    private static async Task<Row> Wod(SqlSession db, Guid id, Guid clubId, bool management)
    {
        var row = await db.One($"SELECT {Projections.Wod} FROM app.Wods WHERE Id=@id AND ClubId=@club", ("id", id), ("club", clubId));
        DecodeWods([row], management);
        return row;
    }
    private static void DecodeWods(IEnumerable<Row> rows, bool management)
    {
        foreach (var row in rows)
        {
            row["workoutJson"] = JsonNode.Parse(row.Text("workoutJson"));
            if (!management && row.Text("status") == "SCHEDULED" && row["publishAt"] is DateTime publishAt && publishAt <= DateTime.UtcNow)
                row["status"] = "PUBLISHED";
        }
    }
    private static Task<int> Change(SqlSession db, Guid id, Guid clubId) => db.Execute("""
        INSERT app.ChangeLog(ClubId,EntityId,Kind,Version,IsDeleted)
        SELECT ClubId,Id,'WOD',Version,
        CASE WHEN Status='PUBLISHED' OR (Status='SCHEDULED' AND PublishAtUtc<=SYSUTCDATETIME()) THEN 0 ELSE 1 END
        FROM app.Wods WHERE Id=@id AND ClubId=@club
        """, ("id", id), ("club", clubId));
}
