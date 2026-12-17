using System.IO;
using System.Text.Json;

namespace CopModLauncher.Services;

/// <summary>Réglages du launcher, enregistrés dans %LOCALAPPDATA%\CopModLauncher\settings.json (aucun secret).</summary>
public sealed class LauncherSettings
{
    public string InstanceName { get; set; } = "Cop-Mod";
    public string ServerAddress { get; set; } = "92.5.60.236";
    public bool AutoJoinServer { get; set; } = true;
    public bool MinimizeDuringGame { get; set; } = true;
    public bool PlaySound { get; set; } = true;
    /// <summary>Dossier du projet (mode développeur). Vide = détection automatique.</summary>
    public string RepoPath { get; set; } = "";
    /// <summary>Dernier pseudo utilisé pour « Nouveau mod » (préfixe des branches).</summary>
    public string DevPseudo { get; set; } = "";

    private static string FilePath => Path.Combine(
        Environment.GetFolderPath(Environment.SpecialFolder.LocalApplicationData), "CopModLauncher", "settings.json");

    public static LauncherSettings Load()
    {
        try
        {
            if (File.Exists(FilePath))
                return JsonSerializer.Deserialize<LauncherSettings>(File.ReadAllText(FilePath)) ?? new LauncherSettings();
        }
        catch { /* fichier abîmé : valeurs par défaut */ }
        return new LauncherSettings();
    }

    public void Save()
    {
        try
        {
            Directory.CreateDirectory(Path.GetDirectoryName(FilePath)!);
            File.WriteAllText(FilePath, JsonSerializer.Serialize(this, new JsonSerializerOptions { WriteIndented = true }));
        }
        catch { /* pas bloquant */ }
    }
}
