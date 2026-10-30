namespace SpotyDownloaderMP.Clases;

// Textos de estado que se muestran en la cola de descarga
public static class SongStatus
{
    public const string Pending = "Pendiente";
    public const string Completed = "Completado";
    public const string AlreadyExisted = "Ya existía";
    public const string Failed = "Error";
    public const string Cancelled = "Cancelado";

    // Ha terminado y no hay que volver a intentarla
    public static bool IsDone(string status) => status is Completed or AlreadyExisted;

    // Se puede reintentar con "Reintentar fallidas"
    public static bool IsRetryable(string status) => status is Failed or Cancelled;
}
