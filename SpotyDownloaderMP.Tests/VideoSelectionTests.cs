using SpotyDownloaderMP.Clases;
using SpotyDownloaderMP.Services;
using Xunit;

namespace SpotyDownloaderMP.Tests;

public class VideoSelectionTests
{
    private static SongResult Song(string title, string artist, int seconds) => new()
    {
        Title = title,
        Artist = artist,
        DurationMs = seconds * 1000
    };

    [Fact]
    public void ParseCandidatesReadsTabSeparatedLines()
    {
        var stdout = "abc123\t355\tQueen Official\tBohemian Rhapsody\n" +
                     "def456\tNA\tNA\tTitle\twith tab\n" +
                     "\n" +
                     "malformed line\n";

        var candidates = DownloadService.ParseCandidates(stdout);

        Assert.Equal(2, candidates.Count);
        Assert.Equal(new VideoCandidate("abc123", 355, "Queen Official", "Bohemian Rhapsody"), candidates[0]);
        Assert.Null(candidates[1].Duration);
        Assert.Equal(string.Empty, candidates[1].Channel);
        Assert.Equal("Title\twith tab", candidates[1].Title);
    }

    [Fact]
    public void ParseCandidatesAcceptsDecimalDurations() =>
        Assert.Equal(212.5, DownloadService.ParseCandidates("id\t212.5\tch\tt")[0].Duration);

    [Fact]
    public void PrefersClosestDuration()
    {
        var song = Song("Bohemian Rhapsody", "Queen", 355);
        var candidates = new List<VideoCandidate>
        {
            new("long", 420, "Someone", "Queen - Bohemian Rhapsody"),
            new("exact", 356, "Someone", "Queen - Bohemian Rhapsody")
        };

        Assert.Equal("exact", DownloadService.ChooseBestCandidate(candidates, song).Id);
    }

    [Fact]
    public void AvoidsLiveVersionsEvenWithSimilarDuration()
    {
        var song = Song("Bohemian Rhapsody", "Queen", 355);
        var candidates = new List<VideoCandidate>
        {
            new("live", 355, "Queen Official", "Queen - Bohemian Rhapsody (Live Aid 1985)"),
            new("studio", 360, "Someone", "Queen - Bohemian Rhapsody")
        };

        Assert.Equal("studio", DownloadService.ChooseBestCandidate(candidates, song).Id);
    }

    [Fact]
    public void AcceptsLiveVersionWhenSpotifyTrackIsLive()
    {
        var song = Song("Bohemian Rhapsody - Live Aid", "Queen", 300);
        var candidates = new List<VideoCandidate>
        {
            new("studio", 355, "Queen Official", "Queen - Bohemian Rhapsody"),
            new("live", 301, "Queen Official", "Queen - Bohemian Rhapsody (Live Aid 1985)")
        };

        Assert.Equal("live", DownloadService.ChooseBestCandidate(candidates, song).Id);
    }

    [Fact]
    public void PrefersTopicAndOfficialChannelsOverUploadsWithSameDuration()
    {
        var song = Song("Despechá", "ROSALÍA", 159);
        var candidates = new List<VideoCandidate>
        {
            new("lyrics", 159, "Vibe Music", "ROSALÍA - DESPECHA (Letra/Lyrics)"),
            new("official", 159, "ROSALIA", "ROSALÍA - DESPECHÁ"),
            new("topic", 159, "ROSALÍA - Topic", "DESPECHÁ")
        };

        Assert.Equal("topic", DownloadService.ChooseBestCandidate(candidates, song).Id);
        Assert.Equal("official", DownloadService.ChooseBestCandidate(candidates.Take(2).ToList(), song).Id);
    }

    [Fact]
    public void PrefersOfficialAudioOverMusicVideo()
    {
        var song = Song("Get Lucky", "Daft Punk", 249);
        var candidates = new List<VideoCandidate>
        {
            new("video", 249, "Someone", "Daft Punk - Get Lucky (Official Video)"),
            new("audio", 249, "Someone", "Daft Punk - Get Lucky (Official Audio)")
        };

        Assert.Equal("audio", DownloadService.ChooseBestCandidate(candidates, song).Id);
    }

    [Fact]
    public void WithoutDurationsKeepsYouTubeOrder()
    {
        var song = Song("Song", "Artist", 0);
        var candidates = new List<VideoCandidate>
        {
            new("first", null, "A", "Artist - Song"),
            new("second", null, "B", "Artist - Song")
        };

        Assert.Equal("first", DownloadService.ChooseBestCandidate(candidates, song).Id);
    }

    [Fact]
    public void ChooseBestCandidateRejectsEmptyList() =>
        Assert.Throws<ArgumentException>(() => DownloadService.ChooseBestCandidate([], Song("a", "b", 1)));

    [Theory]
    [InlineData("ROSALÍA", "rosalia")]
    [InlineData("  Acústico ", "acustico")]
    [InlineData("Beyoncé", "beyonce")]
    public void NormalizeRemovesCaseAndAccents(string input, string expected) =>
        Assert.Equal(expected, DownloadService.Normalize(input));

    [Theory]
    [InlineData("[download]  45.3% of    5.70MiB at  2.26MiB/s ETA 00:02", 45.3)]
    [InlineData("[download] 100% of    5.70MiB in 00:00:01 at 4.56MiB/s", 100)]
    [InlineData("[download]   0.0% of    5.70MiB", 0)]
    public void ParseDownloadPercentReadsProgressLines(string line, double expected) =>
        Assert.Equal(expected, DownloadService.ParseDownloadPercent(line));

    [Theory]
    [InlineData("[ExtractAudio] Destination: song.mp3")]
    [InlineData("[download] Destination: song.webm")]
    [InlineData("[youtube] abc: Downloading webpage")]
    public void ParseDownloadPercentIgnoresOtherLines(string line) =>
        Assert.Null(DownloadService.ParseDownloadPercent(line));
}
