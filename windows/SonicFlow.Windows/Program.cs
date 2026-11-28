using Microsoft.UI.Dispatching;
using Microsoft.UI.Xaml;
using Microsoft.Windows.AppLifecycle;

namespace SonicFlow_Windows;

internal static class Program
{
    [STAThread]
    private static int Main(string[] args)
    {
        WinRT.ComWrappersSupport.InitializeComWrappers();
        var currentInstance = AppInstance.GetCurrent();
        var mainInstance = AppInstance.FindOrRegisterForKey("SonicFlow.Main");
        if (!mainInstance.IsCurrent)
        {
            mainInstance.RedirectActivationToAsync(currentInstance.GetActivatedEventArgs()).AsTask().GetAwaiter().GetResult();
            return 0;
        }

        mainInstance.Activated += (_, _) => App.CurrentInstance?.ActivateFromRedirect();
        Application.Start(p =>
        {
            var context = new DispatcherQueueSynchronizationContext(DispatcherQueue.GetForCurrentThread());
            SynchronizationContext.SetSynchronizationContext(context);
            _ = new App();
        });
        return 0;
    }
}
