using Microsoft.UI.Xaml;
using Microsoft.UI.Xaml.Controls;
using Microsoft.UI.Xaml.Media;
using Windows.UI;
using Windows.UI.ViewManagement;

namespace SonicFlow_Windows;

public sealed partial class NoiseModeIcon : UserControl
{
    public static readonly DependencyProperty ModeProperty = DependencyProperty.Register(
        nameof(Mode), typeof(string), typeof(NoiseModeIcon), new PropertyMetadata("Off", OnVisualPropertyChanged));

    public static readonly DependencyProperty IsSelectedProperty = DependencyProperty.Register(
        nameof(IsSelected), typeof(bool), typeof(NoiseModeIcon), new PropertyMetadata(false, OnVisualPropertyChanged));

    private readonly UISettings _uiSettings = new();

    public string Mode
    {
        get => (string)GetValue(ModeProperty);
        set => SetValue(ModeProperty, value);
    }

    public bool IsSelected
    {
        get => (bool)GetValue(IsSelectedProperty);
        set => SetValue(IsSelectedProperty, value);
    }

    public NoiseModeIcon()
    {
        InitializeComponent();
        Loaded += OnLoaded;
        Unloaded += OnUnloaded;
        ActualThemeChanged += (_, _) => ApplyColors();
        ApplyColors();
    }

    private static void OnVisualPropertyChanged(DependencyObject sender, DependencyPropertyChangedEventArgs args)
    {
        if (sender is NoiseModeIcon icon)
            icon.ApplyColors();
    }

    private void OnLoaded(object sender, RoutedEventArgs e)
    {
        _uiSettings.ColorValuesChanged -= OnColorValuesChanged;
        _uiSettings.ColorValuesChanged += OnColorValuesChanged;
        ApplyColors();
    }

    private void OnUnloaded(object sender, RoutedEventArgs e) => _uiSettings.ColorValuesChanged -= OnColorValuesChanged;

    private void OnColorValuesChanged(UISettings sender, object args) =>
        DispatcherQueue.TryEnqueue(ApplyColors);

    private void ApplyColors()
    {
        var selected = IsSelected;
        var accent = _uiSettings.GetColorValue(UIColorType.Accent);
        ModeCircle.Fill = selected
            ? new SolidColorBrush(accent)
            : ResourceBrush("ControlFillColorSecondaryBrush", new SolidColorBrush(Color.FromArgb(255, 70, 70, 74)));
        var glyph = selected
            ? new SolidColorBrush(ReadableForeground(accent))
            : ResourceBrush("TextFillColorTertiaryBrush", new SolidColorBrush(Color.FromArgb(255, 143, 145, 151)));
        OffArc.Stroke = glyph;
        AncRing.Stroke = glyph;
        ListenerHead.Fill = glyph;
        ListenerShoulders.Fill = glyph;
        foreach (var dot in new[] { AmbientDot1, AmbientDot2, AmbientDot3, AmbientDot4, AmbientDot5, AmbientDot6, AmbientDot7, AmbientDot8, AmbientDot9 })
            dot.Fill = glyph;

        var isOff = Mode.Equals("Off", StringComparison.OrdinalIgnoreCase);
        var isAmbient = Mode.Equals("Ambient", StringComparison.OrdinalIgnoreCase);
        OffArc.Visibility = isOff ? Visibility.Visible : Visibility.Collapsed;
        AncRing.Visibility = !isOff && !isAmbient ? Visibility.Visible : Visibility.Collapsed;
        var ambientVisibility = isAmbient ? Visibility.Visible : Visibility.Collapsed;
        AmbientDot1.Visibility = AmbientDot2.Visibility = AmbientDot3.Visibility = AmbientDot4.Visibility = AmbientDot5.Visibility =
            AmbientDot6.Visibility = AmbientDot7.Visibility = AmbientDot8.Visibility = AmbientDot9.Visibility = ambientVisibility;
    }

    private static Brush ResourceBrush(string key, Brush fallback) =>
        Application.Current.Resources.TryGetValue(key, out var resource) && resource is Brush brush ? brush : fallback;

    private static Color ReadableForeground(Color background)
    {
        static double Linear(byte component)
        {
            var value = component / 255d;
            return value <= 0.04045 ? value / 12.92 : Math.Pow((value + 0.055) / 1.055, 2.4);
        }

        var luminance = 0.2126 * Linear(background.R) + 0.7152 * Linear(background.G) + 0.0722 * Linear(background.B);
        return luminance > 0.42
            ? Color.FromArgb(255, 20, 20, 20)
            : Color.FromArgb(255, 255, 255, 255);
    }
}
