using System.IO;

namespace CopModLauncher.Services;

/// <summary>
/// Les mêmes valeurs que l'installeur (installer/installer.ps1, bloc $Config).
/// Si l'installeur change de version de Minecraft ou de NeoForge, il faut les changer ici aussi.
/// </summary>
public static class PackInfo
{
    public const string MinecraftVersion = "1.21.1";
    public const string NeoForgeVersion = "21.1.268";
    public const string PackUrl = "https://raw.githubusercontent.com/enerico123/minecraft_coop_modding/main/pack.toml";
    public const string BootstrapUrl = "https://github.com/packwiz/packwiz-installer-bootstrap/releases/latest/download/packwiz-installer-bootstrap.jar";

    /// <summary>Commande exécutée par Prism avant chaque lancement (format Qt : les guillemets sont échappés par \).</summary>
    public const string PreLaunchCommand = "\\\"$INST_JAVA\\\" -jar packwiz-installer-bootstrap.jar " + PackUrl;

    /// <summary>Dossier du jeu dans l'instance (« minecraft » ou « .minecraft » selon la version de Prism).</summary>
    public static string MinecraftDir(string instanceDir)
    {
        var dot = Path.Combine(instanceDir, ".minecraft");
        var plain = Path.Combine(instanceDir, "minecraft");
        return Directory.Exists(dot) && !Directory.Exists(plain) ? dot : plain;
    }
}
