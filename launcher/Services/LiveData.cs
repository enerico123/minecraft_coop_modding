namespace CopModLauncher.Services;

/// <summary>
/// Dernières données connues (serveur et nouveautés), partagées entre les écrans :
/// quand on revient sur l'accueil, il s'affiche immédiatement sans attendre le réseau.
/// </summary>
public static class LiveData
{
    public static ServerStatus? Server { get; private set; }
    public static IReadOnlyList<NewsItem> News { get; private set; } = Array.Empty<NewsItem>();

    public static event Action? ServerChanged;
    public static event Action? NewsChanged;

    public static void SetServer(ServerStatus status) { Server = status; ServerChanged?.Invoke(); }
    public static void SetNews(IReadOnlyList<NewsItem> news) { News = news; NewsChanged?.Invoke(); }
}
