using Windows.ApplicationModel;
using Windows.ApplicationModel.Activation;
using Windows.Foundation;
using Windows.Foundation.Collections;
using Microsoft.UI.Xaml;
using Microsoft.UI.Xaml.Controls;
using Microsoft.UI.Xaml.Controls.Primitives;
using Microsoft.UI.Xaml.Data;
using Microsoft.UI.Xaml.Input;
using Microsoft.UI.Xaml.Media;
using Microsoft.UI.Xaml.Navigation;
using Microsoft.UI.Xaml.Shapes;
using Microsoft.UI.Windowing;
using Microsoft.UI.Dispatching;
using Windows.Graphics;
using Windows.Storage;
using Windows.Data.Xml.Dom;
using Windows.UI.Notifications;
using System.Security;
using System.IO;

// To learn more about WinUI, the WinUI project structure,
// and more about our project templates, see: http://aka.ms/winui-project-info.

namespace SonicFlow_Windows;

/// <summary>
/// Provides application-specific behavior to supplement the default Application class.
/// </summary>
public partial class App : Application
{
    public static App? CurrentInstance { get; private set; }
    private Window? _window;
    private SystemTrayIcon? _trayIcon;
    private TrayFlyoutWindow? _trayFlyout;
    private QcyBleController? _trayController;
    private DispatcherQueue? _dispatcherQueue;
    private bool _lastHeadphoneConnected;
    private DateTimeOffset _connectionToastExpiresAt;
    private int? _lastToastBattery;
    private uint _connectionToastSequence;
    private const string ConnectionToastTag = "qcy-h3-connected";
    private const string ConnectionToastGroup = "sonicflow-headphones";

    public bool IsExpandedWindow { get; private set; }

    /// <summary>
    /// Initializes the singleton application object.  This is the first line of authored code
    /// executed, and as such is the logical equivalent of main() or WinMain().
    /// </summary>
    public App()
    {
        InitializeComponent();
        CurrentInstance = this;
        IsExpandedWindow = ApplicationData.Current.LocalSettings.Values["ExpandedWindow"] is bool expanded && expanded;
    }

    public void ActivateFromRedirect()
    {
        _dispatcherQueue?.TryEnqueue(OnTrayOpenRequested);
    }

    public void ApplyWindowMode(bool expanded, double rasterizationScale)
    {
        IsExpandedWindow = expanded;
        ApplicationData.Current.LocalSettings.Values["ExpandedWindow"] = expanded;
        if (_window is null)
            return;

        var logicalWidth = expanded ? 1260 : 600;
        var logicalHeight = expanded ? 900 : 860;
        var workArea = DisplayArea.GetFromWindowId(_window.AppWindow.Id, DisplayAreaFallback.Primary)?.WorkArea;
        var scale = Math.Max(1d, rasterizationScale);
        if (workArea is not null)
        {
            var fitScale = Math.Min(
                (double)Math.Max(1, workArea.Value.Width - 48) / logicalWidth,
                (double)Math.Max(1, workArea.Value.Height - 64) / logicalHeight);
            scale = Math.Min(scale, fitScale);
        }
        var size = new SizeInt32((int)Math.Round(logicalWidth * scale), (int)Math.Round(logicalHeight * scale));
        if (_window.AppWindow.Presenter is OverlappedPresenter presenter)
        {
            if (presenter.State == OverlappedPresenterState.Maximized)
                presenter.Restore();
            presenter.IsResizable = true;
            presenter.IsMaximizable = expanded;
            presenter.PreferredMinimumWidth = (int)Math.Round((expanded ? 820 : 500) * scale);
            presenter.PreferredMinimumHeight = (int)Math.Round(680 * scale);
        }

        _window.AppWindow.Resize(size);
        if (workArea is not null)
        {
            _window.AppWindow.Move(new PointInt32(
                workArea.Value.X + Math.Max(0, (workArea.Value.Width - size.Width) / 2),
                workArea.Value.Y + Math.Max(0, (workArea.Value.Height - size.Height) / 2)));
        }
    }

    public void AttachController(QcyBleController controller, bool isDarkTheme, DispatcherQueue dispatcherQueue)
    {
        _trayController = controller;
        _dispatcherQueue = dispatcherQueue;
        var iconPath = System.IO.Path.Combine(Package.Current.InstalledLocation.Path, "Assets", "AppIcon.ico");
        var hwnd = _window is null ? IntPtr.Zero : WinRT.Interop.WindowNative.GetWindowHandle(_window);
        _trayIcon ??= new SystemTrayIcon(hwnd, iconPath, dispatcherQueue);
        _trayFlyout ??= new TrayFlyoutWindow(iconPath);
        _trayFlyout.NoiseModeRequested -= OnTrayNoiseModeRequested;
        _trayFlyout.NoiseModeRequested += OnTrayNoiseModeRequested;
        _trayFlyout.GameModeRequested -= OnTrayGameModeRequested;
        _trayFlyout.GameModeRequested += OnTrayGameModeRequested;
        _trayFlyout.OpenRequested -= OnTrayOpenRequested;
        _trayFlyout.OpenRequested += OnTrayOpenRequested;
        _trayFlyout.DisconnectRequested -= OnTrayDisconnectRequested;
        _trayFlyout.DisconnectRequested += OnTrayDisconnectRequested;
        _trayIcon.OpenRequested -= OnTrayOpenRequested;
        _trayIcon.OpenRequested += OnTrayOpenRequested;
        _trayIcon.PanelRequested -= ShowTrayFlyout;
        _trayIcon.PanelRequested += ShowTrayFlyout;
        controller.StateChanged -= OnTrayControllerStateChanged;
        controller.StateChanged += OnTrayControllerStateChanged;
        _lastHeadphoneConnected = controller.State.IsAudioConnected || controller.State.IsConnected;
        _trayIcon.UpdateState(controller.State);
        _trayFlyout.UpdateState(controller.State);
    }

    public void DetachController(QcyBleController controller)
    {
        controller.StateChanged -= OnTrayControllerStateChanged;
        if (ReferenceEquals(_trayController, controller))
            _trayController = null;
    }

    public void UpdateTrayTheme(bool isDarkTheme) { }

    private void OnTrayControllerStateChanged(HeadphoneState state) =>
        _dispatcherQueue?.TryEnqueue(() =>
        {
            var headphoneConnected = state.IsAudioConnected || state.IsConnected;
            if (headphoneConnected && !_lastHeadphoneConnected)
                ShowConnectionToast(state);
            else if (headphoneConnected && state.Battery is int battery && battery != _lastToastBattery)
                UpdateConnectionToastBattery(battery);
            _lastHeadphoneConnected = headphoneConnected;
            _trayIcon?.UpdateState(state);
            _trayFlyout?.UpdateState(state);
        });

    private void ShowConnectionToast(HeadphoneState state)
    {
        try
        {
            var name = SecurityElement.Escape(state.DeviceName) ?? "QCY H3";
            const string connectionText = "Conectado ao Windows";
            var batteryText = state.Battery is int battery ? $"Bateria - {Math.Clamp(battery, 0, 100)}%" : "Bateria - —%";
            var xml = new XmlDocument();
            xml.LoadXml($"""
                <toast duration="short">
                  <visual>
                    <binding template="ToastGeneric">
                      <image placement="appLogoOverride" src="ms-appx:///Assets/QcyH3White.png" hint-crop="none" />
                      <text>{name}</text>
                      <text>{connectionText}</text>
                      <text id="battery">{batteryText}</text>
                    </binding>
                  </visual>
                </toast>
                """);
            var notification = new ToastNotification(xml)
            {
                ExpirationTime = DateTimeOffset.Now.AddSeconds(30),
                Tag = ConnectionToastTag,
                Group = ConnectionToastGroup,
                Data = new NotificationData { SequenceNumber = ++_connectionToastSequence }
            };
            notification.Data.Values["battery"] = batteryText;
            ToastNotificationManager.CreateToastNotifier().Show(notification);
            _connectionToastExpiresAt = DateTimeOffset.Now.AddSeconds(30);
            _lastToastBattery = state.Battery;
        }
        catch { }
    }

    private void UpdateConnectionToastBattery(int battery)
    {
        if (DateTimeOffset.Now > _connectionToastExpiresAt)
            return;

        try
        {
            var data = new NotificationData { SequenceNumber = ++_connectionToastSequence };
            data.Values["battery"] = $"Bateria - {Math.Clamp(battery, 0, 100)}%";
            ToastNotificationManager.CreateToastNotifier().Update(data, ConnectionToastTag, ConnectionToastGroup);
            _lastToastBattery = battery;
        }
        catch { }
    }

    private void ShowTrayFlyout()
    {
        if (_trayController?.State.IsConnected == true)
            _trayFlyout?.ShowNearPointer();
    }

    private void OnTrayDisconnectRequested() => _trayController?.DisconnectByUser();

    private async void OnTrayNoiseModeRequested(int mode)
    {
        var controller = _trayController;
        if (controller is null || !controller.State.IsConnected)
            return;
        var state = controller.State;
        await controller.SetNoiseModeAsync(mode, mode == 3 ? 1 : state.AncScene, mode == 3 ? 4 : state.AncStrength);
    }

    private async void OnTrayGameModeRequested(bool enabled)
    {
        var controller = _trayController;
        if (controller is not null && controller.State.IsConnected)
            await controller.SetGameModeAsync(enabled);
    }

    private void OnTrayOpenRequested()
    {
        if (_window is MainWindow mainWindow)
            mainWindow.ShowFromTray();
    }

    public void OnMainWindowClosed()
    {
        _trayIcon?.Dispose();
        _trayIcon = null;
        _trayFlyout?.CloseForAppExit();
        _trayFlyout = null;
        _trayController = null;
    }

    /// <summary>
    /// Invoked when the application is launched.
    /// </summary>
    /// <param name="args">Details about the launch request and process.</param>
    protected override void OnLaunched(Microsoft.UI.Xaml.LaunchActivatedEventArgs args)
    {
        _dispatcherQueue ??= DispatcherQueue.GetForCurrentThread();
        if (_window is MainWindow existingWindow)
        {
            existingWindow.ShowFromTray();
            return;
        }
        _window = new MainWindow();
        _window.Activate();
    }
}
