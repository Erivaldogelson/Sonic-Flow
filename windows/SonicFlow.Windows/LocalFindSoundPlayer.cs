using Windows.Devices.Enumeration;
using Windows.Media.Core;
using Windows.Media.Control;
using Windows.Media.Devices;
using Windows.Media.Playback;

namespace SonicFlow_Windows;

internal enum FindSoundStartResult
{
    Started,
    AudioPlaying,
    HeadphoneOutputUnavailable,
    Failed
}

internal sealed class LocalFindSoundPlayer : IDisposable
{
    private readonly MediaPlayer _player = new()
    {
        IsLoopingEnabled = true,
        Volume = 1.0
    };

    public bool IsPlaying { get; private set; }

    public LocalFindSoundPlayer()
    {
        _player.Source = MediaSource.CreateFromUri(new Uri("ms-appx:///Assets/FindTone.wav"));
    }

    public async Task<FindSoundStartResult> StartAsync(string deviceName)
    {
        if (IsPlaying) return FindSoundStartResult.Started;
        if (await WindowsAudioActivity.IsMediaPlayingAsync()) return FindSoundStartResult.AudioPlaying;

        var outputs = await DeviceInformation.FindAllAsync(MediaDevice.GetAudioRenderSelector());
        var qcyOutputs = outputs
            .Where(device => IsQcyOutput(device.Name, deviceName))
            .OrderBy(device => IsHandsFreeEndpoint(device.Name) ? 1 : 0)
            .ToList();

        // Never let MediaPlayer choose the default output: if Windows has no QCY render
        // endpoint, playing would send the locator tone to the computer speakers.
        var headphoneOutput = qcyOutputs.FirstOrDefault();
        if (headphoneOutput is null) return FindSoundStartResult.HeadphoneOutputUnavailable;

        try
        {
            _player.Pause();
            _player.AudioDevice = headphoneOutput;
            _player.PlaybackSession.Position = TimeSpan.Zero;
            _player.Play();
            IsPlaying = true;
            return FindSoundStartResult.Started;
        }
        catch
        {
            _player.Pause();
            IsPlaying = false;
            return FindSoundStartResult.Failed;
        }
    }

    private static bool IsHandsFreeEndpoint(string name) =>
        name.Contains("hands-free", StringComparison.OrdinalIgnoreCase)
        || name.Contains("hands free", StringComparison.OrdinalIgnoreCase)
        || name.Contains("AG Audio", StringComparison.OrdinalIgnoreCase)
        || name.Contains("mãos livres", StringComparison.OrdinalIgnoreCase);

    private static bool IsQcyOutput(string outputName, string deviceName) =>
        outputName.Contains("QCY", StringComparison.OrdinalIgnoreCase)
        || outputName.Contains("QCY H3", StringComparison.OrdinalIgnoreCase)
        || (!string.IsNullOrWhiteSpace(deviceName)
            && deviceName.Contains("QCY", StringComparison.OrdinalIgnoreCase)
            && outputName.Contains("H3", StringComparison.OrdinalIgnoreCase));

    public void Stop()
    {
        if (!IsPlaying) return;
        IsPlaying = false;
        _player.Pause();
        _player.PlaybackSession.Position = TimeSpan.Zero;
    }

    public void Dispose()
    {
        Stop();
        _player.Dispose();
    }
}

internal static class WindowsAudioActivity
{
    public static async Task<bool> IsMediaPlayingAsync()
    {
        try
        {
            var manager = await GlobalSystemMediaTransportControlsSessionManager.RequestAsync();
            return manager.GetSessions().Any(session =>
                session.GetPlaybackInfo()?.PlaybackStatus == GlobalSystemMediaTransportControlsSessionPlaybackStatus.Playing);
        }
        catch
        {
            // If Windows cannot report playback state, do not start a locator tone over unknown audio.
            return true;
        }
    }
}
