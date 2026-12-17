using System.Windows;
using System.Windows.Controls;
using System.Windows.Media;
using CopModLauncher.Services;

namespace CopModLauncher.Views;

public partial class RepairView : UserControl
{
    private readonly MainWindow _owner;
    private bool _running;

    public RepairView(MainWindow owner)
    {
        _owner = owner;
        InitializeComponent();
        Loaded += (_, _) => Motion.FadeSlideIn(TopCard, 0);
    }

    private void Back_Click(object sender, RoutedEventArgs e)
    {
        if (_running) { _owner.ShowToast("Réparation en cours : attends la fin."); return; }
        _owner.ShowHome();
    }

    private async void Run_Click(object sender, RoutedEventArgs e)
    {
        if (_running) return;
        _running = true;
        RunButton.IsEnabled = false;
        RunLabel.Text = "Réparation en cours…";
        ReportList.Children.Clear();
        ReportCard.Visibility = Visibility.Visible;
        Motion.FadeSlideIn(ReportCard, 0, 12, 300);

        var settings = LauncherSettings.Load();
        var lines = new List<RepairLine>();
        try
        {
            // Le travail se fait hors de l'interface ; les lignes du rapport arrivent une à une
            await Task.Run(() => RepairService.RunAsync(settings, line =>
                Dispatcher.Invoke(() => AddLine(line))));
        }
        catch (Exception ex)
        {
            AddLine(new RepairLine(LineKind.Error, "Erreur inattendue : " + ex.Message));
        }
        finally
        {
            _running = false;
            RunButton.IsEnabled = true;
            RunLabel.Text = "Relancer la réparation";
        }
    }

    private void AddLine(RepairLine line)
    {
        var (glyph, color) = line.Kind switch
        {
            LineKind.Ok => ("", Color.FromRgb(0x4A, 0xDE, 0x80)),     // ✓ vert
            LineKind.Fixed => ("", Color.FromRgb(0x33, 0xD6, 0xC8)),  // clé turquoise : corrigé
            LineKind.Warn => ("", Color.FromRgb(0xFB, 0xBF, 0x24)),   // ⚠ jaune
            LineKind.Error => ("", Color.FromRgb(0xEF, 0x44, 0x44)),  // ✗ rouge
            _ => ("", Color.FromRgb(0xA5, 0xAD, 0xC2)),               // i gris
        };

        var row = new Grid { Margin = new Thickness(0, 4, 0, 4) };
        row.ColumnDefinitions.Add(new ColumnDefinition { Width = new GridLength(34) });
        row.ColumnDefinitions.Add(new ColumnDefinition { Width = new GridLength(1, GridUnitType.Star) });
        row.Children.Add(new TextBlock
        {
            Text = glyph,
            FontFamily = (FontFamily)FindResource("IconFont"),
            Foreground = new SolidColorBrush(color),
            FontSize = 17,
            VerticalAlignment = VerticalAlignment.Top,
            Margin = new Thickness(0, 3, 0, 0),
        });
        var text = new TextBlock { Text = line.Text, Style = (Style)FindResource("Base"), TextWrapping = TextWrapping.Wrap };
        Grid.SetColumn(text, 1);
        row.Children.Add(text);

        ReportList.Children.Add(row);
        Motion.FadeSlideIn(row, 0, 8, 250);
    }
}
