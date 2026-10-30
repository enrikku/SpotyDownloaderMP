namespace SpotyDownloaderMP.Clases;

public partial class SongResult : ObservableObject
{
    // Id de Spotify, para no descargar dos veces la misma canción
    public string SpotifyId { get; set; } = string.Empty;

    // Metadatos Spotify para embeber en el archivo
    public string ImageUrl { get; set; } = string.Empty;

    public string ReleaseDate { get; set; } = string.Empty;
    public uint TrackNumber { get; set; }

    // Duración real de Spotify, para elegir el vídeo de YouTube que mejor encaja
    public int DurationMs { get; set; }

    [ObservableProperty]
    private string title = string.Empty;

    [ObservableProperty]
    private string artist = string.Empty;

    [ObservableProperty]
    private string albumName = string.Empty;

    [ObservableProperty]
    private string duration = string.Empty;

    [ObservableProperty]
    private bool isSelected = true;

    [ObservableProperty]
    private string status = SongStatus.Pending;

    // Progreso de la descarga de esta canción (0-100)
    [ObservableProperty]
    private double progress;

    // Se está procesando ahora mismo (muestra su barra de progreso)
    [ObservableProperty]
    private bool isActive;

    // Detalle del último error, para mostrarlo como tooltip
    [ObservableProperty]
    private string? error;
}
