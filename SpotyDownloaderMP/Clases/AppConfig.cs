namespace SpotyDownloaderMP.Clases;

public static class AppConfig
{
    private static IConfiguration? _configuration;

    public static IConfiguration Configuration => _configuration ??= new ConfigurationBuilder()
        .SetBasePath(AppContext.BaseDirectory)
        // Opcional: las credenciales también se pueden poner desde Ajustes en la propia app
        .AddJsonFile("appsettings.json", optional: true, reloadOnChange: false)
        .Build();

    // Prioridad: credenciales guardadas desde la app y, si no hay, appsettings.json
    public static SpotifyOptions GetSpotifyOptions(UserSettings settings)
    {
        if (!string.IsNullOrWhiteSpace(settings.ClientId) && !string.IsNullOrWhiteSpace(settings.ClientSecret))
        {
            return new SpotifyOptions
            {
                ClientId = settings.ClientId.Trim(),
                ClientSecret = settings.ClientSecret.Trim()
            };
        }

        var options = new SpotifyOptions();
        Configuration.GetSection("Spotify").Bind(options);

        if (string.IsNullOrWhiteSpace(options.ClientId) || string.IsNullOrWhiteSpace(options.ClientSecret))
        {
            throw new InvalidOperationException(
                "Faltan las credenciales de Spotify. Ponlas en Ajustes o en appsettings.json (sección 'Spotify').");
        }

        return options;
    }
}
