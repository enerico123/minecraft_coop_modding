using System.Windows;
using System.Windows.Controls;
using System.Windows.Input;
using System.Windows.Media;
using CopModLauncher.Services;

namespace CopModLauncher.Views;

public partial class DevView : UserControl
{
    private readonly MainWindow _owner;
    private readonly LauncherSettings _settings = LauncherSettings.Load();
    private readonly string? _repo;
    private bool _busy;

    public DevView(MainWindow owner)
    {
        _owner = owner;
        InitializeComponent();
        _repo = DevService.FindRepo(_settings);
        RepoPathText.Text = _repo ?? "Projet introuvable";

        Loaded += async (_, _) =>
        {
            Motion.FadeSlideIn(ProjectCard, 0);
            Motion.FadeSlideIn(Tiles, 80);
            if (_repo == null) { Show(false, "Projet introuvable. Indique son dossier dans les Paramètres."); SetTiles(false); return; }
            await RefreshStatusAsync();
        };
    }

    private void Back_Click(object sender, RoutedEventArgs e)
    {
        if (_busy) { _owner.ShowToast("Une action est en cours : attends la fin."); return; }
        _owner.ShowHome();
    }

    // ===== État du projet =====

    private async Task RefreshStatusAsync()
    {
        if (_repo == null) return;
        var st = await DevOps.GetStatusAsync(_repo);
        if (st == null)
        {
            BranchText.Text = "?";
            DirtyDot.Fill = Brush("#EF4444");
            DirtyText.Text = "Git indisponible";
            return;
        }
        BranchText.Text = st.Branch;
        if (st.Changes == 0) { DirtyDot.Fill = Brush("#4ADE80"); DirtyText.Text = "Aucune modification en cours"; }
        else { DirtyDot.Fill = Brush("#FBBF24"); DirtyText.Text = $"{st.Changes} fichier(s) modifié(s), pas encore enregistrés"; }
    }

    // ===== Utilitaires d'affichage =====

    private static SolidColorBrush Brush(string hex) => new((Color)ColorConverter.ConvertFromString(hex));

    private void SetTiles(bool enabled)
    {
        foreach (var b in new[] { BtnCode, BtnTest, BtnNew, BtnUpdate, BtnRefresh, BtnPr }) b.IsEnabled = enabled;
    }

    private void Show(bool ok, string message)
    {
        ResultCard.Visibility = Visibility.Visible;
        ResultIcon.Text = ok ? "" : "";
        ResultIcon.Foreground = Brush(ok ? "#4ADE80" : "#EF4444");
        ResultText.Text = message;
        if (!ok && LogBox.Text.Length > 0) LogBox.Visibility = Visibility.Visible; // erreur : le journal s'ouvre tout seul
        Motion.FadeSlideIn(ResultCard, 0, 8, 220);
    }

    private void Log(string line) => Dispatcher.BeginInvoke(() =>
    {
        LogBox.AppendText(line + "\n");
        LogBox.ScrollToEnd();
    });

    private void LogToggle_Click(object sender, RoutedEventArgs e) =>
        LogBox.Visibility = LogBox.Visibility == Visibility.Visible ? Visibility.Collapsed : Visibility.Visible;

    /// <summary>Exécute une action : tuiles bloquées pendant ce temps, journal remis à zéro, résultat affiché.</summary>
    private async Task RunAsync(string busyText, Func<Task<OpResult>> action)
    {
        if (_busy || _repo == null) return;
        _busy = true;
        SetTiles(false);
        LogBox.Clear();
        LogBox.Visibility = Visibility.Collapsed;
        ResultCard.Visibility = Visibility.Visible;
        ResultIcon.Text = "";
        ResultIcon.Foreground = Brush("#33D6C8");
        ResultText.Text = busyText;
        try
        {
            var result = await action();
            Show(result.Ok, result.Message);
        }
        catch (Exception ex) { Show(false, "Erreur inattendue : " + ex.Message); }
        finally
        {
            _busy = false;
            SetTiles(true);
            await RefreshStatusAsync();
        }
    }

    // ===== Actions =====

    private void Code_Click(object sender, RoutedEventArgs e)
    {
        if (_repo == null) return;
        var r = DevOps.OpenVsCode(_repo);
        Show(r.Ok, r.Message);
    }

    private void Test_Click(object sender, RoutedEventArgs e)
    {
        var testName = _settings.InstanceName + " - TEST";
        var error = GameService.LaunchInstance(testName, null);
        Show(error == null, error ?? $"L'instance « {testName} » se lance (Prism s'en occupe).");
    }

    private async void Update_Click(object sender, RoutedEventArgs e) =>
        await RunAsync("Mise à jour depuis main…", () => DevOps.UpdateFromMainAsync(_repo!, Log));

    private async void Refresh_Click(object sender, RoutedEventArgs e) =>
        await RunAsync("packwiz refresh en cours…", () => DevOps.PackwizRefreshAsync(_repo!, Log));

    private async void Pr_Click(object sender, RoutedEventArgs e)
    {
        if (_repo == null) return;
        var r = await DevOps.PullRequestUrlAsync(_repo);
        if (!r.Ok) { Show(false, r.Message); return; }
        try { DevOps.OpenInBrowser(r.Message); Show(true, "La page de Pull Request s'ouvre dans ton navigateur."); }
        catch (Exception ex) { Show(false, "Impossible d'ouvrir le navigateur : " + ex.Message); }
    }

    // ===== Nouveau mod =====

    private async void New_Click(object sender, RoutedEventArgs e)
    {
        if (_repo == null || _busy) return;
        PseudoBox.Text = _settings.DevPseudo.Length > 0 ? _settings.DevPseudo : await DevOps.GuessPseudoAsync(_repo);
        ModNameBox.Text = "";
        NewModLayer.Visibility = Visibility.Visible;
        UpdatePreview();
        (PseudoBox.Text.Length == 0 ? PseudoBox : ModNameBox).Focus();
    }

    private void NewMod_Changed(object sender, TextChangedEventArgs e) => UpdatePreview();

    private void UpdatePreview()
    {
        if (!IsLoaded && PreviewBranch == null) return;
        var pseudo = DevOps.PseudoSlug(PseudoBox.Text);
        var slug = DevOps.Slug(ModNameBox.Text);
        bool valid = pseudo.Length > 0 && slug.Length > 0;
        PreviewBranch.Text = "Branche : " + (valid ? DevOps.BranchName(PseudoBox.Text, ModNameBox.Text) : "…");
        PreviewId.Text = "Identifiant du mod : " + (valid ? DevOps.ModId(PseudoBox.Text, ModNameBox.Text) : "…");
        NewModCreate.IsEnabled = valid;
    }

    private void NewMod_KeyDown(object sender, KeyEventArgs e)
    {
        if (e.Key == Key.Enter && NewModCreate.IsEnabled) NewModCreate_Click(sender, e);
        if (e.Key == Key.Escape) NewModLayer.Visibility = Visibility.Collapsed;
    }

    private void NewModCancel_Click(object sender, RoutedEventArgs e) => NewModLayer.Visibility = Visibility.Collapsed;

    private async void NewModCreate_Click(object sender, RoutedEventArgs e)
    {
        var pseudo = PseudoBox.Text;
        var name = ModNameBox.Text;
        NewModLayer.Visibility = Visibility.Collapsed;

        _settings.DevPseudo = DevOps.PseudoSlug(pseudo);
        _settings.Save();
        await RunAsync("Création de la branche…", () => DevOps.NewModAsync(_repo!, pseudo, name, Log));
    }
}
