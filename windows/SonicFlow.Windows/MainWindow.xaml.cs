using Microsoft.UI.Xaml;
using Microsoft.UI.Windowing;
using Windows.ApplicationModel;
using System.IO;

// To learn more about WinUI, the WinUI project structure,
// and more about our project templates, see: http://aka.ms/winui-project-info.

namespace SonicFlow_Windows;

/// <summary>
/// The application window. This hosts a Frame that displays pages. Add your
/// UI and logic to MainPage.xaml / MainPage.xaml.cs instead of here so you
/// can use Page features such as navigation events and the Loaded lifecycle.
/// </summary>
public sealed partial class MainWindow : Window
{
    private bool _closingFromTray;
    private IntPtr _taskbarIcon;
    private IntPtr _smallWindowIcon;

    public MainWindow()
    {
        InitializeComponent();

        ExtendsContentIntoTitleBar = true;
        SetTitleBar(AppTitleBar);

        // A relative path is resolved against the process working directory, which can
        // differ when the app is launched from a pinned Start/taskbar shortcut. Resolve
        // the packaged icon from the MSIX install directory so Explorer can keep the
        // window and taskbar icon after pinning.
        var iconPath = Path.Combine(Package.Current.InstalledLocation.Path, "Assets", "SonicFlowApp.ico");
        ApplyWindowIcons(iconPath);
        Activated += (_, _) => ApplyWindowIcons(iconPath);
        AppWindow.Closing += OnAppWindowClosing;
        Closed += (_, _) =>
        {
            ((App)Application.Current).OnMainWindowClosed();
            if (_taskbarIcon != IntPtr.Zero) DestroyIcon(_taskbarIcon);
            if (_smallWindowIcon != IntPtr.Zero) DestroyIcon(_smallWindowIcon);
        };

        // Navigate the root frame to the main page on startup.
        RootFrame.Navigate(typeof(MainPage));
    }

    private void OnAppWindowClosing(AppWindow sender, AppWindowClosingEventArgs args)
    {
        if (_closingFromTray)
            return;

        args.Cancel = true;
        AppWindow.Hide();
    }

    public void ShowFromTray()
    {
        var iconPath = Path.Combine(Package.Current.InstalledLocation.Path, "Assets", "SonicFlowApp.ico");
        ApplyWindowIcons(iconPath);
        AppWindow.Show();
        Activate();
    }

    private void ApplyWindowIcons(string iconPath)
    {
        // AppWindow icon APIs can fail independently on some packaged Windows
        // builds. Keep the HWND icon path active so Explorer/taskbar still gets
        // the same image if either API is unavailable.
        try
        {
            AppWindow.SetIcon(iconPath);
        }
        catch { }

        try
        {
            AppWindow.SetTaskbarIcon(iconPath);
        }
        catch { }

        try
        {
            var handle = WinRT.Interop.WindowNative.GetWindowHandle(this);
            _taskbarIcon = _taskbarIcon != IntPtr.Zero ? _taskbarIcon : LoadImage(IntPtr.Zero, iconPath, ImageIcon, GetSystemMetrics(SmCxIcon), GetSystemMetrics(SmCyIcon), LrLoadFromFile);
            _smallWindowIcon = _smallWindowIcon != IntPtr.Zero ? _smallWindowIcon : LoadImage(IntPtr.Zero, iconPath, ImageIcon, GetSystemMetrics(SmCxSmallIcon), GetSystemMetrics(SmCySmallIcon), LrLoadFromFile);
            if (_taskbarIcon != IntPtr.Zero) SendMessage(handle, WmSetIcon, new IntPtr(IconBig), _taskbarIcon);
            if (_smallWindowIcon != IntPtr.Zero) SendMessage(handle, WmSetIcon, new IntPtr(IconSmall), _smallWindowIcon);
        }
        catch { }
    }

    private const uint ImageIcon = 1;
    private const uint LrLoadFromFile = 0x0010;
    private const uint WmSetIcon = 0x0080;
    private const int IconSmall = 0;
    private const int IconBig = 1;
    private const int SmCxIcon = 11;
    private const int SmCyIcon = 12;
    private const int SmCxSmallIcon = 49;
    private const int SmCySmallIcon = 50;

    [System.Runtime.InteropServices.DllImport("user32.dll", CharSet = System.Runtime.InteropServices.CharSet.Unicode, SetLastError = true)]
    private static extern IntPtr LoadImage(IntPtr instance, string name, uint imageType, int width, int height, uint flags);

    [System.Runtime.InteropServices.DllImport("user32.dll")]
    private static extern int GetSystemMetrics(int index);

    [System.Runtime.InteropServices.DllImport("user32.dll", CharSet = System.Runtime.InteropServices.CharSet.Unicode)]
    private static extern IntPtr SendMessage(IntPtr hwnd, uint message, IntPtr wParam, IntPtr lParam);

    [System.Runtime.InteropServices.DllImport("user32.dll")]
    [return: System.Runtime.InteropServices.MarshalAs(System.Runtime.InteropServices.UnmanagedType.Bool)]
    private static extern bool DestroyIcon(IntPtr icon);

    public void CloseFromTray()
    {
        _closingFromTray = true;
        Close();
    }
}
