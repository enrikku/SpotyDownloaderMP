using SpotyDownloaderMP.Clases;
using SpotyDownloaderMP.Services;
using Xunit;

namespace SpotyDownloaderMP.Tests;

public class SkipExistingTests
{
    [Fact]
    public async Task ExistingFileIsSkippedWithoutTouchingIt()
    {
        var baseDir = Path.Combine(Path.GetTempPath(), "SpotyTests_" + Guid.NewGuid().ToString("N"));
        try
        {
            var song = new SongResult { Title = "Canción", Artist = "Artista, Otro", AlbumName = "Álbum" };
            var songDir = Path.Combine(baseDir, "Artista", "Álbum");
            Directory.CreateDirectory(songDir);
            var filePath = Path.Combine(songDir, "Canción.mp3");
            await File.WriteAllTextAsync(filePath, "contenido original");
            var lastWrite = File.GetLastWriteTimeUtc(filePath);

            var reported = new List<DownloadProgress>();
            var outcome = await new DownloadService().DownloadAsync(
                song, baseDir, "mp3", new SyncProgress(reported.Add));

            Assert.Equal(DownloadOutcome.AlreadyExisted, outcome);
            Assert.Empty(reported);
            Assert.Equal("contenido original", await File.ReadAllTextAsync(filePath));
            Assert.Equal(lastWrite, File.GetLastWriteTimeUtc(filePath));
        }
        finally
        {
            if (Directory.Exists(baseDir))
                Directory.Delete(baseDir, recursive: true);
        }
    }

    private sealed class SyncProgress(Action<DownloadProgress> report) : IProgress<DownloadProgress>
    {
        public void Report(DownloadProgress value) => report(value);
    }
}
