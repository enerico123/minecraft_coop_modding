using System.IO;
using System.Media;
using System.Windows.Media;

namespace CopModLauncher.Services;

/// <summary>
/// Son du bouton JOUER, entièrement synthétisé par le code (aucun fichier audio, rien de protégé) :
/// un arpège doux de notes cristallines qui monte, une basse feutrée et un peu de réverbération.
/// </summary>
public static class SoundFx
{
    private static SoundPlayer? _player;
    private static MediaPlayer? _media;

    /// <summary>Volume général du son de JOUER (0 à 1).</summary>
    private const double Volume = 0.55;

    public static void PlayStart()
    {
        try
        {
            // Un fichier fourni (Assets/Sounds/jouer.mp3 ou .wav) remplace le son synthétisé
            foreach (var ext in new[] { "mp3", "wav" })
            {
                var file = Path.Combine(AppContext.BaseDirectory, "Assets", "Sounds", "jouer." + ext);
                if (!File.Exists(file)) continue;
                _media ??= new MediaPlayer();
                _media.Open(new Uri(file));
                _media.Volume = Volume;
                _media.Play();
                return;
            }

            _player?.Dispose();
            _player = new SoundPlayer(new MemoryStream(BuildWav()));
            _player.Play(); // lecture asynchrone
        }
        catch { /* pas de carte son : tant pis, l'animation reste */ }
    }

    private static byte[] BuildWav()
    {
        const int sr = 44100;
        const double dur = 1.9;
        int n = (int)(sr * dur);
        var dry = new double[n];

        // Arpège montant de Do majeur 9 (Do5 Mi5 Sol5 Si5 Ré6 Sol6) : notes de « kalimba » douces
        double[] notes = { 523.25, 659.25, 783.99, 987.77, 1174.66, 1567.98 };
        for (int k = 0; k < notes.Length; k++)
        {
            double start = 0.02 + k * 0.085;
            double gain = 0.30 * (0.85 + 0.15 * k / (notes.Length - 1)); // un peu plus fort en montant
            for (int i = (int)(start * sr); i < n; i++)
            {
                double t = (double)i / sr - start;
                double attack = Math.Min(1, t / 0.004);                 // attaque très courte mais sans clic
                double env = attack * Math.Exp(-t * 3.6);                // résonance qui s'éteint tranquillement
                double f = notes[k];
                // sinus + un peu de 2e et 3e harmoniques = timbre boisé / cristallin
                double v = Math.Sin(2 * Math.PI * f * t)
                         + 0.28 * Math.Sin(4 * Math.PI * f * t) * Math.Exp(-t * 6)
                         + 0.10 * Math.Sin(6 * Math.PI * f * t) * Math.Exp(-t * 9);
                dry[i] += v * env * gain;
                if (env < 0.0005 && t > 0.3) break;
            }
        }

        // Basse très douce qui « respire » (Do3), attaque lente : donne du corps sans agresser
        for (int i = 0; i < n; i++)
        {
            double t = (double)i / sr;
            double env = Math.Min(1, t / 0.06) * Math.Exp(-t * 2.4);
            dry[i] += Math.Sin(2 * Math.PI * 130.81 * t) * env * 0.22
                    + Math.Sin(2 * Math.PI * 65.41 * t) * env * 0.16;
        }

        // Petite réverbération (4 échos qui se répondent) pour l'ambiance « chill »
        var mix = new double[n];
        int[] delays = { (int)(0.0297 * sr), (int)(0.0371 * sr), (int)(0.0411 * sr), (int)(0.0533 * sr) };
        var wet = new double[n];
        foreach (var d in delays)
        {
            var comb = new double[n];
            for (int i = 0; i < n; i++)
                comb[i] = dry[i] + (i >= d ? comb[i - d] * 0.62 : 0);
            for (int i = 0; i < n; i++) wet[i] += comb[i] * 0.16;
        }
        for (int i = 0; i < n; i++) mix[i] = Math.Tanh((dry[i] * 0.85 + wet[i] * 0.55) * 1.1);

        // Fondus début et fin : pas de clic
        for (int i = 0; i < 200; i++) mix[i] *= i / 200.0;
        for (int i = 0; i < 4000; i++) mix[n - 1 - i] *= i / 4000.0;

        using var ms = new MemoryStream();
        using var w = new BinaryWriter(ms);
        int dataLen = n * 2;
        w.Write("RIFF"u8); w.Write(36 + dataLen); w.Write("WAVE"u8);
        w.Write("fmt "u8); w.Write(16); w.Write((short)1); w.Write((short)1);
        w.Write(sr); w.Write(sr * 2); w.Write((short)2); w.Write((short)16);
        w.Write("data"u8); w.Write(dataLen);
        foreach (var s in mix) w.Write((short)(Math.Clamp(s, -1, 1) * 30000 * Volume));
        return ms.ToArray();
    }
}