using System.IO;
using System.Net.Http;
using System.Text.Json;
using System.Windows.Media;
using System.Windows.Media.Imaging;

namespace CopModLauncher.Services;

/// <summary>
/// Récupère la tête d'un joueur : API publique de Mojang (UUID → profil → URL du skin),
/// visage 8x8 + couche du chapeau, mis en cache sur le disque.
/// </summary>
public static class SkinService
{
    private static readonly HttpClient Http = CreateClient();

    private static HttpClient CreateClient()
    {
        var c = new HttpClient { Timeout = TimeSpan.FromSeconds(10) };
        c.DefaultRequestHeaders.UserAgent.ParseAdd("CopModLauncher/0.1");
        return c;
    }

    private static string CacheDir
    {
        get
        {
            var dir = Path.Combine(Environment.GetFolderPath(Environment.SpecialFolder.LocalApplicationData), "CopModLauncher", "cache");
            Directory.CreateDirectory(dir);
            return dir;
        }
    }

    private static string CachePath(string uuid) => Path.Combine(CacheDir, $"head-{uuid.ToLowerInvariant()}.png");

    /// <summary>Tête déjà en cache (affichage immédiat), ou null.</summary>
    public static BitmapSource? LoadCached(string uuid)
    {
        var path = CachePath(uuid);
        if (!File.Exists(path)) return null;
        try { return LoadPng(File.ReadAllBytes(path)); } catch { return null; }
    }

    /// <summary>Télécharge le skin (sauf si le cache a moins d'une heure) et renvoie la tête 8x8. Null si impossible.</summary>
    public static async Task<BitmapSource?> FetchHeadAsync(string uuid)
    {
        var cache = CachePath(uuid);
        if (File.Exists(cache) && DateTime.UtcNow - File.GetLastWriteTimeUtc(cache) < TimeSpan.FromHours(1))
            return LoadCached(uuid);

        try
        {
            var clean = uuid.Replace("-", "");
            var profileJson = await Http.GetStringAsync($"https://sessionserver.mojang.com/session/minecraft/profile/{clean}");
            using var profile = JsonDocument.Parse(profileJson);

            string? textureB64 = null;
            foreach (var prop in profile.RootElement.GetProperty("properties").EnumerateArray())
                if (prop.GetProperty("name").GetString() == "textures") { textureB64 = prop.GetProperty("value").GetString(); break; }
            if (textureB64 == null) return LoadCached(uuid);

            using var textures = JsonDocument.Parse(Convert.FromBase64String(textureB64));
            var skinUrl = textures.RootElement.GetProperty("textures").GetProperty("SKIN").GetProperty("url").GetString();

            // On n'accepte que les images hébergées par Mojang
            if (skinUrl == null || !Uri.TryCreate(skinUrl, UriKind.Absolute, out var uri) ||
                !(uri.Host == "textures.minecraft.net" || uri.Host.EndsWith(".minecraft.net")))
                return LoadCached(uuid);

            var skinBytes = await Http.GetByteArrayAsync(uri);
            var head = BuildHead(skinBytes);
            if (head == null) return LoadCached(uuid);

            var encoder = new PngBitmapEncoder();
            encoder.Frames.Add(BitmapFrame.Create(head));
            using var ms = new MemoryStream();
            encoder.Save(ms);
            File.WriteAllBytes(cache, ms.ToArray());
            return head;
        }
        catch
        {
            // Hors ligne, limite de l'API, etc. : on garde la tête en cache s'il y en a une
            return LoadCached(uuid);
        }
    }

    /// <summary>Découpe le visage (8,8) et pose par-dessus la couche du chapeau (40,8), en 8x8 pixels.</summary>
    private static BitmapSource? BuildHead(byte[] skinPng)
    {
        var skin = LoadPng(skinPng);
        if (skin.PixelWidth < 64 || skin.PixelHeight < 32) return null;

        var converted = new FormatConvertedBitmap(skin, PixelFormats.Bgra32, null, 0);
        int stride = converted.PixelWidth * 4;
        var all = new byte[stride * converted.PixelHeight];
        converted.CopyPixels(all, stride, 0);

        var head = new byte[8 * 8 * 4];
        for (int y = 0; y < 8; y++)
            for (int x = 0; x < 8; x++)
            {
                int face = (8 + y) * stride + (8 + x) * 4;
                int hat = (8 + y) * stride + (40 + x) * 4;
                int dst = (y * 8 + x) * 4;
                float a = all[hat + 3] / 255f; // le chapeau est posé par-dessus selon sa transparence
                for (int c = 0; c < 3; c++)
                    head[dst + c] = (byte)(all[hat + c] * a + all[face + c] * (1 - a));
                head[dst + 3] = 255;
            }

        var bmp = BitmapSource.Create(8, 8, 96, 96, PixelFormats.Bgra32, null, head, 8 * 4);
        bmp.Freeze();
        return bmp;
    }

    private static BitmapSource LoadPng(byte[] bytes)
    {
        var img = new BitmapImage();
        img.BeginInit();
        img.CacheOption = BitmapCacheOption.OnLoad;
        img.StreamSource = new MemoryStream(bytes);
        img.EndInit();
        img.Freeze();
        return img;
    }
}
