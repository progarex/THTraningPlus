using System.IdentityModel.Tokens.Jwt;
using System.Security.Claims;
using System.Security.Cryptography;
using Microsoft.IdentityModel.Protocols;
using Microsoft.IdentityModel.Protocols.OpenIdConnect;
using Microsoft.IdentityModel.Tokens;
using OpenTraining.Clubs.Api;
using Xunit;

namespace OpenTraining.Clubs.Tests;

public sealed class IdentityTests : IDisposable
{
    private readonly RSA rsa = RSA.Create(2048);
    private readonly Guid oid = Guid.NewGuid();
    private const string Tenant = "39af363a-1efb-47b8-a8a8-6f9c93431555";
    private const string Issuer = "https://example.ciamlogin.com/" + Tenant + "/v2.0";
    private const string Audience = "5f610ea8-f7f1-4ada-bdd6-e820e13b6456";
    private ApiSettings Settings(string? authority = Issuer) => new()
    {
        Enabled = true, AuthenticationMode = "external-id", Authority = authority, Issuer = Issuer, TenantId = Tenant, Audience = Audience, Scope = "Clubs.Access"
    };
    private TokenValidator Validator(ApiSettings? settings = null)
    {
        var metadata = new OpenIdConnectConfiguration { Issuer = Issuer };
        metadata.SigningKeys.Add(new RsaSecurityKey(rsa) { KeyId = "test-signing-key" });
        return new TokenValidator(settings ?? Settings(), new StaticConfigurationManager<OpenIdConnectConfiguration>(metadata));
    }
    private string Token(string? issuer = null, string? audience = null, string? tenant = null, string? scope = "Clubs.Access",
        bool expired = false, bool appOnly = false, bool includeOid = true, RSA? signingKey = null)
    {
        var claims = new List<Claim> { new("tid", tenant ?? Tenant), new("ver", "2.0") };
        if (includeOid) claims.Add(new("oid", oid.ToString()));
        if (scope is not null) claims.Add(new("scp", scope));
        if (appOnly) claims.Add(new("idtyp", "app"));
        var key = new RsaSecurityKey(signingKey ?? rsa) { KeyId = "test-signing-key" };
        var now = DateTime.UtcNow;
        var token = new JwtSecurityToken(issuer ?? Issuer, audience ?? Audience, claims,
            now.AddMinutes(-10), expired ? now.AddMinutes(-5) : now.AddMinutes(5), new SigningCredentials(key, SecurityAlgorithms.RsaSha256));
        return "Bearer " + new JwtSecurityTokenHandler().WriteToken(token);
    }
    [Fact]
    public async Task SupportedDelegatedAccessTokenValidates()
    {
        var subject = await Validator().Validate(Token());
        Assert.Equal(oid, subject.ObjectId);
        Assert.Equal(Issuer, subject.Issuer);
    }
    [Theory]
    [InlineData("issuer")]
    [InlineData("audience")]
    [InlineData("tenant")]
    [InlineData("scope")]
    [InlineData("expired")]
    [InlineData("appOnly")]
    [InlineData("missingOid")]
    [InlineData("idToken")]
    [InlineData("malformed")]
    [InlineData("forgedSignature")]
    public async Task WrongAndUntrustedTokensFailClosed(string kind)
    {
        using var attacker = RSA.Create(2048);
        var token = kind switch
        {
            "issuer" => Token(issuer: "https://login.microsoftonline.com/" + Tenant + "/v2.0"),
            "audience" => Token(audience: "other-client"),
            "tenant" => Token(tenant: Guid.NewGuid().ToString()),
            "scope" => Token(scope: "other.scope"),
            "expired" => Token(expired: true),
            "appOnly" => Token(appOnly: true),
            "missingOid" => Token(includeOid: false),
            "idToken" => Token(scope: null),
            "forgedSignature" => Token(signingKey: attacker),
            _ => "Bearer not-a-jwt"
        };
        Assert.Equal(401, (await Assert.ThrowsAsync<ApiException>(() => Validator().Validate(token))).Status);
    }
    [Fact]
    public async Task MissingIdentityConfigurationNeverAcceptsToken()
    {
        var error = await Assert.ThrowsAsync<ApiException>(() => new TokenValidator(new ApiSettings { Enabled = false }).Validate(Token()));
        Assert.Equal("AUTH_NOT_CONFIGURED", error.Code);
    }
    [Fact]
    public async Task WorkforceAuthorityCannotSubstituteForCustomerTenant()
    {
        var error = await Assert.ThrowsAsync<ApiException>(() =>
            Validator(Settings("https://login.microsoftonline.com/" + Tenant + "/v2.0")).Validate(Token()));
        Assert.Equal("AUTH_NOT_CONFIGURED", error.Code);
    }
    [Fact]
    public async Task UnsignedHeadersAndMissingBearerAreNotCredentials()
    {
        Assert.Equal(401, (await Assert.ThrowsAsync<ApiException>(() => Validator().Validate("X-Admin: true"))).Status);
        Assert.Equal(401, (await Assert.ThrowsAsync<ApiException>(() => Validator().Validate(null))).Status);
    }
    public void Dispose() => rsa.Dispose();
}
