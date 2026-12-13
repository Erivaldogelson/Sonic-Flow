using System.Runtime.InteropServices;
using Microsoft.UI.Dispatching;

namespace SonicFlow_Windows;

/// <summary>Native notification-area icon; its quick panel is rendered with WinUI.</summary>
internal sealed class SystemTrayIcon : IDisposable
{
    private const uint NimAdd = 0x00000000;
    private const uint NimModify = 0x00000001;
    private const uint NimDelete = 0x00000002;
    private const uint NifMessage = 0x00000001;
    private const uint NifIcon = 0x00000002;
    private const uint NifTip = 0x00000004;
    private const uint NotifyMessage = 0x8000 + 0x351;
    private const uint WmLeftButtonUp = 0x0202;
    private const uint WmRightButtonUp = 0x0205;
    private const uint WmLeftButtonDoubleClick = 0x0203;
    private const uint ImageIcon = 1;
    private const uint LrLoadFromFile = 0x0010;
    private const uint LrDefaultSize = 0x0040;
    private static readonly UIntPtr SubclassId = new(0x53464C4F);

    private readonly IntPtr _windowHandle;
    private readonly IntPtr _iconHandle;
    private readonly SubclassProc _subclassProc;
    private readonly DispatcherQueue _dispatcherQueue;
    private bool _disposed;
    private bool _isVisible;
    private HeadphoneState _state = new();

    public event Action? OpenRequested;
    public event Action? PanelRequested;

    public SystemTrayIcon(IntPtr windowHandle, string iconPath, DispatcherQueue dispatcherQueue)
    {
        _windowHandle = windowHandle;
        _dispatcherQueue = dispatcherQueue;
        _iconHandle = LoadImage(IntPtr.Zero, iconPath, ImageIcon, 0, 0, LrLoadFromFile | LrDefaultSize);
        if (_iconHandle == IntPtr.Zero)
            throw new InvalidOperationException($"Não foi possível carregar o ícone da bandeja: {Marshal.GetLastWin32Error()}");

        _subclassProc = WindowSubclassProc;
        if (!SetWindowSubclass(_windowHandle, _subclassProc, SubclassId, UIntPtr.Zero))
        {
            DestroyIcon(_iconHandle);
            throw new InvalidOperationException($"Não foi possível registrar o ícone da bandeja: {Marshal.GetLastWin32Error()}");
        }
    }

    public void UpdateState(HeadphoneState state)
    {
        _state = state;
        if (state.IsConnected)
            SetVisible(true);
        else
            SetVisible(false);

        if (_isVisible)
        {
            var data = CreateNotifyData();
            Shell_NotifyIcon(NimModify, ref data);
        }
    }

    private void SetVisible(bool visible)
    {
        if (_disposed || visible == _isVisible)
            return;

        var data = CreateNotifyData();
        if (visible)
            _isVisible = Shell_NotifyIcon(NimAdd, ref data);
        else
            _isVisible = !Shell_NotifyIcon(NimDelete, ref data);
    }

    private NotifyIconData CreateNotifyData()
    {
        var tip = _state.Battery is int battery
            ? $"SonicFlow · QCY H3 · {AppLanguage.Text("Bateria")} {battery}%"
            : "SonicFlow · QCY H3";
        if (tip.Length > 63)
            tip = tip[..63];

        return new NotifyIconData
        {
            Size = (uint)Marshal.SizeOf<NotifyIconData>(),
            WindowHandle = _windowHandle,
            Id = 1,
            Flags = NifMessage | NifIcon | NifTip,
            CallbackMessage = NotifyMessage,
            IconHandle = _iconHandle,
            Tip = tip,
            Info = string.Empty,
            InfoTitle = string.Empty
        };
    }

    private IntPtr WindowSubclassProc(IntPtr hwnd, uint message, IntPtr wParam, IntPtr lParam, UIntPtr subclassId, UIntPtr referenceData)
    {
        if (message == NotifyMessage)
        {
            var mouseMessage = unchecked((uint)lParam.ToInt64());
            if (mouseMessage is WmLeftButtonUp or WmRightButtonUp)
            {
                _dispatcherQueue.TryEnqueue(() => PanelRequested?.Invoke());
                return IntPtr.Zero;
            }
            if (mouseMessage == WmLeftButtonDoubleClick)
            {
                _dispatcherQueue.TryEnqueue(() => OpenRequested?.Invoke());
                return IntPtr.Zero;
            }
        }
        return DefSubclassProc(hwnd, message, wParam, lParam);
    }

    public void Dispose()
    {
        if (_disposed)
            return;
        _disposed = true;
        if (_isVisible)
        {
            var data = CreateNotifyData();
            Shell_NotifyIcon(NimDelete, ref data);
            _isVisible = false;
        }
        RemoveWindowSubclass(_windowHandle, _subclassProc, SubclassId);
        DestroyIcon(_iconHandle);
    }

    private delegate IntPtr SubclassProc(IntPtr hwnd, uint message, IntPtr wParam, IntPtr lParam, UIntPtr subclassId, UIntPtr referenceData);

    [StructLayout(LayoutKind.Sequential, CharSet = CharSet.Unicode)]
    private struct NotifyIconData
    {
        public uint Size;
        public IntPtr WindowHandle;
        public uint Id;
        public uint Flags;
        public uint CallbackMessage;
        public IntPtr IconHandle;
        [MarshalAs(UnmanagedType.ByValTStr, SizeConst = 128)] public string Tip;
        public uint State;
        public uint StateMask;
        [MarshalAs(UnmanagedType.ByValTStr, SizeConst = 256)] public string Info;
        public uint TimeoutOrVersion;
        [MarshalAs(UnmanagedType.ByValTStr, SizeConst = 64)] public string InfoTitle;
        public uint InfoFlags;
        public Guid ItemGuid;
        public IntPtr BalloonIcon;
    }

    [DllImport("shell32.dll", EntryPoint = "Shell_NotifyIconW", SetLastError = true)]
    [return: MarshalAs(UnmanagedType.Bool)]
    private static extern bool Shell_NotifyIcon(uint message, ref NotifyIconData data);

    [DllImport("comctl32.dll", SetLastError = true)]
    [return: MarshalAs(UnmanagedType.Bool)]
    private static extern bool SetWindowSubclass(IntPtr hwnd, SubclassProc callback, UIntPtr subclassId, UIntPtr referenceData);

    [DllImport("comctl32.dll", SetLastError = true)]
    [return: MarshalAs(UnmanagedType.Bool)]
    private static extern bool RemoveWindowSubclass(IntPtr hwnd, SubclassProc callback, UIntPtr subclassId);

    [DllImport("comctl32.dll")]
    private static extern IntPtr DefSubclassProc(IntPtr hwnd, uint message, IntPtr wParam, IntPtr lParam);

    [DllImport("user32.dll", CharSet = CharSet.Unicode, SetLastError = true)]
    private static extern IntPtr LoadImage(IntPtr instance, string name, uint imageType, int cx, int cy, uint flags);

    [DllImport("user32.dll", SetLastError = true)]
    [return: MarshalAs(UnmanagedType.Bool)]
    private static extern bool DestroyIcon(IntPtr icon);
}
