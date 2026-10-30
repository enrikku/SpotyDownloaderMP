namespace SpotyDownloaderMP.Clases;

public partial class AlbumResult : ObservableObject
{
    public string Id { get; set; } = string.Empty;
    public string Name { get; set; } = string.Empty;
    public string ReleaseDate { get; set; } = string.Empty;
    public string AlbumType { get; set; } = string.Empty; // album, single, compilation
    public int TotalTracks { get; set; }
    public string ImageUrl { get; set; } = string.Empty;

    [ObservableProperty]
    private bool isSelected = true;
}
