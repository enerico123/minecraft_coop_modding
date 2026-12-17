using System.IO;
using System.Net.Sockets;
using System.Text;
using System.Text.Json;

namespace CopModLauncher.Services;

/// <summary>Un morceau de texte du MOTD, avec sa couleur (hex #RRGGBB) et son gras.</summary>
public sealed record MotdRun(string Text, string? Color, bool Bold);

public sealed record ServerStatus(
    bool Online,
    int Players,
    int MaxPlayers,
    IReadOnlyList<string> PlayerNames,
    IReadOnlyList<MotdRun> Motd,
    byte[]? Icon)
{
    public static ServerStatus Offline { get; } =
        new(false, 0, 0, Array.Empty<string>(), Array.Empty<MotdRun>(), null);
}

/// <summary>
/// Interroge un serveur Minecraft avec le protocole « Server List Ping » (TCP), sans aucun site tiers.
/// </summary>
public static class ServerStatusService
{
    private const int ProtocolVersion = 767; // 1.21.1 ; le serveur répond le statut quelle que soit la version

    public static async Task<ServerStatus> QueryAsync(string address, CancellationToken ct = default)
    {
        try
        {
            using var timeout = CancellationTokenSource.CreateLinkedTokenSource(ct);
            timeout.CancelAfter(TimeSpan.FromSeconds(6));

            var (host, port) = SplitAddress(address);
            using var client = new TcpClient();
            await client.ConnectAsync(host, port, timeout.Token);
            var stream = client.GetStream();

            // 1) Poignée de main (état suivant = 1 : statut), 2) demande de statut
            var handshake = new List<byte>();
            handshake.AddRange(VarInt(0x00));
            handshake.AddRange(VarInt(ProtocolVersion));
            var hostBytes = Encoding.UTF8.GetBytes(host);
            handshake.AddRange(VarInt(hostBytes.Length));
            handshake.AddRange(hostBytes);
            handshake.Add((byte)(port >> 8));
            handshake.Add((byte)(port & 0xFF));
            handshake.AddRange(VarInt(1));
            await WritePacket(stream, handshake, timeout.Token);
            await WritePacket(stream, new[] { (byte)0x00 }, timeout.Token);

            // 3) Réponse : longueur, id, puis le JSON
            int length = await ReadVarInt(stream, timeout.Token);
            if (length <= 0 || length > 2_000_000) return ServerStatus.Offline;
            var body = new byte[length];
            await ReadExactly(stream, body, timeout.Token);

            int pos = 0;
            int packetId = ReadVarIntFrom(body, ref pos);
            if (packetId != 0x00) return ServerStatus.Offline;
            int jsonLen = ReadVarIntFrom(body, ref pos);
            var json = Encoding.UTF8.GetString(body, pos, Math.Min(jsonLen, body.Length - pos));

            return Parse(json);
        }
        catch
        {
            return ServerStatus.Offline; // injoignable, éteint, pare-feu… : simplement « hors ligne »
        }
    }

    // ===== Lecture de la réponse =====

    private static ServerStatus Parse(string json)
    {
        using var doc = JsonDocument.Parse(json);
        var root = doc.RootElement;

        int online = 0, max = 0;
        var names = new List<string>();
        if (root.TryGetProperty("players", out var players))
        {
            if (players.TryGetProperty("online", out var o)) online = o.GetInt32();
            if (players.TryGetProperty("max", out var m)) max = m.GetInt32();
            if (players.TryGetProperty("sample", out var sample) && sample.ValueKind == JsonValueKind.Array)
                foreach (var p in sample.EnumerateArray())
                    if (p.TryGetProperty("name", out var n) && n.GetString() is { Length: > 0 } name)
                    {
                        var clean = StripCodes(name).Trim();
                        if (clean.Length > 0) names.Add(clean);
                    }
        }

        var motd = new List<MotdRun>();
        if (root.TryGetProperty("description", out var desc)) ParseChat(desc, null, false, motd);
        TrimMotd(motd);

        byte[]? icon = null;
        if (root.TryGetProperty("favicon", out var fav) && fav.GetString() is { } uri)
        {
            int comma = uri.IndexOf(',');
            if (uri.StartsWith("data:image/png", StringComparison.Ordinal) && comma > 0)
                try { icon = Convert.FromBase64String(uri[(comma + 1)..]); } catch { }
        }

        return new ServerStatus(true, online, max, names, motd, icon);
    }

    // ===== MOTD : texte JSON de Minecraft + codes § =====

    private static readonly Dictionary<char, string> LegacyColors = new()
    {
        ['0'] = "#000000", ['1'] = "#0000AA", ['2'] = "#00AA00", ['3'] = "#00AAAA",
        ['4'] = "#AA0000", ['5'] = "#AA00AA", ['6'] = "#FFAA00", ['7'] = "#AAAAAA",
        ['8'] = "#555555", ['9'] = "#5555FF", ['a'] = "#55FF55", ['b'] = "#55FFFF",
        ['c'] = "#FF5555", ['d'] = "#FF55FF", ['e'] = "#FFFF55", ['f'] = "#FFFFFF",
    };

    private static readonly Dictionary<string, string> NamedColors = new()
    {
        ["black"] = "#000000", ["dark_blue"] = "#0000AA", ["dark_green"] = "#00AA00", ["dark_aqua"] = "#00AAAA",
        ["dark_red"] = "#AA0000", ["dark_purple"] = "#AA00AA", ["gold"] = "#FFAA00", ["gray"] = "#AAAAAA",
        ["dark_gray"] = "#555555", ["blue"] = "#5555FF", ["green"] = "#55FF55", ["aqua"] = "#55FFFF",
        ["red"] = "#FF5555", ["light_purple"] = "#FF55FF", ["yellow"] = "#FFFF55", ["white"] = "#FFFFFF",
    };

    private static void ParseChat(JsonElement el, string? color, bool bold, List<MotdRun> output)
    {
        switch (el.ValueKind)
        {
            case JsonValueKind.String:
                AddLegacy(el.GetString() ?? "", color, bold, output);
                break;

            case JsonValueKind.Array:
                foreach (var part in el.EnumerateArray()) ParseChat(part, color, bold, output);
                break;

            case JsonValueKind.Object:
                if (el.TryGetProperty("color", out var c) && c.GetString() is { } cs)
                    color = NamedColors.TryGetValue(cs, out var named) ? named : (cs.StartsWith('#') && cs.Length == 7 ? cs : color);
                if (el.TryGetProperty("bold", out var b)) bold = b.ValueKind == JsonValueKind.True;
                if (el.TryGetProperty("text", out var t)) AddLegacy(t.GetString() ?? "", color, bold, output);
                if (el.TryGetProperty("extra", out var extra)) ParseChat(extra, color, bold, output);
                break;
        }
    }

    /// <summary>Découpe un texte contenant des codes §x (couleur, §l gras, §r remise à zéro).</summary>
    private static void AddLegacy(string text, string? color, bool bold, List<MotdRun> output)
    {
        var sb = new StringBuilder();
        void Flush() { if (sb.Length > 0) { output.Add(new MotdRun(sb.ToString(), color, bold)); sb.Clear(); } }

        for (int i = 0; i < text.Length; i++)
        {
            if (text[i] == '§' && i + 1 < text.Length)
            {
                char code = char.ToLowerInvariant(text[++i]);
                Flush();
                if (LegacyColors.TryGetValue(code, out var lc)) { color = lc; bold = false; }
                else if (code == 'l') bold = true;
                else if (code == 'r') { color = null; bold = false; }
                continue; // autres styles (italique, souligné…) ignorés
            }
            sb.Append(text[i]);
        }
        Flush();
    }

    private static string StripCodes(string s)
    {
        var sb = new StringBuilder();
        for (int i = 0; i < s.Length; i++)
        {
            if (s[i] == '§') { i++; continue; }
            sb.Append(s[i]);
        }
        return sb.ToString();
    }

    /// <summary>Le MOTD tient sur une ligne : les retours à la ligne deviennent « · », espaces de bord enlevés.</summary>
    private static void TrimMotd(List<MotdRun> runs)
    {
        for (int i = 0; i < runs.Count; i++)
            runs[i] = runs[i] with { Text = runs[i].Text.Replace("\r", "").Replace("\n", "  ·  ") };
        while (runs.Count > 0 && string.IsNullOrWhiteSpace(runs[^1].Text)) runs.RemoveAt(runs.Count - 1);
        while (runs.Count > 0 && string.IsNullOrWhiteSpace(runs[0].Text)) runs.RemoveAt(0);
        if (runs.Count > 0) runs[0] = runs[0] with { Text = runs[0].Text.TrimStart() };
        if (runs.Count > 0) runs[^1] = runs[^1] with { Text = runs[^1].Text.TrimEnd() };
    }

    // ===== Petits outils du protocole =====

    private static (string host, int port) SplitAddress(string address)
    {
        address = address.Trim();
        int colon = address.LastIndexOf(':');
        if (colon > 0 && int.TryParse(address[(colon + 1)..], out var port) && !address.Contains(']'))
            return (address[..colon], port);
        return (address, 25565);
    }

    private static List<byte> VarInt(int value)
    {
        var bytes = new List<byte>();
        uint v = (uint)value;
        do
        {
            byte b = (byte)(v & 0x7F);
            v >>= 7;
            if (v != 0) b |= 0x80;
            bytes.Add(b);
        } while (v != 0);
        return bytes;
    }

    private static async Task WritePacket(NetworkStream stream, IEnumerable<byte> payload, CancellationToken ct)
    {
        var data = payload.ToArray();
        var packet = new List<byte>(VarInt(data.Length));
        packet.AddRange(data);
        await stream.WriteAsync(packet.ToArray(), ct);
    }

    private static async Task<int> ReadVarInt(NetworkStream stream, CancellationToken ct)
    {
        int result = 0, shift = 0;
        var one = new byte[1];
        while (true)
        {
            await ReadExactly(stream, one, ct);
            result |= (one[0] & 0x7F) << shift;
            if ((one[0] & 0x80) == 0) return result;
            shift += 7;
            if (shift > 35) throw new InvalidDataException("VarInt trop long");
        }
    }

    private static int ReadVarIntFrom(byte[] data, ref int pos)
    {
        int result = 0, shift = 0;
        while (true)
        {
            byte b = data[pos++];
            result |= (b & 0x7F) << shift;
            if ((b & 0x80) == 0) return result;
            shift += 7;
            if (shift > 35) throw new InvalidDataException("VarInt trop long");
        }
    }

    private static async Task ReadExactly(NetworkStream stream, byte[] buffer, CancellationToken ct)
    {
        int read = 0;
        while (read < buffer.Length)
        {
            int n = await stream.ReadAsync(buffer.AsMemory(read), ct);
            if (n == 0) throw new EndOfStreamException();
            read += n;
        }
    }
}
