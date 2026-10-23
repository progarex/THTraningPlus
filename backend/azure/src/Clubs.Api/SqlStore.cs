using System.Data;
using Microsoft.Data.SqlClient;

namespace OpenTraining.Clubs.Api;

public sealed class Row : Dictionary<string, object?>
{
    public Row() : base(StringComparer.OrdinalIgnoreCase) { }
    public Guid Id(string key = "id") => (Guid)this[key]!;
    public string Text(string key) => (string)this[key]!;
    public bool Flag(string key) => (bool)this[key]!;
}

public sealed class SqlStore(ApiSettings settings, DependencyDiagnostics? diagnostics = null)
{
    public async Task<SqlSession> Open(bool protect, CancellationToken cancellationToken = default)
    {
        if (string.IsNullOrWhiteSpace(settings.SqlConnectionString)) throw new ApiException(503, "DATABASE_NOT_CONFIGURED");
        var connection = new SqlConnection(settings.SqlConnectionString);
        var stage = SqlStage.ConnectionOpen;
        try
        {
            await connection.OpenAsync(cancellationToken);
            stage = SqlStage.BeginTransaction;
            var transaction = (SqlTransaction)await connection.BeginTransactionAsync(IsolationLevel.Serializable, cancellationToken);
            var session = new SqlSession(connection, transaction, diagnostics);
            // One DB lock serializes authorization/revocation and mutations across instances.
            // Deliberately conservative for v1; no application-role cache can outlive revocation.
            if (protect)
            {
                stage = SqlStage.AuthorizationLock;
                if (await session.Scalar("SELECT Id FROM app.AuthorizationLock WITH (UPDLOCK,HOLDLOCK) WHERE Id=1") is not int id || id != 1)
                    throw new ApiException(503, "DEPENDENCY_UNAVAILABLE");
            }
            return session;
        }
        catch (SqlException error)
        {
            diagnostics?.Report(error, stage);
            await connection.DisposeAsync();
            throw;
        }
        catch (Exception error) when (DependencyDiagnostics.IsNonSqlDependency(error))
        {
            diagnostics?.Report(error, stage);
            await connection.DisposeAsync();
            throw new ApiException(503, "DEPENDENCY_UNAVAILABLE");
        }
        catch { await connection.DisposeAsync(); throw; }
    }
}

public sealed class SqlSession(SqlConnection connection, SqlTransaction transaction, DependencyDiagnostics? diagnostics = null) : IAsyncDisposable
{
    private SqlCommand Command(string sql, (string Name, object? Value)[] parameters)
    {
        var command = new SqlCommand(sql, connection, transaction) { CommandTimeout = 20 };
        foreach (var (name, value) in parameters) command.Parameters.AddWithValue("@" + name, value ?? DBNull.Value);
        return command;
    }
    public async Task<List<Row>> Query(string sql, params (string Name, object? Value)[] parameters)
    {
        try
        {
            using var command = Command(sql, parameters);
            using var reader = await command.ExecuteReaderAsync();
            var rows = new List<Row>();
            while (await reader.ReadAsync())
            {
                var row = new Row();
                for (var i = 0; i < reader.FieldCount; i++)
                {
                    object? value = reader.IsDBNull(i) ? null : reader.GetValue(i);
                    if (value is byte[] bytes) value = Wire.Version(bytes);
                    if (value is DateTime date) value = DateTime.SpecifyKind(date, DateTimeKind.Utc);
                    row[reader.GetName(i)] = value;
                }
                rows.Add(row);
            }
            return rows;
        }
        catch (SqlException error) { diagnostics?.Report(error, SqlStage.Query); throw; }
    }
    public async Task<Row> One(string sql, params (string Name, object? Value)[] parameters) =>
        (await Query(sql, parameters)).SingleOrDefault() ?? throw new ApiException(404, "NOT_FOUND");
    public async Task<object?> Scalar(string sql, params (string Name, object? Value)[] parameters)
    {
        try
        {
            using var command = Command(sql, parameters);
            var value = await command.ExecuteScalarAsync();
            return value is DBNull ? null : value;
        }
        catch (SqlException error) { diagnostics?.Report(error, SqlStage.Scalar); throw; }
    }
    public async Task<int> Execute(string sql, params (string Name, object? Value)[] parameters)
    {
        try
        {
            using var command = Command(sql, parameters);
            return await command.ExecuteNonQueryAsync();
        }
        catch (SqlException error) { diagnostics?.Report(error, SqlStage.Execute); throw; }
    }
    public async Task Commit()
    {
        try { await transaction.CommitAsync(); }
        catch (SqlException error) { diagnostics?.Report(error, SqlStage.Commit); throw; }
    }
    public async ValueTask DisposeAsync()
    {
        try
        {
            try { await transaction.DisposeAsync(); }
            finally { await connection.DisposeAsync(); }
        }
        catch (SqlException error) { diagnostics?.Report(error, SqlStage.Dispose); throw; }
    }
}

public static class Projections
{
    public const string Club = """
        Id id, Slug slug, Name name, Kind kind, City city, Country country, Description description,
        CAST(NULL AS nvarchar(2048)) logoUrl, IanaTimeZone timeZone, Listed isListed,
        'APPROVAL_REQUIRED' joinPolicy, Status status, Version version, RejectionCooldownDays cooldownDays
        """;
    public const string User = """
        Id id, DisplayName displayName, Email email, IsPlatformAdmin isPlatformAdmin, Status status,
        FavouriteClubId favouriteClubId, CreatedAt createdAt, Version version
        """;
    public const string Membership = """
        m.Id id, m.ClubId clubId, m.UserId userId, m.UsernameNormalized username, m.Status status,
        m.Message message, m.RequestedAt createdAt, m.DecidedAt decidedAt, m.RejectionReason rejectReason,
        m.ReapplyAfter retryAt, m.Version version
        """;
    public const string Wod = """
        Id id, ClubId clubId, CONVERT(varchar(10),LocalDate,23) date, Track track, SortOrder sortOrder,
        Title title, Notes notes, WorkoutJson workoutJson, Status status, PublishAtUtc publishAt,
        CreatedBy createdBy, UpdatedAt updatedAt, Version version
        """;
}
