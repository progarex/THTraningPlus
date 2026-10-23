using Azure;
using Azure.Identity;
using Microsoft.Data.SqlClient;
using Microsoft.Extensions.Logging;
using OpenTraining.Clubs.Api;
using Xunit;

namespace OpenTraining.Clubs.Tests;

public sealed class DependencyDiagnosticsTests
{
    private sealed class CaptureLogger : ILogger<DependencyDiagnostics>
    {
        public List<(LogLevel Level, EventId Event, string Message, Exception? Error, Dictionary<string, object?> Fields)> Entries { get; } = [];
        public IDisposable? BeginScope<TState>(TState state) where TState : notnull => null;
        public bool IsEnabled(LogLevel level) => true;
        public void Log<TState>(LogLevel level, EventId eventId, TState state, Exception? exception, Func<TState, Exception?, string> formatter) =>
            Entries.Add((level, eventId, formatter(state, exception), exception,
                ((IEnumerable<KeyValuePair<string, object?>>)state!).ToDictionary(pair => pair.Key, pair => pair.Value)));
    }

    [Theory]
    [InlineData(SqlAuthenticationMethod.ActiveDirectoryManagedIdentity)]
    [InlineData(SqlAuthenticationMethod.ActiveDirectoryMSI)]
    public void AzureSqlProviderIsPackagedAndDiscoveredWithoutTokenAcquisition(SqlAuthenticationMethod method)
    {
        var provider = SqlAuthenticationProvider.GetProvider(method);
        Assert.NotNull(provider);
        Assert.IsType<ActiveDirectoryAuthenticationProvider>(provider);
        Assert.True(provider.IsSupported(method));
        Assert.Equal("Microsoft.Data.SqlClient.Extensions.Azure", provider.GetType().Assembly.GetName().Name);
    }

    [Fact]
    public void DependencyWarningsContainOnlyAllowlistedKindsNumericCodesAndInvocationId()
    {
        const string sensitive = "DO_NOT_LOG_TEST_CREDENTIAL_OR_SQL_PARAMETERS";
        var logger = new CaptureLogger();
        var diagnostics = new DependencyDiagnostics(logger);
        var error = new AuthenticationFailedException(sensitive, new RequestFailedException(403, sensitive));
        error.Data["untrusted"] = sensitive;
        var invocation = Guid.NewGuid().ToString();
        using (DependencyDiagnostics.BeginInvocation(invocation))
            diagnostics.Report(error, SqlStage.ConnectionOpen);
        var log = Assert.Single(logger.Entries);
        Assert.Equal(LogLevel.Warning, log.Level);
        Assert.Equal(2101, log.Event.Id);
        Assert.Null(log.Error);
        Assert.DoesNotContain(sensitive, log.Message);
        Assert.Equal(invocation, log.Fields["TraceId"]);
        Assert.Equal(DependencyKind.AuthenticationFailed, log.Fields["Kind"]);
        Assert.Equal(DependencyKind.AzureRequest, log.Fields["InnerKind"]);
        Assert.Equal(403, log.Fields["HttpStatus"]);
        Assert.Equal(SqlStage.ConnectionOpen, log.Fields["Stage"]);
        Assert.All(log.Fields.Values, value => Assert.DoesNotContain(sensitive, value?.ToString() ?? ""));
    }

    [Fact]
    public void UnknownExceptionNamesMessagesAndInvalidTraceInputsAreNeverLogged()
    {
        const string sensitive = "DO_NOT_LOG_USERNAME_TOKEN_OR_CONNECTION";
        var logger = new CaptureLogger();
        var diagnostics = new DependencyDiagnostics(logger);
        using (DependencyDiagnostics.BeginInvocation(sensitive))
            diagnostics.Report(new InvalidOperationException(sensitive, new Exception(sensitive)), SqlStage.Query);
        diagnostics.Report(new TimeoutException(sensitive), SqlStage.ConnectionOpen);
        Assert.All(logger.Entries, log =>
        {
            Assert.Equal("unavailable", log.Fields["TraceId"]);
            Assert.Null(log.Error);
            Assert.DoesNotContain(sensitive, log.Message);
        });
        Assert.Equal(DependencyKind.Other, logger.Entries[0].Fields["InnerKind"]);
    }

    [Fact]
    public async Task InvocationCorrelationRestoresScopeAndDoesNotLeakAcrossAsyncRequests()
    {
        var first = Guid.NewGuid().ToString();
        var second = Guid.NewGuid().ToString();
        async Task<string?> Capture(string invocation)
        {
            var logger = new CaptureLogger();
            using (DependencyDiagnostics.BeginInvocation(invocation))
            {
                await Task.Yield();
                new DependencyDiagnostics(logger).Report(new TimeoutException(), SqlStage.ConnectionOpen);
                return Assert.Single(logger.Entries).Fields["TraceId"] as string;
            }
        }
        var traces = await Task.WhenAll(Capture(first), Capture(second));
        Assert.Equal(new[] { first, second }, traces);
    }

    [Fact]
    public void NonSqlDependencyClassificationIsNarrow()
    {
        Assert.True(DependencyDiagnostics.IsNonSqlDependency(new CredentialUnavailableException("test")));
        Assert.True(DependencyDiagnostics.IsNonSqlDependency(new AuthenticationFailedException("test")));
        Assert.True(DependencyDiagnostics.IsNonSqlDependency(new RequestFailedException(403, "test")));
        Assert.True(DependencyDiagnostics.IsNonSqlDependency(new TimeoutException()));
        Assert.False(DependencyDiagnostics.IsNonSqlDependency(new InvalidOperationException()));
        Assert.False(DependencyDiagnostics.IsNonSqlDependency(new ArgumentException()));
        Assert.False(DependencyDiagnostics.IsNonSqlDependency(new ApiException(403, "FORBIDDEN")));
    }
}
