using System.Text.Json;

namespace SpotyDownloaderMP.Clases;

// Preferencias que se recuerdan entre sesiones
public class UserSettings
{
    public const int MinParallelDownloads = 1;
    public const int MaxParallelDownloads = 6;

    public string? OutputDir { get; set; }
    public string AudioFormat { get; set; } = "mp3";
    public int ParallelDownloads { get; set; } = 3;

    // Texto del modo "Lista de artistas" (un artista por línea)
    public string? ArtistList { get; set; }

    // Credenciales de Spotify introducidas desde la app; tienen prioridad sobre appsettings.json
    public string? ClientId { get; set; }
    public string? ClientSecret { get; set; }

    private static readonly JsonSerializerOptions JsonOptions = new() { WriteIndented = true };

    // %APPDATA%\SpotyDownloaderMP\settings.json en Windows, ~/.config/SpotyDownloaderMP/settings.json en Linux
    public static string FilePath { get; } = Path.Combine(
        Environment.GetFolderPath(Environment.SpecialFolder.ApplicationData),
        "SpotyDownloaderMP",
        "settings.json");

    public static UserSettings Load()
    {
        try
        {
            if (File.Exists(FilePath))
                return Normalize(JsonSerializer.Deserialize<UserSettings>(File.ReadAllText(FilePath)) ?? new UserSettings());
        }
        catch (Exception ex) when (ex is IOException or JsonException or UnauthorizedAccessException)
        {
            // Un archivo dañado no debe impedir arrancar: se usan los valores por defecto
            Debug.WriteLine($"[WARN] No se pudieron leer los ajustes: {ex.Message}");
        }

        return new UserSettings();
    }

    public void Save()
    {
        Directory.CreateDirectory(Path.GetDirectoryName(FilePath)!);
        File.WriteAllText(FilePath, JsonSerializer.Serialize(this, JsonOptions));
    }

    private static UserSettings Normalize(UserSettings settings)
    {
        settings.ParallelDownloads = Math.Clamp(settings.ParallelDownloads, MinParallelDownloads, MaxParallelDownloads);
        if (!DownloadService.SupportedAudioFormats.Contains(settings.AudioFormat))
            settings.AudioFormat = "mp3";
        return settings;
    }
}
