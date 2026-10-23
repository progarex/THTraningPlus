using System.Buffers.Binary;
using System.Security.Cryptography;
using System.Text;
using System.Text.Json;
using System.Text.Json.Nodes;
using Microsoft.AspNetCore.Identity;
using Microsoft.Extensions.Options;
using OpenTraining.Clubs.Api;
using Xunit;

namespace OpenTraining.Clubs.Tests;

public sealed class PasswordTests
{
    private readonly PasswordSecurity security = new();
    [Fact]
    public void HashIsSaltedIdentityV3Pbkdf2Sha512WithAtLeast210000Iterations()
    {
        var password = Convert.ToBase64String(RandomNumberGenerator.GetBytes(32));
        var id = Guid.NewGuid();
        var first = security.Hash(id, password);
        var second = security.Hash(id, password);
        Assert.NotEqual(first, second);
        var encoded = Convert.FromBase64String(first);
        Assert.Equal(1, encoded[0]);
        Assert.Equal(2u, BinaryPrimitives.ReadUInt32BigEndian(encoded.AsSpan(1, 4)));
        Assert.True(BinaryPrimitives.ReadUInt32BigEndian(encoded.AsSpan(5, 4)) >= 210000);
        Assert.True(BinaryPrimitives.ReadUInt32BigEndian(encoded.AsSpan(9, 4)) >= 16);
        Assert.Equal(PasswordVerificationResult.Success, security.Verify(id, first, password));
        Assert.Equal(PasswordVerificationResult.Failed, security.Verify(id, first, password + "wrong"));
    }
    [Fact]
    public void OlderSupportedHashesRequestARehashUpgrade()
    {
        var password = Convert.ToBase64String(RandomNumberGenerator.GetBytes(32));
        var id = Guid.NewGuid();
        var oldHasher = new PasswordHasher<PasswordAccount>(Options.Create(new PasswordHasherOptions { IterationCount = 10000 }));
        var oldHash = oldHasher.HashPassword(new PasswordAccount(id), password);
        Assert.Equal(PasswordVerificationResult.SuccessRehashNeeded, security.Verify(id, oldHash, password));
        Assert.Equal(PasswordVerificationResult.Success, security.Verify(id, security.Hash(id, password), password));
    }
    [Theory]
    [InlineData("  Alice_01  ", "alice_01")]
    [InlineData("A.B-C", "a.b-c")]
    public void AccountUsernameOnlyTrimsAndAsciiLowercases(string input, string expected) =>
        Assert.Equal(expected, PasswordSecurity.Username(input));
    [Theory]
    [InlineData("ＡＬＩＣＥ")]
    [InlineData("álvaro")]
    [InlineData("ab")]
    [InlineData("_alice")]
    [InlineData("alice name")]
    public void AccountUsernameRejectsNonAsciiOrInvalidInput(string input) =>
        Assert.Throws<ApiException>(() => PasswordSecurity.Username(input));
    [Fact]
    public void PasswordPolicyDoesNotTrimOrNormalizeAndAcceptsNoCompositionRules()
    {
        var body = new JsonObject { ["password"] = new string(' ', 12) };
        Assert.Equal(new string(' ', 12), PasswordSecurity.Password(body, true));
        body["password"] = new string('a', 11);
        Assert.Throws<ApiException>(() => PasswordSecurity.Password(body, true));
        body["password"] = new string('a', 129);
        Assert.Throws<ApiException>(() => PasswordSecurity.Password(body, true));
        body["password"] = "x";
        Assert.Equal("x", PasswordSecurity.Password(body, false));
        body["password"] = string.Concat(Enumerable.Repeat("\U0001F600", 6));
        Assert.Throws<ApiException>(() => PasswordSecurity.Password(body, true));
    }
    [Fact]
    public void OpaqueTokensHave256BitsAndOnlyTheirSha256HashIsUsedForLookup()
    {
        var first = PasswordSecurity.NewToken();
        var second = PasswordSecurity.NewToken();
        Assert.Equal(43, first.Token.Length);
        Assert.NotEqual(first.Token, second.Token);
        Assert.Equal(32, first.Hash.Length);
        Assert.Equal(SHA256.HashData(Encoding.ASCII.GetBytes(first.Token)), first.Hash);
        Assert.Equal(first.Hash, PasswordSecurity.ParseBearer("Bearer " + first.Token));
        Assert.Throws<ApiException>(() => PasswordSecurity.ParseBearer("Bearer " + first.Token + " "));
        Assert.Throws<ApiException>(() => PasswordSecurity.ParseBearer("Bearer unsigned.jwt.token"));
        Assert.Throws<ApiException>(() => PasswordSecurity.ParseBearer("X-Admin: true"));
        Assert.Equal(401, Assert.Throws<ApiException>(() => PasswordSecurity.ParseBearer(null)).Status);
    }
    [Fact]
    public void SessionWireResponseContainsExactlyTheFiveContractFields()
    {
        var token = PasswordSecurity.NewToken();
        var json = JsonSerializer.SerializeToElement(new PasswordSession(token.Token, "Bearer",
            DateTime.UtcNow.AddHours(1), Guid.NewGuid(), "test-user"), Wire.Json);
        Assert.Equal(new[] { "accessToken", "expiresAt", "tokenType", "userId", "username" },
            json.EnumerateObject().Select(property => property.Name).Order());
        Assert.Equal("Bearer", json.GetProperty("tokenType").GetString());
    }
    [Fact]
    public async Task PasswordEndpointsRequireExplicitPasswordModeEvenWithLegacyIdentitySettings()
    {
        var settings = new ApiSettings { Enabled = true, AuthenticationMode = "disabled", SqlConnectionString = null };
        var auth = new PasswordAuthentication(new SqlStore(settings), settings, security);
        var error = await Assert.ThrowsAsync<ApiException>(() => auth.Handle("POST", "auth/login", new(), null));
        Assert.Equal(503, error.Status);
        Assert.Equal("AUTH_NOT_CONFIGURED", error.Code);
    }
    [Fact]
    public async Task RegistrationRejectsClientSuppliedRolesBeforeOpeningSql()
    {
        var settings = new ApiSettings { Enabled = true, AuthenticationMode = "password", SqlConnectionString = null };
        var auth = new PasswordAuthentication(new SqlStore(settings), settings, security);
        var error = await Assert.ThrowsAsync<ApiException>(() => auth.Handle("POST", "auth/register",
            new JsonObject { ["isPlatformAdmin"] = true }, null));
        Assert.Equal(400, error.Status);
    }
    [Theory]
    [InlineData("POST", "auth/register", true)]
    [InlineData("POST", "auth/login", true)]
    [InlineData("POST", "auth/logout", false)]
    [InlineData("GET", "auth/login", false)]
    public void OnlyCredentialSubmissionRoutesArePublic(string method, string path, bool expected) =>
        Assert.Equal(expected, IdentityMiddleware.IsPublic(method, path));
}
