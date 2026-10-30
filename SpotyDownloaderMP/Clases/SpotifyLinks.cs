using System.Diagnostics.CodeAnalysis;
using System.Text.RegularExpressions;

namespace SpotyDownloaderMP.Clases;

public static partial class SpotifyLinks
{
    // https://open.spotify.com/playlist/{id}?si=..., https://open.spotify.com/intl-es/playlist/{id}
    // o la URI spotify:playlist:{id}
    [GeneratedRegex(@"(?:open\.spotify\.com/(?:intl-[a-z]{2}(?:-[a-z]{2})?/)?(?:embed/)?playlist/|spotify:playlist:)([A-Za-z0-9]{22})",
        RegexOptions.IgnoreCase)]
    private static partial Regex PlaylistRegex();

    public static bool TryGetPlaylistId(string? input, [NotNullWhen(true)] out string? playlistId)
    {
        var match = PlaylistRegex().Match(input?.Trim() ?? string.Empty);
        playlistId = match.Success ? match.Groups[1].Value : null;
        return match.Success;
    }
}
