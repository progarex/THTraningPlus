using System.Security.Cryptography;

namespace OpenTraining.Clubs.Api;

public static class BuildIdentity
{
    private static readonly Lazy<string?> Cached = new(() =>
    {
        try
        {
            using var assemblyFile = File.OpenRead(typeof(ApiFunction).Assembly.Location);
            return Convert.ToHexString(SHA256.HashData(assemblyFile));
        }
        catch (IOException) { return null; }
        catch (UnauthorizedAccessException) { return null; }
    });
    public static string? Id => Cached.Value;
}
