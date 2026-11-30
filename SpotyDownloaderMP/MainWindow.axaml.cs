using Avalonia.Platform.Storage;

namespace SpotyDownloaderMP;

public partial class MainWindow : Window
{
    private readonly MainWindowViewModel viewModel = new();

    public MainWindow()
    {
        InitializeComponent();
        DataContext = viewModel;
        _ = viewModel.InitializeAsync();
    }

    protected override void OnClosing(WindowClosingEventArgs e)
    {
        viewModel.CancelDownloads();
        base.OnClosing(e);
    }

    private void SearchBox_OnKeyDown(object? sender, KeyEventArgs e)
    {
        if (e.Key == Key.Enter && viewModel.SearchCommand.CanExecute(null))
            viewModel.SearchCommand.Execute(null);
    }

    private async void LoadArtistListButton_OnClick(object? sender, RoutedEventArgs e)
    {
        var files = await StorageProvider.OpenFilePickerAsync(new FilePickerOpenOptions
        {
            Title = "Elige un archivo con un artista por línea",
            AllowMultiple = false,
            FileTypeFilter = [new FilePickerFileType("Texto") { Patterns = ["*.txt"] }, FilePickerFileTypes.All]
        });

        var file = files.FirstOrDefault();
        if (file is null)
            return;

        try
        {
            await using var stream = await file.OpenReadAsync();
            using var reader = new StreamReader(stream);
            viewModel.ArtistListText = (await reader.ReadToEndAsync()).Replace("\r\n", "\n");
        }
        catch (Exception ex) when (ex is IOException or UnauthorizedAccessException)
        {
            viewModel.StatusText = $"No se pudo leer el archivo: {ex.Message}";
        }
    }

    // El selector de carpetas necesita la ventana, por eso vive aquí y no en el ViewModel
    private async void ChangeOutputDirButton_OnClick(object? sender, RoutedEventArgs e)
    {
        var folders = await StorageProvider.OpenFolderPickerAsync(new FolderPickerOpenOptions
        {
            Title = "Elige la carpeta de descargas",
            AllowMultiple = false,
            SuggestedStartLocation = await StorageProvider.TryGetFolderFromPathAsync(viewModel.OutputDir)
        });

        var path = folders.FirstOrDefault()?.TryGetLocalPath();
        if (!string.IsNullOrEmpty(path))
            viewModel.OutputDir = path;
    }
}
