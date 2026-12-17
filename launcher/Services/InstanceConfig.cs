using System.IO;

namespace CopModLauncher.Services;

/// <summary>Réglages de l'instance Prism que le launcher modifie : la mémoire (RAM) du jeu.</summary>
public static class InstanceConfig
{
    public const int DefaultRamMb = 4096;

    private static string CfgPath(string instance) => Path.Combine(GameService.InstanceDir(instance), "instance.cfg");

    /// <summary>RAM maximale du jeu en Mo : celle de l'instance si elle en a une, sinon le réglage général de Prism.</summary>
    public static int ReadRamMb(string instance)
    {
        var cfg = CfgPath(instance);
        if (IniFile.Get(cfg, "OverrideMemory") == "true" && int.TryParse(IniFile.Get(cfg, "MaxMemAlloc"), out var own))
            return own;
        if (int.TryParse(IniFile.Get(Path.Combine(PrismService.DataDir, "prismlauncher.cfg"), "MaxMemAlloc"), out var global))
            return global;
        return DefaultRamMb;
    }

    /// <summary>Applique la RAM à l'instance (clés OverrideMemory / MaxMemAlloc / MinMemAlloc de instance.cfg).</summary>
    public static void WriteRamMb(string instance, int mb)
    {
        IniFile.Set(CfgPath(instance), new Dictionary<string, string>
        {
            ["OverrideMemory"] = "true",
            ["MaxMemAlloc"] = mb.ToString(),
            ["MinMemAlloc"] = Math.Min(512, mb).ToString(),
        });
    }

    /// <summary>RAM maximale proposée : 75 % de la mémoire du PC, entre 2 et 16 Go, par pas de 512 Mo.</summary>
    public static int MaxSelectableMb()
    {
        long totalMb = GC.GetGCMemoryInfo().TotalAvailableMemoryBytes / (1024 * 1024);
        int max = (int)(totalMb * 3 / 4 / 512) * 512;
        return Math.Clamp(max, 2048, 16384);
    }
}
