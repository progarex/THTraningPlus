using Microsoft.Azure.Functions.Worker;
using Microsoft.Extensions.DependencyInjection;
using Microsoft.Extensions.Hosting;
using Microsoft.Extensions.Logging;
using Microsoft.Extensions.Logging.Console;
using OpenTraining.Clubs.Api;

var host = new HostBuilder()
    .ConfigureFunctionsWorkerDefaults(worker => worker.UseMiddleware<IdentityMiddleware>())
    .ConfigureLogging(logging =>
    {
        logging.AddSimpleConsole(options => { options.SingleLine = true; options.IncludeScopes = false; });
        logging.Services.Configure<ConsoleLoggerOptions>(options => options.LogToStandardErrorThreshold = LogLevel.Warning);
        logging.AddFilter<ConsoleLoggerProvider>(null, LogLevel.Warning);
    })
    .ConfigureServices(services =>
    {
        services.AddSingleton<ApiSettings>();
        services.AddSingleton<TokenValidator>();
        services.AddSingleton<PasswordSecurity>();
        services.AddSingleton<PasswordAuthentication>();
        services.AddSingleton<DependencyDiagnostics>();
        services.AddSingleton<SqlStore>();
        services.AddSingleton<CursorCodec>();
        services.AddSingleton<WorkoutValidator>();
        services.AddSingleton<ClubsService>();
    })
    .Build();
await host.RunAsync();
