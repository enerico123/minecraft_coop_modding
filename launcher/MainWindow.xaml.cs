using System.IO;
using System.Windows;
using System.Windows.Controls;
using System.Windows.Media;
using System.Windows.Shapes;
using System.Windows.Media.Animation;
using System.Windows.Threading;
using CopModLauncher.Services;
using CopModLauncher.Views;

namespace CopModLauncher;

public partial class MainWindow : Window
{
    private UserControl? _current;
    private FileSystemWatcher? _watcher;
    private readonly DispatcherTimer _debounce = new() { Interval = TimeSpan.FromMilliseconds(600) };
    private readonly DispatcherTimer _toastTimer = new();
    private string? _shownUuid;

    /// <summary>Compte Prism actif (null = pas connecté). Utilisé par l'étape 3 (JOUER).</summary>
    public PlayerAccount? Account { get; private set; }

    public MainWindow()
    {
        InitializeComponent();
        Loaded += (_, _) =>
        {
            StartBackground();
            ShowHome(animate: false);
            WatchAccounts();
            _ = RefreshAccountAsync();
            _ = ServerLoopAsync();
            _ = NewsLoopAsync();
            _ = UpdateLoopAsync();
        };

        // Au retour dans le launcher (par exemple après s'être connecté dans Prism), on relit le compte.
        Activated += (_, _) => _ = RefreshAccountAsync();
        _debounce.Tick += (_, _) => { _debounce.Stop(); _ = RefreshAccountAsync(); };
        _toastTimer.Tick += (_, _) => { _toastTimer.Stop(); Toast.BeginAnimation(OpacityProperty, new DoubleAnimation(0, TimeSpan.FromMilliseconds(300))); };
        Closed += (_, _) => _watcher?.Dispose();
    }

    // ===== Mise à jour automatique du launcher =====

    private UpdateInfo? _update;
    private bool _updating;

    private async Task UpdateLoopAsync()
    {
        if (!UpdateService.CanSelfUpdate) return; // version de développement ou dossier non modifiable
        while (true)
        {
            var info = await UpdateService.CheckAsync();
            if (info != null && !_updating)
            {
                _update = info;
                UpdateText.Text = $"Mise à jour {info.Version.Major}.{info.Version.Minor}.{info.Version.Build}";
                UpdateButton.ToolTip = "Une nouvelle version du launcher est disponible : clique pour l'installer.";
                if (UpdateButton.Visibility != Visibility.Visible)
                {
                    UpdateButton.Visibility = Visibility.Visible;
                    ShowToast($"Nouvelle version du launcher disponible ({info.Version.Major}.{info.Version.Minor}.{info.Version.Build}). Clique sur « Mise à jour » en haut.", 8);
                }
            }
            await Task.Delay(TimeSpan.FromHours(4));
        }
    }

    private async void Update_Click(object sender, RoutedEventArgs e)
    {
        if (_update == null || _updating) return;
        if (_playing) { ShowToast("Attends la fin du lancement du jeu avant de mettre à jour."); return; }

        _updating = true;
        UpdateButton.IsEnabled = false;
        UpdateText.Text = "Téléchargement…";
        var progress = new Progress<int>(p => UpdateText.Text = $"Téléchargement {p} %");

        var error = await UpdateService.DownloadAndStartAsync(_update, progress);
        if (error == null)
        {
            UpdateText.Text = "Redémarrage…";
            Application.Current.Shutdown(); // le script de mise à jour attend la fermeture, remplace les fichiers et relance
            return;
        }

        // Échec : on garde la version actuelle, sans rien casser
        _updating = false;
        UpdateButton.IsEnabled = true;
        UpdateText.Text = $"Mise à jour {_update.Version.Major}.{_update.Version.Minor}.{_update.Version.Build}";
        ShowToast(error + " Ton launcher actuel fonctionne toujours.", 9);
    }
    // ===== État du serveur (toutes les 30 s) et nouveautés (toutes les 10 min) =====

    private async Task ServerLoopAsync()
    {
        while (true)
        {
            var address = LauncherSettings.Load().ServerAddress;
            LiveData.SetServer(await ServerStatusService.QueryAsync(address));
            await Task.Delay(TimeSpan.FromSeconds(30));
        }
    }

    private async Task NewsLoopAsync()
    {
        LiveData.SetNews(NewsService.GetCached().Take(4).ToList()); // le cache s'affiche tout de suite
        while (true)
        {
            LiveData.SetNews(await NewsService.FetchAsync(4));
            await Task.Delay(TimeSpan.FromMinutes(10));
        }
    }
    // ===== Compte et tête du joueur =====

    private async Task RefreshAccountAsync()
    {
        var account = await Task.Run(AccountService.ReadActive);
        Account = account;

        if (account == null)
        {
            _shownUuid = null;
            PlayerName.Text = "Se connecter";
            PlayerSub.Text = "Compte Microsoft";
            ProfileButton.ToolTip = "Se connecter avec Prism";
            Head.SetSkin(null);
            return;
        }

        PlayerName.Text = account.Name;
        PlayerSub.Text = "Connecté";
        ProfileButton.ToolTip = "Gérer mes comptes dans Prism";

        if (_shownUuid == account.Uuid) return; // même joueur : la tête est déjà à jour
        _shownUuid = account.Uuid;

        // 1) la tête en cache s'affiche tout de suite, 2) puis la version fraîche du réseau
        var cached = await Task.Run(() => SkinService.LoadCached(account.Uuid));
        if (_shownUuid == account.Uuid && cached != null) Head.SetSkin(cached);

        var fresh = await SkinService.FetchHeadAsync(account.Uuid);
        if (_shownUuid == account.Uuid && fresh != null) Head.SetSkin(fresh);
    }

    /// <summary>Surveille accounts.json : le launcher se met à jour tout seul quand Prism change de compte.</summary>
    private void WatchAccounts()
    {
        try
        {
            if (!Directory.Exists(PrismService.DataDir)) return;
            _watcher = new FileSystemWatcher(PrismService.DataDir, "accounts.json*")
            {
                NotifyFilter = NotifyFilters.LastWrite | NotifyFilters.FileName | NotifyFilters.Size,
                EnableRaisingEvents = true,
            };
            FileSystemEventHandler h = (_, _) => Dispatcher.BeginInvoke(() => { _debounce.Stop(); _debounce.Start(); });
            _watcher.Changed += h;
            _watcher.Created += h;
            _watcher.Renamed += (_, _) => Dispatcher.BeginInvoke(() => { _debounce.Stop(); _debounce.Start(); });
        }
        catch { /* sans surveillance, le rafraîchissement au retour dans la fenêtre suffit */ }
    }

    private void Profile_Click(object sender, RoutedEventArgs e)
    {
        if (!PrismService.OpenPrism())
        {
            ShowToast("Prism est introuvable. Relance l'installeur, ou installe Prism Launcher.");
            return;
        }

        // Prism n'a pas d'option en ligne de commande pour ouvrir directement ses comptes.
        ShowToast(Account == null
            ? "Prism s'ouvre : clique sur ton profil en haut à droite, puis « Gérer les comptes » pour te connecter. Reviens ici ensuite."
            : "Prism s'ouvre : clique sur ton profil en haut à droite, puis « Gérer les comptes ». Reviens ici ensuite.", 9);
    }


    // ===== JOUER =====

    private bool _playing;
    public string PlayText { get; private set; } = "JOUER";
    public bool PlayEnabled { get; private set; } = true;
    public event Action? PlayStateChanged;

    private void SetPlayState(string text, bool enabled)
    {
        PlayText = text;
        PlayEnabled = enabled;
        PlayStateChanged?.Invoke();
    }

    public async Task PlayAsync(FrameworkElement source)
    {
        if (_playing) return;
        var s = LauncherSettings.Load();

        // Vérifications avant de lancer quoi que ce soit
        if (PrismService.FindExe() == null)
        {
            ShowToast("Prism est introuvable. Relance l'installeur ou installe Prism Launcher.", 8);
            return;
        }
        if (!GameService.InstanceExists(s.InstanceName))
        {
            ShowToast($"L'instance « {s.InstanceName} » est introuvable dans Prism. Le bouton « Réparer » arrivera bientôt ; en attendant, relance l'installeur.", 9);
            return;
        }
        if (await Task.Run(() => GameService.GetPhase(s.InstanceName)) == GamePhase.Running)
        {
            ShowToast("Minecraft est déjà lancé.");
            return;
        }

        _playing = true;
        try
        {
            // Le moment satisfaisant : onde, éclair et son
            PlayEffect(source);
            if (s.PlaySound) SoundFx.PlayStart();
            SetPlayState("Préparation…", false);

            var error = GameService.Launch(s);
            if (error != null)
            {
                ShowToast(error, 9);
                return;
            }

            // Attente du jeu : on suit la mise à jour des mods puis le démarrage de Minecraft
            var started = DateTime.UtcNow;
            bool sawUpdate = false, gameUp = false;
            while (DateTime.UtcNow - started < TimeSpan.FromMinutes(5))
            {
                await Task.Delay(1000);
                var phase = await Task.Run(() => GameService.GetPhase(s.InstanceName));

                if (phase == GamePhase.Running) { gameUp = true; break; }
                if (phase == GamePhase.UpdatingMods) { sawUpdate = true; SetPlayState("Mise à jour des mods…", false); }
                else if (sawUpdate || DateTime.UtcNow - started > TimeSpan.FromSeconds(10)) SetPlayState("Lancement…", false);
            }

            if (!gameUp)
            {
                ShowToast("Minecraft ne s'est pas lancé. Regarde la fenêtre de Prism pour voir l'erreur.", 9);
                return;
            }

            SetPlayState("En jeu", false);
            if (s.MinimizeDuringGame) WindowState = WindowState.Minimized;

            // On attend que le jeu soit fermé, puis le launcher réapparaît
            int missing = 0;
            while (missing < 3) // 3 mesures de suite sans jeu = fermé (évite une fausse alerte)
            {
                await Task.Delay(2000);
                var phase = await Task.Run(() => GameService.GetPhase(s.InstanceName));
                missing = phase == GamePhase.Running ? 0 : missing + 1;
            }

            if (WindowState == WindowState.Minimized) WindowState = WindowState.Normal;
            Activate();
        }
        finally
        {
            _playing = false;
            SetPlayState("JOUER", true);
        }
    }

    /// <summary>Onde qui traverse la fenêtre depuis le bouton + éclair léger.</summary>
    private void PlayEffect(FrameworkElement source)
    {
        var center = source.TransformToAncestor(this).Transform(new Point(source.ActualWidth / 2, source.ActualHeight / 2));
        var accent = (Color)FindResource("AccentColor");
        var light = (Color)FindResource("AccentLightColor");

        // Éclair : la fenêtre s'éclaire une fraction de seconde
        var flash = new Rectangle { Width = ActualWidth, Height = ActualHeight, Fill = new SolidColorBrush(light), Opacity = 0 };
        FxLayer.Children.Add(flash);
        var flashAnim = new DoubleAnimationUsingKeyFrames();
        flashAnim.KeyFrames.Add(new LinearDoubleKeyFrame(0.28, TimeSpan.FromMilliseconds(70)));
        flashAnim.KeyFrames.Add(new EasingDoubleKeyFrame(0, TimeSpan.FromMilliseconds(520), new CubicEase { EasingMode = EasingMode.EaseOut }));
        flashAnim.Completed += (_, _) => FxLayer.Children.Remove(flash);
        flash.BeginAnimation(OpacityProperty, flashAnim);

        // Trois ondes décalées
        for (int i = 0; i < 3; i++)
        {
            const double size = 200;
            var scale = new ScaleTransform(0.1, 0.1);
            var ring = new Ellipse
            {
                Width = size,
                Height = size,
                Stroke = new SolidColorBrush(i == 0 ? light : accent),
                StrokeThickness = 4 - i,
                Fill = new RadialGradientBrush(
                    Color.FromArgb(0x00, accent.R, accent.G, accent.B),
                    Color.FromArgb(0x30, accent.R, accent.G, accent.B)),
                RenderTransformOrigin = new Point(0.5, 0.5),
                RenderTransform = scale,
                Opacity = 0,
            };
            Canvas.SetLeft(ring, center.X - size / 2);
            Canvas.SetTop(ring, center.Y - size / 2);
            FxLayer.Children.Add(ring);

            var delay = TimeSpan.FromMilliseconds(i * 130);
            var dur = TimeSpan.FromMilliseconds(950);
            var ease = new CubicEase { EasingMode = EasingMode.EaseOut };
            scale.BeginAnimation(ScaleTransform.ScaleXProperty, new DoubleAnimation(0.1, 9, dur) { BeginTime = delay, EasingFunction = ease });
            var sy = new DoubleAnimation(0.1, 9, dur) { BeginTime = delay, EasingFunction = ease };
            sy.Completed += (_, _) => FxLayer.Children.Remove(ring);
            scale.BeginAnimation(ScaleTransform.ScaleYProperty, sy);

            var fade = new DoubleAnimationUsingKeyFrames { BeginTime = delay };
            fade.KeyFrames.Add(new LinearDoubleKeyFrame(0.9, TimeSpan.FromMilliseconds(60)));
            fade.KeyFrames.Add(new EasingDoubleKeyFrame(0, dur, new CubicEase { EasingMode = EasingMode.EaseOut }));
            ring.BeginAnimation(OpacityProperty, fade);
        }
    }
    // ===== Message temporaire =====

    public void ShowToast(string text, int seconds = 6)
    {
        ToastText.Text = text;
        Toast.BeginAnimation(OpacityProperty, new DoubleAnimation(0, 1, TimeSpan.FromMilliseconds(220)));
        _toastTimer.Stop();
        _toastTimer.Interval = TimeSpan.FromSeconds(seconds);
        _toastTimer.Start();
    }

    // ===== Navigation entre écrans =====

    public void ShowHome(bool animate = true) => Navigate(new HomeView(this), animate);
    public void ShowSettings() => Navigate(new SettingsView(this));
    public void ShowRepair() => Navigate(new RepairView(this));
    public void ShowDev() => Navigate(new DevView(this));

    private void Navigate(UserControl next, bool animate = true)
    {
        if (!animate || _current == null)
        {
            Host.Content = _current = next;
            return;
        }

        // L'ancien écran disparaît vite, le nouveau arrive avec ses propres animations.
        var old = _current;
        _current = next;
        Motion.FadeOut(old, 130, () =>
        {
            Host.Content = next;
            next.Opacity = 0;
            next.BeginAnimation(OpacityProperty, new DoubleAnimation(0, 1, TimeSpan.FromMilliseconds(180)));
        });
    }

    // ===== Fond animé : deux grandes lueurs qui dérivent doucement (très léger pour le processeur) =====

    private void StartBackground()
    {
        Drift(OrbTealShift, 90, 60, 19);
        Drift(OrbVioletShift, -110, 80, 23);
    }

    private static void Drift(System.Windows.Media.TranslateTransform t, double dx, double dy, double seconds)
    {
        var ease = new SineEase { EasingMode = EasingMode.EaseInOut };
        var span = TimeSpan.FromSeconds(seconds);
        t.BeginAnimation(System.Windows.Media.TranslateTransform.XProperty,
            new DoubleAnimation(0, dx, span) { AutoReverse = true, RepeatBehavior = RepeatBehavior.Forever, EasingFunction = ease });
        t.BeginAnimation(System.Windows.Media.TranslateTransform.YProperty,
            new DoubleAnimation(0, dy, span * 1.3) { AutoReverse = true, RepeatBehavior = RepeatBehavior.Forever, EasingFunction = ease });
    }

    // ===== Barre de titre =====

    private void Minimize_Click(object sender, RoutedEventArgs e) => WindowState = WindowState.Minimized;
    private void Close_Click(object sender, RoutedEventArgs e) => Close();
}
