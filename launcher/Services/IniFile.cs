using System.IO;
using System.Text;

namespace CopModLauncher.Services;

/// <summary>Lecture / modification d'un fichier « clé=valeur » comme instance.cfg de Prism (les autres lignes restent intactes).</summary>
public static class IniFile
{
    private static readonly UTF8Encoding Utf8 = new(false);

    public static string? Get(string path, string key)
    {
        if (!File.Exists(path)) return null;
        foreach (var line in File.ReadAllLines(path, Utf8))
            if (line.StartsWith(key + "=", StringComparison.Ordinal)) return line[(key.Length + 1)..];
        return null;
    }

    /// <summary>Modifie ou ajoute des clés (dans la section [General]). Renvoie true si le fichier a changé.</summary>
    public static bool Set(string path, IEnumerable<KeyValuePair<string, string>> values)
    {
        var lines = File.Exists(path) ? File.ReadAllLines(path, Utf8).ToList() : new List<string>();
        if (lines.Count == 0 || !lines[0].StartsWith('[')) lines.Insert(0, "[General]");
        bool changed = false;

        foreach (var (key, value) in values)
        {
            int end = 1;
            while (end < lines.Count && !lines[end].StartsWith('[')) end++;
            int found = -1;
            for (int i = 1; i < end; i++)
                if (lines[i].StartsWith(key + "=", StringComparison.Ordinal)) { found = i; break; }

            var wanted = $"{key}={value}";
            if (found >= 0) { if (lines[found] != wanted) { lines[found] = wanted; changed = true; } }
            else { lines.Insert(end, wanted); changed = true; }
        }

        if (changed || !File.Exists(path))
        {
            Directory.CreateDirectory(Path.GetDirectoryName(path)!);
            File.WriteAllText(path, string.Join("\n", lines) + "\n", Utf8);
        }
        return changed;
    }
}
