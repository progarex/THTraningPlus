using System.Security.Cryptography;
using System.Text;
using System.Text.Json;
using System.Text.Json.Nodes;
using System.Text.RegularExpressions;
using Json.Schema;

namespace OpenTraining.Clubs.Api;

public static partial class Input
{
    [GeneratedRegex("^[a-z0-9][a-z0-9._-]{2,19}$", RegexOptions.CultureInvariant)]
    private static partial Regex UsernamePattern();
    [GeneratedRegex("^[a-z0-9]+(?:-[a-z0-9]+)*$", RegexOptions.CultureInvariant)]
    private static partial Regex SlugPattern();
    public static string Username(string value)
    {
        var normalized = value.Trim().Normalize(NormalizationForm.FormKC).ToLowerInvariant();
        if (value.Length > 100 || !UsernamePattern().IsMatch(normalized)) throw new ApiException(400, "INVALID_USERNAME");
        return normalized;
    }
    public static void Fields(JsonObject body, params string[] fields)
    {
        if (body.Any(property => !fields.Contains(property.Key, StringComparer.Ordinal)))
            throw new ApiException(400, "VALIDATION_FAILED");
    }
    public static string Text(JsonObject body, string key, int max, bool required = true)
    {
        if (body[key] is not JsonValue value || !value.TryGetValue<string>(out var text) ||
            text.Length > max || (required && string.IsNullOrWhiteSpace(text)))
            throw new ApiException(400, "VALIDATION_FAILED");
        return text;
    }
    public static int Number(JsonObject body, string key, int min, int max)
    {
        if (body[key] is not JsonValue value || !value.TryGetValue<int>(out var number) || number < min || number > max)
            throw new ApiException(400, "VALIDATION_FAILED");
        return number;
    }
    public static bool Boolean(JsonObject body, string key)
    {
        if (body[key] is not JsonValue value || !value.TryGetValue<bool>(out var flag))
            throw new ApiException(400, "VALIDATION_FAILED");
        return flag;
    }
    public static Guid GuidValue(string? value) =>
        Guid.TryParse(value, out var guid) ? guid : throw new ApiException(400, "VALIDATION_FAILED");
    public static DateOnly Date(string? value) =>
        DateOnly.TryParseExact(value, "yyyy-MM-dd", out var date) ? date : throw new ApiException(400, "VALIDATION_FAILED");
    public static void Club(JsonObject body, bool create, bool admin)
    {
        var allowed = new List<string> { "name", "kind", "city", "country", "description", "logoBlobId", "timeZone", "isListed", "cooldownDays" };
        if (create) allowed.Add("slug");
        if (admin && !create) allowed.Add("status");
        Fields(body, allowed.ToArray());
        if (body.Count == 0) throw new ApiException(400, "VALIDATION_FAILED");
        if (create)
            foreach (var field in new[] { "slug", "name", "kind", "city", "country", "timeZone", "isListed" })
                if (!body.ContainsKey(field)) throw new ApiException(400, "VALIDATION_FAILED");
        foreach (var key in body.Select(pair => pair.Key))
        {
            switch (key)
            {
                case "slug":
                    if (!SlugPattern().IsMatch(Text(body, key, 80))) throw new ApiException(400, "VALIDATION_FAILED");
                    break;
                case "name": Text(body, key, 120); break;
                case "kind":
                    if (!new[] { "CLUB", "ORGANIZATION", "BOX", "GYM" }.Contains(Text(body, key, 30)))
                        throw new ApiException(400, "VALIDATION_FAILED");
                    break;
                case "city": Text(body, key, 100, false); break;
                case "country":
                    var country = Text(body, key, 2);
                    if (country.Length != 2 || country.Any(c => c is < 'A' or > 'Z')) throw new ApiException(400, "VALIDATION_FAILED");
                    break;
                case "description": Text(body, key, 4000, false); break;
                case "timeZone":
                    var zone = Text(body, key, 100);
                    if (zone != "UTC" && !zone.Contains('/')) throw new ApiException(400, "INVALID_TIME_ZONE");
                    try { TimeZoneInfo.FindSystemTimeZoneById(zone); }
                    catch (TimeZoneNotFoundException) { throw new ApiException(400, "INVALID_TIME_ZONE"); }
                    catch (InvalidTimeZoneException) { throw new ApiException(400, "INVALID_TIME_ZONE"); }
                    break;
                case "cooldownDays": Number(body, key, 0, 365); break;
                case "isListed": Boolean(body, key); break;
                case "status":
                    if (!new[] { "ACTIVE", "ARCHIVED" }.Contains(Text(body, key, 20))) throw new ApiException(400, "VALIDATION_FAILED");
                    break;
                case "logoBlobId":
                    if (body[key] is not null) throw new ApiException(503, "LOGO_STORAGE_NOT_CONFIGURED");
                    break;
            }
        }
    }
}

public sealed class WorkoutValidator
{
    private readonly JsonSchema schema = JsonSchema.FromFile(Path.Combine(AppContext.BaseDirectory, "contracts", "workout.schema.json"));
    private readonly Dictionary<string, string> movements = LoadMovements();
    private static Dictionary<string, string> LoadMovements()
    {
        var library = JsonNode.Parse(File.ReadAllText(Path.Combine(AppContext.BaseDirectory, "contracts", "opentraining_workout_library.json")))!;
        var catalog = library["movements"]!.AsArray().ToDictionary(
            movement => movement!["key"]!.GetValue<string>(), movement => movement!["measure"]!.GetValue<string>(), StringComparer.Ordinal);
        foreach (var key in new[] { "outdoor-hike", "outdoor-bike", "outdoor-walk", "outdoor-trail-run" }) catalog[key] = "DISTANCE";
        return catalog;
    }
    public void Validate(JsonNode? workout)
    {
        if (workout is null || !schema.Evaluate(workout).IsValid) throw new ApiException(400, "INVALID_WORKOUT");
        foreach (var block in workout["blocks"]!.AsArray())
        {
            var format = block!["format"]!.GetValue<string>();
            var score = block["scoreType"]!.GetValue<string>();
            var allowed = format switch
            {
                "FOR_TIME" => block["timeCapSec"] is null ? new[] { "TIME" } : ["TIME", "TIME_OR_REPS"],
                "AMRAP" => ["ROUNDS_REPS", "REPS", "CALORIES", "ROUNDS"],
                "EMOM" => ["ROUNDS", "COMPLETION"],
                "TABATA" or "INTERVALS" => ["EACH_ROUND_REPS", "EACH_ROUND_TIME", "REPS"],
                "STRENGTH" => ["LOAD", "LOAD_SETS"],
                "MAX_REPS" => ["REPS"],
                "DEATH_BY" => ["ROUNDS_REPS"],
                "ENDURANCE" => ["DISTANCE", "DISTANCE_TIME", "TIME"],
                _ => []
            };
            if (!allowed.Contains(score)) throw new ApiException(400, "INVALID_WORKOUT");
            if (format is "AMRAP" && block["durationSec"] is null) throw new ApiException(400, "INVALID_WORKOUT");
            var schemeLength = block["repScheme"] is JsonArray scheme ? scheme.Count : 0;
            if (schemeLength > 0 && block["rounds"] is not null && block["rounds"]!.GetValue<int>() != schemeLength)
                throw new ApiException(400, "INVALID_WORKOUT");
            if ((format is "EMOM" or "INTERVALS" or "TABATA" || score is "LOAD_SETS" or "EACH_ROUND_REPS" or "EACH_ROUND_TIME") &&
                block["rounds"] is null)
                throw new ApiException(400, "INVALID_WORKOUT");
            foreach (var item in block["items"]!.AsArray())
            {
                var measures = new[] { "reps", "distanceM", "calories", "durationSec" }.Count(key => item![key] is not null);
                if (measures > 1 || (item!["rxLoadKg"] is not null && item["relativeLoad"] is not null))
                    throw new ApiException(400, "INVALID_WORKOUT");
                if (!movements.TryGetValue(item!["movement"]!.GetValue<string>(), out var measure))
                    throw new ApiException(400, "INVALID_WORKOUT");
                var field = measure switch { "REPS" => "reps", "DISTANCE" => "distanceM", "CALORIES" => "calories", "TIME" => "durationSec", _ => "" };
                if (measures == 1 && item[field] is null) throw new ApiException(400, "INVALID_WORKOUT");
                if (((score == "ROUNDS_REPS" && format != "DEATH_BY") || score == "LOAD_SETS") && measure == "REPS" && item["reps"] is null &&
                    !(schemeLength > 0 && measures == 0))
                    throw new ApiException(400, "INVALID_WORKOUT");
            }
        }
    }
}

public sealed class CursorCodec(ApiSettings settings)
{
    private sealed record Cursor(string Binding, int Offset, long Expires);
    private byte[] Key()
    {
        try
        {
            var key = Convert.FromBase64String(settings.CursorKey ?? "");
            if (key.Length < 32) throw new FormatException();
            return key;
        }
        catch (FormatException) { throw new ApiException(503, "CURSOR_SIGNING_NOT_CONFIGURED"); }
    }
    public string Encode(string binding, int offset)
    {
        var payload = Convert.ToBase64String(JsonSerializer.SerializeToUtf8Bytes(new Cursor(Wire.Hash(binding), offset,
            DateTimeOffset.UtcNow.AddHours(1).ToUnixTimeSeconds())));
        return payload + "." + Convert.ToBase64String(HMACSHA256.HashData(Key(), Encoding.UTF8.GetBytes(payload)));
    }
    public int Decode(string? token, string binding)
    {
        if (token is null) return 0;
        if (token.Length > 2048) throw new ApiException(400, "INVALID_CURSOR");
        try
        {
            var parts = token.Split('.');
            if (parts.Length != 2 || !CryptographicOperations.FixedTimeEquals(
                HMACSHA256.HashData(Key(), Encoding.UTF8.GetBytes(parts[0])), Convert.FromBase64String(parts[1])))
                throw new FormatException();
            var cursor = JsonSerializer.Deserialize<Cursor>(Convert.FromBase64String(parts[0]))!;
            if (cursor.Binding != Wire.Hash(binding) || cursor.Offset < 0 || cursor.Expires < DateTimeOffset.UtcNow.ToUnixTimeSeconds())
                throw new ApiException(400, "CURSOR_EXPIRED");
            return cursor.Offset;
        }
        catch (Exception ex) when (ex is FormatException or JsonException or NullReferenceException)
        { throw new ApiException(400, "INVALID_CURSOR"); }
    }
}
