package com.sonicflow

import android.Manifest
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCallback
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothGattDescriptor
import android.bluetooth.BluetoothProfile
import android.bluetooth.BluetoothStatusCodes
import android.bluetooth.le.BluetoothLeScanner
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import androidx.core.content.ContextCompat
import java.util.UUID
import java.util.ArrayDeque

internal const val QCY_BUTTON_MAPPING_PREF_PREFIX = "button_mapping_"

/** Bluetooth LE transport for the QCY H3 family (JieLi RCSP). */
internal class QcyBleController(
    private val context: Context,
    private val onState: (State) -> Unit,
    private val onButtonMappingResult: (eventId: Int, action: Int, success: Boolean) -> Unit = { _, _, _ -> }
) {
    data class State(
        val searching: Boolean = false,
        val connected: Boolean = false,
        val audioConnected: Boolean = false,
        val message: String = "Pronto para conectar",
        val battery: Int? = null,
        val charging: Boolean = false,
        val ancMode: Int? = null,
        val ancScene: Int = 3,
        val ancStrength: Int = 2,
        val deviceName: String = "QCY H3",
        val gameMode: Boolean? = null,
        val buttonMappings: Map<Int, Int> = emptyMap(),
        val autoPowerOffMinutes: Int? = null,
        val rssiDbm: Int? = null,
        val rssiSampleTimestampMillis: Long = 0L,
        val gattPaused: Boolean = false
    )

    private var state = State()
    private var scanner: BluetoothLeScanner? = null
    private var systemGattDevice: BluetoothDevice? = null
    private var fallbackScanDevice: BluetoothDevice? = null
    private var fallbackScanName: String? = null
    private var expectedClassicAddress: String? = null
    @Volatile private var qcyAdvertisementsSeen = 0
    @Volatile private var qcyNameCandidatesSeen = 0
    @Volatile private var nonConnectableQcyCandidatesSeen = 0
    @Volatile private var bleAdvertisementsSeen = 0
    @Volatile private var bleAdvertisementSummary = ""
    @Volatile private var lastGattFailure: String? = null
    private var gatt: BluetoothGatt? = null
    private var releaseGattPending: BluetoothGatt? = null
    private var rssiMonitoring = false
    private val rssiPoll = Runnable { readRssiNow() }
    private var connecting = false
    private var directConnectionFallback = false
    private var monitoringConnections = false
    private val audioProfiles = mutableMapOf<Int, BluetoothProfile>()
    private var reconnectAttempts = 0
    private var triedSavedBleAddress = false
    private var autoReconnectPending = false
    @Volatile private var relaxedAdvertAddressMatch = false
    @Volatile private var advertAddressMismatchCount = 0
    private var pendingNoiseMode: Triple<Int, Int, Int>? = null
    private var pendingGameMode: Boolean? = null
    private var pendingDeviceName: String? = null
    private var writeCharacteristic: BluetoothGattCharacteristic? = null
    private var seq = 1
    private val writeQueue = ArrayDeque<ByteArray>()
    private val buttonMappingFrames = java.util.IdentityHashMap<ByteArray, Pair<Int, Int>>()
    private var writing = false
    private var pendingWrite: ByteArray? = null
    private var pendingButtonMappingResult: Pair<Int, Int>? = null
    private val pendingButtonMappingVerification = mutableMapOf<Int, Int>()
    private val buttonMappingAttemptIds = mutableMapOf<Int, Int>()
    private var nextButtonMappingAttemptId = 1
    private var writeRetryCount = 0
    private val handler = Handler(Looper.getMainLooper())
    private val refreshDeviceState = object : Runnable {
        override fun run() {
            if (!state.connected) return
            requestItem(0x17)
            requestBattery()
            requestGameMode()
            handler.postDelayed(this, DEVICE_STATE_REFRESH_INTERVAL_MS)
        }
    }
    private val fallbackCandidateRunnable = Runnable {
        val device = fallbackScanDevice ?: return@Runnable
        connectScannedDevice(device, fallbackScanName.orEmpty(), null)
    }
    private val scanTimeout = Runnable {
        fallbackScanDevice?.let { device ->
            connectScannedDevice(device, fallbackScanName.orEmpty(), null)
            return@Runnable
        }
        if (advertAddressMismatchCount > 0 && !relaxedAdvertAddressMatch) {
            relaxedAdvertAddressMatch = true
            advertAddressMismatchCount = 0
            autoReconnectPending = true
            stopScan(null)
            update(state.copy(searching = true, connected = false, message = "QCY encontrado; tentando endereço BLE alternativo…"))
            scheduleReconnect()
            return@Runnable
        }
        if (state.audioConnected || isQcyAudioConnected() || hasPairedQcyDevice() || hasConfiguredDevice()) {
            autoReconnectPending = true
            stopScan(null)
            update(state.copy(searching = true, connected = false, message = "Aguardando o canal BLE ficar livre; nova tentativa automática em breve…"))
            scheduleReconnect()
        } else {
            autoReconnectPending = false
            val bleInfo = bleAdvertisementSummary.takeIf { it.isNotBlank() } ?: "nenhum anúncio BLE recebido pelo Android"
            val connectableInfo = if (nonConnectableQcyCandidatesSeen > 0) "; anúncios identificados como não conectáveis: $nonConnectableQcyCandidatesSeen" else ""
            stopScan("Canal BLE do QCY H3 não localizado. $bleInfo$connectableInfo. Feche o app QCY se estiver aberto e tente novamente.")
        }
    }
    private val gattSetupTimeout = Runnable {
        if (connecting && !state.connected) {
            if (directConnectionFallback) fallbackToScan()
            else {
                autoReconnectPending = true
                closeGatt()
                update(state.copy(searching = true, connected = false, message = "Reconectando os controles do QCY H3…"))
                scheduleReconnect()
            }
        }
    }
    private val reconnectRunnable = Runnable {
        if (state.connected || connecting || (state.searching && !autoReconnectPending)) return@Runnable
        reconnectAttempts++
        connectKnownOrScanInternal()
    }

    private fun scheduleReconnect() {
        handler.removeCallbacks(reconnectRunnable)
        if (isGattPaused() || !isAutoReconnectEnabled()) {
            autoReconnectPending = false
            return
        }
        if (!hasConfiguredDevice()) {
            autoReconnectPending = false
            closeGatt()
            return
        }
        autoReconnectPending = true
        // Another client (for example the Windows companion) may temporarily own
        // the headset's single BLE link. Keep retrying while its audio link is up;
        // once the other client releases GATT, this Android client takes over.
        // Do not stop after a fixed number of misses: the foreground service also
        // reconnects when the UI is closed. Back off to reduce background scanning.
        val exponent = reconnectAttempts.coerceIn(0, 5)
        val delayMs = (1_500L * (1L shl exponent)).coerceAtMost(30_000L)
        handler.postDelayed(reconnectRunnable, delayMs)
    }

    private fun isQcyAudioConnected(): Boolean {
        if (audioProfiles.isNotEmpty()) return audioProfiles.values.any { profile ->
            try { profile.connectedDevices.any(::isKnownQcy) } catch (_: SecurityException) { false }
        }
        return try {
            val adapter = (context.getSystemService(Context.BLUETOOTH_SERVICE) as? android.bluetooth.BluetoothManager)?.adapter
            adapter?.getProfileConnectionState(BluetoothProfile.A2DP) == BluetoothAdapter.STATE_CONNECTED
        } catch (_: SecurityException) { false }
    }

    private fun isKnownQcy(device: BluetoothDevice): Boolean {
        val prefs = context.getSharedPreferences("sonicflow", Context.MODE_PRIVATE)
        val name = try { device.name.orEmpty() } catch (_: SecurityException) { "" }
        return device.address == prefs.getString("qcy_device_address", null) ||
            device.address == prefs.getString("qcy_classic_address", null) ||
            name.contains("qcy", true) || name.contains("h3", true)
    }

    private fun hasConfiguredDevice(): Boolean {
        val prefs = context.getSharedPreferences("sonicflow", Context.MODE_PRIVATE)
        if (prefs.getBoolean("qcy_user_forgotten", false)) return false
        return prefs.getBoolean("qcy_setup_complete", false) ||
            !prefs.getString("qcy_device_address", null).isNullOrBlank() ||
            !prefs.getString("qcy_classic_address", null).isNullOrBlank()
    }

    private fun hasPairedQcyDevice(): Boolean = try {
        val manager = context.getSystemService(Context.BLUETOOTH_SERVICE) as? android.bluetooth.BluetoothManager
        val savedClassic = context.getSharedPreferences("sonicflow", Context.MODE_PRIVATE)
            .getString("qcy_classic_address", null)
        manager?.adapter?.bondedDevices?.any { device ->
            val name = try { device.name.orEmpty() } catch (_: SecurityException) { "" }
            device.address.equals(savedClassic, true) || name.contains("qcy", true) || name.contains("h3", true)
        } == true
    } catch (_: SecurityException) { false }

    private fun onKnownAudioConnected(device: BluetoothDevice) {
        if (!isKnownQcy(device) || !hasConfiguredDevice()) return
        val name = try { device.name.orEmpty() } catch (_: SecurityException) { "" }
        val shouldStartControlConnection = !state.connected && !connecting && !state.searching
        update(state.copy(
            audioConnected = true,
            searching = state.searching || !state.connected,
            deviceName = name.ifBlank { state.deviceName },
            message = if (state.connected) state.message else "Áudio conectado • procurando canal BLE de comandos…"
        ))
        if (shouldStartControlConnection) connectKnownOrScan()
    }

    private val audioProfileListener = object : BluetoothProfile.ServiceListener {
        override fun onServiceConnected(profile: Int, proxy: BluetoothProfile) {
            audioProfiles[profile] = proxy
            proxy.connectedDevices.firstOrNull(::isKnownQcy)?.let(::onKnownAudioConnected)
        }

        override fun onServiceDisconnected(profile: Int) {
            audioProfiles.remove(profile)
            val stillConnected = isQcyAudioConnected()
            update(state.copy(audioConnected = stillConnected))
        }
    }

    private fun update(next: State) { state = next; handler.post { onState(next) } }

    private val connectionReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            val action = intent?.action ?: return
            if (action != BluetoothDevice.ACTION_ACL_CONNECTED && action != BluetoothDevice.ACTION_ACL_DISCONNECTED) return
            val device = if (Build.VERSION.SDK_INT >= 33) intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE, BluetoothDevice::class.java)
                else @Suppress("DEPRECATION") (intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE) as? BluetoothDevice)
            if (device == null) return
            if (!isKnownQcy(device)) return
            if (action == BluetoothDevice.ACTION_ACL_DISCONNECTED) {
                update(state.copy(audioConnected = false, message = if (state.connected) state.message else "Fone desconectado"))
                return
            }
            onKnownAudioConnected(device)
        }
    }

    private fun ensureConnectionMonitor() {
        if (monitoringConnections) return
        if (Build.VERSION.SDK_INT >= 31 && !hasPermission(Manifest.permission.BLUETOOTH_CONNECT)) return
        val filter = IntentFilter().apply {
            addAction(BluetoothDevice.ACTION_ACL_CONNECTED)
            addAction(BluetoothDevice.ACTION_ACL_DISCONNECTED)
        }
        try {
            // Register after the runtime Bluetooth permission is granted as well as on service startup.
            ContextCompat.registerReceiver(context, connectionReceiver, filter, ContextCompat.RECEIVER_EXPORTED)
            monitoringConnections = true
        } catch (_: SecurityException) { }
        try {
            val adapter = (context.getSystemService(Context.BLUETOOTH_SERVICE) as? android.bluetooth.BluetoothManager)?.adapter
            adapter?.getProfileProxy(context, audioProfileListener, BluetoothProfile.A2DP)
            adapter?.getProfileProxy(context, audioProfileListener, BluetoothProfile.HEADSET)
            val bluetoothManager = context.getSystemService(Context.BLUETOOTH_SERVICE) as? android.bluetooth.BluetoothManager
            bluetoothManager?.getConnectedDevices(BluetoothProfile.GATT)
                ?.firstOrNull(::isKnownQcy)
                ?.let { device ->
                    systemGattDevice = device
                    val name = try { device.name.orEmpty() } catch (_: SecurityException) { "" }
                    update(state.copy(audioConnected = true, deviceName = name.ifBlank { state.deviceName }))
                }
        } catch (_: SecurityException) { }
    }

    fun startAutoConnect() {
        if (isGattPaused()) { update(state.copy(searching = false, connected = false, gattPaused = true, message = "Fone liberado para outro aparelho")); return }
        if (!isAutoReconnectEnabled()) return
        if (Build.VERSION.SDK_INT >= 31 && !hasPermission(Manifest.permission.BLUETOOTH_CONNECT)) {
            update(state.copy(message = "Permissão de conexão Bluetooth necessária")); return
        }
        if (!hasConfiguredDevice()) {
            update(State(deviceName = "QCY H3", message = "Aguardando a seleção de um QCY H3")); return
        }
        ensureConnectionMonitor()
        connectKnownOrScan()
    }

    /** Recheck the stored headset when the app returns to the foreground. */
    fun ensureConnected() {
        if (isGattPaused() || !isAutoReconnectEnabled()) return
        if (!hasConfiguredDevice() || state.connected || connecting || state.searching) return
        reconnectAttempts = 0
        triedSavedBleAddress = false
        autoReconnectPending = false
        connectKnownOrScanInternal()
    }

    fun startRssiMonitoring() {
        if (isGattPaused()) return
        rssiMonitoring = true
        handler.removeCallbacks(rssiPoll)
        readRssiNow()
    }

    fun stopRssiMonitoring() {
        rssiMonitoring = false
        handler.removeCallbacks(rssiPoll)
        if (state.rssiDbm != null) update(state.copy(rssiDbm = null))
    }

    private fun readRssiNow() {
        if (!rssiMonitoring || !state.connected) return
        val activeGatt = gatt ?: return
        try {
            if (!activeGatt.readRemoteRssi()) handler.postDelayed(rssiPoll, 900L)
        } catch (_: SecurityException) {
            handler.postDelayed(rssiPoll, 1_500L)
        }
    }

    /** Try the already paired/active H3 first; its A2DP address may differ from its BLE address. */
    fun connectKnownOrScan() {
        if (isGattPaused()) return
        if (!hasConfiguredDevice()) {
            update(State(deviceName = "QCY H3", message = "Selecione um QCY H3 para conectar")); return
        }
        if (!autoReconnectPending) {
            reconnectAttempts = 0
            triedSavedBleAddress = false
            qcyAdvertisementsSeen = 0
            qcyNameCandidatesSeen = 0
            lastGattFailure = null
        }
        connectKnownOrScanInternal()
    }

    fun releaseGatt() {
        context.getSharedPreferences("sonicflow", Context.MODE_PRIVATE).edit().putBoolean("qcy_gatt_paused", true).apply()
        autoReconnectPending = false
        rssiMonitoring = false
        handler.removeCallbacks(reconnectRunnable)
        handler.removeCallbacks(rssiPoll)
        handler.removeCallbacks(refreshDeviceState)
        handler.removeCallbacks(scanTimeout)
        handler.removeCallbacks(fallbackCandidateRunnable)
        handler.removeCallbacks(gattSetupTimeout)
        stopScan(null)
        val activeGatt = gatt
        connecting = false
        writeQueue.clear(); buttonMappingFrames.clear(); pendingWrite = null; pendingButtonMappingResult = null
        writing = false; writeRetryCount = 0; pendingButtonMappingVerification.clear()
        releaseGattPending = activeGatt
        update(state.copy(searching = false, connected = false, rssiDbm = null, gattPaused = true, message = "Fone liberado para outro aparelho"))
        if (activeGatt == null) return
        try { activeGatt.disconnect() } catch (_: SecurityException) { }
        handler.postDelayed({ closeReleasedGatt(activeGatt) }, 3_000L)
    }

    fun resumeGatt() {
        context.getSharedPreferences("sonicflow", Context.MODE_PRIVATE).edit().putBoolean("qcy_gatt_paused", false).apply()
        releaseGattPending?.let(::closeReleasedGatt)
        autoReconnectPending = false
        reconnectAttempts = 0
        update(state.copy(searching = true, connected = false, gattPaused = false, message = "Conectando ao QCY H3…"))
        connectKnownOrScan()
    }

    fun setAutoReconnectEnabled(enabled: Boolean) {
        context.getSharedPreferences("sonicflow", Context.MODE_PRIVATE).edit().putBoolean("qcy_auto_reconnect", enabled).apply()
        if (!enabled) {
            handler.removeCallbacks(reconnectRunnable)
            autoReconnectPending = false
            if (!state.connected) {
                handler.removeCallbacks(gattSetupTimeout)
                stopScan(null)
                if (connecting) closeGatt()
                update(state.copy(searching = false, connected = false, message = "Reconexão automática desativada"))
            }
        } else if (!isGattPaused() && !state.connected) connectKnownOrScan()
    }

    private fun isGattPaused() = context.getSharedPreferences("sonicflow", Context.MODE_PRIVATE).getBoolean("qcy_gatt_paused", false)
    private fun isAutoReconnectEnabled() = context.getSharedPreferences("sonicflow", Context.MODE_PRIVATE).getBoolean("qcy_auto_reconnect", true)

    private fun closeReleasedGatt(target: BluetoothGatt) {
        if (releaseGattPending !== target) return
        try { target.close() } catch (_: SecurityException) { }
        if (gatt === target) gatt = null
        releaseGattPending = null
        writeCharacteristic = null
    }

    /** Select one of the user's paired QCY devices and forget the previous BLE endpoint. */
    fun selectDevice(address: String) {
        if (address.isBlank()) return
        if (Build.VERSION.SDK_INT >= 31 && !hasPermission(Manifest.permission.BLUETOOTH_CONNECT)) {
            update(state.copy(message = "Permissão de conexão Bluetooth necessária")); return
        }
        val adapter = (context.getSystemService(Context.BLUETOOTH_SERVICE) as? android.bluetooth.BluetoothManager)?.adapter
        val selected = try { adapter?.bondedDevices?.firstOrNull { it.address.equals(address, true) } } catch (_: SecurityException) { null }
        if (selected == null) {
            update(state.copy(message = "Aparelho QCY pareado não encontrado")); return
        }
        val name = try { selected.name.orEmpty() } catch (_: SecurityException) { "" }
        context.getSharedPreferences("sonicflow", Context.MODE_PRIVATE).edit()
            .putString("qcy_classic_address", selected.address)
            .putBoolean("qcy_setup_complete", true)
            .putBoolean("qcy_user_forgotten", false)
            .remove("qcy_device_address")
            .apply()
        autoReconnectPending = false
        triedSavedBleAddress = false
        systemGattDevice = null
        stopScan(null)
        closeGatt()
        connecting = false
        update(State(searching = true, deviceName = name.ifBlank { "QCY" }, message = "Conectando ao aparelho selecionado…"))
        connectKnownOrScanInternal()
    }

    fun forgetDevice() {
        val prefs = context.getSharedPreferences("sonicflow", Context.MODE_PRIVATE)
        prefs.edit().apply {
            prefs.all.keys.filter { it.startsWith("qcy_") || it.startsWith(QCY_BUTTON_MAPPING_PREF_PREFIX) || it == "popup_display_name" }
                .forEach(::remove)
            putBoolean("qcy_user_forgotten", true)
            putBoolean("qcy_setup_complete", false)
            putBoolean("auto_game_mode", false)
        }.apply()
        handler.removeCallbacks(reconnectRunnable)
        handler.removeCallbacks(gattSetupTimeout)
        handler.removeCallbacks(scanTimeout)
        autoReconnectPending = false
        triedSavedBleAddress = false
        systemGattDevice = null
        stopScan(null)
        closeGatt()
        update(State(deviceName = "QCY H3", message = "O QCY H3 foi esquecido no SonicFlow"))
    }

    private fun connectKnownOrScanInternal() {
        if (isGattPaused()) return
        if (!hasConfiguredDevice()) {
            update(State(deviceName = "QCY H3", message = "Selecione um QCY H3 para conectar")); return
        }
        if (Build.VERSION.SDK_INT >= 31 && !hasPermission(Manifest.permission.BLUETOOTH_CONNECT)) {
            update(state.copy(message = "Permissão de conexão Bluetooth necessária")); return
        }
        ensureConnectionMonitor()
        try {
            val adapter = (context.getSystemService(Context.BLUETOOTH_SERVICE) as? android.bluetooth.BluetoothManager)?.adapter
            val prefs = context.getSharedPreferences("sonicflow", Context.MODE_PRIVATE)
            val savedAddress = prefs.getString("qcy_device_address", null)
            systemGattDevice?.let { device ->
                systemGattDevice = null
                stopScan(null)
                closeGatt()
                connecting = true
                directConnectionFallback = true
                val name = try { device.name.orEmpty() } catch (_: SecurityException) { "" }
                update(state.copy(searching = true, audioConnected = true, deviceName = name.ifBlank { state.deviceName }, message = "Abrindo canal BLE já conectado pelo Android…"))
                connect(device, tryBleFallback = true)
                return
            }
            // App updates keep the paired device and the BLE address in Android's bond store.
            // Reuse the remembered LE endpoint first; this avoids requiring a fresh pairing.
            val classicAddress = prefs.getString("qcy_classic_address", null)
            if (!savedAddress.isNullOrBlank() && !savedAddress.equals(classicAddress, ignoreCase = true) && !triedSavedBleAddress) {
                val savedBleDevice = try { adapter?.getRemoteDevice(savedAddress) } catch (_: IllegalArgumentException) { null }
                if (savedBleDevice != null) {
                    triedSavedBleAddress = true
                    stopScan(null)
                    closeGatt()
                    connecting = true
                    directConnectionFallback = true
                    update(state.copy(searching = true, message = "Reconectando ao fone salvo…"))
                    connect(savedBleDevice, tryBleFallback = true)
                    return
                }
            }
            // The system can already know the headset through A2DP even when its BLE
            // advertisement has no public QCY name/company block. Try the paired H3
            // address directly before relying on a scan to rediscover it.
            val pairedQcy = try {
                val bonded = adapter?.bondedDevices.orEmpty()
                bonded.firstOrNull { !classicAddress.isNullOrBlank() && it.address.equals(classicAddress, true) }
                    ?: bonded.firstOrNull { device ->
                        val name = try { device.name.orEmpty() } catch (_: SecurityException) { "" }
                        name.contains("qcy", true) || name.contains("h3", true)
                    }
            } catch (_: SecurityException) { null }
            if (pairedQcy != null) {
                stopScan(null)
                closeGatt()
                connecting = true
                directConnectionFallback = true
                val name = try { pairedQcy.name.orEmpty() } catch (_: SecurityException) { "" }
                update(state.copy(
                    searching = true,
                    audioConnected = state.audioConnected || isQcyAudioConnected(),
                    deviceName = name.ifBlank { state.deviceName },
                    message = "Fone QCY pareado • abrindo canal BLE diretamente…"
                ))
                connect(pairedQcy, tryBleFallback = true)
                return
            }
        } catch (_: SecurityException) { }
        scan()
    }

    private fun fallbackToScan() {
        directConnectionFallback = false
        closeGatt()
        scan()
    }

    fun scan() {
        directConnectionFallback = false
        if (!hasPermission(Manifest.permission.BLUETOOTH_SCAN) && Build.VERSION.SDK_INT >= 31) {
            update(state.copy(message = "Permissão de busca Bluetooth necessária")); return
        }
        stopScan(null)
        val adapter = (context.getSystemService(Context.BLUETOOTH_SERVICE) as? android.bluetooth.BluetoothManager)?.adapter
        scanner = adapter?.bluetoothLeScanner
        val activeScanner = scanner
        if (activeScanner == null) { update(state.copy(message = "Bluetooth indisponível")); return }
        expectedClassicAddress = try {
            val prefs = context.getSharedPreferences("sonicflow", Context.MODE_PRIVATE)
            val savedClassicAddress = prefs.getString("qcy_classic_address", null)
            val paired = adapter?.bondedDevices?.firstOrNull { device ->
                val name = try { device.name.orEmpty() } catch (_: SecurityException) { "" }
                name.contains("qcy", true) || name.contains("h3", true)
            }
            savedClassicAddress?.takeIf { it.isNotBlank() } ?: paired?.address
        } catch (_: SecurityException) { null }
        closeGatt()
        fallbackScanDevice = null
        fallbackScanName = null
        qcyAdvertisementsSeen = 0
        qcyNameCandidatesSeen = 0
        nonConnectableQcyCandidatesSeen = 0
        bleAdvertisementsSeen = 0
        bleAdvertisementSummary = ""
        handler.removeCallbacks(fallbackCandidateRunnable)
        update(state.copy(searching = true, connected = false, message = "Procurando QCY H3…"))
        try {
            val settings = ScanSettings.Builder().setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY).apply {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    setLegacy(false)
                    setPhy(ScanSettings.PHY_LE_ALL_SUPPORTED)
                }
            }.build()
            // Keep a broad Android scan: validate the OpenQCY/QCY manufacturer company ID
            // (0x521C) in the callback so firmware/Android filter quirks cannot hide the H3.
            activeScanner.startScan(null, settings, scanCallback)
            handler.removeCallbacks(scanTimeout)
            handler.postDelayed(scanTimeout, 12_000)
        } catch (_: SecurityException) { update(state.copy(searching = false, message = "Sem permissão para buscar dispositivos Bluetooth")) }
    }

    private val scanCallback = object : ScanCallback() {
        override fun onScanResult(callbackType: Int, result: ScanResult) {
            if (connecting || state.connected) return
            val scanRecord = result.scanRecord
            bleAdvertisementsSeen++
            val manufacturerIds = scanRecord?.manufacturerSpecificData?.let { data ->
                (0 until data.size()).map { "0x${data.keyAt(it).toString(16).uppercase()}" }
            }.orEmpty()
            val rawName = try { result.device.name.orEmpty() } catch (_: SecurityException) { "" }
            val recordName = scanRecord?.deviceName.orEmpty()
            bleAdvertisementSummary = buildString {
                append("BLE recebidos: $bleAdvertisementsSeen")
                val names = listOf(rawName, recordName).filter { it.isNotBlank() }.distinct().take(3)
                if (names.isNotEmpty()) append("; nomes: ${names.joinToString()}")
                if (manufacturerIds.isNotEmpty()) append("; fabricantes: ${manufacturerIds.distinct().joinToString()}")
                append("; último endereço: ${result.device.address}")
            }
            val advert = scanRecord?.getManufacturerSpecificData(0x521C)?.let(::parseQcyAdvert)
            // OpenQCY identifies QCY advertisements by manufacturer company ID 0x521C.
            // Vendor/product IDs vary by model and must not block discovery of the H3.
            val validQcyAdvert = advert != null
            if (validQcyAdvert) qcyAdvertisementsSeen++
            val savedAddress = context.getSharedPreferences("sonicflow", Context.MODE_PRIVATE).getString("qcy_device_address", null)
            val isSavedDevice = result.device.address.equals(savedAddress, ignoreCase = true)
            val isExpectedAddress = !expectedClassicAddress.isNullOrBlank() &&
                result.device.address.equals(expectedClassicAddress, ignoreCase = true)
            val deviceName = rawName
            val advertisedName = deviceName.ifBlank { scanRecord?.deviceName.orEmpty() }
            val isQcyName = advertisedName.contains("qcy", true) || advertisedName.contains("h3", true)
            if (isSavedDevice || isExpectedAddress || isQcyName) qcyNameCandidatesSeen++
            if (!isSavedDevice && !isExpectedAddress && !isQcyName && !validQcyAdvert) return
            if (!result.isConnectable) {
                nonConnectableQcyCandidatesSeen++
                return
            }
            if (validQcyAdvert && !relaxedAdvertAddressMatch && expectedClassicAddress != null && !advert!!.matches(expectedClassicAddress!!) ) {
                advertAddressMismatchCount++
                return
            }
            if (!validQcyAdvert) {
                if (isExpectedAddress || isSavedDevice) {
                    connectScannedDevice(result.device, advertisedName, null)
                    return
                }
                if (fallbackScanDevice == null || isSavedDevice) {
                    fallbackScanDevice = result.device
                    fallbackScanName = advertisedName
                    handler.removeCallbacks(fallbackCandidateRunnable)
                    handler.postDelayed(fallbackCandidateRunnable, 5_000L)
                }
                return
            }
            connectScannedDevice(result.device, advertisedName, advert)
        }

        override fun onBatchScanResults(results: MutableList<ScanResult>) {
            results.forEach { onScanResult(0, it) }
        }

        override fun onScanFailed(errorCode: Int) {
            stopScan("Busca Bluetooth falhou ($errorCode)")
        }
    }

    private fun connectScannedDevice(device: BluetoothDevice, advertisedName: String, advert: QcyAdvert?) {
            val battery = advert?.left
            val charging = advert?.charging ?: false
            try {
                if (advert != null) context.getSharedPreferences("sonicflow", Context.MODE_PRIVATE).edit().apply {
                    putString("qcy_device_address", device.address)
                    putString("qcy_classic_address", advert.classicAddress)
                    putBoolean("qcy_setup_complete", true)
                    putBoolean("qcy_user_forgotten", false)
                }.apply()
            } catch (_: SecurityException) { }
            stopScan(null)
            connecting = true
            update(state.copy(
                searching = true, connected = false, deviceName = advertisedName.ifBlank { "QCY H3" }, message = "QCY H3 encontrado • conectando…",
                battery = battery ?: state.battery, charging = if (battery != null) charging else state.charging
            ))
            connect(device)
    }

    private fun stopScan(message: String?) {
        handler.removeCallbacks(scanTimeout)
        handler.removeCallbacks(fallbackCandidateRunnable)
        fallbackScanDevice = null
        fallbackScanName = null
        try { scanner?.stopScan(scanCallback) } catch (_: SecurityException) { }
        scanner = null
        if (message != null) update(state.copy(searching = false, message = message))
    }

    private fun connect(device: BluetoothDevice, autoConnect: Boolean = false, tryBleFallback: Boolean = false) {
        if (isGattPaused()) return
        if (Build.VERSION.SDK_INT >= 31 && !hasPermission(Manifest.permission.BLUETOOTH_CONNECT)) {
            update(state.copy(message = "Permissão de conexão Bluetooth necessária")); return
        }
        try {
            val savedName = try { device.name } catch (_: SecurityException) { null }
            update(state.copy(deviceName = savedName?.takeIf { it.isNotBlank() } ?: "QCY H3"))
            gatt = if (Build.VERSION.SDK_INT >= 23) device.connectGatt(context, autoConnect, gattCallback, BluetoothDevice.TRANSPORT_LE)
            else device.connectGatt(context, autoConnect, gattCallback)
            handler.removeCallbacks(gattSetupTimeout)
            handler.postDelayed(gattSetupTimeout, if (directConnectionFallback) 7_000L else 15_000L)
            if (gatt == null) {
                connecting = false
                if (tryBleFallback) fallbackToScan() else update(state.copy(message = "Não foi possível conectar ao QCY H3"))
            }
        } catch (_: SecurityException) { connecting = false; update(state.copy(message = "Permissão de conexão Bluetooth necessária")) }
    }

    private val gattCallback = object : BluetoothGattCallback() {
        override fun onReadRemoteRssi(g: BluetoothGatt, rssi: Int, status: Int) {
            if (g !== gatt) return
            if (status == BluetoothGatt.GATT_SUCCESS && rssi in -127..20) {
                update(state.copy(rssiDbm = rssi, rssiSampleTimestampMillis = SystemClock.elapsedRealtime()))
            }
            if (rssiMonitoring && state.connected) handler.postDelayed(rssiPoll, 500L)
        }

        override fun onConnectionStateChange(g: BluetoothGatt, status: Int, newState: Int) {
            if (g === releaseGattPending && newState == BluetoothProfile.STATE_DISCONNECTED) { closeReleasedGatt(g); return }
            if (g !== gatt) { try { g.close() } catch (_: SecurityException) { }; return }
            if (status != BluetoothGatt.GATT_SUCCESS) {
                lastGattFailure = "conexão recusada, status $status"
                if (directConnectionFallback) { fallbackToScan(); return }
                connecting = false
                autoReconnectPending = true
                update(state.copy(searching = true, connected = false, message = "O Android encontrou o fone, mas o GATT falhou (status $status). Tentando novamente…"))
                closeGatt(); scheduleReconnect(); return
            }
            if (newState == BluetoothProfile.STATE_CONNECTED) {
                update(state.copy(searching = true, message = "Canal Bluetooth LE conectado • descobrindo serviços…"))
                try {
                    if (!g.discoverServices()) {
                        lastGattFailure = "discoverServices() foi recusado pelo Android"
                        if (directConnectionFallback) fallbackToScan()
                        else {
                            update(state.copy(searching = false, message = "O Android não iniciou a descoberta dos serviços BLE do fone"))
                            closeGatt()
                            scheduleReconnect()
                        }
                    }
                } catch (_: SecurityException) { update(state.copy(message = "Permissão Bluetooth necessária")) }
            } else if (newState == BluetoothProfile.STATE_DISCONNECTED) {
                if (isGattPaused()) { closeGatt(); update(state.copy(searching = false, connected = false, gattPaused = true, message = "Fone liberado para outro aparelho")); return }
                connecting = false
                if (directConnectionFallback) fallbackToScan()
                else {
                    autoReconnectPending = true
                    update(state.copy(searching = true, connected = false, message = "Reconectando os controles do QCY H3…"))
                    closeGatt()
                    scheduleReconnect()
                }
            }
        }

        override fun onServicesDiscovered(g: BluetoothGatt, status: Int) {
            if (g !== gatt) return
            if (status != BluetoothGatt.GATT_SUCCESS) {
                lastGattFailure = "descoberta de serviços, status $status"
                if (directConnectionFallback) fallbackToScan() else {
                    update(state.copy(searching = false, message = "A conexão GATT abriu, mas a descoberta de serviços falhou (status $status)"))
                    closeGatt(); scheduleReconnect()
                }
                return
            }
            // OpenQCY documents A001/1001 as the primary command service. Select a
            // service only when it actually contains a writable command characteristic;
            // some devices also expose A002 and it must not shadow A001.
            val serviceAndCharacteristic = listOf(SERVICE, LEGACY_SERVICE).firstNotNullOfOrNull { serviceUuid ->
                val candidate = g.getService(serviceUuid) ?: return@firstNotNullOfOrNull null
                val characteristic = listOf(WRITE, LEGACY_WRITE).firstNotNullOfOrNull { uuid ->
                    candidate.getCharacteristic(uuid)?.takeIf { ch ->
                        ch.properties and (BluetoothGattCharacteristic.PROPERTY_WRITE or BluetoothGattCharacteristic.PROPERTY_WRITE_NO_RESPONSE) != 0
                    }
                }
                characteristic?.let { candidate to it }
            }
            val service = serviceAndCharacteristic?.first ?: run {
                    val found = g.services.joinToString { it.uuid.toString() }.ifBlank { "nenhum serviço" }
                    lastGattFailure = "serviço/característica de comandos A001/1001 ou A002/0001 ausente; serviços recebidos: $found"
                    if (directConnectionFallback) fallbackToScan() else {
                        update(state.copy(searching = false, message = "GATT conectou, mas não encontrou um canal de comandos A001/1001 ou A002/0001 ($found)"))
                        closeGatt(); scheduleReconnect()
                    }
                    return
                }
            val commandCharacteristic = serviceAndCharacteristic.second
            writeCharacteristic = commandCharacteristic
            val notify = service.getCharacteristic(NOTIFY) ?: service.getCharacteristic(LEGACY_NOTIFY)
            if (notify == null) { ready(); return }
            try {
                if (!g.setCharacteristicNotification(notify, true)) {
                    ready()
                    return
                }
                val descriptor = notify.getDescriptor(CCCD)
                if (descriptor == null) { ready(); return }
                val notificationValue = BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE
                val started = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    g.writeDescriptor(descriptor, notificationValue) == BluetoothStatusCodes.SUCCESS
                } else {
                    @Suppress("DEPRECATION")
                    descriptor.value = notificationValue
                    @Suppress("DEPRECATION")
                    g.writeDescriptor(descriptor)
                }
                if (!started) {
                    ready()
                }
            } catch (_: SecurityException) { update(state.copy(message = "Permissão Bluetooth necessária")) }
        }

        override fun onDescriptorWrite(g: BluetoothGatt, descriptor: BluetoothGattDescriptor, status: Int) {
            if (g !== gatt) return
            ready()
        }

        @Suppress("DEPRECATION")
        override fun onCharacteristicChanged(g: BluetoothGatt, characteristic: BluetoothGattCharacteristic) {
            if (g !== gatt) return
            parseNotification(characteristic.value ?: return)
        }

        override fun onCharacteristicChanged(g: BluetoothGatt, characteristic: BluetoothGattCharacteristic, value: ByteArray) {
            if (g !== gatt) return
            parseNotification(value)
        }

        @Suppress("DEPRECATION")
        override fun onCharacteristicWrite(g: BluetoothGatt, characteristic: BluetoothGattCharacteristic, status: Int) {
            if (g !== gatt) return
            writing = false
            if (status == BluetoothGatt.GATT_SUCCESS) {
                pendingButtonMappingResult = null
                pendingWrite = null
                writeRetryCount = 0
                writeNext()
            } else {
                writeRetryCount++
                if (writeRetryCount <= 3) handler.postDelayed({ writeNext() }, 180)
                else {
                    pendingButtonMappingResult?.let { finishButtonMapping(it.first, it.second, false) }
                    pendingButtonMappingResult = null
                    pendingWrite = null
                    writeRetryCount = 0
                    update(state.copy(message = "O QCY H3 recusou um comando Bluetooth"))
                    handler.post { writeNext() }
                }
            }
        }
    }

    private fun ready() {
        handler.removeCallbacks(gattSetupTimeout)
        handler.removeCallbacks(reconnectRunnable)
        reconnectAttempts = 0
        lastGattFailure = null
        autoReconnectPending = false
        relaxedAdvertAddressMatch = false
        advertAddressMismatchCount = 0
        directConnectionFallback = false
        connecting = false
        update(state.copy(searching = false, connected = true, message = "Bluetooth conectado ao QCY H3"))
        requestItem(0x17)
        requestBattery()
        requestGameMode()
        requestButtonMappings()
        requestAutoPowerOff()
        applySavedButtonMappings()
        pendingDeviceName?.let { name ->
            pendingDeviceName = null
            handler.postDelayed({ sendDeviceName(name) }, 300)
        }
        handler.removeCallbacks(refreshDeviceState)
        handler.postDelayed(refreshDeviceState, DEVICE_STATE_REFRESH_INTERVAL_MS)
        pendingNoiseMode?.let { (mode, scene, strength) ->
            pendingNoiseMode = null
            handler.post { setNoiseMode(mode, scene, strength) }
        }
        pendingGameMode?.let { enabled ->
            pendingGameMode = null
            handler.postDelayed({ setGameMode(enabled) }, 250)
        }
    }

    fun setNoiseMode(mode: Int, scene: Int = 0, strength: Int = 0) {
        if (!state.connected) {
            if (autoReconnectPending || state.searching || state.audioConnected) {
                pendingNoiseMode = Triple(mode, scene, strength)
                val startConnection = !state.searching && !connecting
                update(state.copy(searching = state.searching || startConnection, message = "Comando ANC aguardando conexão BLE…"))
                if (startConnection) {
                    autoReconnectPending = false
                    connectKnownOrScan()
                }
            } else update(state.copy(message = "Conecte o QCY H3 para alterar o ANC"))
            return
        }
        val payload = byteArrayOf(0x17, 0x03, mode.toByte(), scene.toByte(), strength.toByte())
        sendCustom(payload)
        update(state.copy(message = "Comando enviado ao QCY H3"))
        handler.postDelayed({ if (state.connected) requestItem(0x17) }, 450)
    }

    /** JieLi RCSP attribute 5: 1 = normal, 2 = low-latency game mode. */
    fun setGameMode(enabled: Boolean) {
        if (!state.connected) {
            if (autoReconnectPending || state.searching || state.audioConnected) {
                pendingGameMode = enabled
                val startConnection = !state.searching && !connecting
                update(state.copy(searching = state.searching || startConnection, message = "Modo Gamer aguardando conexão BLE…"))
                if (startConnection) {
                    autoReconnectPending = false
                    connectKnownOrScan()
                }
            } else update(state.copy(message = "Conecte o QCY H3 para alterar o Modo Gamer"))
            return
        }
        sendRcsp(0xC0, byteArrayOf(2, 5, if (enabled) 2.toByte() else 1.toByte()))
        update(state.copy(message = "Comando do Modo Gamer enviado"))
        handler.postDelayed({ requestGameMode() }, 500)
    }

    /** QCY H3 timer command (custom TLV 0x14); zero disables it. */
    fun setAutoPowerOff(minutes: Int) {
        if (minutes !in 0..AUTO_POWER_OFF_MAX_MINUTES) return
        if (!AUTO_POWER_OFF_PROTOCOL_VERIFIED) {
            update(state.copy(message = "Comando de desligamento por inatividade não validado; nenhum comando enviado"))
            return
        }
        if (!state.connected) {
            update(state.copy(message = "Conecte o QCY H3 para alterar o desligamento por inatividade"))
            return
        }
        sendCustom(autoPowerOffSetPayload(minutes))
        update(state.copy(message = "Desligamento por inatividade enviado ao QCY H3"))
        handler.postDelayed({ if (state.connected) requestAutoPowerOff() }, 500)
    }

    fun readAutoPowerOff() {
        if (!AUTO_POWER_OFF_PROTOCOL_VERIFIED) {
            update(state.copy(message = "Leitura do desligamento por inatividade não validada"))
            return
        }
        if (state.connected) requestAutoPowerOff()
    }

    fun renameDevice(name: String) {
        val cleanName = name.trim()
        if (cleanName.isBlank() || cleanName.toByteArray(Charsets.UTF_8).size > 31) return
        if (!state.connected) {
            pendingDeviceName = cleanName
            update(state.copy(deviceName = cleanName, message = "Nome salvo; será enviado quando o Bluetooth conectar"))
            if (!state.searching && (state.audioConnected || autoReconnectPending)) connectKnownOrScan()
            return
        }
        sendDeviceName(cleanName)
    }

    private fun sendDeviceName(name: String) {
        val encoded = name.toByteArray(Charsets.UTF_8)
        sendRcsp(0xC0, byteArrayOf((encoded.size + 1).toByte(), 1) + encoded)
        update(state.copy(deviceName = name, message = "Nome enviado ao QCY H3"))
        // Read back JieLi attribute 1 after the write so the displayed device
        // name can be corrected to the value acknowledged by the headset.
        handler.postDelayed({
            if (state.connected) sendRcsp(0xC1, byteArrayOf(0, 0, 0, 2))
        }, 500)
    }

    /** Writes one H3 physical-button assignment using JieLi ADV key-settings attribute 2. */
    fun setButtonMapping(eventId: Int, action: Int) {
        if (!state.connected || eventId !in H3_BUTTON_EVENT_IDS || action !in H3_BUTTON_ACTIONS) return
        val key = (eventId shr 8) and 0xFF
        val gesture = eventId and 0xFF
        val jieliAction = if (action == 0) 0x7F else action
        val attemptId = nextButtonMappingAttemptId++
        pendingButtonMappingVerification[eventId] = action
        buttonMappingAttemptIds[eventId] = attemptId
        // SetADV attributes use an LTV record: length (type + value), type, value.
        // Attribute 2 stores a button event as key, gesture and action (3 value bytes).
        sendRcsp(0xC0, byteArrayOf(4, 2, key.toByte(), gesture.toByte(), jieliAction.toByte()), eventId to action)
        handler.postDelayed({ if (state.connected) requestButtonMappings() }, 450)
        handler.postDelayed({
            if (buttonMappingAttemptIds[eventId] == attemptId && pendingButtonMappingVerification[eventId] == action) {
                finishButtonMapping(eventId, action, false)
            }
        }, 2_500)
    }

    private fun finishButtonMapping(eventId: Int, action: Int, success: Boolean) {
        if (pendingButtonMappingVerification[eventId] != action) return
        pendingButtonMappingVerification.remove(eventId)
        buttonMappingAttemptIds.remove(eventId)
        onButtonMappingResult(eventId, action, success)
    }

    private fun applySavedButtonMappings() {
        val prefs = context.getSharedPreferences("sonicflow", Context.MODE_PRIVATE)
        prefs.all.forEach { (key, value) ->
            if (!key.startsWith(QCY_BUTTON_MAPPING_PREF_PREFIX)) return@forEach
            val eventId = key.removePrefix(QCY_BUTTON_MAPPING_PREF_PREFIX).toIntOrNull() ?: return@forEach
            val action = value as? Int ?: return@forEach
            if (eventId in H3_BUTTON_EVENT_IDS && action in H3_BUTTON_ACTIONS) setButtonMapping(eventId, action)
        }
    }

    private fun requestButtonMappings() = sendRcsp(0xC1, byteArrayOf(0, 0, 0, 4))

    private fun requestGameMode() = sendRcsp(0xC1, byteArrayOf(0, 0, 0, 0x20))

    private fun requestAutoPowerOff() = sendCustom(autoPowerOffReadPayload())

    private fun requestItem(item: Int) = sendCustom(byteArrayOf(0xFE.toByte(), 0x01, item.toByte()))

    /** H3 uses the older JieLi protocol: battery comes from attribute 0, not QCY item 2F. */
    private fun requestBattery() = sendRcsp(0xC1, byteArrayOf(0, 0, 0, 1))

    private fun sendCustom(itemPayload: ByteArray) {
        sendRcsp(0xFF, itemPayload)
    }

    private fun sendRcsp(opcode: Int, payload: ByteArray, buttonMapping: Pair<Int, Int>? = null) {
        val body = byteArrayOf((seq++ and 0xff).toByte()) + payload
        val frame = byteArrayOf(
            0xFE.toByte(), 0xDC.toByte(), 0xBA.toByte(), 0xC0.toByte(), opcode.toByte(),
            ((body.size shr 8) and 0xff).toByte(), (body.size and 0xff).toByte()
        ) + body + byteArrayOf(0xEF.toByte())
        if (buttonMapping != null) buttonMappingFrames[frame] = buttonMapping
        writeQueue.addLast(frame)
        writeNext()
    }

    private fun writeNext() {
        if (writing) return
        val characteristic = writeCharacteristic ?: return
        val currentGatt = gatt ?: return
        val frame = pendingWrite ?: writeQueue.pollFirst() ?: return
        if (pendingWrite == null) pendingButtonMappingResult = buttonMappingFrames.remove(frame)
        pendingWrite = frame
        try {
            val writeType = if (characteristic.properties and BluetoothGattCharacteristic.PROPERTY_WRITE != 0) {
                BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT
            } else if (characteristic.properties and BluetoothGattCharacteristic.PROPERTY_WRITE_NO_RESPONSE != 0) {
                BluetoothGattCharacteristic.WRITE_TYPE_NO_RESPONSE
            } else {
                pendingButtonMappingResult?.let { finishButtonMapping(it.first, it.second, false) }
                pendingButtonMappingResult = null
                pendingWrite = null
                update(state.copy(message = "O canal de comandos do QCY H3 não aceita escrita"))
                return
            }
            writing = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                currentGatt.writeCharacteristic(characteristic, frame, writeType) == BluetoothStatusCodes.SUCCESS
            } else {
                @Suppress("DEPRECATION")
                characteristic.writeType = writeType
                @Suppress("DEPRECATION")
                characteristic.setValue(frame) && currentGatt.writeCharacteristic(characteristic)
            }
            if (!writing) {
                writeRetryCount++
                if (writeRetryCount <= 3) handler.postDelayed({ writeNext() }, 180)
                else {
                    pendingButtonMappingResult?.let { finishButtonMapping(it.first, it.second, false) }
                    pendingButtonMappingResult = null
                    pendingWrite = null
                    writeRetryCount = 0
                    update(state.copy(message = "O canal BLE recusou um comando"))
                    handler.post { writeNext() }
                }
            }
        } catch (_: SecurityException) {
            pendingButtonMappingResult?.let { finishButtonMapping(it.first, it.second, false) }
            pendingButtonMappingResult = null
            writing = false
            pendingWrite = null
            writeRetryCount = 0
            update(state.copy(message = "Permissão de conexão Bluetooth necessária"))
        }
    }

    private fun parseNotification(data: ByteArray) {
        rcspBuffer += data
        while (true) {
            val start = (0..rcspBuffer.size - 3).firstOrNull {
                rcspBuffer[it] == 0xFE.toByte() && rcspBuffer[it + 1] == 0xDC.toByte() && rcspBuffer[it + 2] == 0xBA.toByte()
            }
            if (start == null) { rcspBuffer = rcspBuffer.takeLast(2).toByteArray(); return }
            if (start > 0) rcspBuffer = rcspBuffer.copyOfRange(start, rcspBuffer.size)
            if (rcspBuffer.size < 7) return
            val flags = rcspBuffer[3].toInt() and 0xFF
            val opcode = rcspBuffer[4].toInt() and 0xFF
            val length = ((rcspBuffer[5].toInt() and 0xFF) shl 8) or (rcspBuffer[6].toInt() and 0xFF)
            if (length > 4096) { rcspBuffer = rcspBuffer.copyOfRange(1, rcspBuffer.size); continue }
            val total = 8 + length
            if (rcspBuffer.size < total) return
            if (rcspBuffer[total - 1] != 0xEF.toByte()) { rcspBuffer = rcspBuffer.copyOfRange(1, rcspBuffer.size); continue }
            val params = rcspBuffer.copyOfRange(7, 7 + length)
            if (flags and 0x80 != 0) {
                if (flags and 0x40 != 0 && params.isNotEmpty()) sendRcspAnswer(opcode, params[0].toInt() and 0xFF)
                if (opcode == 0xFF && params.isNotEmpty()) parseQcyItems(params.copyOfRange(1, params.size))
            } else if (params.size >= 2 && params[0].toInt() == 0) {
                val payload = params.copyOfRange(2, params.size)
                when (opcode) {
                    0xFF -> parseQcyItems(payload)
                    0xC1 -> parseJieliAttributes(payload)
                }
            }
            rcspBuffer = rcspBuffer.copyOfRange(total, rcspBuffer.size)
        }
    }

    private fun sendRcspAnswer(opcode: Int, requestSequence: Int) {
        val params = byteArrayOf(0, requestSequence.toByte())
        val frame = byteArrayOf(0xFE.toByte(), 0xDC.toByte(), 0xBA.toByte(), 0, opcode.toByte(), 0, 2) + params + byteArrayOf(0xEF.toByte())
        writeQueue.addLast(frame)
        writeNext()
    }

    private fun parseQcyItems(bytes: ByteArray) {
        var at = if (bytes.size >= 2 && bytes[0] == 0xFF.toByte()) 2 else 0
        val limit = if (at == 2) minOf(bytes.size, 2 + (bytes[1].toInt() and 0xFF)) else bytes.size
        while (at + 2 <= limit) {
            val item = bytes[at].toInt() and 0xFF
            val size = bytes[at + 1].toInt() and 0xFF
            if (at + 2 + size > limit) break
            val value = bytes.copyOfRange(at + 2, at + 2 + size)
            if (item == 0x17 && value.size >= 3) {
                update(state.copy(ancMode = value[0].toInt() and 0xFF, ancScene = value[1].toInt() and 0xFF, ancStrength = value[2].toInt() and 0xFF))
            } else if (item == 0x14) {
                parseAutoPowerOffMinutes(value)?.let { minutes -> update(state.copy(autoPowerOffMinutes = minutes)) }
            } else if (item == 0x2F && value.isNotEmpty()) updateBattery(value[0])
            at += 2 + size
        }
    }

    private fun parseJieliAttributes(bytes: ByteArray) {
        var at = 0
        while (at + 2 <= bytes.size) {
            val length = bytes[at].toInt() and 0xFF
            if (length < 2 || at + 1 + length > bytes.size) break
            val type = bytes[at + 1].toInt() and 0xFF
            val value = bytes.copyOfRange(at + 2, at + 1 + length)
            if (type == 0 && value.isNotEmpty()) updateBattery(value[0])
            else if (type == 1 && value.isNotEmpty()) {
                val name = value.toString(Charsets.UTF_8).substringBefore('\u0000').trim()
                if (name.isNotEmpty()) update(state.copy(deviceName = name))
            }
            else if (type == 5 && value.isNotEmpty()) update(state.copy(gameMode = (value[0].toInt() and 0xFF) == 2))
            else if (type == 2 && value.size >= 3) {
                val mappings = state.buttonMappings.toMutableMap()
                var index = 0
                while (index + 2 < value.size) {
                    val key = value[index].toInt() and 0xFF
                    val gesture = value[index + 1].toInt() and 0xFF
                    val rawAction = value[index + 2].toInt() and 0xFF
                    val action = if (rawAction == 0x7F) 0 else rawAction
                    val eventId = (key shl 8) or gesture
                    if (eventId in H3_BUTTON_EVENT_IDS && action in H3_BUTTON_ACTIONS) mappings[eventId] = action
                    index += 3
                }
                pendingButtonMappingVerification.toMap().forEach { (eventId, expectedAction) ->
                    val confirmedAction = mappings[eventId]
                    if (confirmedAction != null) finishButtonMapping(eventId, expectedAction, confirmedAction == expectedAction)
                }
                update(state.copy(buttonMappings = mappings))
            }
            at += 1 + length
        }
    }

    private fun updateBattery(raw: Byte) {
        val value = raw.toInt() and 0xFF
        val battery = value and 0x7F
        if (battery in 0..100) update(state.copy(battery = battery, charging = value and 0x80 != 0))
    }

    fun close() {
        stopScan(null)
        if (monitoringConnections) {
            try { context.unregisterReceiver(connectionReceiver) } catch (_: IllegalArgumentException) { }
            monitoringConnections = false
        }
        val adapter = (context.getSystemService(Context.BLUETOOTH_SERVICE) as? android.bluetooth.BluetoothManager)?.adapter
        audioProfiles.keys.toList().forEach { profile ->
            try { adapter?.closeProfileProxy(profile, audioProfiles[profile]) } catch (_: Exception) { }
        }
        audioProfiles.clear()
        closeGatt()
    }

    private fun closeGatt() {
        handler.removeCallbacks(rssiPoll)
        if (state.rssiDbm != null) update(state.copy(rssiDbm = null))
        handler.removeCallbacks(refreshDeviceState)
        handler.removeCallbacks(gattSetupTimeout)
        val current = gatt
        try { current?.disconnect() } catch (_: SecurityException) { }
        try { current?.close() } catch (_: SecurityException) { }
        gatt = null; writeCharacteristic = null; writing = false; pendingWrite = null; pendingButtonMappingResult = null; writeRetryCount = 0; connecting = false; writeQueue.clear(); buttonMappingFrames.clear()
    }

    private fun hasPermission(permission: String) = ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED

    private var rcspBuffer = ByteArray(0)

    private data class QcyAdvert(val vendorId: Int, val classicAddress: String, val otherAddress: String, val left: Int?, val charging: Boolean) {
        fun matches(address: String) = classicAddress.equals(address, true) || otherAddress.equals(address, true)
    }

    private fun parseQcyAdvert(data: ByteArray): QcyAdvert? {
        if (data.size < 20) return null
        val d = if (data.size >= 24) data else data.copyOf(24)
        fun hex(index: Int) = (d[index].toInt() and 0xFF).toString(16).uppercase().padStart(2, '0')
        fun address(vararg indexes: Int) = indexes.joinToString(":") { hex(it) }
        val classic = address(12, 11, 13, 16, 15, 14)
        val otherRaw = address(19, 18, 20, 23, 22, 21)
        val other = otherRaw.takeIf { it != "00:00:00:00:00:00" } ?: classic
        val rawBattery = d[5].toInt() and 0xFF
        return QcyAdvert(
            vendorId = ((d[0].toInt() and 0xFF) shl 8) or (d[1].toInt() and 0xFF),
            classicAddress = classic, otherAddress = other,
            left = (rawBattery and 0x7F).takeIf { it in 1..100 }, charging = rawBattery and 0x80 != 0
        )
    }

    private companion object {
        val SERVICE: UUID = UUID.fromString("0000A001-0000-1000-8000-00805F9B34FB")
        val LEGACY_SERVICE: UUID = UUID.fromString("0000A002-0000-1000-8000-00805F9B34FB")
        val LEGACY_WRITE: UUID = UUID.fromString("00000001-0000-1000-8000-00805F9B34FB")
        val LEGACY_NOTIFY: UUID = UUID.fromString("00000002-0000-1000-8000-00805F9B34FB")
        val WRITE: UUID = UUID.fromString("00001001-0000-1000-8000-00805F9B34FB")
        val NOTIFY: UUID = UUID.fromString("00001002-0000-1000-8000-00805F9B34FB")
        val CCCD: UUID = UUID.fromString("00002902-0000-1000-8000-00805F9B34FB")
        const val DEVICE_STATE_REFRESH_INTERVAL_MS = 60_000L
        val H3_BUTTON_EVENT_IDS = setOf(0x0301, 0x0501, 0x0701, 0x0702, 0x0703, 0x0704)
        val H3_BUTTON_ACTIONS = setOf(0, 1, 2, 3, 4, 5, 6, 7, 11)
    }
}
