using System.Diagnostics;
using System.IO;
using System.Text;

namespace CopModLauncher.Services;

public sealed record RunResult(int Code, string Out, string Err)
{
    public bool Ok => Code == 0;
    /// <summary>Le message le plus utile à afficher (erreur d'abord, sinon sortie).</summary>
    public string Best => (Err.Length > 0 ? Err : Out).Trim();
}

/// <summary>Lance un programme en ligne de commande (git, packwiz…) sans fenêtre et récupère ce qu'il écrit.</summary>
public static class ProcessRunner
{
    public static async Task<RunResult> RunAsync(string exe, IEnumerable<string> args, string workDir,
        Action<string>? log = null, int timeoutMs = 180_000)
    {
        var argList = args.ToList();
        log?.Invoke($"> {Path.GetFileNameWithoutExtension(exe)} {string.Join(' ', argList.Select(a => a.Contains(' ') ? $"\"{a}\"" : a))}");

        var psi = new ProcessStartInfo(exe)
        {
            WorkingDirectory = workDir,
            UseShellExecute = false,
            CreateNoWindow = true,
            RedirectStandardOutput = true,
            RedirectStandardError = true,
            StandardOutputEncoding = Encoding.UTF8,
            StandardErrorEncoding = Encoding.UTF8,
        };
        foreach (var a in argList) psi.ArgumentList.Add(a);
        psi.Environment["GIT_TERMINAL_PROMPT"] = "0"; // jamais d'attente d'un mot de passe invisible
        psi.Environment["LC_ALL"] = "C";

        var stdout = new StringBuilder();
        var stderr = new StringBuilder();
        try
        {
            using var p = new Process { StartInfo = psi };
            p.OutputDataReceived += (_, e) => { if (e.Data != null) { stdout.AppendLine(e.Data); log?.Invoke(e.Data); } };
            p.ErrorDataReceived += (_, e) => { if (e.Data != null) { stderr.AppendLine(e.Data); log?.Invoke(e.Data); } };
            p.Start();
            p.BeginOutputReadLine();
            p.BeginErrorReadLine();

            using var cts = new CancellationTokenSource(timeoutMs);
            try { await p.WaitForExitAsync(cts.Token); }
            catch (OperationCanceledException)
            {
                try { p.Kill(true); } catch { }
                log?.Invoke("(arrêté : trop long)");
                return new RunResult(-1, stdout.ToString(), "La commande a pris trop de temps et a été arrêtée.");
            }
            p.WaitForExit(); // vide les dernières lignes
            return new RunResult(p.ExitCode, stdout.ToString(), stderr.ToString());
        }
        catch (Exception ex)
        {
            log?.Invoke("ERREUR : " + ex.Message);
            return new RunResult(-1, "", ex.Message);
        }
    }
}
