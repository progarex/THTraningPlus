using System.Text.Json;
using System.Text.Json.Nodes;
using OpenTraining.Clubs.Api;
using Xunit;

namespace OpenTraining.Clubs.Tests;

public sealed class ContractTests
{
    internal static readonly ApiSettings Settings = new()
    {
        SqlConnectionString = null, Enabled = false, CursorKey = Convert.ToBase64String(new byte[32]),
        SubjectDigestKey = Convert.ToBase64String(new byte[32])
    };
    internal static ClubsService Service(ApiSettings? settings = null)
    {
        var config = settings ?? Settings;
        return new ClubsService(new SqlStore(config), config, new CursorCodec(config), new WorkoutValidator());
    }
    internal static JsonObject Workout() => JsonNode.Parse("""
        {"id":"canonical-1","name":"Fran","category":"BENCHMARK","tags":[],
        "blocks":[{"format":"FOR_TIME","scoreType":"TIME","items":[{"movement":"thruster","reps":21}]}]}
        """)!.AsObject();
    internal static JsonObject Wod(string date = "2026-10-22") => new()
    {
        ["date"] = date, ["track"] = "RX", ["sortOrder"] = 0, ["title"] = "Fran",
        ["workoutJson"] = Workout(), ["status"] = "DRAFT"
    };
    [Fact]
    public async Task MetaNeedsNeitherSqlNorIdentity()
    {
        var result = await Service().Handle("GET", "meta", new Uri("https://localhost/api/v1/meta"), new(), null, null, null);
        Assert.Equal(200, result.Status);
        var body = JsonSerializer.SerializeToElement(result.Body, Wire.Json);
        Assert.Equal("1", body.GetProperty("apiVersion").GetString());
        Assert.False(body.GetProperty("features").GetProperty("clubs").GetBoolean());
    }
    [Fact]
    public async Task PublicCatalogMissingSqlIsExplicitlyUnavailable()
    {
        var error = await Assert.ThrowsAsync<ApiException>(() =>
            Service().Handle("GET", "clubs", new Uri("https://localhost/api/v1/clubs"), new(), null, null, null));
        Assert.Equal("DATABASE_NOT_CONFIGURED", error.Code);
        Assert.Equal(503, error.Status);
    }
    [Fact]
    public async Task ProtectedRouteCannotBypassIdentity()
    {
        var error = await Assert.ThrowsAsync<ApiException>(() =>
            Service().Handle("GET", "admin/users", new Uri("https://localhost/api/v1/admin/users"), new(), null, null, null));
        Assert.Equal(401, error.Status);
    }
    [Theory]
    [InlineData("GET", "me/privacy")]
    [InlineData("GET", "me/export")]
    [InlineData("DELETE", "me")]
    public async Task DeferredPrivacyEndpointsDoNotFakeSuccessOrProvisionUsers(string method, string path)
    {
        var subject = new Subject("https://test.ciamlogin.com/v2.0", Guid.NewGuid(), Guid.NewGuid(), "Test");
        var error = await Assert.ThrowsAsync<ApiException>(() =>
            Service().Handle(method, path, new Uri("https://localhost/api/v1/" + path), new(), null, null, subject));
        Assert.Equal(503, error.Status);
        Assert.Equal("PRIVACY_NOT_CONFIGURED", error.Code);
    }
    [Theory]
    [InlineData(" Alice_01 ", "alice_01")]
    [InlineData("ＡＢＣ", "abc")]
    [InlineData("Ab.C-d", "ab.c-d")]
    public void UsernameUsesCanonicalNormalization(string value, string expected) => Assert.Equal(expected, Input.Username(value));
    [Theory]
    [InlineData("ab")]
    [InlineData("a b")]
    [InlineData("álvaro")]
    [InlineData(".abc")]
    [InlineData("a/../b")]
    [InlineData("abc\u200b")]
    public void InvalidUsernamesAreNotSilentlyRewritten(string value) =>
        Assert.Equal("INVALID_USERNAME", Assert.Throws<ApiException>(() => Input.Username(value)).Code);
    [Fact]
    public void ETagsRequireExactStrongVersion()
    {
        Assert.Equal(428, Assert.Throws<ApiException>(() => Wire.Match(null, "abc")).Status);
        Assert.Equal(412, Assert.Throws<ApiException>(() => Wire.Match("W/\"abc\"", "abc")).Status);
        Assert.Equal(412, Assert.Throws<ApiException>(() => Wire.Match("\"old\"", "abc")).Status);
        Wire.Match("\"abc\"", "abc");
    }
    [Fact]
    public void CanonicalWorkoutSchemaIsLoaded()
    {
        var validator = new WorkoutValidator();
        validator.Validate(Workout());
        var invalid = Workout();
        invalid["serverInventedField"] = true;
        Assert.Equal("INVALID_WORKOUT", Assert.Throws<ApiException>(() => validator.Validate(invalid)).Code);
    }
    [Fact]
    public void WorkoutRejectsInvalidDomainCombination()
    {
        var invalid = Workout();
        invalid["blocks"]![0]!["scoreType"] = "LOAD";
        Assert.Throws<ApiException>(() => new WorkoutValidator().Validate(invalid));
    }
    [Fact]
    public void WorkoutRejectsAmbiguousMovementMeasure()
    {
        var invalid = Workout();
        invalid["blocks"]![0]!["items"]![0]!["distanceM"] = 50;
        Assert.Throws<ApiException>(() => new WorkoutValidator().Validate(invalid));
    }
    [Fact]
    public void WorkoutRejectsUnknownMovementAndWrongCatalogMeasure()
    {
        var invalid = Workout();
        invalid["blocks"]![0]!["items"]![0]!["movement"] = "invented-movement";
        Assert.Throws<ApiException>(() => new WorkoutValidator().Validate(invalid));
        invalid = Workout();
        invalid["blocks"]![0]!["items"]![0]!["movement"] = "run";
        Assert.Throws<ApiException>(() => new WorkoutValidator().Validate(invalid));
    }
    [Fact]
    public void EmomUsesCanonicalRoundsAndCompletionRules()
    {
        var workout = Workout();
        workout["blocks"]![0]!["format"] = "EMOM";
        workout["blocks"]![0]!["scoreType"] = "COMPLETION";
        Assert.Throws<ApiException>(() => new WorkoutValidator().Validate(workout));
        workout["blocks"]![0]!["rounds"] = 10;
        new WorkoutValidator().Validate(workout);
    }
    [Fact]
    public void RepSchemesRequireMatchingRoundsAndAllowAmrapLadders()
    {
        static JsonObject Scheme(string block) => JsonNode.Parse($$"""
            {"id":"custom-ladder","name":"Ladder","category":"CUSTOM","tags":["custom"],"blocks":[{{block}}]}
            """)!.AsObject();
        const string items = "\"items\":[{\"movement\":\"thruster\"},{\"movement\":\"pull_up\"},{\"movement\":\"thruster\"}]";
        var validator = new WorkoutValidator();
        validator.Validate(Scheme($$"""{"format":"FOR_TIME","scoreType":"TIME","repScheme":[21,15,9],"rounds":3,{{items}}}"""));
        validator.Validate(Scheme($$"""{"format":"FOR_TIME","scoreType":"TIME","repScheme":[3,6,9,12],{{items}}}"""));
        validator.Validate(Scheme($$"""{"format":"AMRAP","scoreType":"ROUNDS_REPS","durationSec":720,"repScheme":[3,6,9,12,15],{{items}}}"""));
        Assert.Throws<ApiException>(() => validator.Validate(Scheme($$"""{"format":"FOR_TIME","scoreType":"TIME","repScheme":[21,15,9],"rounds":2,{{items}}}""")));
        Assert.Throws<ApiException>(() => validator.Validate(Scheme($$"""{"format":"AMRAP","scoreType":"ROUNDS_REPS","durationSec":720,"repScheme":[3,6],"rounds":3,{{items}}}""")));
        Assert.Throws<ApiException>(() => validator.Validate(Scheme($$"""{"format":"AMRAP","scoreType":"ROUNDS_REPS","durationSec":720,{{items}}}""")));
    }
    [Fact]
    public void RoundsRepsRequireRepsOnlyOnRepUnitRowsWithoutScheme()
    {
        static JsonObject Amrap(string extra, string items) => JsonNode.Parse($$"""
            {"id":"custom-reps","name":"Reps","category":"CUSTOM","tags":["custom"],
             "blocks":[{"format":"AMRAP","scoreType":"ROUNDS_REPS","durationSec":600{{extra}},"items":[{{items}}]}]}
            """)!.AsObject();
        var validator = new WorkoutValidator();
        var library = JsonNode.Parse(File.ReadAllText(Path.Combine(AppContext.BaseDirectory, "contracts", "opentraining_workout_library.json")))!;
        validator.Validate(library["workouts"]!.AsArray().Single(item => item!["id"]!.GetValue<string>() == "lagoon-motion")!.AsObject());
        validator.Validate(Amrap("", """{"movement":"thruster","reps":10},{"movement":"plate_run","distanceM":200}"""));
        validator.Validate(Amrap(""","repScheme":[3,6]""", """{"movement":"thruster"},{"movement":"plate_run","distanceM":200}"""));
        Assert.Throws<ApiException>(() => validator.Validate(Amrap("", """{"movement":"thruster"},{"movement":"plate_run","distanceM":200}""")));
    }
    [Fact]
    public void ClubWritesRejectMassAssignmentAndNonIanaZones()
    {
        Assert.Throws<ApiException>(() => Input.Club(new JsonObject { ["isPlatformAdmin"] = true }, false, false));
        Assert.Throws<ApiException>(() => Input.Club(new JsonObject { ["timeZone"] = "Romance Standard Time" }, false, true));
        Input.Club(new JsonObject { ["timeZone"] = "Europe/Madrid" }, false, true);
    }
    [Fact]
    public void CursorIsTamperAndActorFilterBound()
    {
        var codec = new CursorCodec(Settings);
        var token = codec.Encode("actor-a:club-a:filters", 25);
        Assert.Equal(25, codec.Decode(token, "actor-a:club-a:filters"));
        Assert.Equal("CURSOR_EXPIRED", Assert.Throws<ApiException>(() => codec.Decode(token, "actor-b:club-a:filters")).Code);
        Assert.Equal("INVALID_CURSOR", Assert.Throws<ApiException>(() => codec.Decode("x" + token, "actor-a:club-a:filters")).Code);
        Assert.Equal("INVALID_CURSOR", Assert.Throws<ApiException>(() => codec.Decode(new string('a', 2049), "x")).Code);
    }
    [Theory]
    [InlineData("GET", "meta", true)]
    [InlineData("GET", "clubs", true)]
    [InlineData("GET", "clubs/82e2b90b-846b-4acb-aceb-4873fec8d588", true)]
    [InlineData("GET", "clubs/82e2b90b-846b-4acb-aceb-4873fec8d588/wods", false)]
    [InlineData("POST", "clubs", false)]
    [InlineData("GET", "admin/clubs", false)]
    public void OnlyExplicitPublicRoutesSkipJwt(string method, string path, bool expected) =>
        Assert.Equal(expected, IdentityMiddleware.IsPublic(method, path));
}
