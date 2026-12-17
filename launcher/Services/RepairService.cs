using System.Diagnostics;
using System.IO;
using System.Net.Http;
using System.Text.Json;

namespace CopModLauncher.Services;

public enum LineKind { Ok, Fixed, Info, Warn, Error }

public sealed record RepairLine(LineKind Kind, string Text);

/// <summary>
/// « Réparer » : vérifie Prism et l'instance, refait ce qui manque, force une resynchronisation complète
/// des mods et (mode dev) refait la jonction kubejs de l'instance de test. Chaque étape ajoute une ligne au rapport.
/// </summary>
public static class RepairService
{
    public static async Task RunAsync(LauncherSettings s, Action<RepairLine> report)
    {
        // ── 0. Pas de réparation pendant que le jeu tourne ──
        if (GameService.GetPhase(s.InstanceName) != GamePhase.None)
        {
            report(new(LineKind.Error, "Minecraft (ou la mise à jour des mods) est en cours. Ferme le jeu puis relance la réparation."));
            return;
        }

        // ── 1. Prism ──
        var exe = PrismService.FindExe();
        if (exe == null)
        {
            report(new(LineKind.Error, "Prism Launcher est introuvable. Relance l'installeur (Installer-Coop-Modding.bat) : il le réinstalle."));
            return;
        }
        report(new(LineKind.Ok, "Prism Launcher est installé."));

        if (Process.GetProcessesByName("prismlauncher").Length > 0)
        {
            report(new(LineKind.Error, "Prism est ouvert : ferme-le (clic droit sur son icône près de l'horloge, puis Quitter), puis relance la réparation."));
            return;
        }

        // ── 2. Instance ──
        try { await RepairInstanceAsync(s, report); }
        catch (Exception ex) { report(new(LineKind.Error, "Réparation de l'instance impossible : " + ex.Message)); return; }

        // ── 3. Resynchronisation complète des mods ──
        try
        {
            var manifest = Path.Combine(PackInfo.MinecraftDir(GameService.InstanceDir(s.InstanceName)), "packwiz.json");
            if (File.Exists(manifest))
            {
                File.Delete(manifest);
                report(new(LineKind.Fixed, "Resynchronisation forcée : au prochain JOUER, tous les mods seront revérifiés et retéléchargés si besoin."));
            }
            else report(new(LineKind.Ok, "Aucun manifeste de mods : tout sera téléchargé au prochain JOUER."));
        }
        catch (Exception ex) { report(new(LineKind.Warn, "Manifeste de mods non réinitialisé : " + ex.Message)); }

        // ── 4. Mode développeur : jonction kubejs de l'instance TEST ──
        RepairKubeJsLink(s, report);

        report(new(LineKind.Info, "Terminé."));
    }

    private static async Task RepairInstanceAsync(LauncherSettings s, Action<RepairLine> report)
    {
        var dir = GameService.InstanceDir(s.InstanceName);
        var cfg = Path.Combine(dir, "instance.cfg");
        bool existed = File.Exists(cfg);
        var mc = PackInfo.MinecraftDir(dir);
        Directory.CreateDirectory(mc);

        bool touched = !existed;

        // Versions de Minecraft et NeoForge
        var packFile = Path.Combine(dir, "mmc-pack.json");
        if (!PackVersionsOk(packFile))
        {
            var json = JsonSerializer.Serialize(new
            {
                formatVersion = 1,
                components = new object[]
                {
                    new { important = true, uid = "net.minecraft", version = PackInfo.MinecraftVersion },
                    new { uid = "net.neoforged", version = PackInfo.NeoForgeVersion },
                },
            }, new JsonSerializerOptions { WriteIndented = true });
            File.WriteAllText(packFile, json, new System.Text.UTF8Encoding(false));
            report(new(LineKind.Fixed, $"Versions rétablies : Minecraft {PackInfo.MinecraftVersion}, NeoForge {PackInfo.NeoForgeVersion}."));
            touched = true;
        }

        // Réglages de l'instance (nom, mise à jour automatique des mods avant chaque lancement)
        var values = new Dictionary<string, string>
        {
            ["ConfigVersion"] = "1.3",
            ["InstanceType"] = "OneSix",
            ["name"] = s.InstanceName,
            ["OverrideCommands"] = "true",
            ["PreLaunchCommand"] = PackInfo.PreLaunchCommand,
        };
        if (!existed) values["iconKey"] = "default";
        if (IniFile.Set(cfg, values))
        {
            report(new(LineKind.Fixed, existed
                ? "Réglages de l'instance corrigés (mise à jour automatique des mods)."
                : $"Instance « {s.InstanceName} » créée."));
            touched = true;
        }

        // Outil de mise à jour des mods
        var jar = Path.Combine(mc, "packwiz-installer-bootstrap.jar");
        if (!File.Exists(jar) || new FileInfo(jar).Length < 10_000)
        {
            using var http = new HttpClient { Timeout = TimeSpan.FromSeconds(60) };
            http.DefaultRequestHeaders.UserAgent.ParseAdd("CopModLauncher/0.1");
            File.WriteAllBytes(jar, await http.GetByteArrayAsync(PackInfo.BootstrapUrl));
            report(new(LineKind.Fixed, "Outil de mise à jour des mods (packwiz) retéléchargé."));
            touched = true;
        }

        if (!touched) report(new(LineKind.Ok, $"L'instance « {s.InstanceName} » est en bon état."));
    }

    private static bool PackVersionsOk(string packFile)
    {
        try
        {
            using var doc = JsonDocument.Parse(File.ReadAllText(packFile));
            string? mcVer = null, neoVer = null;
            foreach (var c in doc.RootElement.GetProperty("components").EnumerateArray())
            {
                var uid = c.GetProperty("uid").GetString();
                if (uid == "net.minecraft") mcVer = c.GetProperty("version").GetString();
                if (uid == "net.neoforged") neoVer = c.GetProperty("version").GetString();
            }
            return mcVer == PackInfo.MinecraftVersion && neoVer == PackInfo.NeoForgeVersion;
        }
        catch { return false; }
    }

    private static void RepairKubeJsLink(LauncherSettings s, Action<RepairLine> report)
    {
        var repo = DevService.FindRepo(s);
        if (repo == null) { report(new(LineKind.Info, "Mode développeur non installé : jonction kubejs ignorée.")); return; }

        var testDir = GameService.InstanceDir(s.InstanceName + " - TEST");
        if (!Directory.Exists(testDir))
        {
            report(new(LineKind.Info, $"Instance de test « {s.InstanceName} - TEST » absente : relance l'installeur en mode développeur."));
            return;
        }

        try
        {
            var link = Path.Combine(PackInfo.MinecraftDir(testDir), "kubejs");
            var target = Path.Combine(repo, "kubejs");
            Directory.CreateDirectory(target);

            var info = new DirectoryInfo(link);
            if (info.Exists && info.Attributes.HasFlag(FileAttributes.ReparsePoint))
            {
                var current = info.LinkTarget?.TrimEnd('\\', '/');
                if (string.Equals(current, target.TrimEnd('\\', '/'), StringComparison.OrdinalIgnoreCase))
                {
                    report(new(LineKind.Ok, "kubejs de l'instance de test est bien relié au projet."));
                    return;
                }
                report(new(LineKind.Warn, $"kubejs de l'instance de test est relié à un autre dossier ({current}) : lien conservé."));
                return;
            }

            if (info.Exists) // vrai dossier : on le met de côté plutôt que de le supprimer
            {
                var backup = link + ".sauvegarde-" + DateTime.Now.ToString("yyyyMMdd-HHmmss");
                Directory.Move(link, backup);
                report(new(LineKind.Info, "L'ancien dossier kubejs a été mis de côté : " + Path.GetFileName(backup)));
            }

            if (MakeJunction(link, target)) report(new(LineKind.Fixed, "Jonction kubejs refaite : l'instance de test utilise tes scripts du projet."));
            else report(new(LineKind.Error, "Impossible de créer la jonction kubejs."));
        }
        catch (Exception ex) { report(new(LineKind.Error, "Jonction kubejs : " + ex.Message)); }
    }

    private static bool MakeJunction(string link, string target)
    {
        var psi = new ProcessStartInfo("cmd.exe") { CreateNoWindow = true, UseShellExecute = false };
        psi.Arguments = $"/c mklink /J \"{link}\" \"{target}\"";
        using var p = Process.Start(psi)!;
        p.WaitForExit(15000);
        return p.HasExited && p.ExitCode == 0;
    }
}
