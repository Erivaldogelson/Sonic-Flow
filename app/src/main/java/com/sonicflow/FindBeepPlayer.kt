package com.sonicflow

import android.content.Context
import android.annotation.SuppressLint
import android.media.AudioAttributes
import android.media.AudioDeviceInfo
import android.media.AudioFocusRequest
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioRouting
import android.media.AudioTrack
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import kotlin.math.PI
import kotlin.math.min
import kotlin.math.sin

internal enum class FindSoundLevel(val preferenceValue: Int) {
    NORMAL(0), HIGH(1), MAXIMUM(2);
    companion object { fun from(value: Int) = entries.firstOrNull { it.preferenceValue == value } ?: MAXIMUM }
}

/** High-pitched intermittent locator tone, routed preferentially to connected Bluetooth audio. */
@SuppressLint("ApplySharedPref", "UseKtx")
internal class FindBeepPlayer(context: Context) {
    private val appContext = context.applicationContext
    private val audioManager = appContext.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private val prefs = appContext.getSharedPreferences("sonicflow", Context.MODE_PRIVATE)
    private val stream = object : AlarmVolumeStream {
        override fun current() = audioManager.getStreamVolume(AudioManager.STREAM_ALARM)
        override fun maximum() = audioManager.getStreamMaxVolume(AudioManager.STREAM_ALARM)
        override fun set(value: Int) = audioManager.setStreamVolume(AudioManager.STREAM_ALARM, value, 0)
    }
    private val volumeSession = RestorableAlarmVolume(stream)
    private var track: AudioTrack? = null
    private val volumeLock = Any()
    private var focusRequest: AudioFocusRequest? = null
    private var routingListener: AudioRouting.OnRoutingChangedListener? = null
    @Volatile var isRunning: Boolean = false
        private set
    @Volatile var bluetoothOutputSelected: Boolean = false
        private set
    var onAudioFocusLost: (() -> Unit)? = null
    var onBluetoothRouteChanged: ((Boolean) -> Unit)? = null
    private val focusListener = AudioManager.OnAudioFocusChangeListener { change ->
        if (change <= AudioManager.AUDIOFOCUS_LOSS_TRANSIENT) {
            isRunning = false
            onAudioFocusLost?.invoke()
        }
    }

    fun start(level: FindSoundLevel): Boolean {
        if (isRunning) return true
        val attributes = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_ALARM)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()
        val request = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
            .setAudioAttributes(attributes)
            .setOnAudioFocusChangeListener(focusListener)
            .build()
        if (audioManager.requestAudioFocus(request) != AudioManager.AUDIOFOCUS_REQUEST_GRANTED) return false
        focusRequest = request

        val sampleRate = 48_000
        val minBuffer = AudioTrack.getMinBufferSize(sampleRate, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT)
        val audioTrack = try {
            AudioTrack.Builder()
                .setAudioAttributes(attributes)
                .setAudioFormat(AudioFormat.Builder().setSampleRate(sampleRate).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).setEncoding(AudioFormat.ENCODING_PCM_16BIT).build())
                .setTransferMode(AudioTrack.MODE_STREAM)
                .setBufferSizeInBytes(maxOf(minBuffer, sampleRate / 5 * 2))
                .build()
        } catch (_: Exception) { abandonAudioFocus(); return false }
        if (audioTrack.state != AudioTrack.STATE_INITIALIZED) {
            audioTrack.release(); abandonAudioFocus(); return false
        }

        val maxVolume = stream.maximum()
        val target = when (level) {
            FindSoundLevel.NORMAL -> (maxVolume * .55f).toInt().coerceAtLeast(1)
            FindSoundLevel.HIGH -> (maxVolume * .80f).toInt().coerceAtLeast(1)
            FindSoundLevel.MAXIMUM -> maxVolume
        }
        val original = stream.current()
        if (!prefs.edit().putInt(KEY_ORIGINAL_VOLUME, original).putBoolean(KEY_VOLUME_DIRTY, true).commit()) {
            audioTrack.release(); abandonAudioFocus(); return false
        }
        try {
            volumeSession.begin(target)
            findBluetoothOutput()?.let(audioTrack::setPreferredDevice)
            audioTrack.play()
        } catch (_: Exception) {
            audioTrack.release()
            track = null
            restoreOriginalVolume()
            abandonAudioFocus()
            return false
        }
        track = audioTrack
        isRunning = true
        startedAt = SystemClock.elapsedRealtime()
        val listener = AudioRouting.OnRoutingChangedListener { routing -> updateBluetoothRoute(routing.routedDevice) }
        routingListener = listener
        audioTrack.addOnRoutingChangedListener(listener, Handler(Looper.getMainLooper()))
        updateBluetoothRoute(audioTrack.routedDevice)
        return true
    }

    @Volatile private var startedAt = 0L

    /** Writes a clipped-safe 2.5 kHz sine in 400 ms bursts with 200 ms silence and a 3 s volume ramp. */
    fun writeLoop() {
        val activeTrack = track ?: return
        val rate = 48_000
        val frames = rate / 10
        val samples = ShortArray(frames)
        while (isRunning) {
            val now = SystemClock.elapsedRealtime()
            val elapsed = now - startedAt
            synchronized(volumeLock) { if (isRunning) volumeSession.ramp(elapsed) }
            val phaseOffset = elapsed % 600L
            for (i in samples.indices) {
                val time = phaseOffset + i * 1_000L / rate
                val on = time < 400L
                if (!on) { samples[i] = 0; continue }
                val edgeFade = min(1f, min(time / 8f, (400L - time) / 8f))
                val angle = 2.0 * PI * 2_500.0 * (elapsed + i * 1_000.0 / rate) / 1_000.0
                samples[i] = (sin(angle) * .72 * edgeFade * Short.MAX_VALUE).toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
            }
            val written = try { activeTrack.write(samples, 0, samples.size, AudioTrack.WRITE_BLOCKING) } catch (_: IllegalStateException) { -1 }
            if (written <= 0) {
                isRunning = false
                onAudioFocusLost?.invoke()
                break
            }
        }
    }

    fun stopAndRestore() {
        synchronized(volumeLock) {
            isRunning = false
            track?.let { audioTrack ->
                routingListener?.let { audioTrack.removeOnRoutingChangedListener(it) }
                try { audioTrack.pause(); audioTrack.flush(); audioTrack.stop() } catch (_: IllegalStateException) { }
                audioTrack.release()
            }
            track = null
            routingListener = null
            restoreOriginalVolume()
        }
        abandonAudioFocus()
        bluetoothOutputSelected = false
    }

    private fun restoreOriginalVolume() {
        val saved = prefs.getInt(KEY_ORIGINAL_VOLUME, -1)
        if (prefs.getBoolean(KEY_VOLUME_DIRTY, false) && saved >= 0) {
            runCatching { audioManager.setStreamVolume(AudioManager.STREAM_ALARM, saved.coerceIn(0, stream.maximum()), 0) }
        }
        volumeSession.restore()
        prefs.edit().remove(KEY_ORIGINAL_VOLUME).putBoolean(KEY_VOLUME_DIRTY, false).commit()
    }

    private fun abandonAudioFocus() {
        focusRequest?.let { request -> audioManager.abandonAudioFocusRequest(request) }
        focusRequest = null
    }

    @SuppressLint("InlinedApi")
    private fun findBluetoothOutput(): AudioDeviceInfo? {
        val bluetoothTypes = buildSet {
            add(AudioDeviceInfo.TYPE_BLUETOOTH_A2DP)
            add(AudioDeviceInfo.TYPE_HEARING_AID)
            if (Build.VERSION.SDK_INT >= 31) { add(AudioDeviceInfo.TYPE_BLE_HEADSET); add(AudioDeviceInfo.TYPE_BLE_SPEAKER) }
        }
        return runCatching { audioManager.getDevices(AudioManager.GET_DEVICES_OUTPUTS).firstOrNull { it.type in bluetoothTypes } }.getOrNull()
    }

    @SuppressLint("InlinedApi")
    private fun updateBluetoothRoute(device: AudioDeviceInfo?) {
        val active = device?.type in setOf(AudioDeviceInfo.TYPE_BLUETOOTH_A2DP, AudioDeviceInfo.TYPE_HEARING_AID, AudioDeviceInfo.TYPE_BLE_HEADSET, AudioDeviceInfo.TYPE_BLE_SPEAKER)
        bluetoothOutputSelected = active
        onBluetoothRouteChanged?.invoke(active)
    }

    companion object {
        private const val KEY_ORIGINAL_VOLUME = "find_sound_original_alarm_volume"
        private const val KEY_VOLUME_DIRTY = "find_sound_alarm_volume_dirty"

        fun restoreDanglingVolume(context: Context) {
            val prefs = context.getSharedPreferences("sonicflow", Context.MODE_PRIVATE)
            if (!prefs.getBoolean(KEY_VOLUME_DIRTY, false)) return
            val original = prefs.getInt(KEY_ORIGINAL_VOLUME, -1)
            if (original >= 0) {
                val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
                runCatching { audioManager.setStreamVolume(AudioManager.STREAM_ALARM, original.coerceIn(0, audioManager.getStreamMaxVolume(AudioManager.STREAM_ALARM)), 0) }
            }
            prefs.edit().remove(KEY_ORIGINAL_VOLUME).putBoolean(KEY_VOLUME_DIRTY, false).commit()
        }
    }
}
