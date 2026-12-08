using System.Collections.Concurrent;
using System.Globalization;
using System.Text.RegularExpressions;

namespace SpotyDownloaderMP.Services;

// Fase de la descarga de una canción y su progreso (0-100)
public readonly record struct DownloadProgress(string Stage, double Percent);

public enum DownloadOutcome
{
    Downloaded,
    AlreadyExisted
}

// Un resultado de la búsqueda en YouTube
internal sealed record VideoCandidate(string Id, double? Duration, string Channel, string Title);

public partial class DownloadService
{
    private static readonly char[] InvalidPathChars = ['/', '\\', ':', '*', '?', '"', '<', '>', '|', '\0'];
    private static readonly HttpClient Http = new() { Timeout = TimeSpan.FromSeconds(30) };
    private static readonly ConcurrentDictionary<string, byte[]> CoverCache = new();

    // Varias descargas en paralelo pueden escribir en el mismo download.log
    private static readonly object LogLock = new();

    // Nombres que Windows no permite como archivo o carpeta, ni siquiera con extensión (CON.mp3)
    private static readonly HashSet<string> ReservedNames = new(
        new[] { "CON", "PRN", "AUX", "NUL" }
            .Concat(Enumerable.Range(1, 9).SelectMany(i => new[] { $"COM{i}", $"LPT{i}" })),
        StringComparer.OrdinalIgnoreCase);

    // Versiones alternativas que no queremos si la canción de Spotify no lo es
    private static readonly string[] UnwantedVersionWords =
    [
        "live", "en vivo", "en directo", "directo", "cover", "karaoke", "remix", "instrumental",
        "acoustic", "acustico", "sped up", "slowed", "reverb", "nightcore", "8d", "lyrics video"
    ];

    private static readonly string[] OfficialAudioWords = ["official audio", "audio oficial"];
    private static readonly string[] MusicVideoWords = ["official video", "music video", "video oficial", "videoclip"];

    // Pesos de la puntuación, en "segundos de diferencia de duración" (menos es mejor)
    private const double UnwantedVersionPenalty = 60;
    private const double TopicChannelBonus = 10;     // "Artista - Topic": el audio que publica YouTube Music
    private const double OfficialChannelBonus = 5;   // canal del propio artista o VEVO
    private const double OfficialAudioBonus = 3;
    private const double MusicVideoPenalty = 3;      // los videoclips suelen llevar intros o finales extra
    private const double MissingDurationPenalty = 600;
    private const double RankPenalty = 0.5;          // a igualdad, se respeta el orden de relevancia de YouTube

    private const int SearchResults = 8;

    public static readonly string[] SupportedAudioFormats = ["mp3", "flac", "wav", "m4a", "opus"];

    public static string GetDefaultMusicDir()
    {
        var dir = Environment.GetFolderPath(Environment.SpecialFolder.MyMusic);
        if (!string.IsNullOrEmpty(dir)) return dir;
        return Path.Combine(Environment.GetFolderPath(Environment.SpecialFolder.UserProfile), "Music");
    }

    // Comprueba si yt-dlp está disponible como comando antes de empezar y devuelve su versión
    public static string VerifyYtDlp()
    {
        var version = GetToolVersion("yt-dlp", "--version")
            ?? throw new FileNotFoundException(
                "No se encontró 'yt-dlp'. Instálalo y asegúrate de que esté en el PATH.");
        return string.IsNullOrEmpty(version) ? "desconocida" : version;
    }

    // Comprueba si ffmpeg está disponible (yt-dlp lo necesita para convertir el audio) y devuelve su versión
    public static string VerifyFfmpeg()
    {
        var firstLine = GetToolVersion("ffmpeg", "-version")
            ?? throw new FileNotFoundException(
                "No se encontró 'ffmpeg'. Instálalo y asegúrate de que esté en el PATH.");

        // "ffmpeg version 7.1-full_build-www.gyan.dev Copyright (c) ..."
        var parts = firstLine.Split(' ', StringSplitOptions.RemoveEmptyEntries);
        return parts.Length >= 3 && parts[1] == "version" ? parts[2] : "desconocida";
    }

    // Devuelve la primera línea de la salida, o null si el ejecutable no existe
    private static string? GetToolVersion(string fileName, string arguments)
    {
        try
        {
            var psi = new ProcessStartInfo(fileName, arguments)
            {
                RedirectStandardOutput = true,
                RedirectStandardError = true,
                UseShellExecute = false,
                CreateNoWindow = true
            };
            using var p = Process.Start(psi);
            if (p is null) return null;
            var output = p.StandardOutput.ReadToEnd();
            p.WaitForExit();
            return output.Split('\n', StringSplitOptions.RemoveEmptyEntries).FirstOrDefault()?.Trim() ?? string.Empty;
        }
        catch
        {
            return null;
        }
    }

    // Ejecuta 'yt-dlp --update' y devuelve la salida del proceso
    public static async Task<string> UpdateYtDlpAsync(CancellationToken ct = default)
    {
        var (exitCode, stdout, stderr) = await RunYtDlpAsync(["--update"], ct).ConfigureAwait(false);

        if (exitCode != 0)
        {
            throw new InvalidOperationException(
                string.IsNullOrEmpty(stderr)
                    ? $"yt-dlp --update terminó con código {exitCode}."
                    : stderr);
        }

        return string.IsNullOrEmpty(stdout) ? "yt-dlp actualizado." : stdout;
    }

    // Seguro para llamarse en paralelo. El progreso se notifica mediante 'progress'
    // (Progress<T> lo devuelve al hilo de la interfaz).
    public async Task<DownloadOutcome> DownloadAsync(
        SongResult song,
        string baseOutputDir,
        string audioFormat = "mp3",
        IProgress<DownloadProgress>? progress = null,
        CancellationToken ct = default)
    {
        if (!SupportedAudioFormats.Contains(audioFormat))
            throw new ArgumentException($"Formato de audio no soportado: {audioFormat}", nameof(audioFormat));

        var primaryArtist = PrimaryArtist(song.Artist);
        var artistDir = Path.Combine(baseOutputDir, Sanitize(primaryArtist));
        var songDir = Path.Combine(artistDir, Sanitize(song.AlbumName));
        var logPath = Path.Combine(artistDir, "download.log");
        var safeName = Sanitize(song.Title);
        var outputPath = Path.Combine(songDir, $"{safeName}.{audioFormat}");

        // Si ya está descargada se salta por completo: ni búsqueda en YouTube, ni descarga, ni re-etiquetado
        if (System.IO.File.Exists(outputPath))
        {
            WriteLog(logPath, song, error: null, skipped: true);
            return DownloadOutcome.AlreadyExisted;
        }

        Directory.CreateDirectory(songDir);

        try
        {
            progress?.Report(new DownloadProgress("Buscando", 2));
            var videoId = await FindBestVideoAsync(song, ct).ConfigureAwait(false);

            // '%' es especial en las plantillas de yt-dlp: se duplica para que sea literal
            var outputTemplate = Path.Combine(songDir, safeName).Replace("%", "%%") + ".%(ext)s";

            progress?.Report(new DownloadProgress("Descargando", 5));
            var (exitCode, _, stderr) = await RunYtDlpAsync(
            [
                $"https://www.youtube.com/watch?v={videoId}",
                "-x",
                "--audio-format", audioFormat,
                "--audio-quality", "0",
                "--no-playlist",
                "--no-overwrites",
                "--newline",
                "-o", outputTemplate
            ], ct, line =>
            {
                if (progress is null) return;

                if (ParseDownloadPercent(line) is { } percent)
                    progress.Report(new DownloadProgress("Descargando", 5 + percent * 0.85));
                else if (line.StartsWith("[ExtractAudio]", StringComparison.Ordinal))
                    progress.Report(new DownloadProgress("Convirtiendo", 92));
            }).ConfigureAwait(false);

            if (exitCode != 0)
            {
                throw new InvalidOperationException(
                    string.IsNullOrEmpty(stderr)
                        ? $"yt-dlp terminó con código {exitCode}."
                        : $"yt-dlp (código {exitCode}): {stderr}");
            }

            if (System.IO.File.Exists(outputPath))
            {
                progress?.Report(new DownloadProgress("Etiquetando", 97));
                try
                {
                    await ApplyTagsAsync(outputPath, song, ct).ConfigureAwait(false);
                }
                catch (Exception ex) when (ex is not OperationCanceledException)
                {
                    // El archivo se descargó correctamente aunque no se hayan podido escribir las etiquetas
                    Debug.WriteLine($"[WARN] No se pudieron escribir etiquetas en {outputPath}: {ex.Message}");
                }
            }

            WriteLog(logPath, song, error: null);
            return DownloadOutcome.Downloaded;
        }
        catch (Exception ex) when (ex is not OperationCanceledException)
        {
            WriteLog(logPath, song, error: ex.Message);
            throw;
        }
    }

    private static string PrimaryArtist(string artists) => artists.Split(',')[0].Trim();

    private static async Task<string> FindBestVideoAsync(SongResult song, CancellationToken ct)
    {
        var query = $"{PrimaryArtist(song.Artist)} - {song.Title} audio";

        var (exitCode, stdout, stderr) = await RunYtDlpAsync(
        [
            $"ytsearch{SearchResults}:{query}",
            "--flat-playlist",
            "--encoding", "utf-8",
            "--print", "%(id)s\t%(duration)s\t%(channel)s\t%(title)s"
        ], ct).ConfigureAwait(false);

        if (exitCode != 0)
        {
            throw new InvalidOperationException(
                string.IsNullOrEmpty(stderr)
                    ? $"La búsqueda en YouTube terminó con código {exitCode}."
                    : $"Búsqueda en YouTube (código {exitCode}): {stderr}");
        }

        var candidates = ParseCandidates(stdout);
        if (candidates.Count == 0)
            throw new InvalidOperationException($"No se encontró en YouTube: {query}");

        return ChooseBestCandidate(candidates, song).Id;
    }

    // Formato de cada línea: id \t duración \t canal \t título
    internal static List<VideoCandidate> ParseCandidates(string stdout) =>
        stdout
            .Split('\n', StringSplitOptions.RemoveEmptyEntries | StringSplitOptions.TrimEntries)
            .Select(line => line.Split('\t', 4))
            .Where(parts => parts.Length == 4 && !string.IsNullOrWhiteSpace(parts[0]))
            .Select(parts => new VideoCandidate(
                parts[0],
                double.TryParse(parts[1], NumberStyles.Float, CultureInfo.InvariantCulture, out var d) ? d : null,
                parts[2] == "NA" ? string.Empty : parts[2],
                parts[3]))
            .ToList();

    // Elige el vídeo que mejor encaja: duración parecida a la de Spotify, preferencia por el audio
    // oficial y penalización de directos, covers, remixes, etc. salvo que la propia canción lo sea
    internal static VideoCandidate ChooseBestCandidate(IReadOnlyList<VideoCandidate> candidates, SongResult song)
    {
        if (candidates.Count == 0)
            throw new ArgumentException("No hay candidatos.", nameof(candidates));

        return candidates
            .Select((candidate, index) => (candidate, score: Score(candidate, index, song)))
            .MinBy(x => x.score)
            .candidate;
    }

    internal static double Score(VideoCandidate candidate, int index, SongResult song)
    {
        var title = Normalize(candidate.Title);
        var channel = Normalize(candidate.Channel);
        var spotifyTitle = Normalize(song.Title);
        var artist = Normalize(PrimaryArtist(song.Artist));

        // Sin duración de Spotify no hay con qué comparar: solo cuentan el resto de criterios
        var score = song.DurationMs <= 0
            ? 0
            : candidate.Duration is { } d
                ? Math.Abs(d - song.DurationMs / 1000.0)
                : MissingDurationPenalty;

        score += UnwantedVersionPenalty *
                 UnwantedVersionWords.Count(w => ContainsWord(title, w) && !ContainsWord(spotifyTitle, w));

        if (channel.EndsWith(" - topic", StringComparison.Ordinal))
            score -= TopicChannelBonus;
        else if (channel == artist || channel.Replace(" ", "") == artist.Replace(" ", "") + "vevo")
            score -= OfficialChannelBonus;

        if (OfficialAudioWords.Any(w => title.Contains(w, StringComparison.Ordinal)))
            score -= OfficialAudioBonus;
        else if (MusicVideoWords.Any(w => title.Contains(w, StringComparison.Ordinal)))
            score += MusicVideoPenalty;

        return score + index * RankPenalty;
    }

    // Minúsculas y sin tildes, para comparar "ROSALÍA" con "rosalia"
    internal static string Normalize(string text)
    {
        var decomposed = text.ToLowerInvariant().Normalize(NormalizationForm.FormD);
        var sb = new StringBuilder(decomposed.Length);
        foreach (var c in decomposed)
        {
            if (CharUnicodeInfo.GetUnicodeCategory(c) != UnicodeCategory.NonSpacingMark)
                sb.Append(c);
        }
        return sb.ToString().Normalize(NormalizationForm.FormC).Trim();
    }

    private static bool ContainsWord(string text, string word) =>
        Regex.IsMatch(text, $@"(?<!\w){Regex.Escape(word)}(?!\w)");

    [GeneratedRegex(@"^\[download\]\s+(\d+(?:\.\d+)?)%")]
    private static partial Regex DownloadPercentRegex();

    // "[download]  45.3% of 5.70MiB at 2.26MiB/s ETA 00:02" -> 45.3
    internal static double? ParseDownloadPercent(string line)
    {
        var match = DownloadPercentRegex().Match(line);
        return match.Success && double.TryParse(match.Groups[1].Value, NumberStyles.Float, CultureInfo.InvariantCulture, out var p)
            ? Math.Clamp(p, 0, 100)
            : null;
    }

    private static async Task<(int ExitCode, string Stdout, string Stderr)> RunYtDlpAsync(
        IEnumerable<string> arguments, CancellationToken ct, Action<string>? onOutputLine = null)
    {
        var psi = new ProcessStartInfo("yt-dlp")
        {
            RedirectStandardOutput = true,
            RedirectStandardError = true,
            StandardOutputEncoding = Encoding.UTF8,
            StandardErrorEncoding = Encoding.UTF8,
            UseShellExecute = false,
            CreateNoWindow = true
        };
        foreach (var argument in arguments)
            psi.ArgumentList.Add(argument);

        using var process = Process.Start(psi)
            ?? throw new InvalidOperationException("No se pudo iniciar yt-dlp.");

        // Al cancelar se mata yt-dlp junto con el ffmpeg que haya lanzado. Se hace en el propio
        // Cancel() (no en una continuación) para que funcione también al cerrar la ventana.
        await using var registration = ct.Register(() =>
        {
            try { process.Kill(entireProcessTree: true); }
            catch { /* el proceso ya había terminado */ }
        });

        var stdout = new StringBuilder();
        var stdoutTask = Task.Run(async () =>
        {
            // ReadLineAsync corta tanto en '\n' como en '\r', así que también separa las barras de progreso
            while (await process.StandardOutput.ReadLineAsync().ConfigureAwait(false) is { } line)
            {
                stdout.AppendLine(line);
                onOutputLine?.Invoke(line);
            }
        }, CancellationToken.None);
        var stderrTask = process.StandardError.ReadToEndAsync(CancellationToken.None);

        await process.WaitForExitAsync(ct).ConfigureAwait(false);
        await stdoutTask.ConfigureAwait(false);

        return (process.ExitCode, stdout.ToString().Trim(), (await stderrTask.ConfigureAwait(false)).Trim());
    }

    private static void WriteLog(string logPath, SongResult song, string? error, bool skipped = false)
    {
        var timestamp = DateTime.Now.ToString("yyyy-MM-dd HH:mm:ss");
        var sb = new StringBuilder();

        if (skipped)
        {
            sb.AppendLine($"[{timestamp}] SKIP  | {song.Title} | {song.AlbumName} | pista {song.TrackNumber} (ya existía)");
        }
        else if (error is null)
        {
            sb.AppendLine($"[{timestamp}] OK    | {song.Title} | {song.AlbumName} | pista {song.TrackNumber}");
        }
        else
        {
            sb.AppendLine($"[{timestamp}] ERROR | {song.Title} | {song.AlbumName} | pista {song.TrackNumber}");
            // Indentamos el detalle del error para que sea fácil de leer
            foreach (var line in error.Split('\n', StringSplitOptions.RemoveEmptyEntries))
                sb.AppendLine($"              {line.Trim()}");
        }

        lock (LogLock)
            System.IO.File.AppendAllText(logPath, sb.ToString(), Encoding.UTF8);
    }

    private static async Task ApplyTagsAsync(string filePath, SongResult song, CancellationToken ct)
    {
        byte[]? imageBytes = null;
        if (!string.IsNullOrEmpty(song.ImageUrl) && !CoverCache.TryGetValue(song.ImageUrl, out imageBytes))
        {
            imageBytes = await Http.GetByteArrayAsync(song.ImageUrl, ct).ConfigureAwait(false);
            CoverCache[song.ImageUrl] = imageBytes;
        }

        using var tagFile = TagLib.File.Create(filePath);

        tagFile.Tag.Title = song.Title;
        tagFile.Tag.Album = song.AlbumName;
        tagFile.Tag.Performers = song.Artist.Split(',').Select(a => a.Trim()).ToArray();
        tagFile.Tag.AlbumArtists = [PrimaryArtist(song.Artist)];
        tagFile.Tag.Track = song.TrackNumber;

        if (uint.TryParse(song.ReleaseDate.Split('-')[0], out var year))
            tagFile.Tag.Year = year;

        if (imageBytes is not null)
        {
            tagFile.Tag.Pictures =
            [
                new TagLib.Picture(new TagLib.ByteVector(imageBytes))
                {
                    Type = TagLib.PictureType.FrontCover,
                    MimeType = "image/jpeg"
                }
            ];
        }

        tagFile.Save();
    }

    internal static string Sanitize(string name)
    {
        var sanitized = string.Concat(name.Select(c => c < 32 || InvalidPathChars.Contains(c) ? '_' : c))
            .Trim()
            // Windows elimina los puntos y espacios finales, y la ruta dejaría de coincidir con la esperada
            .TrimEnd('.', ' ');

        if (string.IsNullOrWhiteSpace(sanitized))
            return "_";

        return ReservedNames.Contains(sanitized.Split('.')[0]) ? $"_{sanitized}" : sanitized;
    }
}
