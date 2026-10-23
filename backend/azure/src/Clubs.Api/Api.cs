using System.Net;
using System.Security.Cryptography;
using System.Text;
using System.Text.Json;
using System.Text.Json.Nodes;
using Microsoft.Azure.Functions.Worker;
using Microsoft.Azure.Functions.Worker.Http;
using Microsoft.Data.SqlClient;

namespace OpenTraining.Clubs.Api;

public sealed class ApiSettings
{
    public string? SqlConnectionString { get; init; } = Environment.GetEnvironmentVariable("ClubsSqlConnectionString");
    public string? Authority { get; init; } = Environment.GetEnvironmentVariable("ExternalId__Authority");
    public string? Issuer { get; init; } = Environment.GetEnvironmentVariable("ExternalId__Issuer");
    public string? TenantId { get; init; } = Environment.GetEnvironmentVariable("ExternalId__TenantId");
    public string? Audience { get; init; } = Environment.GetEnvironmentVariable("ExternalId__Audience");
    public string? Scope { get; init; } = Environment.GetEnvironmentVariable("ExternalId__Scope");
    public string EnvironmentName { get; init; } = Environment.GetEnvironmentVariable("ClubsEnvironment") ?? "local";
    public string? CursorKey { get; init; } = Environment.GetEnvironmentVariable("CursorSigningKey");
    public string? SubjectDigestKey { get; init; } = Environment.GetEnvironmentVariable("SubjectDigestKey");
    public string AuthenticationMode { get; init; } = Environment.GetEnvironmentVariable("AuthenticationMode") ?? "disabled";
    public bool Enabled { get; init; } = string.Equals(Environment.GetEnvironmentVariable("CLUBS_API_ENABLED"), "true", StringComparison.OrdinalIgnoreCase);
    public bool PasswordConfigured => Enabled && AuthenticationMode == "password";
    public bool DiagnosticProbeEnabled { get; init; } = string.Equals(
        Environment.GetEnvironmentVariable("SafeDependencyDiagnosticsProbeEnabled"), "true", StringComparison.OrdinalIgnoreCase);
    public bool IdentityConfigured =>
        Enabled && AuthenticationMode == "external-id" && Guid.TryParse(TenantId, out _) && !string.IsNullOrWhiteSpace(Audience) &&
        !string.IsNullOrWhiteSpace(Scope) && Uri.TryCreate(Authority, UriKind.Absolute, out var authority) &&
        authority.Scheme == "https" && authority.Host.EndsWith(".ciamlogin.com", StringComparison.OrdinalIgnoreCase) &&
        authority.AbsolutePath.Trim('/') == $"{TenantId}/v2.0" &&
        Uri.TryCreate(Issuer, UriKind.Absolute, out var issuer) && issuer == authority &&
        string.IsNullOrEmpty(authority.Query) && string.IsNullOrEmpty(authority.Fragment);
}

public sealed class ApiException(int status, string code) : Exception(code)
{
    public int Status { get; } = status;
    public string Code { get; } = code;
}

public sealed record ApiResult(int Status, object? Body = null, string? ETag = null);

public static class Wire
{
    public static readonly JsonSerializerOptions Json = new(JsonSerializerDefaults.Web);
    public static string Hash(string value) => Convert.ToHexString(SHA256.HashData(Encoding.UTF8.GetBytes(value)));
    public static string ETag(object value) => $"\"{Hash(JsonSerializer.Serialize(value, Json))}\"";
    public static string Version(byte[] value) => Convert.ToBase64String(value);
    public static void Match(string? header, object? version)
    {
        if (string.IsNullOrWhiteSpace(header)) throw new ApiException(428, "PRECONDITION_REQUIRED");
        if (header != $"\"{version}\"") throw new ApiException(412, "VERSION_MISMATCH");
    }
    public static string? Header(HttpRequestData request, string name) =>
        request.Headers.TryGetValues(name, out var values) ? values.SingleOrDefault() : null;
    public static ApiResult Problem(int status, string code, string traceId) => new(status, new
    {
        type = $"urn:opentraining:problem:{code.ToLowerInvariant()}", title = code, status, code, traceId,
        retryable = status is 429 or 503
    });
    public static async Task<HttpResponseData> Respond(HttpRequestData request, ApiResult result)
    {
        var response = request.CreateResponse((HttpStatusCode)result.Status);
        response.Headers.Add("Cache-Control", "private, no-store");
        response.Headers.Add("X-Content-Type-Options", "nosniff");
        if (result.ETag is not null) response.Headers.Add("ETag", result.ETag);
        if (result.Status is 429 or 503) response.Headers.Add("Retry-After", result.Status == 429 ? "60" : "5");
        if (result.Body is not null && result.Status != 304)
        {
            response.Headers.Add("Content-Type", result.Status >= 400 ? "application/problem+json" : "application/json");
            await response.WriteStringAsync(JsonSerializer.Serialize(result.Body, Json));
        }
        return response;
    }
}

public sealed class ApiFunction(ClubsService service, DependencyDiagnostics diagnostics, ApiSettings settings)
{
    [Function("ClubsV1")]
    public async Task<HttpResponseData> Run(
        [HttpTrigger(AuthorizationLevel.Anonymous, "get", "post", "put", "patch", "delete", Route = "v1/{*path}")] HttpRequestData request,
        string? path, FunctionContext context)
    {
        using var diagnosticScope = DependencyDiagnostics.BeginInvocation(context.InvocationId);
        try
        {
            if (request.Method == "GET" && (path ?? "").Trim('/') == "meta")
                diagnostics.Probe(settings.DiagnosticProbeEnabled, BuildIdentity.Id);
            if (request.Headers.TryGetValues("Content-Length", out var sizes) &&
                long.TryParse(sizes.FirstOrDefault(), out var size) && size > 262144)
                throw new ApiException(413, "PAYLOAD_TOO_LARGE");
            using var reader = new StreamReader(request.Body);
            var buffer = new char[262145];
            var count = await reader.ReadBlockAsync(buffer, 0, buffer.Length);
            if (count > 262144) throw new ApiException(413, "PAYLOAD_TOO_LARGE");
            var raw = new string(buffer, 0, count);
            var body = string.IsNullOrWhiteSpace(raw) ? new JsonObject() :
                JsonNode.Parse(raw) as JsonObject ?? throw new ApiException(400, "VALIDATION_FAILED");
            var result = await service.Handle(request.Method.ToUpperInvariant(), (path ?? "").Trim('/'),
                request.Url, body, Wire.Header(request, "If-Match"), Wire.Header(request, "Idempotency-Key"),
                context.Items.TryGetValue("Identity", out var identity) ? (Subject?)identity : null);
            if (request.Method == "GET" && result.Status == 200)
            {
                var etag = result.ETag ?? Wire.ETag(result.Body!);
                var publicValidator = !context.Items.ContainsKey("Identity") && IdentityMiddleware.IsPublic(request.Method, (path ?? "").Trim('/'));
                result = publicValidator && Wire.Header(request, "If-None-Match") == etag
                    ? new ApiResult(304, ETag: etag) : result with { ETag = etag };
            }
            return await Wire.Respond(request, result);
        }
        catch (ApiException ex) { return await Wire.Respond(request, Wire.Problem(ex.Status, ex.Code, context.InvocationId)); }
        catch (JsonException) { return await Wire.Respond(request, Wire.Problem(400, "VALIDATION_FAILED", context.InvocationId)); }
        catch (SqlException ex) when (ex.Number is 2601 or 2627)
        { return await Wire.Respond(request, Wire.Problem(409, "UNIQUENESS_CONFLICT", context.InvocationId)); }
        catch (SqlException error)
        {
            diagnostics.Report(error, SqlStage.ApiBoundary);
            return await Wire.Respond(request, Wire.Problem(503, "DEPENDENCY_UNAVAILABLE", context.InvocationId));
        }
        catch (Exception)
        { return await Wire.Respond(request, Wire.Problem(500, "INTERNAL_ERROR", context.InvocationId)); }
    }
}
