package com.sonicflow

import android.content.Intent
import android.annotation.SuppressLint
import android.media.AudioManager
import android.net.Uri
import android.os.Build
import android.os.SystemClock
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.provider.Settings
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.DirectionsWalk
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.text.DateFormat
import java.util.Date
import kotlinx.coroutines.delay
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import coil.compose.AsyncImage
import kotlin.math.hypot

@OptIn(ExperimentalMaterial3Api::class)
@SuppressLint("ObsoleteSdkInt", "UseKtx")
@Composable
internal fun FindHeadphoneScreen(
    modifier: Modifier = Modifier,
    scrollState: ScrollState,
    permissionRevision: Int,
    connected: Boolean,
    rssiDbm: Int?,
    rssiSampleTimestampMillis: Long,
    deviceName: String,
    initialNearby: Boolean,
    locationPermissionGranted: Boolean,
    locationPermissionDenied: Boolean,
    onBack: () -> Unit,
    onStartRssi: () -> Unit,
    onStopRssi: () -> Unit,
    onReconnect: () -> Unit,
    onRequestLocation: () -> Unit,
    onOpenAppSettings: () -> Unit,
    tx: (String) -> String
) {
    val context = LocalContext.current
    val audioManager = remember(context) { context.getSystemService(AudioManager::class.java) }
    var mediaInUse by remember { mutableStateOf(false) }
    var nearby by remember(connected) { mutableStateOf(initialNearby && connected) }
    var location by remember { mutableStateOf(LastHeadphoneLocationStore.read(context)) }
    val preferences = remember(context) { context.getSharedPreferences("sonicflow", android.content.Context.MODE_PRIVATE) }
    val tracker = remember { RssiProximityTracker() }
    var band by remember { mutableStateOf<ProximityBand?>(null) }
    var trend by remember { mutableStateOf(SignalTrend.START) }
    var average by remember { mutableIntStateOf(0) }
    var lastProcessedRssiTime by remember { mutableLongStateOf(0L) }
    val confirmationMachine = remember { FindConfirmationMachine() }
    var searchMode by remember { mutableStateOf(FindSearchMode.SEARCHING) }
    var soundSeconds by remember { mutableIntStateOf(0) }
    var soundPlaying by remember { mutableStateOf(false) }
    var soundLevel by rememberSaveable { mutableIntStateOf(preferences.getInt("find_sound_level", FindSoundLevel.MAXIMUM.preferenceValue)) }
    var soundWarningShown by remember { mutableStateOf(preferences.getBoolean("find_sound_warning_shown", false)) }
    var showSoundWarning by remember { mutableStateOf(false) }
    var soundStartError by remember { mutableStateOf(false) }
    var bluetoothOutputSelected by remember { mutableStateOf(false) }
    var confirmationPulseSent by remember { mutableStateOf(false) }
    var vibrate by rememberSaveable { mutableStateOf(preferences.getBoolean("find_vibrate", false)) }
    val reducedMotion = remember(context) {
        runCatching { Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f }.getOrDefault(false)
    }
    val vibrator = remember(context) { if (Build.VERSION.SDK_INT >= 31) context.getSystemService(VibratorManager::class.java)?.defaultVibrator else @Suppress("DEPRECATION") context.getSystemService(Vibrator::class.java) }
    val hasVibrator = remember(vibrator) { runCatching { vibrator?.hasVibrator() == true }.getOrDefault(false) }
    val beepPlayer = remember(context) { mutableStateOf<FindBeepPlayer?>(null) }
    var screenActive by remember { mutableStateOf(true) }
    DisposableEffect(Unit) { onDispose { onStopRssi(); beepPlayer.value?.stopAndRestore(); vibrator?.cancel() } }
    val activity = context as? androidx.activity.ComponentActivity
    DisposableEffect(activity) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_STOP -> { screenActive = false; soundPlaying = false; soundSeconds = 0; beepPlayer.value?.stopAndRestore(); vibrator?.cancel() }
                Lifecycle.Event.ON_START -> screenActive = true
                else -> Unit
            }
        }
        activity?.lifecycle?.addObserver(observer)
        onDispose { activity?.lifecycle?.removeObserver(observer) }
    }
    LaunchedEffect(screenActive, audioManager) {
        if (!screenActive) { mediaInUse = false; return@LaunchedEffect }
        while (true) {
            mediaInUse = runCatching {
                audioManager?.isMusicActive == true ||
                    audioManager?.mode == AudioManager.MODE_IN_CALL ||
                    audioManager?.mode == AudioManager.MODE_IN_COMMUNICATION ||
                    (Build.VERSION.SDK_INT >= 24 && audioManager?.activeRecordingConfigurations?.isNotEmpty() == true)
            }.getOrDefault(false)
            delay(400)
        }
    }
    LaunchedEffect(permissionRevision) { location = LastHeadphoneLocationStore.read(context) }
    LaunchedEffect(vibrate) { preferences.edit().putBoolean("find_vibrate", vibrate).apply() }
    LaunchedEffect(soundLevel) { preferences.edit().putInt("find_sound_level", soundLevel).apply() }
    LaunchedEffect(nearby, connected, searchMode == FindSearchMode.FOUND, screenActive, mediaInUse) {
        if (nearby && connected && searchMode != FindSearchMode.FOUND && screenActive && !mediaInUse) onStartRssi() else onStopRssi()
        if (mediaInUse) {
            tracker.reset(); band = null; trend = SignalTrend.START; average = 0; lastProcessedRssiTime = 0L
            confirmationMachine.reset(); searchMode = FindSearchMode.SEARCHING
            soundPlaying = false; soundSeconds = 0; beepPlayer.value?.stopAndRestore()
            vibrator?.cancel()
        }
        if (!connected) {
            soundSeconds = 0; soundPlaying = false; beepPlayer.value?.stopAndRestore(); nearby = false
            confirmationMachine.reset(); searchMode = FindSearchMode.SEARCHING
            repeat(20) {
                delay(500)
                LastHeadphoneLocationStore.read(context)?.let { saved -> location = saved; return@LaunchedEffect }
            }
        }
    }
    LaunchedEffect(rssiDbm, rssiSampleTimestampMillis, connected, mediaInUse) {
        if (mediaInUse) { tracker.reset(); band = null; trend = SignalTrend.START; average = 0; lastProcessedRssiTime = 0L; return@LaunchedEffect }
        if (!connected) { tracker.reset(); band = null; trend = SignalTrend.START; average = 0; lastProcessedRssiTime = 0L; return@LaunchedEffect }
        if (rssiDbm != null && rssiSampleTimestampMillis > lastProcessedRssiTime && tracker.add(rssiDbm)) {
            lastProcessedRssiTime = rssiSampleTimestampMillis
            average = tracker.average ?: rssiDbm
            band = tracker.band
            trend = tracker.trend
        }
    }
    val latestBand by rememberUpdatedState(band)
    val latestRssiTime by rememberUpdatedState(rssiSampleTimestampMillis)
    LaunchedEffect(nearby, connected, searchMode, mediaInUse) {
        if (!nearby || !connected || searchMode == FindSearchMode.FOUND || mediaInUse) {
            if (!nearby || !connected) { confirmationMachine.reset(); searchMode = FindSearchMode.SEARCHING }
            return@LaunchedEffect
        }
        while (true) {
            val snapshot = confirmationMachine.update(latestBand, latestRssiTime, SystemClock.elapsedRealtime())
            searchMode = snapshot.mode
            if (snapshot.mode == FindSearchMode.FOUND) break
            delay(100)
        }
    }
    LaunchedEffect(searchMode) {
        if (searchMode != FindSearchMode.FOUND) return@LaunchedEffect
        val effects = FindFoundEffects.ON_FOUND
        if (effects.stopSound) { soundPlaying = false; soundSeconds = 0; beepPlayer.value?.stopAndRestore() }
        if (effects.stopVibration) vibrator?.cancel()
        if (effects.stopRssi) onStopRssi()
    }
    val latestAverage by rememberUpdatedState(average)
    val latestTrend by rememberUpdatedState(trend)
    val latestSearchMode by rememberUpdatedState(searchMode)
    val latestVibrate by rememberUpdatedState(vibrate)
    LaunchedEffect(vibrate, connected, nearby, hasVibrator, searchMode == FindSearchMode.FOUND, screenActive, mediaInUse) {
        if (searchMode == FindSearchMode.FOUND) {
            vibrator?.cancel()
            if (!confirmationPulseSent) {
                confirmationPulseSent = true
                @Suppress("DEPRECATION")
                val hapticsEnabled = runCatching { Settings.System.getInt(context.contentResolver, Settings.System.HAPTIC_FEEDBACK_ENABLED, 1) == 1 }.getOrDefault(true)
                if (hasVibrator && hapticsEnabled) try { if (Build.VERSION.SDK_INT >= 26) vibrator?.vibrate(VibrationEffect.createOneShot(55, 110)) else @Suppress("DEPRECATION") vibrator?.vibrate(55) } catch (_: SecurityException) { }
            }
            return@LaunchedEffect
        }
        if (!vibrate || !connected || !nearby || !hasVibrator || !screenActive || mediaInUse) return@LaunchedEffect
        try {
            while (connected) {
                if (latestSearchMode == FindSearchMode.FOUND || !latestVibrate || !screenActive) break
                val now = SystemClock.elapsedRealtime()
                if (latestRssiTime <= 0L || now - latestRssiTime > 3_000L) { vibrator?.cancel(); delay(500); continue }
                val proximity = ((latestAverage + 100f) / 55f).coerceIn(0f, 1f)
                val amplitudeControl = Build.VERSION.SDK_INT >= 26 && runCatching { vibrator?.hasAmplitudeControl() == true }.getOrDefault(false)
                val pattern = adaptiveVibrationPattern(proximity, latestTrend, amplitudeControl)
                try {
                    if (Build.VERSION.SDK_INT >= 26) vibrator?.vibrate(VibrationEffect.createOneShot(pattern.durationMillis, pattern.amplitude))
                    else @Suppress("DEPRECATION") vibrator?.vibrate(pattern.durationMillis)
                } catch (_: SecurityException) { vibrate = false; break }
                delay(pattern.intervalMillis)
            }
        } finally { vibrator?.cancel() }
    }
    LaunchedEffect(soundPlaying, connected, nearby, searchMode == FindSearchMode.FOUND, screenActive, mediaInUse) {
        if (!soundPlaying || !connected || !nearby || searchMode == FindSearchMode.FOUND || !screenActive || mediaInUse) return@LaunchedEffect
        val player = FindBeepPlayer(context)
        if (!player.start(FindSoundLevel.from(soundLevel))) {
            soundStartError = true
            soundPlaying = false
            soundSeconds = 0
            return@LaunchedEffect
        }
        beepPlayer.value = player
        bluetoothOutputSelected = player.bluetoothOutputSelected
        player.onBluetoothRouteChanged = { bluetoothOutputSelected = it }
        player.onAudioFocusLost = { soundPlaying = false }
        var audioJob: Job? = null
        try {
            audioJob = launch(Dispatchers.IO) { player.writeLoop() }
            for (seconds in 30 downTo 1) {
                if (!player.isRunning || !soundPlaying) break
                soundSeconds = seconds
                delay(1_000)
            }
        } finally {
            withContext(NonCancellable + Dispatchers.IO) {
                player.stopAndRestore()
                audioJob?.cancelAndJoin()
            }
            beepPlayer.value = null
            soundPlaying = false
            soundSeconds = 0
        }
    }
    val isFound = searchMode == FindSearchMode.FOUND
    val isConfirming = searchMode == FindSearchMode.CONFIRMING
    val safeInsets = WindowInsets.safeDrawing.asPaddingValues()
    val backCircleAlpha by animateFloatAsState(if (scrollState.value > 0) 1f else 0f, tween(180), label = "findBackCircleVisibility")
    val bandLabel = when (band) {
        ProximityBand.VERY_NEAR -> "Muito perto"; ProximityBand.NEAR -> "Perto"; ProximityBand.FAR -> "Longe"; ProximityBand.VERY_FAR -> "Muito longe"; null -> "Ande para começar"
    }
    val bandColor = when (band) {
        ProximityBand.VERY_NEAR -> Color(0xFF2E7D32)
        ProximityBand.NEAR -> Color(0xFF00796B)
        ProximityBand.FAR -> Color(0xFF8A5700)
        ProximityBand.VERY_FAR, null -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    val bandTextColor = when (band) {
        ProximityBand.VERY_NEAR -> if (MaterialTheme.colorScheme.background.luminance() < .5f) Color(0xFF81C784) else bandColor
        ProximityBand.NEAR -> if (MaterialTheme.colorScheme.background.luminance() < .5f) Color(0xFF80CBC4) else bandColor
        ProximityBand.FAR -> if (MaterialTheme.colorScheme.background.luminance() < .5f) Color(0xFFFFCC80) else bandColor
        else -> bandColor
    }
    val trendLabel = when { isConfirming -> "Confirmando…"; trend == SignalTrend.WARMING -> "Esquentando"; trend == SignalTrend.COOLING -> "Esfriando"; else -> "Ande para começar" }
    val hint = when (band) {
        ProximityBand.VERY_NEAR -> "Quase lá. Fique aqui por um momento."
        ProximityBand.NEAR -> "Está chegando mais perto. Olhe ao redor."
        ProximityBand.FAR -> "O sinal está fraco. Verifique os cômodos próximos."
        else -> "Ande pelo ambiente e veja se o sinal aumenta."
    }
    val foundReveal = remember { Animatable(0f) }
    LaunchedEffect(isFound, screenActive, reducedMotion) {
        if (isFound) {
            if (reducedMotion) foundReveal.snapTo(1f)
            else if (screenActive) { foundReveal.snapTo(0f); foundReveal.animateTo(1f, tween(900)) }
        } else foundReveal.snapTo(0f)
    }
    BoxWithConstraints(modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        val maxDimensionPx = with(androidx.compose.ui.platform.LocalDensity.current) { hypot(maxWidth.toPx(), maxHeight.toPx()) }
        if (isFound) {
            Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background))
            Canvas(Modifier.fillMaxSize()) {
                val radius = (maxDimensionPx * foundReveal.value).coerceAtLeast(1f)
                drawCircle(brush = Brush.verticalGradient(listOf(Color(0xFF2E7D32), Color(0xFF1B5E20))), radius = radius, center = center)
            }
            FoundHeadphonesScreen(
                tx = tx, connected = connected, reducedMotion = reducedMotion, active = screenActive,
                onDone = onBack,
                onSearchAgain = {
                    soundPlaying = false; soundSeconds = 0; beepPlayer.value?.stopAndRestore()
                    tracker.reset(); band = null; trend = SignalTrend.START; average = 0; lastProcessedRssiTime = 0L
                    confirmationMachine.reset(); confirmationPulseSent = false; searchMode = FindSearchMode.SEARCHING
                }
            )
        } else {
            Column(
                Modifier.fillMaxSize().verticalScroll(scrollState).padding(horizontal = 20.dp)
                    .padding(top = safeInsets.calculateTopPadding() + 16.dp, bottom = safeInsets.calculateBottomPadding() + 24.dp),
                verticalArrangement = Arrangement.spacedBy(18.dp)
            ) {
                Spacer(Modifier.height(56.dp))
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(tx("Encontrar fone"), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
                    Text(tx(if (connected) "QCY H3 · conectado" else "QCY H3 · desconectado"), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                    listOf(false to "Mapa", true to "Por perto").forEachIndexed { index, option ->
                        SegmentedButton(selected = nearby == option.first, onClick = { nearby = option.first }, shape = SegmentedButtonDefaults.itemShape(index, 2), modifier = Modifier.expandOnPress()) { Text(tx(option.second), maxLines = 2) }
                    }
                }
                if (nearby) {
                    if (!connected) {
                        FindInfoCard(Icons.Rounded.BluetoothDisabled, tx("Conecte o fone para usar a busca por proximidade."))
                        FilledTonalButton(onClick = onReconnect, modifier = Modifier.expandOnPress().fillMaxWidth()) { Icon(Icons.Rounded.Refresh, null); Spacer(Modifier.width(8.dp)); Text(tx("Reconectar")) }
                    } else if (mediaInUse) {
                        FindInfoCard(Icons.Rounded.PauseCircle, tx("Busca pausada enquanto áudio ou microfone estiver em uso. Pause a mídia ou encerre a chamada para localizar o fone."))
                    } else {
                        val level = when (band) { ProximityBand.VERY_NEAR -> 1f; ProximityBand.NEAR -> .68f; ProximityBand.FAR -> .40f; ProximityBand.VERY_FAR -> .20f; null -> .08f }
                        val animatedLevel by animateFloatAsState(level, tween(if (reducedMotion) 0 else 500), label = "proximityRingLevel")
                        val description = tx("Sinal de proximidade: %1\$s, %2\$d dBm").format(tx(bandLabel), average)
                        val proximityTrackColor = MaterialTheme.colorScheme.surfaceVariant
                        Card(shape = RoundedCornerShape(28.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
                            Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 24.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(16.dp)) {
                                Box(Modifier.size(210.dp).semantics { contentDescription = description; liveRegion = androidx.compose.ui.semantics.LiveRegionMode.Polite }, contentAlignment = Alignment.Center) {
                                    Canvas(Modifier.fillMaxSize()) {
                                        val stroke = 10.dp.toPx()
                                        drawCircle(proximityTrackColor, style = Stroke(stroke))
                                        drawArc(bandColor, -90f, 360f * animatedLevel, false, style = Stroke(stroke, cap = StrokeCap.Round))
                                    }
                                    Box(Modifier.size(190.dp).clip(CircleShape).background(Color.White), contentAlignment = Alignment.Center) {
                                        AsyncImage(model = R.drawable.qcy_h3_photo, contentDescription = tx("QCY H3"), modifier = Modifier.fillMaxSize().clip(CircleShape), contentScale = ContentScale.Crop)
                                    }
                                }
                                Text(tx(bandLabel), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, color = bandTextColor, textAlign = TextAlign.Center)
                                Text(tx(hint), style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                ProximityTrendBadge(tx(trendLabel), trend, isConfirming)
                                if (rssiDbm == null) Text(tx("Sem sinal RSSI no momento. Aguarde ou reconecte o fone."), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
                            }
                        }
                        Text(tx("Tire o fone da orelha antes de tocar. Para sozinho em 30 s."), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Card(shape = RoundedCornerShape(20.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)) {
                            Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(tx("Volume do som"), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurface)
                                SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                                    listOf(FindSoundLevel.NORMAL to "Normal", FindSoundLevel.HIGH to "Alto", FindSoundLevel.MAXIMUM to "Máximo").forEachIndexed { index, item ->
                                        SegmentedButton(selected = FindSoundLevel.from(soundLevel) == item.first, onClick = { soundLevel = item.first.preferenceValue }, shape = SegmentedButtonDefaults.itemShape(index, 3), modifier = Modifier.expandOnPress()) { Text(tx(item.second), maxLines = 1) }
                                    }
                                }
                            }
                        }
                        Button(onClick = {
                            if (soundPlaying) { soundPlaying = false; soundSeconds = 0; beepPlayer.value?.stopAndRestore() }
                            else if (!soundWarningShown) showSoundWarning = true
                            else { soundStartError = false; soundSeconds = 30; soundPlaying = true }
                        }, modifier = Modifier.expandOnPress().fillMaxWidth()) {
                            Icon(if (soundPlaying) Icons.Rounded.Stop else Icons.AutoMirrored.Rounded.VolumeUp, null); Spacer(Modifier.width(8.dp)); Text(tx(if (soundPlaying) "Parar (%d s)".format(soundSeconds) else "Tocar som"))
                        }
                        if (soundPlaying && !bluetoothOutputSelected) Text(tx("O bipe está usando o celular; não há saída Bluetooth de áudio ativa."), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.tertiary)
                        if (soundStartError) Text(tx("O áudio não pôde ser iniciado."), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                        if (hasVibrator) Card(shape = RoundedCornerShape(20.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)) {
                            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Rounded.Vibration, null, tint = MaterialTheme.colorScheme.primary); Spacer(Modifier.width(12.dp)); Text(tx("Vibrar"), Modifier.weight(1f)); Switch(checked = vibrate, onCheckedChange = { vibrate = it })
                            }
                        }
                        Button(onClick = { confirmationMachine.markFound(); searchMode = FindSearchMode.FOUND }, modifier = Modifier.expandOnPress().fillMaxWidth()) { Text(tx("Já encontrei")) }
                    }
                } else {
                    if (location == null) {
                        FindInfoCard(Icons.Rounded.LocationOff, tx("O local é salvo quando o fone desconecta."))
                        if (!locationPermissionGranted) FilledTonalButton(onClick = onRequestLocation, modifier = Modifier.expandOnPress().fillMaxWidth()) { Icon(Icons.Rounded.LocationOn, null); Spacer(Modifier.width(8.dp)); Text(tx("Permitir localização")) }
                        if (locationPermissionDenied) TextButton(onClick = onOpenAppSettings, modifier = Modifier.expandOnPress().align(Alignment.CenterHorizontally)) { Text(tx("Abrir configurações")) }
                        if (!connected) FilledTonalButton(onClick = onReconnect, modifier = Modifier.expandOnPress().fillMaxWidth()) { Icon(Icons.Rounded.Refresh, null); Spacer(Modifier.width(8.dp)); Text(tx("Reconectar")) }
                    } else {
                        Card(shape = RoundedCornerShape(26.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
                            Column(Modifier.fillMaxWidth().padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                Box(Modifier.fillMaxWidth().height(230.dp).clip(RoundedCornerShape(20.dp)).background(MaterialTheme.colorScheme.surfaceVariant).semantics { contentDescription = tx("Abrir mapa da última localização") }, contentAlignment = Alignment.Center) {
                                    val mapRoad = MaterialTheme.colorScheme.surface.copy(alpha = .72f)
                                    Canvas(Modifier.fillMaxSize()) { for (i in 0..5) drawLine(mapRoad, androidx.compose.ui.geometry.Offset(0f, size.height * i / 5), androidx.compose.ui.geometry.Offset(size.width, size.height * (i + 1) / 6), 12.dp.toPx()) }
                                    Icon(Icons.Rounded.LocationOn, null, modifier = Modifier.size(52.dp), tint = MaterialTheme.colorScheme.primary)
                                }
                                Text(tx("Última localização"), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                                val elapsed = ((System.currentTimeMillis() - location!!.timestampMillis).coerceAtLeast(0) / 60_000L)
                                val ago = if (elapsed < 60) tx("%d min").format(elapsed.coerceAtLeast(1)) else tx("%d h").format(elapsed / 60)
                                Text(tx("Visto pela última vez há %s").format(ago), color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text(tx("Precisão aproximada: %s m").format(location!!.accuracyMeters.toInt()), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text(tx("Local salvo quando o fone desconectou. Não é em tempo real."), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text(DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(location!!.timestampMillis)), style = MaterialTheme.typography.labelMedium)
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(onClick = {
                                val uri = Uri.parse("geo:${location!!.latitude},${location!!.longitude}?q=${location!!.latitude},${location!!.longitude}(${Uri.encode(location!!.deviceName)})")
                                runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, uri)) }
                            }, modifier = Modifier.expandOnPress().weight(1f)) { Text(tx("Abrir no Maps")) }
                            FilledTonalButton(onClick = onReconnect, modifier = Modifier.expandOnPress().weight(1f)) { Text(tx("Reconectar")) }
                        }
                        OutlinedButton(onClick = { LastHeadphoneLocationStore.clear(context); location = null }, modifier = Modifier.expandOnPress().fillMaxWidth()) { Text(tx("Apagar localização salva")) }
                    }
                }
            }
            BackCircleButton(onClick = onBack, modifier = Modifier.align(Alignment.TopStart).padding(start = 16.dp, top = safeInsets.calculateTopPadding() + 24.dp), backgroundAlpha = backCircleAlpha)
        }
        if (showSoundWarning) {
            AlertDialog(
                onDismissRequest = { showSoundWarning = false },
                title = { Text(tx("Aviso de volume alto")) },
                text = { Text(tx("O som é alto. Tire o fone da orelha antes de tocar.")) },
                confirmButton = {
                    TextButton(onClick = {
                        showSoundWarning = false
                        soundWarningShown = true
                        preferences.edit().putBoolean("find_sound_warning_shown", true).apply()
                        soundStartError = false; soundSeconds = 30; soundPlaying = true
                    }, modifier = Modifier.expandOnPress()) { Text(tx("Tocar")) }
                },
                dismissButton = { TextButton(onClick = { showSoundWarning = false }, modifier = Modifier.expandOnPress()) { Text(tx("Cancelar")) } }
            )
        }
    }
}

@Composable
private fun FindInfoCard(icon: androidx.compose.ui.graphics.vector.ImageVector, message: String) {
    Card(shape = RoundedCornerShape(24.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
        Row(Modifier.fillMaxWidth().padding(20.dp), verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Icon(icon, null, tint = MaterialTheme.colorScheme.primary)
            Text(message, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun ProximityTrendBadge(label: String, trend: SignalTrend, confirming: Boolean) {
    val colors = MaterialTheme.colorScheme
    val (container, content, icon) = when {
        confirming -> Triple(Color(0xFFE8F5E9), Color(0xFF1B5E20), Icons.Rounded.TrackChanges)
        trend == SignalTrend.WARMING -> Triple(Color(0xFFFFE0B2), Color(0xFF6D3B00), Icons.Rounded.LocalFireDepartment)
        trend == SignalTrend.COOLING -> Triple(Color(0xFFE3F2FD), Color(0xFF174B70), Icons.Rounded.AcUnit)
        else -> Triple(colors.surfaceVariant, colors.onSurfaceVariant, Icons.AutoMirrored.Rounded.DirectionsWalk)
    }
    Surface(shape = CircleShape, color = container) {
        Row(Modifier.padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Icon(icon, contentDescription = null, tint = content, modifier = Modifier.size(18.dp))
            Text(label, style = MaterialTheme.typography.labelLarge, color = content)
        }
    }
}

@Composable
private fun FoundHeadphonesScreen(
    tx: (String) -> String,
    connected: Boolean,
    reducedMotion: Boolean,
    active: Boolean,
    onDone: () -> Unit,
    onSearchAgain: () -> Unit
) {
    val insets = WindowInsets.safeDrawing.asPaddingValues()
    var photoVisible by remember { mutableStateOf(reducedMotion) }
    var detailsVisible by remember { mutableStateOf(reducedMotion) }
    var buttonsVisible by remember { mutableStateOf(reducedMotion) }
    LaunchedEffect(active, reducedMotion) {
        if (reducedMotion) { photoVisible = true; detailsVisible = true; buttonsVisible = true }
        else if (active) {
            photoVisible = false; detailsVisible = false; buttonsVisible = false
            delay(150); photoVisible = true
            delay(150); detailsVisible = true
            delay(150); buttonsVisible = true
        }
    }
    val imageScale by animateFloatAsState(if (photoVisible) 1f else .82f, spring(dampingRatio = .68f, stiffness = Spring.StiffnessMediumLow), label = "foundHeadphonesImageScale")
    val checkScale by animateFloatAsState(if (photoVisible) 1f else 0f, spring(dampingRatio = .5f, stiffness = Spring.StiffnessMedium), label = "foundCheckScale")
    val detailsAlpha by animateFloatAsState(if (detailsVisible) 1f else 0f, tween(220), label = "foundDetailsAlpha")
    val buttonsAlpha by animateFloatAsState(if (buttonsVisible) 1f else 0f, tween(220), label = "foundButtonsAlpha")
    Column(
        Modifier.fillMaxSize().semantics {
            contentDescription = tx("Fone encontrado. O som e a vibração foram parados; a proximidade foi confirmada.")
            liveRegion = androidx.compose.ui.semantics.LiveRegionMode.Polite
        }.padding(start = 24.dp, end = 24.dp, top = insets.calculateTopPadding() + 12.dp, bottom = insets.calculateBottomPadding() + 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(48.dp).clip(CircleShape).background(Color.White.copy(alpha = .16f)).clickable(onClick = onDone), contentAlignment = Alignment.Center) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = tx("Voltar"), tint = Color.White)
            }
            Spacer(Modifier.width(14.dp))
            Column {
                Text(tx("Fone encontrado"), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = Color.White)
                Text(tx(if (connected) "QCY H3 · conectado" else "QCY H3 · desconectado"), style = MaterialTheme.typography.bodyMedium, color = Color.White.copy(alpha = .88f))
            }
        }
        Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
            Spacer(Modifier.height(20.dp))
            Box(Modifier.size(248.dp), contentAlignment = Alignment.Center) {
                if (!reducedMotion && active) FoundPulseRings()
                Box(Modifier.size(224.dp).graphicsLayer { scaleX = imageScale; scaleY = imageScale }.border(6.dp, Color.White, CircleShape).padding(6.dp).clip(CircleShape).background(Color.White), contentAlignment = Alignment.Center) {
                    AsyncImage(model = R.drawable.qcy_h3_photo, contentDescription = tx("QCY H3"), modifier = Modifier.fillMaxSize().clip(CircleShape), contentScale = ContentScale.Crop)
                }
                Box(Modifier.align(Alignment.BottomEnd).padding(5.dp).size(68.dp).graphicsLayer { scaleX = checkScale; scaleY = checkScale }.border(4.dp, Color(0xFF2E7D32), CircleShape).background(Color.White, CircleShape), contentAlignment = Alignment.Center) {
                    Icon(Icons.Rounded.Check, contentDescription = null, tint = Color(0xFF1B5E20), modifier = Modifier.size(40.dp))
                }
            }
            Spacer(Modifier.height(24.dp))
            Column(Modifier.graphicsLayer { alpha = detailsAlpha }, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(tx("Encontrado!"), style = MaterialTheme.typography.displaySmall, fontWeight = FontWeight.Bold, color = Color.White, textAlign = TextAlign.Center)
                Surface(shape = CircleShape, color = Color.White.copy(alpha = .18f)) {
                    Row(Modifier.padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Rounded.Check, null, tint = Color.White, modifier = Modifier.size(18.dp))
                        Text(tx("Som e vibração parados"), color = Color.White, style = MaterialTheme.typography.labelLarge)
                    }
                }
                Text(tx("Avisamos você com uma vibração."), style = MaterialTheme.typography.bodyLarge, color = Color.White.copy(alpha = .92f), textAlign = TextAlign.Center)
            }
            Spacer(Modifier.height(20.dp))
        }
        Column(Modifier.fillMaxWidth().graphicsLayer { alpha = buttonsAlpha }, verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Button(onClick = onDone, enabled = buttonsVisible, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp).expandOnPress(), colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Color(0xFF1B5E20))) { Text(tx("Concluir"), fontWeight = FontWeight.SemiBold) }
            OutlinedButton(onClick = onSearchAgain, enabled = buttonsVisible, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp).expandOnPress(), border = androidx.compose.foundation.BorderStroke(1.dp, Color.White.copy(alpha = .8f)), colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White)) { Text(tx("Procurar de novo"), fontWeight = FontWeight.SemiBold) }
        }
    }
}

@Composable
private fun FoundPulseRings() {
    val transition = rememberInfiniteTransition(label = "foundPhotoPulse")
    val progress by transition.animateFloat(0f, 1f, infiniteRepeatable(tween(1_600), RepeatMode.Restart), label = "foundPhotoPulseProgress")
    Canvas(Modifier.size(248.dp)) {
        val radius = size.minDimension * (.39f + .11f * progress)
        drawCircle(Color.White.copy(alpha = .38f * (1f - progress)), radius = radius, style = Stroke(2.dp.toPx()))
        val delayed = ((progress + .5f) % 1f)
        drawCircle(Color.White.copy(alpha = .30f * (1f - delayed)), radius = size.minDimension * (.39f + .11f * delayed), style = Stroke(2.dp.toPx()))
    }
}
