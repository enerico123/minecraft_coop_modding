using System.Diagnostics;
using System.IO;
using System.Management;

namespace CopModLauncher.Services;

public enum GamePhase { None, UpdatingMods, Running }

/// <summary>Lance l'instance via Prism et suit son état (mise à jour des mods, jeu en cours).</summary>
public static class GameService
{
    public static string InstanceDir(string instanceName) =>
        Path.Combine(PrismService.DataDir, "instances", instanceName);

    public static bool InstanceExists(string instanceName) =>
        File.Exists(Path.Combine(InstanceDir(instanceName), "instance.cfg"));

    /// <summary>
    /// Lance l'instance avec les vraies options de Prism : --launch &lt;instance&gt; et --server &lt;adresse&gt;.
    /// Renvoie un message d'erreur, ou null si tout va bien.
    /// </summary>
    public static string? Launch(LauncherSettings s) =>
        LaunchInstance(s.InstanceName, s.AutoJoinServer ? s.ServerAddress : null);

    /// <summary>Lance n'importe quelle instance Prism (par exemple « Cop-Mod - TEST »), avec ou sans connexion auto à un serveur.</summary>
    public static string? LaunchInstance(string instanceName, string? serverAddress)
    {
        var exe = PrismService.FindExe();
        if (exe == null) return "Prism est introuvable. Relance l'installeur ou installe Prism Launcher.";
        if (!InstanceExists(instanceName))
            return $"L'instance « {instanceName} » est introuvable dans Prism. Utilise « Réparer » ou relance l'installeur.";

        var psi = new ProcessStartInfo(exe)
        {
            UseShellExecute = false,
            WorkingDirectory = Path.GetDirectoryName(exe)!,
        };
        psi.ArgumentList.Add("--launch");
        psi.ArgumentList.Add(instanceName);
        if (!string.IsNullOrWhiteSpace(serverAddress))
        {
            psi.ArgumentList.Add("--server");
            psi.ArgumentList.Add(serverAddress.Trim());
        }

        try { Process.Start(psi); return null; }
        catch (Exception ex) { return "Impossible de lancer Prism : " + ex.Message; }
    }

    /// <summary>Regarde les processus Java : le jeu de cette instance, ou la mise à jour des mods (packwiz).</summary>
    public static GamePhase GetPhase(string instanceName)
    {
        var marker = $@"\instances\{instanceName}\".ToLowerInvariant();
        bool updating = false;

        try
        {
            using var searcher = new ManagementObjectSearcher(
                "SELECT CommandLine FROM Win32_Process WHERE Name='javaw.exe' OR Name='java.exe'");
            foreach (ManagementBaseObject o in searcher.Get())
            {
                var cmd = (o["CommandLine"] as string)?.Replace('/', '\\').ToLowerInvariant();
                if (string.IsNullOrEmpty(cmd)) continue;

                if (cmd.Contains("packwiz-installer")) { updating = true; continue; }
                if (cmd.Contains(marker)) return GamePhase.Running;
            }
        }
        catch { /* WMI indisponible : on considère qu'il n'y a rien */ }

        return updating ? GamePhase.UpdatingMods : GamePhase.None;
    }
}
