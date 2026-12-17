using System.Diagnostics;
using System.Globalization;
using System.IO;
using System.Text;
using System.Text.RegularExpressions;

namespace CopModLauncher.Services;

public sealed record OpResult(bool Ok, string Message);

public sealed record RepoStatus(string Branch, int Changes);

/// <summary>Les actions de l'Espace dev : git, packwiz, VS Code. Rien ne touche à main sans que ce soit clair.</summary>
public static class DevOps
{
    // ===== Outils =====

    public static string? FindGit() => FindProgram("git.exe",
        Path.Combine(Environment.GetFolderPath(Environment.SpecialFolder.ProgramFiles), "Git", "cmd", "git.exe"),
        Path.Combine(Environment.GetFolderPath(Environment.SpecialFolder.LocalApplicationData), "Programs", "Git", "cmd", "git.exe"));

    public static string? FindPackwiz() => FindProgram("packwiz.exe",
        Path.Combine(Environment.GetFolderPath(Environment.SpecialFolder.UserProfile), "go", "bin", "packwiz.exe"));

    public static string? FindVsCode() => FindProgram("code.exe",
        Path.Combine(Environment.GetFolderPath(Environment.SpecialFolder.LocalApplicationData), "Programs", "Microsoft VS Code", "Code.exe"),
        Path.Combine(Environment.GetFolderPath(Environment.SpecialFolder.ProgramFiles), "Microsoft VS Code", "Code.exe"));

    private static string? FindProgram(string name, params string[] known)
    {
        foreach (var k in known) if (File.Exists(k)) return k;
        foreach (var dir in (Environment.GetEnvironmentVariable("PATH") ?? "").Split(';', StringSplitOptions.RemoveEmptyEntries))
        {
            try { var f = Path.Combine(dir.Trim('"'), name); if (File.Exists(f)) return f; } catch { }
        }
        return null;
    }

    // ===== Noms : règles du README (minuscules, a-z 0-9 _) =====

    /// <summary>Texte → minuscules sans accents, lettres/chiffres séparés par « - » (ex. « Pluie de Diamants » → pluie-de-diamants).</summary>
    public static string Slug(string text)
    {
        var sb = new StringBuilder();
        foreach (var c in text.Normalize(NormalizationForm.FormD))
        {
            if (CharUnicodeInfo.GetUnicodeCategory(c) == UnicodeCategory.NonSpacingMark) continue;
            var l = char.ToLowerInvariant(c);
            sb.Append(l is >= 'a' and <= 'z' or >= '0' and <= '9' ? l : '-');
        }
        return Regex.Replace(sb.ToString(), "-+", "-").Trim('-');
    }

    /// <summary>Pseudo : uniquement a-z et 0-9, sans séparateur.</summary>
    public static string PseudoSlug(string text) => Slug(text).Replace("-", "");

    public static string BranchName(string pseudo, string name) => $"{PseudoSlug(pseudo)}/{Slug(name)}";
    public static string ModId(string pseudo, string name) => $"{PseudoSlug(pseudo)}_{Slug(name).Replace('-', '_')}";

    /// <summary>Pseudo proposé : celui de la branche actuelle (pseudo/…), sinon le nom git simplifié.</summary>
    public static async Task<string> GuessPseudoAsync(string repo)
    {
        var git = FindGit();
        if (git == null) return "";
        var branch = (await ProcessRunner.RunAsync(git, new[] { "-C", repo, "rev-parse", "--abbrev-ref", "HEAD" }, repo)).Out.Trim();
        int slash = branch.IndexOf('/');
        if (slash > 0) return PseudoSlug(branch[..slash]);
        var name = (await ProcessRunner.RunAsync(git, new[] { "-C", repo, "config", "user.name" }, repo)).Out.Trim();
        return PseudoSlug(name);
    }

    // ===== État du dépôt =====

    public static async Task<RepoStatus?> GetStatusAsync(string repo)
    {
        var git = FindGit();
        if (git == null) return null;
        var branch = await ProcessRunner.RunAsync(git, new[] { "-C", repo, "rev-parse", "--abbrev-ref", "HEAD" }, repo);
        if (!branch.Ok) return null;
        var status = await ProcessRunner.RunAsync(git, new[] { "-C", repo, "status", "--porcelain" }, repo);
        int changes = status.Out.Split('\n', StringSplitOptions.RemoveEmptyEntries).Length;
        return new RepoStatus(branch.Out.Trim(), changes);
    }

    // ===== Nouveau mod =====

    public static async Task<OpResult> NewModAsync(string repo, string pseudo, string name, Action<string> log)
    {
        var git = FindGit();
        if (git == null) return new(false, "Git est introuvable. Relance l'installeur en mode développeur.");

        var branch = BranchName(pseudo, name);
        if (PseudoSlug(pseudo).Length == 0 || Slug(name).Length == 0)
            return new(false, "Il faut un pseudo et un nom de mod (lettres et chiffres).");

        async Task<RunResult> G(params string[] a) => await ProcessRunner.RunAsync(git, new[] { "-C", repo }.Concat(a), repo, log);

        // Déjà sur cette branche ?
        var current = (await G("rev-parse", "--abbrev-ref", "HEAD")).Out.Trim();
        if (current == branch) return new(true, $"Tu es déjà sur la branche {branch}.");

        // On ne risque pas de perdre du travail : modifications en cours = on s'arrête
        var dirty = await G("status", "--porcelain", "--untracked-files=no");
        if (dirty.Out.Trim().Length > 0)
            return new(false, "Tu as des modifications en cours : enregistre-les (commit) ou mets-les de côté avant de créer un nouveau mod. Rien n'a été touché.");

        var fetch = await G("fetch", "origin");
        if (!fetch.Ok) return new(false, "Impossible de contacter GitHub (internet ?) : " + Shorten(fetch.Best));

        RunResult checkout;
        if ((await G("show-ref", "--verify", "--quiet", $"refs/heads/{branch}")).Ok)
            checkout = await G("checkout", branch);
        else if ((await G("show-ref", "--verify", "--quiet", $"refs/remotes/origin/{branch}")).Ok)
            checkout = await G("checkout", "-b", branch, "--track", $"origin/{branch}");
        else
            checkout = await G("checkout", "-b", branch, "--no-track", "origin/main"); // départ = main à jour

        return checkout.Ok
            ? new(true, $"Branche {branch} créée depuis main à jour. Identifiant du mod : {ModId(pseudo, name)}.")
            : new(false, "Création de la branche impossible : " + Shorten(checkout.Best));
    }

    // ===== Mettre à jour depuis main =====

    public static async Task<OpResult> UpdateFromMainAsync(string repo, Action<string> log)
    {
        var git = FindGit();
        if (git == null) return new(false, "Git est introuvable. Relance l'installeur en mode développeur.");
        async Task<RunResult> G(params string[] a) => await ProcessRunner.RunAsync(git, new[] { "-C", repo }.Concat(a), repo, log);

        var dirty = await G("status", "--porcelain", "--untracked-files=no");
        if (dirty.Out.Trim().Length > 0)
            return new(false, "Tu as des modifications en cours : enregistre-les (commit) avant de mettre à jour. Rien n'a été touché.");

        var fetch = await G("fetch", "origin");
        if (!fetch.Ok) return new(false, "Impossible de contacter GitHub (internet ?) : " + Shorten(fetch.Best));

        var branch = (await G("rev-parse", "--abbrev-ref", "HEAD")).Out.Trim();
        if (branch == "main")
        {
            var pull = await G("merge", "--ff-only", "origin/main");
            return pull.Ok ? new(true, "main est à jour.") : new(false, "Mise à jour de main impossible : " + Shorten(pull.Best));
        }

        var merge = await G("merge", "--no-edit", "origin/main");
        if (merge.Ok) return new(true, $"{branch} contient maintenant les dernières nouveautés de main.");

        await G("merge", "--abort"); // conflit : on annule, ta branche reste comme avant
        return new(false, "Des conflits empêchent la mise à jour (mêmes fichiers modifiés des deux côtés). J'ai tout annulé : ta branche n'a pas changé. Demande de l'aide pour résoudre les conflits.");
    }

    // ===== packwiz refresh =====

    public static async Task<OpResult> PackwizRefreshAsync(string repo, Action<string> log)
    {
        var packwiz = FindPackwiz();
        if (packwiz == null) return new(false, "packwiz est introuvable. Relance l'installeur en mode développeur.");
        var r = await ProcessRunner.RunAsync(packwiz, new[] { "refresh" }, repo, log);
        return r.Ok
            ? new(true, "packwiz refresh terminé : index.toml et pack.toml sont à jour.")
            : new(false, "packwiz refresh a échoué : " + Shorten(r.Best));
    }

    // ===== Page de Pull Request =====

    public static async Task<OpResult> PullRequestUrlAsync(string repo)
    {
        var git = FindGit();
        if (git == null) return new(false, "Git est introuvable.");
        var branch = (await ProcessRunner.RunAsync(git, new[] { "-C", repo, "rev-parse", "--abbrev-ref", "HEAD" }, repo)).Out.Trim();
        if (branch is "" or "main" or "HEAD")
            return new(false, "Tu es sur main : crée d'abord ta branche avec « Nouveau mod ».");

        var remote = (await ProcessRunner.RunAsync(git, new[] { "-C", repo, "remote", "get-url", "origin" }, repo)).Out.Trim();
        var m = Regex.Match(remote, @"github\.com[:/](?<o>[^/]+)/(?<r>[^/]+?)(\.git)?$");
        if (!m.Success) return new(false, "Le dépôt n'est pas sur GitHub.");

        var url = $"https://github.com/{m.Groups["o"].Value}/{m.Groups["r"].Value}/compare/main...{Uri.EscapeDataString(branch).Replace("%2F", "/")}?expand=1";
        return new(true, url);
    }

    public static void OpenInBrowser(string url)
    {
        if (Uri.TryCreate(url, UriKind.Absolute, out var u) && u.Scheme == Uri.UriSchemeHttps && u.Host == "github.com")
            Process.Start(new ProcessStartInfo(u.AbsoluteUri) { UseShellExecute = true });
    }

    public static OpResult OpenVsCode(string repo)
    {
        var code = FindVsCode();
        if (code == null) return new(false, "VS Code est introuvable. Relance l'installeur en mode développeur.");
        try
        {
            var psi = new ProcessStartInfo(code) { UseShellExecute = false };
            psi.ArgumentList.Add(repo);
            Process.Start(psi);
            return new(true, "VS Code s'ouvre sur le projet.");
        }
        catch (Exception ex) { return new(false, "Impossible d'ouvrir VS Code : " + ex.Message); }
    }

    private static string Shorten(string s)
    {
        s = s.Trim();
        var firstLines = string.Join(" ", s.Split('\n').Take(3).Select(l => l.Trim()));
        return firstLines.Length > 260 ? firstLines[..260] + "…" : firstLines;
    }
}
