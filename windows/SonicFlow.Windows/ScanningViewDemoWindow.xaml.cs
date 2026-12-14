using Microsoft.UI.Xaml;

namespace SonicFlow_Windows;

public sealed partial class ScanningViewDemoWindow : Window
{
    public ScanningViewDemoWindow() => InitializeComponent();

    private void SimulateFound_Click(object sender, RoutedEventArgs e)
    {
        DemoScanningView.IsFound = !DemoScanningView.IsFound;
        DemoScanningView.DeviceName = "QCY H3";
    }
}
