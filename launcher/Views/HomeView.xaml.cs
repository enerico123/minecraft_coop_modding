using System.Diagnostics;
using System.IO;
using System.Windows;
using System.Windows.Controls;
using System.Windows.Documents;
using System.Windows.Media;
using System.Windows.Media.Imaging;
using System.Windows.Shapes;
using CopModLauncher.Services;

namespace CopModLauncher.Views;

public partial class HomeView : UserControl
{
    private readonly MainWindow _owner;

    public HomeView(MainWindow owner)
    {
        _owner = owner;
        InitializeComponent();

        // Le bouton « Espace dev » n'apparaît que si le projet (mode développeur) est présent sur le PC.
        DevButton.Visibility = DevService.FindRepo(LauncherSettings.Load()) != null ? Visibility.Visible : Visibility.Collapsed;

        Loaded += (_, _) =>
        {
            _owner.PlayStateChanged += ApplyPlayState;
            LiveData.ServerChanged += RenderServer;
            LiveData.NewsChanged += RenderNews;
            ApplyPlayState();
            RenderServer();
            RenderNews();

            // Apparition échelonnée des panneaux
            Motion.FadeSlideIn(ServerCard, 0);
            Motion.FadeSlideIn(NewsCard, 90);
            Motion.FadeSlideIn(PlayButton, 190, 24);
            Motion.FadeSlideIn(BottomBar, 290, 14);
        };
        Unloaded += (_, _) =>
        {
            _owner.PlayStateChanged -= ApplyPlayState;
            LiveData.ServerChanged -= RenderServer;
            LiveData.NewsChanged -= RenderNews;
        };
    }

    // ===== État du serveur =====

    private void RenderServer()
    {
        var s = LiveData.Server;
        if (s == null) return; // première mesure pas encore arrivée

        if (!s.Online)
        {
            StatusDot.Fill = new SolidColorBrush(Color.FromRgb(0xEF, 0x44, 0x44));
            StatusDot.Effect = null;
            StatusTitle.Text = "Serveur hors ligne";
            Motd.Inlines.Clear();
            PlayerNames.Text = "Il est peut-être en train de redémarrer.";
            PlayerCount.Text = "";
            IconBox.Visibility = Visibility.Collapsed;
            return;
        }

        StatusDot.Fill = (Brush)FindResource("Online");
        StatusDot.Effect = new System.Windows.Media.Effects.DropShadowEffect
        {
            Color = Color.FromRgb(0x4A, 0xDE, 0x80), BlurRadius = 12, ShadowDepth = 0, Opacity = 0.9,
        };
        StatusTitle.Text = "Serveur en ligne";
        PlayerCount.Text = $"{s.Players} / {s.MaxPlayers}";

        // MOTD avec ses couleurs
        Motd.Inlines.Clear();
        foreach (var run in s.Motd)
        {
            var r = new Run(run.Text) { Foreground = MotdBrush(run.Color) };
            if (run.Bold) r.FontWeight = FontWeights.Bold;
            Motd.Inlines.Add(r);
        }

        // Pseudos des joueurs connectés (si le serveur les envoie)
        PlayerNames.Text = s.Players == 0
            ? "Personne en ligne pour le moment"
            : s.PlayerNames.Count > 0
                ? string.Join(", ", s.PlayerNames.Take(8)) + (s.Players > 8 ? "…" : "")
                : $"{s.Players} joueur(s) connecté(s)";

        // Icône du serveur
        if (s.Icon != null)
        {
            try
            {
                var img = new BitmapImage();
                img.BeginInit();
                img.CacheOption = BitmapCacheOption.OnLoad;
                img.StreamSource = new MemoryStream(s.Icon);
                img.EndInit();
                img.Freeze();
                ServerIcon.Source = img;
                IconBox.Visibility = Visibility.Visible;
            }
            catch { IconBox.Visibility = Visibility.Collapsed; }
        }
        else IconBox.Visibility = Visibility.Collapsed;
    }

    /// <summary>Couleur du MOTD ; les couleurs très sombres sont éclaircies pour rester lisibles sur le fond.</summary>
    private static Brush MotdBrush(string? hex)
    {
        if (string.IsNullOrEmpty(hex)) return new SolidColorBrush(Color.FromRgb(0xF4, 0xF4, 0xF6));
        var c = (Color)ColorConverter.ConvertFromString(hex);
        double lum = 0.299 * c.R + 0.587 * c.G + 0.114 * c.B;
        if (lum < 70)
        {
            const double k = 0.45; // mélange avec du blanc
            c = Color.FromRgb((byte)(c.R + (255 - c.R) * k), (byte)(c.G + (255 - c.G) * k), (byte)(c.B + (255 - c.B) * k));
        }
        return new SolidColorBrush(c);
    }

    // ===== Nouveautés =====

    private void RenderNews()
    {
        NewsList.Children.Clear();
        var items = LiveData.News;
        NewsEmpty.Visibility = items.Count == 0 ? Visibility.Visible : Visibility.Collapsed;
        if (items.Count == 0) { NewsEmpty.Text = "Aucune nouveauté pour le moment."; return; }

        foreach (var item in items)
            NewsList.Children.Add(BuildNewsRow(item));
    }

    private UIElement BuildNewsRow(NewsItem item)
    {
        var grid = new Grid { Margin = new Thickness(0, 1, 0, 1) };
        grid.ColumnDefinitions.Add(new ColumnDefinition { Width = GridLength.Auto });
        grid.ColumnDefinitions.Add(new ColumnDefinition { Width = new GridLength(1, GridUnitType.Star) });

        grid.Children.Add(BuildAvatar(item));

        var text = new StackPanel { Margin = new Thickness(12, 0, 0, 0), VerticalAlignment = VerticalAlignment.Center };
        text.Children.Add(new TextBlock
        {
            Text = item.Title,
            Style = (Style)FindResource("Base"),
            FontWeight = FontWeights.SemiBold,
            TextTrimming = TextTrimming.CharacterEllipsis,
        });
        text.Children.Add(new TextBlock
        {
            Text = $"par {item.Author} · {NewsService.RelativeTime(item.MergedAtUtc)}",
            Style = (Style)FindResource("Muted"),
            FontSize = 13,
        });
        Grid.SetColumn(text, 1);
        grid.Children.Add(text);

        var button = new Button
        {
            Style = (Style)FindResource("ProfileButton"),
            Content = grid,
            HorizontalContentAlignment = HorizontalAlignment.Stretch,
            ToolTip = "Ouvrir la Pull Request sur GitHub",
        };
        button.Click += (_, _) => OpenUrl(item.Url);
        return button;
    }

    private static UIElement BuildAvatar(NewsItem item)
    {
        // Pastille de secours (initiale) sous l'avatar, au cas où il ne charge pas (hors ligne)
        var holder = new Grid { Width = 30, Height = 30, VerticalAlignment = VerticalAlignment.Center };
        holder.Children.Add(new Ellipse { Fill = new SolidColorBrush(Color.FromRgb(0x23, 0x2B, 0x45)) });
        holder.Children.Add(new TextBlock
        {
            Text = item.Author.Length > 0 ? item.Author[..1].ToUpperInvariant() : "?",
            HorizontalAlignment = HorizontalAlignment.Center,
            VerticalAlignment = VerticalAlignment.Center,
            Foreground = new SolidColorBrush(Color.FromRgb(0x7D, 0xF0, 0xE4)),
            FontWeight = FontWeights.Bold,
        });

        if (Uri.TryCreate(item.AvatarUrl, UriKind.Absolute, out var uri) && uri.Host.EndsWith("githubusercontent.com"))
        {
            try
            {
                var bmp = new BitmapImage();
                bmp.BeginInit();
                bmp.UriSource = new Uri(item.AvatarUrl + (item.AvatarUrl.Contains('?') ? "&" : "?") + "s=60");
                bmp.DecodePixelWidth = 60;
                bmp.CacheOption = BitmapCacheOption.OnLoad;
                bmp.EndInit();
                var circle = new Ellipse { Fill = new ImageBrush(bmp) { Stretch = Stretch.UniformToFill } };
                // Si le téléchargement échoue, on enlève le cercle vide
                bmp.DownloadFailed += (_, _) => holder.Children.Remove(circle);
                holder.Children.Add(circle);
            }
            catch { /* on garde l'initiale */ }
        }
        return holder;
    }

    private static void OpenUrl(string url)
    {
        // Uniquement des liens GitHub, ouverts dans le navigateur
        if (Uri.TryCreate(url, UriKind.Absolute, out var u) && u.Scheme == Uri.UriSchemeHttps && u.Host == "github.com")
            try { Process.Start(new ProcessStartInfo(u.AbsoluteUri) { UseShellExecute = true }); } catch { }
    }

    // ===== Bouton JOUER =====

    // Reflète l'état du lancement (JOUER, Préparation…, Mise à jour des mods…, En jeu…)
    private void ApplyPlayState()
    {
        PlayLabel.Text = _owner.PlayText;
        PlayButton.IsEnabled = _owner.PlayEnabled;
        PlayIcon.Visibility = _owner.PlayEnabled ? Visibility.Visible : Visibility.Collapsed;
        PlayLabel.FontSize = _owner.PlayEnabled ? 30 : 22;
    }

    private void Play_Click(object sender, RoutedEventArgs e) => _ = _owner.PlayAsync(PlayButton);

    private void Dev_Click(object sender, RoutedEventArgs e) => _owner.ShowDev();
    private void Settings_Click(object sender, RoutedEventArgs e) => _owner.ShowSettings();
    private void Repair_Click(object sender, RoutedEventArgs e) => _owner.ShowRepair();
}
