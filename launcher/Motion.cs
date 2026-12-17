using System.Windows;
using System.Windows.Media;
using System.Windows.Media.Animation;

namespace CopModLauncher;

/// <summary>Petites animations réutilisables (apparition en fondu + glissement).</summary>
public static class Motion
{
    private static readonly IEasingFunction Ease = new CubicEase { EasingMode = EasingMode.EaseOut };

    /// <summary>Fait apparaître un élément : fondu + montée de quelques pixels, après un délai.</summary>
    public static void FadeSlideIn(FrameworkElement el, int delayMs = 0, double fromY = 18, int durationMs = 420)
    {
        var shift = new TranslateTransform(0, fromY);
        el.RenderTransform = shift;
        el.Opacity = 0;

        var begin = TimeSpan.FromMilliseconds(delayMs);
        var dur = TimeSpan.FromMilliseconds(durationMs);

        el.BeginAnimation(UIElement.OpacityProperty,
            new DoubleAnimation(0, 1, dur) { BeginTime = begin, EasingFunction = Ease });
        shift.BeginAnimation(TranslateTransform.YProperty,
            new DoubleAnimation(fromY, 0, dur) { BeginTime = begin, EasingFunction = Ease });
    }

    public static void FadeOut(UIElement el, int durationMs, Action onDone)
    {
        var anim = new DoubleAnimation(el.Opacity, 0, TimeSpan.FromMilliseconds(durationMs));
        anim.Completed += (_, _) => onDone();
        el.BeginAnimation(UIElement.OpacityProperty, anim);
    }
}
