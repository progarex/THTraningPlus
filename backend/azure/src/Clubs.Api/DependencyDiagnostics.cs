using System.Net.Sockets;
using System.Security.Authentication;
using Azure;
using Azure.Identity;
using Microsoft.Data.SqlClient;
using Microsoft.Extensions.Logging;

namespace OpenTraining.Clubs.Api;

public enum SqlStage { ConnectionOpen, BeginTransaction, AuthorizationLock, Query, Scalar, Execute, Commit, Dispose, ApiBoundary }
public enum DependencyKind { Sql, CredentialUnavailable, AuthenticationFailed, AzureRequest, Timeout, Socket, Tls, MissingAssembly, TypeLoad, InvalidOperation, Other }

public sealed class DependencyDiagnostics(ILogger<DependencyDiagnostics> logger)
{
    private static readonly AsyncLocal<string?> Invocation = new();
    private int probeSent;
    public static IDisposable BeginInvocation(string traceId)
    {
        var previous = Invocation.Value;
        Invocation.Value = Guid.TryParse(traceId, out var id) ? id.ToString() : "unavailable";
        return new InvocationScope(() => Invocation.Value = previous);
    }
    private sealed class InvocationScope(Action restore) : IDisposable
    {
        public void Dispose() => restore();
    }
    public static bool IsNonSqlDependency(Exception error) =>
        error is CredentialUnavailableException or AuthenticationFailedException or RequestFailedException or TimeoutException
            or SocketException or AuthenticationException or FileNotFoundException or TypeLoadException;
    private static DependencyKind Kind(Exception? error) => error switch
    {
        SqlException => DependencyKind.Sql,
        CredentialUnavailableException => DependencyKind.CredentialUnavailable,
        AuthenticationFailedException => DependencyKind.AuthenticationFailed,
        RequestFailedException => DependencyKind.AzureRequest,
        TimeoutException => DependencyKind.Timeout,
        SocketException => DependencyKind.Socket,
        AuthenticationException => DependencyKind.Tls,
        FileNotFoundException => DependencyKind.MissingAssembly,
        TypeLoadException => DependencyKind.TypeLoad,
        InvalidOperationException => DependencyKind.InvalidOperation,
        _ => DependencyKind.Other
    };
    public void Report(Exception error, SqlStage stage)
    {
        var sql = error as SqlException;
        int? httpStatus = null;
        int? socketCode = null;
        var cursor = error;
        for (var depth = 0; cursor is not null && depth < 8; depth++, cursor = cursor.InnerException)
        {
            if (cursor is RequestFailedException request) httpStatus ??= request.Status;
            if (cursor is SocketException socket) socketCode ??= (int)socket.SocketErrorCode;
        }
        // Never pass the Exception to ILogger: providers otherwise serialize its
        // message, stack, inner exception, Data and potentially credential details.
        logger.LogWarning(new EventId(2101, "SqlDependencyFailure"),
            "SQL dependency failure TraceId={TraceId} Stage={Stage} Kind={Kind} SqlNumber={SqlNumber} SqlState={SqlState} SqlClass={SqlClass} HResult={HResult} InnerKind={InnerKind} InnerHResult={InnerHResult} HttpStatus={HttpStatus} SocketCode={SocketCode}",
            Invocation.Value ?? "unavailable", stage, Kind(error), sql?.Number, sql?.State, sql?.Class,
            error.HResult, Kind(error.InnerException), error.InnerException?.HResult, httpStatus, socketCode);
    }
    public void Probe(bool enabled, string? buildId)
    {
        if (!enabled || Interlocked.Exchange(ref probeSent, 1) != 0) return;
        var safeBuildId = buildId is not null && buildId.Length == 64 && buildId.All(Uri.IsHexDigit) ? buildId : "unavailable";
        logger.LogWarning(new EventId(2102, "SafeDependencyDiagnosticProbe"),
            "SQL dependency diagnostic probe TraceId={TraceId} BuildId={BuildId}",
            Invocation.Value ?? "unavailable", safeBuildId);
    }
}
