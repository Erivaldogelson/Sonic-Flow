using Microsoft.UI.Xaml;
using Microsoft.UI.Xaml.Controls;
using Microsoft.UI.Xaml.Media;
using Microsoft.UI.Xaml.Media.Animation;
using Windows.UI;
using System.Runtime.InteropServices;

namespace SonicFlow_Windows;

public sealed partial class ScanningView : UserControl
{
    private const uint SpiGetClientAreaAnimation = 0x1042;

    public static readonly DependencyProperty IsFoundProperty = DependencyProperty.Register(
        nameof(IsFound), typeof(bool), typeof(ScanningView), new PropertyMetadata(false, OnVisualPropertyChanged));

    public static readonly DependencyProperty DeviceNameProperty = DependencyProperty.Register(
        nameof(DeviceName), typeof(string), typeof(ScanningView), new PropertyMetadata("QCY H3", OnVisualPropertyChanged));

    private bool _animationsAllowed;
    private bool _isLoaded;

    public bool IsFound
    {
        get => (bool)GetValue(IsFoundProperty);
        set => SetValue(IsFoundProperty, value);
    }

    public string DeviceName
    {
        get => (string)GetValue(DeviceNameProperty);
        set => SetValue(DeviceNameProperty, value);
    }

    public ScanningView()
    {
        InitializeComponent();
        _animationsAllowed = ReadClientAreaAnimationSetting();
        UpdateVisualState(animate: false);
    }

    private static void OnVisualPropertyChanged(DependencyObject sender, DependencyPropertyChangedEventArgs args)
    {
        if (sender is ScanningView view)
            view.UpdateVisualState(animate: view._isLoaded && view._animationsAllowed);
    }

    private void ScanningView_Loaded(object sender, RoutedEventArgs e)
    {
        _isLoaded = true;
        UpdateVisualState(animate: false);
    }

    private void ScanningView_Unloaded(object sender, RoutedEventArgs e)
    {
        _isLoaded = false;
        StopStoryboards();
    }

    private void UpdateVisualState(bool animate)
    {
        if (StateText is null) return;
        StateText.Text = IsFound
            ? $"{DeviceName} {AppLanguage.Text("encontrado")}"
            : AppLanguage.Text("Procurando fones…");

        if (IsFound)
        {
            StopStoryboards();
            CenterPulse.ScaleX = CenterPulse.ScaleY = 1;
            CenterCircle.BorderBrush = new SolidColorBrush(Color.FromArgb(255, 80, 230, 170));
            if (animate)
            {
                AnimateOpacity(HeadphonesIcon, 0);
                AnimateOpacity(FoundIcon, 1);
                AnimateOpacity(FoundHalo, 1);
            }
            else
            {
                HeadphonesIcon.Opacity = 0;
                FoundIcon.Opacity = 1;
                FoundHalo.Opacity = 1;
            }
            Wave1.Opacity = Wave2.Opacity = Wave3.Opacity = 0;
            return;
        }

        CenterCircle.BorderBrush = new SolidColorBrush(Color.FromArgb(77, 255, 255, 255));
        if (animate)
        {
            AnimateOpacity(HeadphonesIcon, 1);
            AnimateOpacity(FoundIcon, 0);
            AnimateOpacity(FoundHalo, 0);
        }
        else
        {
            HeadphonesIcon.Opacity = 1;
            FoundIcon.Opacity = 0;
            FoundHalo.Opacity = 0;
        }

        if (_isLoaded && _animationsAllowed)
            StartStoryboards();
        else
        {
            StopStoryboards();
            Wave1.Opacity = Wave2.Opacity = Wave3.Opacity = 0;
            Orbit7Transform.Angle = Orbit10Transform.Angle = Orbit13Transform.Angle = 0;
        }
    }

    private void StartStoryboards()
    {
        if (IsFound) return;
        OrbitMotion.Begin();
        WaveMotion.Begin();
        ColorCycle.Begin();
    }

    private void StopStoryboards()
    {
        OrbitMotion.Stop();
        WaveMotion.Stop();
        ColorCycle.Stop();
    }

    private static void AnimateOpacity(UIElement element, double target)
    {
        var animation = new DoubleAnimation
        {
            To = target,
            Duration = TimeSpan.FromMilliseconds(300),
            EnableDependentAnimation = true
        };
        Storyboard.SetTarget(animation, element);
        Storyboard.SetTargetProperty(animation, "Opacity");
        var transition = new Storyboard();
        transition.Children.Add(animation);
        transition.Begin();
    }

    private static bool ReadClientAreaAnimationSetting()
    {
        try { return !SystemParametersInfo(SpiGetClientAreaAnimation, 0, out var enabled, 0) || enabled; }
        catch { return true; }
    }

    [DllImport("user32.dll", SetLastError = true)]
    [return: MarshalAs(UnmanagedType.Bool)]
    private static extern bool SystemParametersInfo(uint action, uint parameter, [MarshalAs(UnmanagedType.Bool)] out bool value, uint flags);
}
