using System.IdentityModel.Tokens.Jwt;
using Microsoft.Azure.Functions.Worker;
using Microsoft.Azure.Functions.Worker.Middleware;
using Microsoft.IdentityModel.Protocols;
using Microsoft.IdentityModel.Protocols.OpenIdConnect;
using Microsoft.IdentityModel.Tokens;

namespace OpenTraining.Clubs.Api;

public sealed record Subject(string? Issuer, Guid? TenantId, Guid? ObjectId, string DisplayName, byte[]? SessionHash = null);

public sealed class TokenValidator(ApiSettings settings, IConfigurationManager<OpenIdConnectConfiguration>? discovery = null)
{
    private IConfigurationManager<OpenIdConnectConfiguration>? configuration = discovery;

    public async Task<Subject> Validate(string? authorization, CancellationToken cancellationToken = default)
    {
        if (!settings.IdentityConfigured) throw new ApiException(503, "AUTH_NOT_CONFIGURED");
        if (authorization is null || !authorization.StartsWith("Bearer ", StringComparison.OrdinalIgnoreCase) ||
            authorization.Length > 16384) throw new ApiException(401, "AUTHENTICATION_REQUIRED");
        configuration ??= new ConfigurationManager<OpenIdConnectConfiguration>(
            settings.Authority!.TrimEnd('/') + "/.well-known/openid-configuration",
            new OpenIdConnectConfigurationRetriever(), new HttpDocumentRetriever { RequireHttps = true });
        OpenIdConnectConfiguration metadata;
        try { metadata = await configuration.GetConfigurationAsync(cancellationToken); }
        catch { throw new ApiException(503, "IDENTITY_UNAVAILABLE"); }
        if (!string.Equals(metadata.Issuer, settings.Issuer, StringComparison.Ordinal))
            throw new ApiException(503, "IDENTITY_CONFIGURATION_MISMATCH");
        try
        {
            var handler = new JwtSecurityTokenHandler { MapInboundClaims = false };
            var principal = handler.ValidateToken(authorization[7..].Trim(), new TokenValidationParameters
            {
                ValidateIssuer = true, ValidIssuer = settings.Issuer, ValidateAudience = true, ValidAudience = settings.Audience,
                ValidateLifetime = true, RequireExpirationTime = true, RequireSignedTokens = true,
                ValidateIssuerSigningKey = true, IssuerSigningKeys = metadata.SigningKeys,
                ValidAlgorithms = [SecurityAlgorithms.RsaSha256], ClockSkew = TimeSpan.FromSeconds(30)
            }, out _);
            string? Claim(string name) => principal.FindFirst(name)?.Value;
            if (Claim("tid") != settings.TenantId || !Guid.TryParse(Claim("oid"), out var oid) ||
                Claim("ver") != "2.0" || Claim("idtyp") == "app" ||
                !(Claim("scp") ?? "").Split(' ', StringSplitOptions.RemoveEmptyEntries).Contains(settings.Scope, StringComparer.Ordinal))
                throw new ApiException(401, "AUTHENTICATION_REQUIRED");
            var displayName = Claim("name")?.Trim();
            return new Subject(settings.Issuer!, Guid.Parse(settings.TenantId!), oid,
                string.IsNullOrWhiteSpace(displayName) || displayName.Length > 120 ? "Athlete" : displayName);
        }
        catch (SecurityTokenSignatureKeyNotFoundException)
        {
            configuration.RequestRefresh();
            throw new ApiException(401, "AUTHENTICATION_REQUIRED");
        }
        catch (SecurityTokenException) { throw new ApiException(401, "AUTHENTICATION_REQUIRED"); }
        catch (ArgumentException) { throw new ApiException(401, "AUTHENTICATION_REQUIRED"); }
    }
}

public sealed class IdentityMiddleware(TokenValidator validator, ApiSettings settings) : IFunctionsWorkerMiddleware
{
    public static bool IsPublic(string method, string path) =>
        (method == "POST" && path is "auth/register" or "auth/login") ||
        (method == "GET" && (path == "meta" || path == "clubs" ||
        (path.StartsWith("clubs/", StringComparison.Ordinal) && path.Split('/').Length == 2)));

    public async Task Invoke(FunctionContext context, FunctionExecutionDelegate next)
    {
        var request = await context.GetHttpRequestDataAsync();
        if (request is null) { await next(context); return; }
        var path = request.Url.AbsolutePath;
        var prefix = "/api/v1/";
        path = path.StartsWith(prefix, StringComparison.Ordinal) ? path[prefix.Length..].Trim('/') : path.Trim('/');
        try
        {
            var authorization = Wire.Header(request, "Authorization");
            if (!IsPublic(request.Method, path) || (authorization is not null && path != "meta" && path != "clubs"))
            {
                if (path is not ("auth/login" or "auth/register"))
                {
                    if (settings.PasswordConfigured)
                        context.Items["Identity"] = new Subject(null, null, null, "", PasswordSecurity.ParseBearer(authorization));
                    else context.Items["Identity"] = await validator.Validate(authorization);
                }
            }
            await next(context);
        }
        catch (ApiException ex)
        {
            context.GetInvocationResult().Value = await Wire.Respond(request, Wire.Problem(ex.Status, ex.Code, context.InvocationId));
        }
        catch
        {
            context.GetInvocationResult().Value = await Wire.Respond(request, Wire.Problem(401, "AUTHENTICATION_REQUIRED", context.InvocationId));
        }
    }
}
