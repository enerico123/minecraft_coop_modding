using System.Diagnostics;
using System.IO;
using Microsoft.Win32;

namespace CopModLauncher.Services;

/// <summary>Retrouve Prism Launcher sur le PC (mêmes endroits que l'installeur) et le lance.</summary>
public static class PrismService
{
    /// <summary>Dossier de données de Prism (comptes, instances…).</summary>
    public static string DataDir =>
        Path.Combine(Environment.GetFolderPath(Environment.SpecialFolder.ApplicationData), "PrismLauncher");

    public static string AccountsFile => Path.Combine(DataDir, "accounts.json");

    public static string? FindExe()
    {
        var folders = new List<string>();

        foreach (var hive in new[] { Registry.CurrentUser, Registry.LocalMachine })
        {
            try
            {
                using var key = hive.OpenSubKey(@"Software\Microsoft\Windows\CurrentVersion\Uninstall\PrismLauncher");
                if (key?.GetValue("InstallLocation") is string loc && loc.Length > 0) folders.Add(loc);
            }
            catch { /* clé illisible : on passe au suivant */ }
        }

        var local = Environment.GetFolderPath(Environment.SpecialFolder.LocalApplicationData);
        var pf = Environment.GetFolderPath(Environment.SpecialFolder.ProgramFiles);
        var home = Environment.GetFolderPath(Environment.SpecialFolder.UserProfile);
        folders.Add(Path.Combine(local, "Programs", "PrismLauncher"));
        folders.Add(Path.Combine(pf, "PrismLauncher"));
        folders.Add(Path.Combine(home, "scoop", "apps", "prismlauncher", "current"));

        return folders
            .Select(f => Path.Combine(f.Trim('"'), "prismlauncher.exe"))
            .FirstOrDefault(File.Exists);
    }

    /// <summary>Ouvre Prism (sans argument : sa fenêtre principale). Renvoie false si Prism est introuvable.</summary>
    public static bool OpenPrism()
    {
        var exe = FindExe();
        if (exe == null) return false;
        try
        {
            Process.Start(new ProcessStartInfo(exe) { UseShellExecute = true, WorkingDirectory = Path.GetDirectoryName(exe)! });
            return true;
        }
        catch { return false; }
    }
}
