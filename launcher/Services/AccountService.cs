using System.IO;
using System.Text.Json;

namespace CopModLauncher.Services;

/// <summary>Le compte actif de Prism : pseudo et UUID, rien d'autre.</summary>
public sealed record PlayerAccount(string Name, string Uuid);

public static class AccountService
{
    /// <summary>
    /// Lit accounts.json de Prism et ne regarde QUE profile.name et profile.id du compte actif.
    /// Les jetons (msa, utoken, ygg, xrp-*…) ne sont jamais lus, copiés ni enregistrés.
    /// </summary>
    public static PlayerAccount? ReadActive()
    {
        var path = PrismService.AccountsFile;
        if (!File.Exists(path)) return null;

        // Prism peut être en train d'écrire le fichier : on réessaie un court instant.
        for (int attempt = 0; attempt < 4; attempt++)
        {
            try
            {
                using var stream = new FileStream(path, FileMode.Open, FileAccess.Read, FileShare.ReadWrite | FileShare.Delete);
                using var doc = JsonDocument.Parse(stream);
                if (!doc.RootElement.TryGetProperty("accounts", out var accounts) || accounts.ValueKind != JsonValueKind.Array)
                    return null;

                foreach (var acc in accounts.EnumerateArray())
                {
                    if (!acc.TryGetProperty("active", out var active) || active.ValueKind != JsonValueKind.True) continue;
                    if (!acc.TryGetProperty("profile", out var profile)) continue;

                    var name = profile.TryGetProperty("name", out var n) ? n.GetString() : null;
                    var id = profile.TryGetProperty("id", out var i) ? i.GetString() : null;
                    if (!string.IsNullOrWhiteSpace(name) && !string.IsNullOrWhiteSpace(id))
                        return new PlayerAccount(name!, id!);
                }
                return null;
            }
            catch (IOException) { Thread.Sleep(150); }
            catch (JsonException) { Thread.Sleep(150); }
        }
        return null;
    }
}
