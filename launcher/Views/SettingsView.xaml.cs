using System.Diagnostics;
using System.IO;
using System.Windows;
using System.Windows.Controls;
using System.Windows.Input;
using System.Windows.Threading;
using CopModLauncher.Services;

namespace CopModLauncher.Views;

public partial class SettingsView : UserControl
{
    private readonly MainWindow _owner;
    private readonly LauncherSettings _settings = LauncherSettings.Load();
    private readonly DispatcherTimer _ramDebounce = new() { Interval = TimeSpan.FromMilliseconds(500) };
    private bool _loading = true;
    private bool _instanceExists;

    public SettingsView(MainWindow owner)
    {
        _owner = owner;
        InitializeComponent();

        // RAM : on part de ce que l'instance Prism utilise vraiment
        _instanceExists = GameService.InstanceExists(_settings.InstanceName);
        int max = InstanceConfig.MaxSelectableMb();
        RamSlider.Minimum = 2048;
        RamSlider.Maximum = max;
        int current = InstanceConfig.ReadRamMb(_settings.InstanceName);
        RamSlider.Value = Math.Clamp(current / 512 * 512, 2048, max);
        RamSlider.IsEnabled = _instanceExists;
        if (!_instanceExists)
            RamHint.Text = $"L'instance « {_settings.InstanceName} » est introuvable : utilise « Réparer » pour la recréer.";
        ShowRam();

        VersionText.Text = "Cop-Mod Launcher v" + UpdateService.CurrentVersionText;
        AutoJoin.IsChecked = _settings.AutoJoinServer;
        MinimizeGame.IsChecked = _settings.MinimizeDuringGame;
        PlaySound.IsChecked = _settings.PlaySound;
        ServerBox.Text = _settings.ServerAddress;
        RepoBox.Text = _settings.RepoPath;
        ShowRepoHint();

        _ramDebounce.Tick += (_, _) => { _ramDebounce.Stop(); ApplyRam(); };
        Loaded += (_, _) =>
        {
            Motion.FadeSlideIn(GameCard, 0);
            Motion.FadeSlideIn(ServerCardS, 70);
            Motion.FadeSlideIn(RepoCard, 140);
        };
        Unloaded += (_, _) => { if (_ramDebounce.IsEnabled) { _ramDebounce.Stop(); ApplyRam(); } };
        _loading = false;
    }

    private void Back_Click(object sender, RoutedEventArgs e) => _owner.ShowHome();

    // ===== RAM =====

    private void ShowRam()
    {
        double gb = RamSlider.Value / 1024.0;
        RamValue.Text = gb % 1 == 0 ? $"{gb:0} Go" : $"{gb:0.0} Go".Replace('.', ',');
    }

    private void Ram_ValueChanged(object sender, RoutedPropertyChangedEventArgs<double> e)
    {
        if (!IsLoaded && _loading) return;
        ShowRam();
        _ramDebounce.Stop();
        _ramDebounce.Start(); // on écrit dans Prism quand le curseur s'arrête
    }

    private void ApplyRam()
    {
        if (!_instanceExists) return;
        try
        {
            InstanceConfig.WriteRamMb(_settings.InstanceName, (int)RamSlider.Value);
            _owner.ShowToast(Process.GetProcessesByName("prismlauncher").Length > 0
                ? "RAM enregistrée. Prism est ouvert : ferme-le pour qu'elle soit prise en compte au prochain JOUER."
                : "RAM enregistrée.", 4);
        }
        catch (Exception ex) { _owner.ShowToast("Impossible d'enregistrer la RAM : " + ex.Message, 7); }
    }

    // ===== Interrupteurs =====

    private void Toggle_Click(object sender, RoutedEventArgs e)
    {
        if (_loading) return;
        _settings.AutoJoinServer = AutoJoin.IsChecked == true;
        _settings.MinimizeDuringGame = MinimizeGame.IsChecked == true;
        _settings.PlaySound = PlaySound.IsChecked == true;
        _settings.Save();
    }

    // ===== Serveur =====

    private void Server_LostFocus(object sender, RoutedEventArgs e)
    {
        var value = ServerBox.Text.Trim();
        if (value.Length == 0) { ServerBox.Text = _settings.ServerAddress; return; }
        if (value == _settings.ServerAddress) return;
        _settings.ServerAddress = value;
        _settings.Save();
        _owner.ShowToast("Adresse du serveur enregistrée.", 3);
    }

    // ===== Dossier du projet =====

    private void Repo_LostFocus(object sender, RoutedEventArgs e) => SaveRepo(RepoBox.Text.Trim());

    private void Browse_Click(object sender, RoutedEventArgs e)
    {
        var dialog = new Microsoft.Win32.OpenFolderDialog { Title = "Dossier du projet (celui qui contient pack.toml)" };
        if (Directory.Exists(RepoBox.Text)) dialog.InitialDirectory = RepoBox.Text;
        if (dialog.ShowDialog(Window.GetWindow(this)) == true)
        {
            RepoBox.Text = dialog.FolderName;
            SaveRepo(dialog.FolderName);
        }
    }

    private void SaveRepo(string path)
    {
        if (path == _settings.RepoPath) { ShowRepoHint(); return; }
        _settings.RepoPath = path;
        _settings.Save();
        ShowRepoHint();
    }

    private void ShowRepoHint()
    {
        var found = DevService.FindRepo(_settings);
        RepoHint.Text = found != null
            ? "Projet détecté : " + found
            : "Aucun projet détecté (mode joueur). Laisse vide si tu n'es pas développeur.";
    }

    // Entrée = valider le champ
    private void Field_KeyDown(object sender, KeyEventArgs e)
    {
        if (e.Key == Key.Enter) Keyboard.ClearFocus();
    }
}
