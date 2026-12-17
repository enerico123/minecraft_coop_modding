using System.IO;
using System.Net;
using System.Net.Http;
using System.Text.Json;

namespace CopModLauncher.Services;

public sealed record NewsItem(string Title, string Author, string AvatarUrl, DateTime MergedAtUtc, string Url);

/// <summary>
/// Dernières Pull Requests mergées dans main, via l'API publique de GitHub (sans jeton).
/// Cache local + ETag : en cas de limite de requêtes ou de panne, on affiche le cache sans erreur.
/// </summary>
public static class NewsService
{
    private const string Api =
        "https://api.github.com/repos/enerico123/minecraft_coop_modding/pulls?state=closed&base=main&sort=updated&direction=desc&per_page=30";

    private static readonly HttpClient Http = CreateClient();

    private static HttpClient CreateClient()
    {
        var c = new HttpClient { Timeout = TimeSpan.FromSeconds(12) };
        c.DefaultRequestHeaders.UserAgent.ParseAdd("CopModLauncher/0.1");
        c.DefaultRequestHeaders.Accept.ParseAdd("application/vnd.github+json");
        return c;
    }

    private sealed class CacheFile
    {
        public string? ETag { get; set; }
        public List<NewsItem> Items { get; set; } = new();
    }

    private static string CachePath
    {
        get
        {
            var dir = Path.Combine(Environment.GetFolderPath(Environment.SpecialFolder.LocalApplicationData), "CopModLauncher", "cache");
            Directory.CreateDirectory(dir);
            return Path.Combine(dir, "news.json");
        }
    }

    private static CacheFile LoadCache()
    {
        try { return JsonSerializer.Deserialize<CacheFile>(File.ReadAllText(CachePath)) ?? new CacheFile(); }
        catch { return new CacheFile(); }
    }

    public static IReadOnlyList<NewsItem> GetCached() => LoadCache().Items;

    /// <summary>Renvoie les dernières nouveautés (au plus <paramref name="count"/>). Jamais d'exception : le cache sert de secours.</summary>
    public static async Task<IReadOnlyList<NewsItem>> FetchAsync(int count = 4)
    {
        var cache = LoadCache();
        try
        {
            using var req = new HttpRequestMessage(HttpMethod.Get, Api);
            if (!string.IsNullOrEmpty(cache.ETag)) req.Headers.TryAddWithoutValidation("If-None-Match", cache.ETag);

            using var resp = await Http.SendAsync(req);
            if (resp.StatusCode == HttpStatusCode.NotModified) return Take(cache.Items, count);
            if (!resp.IsSuccessStatusCode) return Take(cache.Items, count); // 403/429 (limite), 5xx… : cache

            var items = new List<NewsItem>();
            using var doc = JsonDocument.Parse(await resp.Content.ReadAsStringAsync());
            foreach (var pr in doc.RootElement.EnumerateArray())
            {
                if (!pr.TryGetProperty("merged_at", out var merged) || merged.ValueKind != JsonValueKind.String) continue; // fermée sans merge
                if (!DateTime.TryParse(merged.GetString(), null, System.Globalization.DateTimeStyles.AdjustToUniversal, out var when)) continue;

                var user = pr.GetProperty("user");
                items.Add(new NewsItem(
                    pr.GetProperty("title").GetString() ?? "(sans titre)",
                    user.GetProperty("login").GetString() ?? "?",
                    user.GetProperty("avatar_url").GetString() ?? "",
                    when,
                    pr.GetProperty("html_url").GetString() ?? ""));
            }
            items = items.OrderByDescending(i => i.MergedAtUtc).Take(10).ToList();

            cache.Items = items;
            cache.ETag = resp.Headers.ETag?.ToString();
            try { File.WriteAllText(CachePath, JsonSerializer.Serialize(cache)); } catch { }
            return Take(items, count);
        }
        catch
        {
            return Take(cache.Items, count);
        }
    }

    private static IReadOnlyList<NewsItem> Take(List<NewsItem> items, int count) => items.Take(count).ToList();

    /// <summary>« à l'instant », « il y a 5 min », « il y a 2 h », « il y a 3 j »…</summary>
    public static string RelativeTime(DateTime utc)
    {
        var d = DateTime.UtcNow - utc;
        if (d.TotalSeconds < 60) return "à l'instant";
        if (d.TotalMinutes < 60) return $"il y a {(int)d.TotalMinutes} min";
        if (d.TotalHours < 24) return $"il y a {(int)d.TotalHours} h";
        if (d.TotalDays < 14) return $"il y a {(int)d.TotalDays} j";
        if (d.TotalDays < 60) return $"il y a {(int)(d.TotalDays / 7)} sem";
        if (d.TotalDays < 365) return $"il y a {(int)(d.TotalDays / 30)} mois";
        return $"il y a {(int)(d.TotalDays / 365)} an(s)";
    }
}
