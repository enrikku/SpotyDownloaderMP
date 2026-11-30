namespace SpotyDownloaderMP.ViewModels;

public enum SearchMode
{
    Artist,
    Track,
    Playlist,
    ArtistList
}

public partial class MainWindowViewModel : ObservableObject
{
    private readonly UserSettings settings = UserSettings.Load();
    private readonly DownloadService downloader = new();
    private CancellationTokenSource? downloadCts;

    public ObservableCollection<AlbumResult> Albums { get; } = [];
    public ObservableCollection<SongResult> Songs { get; } = [];
    public ObservableCollection<PlaylistResult> Playlists { get; } = [];

    // Canciones de la última descarga, con su estado y progreso
    public ObservableCollection<SongResult> Downloads { get; } = [];

    public MainWindowViewModel()
    {
        // Se asignan los campos (no las propiedades) para no volver a guardar los ajustes al arrancar
        formatIndex = Math.Max(0, Array.IndexOf(DownloadService.SupportedAudioFormats, settings.AudioFormat));
        outputDir = string.IsNullOrWhiteSpace(settings.OutputDir) ? DownloadService.GetDefaultMusicDir() : settings.OutputDir;
        parallelDownloads = settings.ParallelDownloads;
        clientId = settings.ClientId ?? string.Empty;
        clientSecret = settings.ClientSecret ?? string.Empty;
        artistListText = settings.ArtistList ?? string.Empty;

        Downloads.CollectionChanged += (_, _) => OnPropertyChanged(nameof(HasDownloads));
    }

    // ---------- Estado general ----------

    [ObservableProperty]
    private string statusText = "Listo para buscar.";

    [ObservableProperty]
    private string versionText = "Comprobando versiones...";

    [ObservableProperty]
    private double overallProgress;

    [ObservableProperty]
    private string downloadsTitle = "Cola de descarga";

    [ObservableProperty]
    [NotifyPropertyChangedFor(nameof(IsIdle))]
    [NotifyCanExecuteChangedFor(nameof(SearchCommand), nameof(DownloadCommand), nameof(RetryFailedCommand), nameof(CancelCommand))]
    private bool isDownloading;

    [ObservableProperty]
    [NotifyPropertyChangedFor(nameof(IsIdle))]
    [NotifyCanExecuteChangedFor(nameof(SearchCommand), nameof(DownloadCommand), nameof(RetryFailedCommand))]
    private bool isSearching;

    [ObservableProperty]
    [NotifyCanExecuteChangedFor(nameof(CancelCommand))]
    private bool isCancelling;

    [ObservableProperty]
    [NotifyPropertyChangedFor(nameof(RetryFailedText))]
    [NotifyCanExecuteChangedFor(nameof(RetryFailedCommand))]
    private int retryableCount;

    public bool IsIdle => !IsDownloading && !IsSearching;
    public bool HasDownloads => Downloads.Count > 0;
    public string RetryFailedText => $"Reintentar fallidas ({RetryableCount})";

    // ---------- Búsqueda ----------

    [ObservableProperty]
    [NotifyPropertyChangedFor(nameof(Mode), nameof(IsArtistMode), nameof(IsTrackMode), nameof(IsPlaylistMode),
        nameof(IsArtistListMode), nameof(IsSearchMode), nameof(SearchWatermark), nameof(ResultsTitle))]
    private int searchModeIndex;

    [ObservableProperty]
    private string? searchQuery;

    public SearchMode Mode => (SearchMode)SearchModeIndex;
    public bool IsArtistMode => Mode == SearchMode.Artist;
    public bool IsTrackMode => Mode == SearchMode.Track;
    public bool IsPlaylistMode => Mode == SearchMode.Playlist;
    public bool IsArtistListMode => Mode == SearchMode.ArtistList;

    // En el modo lista no se busca: se descarga directamente lo que haya en la lista
    public bool IsSearchMode => !IsArtistListMode;

    // Un artista por línea; se recuerda entre sesiones
    [ObservableProperty]
    private string artistListText;

    partial void OnArtistListTextChanged(string value)
    {
        settings.ArtistList = value;
        SaveSettings();
    }

    public string SearchWatermark => Mode switch
    {
        SearchMode.Track => "Escribe el nombre de una canción...",
        SearchMode.Playlist => "Escribe el nombre de una playlist o pega su enlace de Spotify...",
        _ => "Escribe el nombre de un artista..."
    };

    public string ResultsTitle => Mode switch
    {
        SearchMode.Track => "Canciones",
        SearchMode.Playlist => "Playlists",
        SearchMode.ArtistList => "Lista de artistas",
        _ => "Álbumes"
    };

    partial void OnSearchModeIndexChanged(int value)
    {
        ClearResults();
        StatusText = "Listo para buscar.";
    }

    // ---------- Ajustes ----------

    [ObservableProperty]
    private int formatIndex;

    [ObservableProperty]
    private string outputDir;

    // decimal? porque es lo que usa NumericUpDown
    [ObservableProperty]
    private decimal? parallelDownloads;

    [ObservableProperty]
    private bool isSettingsOpen;

    [ObservableProperty]
    private string clientId;

    [ObservableProperty]
    private string clientSecret;

    public string SelectedFormat => DownloadService.SupportedAudioFormats[Math.Clamp(FormatIndex, 0, DownloadService.SupportedAudioFormats.Length - 1)];
    public int MinParallelDownloads => UserSettings.MinParallelDownloads;
    public int MaxParallelDownloads => UserSettings.MaxParallelDownloads;

    partial void OnFormatIndexChanged(int value)
    {
        settings.AudioFormat = SelectedFormat;
        SaveSettings();
    }

    partial void OnOutputDirChanged(string value)
    {
        settings.OutputDir = value;
        SaveSettings();
    }

    partial void OnParallelDownloadsChanged(decimal? value)
    {
        settings.ParallelDownloads = Math.Clamp((int)(value ?? 3), UserSettings.MinParallelDownloads, UserSettings.MaxParallelDownloads);
        SaveSettings();
    }

    [RelayCommand]
    private void ToggleSettings() => IsSettingsOpen = !IsSettingsOpen;

    [RelayCommand]
    private void SaveCredentials()
    {
        settings.ClientId = string.IsNullOrWhiteSpace(ClientId) ? null : ClientId.Trim();
        settings.ClientSecret = string.IsNullOrWhiteSpace(ClientSecret) ? null : ClientSecret.Trim();
        SpotifyClientFactory.Reset();

        if (SaveSettings())
        {
            StatusText = settings.ClientId is null
                ? "Credenciales borradas: se usarán las de appsettings.json si existen."
                : "Credenciales de Spotify guardadas.";
            IsSettingsOpen = false;
        }
    }

    [RelayCommand]
    private void ResetOutputDir() => OutputDir = DownloadService.GetDefaultMusicDir();

    private bool SaveSettings()
    {
        try
        {
            settings.Save();
            return true;
        }
        catch (Exception ex) when (ex is IOException or UnauthorizedAccessException)
        {
            StatusText = $"No se pudieron guardar los ajustes: {ex.Message}";
            return false;
        }
    }

    // ---------- Versiones y yt-dlp ----------

    public async Task InitializeAsync()
    {
        var appVersion = Assembly.GetExecutingAssembly().GetName().Version;
        var appVersionText = appVersion is null ? "" : $"v{appVersion.Major}.{appVersion.Minor}.{appVersion.Build}";

        string ytDlpText;
        try
        {
            ytDlpText = $"yt-dlp {await Task.Run(DownloadService.VerifyYtDlp)}";
        }
        catch (FileNotFoundException)
        {
            ytDlpText = "yt-dlp no encontrado";
        }

        string ffmpegText;
        try
        {
            ffmpegText = $"ffmpeg {await Task.Run(DownloadService.VerifyFfmpeg)}";
        }
        catch (FileNotFoundException)
        {
            ffmpegText = "ffmpeg no encontrado";
        }

        VersionText = $"{appVersionText} · {ytDlpText} · {ffmpegText}";
    }

    [RelayCommand]
    private async Task UpdateYtDlpAsync()
    {
        StatusText = "Actualizando yt-dlp...";

        try
        {
            var resultado = await DownloadService.UpdateYtDlpAsync();
            StatusText = $"yt-dlp: {resultado}";
            await InitializeAsync();
        }
        catch (Exception ex)
        {
            StatusText = $"Error al actualizar yt-dlp: {ex.Message}";
        }
    }

    // ---------- Búsqueda ----------

    private bool CanSearch() => IsIdle;

    [RelayCommand(CanExecute = nameof(CanSearch))]
    private async Task SearchAsync()
    {
        if (IsArtistListMode)
            return;

        var query = SearchQuery?.Trim();
        if (string.IsNullOrWhiteSpace(query))
        {
            StatusText = Mode switch
            {
                SearchMode.Track => "Escribe el nombre de una canción.",
                SearchMode.Playlist => "Escribe el nombre de una playlist o pega su enlace.",
                _ => "Escribe el nombre de un artista."
            };
            return;
        }

        // Un enlace de playlist funciona desde cualquier modo: se cambia a Playlist automáticamente
        var playlistId = SpotifyLinks.TryGetPlaylistId(query, out var id) ? id : null;
        if (playlistId is not null && Mode != SearchMode.Playlist)
            SearchModeIndex = (int)SearchMode.Playlist;

        IsSearching = true;
        ClearResults();

        try
        {
            var spotify = SpotifyClientFactory.GetClient(settings);

            if (playlistId is not null)
            {
                await LoadPlaylistByIdAsync(spotify, playlistId);
                return;
            }

            switch (Mode)
            {
                case SearchMode.Track:
                    await SearchTracksAsync(spotify, query);
                    break;

                case SearchMode.Playlist:
                    await SearchPlaylistsAsync(spotify, query);
                    break;

                default:
                    await SearchArtistAsync(spotify, query);
                    break;
            }
        }
        catch (Exception ex)
        {
            StatusText = $"Error: {ex.Message}";
        }
        finally
        {
            IsSearching = false;
        }
    }

    private void ClearResults()
    {
        Albums.Clear();
        Songs.Clear();
        Playlists.Clear();
    }

    private async Task SearchArtistAsync(SpotifyClient spotify, string query)
    {
        StatusText = "Buscando álbumes...";

        var discografia = await GetDiscographyAsync(spotify, query);
        if (discografia is null)
        {
            StatusText = "No se encontró ningún artista con ese nombre.";
            return;
        }

        foreach (var album in discografia.Albums)
            Albums.Add(album);

        var omitidos = discografia.Collaborations > 0
            ? $" (se han omitido {discografia.Collaborations} lanzamientos de otros artistas en los que solo colabora)"
            : string.Empty;
        StatusText = $"{Albums.Count} álbumes encontrados{omitidos}. Selecciona los que quieras descargar.";
    }

    private sealed record ArtistDiscography(FullArtist Artist, List<AlbumResult> Albums, int Collaborations);

    // Busca el artista y devuelve sus álbumes y singles propios; null si no existe
    private static async Task<ArtistDiscography?> GetDiscographyAsync(SpotifyClient spotify, string query, CancellationToken ct = default)
    {
        var searchResult = await spotify.Search.Item(new SearchRequest(SearchRequest.Types.Artist, query), ct);
        var artist = searchResult.Artists.Items?.FirstOrDefault();
        if (artist is null)
            return null;

        var albumsRequest = new ArtistsAlbumsRequest
        {
            IncludeGroupsParam = ArtistsAlbumsRequest.IncludeGroups.Album
                                 | ArtistsAlbumsRequest.IncludeGroups.Single,
            Limit = 50
        };

        var albumsResponse = await spotify.Artists.GetAlbums(artist.Id, albumsRequest, ct);
        if (albumsResponse?.Items is null)
            throw new InvalidOperationException($"no se pudieron obtener los álbumes de {artist.Name}");

        // La primera página no trae todo si el artista tiene muchos álbumes y singles
        var albums = await spotify.PaginateAll(albumsResponse, cancellationToken: ct);

        // Evitar duplicados (Spotify repite álbumes por cada mercado/edición)
        var vistos = new HashSet<string>();
        var resultado = new List<AlbumResult>();
        var colaboraciones = 0;

        foreach (var album in albums)
        {
            // Spotify incluye en los singles/álbumes del artista los lanzamientos de otros
            // en los que solo colabora (p. ej. un single de Albert Pla con Kase O).
            // Solo nos quedamos con los que tienen al artista buscado como artista principal.
            if (album.Artists?.FirstOrDefault()?.Id != artist.Id)
            {
                colaboraciones++;
                continue;
            }

            if (!vistos.Add(album.Name))
                continue;

            resultado.Add(new AlbumResult
            {
                Id = album.Id,
                Name = album.Name,
                ReleaseDate = album.ReleaseDate,
                AlbumType = album.AlbumType,
                TotalTracks = album.TotalTracks,
                ImageUrl = album.Images?.FirstOrDefault()?.Url ?? string.Empty
            });
        }

        return new ArtistDiscography(artist, resultado, colaboraciones);
    }

    private async Task SearchTracksAsync(SpotifyClient spotify, string query)
    {
        StatusText = "Buscando canciones...";

        var searchResult = await spotify.Search.Item(
            new SearchRequest(SearchRequest.Types.Track, query) { Limit = 50 });

        foreach (var track in searchResult.Tracks.Items ?? [])
            Songs.Add(MapTrack(track));

        StatusText = Songs.Count == 0
            ? "No se encontraron canciones con ese nombre."
            : $"{Songs.Count} canciones encontradas. Selecciona las que quieras descargar.";
    }

    private async Task SearchPlaylistsAsync(SpotifyClient spotify, string query)
    {
        StatusText = "Buscando playlists...";

        var searchResult = await spotify.Search.Item(
            new SearchRequest(SearchRequest.Types.Playlist, query) { Limit = 50 });

        // La búsqueda de playlists de Spotify a veces devuelve elementos nulos
        foreach (var playlist in (searchResult.Playlists.Items ?? []).Where(p => p is not null))
        {
            Playlists.Add(new PlaylistResult
            {
                Id = playlist.Id ?? string.Empty,
                Name = playlist.Name ?? "Sin nombre",
                Owner = playlist.Owner?.DisplayName ?? "Desconocido",
                TotalTracks = playlist.Items?.Total ?? 0,
                ImageUrl = playlist.Images?.FirstOrDefault()?.Url ?? string.Empty
            });
        }

        StatusText = Playlists.Count == 0
            ? "No se encontraron playlists con ese nombre."
            : $"{Playlists.Count} playlists encontradas. Selecciona las que quieras descargar.";
    }

    private async Task LoadPlaylistByIdAsync(SpotifyClient spotify, string playlistId)
    {
        StatusText = "Cargando playlist...";

        FullPlaylist playlist;
        try
        {
            playlist = await spotify.Playlists.Get(playlistId);
        }
        catch (APIException ex)
        {
            // Con Client Credentials no se pueden leer playlists privadas ni las que genera Spotify
            StatusText = $"No se pudo abrir la playlist ({ex.Message}). Comprueba que sea pública; " +
                         "las playlists generadas por Spotify (Daily Mix, Descubrimiento semanal...) no están disponibles.";
            return;
        }

        Playlists.Add(new PlaylistResult
        {
            Id = playlist.Id ?? playlistId,
            Name = playlist.Name ?? "Sin nombre",
            Owner = playlist.Owner?.DisplayName ?? "Desconocido",
            TotalTracks = playlist.Items?.Total ?? 0,
            ImageUrl = playlist.Images?.FirstOrDefault()?.Url ?? string.Empty
        });

        StatusText = $"Playlist \"{Playlists[0].Name}\" cargada. Pulsa Descargar para bajar sus canciones.";
    }

    private static SongResult MapTrack(FullTrack track, string? fallbackAlbumName = null, string? fallbackImageUrl = null) => new()
    {
        SpotifyId = track.Id ?? string.Empty,
        Title = track.Name,
        Artist = string.Join(", ", track.Artists.Select(a => a.Name)),
        AlbumName = track.Album?.Name ?? fallbackAlbumName ?? string.Empty,
        ImageUrl = track.Album?.Images?.FirstOrDefault()?.Url ?? fallbackImageUrl ?? string.Empty,
        ReleaseDate = track.Album?.ReleaseDate ?? string.Empty,
        TrackNumber = (uint)track.TrackNumber,
        DurationMs = track.DurationMs,
        Duration = TimeSpan.FromMilliseconds(track.DurationMs).ToString(@"mm\:ss")
    };

    // ---------- Selección ----------

    [RelayCommand]
    private void SelectAll() => SetSelection(true);

    [RelayCommand]
    private void DeselectAll() => SetSelection(false);

    private void SetSelection(bool selected)
    {
        switch (Mode)
        {
            case SearchMode.Track:
                foreach (var song in Songs) song.IsSelected = selected;
                break;

            case SearchMode.Playlist:
                foreach (var playlist in Playlists) playlist.IsSelected = selected;
                break;

            default:
                foreach (var album in Albums) album.IsSelected = selected;
                break;
        }
    }

    // ---------- Descarga ----------

    private bool CanStartDownload() => IsIdle;
    private bool CanRetryFailed() => IsIdle && RetryableCount > 0;
    private bool CanCancel() => IsDownloading && !IsCancelling;

    [RelayCommand(CanExecute = nameof(CanStartDownload))]
    private async Task DownloadAsync()
    {
        if (IsArtistListMode)
        {
            await DownloadArtistListAsync();
            return;
        }

        var haySeleccion = Mode switch
        {
            SearchMode.Track => Songs.Any(s => s.IsSelected),
            SearchMode.Playlist => Playlists.Any(p => p.IsSelected),
            _ => Albums.Any(a => a.IsSelected)
        };

        if (!haySeleccion)
        {
            StatusText = Mode switch
            {
                SearchMode.Track => "No hay canciones seleccionadas.",
                SearchMode.Playlist => "No hay playlists seleccionadas.",
                _ => "No hay álbumes seleccionados."
            };
            return;
        }

        // Álbumes o playlists que no se pudieron leer de Spotify; se avisa al final sin parar el resto
        var avisos = new List<string>();

        await RunDownloadSessionAsync(async ct =>
        {
            var spotify = SpotifyClientFactory.GetClient(settings);

            // Fase 1: recopilar todas las canciones a descargar según el modo activo
            var canciones = Mode switch
            {
                SearchMode.Track => Songs.Where(s => s.IsSelected).ToList(),
                SearchMode.Playlist => await CollectSongsFromPlaylistsAsync(spotify, avisos, ct),
                _ => await CollectSongsFromAlbumsAsync(spotify, Albums.Where(a => a.IsSelected).ToList(), avisos, ct)
            };

            // La misma canción puede estar en varias playlists seleccionadas
            var unicas = Deduplicate(canciones);
            var duplicadas = canciones.Count - unicas.Count;
            if (duplicadas > 0)
                avisos.Add($"{duplicadas} canciones repetidas se descargan una sola vez");

            Downloads.Clear();
            foreach (var cancion in unicas)
                Downloads.Add(cancion);

            return unicas;
        }, avisos);
    }

    // Un artista por línea; se ignoran las líneas vacías, las que empiezan por # y los repetidos
    internal static List<string> ParseArtistList(string? text) =>
        (text ?? string.Empty)
            .Split('\n')
            .Select(l => l.Trim())
            .Where(l => l.Length > 0 && !l.StartsWith('#'))
            .Distinct(StringComparer.OrdinalIgnoreCase)
            .ToList();

    // Descarga la discografía completa de cada artista de la lista, uno detrás de otro
    private async Task DownloadArtistListAsync()
    {
        var artistas = ParseArtistList(ArtistListText);
        if (artistas.Count == 0)
        {
            StatusText = "La lista está vacía: escribe un artista por línea o carga un archivo .txt.";
            return;
        }

        using var cts = new CancellationTokenSource();
        downloadCts = cts;
        var ct = cts.Token;

        IsDownloading = true;
        IsCancelling = false;
        OverallProgress = 0;
        Downloads.Clear();

        var avisos = new List<string>();
        var procesados = 0;

        try
        {
            StatusText = "Comprobando yt-dlp y ffmpeg...";
            await Task.Run(() =>
            {
                DownloadService.VerifyYtDlp();
                DownloadService.VerifyFfmpeg();
            }, ct);

            var spotify = SpotifyClientFactory.GetClient(settings);

            for (var i = 0; i < artistas.Count; i++)
            {
                ct.ThrowIfCancellationRequested();

                var nombre = artistas[i];
                var prefijo = $"Artista {i + 1}/{artistas.Count} ({nombre})";
                StatusText = $"{prefijo}: buscando su discografía...";

                ArtistDiscography? discografia;
                try
                {
                    discografia = await GetDiscographyAsync(spotify, nombre, ct);
                }
                catch (Exception ex) when (ex is APIException or InvalidOperationException)
                {
                    avisos.Add($"\"{nombre}\": {ex.Message}");
                    continue;
                }

                if (discografia is null)
                {
                    avisos.Add($"no se encontró \"{nombre}\"");
                    continue;
                }

                // Spotify devuelve el artista más parecido; si el nombre no coincide se avisa por si es otro
                if (!string.Equals(discografia.Artist.Name, nombre, StringComparison.OrdinalIgnoreCase))
                    avisos.Add($"\"{nombre}\" se descargó como \"{discografia.Artist.Name}\"");

                var canciones = Deduplicate(
                    await CollectSongsFromAlbumsAsync(spotify, discografia.Albums, avisos, ct));
                if (canciones.Count == 0)
                {
                    avisos.Add($"\"{discografia.Artist.Name}\" no tiene canciones propias");
                    continue;
                }

                foreach (var cancion in canciones)
                    Downloads.Add(cancion);

                StatusText = $"{prefijo}: descargando {canciones.Count} canciones ({settings.ParallelDownloads} a la vez)...";
                await DownloadBatchAsync(canciones, ct);
                ct.ThrowIfCancellationRequested();

                procesados++;
            }

            StatusText = WithWarnings($"Lista terminada ({procesados}/{artistas.Count} artistas). " +
                                      Summary(Downloads.ToList(), cancelled: false), avisos);
        }
        catch (OperationCanceledException)
        {
            StatusText = Downloads.Count == 0
                ? "Descarga cancelada."
                : $"Lista cancelada ({procesados}/{artistas.Count} artistas completos). " +
                  Summary(Downloads.ToList(), cancelled: true);
        }
        catch (Exception ex)
        {
            StatusText = $"Error: {ex.Message}";
        }
        finally
        {
            downloadCts = null;
            IsDownloading = false;
            IsCancelling = false;
            RetryableCount = Downloads.Count(s => SongStatus.IsRetryable(s.Status));
        }
    }

    [RelayCommand(CanExecute = nameof(CanRetryFailed))]
    private Task RetryFailedAsync() =>
        RunDownloadSessionAsync(_ =>
            Task.FromResult(Downloads.Where(s => SongStatus.IsRetryable(s.Status)).ToList()), []);

    [RelayCommand(CanExecute = nameof(CanCancel))]
    private void Cancel()
    {
        IsCancelling = true;
        StatusText = "Cancelando...";
        downloadCts?.Cancel();
    }

    // Al cerrar la ventana: mata el yt-dlp en curso para que no siga descargando con la app cerrada
    public void CancelDownloads() => downloadCts?.Cancel();

    // Comprueba las herramientas, obtiene las canciones con 'collect' y las descarga en paralelo
    private async Task RunDownloadSessionAsync(
        Func<CancellationToken, Task<List<SongResult>>> collect, List<string> avisos)
    {
        using var cts = new CancellationTokenSource();
        downloadCts = cts;
        var ct = cts.Token;

        IsDownloading = true;
        IsCancelling = false;
        OverallProgress = 0;

        List<SongResult> canciones = [];

        try
        {
            StatusText = "Comprobando yt-dlp y ffmpeg...";
            await Task.Run(() =>
            {
                DownloadService.VerifyYtDlp();
                DownloadService.VerifyFfmpeg();
            }, ct);

            canciones = await collect(ct);

            if (canciones.Count == 0)
            {
                StatusText = WithWarnings("No hay canciones que descargar.", avisos);
                return;
            }

            StatusText = $"Descargando {canciones.Count} canciones ({settings.ParallelDownloads} a la vez)...";
            await DownloadBatchAsync(canciones, ct);

            StatusText = WithWarnings(Summary(canciones, ct.IsCancellationRequested), avisos);
        }
        catch (OperationCanceledException)
        {
            StatusText = canciones.Count == 0 ? "Descarga cancelada." : Summary(canciones, cancelled: true);
        }
        catch (Exception ex)
        {
            StatusText = $"Error: {ex.Message}";
        }
        finally
        {
            downloadCts = null;
            IsDownloading = false;
            IsCancelling = false;
            RetryableCount = Downloads.Count(s => SongStatus.IsRetryable(s.Status));
        }
    }

    private async Task DownloadBatchAsync(IReadOnlyList<SongResult> batch, CancellationToken ct)
    {
        var outputDir = OutputDir;
        var audioFormat = SelectedFormat;
        using var semaphore = new SemaphoreSlim(settings.ParallelDownloads);

        foreach (var song in batch)
        {
            song.Status = SongStatus.Pending;
            song.Progress = 0;
            song.Error = null;
        }
        UpdateBatchProgress(batch);

        // Todo esto corre en el hilo de la interfaz; el trabajo pesado (yt-dlp, etiquetas) va en segundo plano
        async Task ProcessAsync(SongResult song)
        {
            var finished = false;
            var progress = new Progress<DownloadProgress>(p =>
            {
                // Un aviso de progreso puede llegar después de que la canción haya terminado
                if (finished) return;
                song.Status = p.Stage;
                song.Progress = p.Percent;
                UpdateBatchProgress(batch);
            });

            song.IsActive = true;
            try
            {
                var outcome = await downloader.DownloadAsync(song, outputDir, audioFormat, progress, ct);
                song.Status = outcome == DownloadOutcome.AlreadyExisted ? SongStatus.AlreadyExisted : SongStatus.Completed;
                song.Progress = 100;
            }
            catch (OperationCanceledException)
            {
                song.Status = SongStatus.Cancelled;
                song.Progress = 0;
            }
            catch (Exception ex)
            {
                song.Status = SongStatus.Failed;
                song.Error = ex.Message;
                song.Progress = 0;
            }
            finally
            {
                finished = true;
                song.IsActive = false;
                semaphore.Release();
                UpdateBatchProgress(batch);
            }
        }

        // Se arrancan en orden y como mucho N a la vez
        var tasks = new List<Task>();
        foreach (var song in batch)
        {
            try
            {
                await semaphore.WaitAsync(ct);
            }
            catch (OperationCanceledException)
            {
                break;
            }

            tasks.Add(ProcessAsync(song));
        }

        await Task.WhenAll(tasks);

        // Las que no llegaron a empezar
        foreach (var song in batch.Where(s => s.Status == SongStatus.Pending))
            song.Status = SongStatus.Cancelled;

        UpdateBatchProgress(batch);
    }

    private void UpdateBatchProgress(IReadOnlyList<SongResult> batch)
    {
        if (batch.Count == 0) return;

        // Las fallidas cuentan como terminadas para que la barra llegue al final
        var terminadas = batch.Count(s => SongStatus.IsDone(s.Status) || s.Status == SongStatus.Failed);
        OverallProgress = batch.Sum(s => SongStatus.IsDone(s.Status) || s.Status == SongStatus.Failed ? 100 : s.Progress) / batch.Count;
        DownloadsTitle = $"Cola de descarga ({terminadas}/{batch.Count})";
    }

    private string Summary(IReadOnlyList<SongResult> batch, bool cancelled)
    {
        var descargadas = batch.Count(s => s.Status == SongStatus.Completed);
        var existian = batch.Count(s => s.Status == SongStatus.AlreadyExisted);
        var fallidas = batch.Count(s => s.Status == SongStatus.Failed);

        var partes = new List<string> { $"{descargadas}/{batch.Count} descargadas" };
        if (existian > 0) partes.Add($"{existian} ya existían");
        if (fallidas > 0) partes.Add($"{fallidas} fallaron (pasa el ratón por encima para ver el error)");

        var prefijo = cancelled ? "Descarga cancelada: " : string.Empty;
        return $"{prefijo}{string.Join(", ", partes)}. Carpeta: {OutputDir}";
    }

    private static string WithWarnings(string text, List<string> avisos) =>
        avisos.Count == 0 ? text : $"{text} Avisos: {string.Join("; ", avisos)}";

    internal static List<SongResult> Deduplicate(IEnumerable<SongResult> songs)
    {
        var vistas = new HashSet<string>(StringComparer.OrdinalIgnoreCase);
        return songs
            .Where(s => vistas.Add(string.IsNullOrEmpty(s.SpotifyId)
                ? $"{s.Title}|{s.Artist}|{s.AlbumName}"
                : s.SpotifyId))
            .ToList();
    }

    private async Task<List<SongResult>> CollectSongsFromAlbumsAsync(
        SpotifyClient spotify, IReadOnlyList<AlbumResult> seleccionados, List<string> avisos, CancellationToken ct)
    {
        var canciones = new List<SongResult>();

        for (int i = 0; i < seleccionados.Count; i++)
        {
            ct.ThrowIfCancellationRequested();

            var album = seleccionados[i];
            StatusText = $"Obteniendo canciones de \"{album.Name}\" ({i + 1}/{seleccionados.Count})...";

            IList<SimpleTrack> tracks;
            try
            {
                var firstPage = await spotify.Albums.GetTracks(album.Id, new AlbumTracksRequest { Limit = 50 }, ct);
                if (firstPage?.Items == null)
                {
                    avisos.Add($"no se pudieron obtener las canciones de \"{album.Name}\"");
                    continue;
                }

                // Sin paginar, los álbumes largos se quedarían en la primera página
                tracks = await spotify.PaginateAll(firstPage, cancellationToken: ct);
            }
            catch (APIException ex)
            {
                avisos.Add($"\"{album.Name}\": {ex.Message}");
                continue;
            }

            foreach (var track in tracks)
            {
                canciones.Add(new SongResult
                {
                    SpotifyId = track.Id ?? string.Empty,
                    Title = track.Name,
                    Artist = string.Join(", ", track.Artists.Select(a => a.Name)),
                    AlbumName = album.Name,
                    ImageUrl = album.ImageUrl,
                    ReleaseDate = album.ReleaseDate,
                    TrackNumber = (uint)track.TrackNumber,
                    DurationMs = track.DurationMs,
                    Duration = TimeSpan.FromMilliseconds(track.DurationMs).ToString(@"mm\:ss")
                });
            }
        }

        return canciones;
    }

    private async Task<List<SongResult>> CollectSongsFromPlaylistsAsync(SpotifyClient spotify, List<string> avisos, CancellationToken ct)
    {
        var seleccionadas = Playlists.Where(p => p.IsSelected).ToList();
        var canciones = new List<SongResult>();

        for (int i = 0; i < seleccionadas.Count; i++)
        {
            ct.ThrowIfCancellationRequested();

            var playlist = seleccionadas[i];
            StatusText = $"Obteniendo canciones de \"{playlist.Name}\" ({i + 1}/{seleccionadas.Count})...";

            IList<PlaylistTrack<IPlayableItem>> items;
            try
            {
                var firstPage = await spotify.Playlists.GetPlaylistItems(playlist.Id, ct);
                if (firstPage?.Items == null)
                {
                    avisos.Add($"no se pudieron obtener las canciones de \"{playlist.Name}\"");
                    continue;
                }

                items = await spotify.PaginateAll(firstPage, cancellationToken: ct);
            }
            catch (APIException ex)
            {
                // Spotify no deja leer algunas playlists (p. ej. las generadas por algoritmo) con Client Credentials
                avisos.Add($"\"{playlist.Name}\": {ex.Message}");
                continue;
            }

            foreach (var item in items)
            {
                if (item.Track is not FullTrack track)
                    continue;

                canciones.Add(MapTrack(track, playlist.Name, playlist.ImageUrl));
            }
        }

        return canciones;
    }
}
