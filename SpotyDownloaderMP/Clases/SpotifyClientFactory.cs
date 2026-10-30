namespace SpotyDownloaderMP.Clases;

public static class SpotifyClientFactory
{
    private static SpotifyClient? _client;

    public static SpotifyClient GetClient(UserSettings settings)
    {
        if (_client != null)
            return _client;

        var options = AppConfig.GetSpotifyOptions(settings);

        var authenticator = new ClientCredentialsAuthenticator(options.ClientId, options.ClientSecret);
        var config = SpotifyClientConfig.CreateDefault().WithAuthenticator(authenticator);

        _client = new SpotifyClient(config);
        return _client;
    }

    // Obliga a crear un cliente nuevo, p. ej. tras cambiar las credenciales
    public static void Reset() => _client = null;
}
