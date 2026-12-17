using System.Diagnostics;
using System.IO;
using System.IO.Compression;
using System.Net.Http;
using System.Reflection;
using System.Security.Cryptography;
using System.Text.Json;
using System.Text.RegularExpressions;

namespace CopModLauncher.Services;

public sealed record UpdateInfo(Version Version, string ZipUrl, string ZipName, string Sha256, string PageUrl);

/// <summary>
/// Mise à jour automatique : compare la version avec la dernière Release « launcher-vX.Y.Z » du dépôt,
/// télécharge le zip, vérifie son empreinte SHA-256, puis un petit script remplace les fichiers et relance le launcher.
/// Si quelque chose échoue, l'ancienne version est conservée.
/// </summary>
public static class UpdateService
{
    private const string ReleasesApi =
        "https://api.github.com/repos/enerico123/minecraft_coop_modding/releases?per_page=30";

    private static readonly HttpClient Http = CreateClient();

    private static HttpClient CreateClient()
    {
        var c = new HttpClient { Timeout = TimeSpan.FromMinutes(5) };
        c.DefaultRequestHeaders.UserAgent.ParseAdd("CopModLauncher/" + CurrentVersion);
        c.DefaultRequestHeaders.Accept.ParseAdd("application/vnd.github+json");
        return c;
    }

    public static Version CurrentVersion
    {
        get
        {
            var v = Assembly.GetExecutingAssembly().GetName().Version ?? new Version(0, 0, 0);
            return new Version(v.Major, v.Minor, Math.Max(v.Build, 0));
        }
    }

    public static string CurrentVersionText => $"{CurrentVersion.Major}.{CurrentVersion.Minor}.{CurrentVersion.Build}";

    /// <summary>
    /// Les versions lancées depuis un dossier de compilation (bin\Debug, bin\Release) ou un dossier non modifiable
    /// ne se mettent jamais à jour toutes seules.
    /// </summary>
    public static bool CanSelfUpdate
    {
        get
        {
            var dir = AppContext.BaseDirectory;
            if (dir.Contains(@"\bin\Debug\", StringComparison.OrdinalIgnoreCase) ||
                dir.Contains(@"\bin\Release\", StringComparison.OrdinalIgnoreCase)) return false;
            try
            {
                var probe = Path.Combine(dir, ".ecriture-test");
                File.WriteAllText(probe, "");
                File.Delete(probe);
                return true;
            }
            catch { return false; }
        }
    }

    /// <summary>Renvoie la mise à jour disponible, ou null (à jour, hors ligne, limite GitHub…). Ne lève jamais d'erreur.</summary>
    public static async Task<UpdateInfo?> CheckAsync()
    {
        try
        {
            using var doc = JsonDocument.Parse(await Http.GetStringAsync(ReleasesApi));
            UpdateInfo? best = null;

            foreach (var rel in doc.RootElement.EnumerateArray())
            {
                if (rel.GetProperty("draft").GetBoolean() || rel.GetProperty("prerelease").GetBoolean()) continue;
                var m = Regex.Match(rel.GetProperty("tag_name").GetString() ?? "", @"^launcher-v(\d+)\.(\d+)\.(\d+)$");
                if (!m.Success) continue;
                var version = new Version(int.Parse(m.Groups[1].Value), int.Parse(m.Groups[2].Value), int.Parse(m.Groups[3].Value));
                if (best != null && version <= best.Version) continue;

                string? zipUrl = null, zipName = null, sha = null;
                var assets = rel.GetProperty("assets").EnumerateArray().ToList();
                foreach (var a in assets)
                {
                    var name = a.GetProperty("name").GetString() ?? "";
                    if (!Regex.IsMatch(name, @"^Cop-Mod-Launcher-.+\.zip$")) continue;
                    zipName = name;
                    zipUrl = a.GetProperty("browser_download_url").GetString();
                    if (a.TryGetProperty("digest", out var d) && d.GetString() is { } dg && dg.StartsWith("sha256:"))
                        sha = dg["sha256:".Length..];
                }
                if (zipUrl == null) continue;

                // Sinon : fichier « .sha256 » publié à côté du zip
                if (sha == null)
                {
                    var shaAsset = assets.FirstOrDefault(a => a.GetProperty("name").GetString() == zipName + ".sha256");
                    if (shaAsset.ValueKind == JsonValueKind.Object)
                    {
                        var text = await Http.GetStringAsync(shaAsset.GetProperty("browser_download_url").GetString());
                        var hex = Regex.Match(text, "[0-9a-fA-F]{64}");
                        if (hex.Success) sha = hex.Value;
                    }
                }
                if (sha == null) continue; // pas d'empreinte : on ne met jamais à jour à l'aveugle

                best = new UpdateInfo(version, zipUrl, zipName!, sha, rel.GetProperty("html_url").GetString() ?? "");
            }

            return best != null && best.Version > CurrentVersion ? best : null;
        }
        catch { return null; }
    }

    /// <summary>
    /// Télécharge, vérifie, prépare puis lance le script de remplacement. Renvoie un message d'erreur, ou null :
    /// dans ce cas, l'application doit se fermer tout de suite (le script la relance dans sa nouvelle version).
    /// </summary>
    public static async Task<string?> DownloadAndStartAsync(UpdateInfo info, IProgress<int>? progress = null)
    {
        // Le zip doit venir de GitHub, en https
        if (!Uri.TryCreate(info.ZipUrl, UriKind.Absolute, out var uri) || uri.Scheme != Uri.UriSchemeHttps ||
            !(uri.Host == "github.com" || uri.Host.EndsWith(".githubusercontent.com")))
            return "Adresse de téléchargement inattendue : mise à jour annulée.";

        var work = Path.Combine(Path.GetTempPath(), "CopModLauncher-update");
        try
        {
            if (Directory.Exists(work)) Directory.Delete(work, true);
            Directory.CreateDirectory(work);
            var zipPath = Path.Combine(work, "update.zip");

            // 1) Téléchargement avec progression
            using (var resp = await Http.GetAsync(uri, HttpCompletionOption.ResponseHeadersRead))
            {
                resp.EnsureSuccessStatusCode();
                long total = resp.Content.Headers.ContentLength ?? 0;
                await using var src = await resp.Content.ReadAsStreamAsync();
                await using var dst = File.Create(zipPath);
                var buffer = new byte[81920];
                long done = 0;
                int n;
                while ((n = await src.ReadAsync(buffer)) > 0)
                {
                    await dst.WriteAsync(buffer.AsMemory(0, n));
                    done += n;
                    if (total > 0) progress?.Report((int)(done * 100 / total));
                }
            }

            // 2) Empreinte
            string actual;
            await using (var fs = File.OpenRead(zipPath))
                actual = Convert.ToHexString(await SHA256.HashDataAsync(fs));
            if (!actual.Equals(info.Sha256, StringComparison.OrdinalIgnoreCase))
                return "Le fichier téléchargé est corrompu (empreinte incorrecte) : mise à jour annulée, ton launcher n'a pas changé.";

            // 3) Préparation dans un dossier à côté de l'installation
            var target = AppContext.BaseDirectory.TrimEnd('\\', '/');
            var staging = target + ".nouveau";
            if (Directory.Exists(staging)) Directory.Delete(staging, true);
            ZipFile.ExtractToDirectory(zipPath, staging);
            var exeName = Path.GetFileName(Environment.ProcessPath ?? "Cop-Mod-Launcher.exe");
            if (!File.Exists(Path.Combine(staging, exeName)))
            {
                Directory.Delete(staging, true);
                return "Le fichier téléchargé ne contient pas le launcher : mise à jour annulée.";
            }

            // 4) Script de remplacement (le launcher ne peut pas se remplacer lui-même pendant qu'il tourne)
            var script = Path.Combine(work, "remplacer.ps1");
            File.WriteAllText(script, Script, new System.Text.UTF8Encoding(true));
            var log = Path.Combine(work, "mise-a-jour.log");

            var psi = new ProcessStartInfo("powershell.exe")
            {
                UseShellExecute = false,
                CreateNoWindow = true,
                WindowStyle = ProcessWindowStyle.Hidden,
            };
            foreach (var a in new[]
            {
                "-NoProfile", "-ExecutionPolicy", "Bypass", "-WindowStyle", "Hidden", "-File", script,
                "-ProcId", Environment.ProcessId.ToString(),
                "-Staging", staging, "-Target", target,
                "-Exe", Path.Combine(target, exeName), "-LogFile", log,
            }) psi.ArgumentList.Add(a);
            Process.Start(psi);
            return null;
        }
        catch (Exception ex)
        {
            return "Mise à jour impossible : " + ex.Message;
        }
    }

    // Attend la fermeture du launcher, remplace le dossier (avec retour en arrière en cas de souci), puis relance.
    private const string Script = @"
param([int]$ProcId,[string]$Staging,[string]$Target,[string]$Exe,[string]$LogFile)
$ErrorActionPreference = 'Stop'
function Log($m) { try { Add-Content -LiteralPath $LogFile -Value ('{0:HH:mm:ss}  {1}' -f (Get-Date), $m) } catch {} }
$old = ""$Target.ancien""
try {
    Log 'Attente de la fermeture du launcher...'
    for ($i = 0; $i -lt 60; $i++) {
        if (-not (Get-Process -Id $ProcId -ErrorAction SilentlyContinue)) { break }
        Start-Sleep -Milliseconds 500
    }
    if (Get-Process -Id $ProcId -ErrorAction SilentlyContinue) { throw 'Le launcher ne se ferme pas.' }
    Start-Sleep -Milliseconds 500
    if (Test-Path -LiteralPath $old) { Remove-Item -LiteralPath $old -Recurse -Force }
    Move-Item -LiteralPath $Target -Destination $old
    try { Move-Item -LiteralPath $Staging -Destination $Target }
    catch { Move-Item -LiteralPath $old -Destination $Target; throw }
    Remove-Item -LiteralPath $old -Recurse -Force -ErrorAction SilentlyContinue
    Log 'Mise à jour terminée.'
} catch {
    Log ('ERREUR : ' + $_.Exception.Message)
    if (-not (Test-Path -LiteralPath $Target) -and (Test-Path -LiteralPath $old)) { Move-Item -LiteralPath $old -Destination $Target }
    if (Test-Path -LiteralPath $Staging) { Remove-Item -LiteralPath $Staging -Recurse -Force -ErrorAction SilentlyContinue }
}
# On relance le launcher dans tous les cas : nouvelle version, ou ancienne si la mise à jour a échoué.
Start-Process -FilePath $Exe -WorkingDirectory $Target
";
}
