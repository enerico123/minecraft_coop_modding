using System.IO;

namespace CopModLauncher.Services;

public static class DevService
{
    private const string DefaultRepo = @"C:\minecraft_coop_modding";

    private static bool IsRepo(string? path) =>
        !string.IsNullOrWhiteSpace(path) && File.Exists(Path.Combine(path, "pack.toml"));

    /// <summary>
    /// Retrouve le dossier du projet (mode développeur) : celui des paramètres, sinon celui vers lequel
    /// pointe kubejs dans l'instance de test, sinon l'emplacement par défaut de l'installeur. Null = pas de mode dev.
    /// </summary>
    public static string? FindRepo(LauncherSettings s)
    {
        if (IsRepo(s.RepoPath)) return s.RepoPath;

        try
        {
            var test = Path.Combine(GameService.InstanceDir(s.InstanceName + " - TEST"));
            var link = new DirectoryInfo(Path.Combine(PackInfo.MinecraftDir(test), "kubejs"));
            if (link.Exists && link.LinkTarget is { } target)
            {
                var repo = Path.GetDirectoryName(target.TrimEnd('\\', '/'));
                if (IsRepo(repo)) return repo;
            }
        }
        catch { /* on essaie la suite */ }

        return IsRepo(DefaultRepo) ? DefaultRepo : null;
    }
}
