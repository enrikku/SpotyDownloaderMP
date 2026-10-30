namespace SpotyDownloaderMP.Clases;

public partial class PlaylistResult : ObservableObject
{
    public string Id { get; set; } = string.Empty;
    public string Name { get; set; } = string.Empty;
    public string Owner { get; set; } = string.Empty;
    public int TotalTracks { get; set; }
    public string ImageUrl { get; set; } = string.Empty;

    [ObservableProperty]
    private bool isSelected = true;
}
