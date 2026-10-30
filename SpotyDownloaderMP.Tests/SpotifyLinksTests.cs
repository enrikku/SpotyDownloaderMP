using SpotyDownloaderMP.Clases;
using SpotyDownloaderMP.ViewModels;
using Xunit;

namespace SpotyDownloaderMP.Tests;

public class SpotifyLinksTests
{
    private const string Id = "37i9dQZF1DXcBWIGoYBM5M";

    [Theory]
    [InlineData("https://open.spotify.com/playlist/" + Id)]
    [InlineData("https://open.spotify.com/playlist/" + Id + "?si=abc123def")]
    [InlineData("open.spotify.com/playlist/" + Id)]
    [InlineData("https://open.spotify.com/intl-es/playlist/" + Id)]
    [InlineData("https://open.spotify.com/intl-pt-br/playlist/" + Id + "?si=x")]
    [InlineData("https://open.spotify.com/embed/playlist/" + Id)]
    [InlineData("spotify:playlist:" + Id)]
    [InlineData("  https://open.spotify.com/playlist/" + Id + "  ")]
    public void RecognisesPlaylistLinks(string input)
    {
        Assert.True(SpotifyLinks.TryGetPlaylistId(input, out var playlistId));
        Assert.Equal(Id, playlistId);
    }

    [Theory]
    [InlineData("rock clásico")]
    [InlineData("https://open.spotify.com/album/" + Id)]
    [InlineData("https://open.spotify.com/track/" + Id)]
    [InlineData("https://open.spotify.com/playlist/short")]
    [InlineData("")]
    [InlineData(null)]
    public void IgnoresEverythingElse(string? input)
    {
        Assert.False(SpotifyLinks.TryGetPlaylistId(input, out var playlistId));
        Assert.Null(playlistId);
    }
}

public class DeduplicateTests
{
    [Fact]
    public void RemovesRepeatedSpotifyIdsKeepingFirst()
    {
        var first = new SongResult { SpotifyId = "a", Title = "Uno" };
        var songs = new[]
        {
            first,
            new SongResult { SpotifyId = "b", Title = "Dos" },
            new SongResult { SpotifyId = "a", Title = "Uno (otra playlist)" }
        };

        var result = MainWindowViewModel.Deduplicate(songs);

        Assert.Equal(2, result.Count);
        Assert.Same(first, result[0]);
    }

    [Fact]
    public void FallsBackToTitleArtistAndAlbumWithoutId()
    {
        var songs = new[]
        {
            new SongResult { Title = "Song", Artist = "Artist", AlbumName = "Album" },
            new SongResult { Title = "song", Artist = "artist", AlbumName = "album" },
            new SongResult { Title = "Song", Artist = "Artist", AlbumName = "Other album" }
        };

        Assert.Equal(2, MainWindowViewModel.Deduplicate(songs).Count);
    }
}
