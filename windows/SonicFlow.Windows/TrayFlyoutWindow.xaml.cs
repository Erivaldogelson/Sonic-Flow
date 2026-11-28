using Microsoft.UI.Windowing;
using Microsoft.UI.Xaml;
using Microsoft.UI.Xaml.Media;
using Microsoft.UI.Dispatching;
using Windows.UI;
using Windows.Graphics;

namespace SonicFlow_Windows;

public sealed partial class TrayFlyoutWindow : Window
{
    private const uint MonitorDefaultToNearest = 2;
    private HeadphoneState _state = new();
    private bool _updatingControls;
    private bool _closingForAppExit;
    private bool _isShown;
    private readonly IntPtr _windowHandle;
    private readonly DispatcherQueueTimer _dismissTimer;

    public event Action? OpenRequested;
    public event Action? DisconnectRequested;
    public event Action<int>? NoiseModeRequested;
    public event Action<bool>? GameModeRequested;

    public TrayFlyoutWindow(string iconPath)
    {
        InitializeComponent();
        AppWindow.SetIcon(iconPath);
        _windowHandle = WinRT.Interop.WindowNative.GetWindowHandle(this);
        _dismissTimer = DispatcherQueue.GetForCurrentThread().CreateTimer();
        _dismissTimer.Interval = TimeSpan.FromMilliseconds(35);
        _dismissTimer.Tick += (_, _) =>
        {
            if (!_isShown) return;
            var clickStarted = (GetAsyncKeyState(VkLeftButton) & 0x8000) != 0 ||
                               (GetAsyncKeyState(VkRightButton) & 0x8000) != 0;
            if (!clickStarted || !GetCursorPos(out var cursor)) return;
            var rect = new NativeRect();
            if (GetWindowRect(_windowHandle, ref rect) &&
                (cursor.X < rect.Left || cursor.X >= rect.Right || cursor.Y < rect.Top || cursor.Y >= rect.Bottom))
                HideFlyout();
        };
        var presenter = OverlappedPresenter.CreateForContextMenu();
        presenter.IsAlwaysOnTop = true;
        presenter.IsResizable = false;
        presenter.IsMinimizable = false;
        presenter.IsMaximizable = false;
        presenter.SetBorderAndTitleBar(false, false);
        AppWindow.SetPresenter(presenter);
        AppWindow.Closing += OnClosing;
    }

    public void UpdateState(HeadphoneState state)
    {
        _state = state;
        DeviceNameText.Text = state.DeviceName;
        ConnectionStatusText.Text = state.IsConnected ? "Conectado" : "Desconectado";
        BatteryText.Text = state.Battery is int battery ? $"{battery}%{(state.IsCharging ? " · carregando" : "")}" : "—";
        ConnectionDot.Fill = new SolidColorBrush(state.IsConnected
            ? Color.FromArgb(255, 48, 209, 88)
            : state.IsSearching ? Color.FromArgb(255, 255, 159, 10) : Color.FromArgb(255, 138, 138, 138));
        BatteryFill.Width = state.Battery is int batteryValue
            ? Math.Round(19 * Math.Clamp(batteryValue, 0, 100) / 100d)
            : 0;

        _updatingControls = true;
        try
        {
            AncCheck.Visibility = state.NoiseMode == 1 ? Visibility.Visible : Visibility.Collapsed;
            TransparencyCheck.Visibility = state.NoiseMode == 3 ? Visibility.Visible : Visibility.Collapsed;
            OffCheck.Visibility = state.NoiseMode == 2 ? Visibility.Visible : Visibility.Collapsed;
            UpdateModeButton(AncButton, state.NoiseMode == 1);
            UpdateModeButton(TransparencyButton, state.NoiseMode == 3);
            UpdateModeButton(OffButton, state.NoiseMode == 2);
            GameModeToggle.IsOn = state.GameMode == true;
            var connected = state.IsConnected;
            AncButton.IsEnabled = TransparencyButton.IsEnabled = OffButton.IsEnabled = GameModeToggle.IsEnabled = connected;
            if (!connected && _isShown)
            {
                AppWindow.Hide();
                _isShown = false;
            }
        }
        finally
        {
            _updatingControls = false;
        }
    }

    public void ShowNearPointer()
    {
        if (!_state.IsConnected)
            return;

        var scale = Content.XamlRoot?.RasterizationScale ?? 1d;
        GetCursorPos(out var cursor);
        var monitor = MonitorFromPoint(cursor, MonitorDefaultToNearest);
        var monitorInfo = new MonitorInfo { Size = (uint)System.Runtime.InteropServices.Marshal.SizeOf<MonitorInfo>() };
        if (monitor != IntPtr.Zero && GetMonitorInfo(monitor, ref monitorInfo))
        {
            var area = monitorInfo.WorkArea;
            var availableWidth = Math.Max(1, area.Right - area.Left - (int)Math.Round(24 * scale));
            var availableHeight = Math.Max(1, area.Bottom - area.Top - (int)Math.Round(24 * scale));
            var width = Math.Min((int)Math.Round(374 * scale), availableWidth);
            var height = Math.Min((int)Math.Round(540 * scale), availableHeight);
            AppWindow.Resize(new SizeInt32(width, height));
            // Anchor the quick panel to the bottom-right of the monitor's work area;
            // the work area ends above the taskbar regardless of its screen edge.
            var x = Math.Max(area.Left, area.Right - width - (int)Math.Round(12 * scale));
            var y = Math.Max(area.Top, area.Bottom - height - (int)Math.Round(12 * scale));
            AppWindow.Move(new PointInt32(x, y));
        }
        AppWindow.Show();
        _isShown = true;
        Activate();
        _dismissTimer.Start();
    }

    private void HideFlyout()
    {
        _dismissTimer.Stop();
        AppWindow.Hide();
        _isShown = false;
    }

    private static void UpdateModeButton(Microsoft.UI.Xaml.Controls.Button button, bool selected)
    {
        var accent = Application.Current.Resources.TryGetValue("SystemAccentColor", out var resource) && resource is Color color
            ? color
            : Color.FromArgb(255, 0, 120, 212);
        var baseFill = Application.Current.Resources.TryGetValue("ControlFillColorSecondaryBrush", out var fill)
            ? fill as Brush
            : null;
        button.Background = selected
            ? new SolidColorBrush(Color.FromArgb(36, accent.R, accent.G, accent.B))
            : baseFill;
        button.BorderBrush = selected
            ? new SolidColorBrush(Color.FromArgb(180, accent.R, accent.G, accent.B))
            : Application.Current.Resources.TryGetValue("CardStrokeColorDefaultBrush", out var stroke) ? stroke as Brush : null;
    }

    private void OnClosing(AppWindow sender, AppWindowClosingEventArgs args)
    {
        if (_closingForAppExit)
            return;
        args.Cancel = true;
        HideFlyout();
    }

    public void CloseForAppExit()
    {
        _closingForAppExit = true;
        Close();
    }

    private void Open_Click(object sender, RoutedEventArgs e) => OpenRequested?.Invoke();
    private void Anc_Click(object sender, RoutedEventArgs e) => NoiseModeRequested?.Invoke(1);
    private void Transparency_Click(object sender, RoutedEventArgs e) => NoiseModeRequested?.Invoke(3);
    private void Off_Click(object sender, RoutedEventArgs e) => NoiseModeRequested?.Invoke(2);
    private void Disconnect_Click(object sender, RoutedEventArgs e) => DisconnectRequested?.Invoke();

    private void Disconnect_PointerEntered(object sender, Microsoft.UI.Xaml.Input.PointerRoutedEventArgs e)
    {
        if (sender is not Microsoft.UI.Xaml.Controls.Button button) return;
        button.Background = new SolidColorBrush(Color.FromArgb(30, 196, 43, 26));
        button.Foreground = new SolidColorBrush(Color.FromArgb(255, 196, 43, 26));
    }

    private void Disconnect_PointerExited(object sender, Microsoft.UI.Xaml.Input.PointerRoutedEventArgs e)
    {
        if (sender is not Microsoft.UI.Xaml.Controls.Button button) return;
        button.Background = Application.Current.Resources["ControlFillColorSecondaryBrush"] as Brush;
        button.ClearValue(Microsoft.UI.Xaml.Controls.Control.ForegroundProperty);
    }

    private void GameMode_Toggled(object sender, RoutedEventArgs e)
    {
        if (!_updatingControls && _state.IsConnected)
            GameModeRequested?.Invoke(GameModeToggle.IsOn);
    }

    [System.Runtime.InteropServices.StructLayout(System.Runtime.InteropServices.LayoutKind.Sequential)]
    private struct NativePoint { public int X; public int Y; }

    [System.Runtime.InteropServices.StructLayout(System.Runtime.InteropServices.LayoutKind.Sequential)]
    private struct NativeRect { public int Left; public int Top; public int Right; public int Bottom; }

    [System.Runtime.InteropServices.StructLayout(System.Runtime.InteropServices.LayoutKind.Sequential, CharSet = System.Runtime.InteropServices.CharSet.Auto)]
    private struct MonitorInfo
    {
        public uint Size;
        public NativeRect Monitor;
        public NativeRect WorkArea;
        public uint Flags;
    }

    [System.Runtime.InteropServices.DllImport("user32.dll", SetLastError = true)]
    [return: System.Runtime.InteropServices.MarshalAs(System.Runtime.InteropServices.UnmanagedType.Bool)]
    private static extern bool GetCursorPos(out NativePoint point);

    [System.Runtime.InteropServices.DllImport("user32.dll")]
    private static extern IntPtr MonitorFromPoint(NativePoint point, uint flags);

    [System.Runtime.InteropServices.DllImport("user32.dll", CharSet = System.Runtime.InteropServices.CharSet.Auto)]
    [return: System.Runtime.InteropServices.MarshalAs(System.Runtime.InteropServices.UnmanagedType.Bool)]
    private static extern bool GetMonitorInfo(IntPtr monitor, ref MonitorInfo info);

    [System.Runtime.InteropServices.DllImport("user32.dll")]
    private static extern short GetAsyncKeyState(int key);

    [System.Runtime.InteropServices.DllImport("user32.dll")]
    [return: System.Runtime.InteropServices.MarshalAs(System.Runtime.InteropServices.UnmanagedType.Bool)]
    private static extern bool GetWindowRect(IntPtr hwnd, ref NativeRect rect);

    private const int VkLeftButton = 0x01;
    private const int VkRightButton = 0x02;
}
