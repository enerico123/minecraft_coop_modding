using System.Windows.Controls;
using System.Windows.Media;
using System.Windows.Shapes;

namespace CopModLauncher;

/// <summary>Petite tête 8x8 en pixel art. Pour l'instant : tête générique originale (pas de skin Mojang).</summary>
public partial class PixelHead : UserControl
{
    // Silhouette neutre « pas encore connecté » (originale). Légende : . = fond, a = tête, b = épaules
    private static readonly string[] Generic =
    {
        "........",
        "..aaaa..",
        ".aaaaaa.",
        ".aaaaaa.",
        "..aaaa..",
        ".bbbbbb.",
        "bbbbbbbb",
        "bbbbbbbb",
    };

    private static readonly Dictionary<char, Color> Palette = new()
    {
        ['a'] = Color.FromRgb(0x9A, 0xA4, 0xBE),
        ['b'] = Color.FromRgb(0x5E, 0x69, 0x87),
    };
    public PixelHead()
    {
        InitializeComponent();
        Draw(Generic);
    }

    /// <summary>Affiche la vraie tête (8x8) du joueur, ou revient à la silhouette si null.</summary>
    public void SetSkin(System.Windows.Media.Imaging.BitmapSource? head)
    {
        Skin.Source = head;
        Skin.Visibility = head == null ? System.Windows.Visibility.Collapsed : System.Windows.Visibility.Visible;
        Silhouette.Visibility = head == null ? System.Windows.Visibility.Visible : System.Windows.Visibility.Collapsed;
    }

    public void Draw(string[] map)
    {
        Pixels.Children.Clear();
        for (int y = 0; y < map.Length; y++)
            for (int x = 0; x < map[y].Length; x++)
            {
                if (!Palette.TryGetValue(map[y][x], out var c)) continue;
                // +0.02 : évite les fines lignes entre pixels voisins
                var r = new Rectangle { Width = 1.02, Height = 1.02, Fill = new SolidColorBrush(c) };
                Canvas.SetLeft(r, x);
                Canvas.SetTop(r, y);
                Pixels.Children.Add(r);
            }
    }
}
