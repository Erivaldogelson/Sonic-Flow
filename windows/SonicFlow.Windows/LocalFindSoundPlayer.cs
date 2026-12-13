using Windows.Media.Core;
using Windows.Media.Playback;
using Windows.Media.Control;

namespace SonicFlow_Windows;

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

    public void Start()
    {
        if (IsPlaying) return;
        IsPlaying = true;
        _player.Play();
    }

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
