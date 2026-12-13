package com.sonicflow

import android.Manifest
import android.app.Activity
import android.content.IntentFilter
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.BackEventCompat
import androidx.activity.enableEdgeToEdge
import androidx.activity.compose.BackHandler
import androidx.activity.compose.PredictiveBackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeDown
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.automirrored.rounded.BluetoothSearching
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.platform.LocalDensity
import androidx.window.layout.FoldingFeature
import androidx.window.layout.WindowInfoTracker
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import android.content.pm.PackageManager
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.tween
import androidx.compose.runtime.saveable.rememberSaveable
import coil.compose.AsyncImage
import java.util.Locale
import kotlinx.coroutines.delay
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

private const val H3_WHITE_IMAGE = "https://www.qcy.com/cdn/shop/files/H3_-1.png?v=1779672583&width=800"

class MainActivity : ComponentActivity() {
    override fun onStart() {
        super.onStart()
        appIsVisible = true
        if (Build.VERSION.SDK_INT < 31 || ContextCompat.checkSelfPermission(this, Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED) {
            ContextCompat.startForegroundService(this, Intent(this, ConnectionPopupService::class.java).setAction(ConnectionPopupService.ACTION_ENSURE_CONNECTION))
        }
    }

    override fun onStop() {
        appIsVisible = false
        if (Build.VERSION.SDK_INT < 31 || ContextCompat.checkSelfPermission(this, Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED) {
            ContextCompat.startForegroundService(this, Intent(this, ConnectionPopupService::class.java).setAction(ConnectionPopupService.ACTION_REFRESH_LIVE_NOTIFICATION))
        }
        super.onStop()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        FindBeepPlayer.restoreDanglingVolume(this)
        enableEdgeToEdge()
        setContent {
            val systemDark = androidx.compose.foundation.isSystemInDarkTheme()
            val context = androidx.compose.ui.platform.LocalContext.current
            val colors = when {
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && systemDark -> dynamicDarkColorScheme(context)
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> dynamicLightColorScheme(context)
                systemDark -> darkColorScheme(primary = Color(0xFFD0BCFF), secondary = Color(0xFFCCC2DC))
                else -> lightColorScheme(primary = Color(0xFF6557B8), secondary = Color(0xFF6750A4))
            }
            MaterialTheme(colorScheme = colors) { SonicFlowHome() }
        }
    }

    override fun onResume() {
        super.onResume()
        val service = Intent(this, ConnectionPopupService::class.java)
        if (Build.VERSION.SDK_INT < 31 || ContextCompat.checkSelfPermission(this, Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED) {
            ContextCompat.startForegroundService(this, service)
        }
    }

    companion object {
        @Volatile var appIsVisible: Boolean = false
            private set
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun SonicFlowHome() {
    val context = LocalContext.current
    var bluetoothState by remember { mutableStateOf(QcyBleController.State()) }
    val equalizer = remember(context) { AndroidEqualizer(context) }
    DisposableEffect(equalizer) { onDispose { equalizer.close() } }
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var showHomeBackPreview by remember { mutableStateOf(false) }
    var showButtonsScreen by rememberSaveable { mutableStateOf(false) }
    var showFindHeadphoneScreen by rememberSaveable { mutableStateOf(false) }
    var showAutoPowerOffScreen by rememberSaveable { mutableStateOf(false) }
    var selectedPhysicalButton by rememberSaveable { mutableIntStateOf(7) }
    val screenScrollStates = remember {
        listOf(androidx.compose.foundation.ScrollState(0), androidx.compose.foundation.ScrollState(0), androidx.compose.foundation.ScrollState(0))
    }
    val pageScrollState = screenScrollStates[tab]
    val buttonsPageScrollState = rememberScrollState()
    val findPageScrollState = rememberScrollState()
    val autoPowerOffScrollState = rememberScrollState()
    val activeScrollState = when { showButtonsScreen -> buttonsPageScrollState; showFindHeadphoneScreen -> findPageScrollState; showAutoPowerOffScreen -> autoPowerOffScrollState; else -> pageScrollState }
    var navigationCollapsed by remember { mutableStateOf(false) }
    val navigationWidthFraction by animateFloatAsState(
        targetValue = if (navigationCollapsed) .66f else .80f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMedium),
        label = "bottomNavigationWidth"
    )
    LaunchedEffect(tab, showButtonsScreen, activeScrollState) {
        navigationCollapsed = activeScrollState.value > 0
        var previousScroll = activeScrollState.value
        snapshotFlow { activeScrollState.value }.collect { currentScroll ->
            if (currentScroll > previousScroll + 1) navigationCollapsed = true
            else if (currentScroll < previousScroll - 1) navigationCollapsed = false
            previousScroll = currentScroll
        }
    }
    val preferences = remember(context) { context.getSharedPreferences("sonicflow", android.content.Context.MODE_PRIVATE) }
    var autoReconnectEnabled by remember { mutableStateOf(preferences.getBoolean("qcy_auto_reconnect", true)) }
    val activityForWindow = context as? Activity
    val foldingFeatures by produceState(initialValue = emptyList<FoldingFeature>(), activityForWindow) {
        val activity = activityForWindow ?: return@produceState
        WindowInfoTracker.getOrCreate(activity).windowLayoutInfo(activity).collect { layoutInfo ->
            value = layoutInfo.displayFeatures.filterIsInstance<FoldingFeature>()
        }
    }
    var savedButtonMappings by remember { mutableStateOf(loadSavedButtonMappings(preferences)) }
    val snackbarHostState = remember { SnackbarHostState() }
    val snackbarScope = rememberCoroutineScope()
    var retryButtonMapping by remember { mutableStateOf<Pair<Int, Int>?>(null) }
    var popupEnabled by remember { mutableStateOf(preferences.getBoolean("connection_popup", true)) }
    var liveNotificationsEnabled by remember { mutableStateOf(preferences.getBoolean("live_notifications", false)) }
    var materialYouLiveColor by remember { mutableStateOf(preferences.getBoolean("live_notifications_material_you", false)) }
    var savedHeadphoneName by remember { mutableStateOf(preferences.getString("popup_display_name", "") ?: "") }
    var headphoneNameDraft by remember { mutableStateOf(savedHeadphoneName) }
    var headphoneNameOriginal by remember { mutableStateOf(savedHeadphoneName) }
    var headphoneNameMessage by remember { mutableStateOf("") }
    var themeStyle by rememberSaveable {
        mutableStateOf(ThemeStyle.fromPreference(preferences.getString("ui_theme_style", ThemeStyle.MATERIAL_YOU.preferenceValue)))
    }
    var oneUiToColorOs by rememberSaveable { mutableFloatStateOf(preferences.getFloat("ui_theme_blend", .5f)) }
    var chosenLanguage by remember { mutableStateOf(SonicLocale.selected(context)) }
    var showLanguagePicker by remember { mutableStateOf(false) }
    var showPermissions by remember { mutableStateOf(false) }
    var showHeadphoneNameSheet by remember { mutableStateOf(false) }
    var showAboutMe by remember { mutableStateOf(false) }
    var showFirmwareInfo by remember { mutableStateOf(false) }
    var showHeadphoneActions by remember { mutableStateOf(false) }
    var showDeviceManager by remember { mutableStateOf(false) }
    var showForgetConfirmation by remember { mutableStateOf(false) }
    val hasSavedHeadphone = remember(preferences) {
        !preferences.getString("qcy_device_address", null).isNullOrBlank() ||
            !preferences.getString("qcy_classic_address", null).isNullOrBlank()
    }
    var onboardingStage by rememberSaveable {
        mutableIntStateOf(if (!hasSavedHeadphone && !preferences.getBoolean("first_run_flow_completed", false)) 1 else 0)
    }
    var onboardingName by rememberSaveable { mutableStateOf(preferences.getString("popup_display_name", "") ?: "") }
    var showPairingScreen by rememberSaveable {
        mutableStateOf(
            !hasSavedHeadphone && preferences.getBoolean("first_run_flow_completed", false)
        )
    }
    var selectedAncStrength by rememberSaveable { mutableIntStateOf(2) }
    var permissionCheckRevision by remember { mutableIntStateOf(0) }
    var findLocationPermissionDenied by remember { mutableStateOf(false) }
    val permissionSettingsLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
        permissionCheckRevision++
        findLocationPermissionDenied = result[Manifest.permission.ACCESS_BACKGROUND_LOCATION] == false
    }
    DisposableEffect(context) {
        val activity = context as? MainActivity
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) permissionCheckRevision++
        }
        activity?.lifecycle?.addObserver(observer)
        onDispose { activity?.lifecycle?.removeObserver(observer) }
    }
    fun tx(value: String) = SonicLocale.text(context, value)
    val predictiveBackProgress = remember { Animatable(0f) }
    var buttonsBackDirection by remember { mutableFloatStateOf(1f) }
    val backFromButtons = {
        showButtonsScreen = false
    }
    val backFromFindHeadphone = { showFindHeadphoneScreen = false }
    val backFromAutoPowerOff = { showAutoPowerOffScreen = false }
    val canReturnFromPairing = !preferences.getString("qcy_device_address", null).isNullOrBlank() ||
        !preferences.getString("qcy_classic_address", null).isNullOrBlank()
    val backFromPairing = {
        if (canReturnFromPairing) {
            showPairingScreen = false
        }
    }
    val backFromTab = {
        tab = 0
        showHomeBackPreview = false
    }
    BackHandler(enabled = showButtonsScreen && Build.VERSION.SDK_INT < 33) { backFromButtons() }
    BackHandler(enabled = showFindHeadphoneScreen && Build.VERSION.SDK_INT < 33) { backFromFindHeadphone() }
    BackHandler(enabled = showAutoPowerOffScreen && Build.VERSION.SDK_INT < 33) { backFromAutoPowerOff() }
    BackHandler(enabled = showPairingScreen && Build.VERSION.SDK_INT < 33) { backFromPairing() }
    BackHandler(enabled = !showButtonsScreen && !showFindHeadphoneScreen && !showAutoPowerOffScreen && !showPairingScreen && tab != 0 && Build.VERSION.SDK_INT < 33) { backFromTab() }
    PredictiveBackHandler(enabled = (showButtonsScreen || showFindHeadphoneScreen || showAutoPowerOffScreen || (showPairingScreen && canReturnFromPairing) || (!showButtonsScreen && !showFindHeadphoneScreen && !showAutoPowerOffScreen && !showPairingScreen && tab != 0)) && Build.VERSION.SDK_INT >= 33) { progress ->
        try {
            progress.collect {
                buttonsBackDirection = if (it.swipeEdge == BackEventCompat.EDGE_RIGHT) -1f else 1f
                predictiveBackProgress.snapTo(it.progress)
                if (!showButtonsScreen && !showFindHeadphoneScreen && !showAutoPowerOffScreen && !showPairingScreen && tab != 0) showHomeBackPreview = true
            }
            when {
                showButtonsScreen -> backFromButtons()
                showFindHeadphoneScreen -> backFromFindHeadphone()
                showAutoPowerOffScreen -> backFromAutoPowerOff()
                showPairingScreen -> backFromPairing()
                else -> backFromTab()
            }
            predictiveBackProgress.snapTo(0f)
        } catch (cancelled: CancellationException) {
            snackbarScope.launch {
                predictiveBackProgress.animateTo(
                    targetValue = 0f,
                    animationSpec = spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMedium)
                )
                showHomeBackPreview = false
            }
            throw cancelled
        }
    }
    LaunchedEffect(bluetoothState.connected, bluetoothState.ancMode, bluetoothState.ancScene, bluetoothState.ancStrength) {
        if (bluetoothState.ancMode == 1 && bluetoothState.ancScene != 5) {
            selectedAncStrength = bluetoothState.ancStrength.coerceIn(0, 2)
        }
    }
    LaunchedEffect(themeStyle) { preferences.edit().putString("ui_theme_style", themeStyle.preferenceValue).apply() }
    LaunchedEffect(oneUiToColorOs) { preferences.edit().putFloat("ui_theme_blend", oneUiToColorOs).apply() }
    LaunchedEffect(popupEnabled) { preferences.edit().putBoolean("connection_popup", popupEnabled).apply() }
    DisposableEffect(context) {
        val stateReceiver = object : android.content.BroadcastReceiver() {
            override fun onReceive(c: android.content.Context?, intent: Intent?) {
                if (intent?.action == ConnectionPopupService.ACTION_BUTTON_MAPPING_RESULT) {
                    if (!intent.getBooleanExtra("success", false)) {
                        val mapping = intent.getIntExtra("eventId", -1) to intent.getIntExtra("action", -1)
                        retryButtonMapping = mapping
                        snackbarScope.launch {
                            val result = snackbarHostState.showSnackbar(
                                message = tx("Salvo no app. Não foi possível enviar ao fone."),
                                actionLabel = tx("Tentar de novo"),
                                withDismissAction = true
                            )
                            if (result == SnackbarResult.ActionPerformed && bluetoothState.connected) retryButtonMapping?.let { (eventId, action) ->
                                ContextCompat.startForegroundService(context, Intent(context, ConnectionPopupService::class.java)
                                    .setAction(ConnectionPopupService.ACTION_SET_BUTTON_MAPPING)
                                    .putExtra("eventId", eventId).putExtra("action", action))
                            }
                        }
                    }
                    return
                }
                if (intent?.action == ConnectionPopupService.ACTION_LOCATION_SAVED) {
                    permissionCheckRevision++
                    return
                }
                if (intent?.action != ConnectionPopupService.ACTION_STATE) return
                savedHeadphoneName = intent.getStringExtra("displayName").orEmpty()
                bluetoothState = QcyBleController.State(
                    searching = intent.getBooleanExtra("searching", false), connected = intent.getBooleanExtra("connected", false),
                    audioConnected = intent.getBooleanExtra("audioConnected", false),
                    message = intent.getStringExtra("message") ?: "Pronto para conectar",
                    battery = intent.getIntExtra("battery", -1).takeIf { it >= 0 }, charging = intent.getBooleanExtra("charging", false),
                    ancMode = intent.getIntExtra("ancMode", -1).takeIf { it >= 0 }, ancScene = intent.getIntExtra("ancScene", 3),
                    ancStrength = intent.getIntExtra("ancStrength", 2), deviceName = intent.getStringExtra("deviceName") ?: "QCY H3",
                    gameMode = intent.getIntExtra("gameMode", -1).takeIf { it >= 0 }?.let { it == 1 },
                    buttonMappings = intent.getIntArrayExtra("buttonMappings")?.toList()?.chunked(2)
                        ?.filter { it.size == 2 }?.associate { it[0] to it[1] }.orEmpty(),
                    autoPowerOffMinutes = intent.getIntExtra("autoPowerOffMinutes", -1).takeIf { it >= 0 },
                    rssiDbm = intent.getIntExtra("rssiDbm", Int.MIN_VALUE).takeIf { it != Int.MIN_VALUE },
                    rssiSampleTimestampMillis = intent.getLongExtra("rssiSampleTimestampMillis", 0L),
                    gattPaused = intent.getBooleanExtra("gattPaused", false)
                )
            }
        }
        val filter = IntentFilter().apply {
            addAction(ConnectionPopupService.ACTION_STATE)
            addAction(ConnectionPopupService.ACTION_BUTTON_MAPPING_RESULT)
            addAction(ConnectionPopupService.ACTION_LOCATION_SAVED)
        }
        ContextCompat.registerReceiver(context, stateReceiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
        val canReadBluetoothState = Build.VERSION.SDK_INT < 31 ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED
        if (canReadBluetoothState) {
            ContextCompat.startForegroundService(context, Intent(context, ConnectionPopupService::class.java).setAction(ConnectionPopupService.ACTION_GET_STATE))
        }
        onDispose { try { context.unregisterReceiver(stateReceiver) } catch (_: IllegalArgumentException) { } }
    }

    // On Android 12+, Nearby devices permissions are sufficient for BLE discovery
    // and connection. Location remains a separate, optional permission for the map.
    val permissions = if (Build.VERSION.SDK_INT >= 31) {
        arrayOf(Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.BLUETOOTH_CONNECT)
    } else arrayOf(Manifest.permission.ACCESS_FINE_LOCATION)
    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
        permissionCheckRevision++
        if (result.containsKey(Manifest.permission.ACCESS_FINE_LOCATION) || result.containsKey(Manifest.permission.ACCESS_COARSE_LOCATION)) {
            findLocationPermissionDenied = result[Manifest.permission.ACCESS_FINE_LOCATION] != true && result[Manifest.permission.ACCESS_COARSE_LOCATION] != true
        }
        if (result.values.all { it }) {
            val configured = !preferences.getString("qcy_device_address", null).isNullOrBlank() || !preferences.getString("qcy_classic_address", null).isNullOrBlank()
            if (configured) ContextCompat.startForegroundService(context, Intent(context, ConnectionPopupService::class.java).setAction(ConnectionPopupService.ACTION_SCAN))
            else showPairingScreen = true
        }
        else bluetoothState = bluetoothState.copy(message = tx("A ação foi salva no app. Permita o Bluetooth para enviá-la ao fone."))
    }
    val onboardingPermissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        permissionCheckRevision++
    }
    LaunchedEffect(Unit) {
        preferences.edit().putBoolean("auto_game_mode", false).apply()
        if (onboardingStage == 0) {
            if (permissions.all { ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED }) ContextCompat.startForegroundService(context, Intent(context, ConnectionPopupService::class.java))
            else permissionLauncher.launch(permissions)
        }
    }

    val themeTokens = rememberSonicThemeTokens(themeStyle, oneUiToColorOs, MaterialTheme.colorScheme)
    val themedShapes = MaterialTheme.shapes.copy(
        small = RoundedCornerShape(themeTokens.controlCornerRadius),
        medium = RoundedCornerShape(themeTokens.cardCornerRadius),
        large = RoundedCornerShape(themeTokens.cardCornerRadius)
    )
    MaterialTheme(colorScheme = MaterialTheme.colorScheme, typography = MaterialTheme.typography, shapes = themedShapes) {
    CompositionLocalProvider(LocalSonicThemeTokens provides themeTokens) {
    val surfaceColor = MaterialTheme.colorScheme.background
    BoxWithConstraints(Modifier.fillMaxSize().background(surfaceColor)) {
      val density = LocalDensity.current
      val windowWidthPx = with(density) { maxWidth.roundToPx() }
      val windowHeightPx = with(density) { maxHeight.roundToPx() }
      val fold = foldingFeatures.firstOrNull { it.isSeparating }
      val hingeClearancePx = with(density) { 12.dp.roundToPx() }
      var paneLeftPx = 0
      var paneTopPx = 0
      var paneWidthPx = windowWidthPx
      var paneHeightPx = windowHeightPx
      if (fold?.orientation == FoldingFeature.Orientation.VERTICAL) {
          val leftEnd = (fold.bounds.left - hingeClearancePx).coerceAtLeast(0)
          val rightStart = (fold.bounds.right + hingeClearancePx).coerceAtMost(windowWidthPx)
          val leftWidth = leftEnd
          val rightWidth = (windowWidthPx - rightStart).coerceAtLeast(0)
          if (rightWidth > leftWidth) { paneLeftPx = rightStart; paneWidthPx = rightWidth } else paneWidthPx = leftWidth
      } else if (fold?.orientation == FoldingFeature.Orientation.HORIZONTAL) {
          val topEnd = (fold.bounds.top - hingeClearancePx).coerceAtLeast(0)
          val bottomStart = (fold.bounds.bottom + hingeClearancePx).coerceAtMost(windowHeightPx)
          val topHeight = topEnd
          val bottomHeight = (windowHeightPx - bottomStart).coerceAtLeast(0)
          if (bottomHeight > topHeight) { paneTopPx = bottomStart; paneHeightPx = bottomHeight } else paneHeightPx = topHeight
      }
      val appPaneModifier = Modifier
          .offset(x = with(density) { paneLeftPx.toDp() }, y = with(density) { paneTopPx.toDp() })
          .size(with(density) { paneWidthPx.toDp() }, with(density) { paneHeightPx.toDp() })
      Column(appPaneModifier) {
        Box(Modifier.weight(1f).fillMaxWidth()) {
        AnimatedContent(
            targetState = if (showHomeBackPreview && tab != 0) 0 else tab,
            modifier = Modifier.fillMaxSize(),
            transitionSpec = {
                val enteringFrom = if (showHomeBackPreview) -buttonsBackDirection.toInt() else if (targetState > initialState) 1 else -1
                (slideInHorizontally(tween(220), initialOffsetX = { width -> width * enteringFrom }) + fadeIn(tween(160))) togetherWith
                    (slideOutHorizontally(tween(220), targetOffsetX = { width -> -width * enteringFrom }) + fadeOut(tween(180)))
            },
            label = "expressiveScreenTransition"
        ) { destination ->
        val destinationScrollState = screenScrollStates[destination]
        if (destination == 2) {
            Box(Modifier.fillMaxSize()) {
            Column(Modifier.align(Alignment.TopCenter).widthIn(max = 760.dp).fillMaxWidth().fillMaxHeight().verticalScroll(destinationScrollState).padding(horizontal = themeTokens.horizontalPadding).padding(top = WindowInsets.safeDrawing.asPaddingValues().calculateTopPadding()), verticalArrangement = Arrangement.spacedBy(themeTokens.sectionSpacing)) {
                ScreenHeader(tx("Ajustes"))
                Card(shape = RoundedCornerShape(themeTokens.cardCornerRadius), colors = CardDefaults.cardColors(containerColor = themeTokens.groupedSurface)) {
                    Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Column(Modifier.weight(1f)) {
                            Text(tx("Reconectar automaticamente"), fontWeight = FontWeight.SemiBold)
                            Text(tx("Conectar ao QCY H3 quando estiver disponível"), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Switch(checked = autoReconnectEnabled, onCheckedChange = { enabled ->
                            autoReconnectEnabled = enabled
                            preferences.edit().putBoolean("qcy_auto_reconnect", enabled).apply()
                            if (!bluetoothState.gattPaused) ContextCompat.startForegroundService(context,
                                Intent(context, ConnectionPopupService::class.java).setAction(ConnectionPopupService.ACTION_SET_AUTO_RECONNECT).putExtra("enabled", enabled))
                        })
                    }
                }
                Surface(
                    onClick = {
                        headphoneNameOriginal = savedHeadphoneName.ifBlank { bluetoothState.deviceName }
                        headphoneNameDraft = headphoneNameOriginal
                        showHeadphoneNameSheet = true
                    },
                    shape = RoundedCornerShape(themeTokens.cardCornerRadius),
                    color = themeTokens.groupedSurface
                ) {
                    Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Column(Modifier.weight(1f)) {
                            Text(tx("Nome do fone"), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                            Text(savedHeadphoneName.ifBlank { bluetoothState.deviceName }, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                        }
                        Icon(Icons.Rounded.Edit, contentDescription = tx("Editar nome"), tint = MaterialTheme.colorScheme.primary)
                    }
                }
                ThemeStyleSettings(
                    selectedStyle = themeStyle,
                    oneUiToColorOs = oneUiToColorOs,
                    onStyleSelected = { themeStyle = it },
                    onBlendChanged = { oneUiToColorOs = it },
                    tx = ::tx
                )
                Card(shape = RoundedCornerShape(themeTokens.cardCornerRadius), colors = CardDefaults.cardColors(containerColor = themeTokens.groupedSurface)) {
                    Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Icon(Icons.Rounded.Headphones, null, tint = MaterialTheme.colorScheme.primary)
                        Column(Modifier.weight(1f)) {
                            Text(tx("QCY H3"), fontWeight = FontWeight.SemiBold)
                            Text(tx("Remover as informações deste fone do SonicFlow."), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        TextButton(onClick = { showForgetConfirmation = true }, modifier = Modifier.expandOnPress()) { Text(tx("Esquecer"), color = MaterialTheme.colorScheme.error) }
                    }
                }
                Text(tx("Idioma"), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onBackground)
                Card(onClick = { showLanguagePicker = true }, modifier = Modifier.expandOnPress(), shape = RoundedCornerShape(themeTokens.cardCornerRadius), colors = CardDefaults.cardColors(containerColor = themeTokens.groupedSurface)) {
                    Row(Modifier.fillMaxWidth().padding(18.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Language, null, tint = MaterialTheme.colorScheme.primary); Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) { Text(tx("Idioma"), fontWeight = FontWeight.SemiBold); Text(SonicLocale.languages.first { it.id == chosenLanguage }.let { if (it.id == "system") tx("Idioma do sistema") else it.label }, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp) }
                        Icon(Icons.Rounded.ChevronRight, null)
                    }
                }
                Card(onClick = { showPermissions = true }, modifier = Modifier.expandOnPress(), shape = RoundedCornerShape(themeTokens.cardCornerRadius), colors = CardDefaults.cardColors(containerColor = themeTokens.groupedSurface)) {
                    Row(Modifier.fillMaxWidth().padding(18.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Security, null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.width(12.dp))
                        Text(tx("Permissões"), Modifier.weight(1f), fontWeight = FontWeight.SemiBold)
                        Icon(Icons.Rounded.ChevronRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                Card(onClick = { showFirmwareInfo = true }, modifier = Modifier.expandOnPress(), shape = RoundedCornerShape(themeTokens.cardCornerRadius), colors = CardDefaults.cardColors(containerColor = themeTokens.groupedSurface)) {
                    Row(Modifier.fillMaxWidth().padding(18.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.SystemUpdate, null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(tx("Atualização de firmware"), fontWeight = FontWeight.SemiBold)
                            Text(tx("Verificar e atualizar pelo app oficial QCY"), fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Icon(Icons.Rounded.ChevronRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                Card(onClick = { showAboutMe = true }, modifier = Modifier.expandOnPress(), shape = RoundedCornerShape(themeTokens.cardCornerRadius), colors = CardDefaults.cardColors(containerColor = themeTokens.groupedSurface)) {
                    Row(Modifier.fillMaxWidth().padding(18.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Person, null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.width(12.dp))
                        Text(tx("Sobre mim"), Modifier.weight(1f), fontWeight = FontWeight.SemiBold)
                        Icon(Icons.Rounded.ChevronRight, null)
                    }
                }
            }
            }
        } else if (destination == 1) {
            EqualizerScreen(equalizer, Modifier.fillMaxSize(), destinationScrollState)
        } else {
            Box(Modifier.fillMaxSize()) {
            Column(Modifier.align(Alignment.TopCenter).widthIn(max = 860.dp).fillMaxWidth().fillMaxHeight().verticalScroll(destinationScrollState).padding(horizontal = themeTokens.horizontalPadding).padding(top = WindowInsets.safeDrawing.asPaddingValues().calculateTopPadding()), verticalArrangement = Arrangement.spacedBy(themeTokens.sectionSpacing)) {
                ScreenHeader(tx("Meus fones")) {
                    Box {
                        Box(Modifier.size(48.dp).clickable { showHeadphoneActions = true }, contentAlignment = Alignment.Center) {
                            Surface(
                                modifier = Modifier.size(40.dp),
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                contentColor = MaterialTheme.colorScheme.onSurface
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(Icons.Rounded.Add, contentDescription = tx("Mais opções"), modifier = Modifier.size(24.dp))
                                }
                            }
                        }
                        DropdownMenu(expanded = showHeadphoneActions, onDismissRequest = { showHeadphoneActions = false }) {
                            DropdownMenuItem(
                                text = { Text(tx(if (bluetoothState.connected) "Reconectar" else "Conectar")) },
                                leadingIcon = { Icon(Icons.AutoMirrored.Rounded.BluetoothSearching, null) },
                                onClick = {
                                    showHeadphoneActions = false
                                    val configured = !preferences.getString("qcy_device_address", null).isNullOrBlank() || !preferences.getString("qcy_classic_address", null).isNullOrBlank()
                                    if (!configured) showPairingScreen = true
                                    else if (permissions.all { ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED }) ContextCompat.startForegroundService(context, Intent(context, ConnectionPopupService::class.java).setAction(ConnectionPopupService.ACTION_SCAN))
                                    else permissionLauncher.launch(permissions)
                                }
                            )
                            DropdownMenuItem(
                                text = { Text(tx("Adicionar fones e buds")) },
                                leadingIcon = { Icon(Icons.Rounded.Headphones, null) },
                                onClick = {
                                    showHeadphoneActions = false
                                    context.startActivity(Intent(Settings.ACTION_BLUETOOTH_SETTINGS))
                                }
                            )
                            DropdownMenuItem(
                                text = { Text(tx("Gerenciar seus aparelhos")) },
                                leadingIcon = { Icon(Icons.Rounded.Devices, null) },
                                onClick = { showHeadphoneActions = false; showDeviceManager = true }
                            )
                            DropdownMenuItem(
                                text = { Text(tx(if (bluetoothState.gattPaused) "Conectar aqui" else "Liberar fone")) },
                                leadingIcon = { Icon(if (bluetoothState.gattPaused) Icons.AutoMirrored.Rounded.BluetoothSearching else Icons.Rounded.BluetoothDisabled, null) },
                                onClick = {
                                    showHeadphoneActions = false
                                    val action = if (bluetoothState.gattPaused) ConnectionPopupService.ACTION_RESUME_GATT else ConnectionPopupService.ACTION_RELEASE_GATT
                                    if (action == ConnectionPopupService.ACTION_RELEASE_GATT) preferences.edit().putBoolean("qcy_gatt_paused", true).apply()
                                    if (action == ConnectionPopupService.ACTION_RESUME_GATT && permissions.any { ContextCompat.checkSelfPermission(context, it) != PackageManager.PERMISSION_GRANTED }) permissionLauncher.launch(permissions)
                                    else ContextCompat.startForegroundService(context, Intent(context, ConnectionPopupService::class.java).setAction(action))
                                }
                            )
                        }
                    }
                }
                if (bluetoothState.gattPaused) {
                    Card(shape = RoundedCornerShape(themeTokens.cardCornerRadius), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)) {
                        Row(Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(tx("Fone liberado para outro aparelho"), fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSecondaryContainer)
                                Text(tx("O Bluetooth e o áudio continuam ativos."), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSecondaryContainer)
                            }
                            TextButton(onClick = {
                                if (permissions.any { ContextCompat.checkSelfPermission(context, it) != PackageManager.PERMISSION_GRANTED }) permissionLauncher.launch(permissions)
                                else ContextCompat.startForegroundService(context, Intent(context, ConnectionPopupService::class.java).setAction(ConnectionPopupService.ACTION_RESUME_GATT))
                            }) { Text(tx("Conectar aqui")) }
                        }
                    }
                }
                Box(Modifier.fillMaxWidth().height(190.dp), contentAlignment = Alignment.Center) {
                    AsyncImage(
                        model = H3_WHITE_IMAGE,
                        contentDescription = "QCY H3 branco em vista 3D",
                        modifier = Modifier.size(168.dp).graphicsLayer { alpha = if (bluetoothState.connected) 1f else .58f },
                        contentScale = ContentScale.Fit,
                        colorFilter = if (bluetoothState.connected) null else androidx.compose.ui.graphics.ColorFilter.colorMatrix(androidx.compose.ui.graphics.ColorMatrix().apply { setToSaturation(0f) })
                    )
                    Surface(Modifier.align(Alignment.BottomCenter).padding(bottom = 2.dp), shape = RoundedCornerShape(50), color = themeTokens.groupedSurface) {
                        Row(Modifier.padding(horizontal = 10.dp, vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.Verified, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(14.dp))
                            Spacer(Modifier.width(5.dp))
                            Text("Hi-Res Audio", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(savedHeadphoneName.trim().ifBlank { "QCY H3" }, fontSize = 23.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onBackground)
                        Text(tx(when { bluetoothState.searching -> "Searching"; bluetoothState.connected -> "Conectado"; else -> "Desconectado" }), fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        if (!bluetoothState.connected && bluetoothState.message.isNotBlank()) Text(tx(bluetoothState.message), fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                BatteryIndicator(bluetoothState.battery, bluetoothState.connected, Modifier.fillMaxWidth().height(48.dp))
                Text(tx("Noise cancellation"), fontSize = 19.sp, fontWeight = FontWeight.Bold, color = if (bluetoothState.connected) MaterialTheme.colorScheme.onBackground else MaterialTheme.colorScheme.outline)
                Card(shape = RoundedCornerShape(themeTokens.cardCornerRadius), colors = CardDefaults.cardColors(containerColor = themeTokens.groupedSurface)) {
                    Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                        val selectedAncUiMode = if (bluetoothState.ancMode == 1 && bluetoothState.ancScene == 5) 4 else bluetoothState.ancMode
                        NoiseModeSelector(selectedAncUiMode, bluetoothState.connected) { selectedMode ->
                            when (selectedMode) {
                                2 -> sendMode(context, mode = 2, scene = 0, strength = 0)
                                3 -> sendMode(context, mode = 3, scene = 1, strength = 4)
                                4 -> sendMode(context, mode = 1, scene = 5, strength = 0)
                                1 -> sendMode(context, mode = 1, scene = 1, strength = 2)
                            }
                        }
                        if (bluetoothState.connected && bluetoothState.ancMode == 1 && bluetoothState.ancScene != 5) {
                            Text(tx("Intensidade do ANC"), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurface)
                            Slider(
                                value = selectedAncStrength.toFloat(),
                                onValueChange = { selectedAncStrength = it.toInt().coerceIn(0, 2) },
                                onValueChangeFinished = { sendMode(context, mode = 1, scene = 1, strength = selectedAncStrength) },
                                valueRange = 0f..2f,
                                steps = 1
                            )
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text(tx("Baixa"), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text(tx("Média"), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text(tx("Alta"), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                        Text(tx(if (bluetoothState.connected) "Os modos são enviados diretamente pelo Bluetooth LE." else "Conecte o fone para enviar comandos ANC."), fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                Card(shape = RoundedCornerShape(themeTokens.cardCornerRadius), colors = CardDefaults.cardColors(containerColor = themeTokens.groupedSurface)) {
                    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp)) {
                        Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.NotificationsActive, null, tint = MaterialTheme.colorScheme.primary)
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text(tx("Pop-up"), fontWeight = FontWeight.SemiBold)
                                Text(tx(if (Settings.canDrawOverlays(context)) "Sobre outros apps • parte inferior" else "Toque para permitir sobreposição"), fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Switch(checked = popupEnabled, onCheckedChange = { enabled ->
                                popupEnabled = enabled
                                preferences.edit().putBoolean("connection_popup", enabled).apply()
                                if (enabled) {
                                    if (!Settings.canDrawOverlays(context)) context.startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${context.packageName}")))
                                    if (permissions.all { ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED }) {
                                        ContextCompat.startForegroundService(context, Intent(context, ConnectionPopupService::class.java))
                                    }
                                }
                            })
                        }
                        HorizontalDivider(Modifier.padding(vertical = 4.dp), color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = .45f))
                        Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.SportsEsports, null, tint = MaterialTheme.colorScheme.primary)
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text(tx("Modo Gamer"), fontWeight = FontWeight.SemiBold)
                                Text(tx("Reduz a latência do áudio"), fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Switch(checked = bluetoothState.gameMode == true, enabled = bluetoothState.connected || bluetoothState.audioConnected, onCheckedChange = { enabled ->
                                ContextCompat.startForegroundService(context, Intent(context, ConnectionPopupService::class.java)
                                    .setAction(ConnectionPopupService.ACTION_SET_GAME_MODE).putExtra("enabled", enabled))
                            })
                        }
                    }
                }
                Card(onClick = { showFindHeadphoneScreen = true }, modifier = Modifier.expandOnPress(), shape = RoundedCornerShape(themeTokens.cardCornerRadius), colors = CardDefaults.cardColors(containerColor = themeTokens.groupedSurface)) {
                    Row(Modifier.fillMaxWidth().padding(18.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.LocationSearching, null, tint = MaterialTheme.colorScheme.primary); Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) { Text(tx("Encontrar fone"), fontWeight = FontWeight.SemiBold); Text(tx("Mapa e proximidade do QCY H3"), fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                        Icon(Icons.Rounded.ChevronRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                Card(onClick = { showAutoPowerOffScreen = true }, modifier = Modifier.expandOnPress(), shape = RoundedCornerShape(themeTokens.cardCornerRadius), colors = CardDefaults.cardColors(containerColor = themeTokens.groupedSurface)) {
                    Row(Modifier.fillMaxWidth().padding(18.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.PowerSettingsNew, null, tint = MaterialTheme.colorScheme.primary); Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) { Text(tx("Desligamento por inatividade"), fontWeight = FontWeight.SemiBold); Text(tx("Defina após quantos minutos sem uso o QCY H3 desligará."), fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                        Icon(Icons.Rounded.ChevronRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                Card(onClick = { tab = 1 }, modifier = Modifier.expandOnPress(), shape = RoundedCornerShape(themeTokens.cardCornerRadius), colors = CardDefaults.cardColors(containerColor = themeTokens.groupedSurface)) {
                    Row(Modifier.fillMaxWidth().padding(18.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Equalizer, null, tint = MaterialTheme.colorScheme.primary); Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) { Text(tx("Equalizador"), fontWeight = FontWeight.SemiBold); Text(tx("Ajuste o som"), fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                        Icon(Icons.Rounded.ChevronRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                Card(onClick = { showButtonsScreen = true; selectedPhysicalButton = 7 }, modifier = Modifier.expandOnPress(), shape = RoundedCornerShape(themeTokens.cardCornerRadius), colors = CardDefaults.cardColors(containerColor = themeTokens.groupedSurface)) {
                    Row(Modifier.fillMaxWidth().padding(18.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.TouchApp, null, tint = MaterialTheme.colorScheme.primary); Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) { Text(tx("Botões"), fontWeight = FontWeight.SemiBold); Text(tx("Personalize os botões do QCY H3"), fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                        Icon(Icons.Rounded.ChevronRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                Spacer(Modifier.height(4.dp))
            }
            if (showButtonsScreen) {
                val progress = predictiveBackProgress.value.coerceIn(0f, 1f)
                Box(
                    Modifier.fillMaxSize()
                        .predictiveBackLayer(progress, buttonsBackDirection)
                        .background(MaterialTheme.colorScheme.background)
                ) {
                    ButtonRemappingScreen(
                        mappings = bluetoothState.buttonMappings + savedButtonMappings,
                        connected = bluetoothState.connected,
                        selectedPhysicalButton = selectedPhysicalButton,
                        tx = ::tx,
                        onBack = backFromButtons,
                        scrollState = buttonsPageScrollState,
                        onSelectButton = { selectedPhysicalButton = it },
                        onSelectAction = { eventId, action ->
                            savedButtonMappings = savedButtonMappings + (eventId to action)
                            val stored = preferences.edit().putInt("${QCY_BUTTON_MAPPING_PREF_PREFIX}$eventId", action).commit()
                            if (stored && bluetoothState.connected && Build.VERSION.SDK_INT >= 31 && ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_CONNECT) != PackageManager.PERMISSION_GRANTED) {
                                permissionLauncher.launch(permissions)
                            } else if (stored && bluetoothState.connected) {
                                ContextCompat.startForegroundService(context, Intent(context, ConnectionPopupService::class.java)
                                    .setAction(ConnectionPopupService.ACTION_SET_BUTTON_MAPPING)
                                    .putExtra("eventId", eventId).putExtra("action", action))
                            }
                        }
                    )
                }
            }
            if (activeScrollState.maxValue > 0 && activeScrollState.value < activeScrollState.maxValue) {
                Box(
                    Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(96.dp)
                        .background(Brush.verticalGradient(
                            colors = listOf(Color.Transparent, surfaceColor.copy(alpha = .46f), surfaceColor.copy(alpha = .82f))
                        ))
                )
            }
        }
        }
        }
        }

        Row(
            Modifier.widthIn(max = 560.dp).fillMaxWidth(fraction = navigationWidthFraction).align(Alignment.CenterHorizontally).navigationBarsPadding()
                .padding(start = 8.dp, top = if (navigationCollapsed) 3.dp else 6.dp, end = 8.dp, bottom = if (navigationCollapsed) 4.dp else 8.dp)
                .clip(CircleShape).background(MaterialTheme.colorScheme.surfaceContainerLow).padding(5.dp).animateContentSize(tween(220)),
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            listOf(Icons.Rounded.Headphones to tx("Fones"), Icons.Rounded.Equalizer to tx("Som"), Icons.Rounded.Settings to tx("Ajustes")).forEachIndexed { index, item ->
                BottomNavPill(item.first, item.second, selected = tab == index, compact = navigationCollapsed, modifier = Modifier.weight(1f)) {
                    tab = index
                    if (index != 0) { showButtonsScreen = false; showFindHeadphoneScreen = false; showAutoPowerOffScreen = false }
                }
            }
        }
      }
      // Gradient protection sits at the actual system bars, over scrolling content,
      // and stays visible while content can scroll behind either edge.
      if (activeScrollState.value > 0) {
          Box(
              Modifier.align(Alignment.TopCenter).fillMaxWidth().height(112.dp)
                  .background(Brush.verticalGradient(
                      colors = listOf(surfaceColor.copy(alpha = .82f), surfaceColor.copy(alpha = .46f), Color.Transparent)
                  ))
          )
      }
      SnackbarHost(
          hostState = snackbarHostState,
          modifier = Modifier.align(Alignment.BottomCenter).padding(horizontal = 16.dp)
              .navigationBarsPadding().padding(bottom = 76.dp)
      )
      if (showPairingScreen) {
          val scanPermissionGranted = Build.VERSION.SDK_INT < 31 || ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_SCAN) == PackageManager.PERMISSION_GRANTED
          QcyPairingScreen(
              modifier = appPaneModifier.predictiveBackLayer(
                  progress = predictiveBackProgress.value.coerceIn(0f, 1f),
                  direction = buttonsBackDirection
              ),
              tx = ::tx,
              scanPermissionGranted = scanPermissionGranted,
              permissionRevision = permissionCheckRevision,
              canGoBack = !preferences.getString("qcy_device_address", null).isNullOrBlank() || !preferences.getString("qcy_classic_address", null).isNullOrBlank(),
              onRequestPermission = { permissionLauncher.launch(permissions) },
              onBack = {
                  val configured = !preferences.getString("qcy_device_address", null).isNullOrBlank() || !preferences.getString("qcy_classic_address", null).isNullOrBlank()
                  if (configured) backFromPairing()
              },
              onSelectDevice = { address ->
                  preferences.edit().putString("qcy_device_address", address)
                      .putBoolean("qcy_setup_complete", true).putBoolean("qcy_user_forgotten", false).apply()
                  showPairingScreen = false
                  if (onboardingStage == 3) onboardingStage = 4
                  ContextCompat.startForegroundService(context, Intent(context, ConnectionPopupService::class.java).setAction(ConnectionPopupService.ACTION_SCAN))
              }
          )
      }
      if (showFindHeadphoneScreen) {
          val locationGranted = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
              ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
          val backgroundLocationGranted = Build.VERSION.SDK_INT < 29 || ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_BACKGROUND_LOCATION) == PackageManager.PERMISSION_GRANTED
          FindHeadphoneScreen(
              modifier = appPaneModifier.predictiveBackLayer(predictiveBackProgress.value.coerceIn(0f, 1f), buttonsBackDirection),
              scrollState = findPageScrollState,
              permissionRevision = permissionCheckRevision,
              connected = bluetoothState.connected,
              rssiDbm = bluetoothState.rssiDbm,
              rssiSampleTimestampMillis = bluetoothState.rssiSampleTimestampMillis,
              deviceName = bluetoothState.deviceName,
              initialNearby = bluetoothState.connected,
              locationPermissionGranted = locationGranted && backgroundLocationGranted,
              locationPermissionDenied = findLocationPermissionDenied,
              onBack = backFromFindHeadphone,
              onStartRssi = { context.startService(Intent(context, ConnectionPopupService::class.java).setAction(ConnectionPopupService.ACTION_START_RSSI)) },
              onStopRssi = { context.startService(Intent(context, ConnectionPopupService::class.java).setAction(ConnectionPopupService.ACTION_STOP_RSSI)) },
              onReconnect = { ContextCompat.startForegroundService(context, Intent(context, ConnectionPopupService::class.java).setAction(ConnectionPopupService.ACTION_ENSURE_CONNECTION)) },
              onRequestLocation = {
                  if (!locationGranted) permissionLauncher.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
                  else if (Build.VERSION.SDK_INT >= 29 && ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_BACKGROUND_LOCATION) != PackageManager.PERMISSION_GRANTED) permissionSettingsLauncher.launch(arrayOf(Manifest.permission.ACCESS_BACKGROUND_LOCATION))
              },
              onOpenAppSettings = { context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${context.packageName}"))) },
              tx = ::tx
          )
      }
      if (showAutoPowerOffScreen) {
          AutoPowerOffScreen(
              modifier = appPaneModifier.predictiveBackLayer(predictiveBackProgress.value.coerceIn(0f, 1f), buttonsBackDirection),
              scrollState = autoPowerOffScrollState,
              connected = bluetoothState.connected,
              minutesOnDevice = bluetoothState.autoPowerOffMinutes,
              onBack = backFromAutoPowerOff,
              onRead = { ContextCompat.startForegroundService(context, Intent(context, ConnectionPopupService::class.java).setAction(ConnectionPopupService.ACTION_READ_AUTO_POWER_OFF)) },
              onApply = { minutes -> ContextCompat.startForegroundService(context, Intent(context, ConnectionPopupService::class.java)
                  .setAction(ConnectionPopupService.ACTION_SET_AUTO_POWER_OFF).putExtra("minutes", minutes)) },
              tx = ::tx
          )
      }
      if (onboardingStage != 0 && onboardingStage != 3) {
          FirstRunFlowScreen(
              modifier = appPaneModifier,
              stage = onboardingStage,
              name = onboardingName,
              onNameChange = { onboardingName = it },
              liveNotificationsEnabled = liveNotificationsEnabled,
              materialYouLiveColor = materialYouLiveColor,
              headphoneDisplayName = savedHeadphoneName.ifBlank { bluetoothState.deviceName },
              headphoneCurrentMode = when {
                  bluetoothState.ancMode == 1 && bluetoothState.ancScene == 5 -> tx("Adaptativo")
                  bluetoothState.ancMode == 1 -> tx("Cancelamento de ruído")
                  bluetoothState.ancMode == 3 -> tx("Transparência")
                  else -> tx("Desligado")
              },
              onLiveNotificationsChange = { enabled ->
                  liveNotificationsEnabled = enabled
                  preferences.edit().putBoolean("live_notifications", enabled).apply()
                  ContextCompat.startForegroundService(context, Intent(context, ConnectionPopupService::class.java).setAction(ConnectionPopupService.ACTION_REFRESH_LIVE_NOTIFICATION))
              },
              onMaterialYouLiveColorChange = { enabled ->
                  materialYouLiveColor = enabled
                  preferences.edit().putBoolean("live_notifications_material_you", enabled).apply()
                  ContextCompat.startForegroundService(context, Intent(context, ConnectionPopupService::class.java).setAction(ConnectionPopupService.ACTION_REFRESH_LIVE_NOTIFICATION))
              },
              tx = ::tx,
              onContinue = {
                  when (onboardingStage) {
                      1 -> onboardingStage = 2
                      2 -> { onboardingStage = 3; showPairingScreen = true }
                      in 4..8 -> onboardingStage++
                      9 -> {
                          if (onboardingName.isNotBlank()) {
                              preferences.edit().putString("popup_display_name", onboardingName.trim()).apply()
                              savedHeadphoneName = onboardingName.trim()
                              headphoneNameDraft = onboardingName.trim()
                              bluetoothState = bluetoothState.copy(deviceName = onboardingName.trim())
                          }
                          preferences.edit().putBoolean("first_run_flow_completed", true).apply()
                          onboardingStage = 0
                      }
                  }
              },
              onSkip = {
                  if (onboardingStage <= 2) { onboardingStage = 3; showPairingScreen = true }
                  else {
                      preferences.edit().putBoolean("first_run_flow_completed", true).apply()
                      onboardingStage = 0
                  }
              },
              onRequestPermissions = {
                  val requested = buildList {
                      if (Build.VERSION.SDK_INT >= 31) { add(Manifest.permission.BLUETOOTH_SCAN); add(Manifest.permission.BLUETOOTH_CONNECT) }
                      add(Manifest.permission.ACCESS_FINE_LOCATION)
                      if (Build.VERSION.SDK_INT >= 33) add(Manifest.permission.POST_NOTIFICATIONS)
                  }.toTypedArray()
                  onboardingPermissionLauncher.launch(requested)
              },
              onOpenOverlaySettings = {
                  context.startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${context.packageName}")))
              }
          )
      }
    }
    if (showFirmwareInfo) {
        AlertDialog(
            onDismissRequest = { showFirmwareInfo = false },
            title = { Text(tx("Atualização de firmware")) },
            text = { Text(tx("O firmware do QCY H3 é distribuído pelo app oficial QCY. Abra-o para verificar e instalar atualizações disponíveis.")) },
            confirmButton = {
                TextButton(onClick = {
                    showFirmwareInfo = false
                    val qcyIntent = context.packageManager.getLaunchIntentForPackage("com.qcymall.googleearphonesetup")
                    if (qcyIntent != null) context.startActivity(qcyIntent)
                    else {
                        val marketIntent = Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=com.qcymall.googleearphonesetup"))
                        try { context.startActivity(marketIntent) }
                        catch (_: android.content.ActivityNotFoundException) {
                            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://play.google.com/store/apps/details?id=com.qcymall.googleearphonesetup")))
                        }
                    }
                }, modifier = Modifier.expandOnPress()) { Text(tx("Abrir QCY")) }
            },
            dismissButton = { TextButton(onClick = { showFirmwareInfo = false }, modifier = Modifier.expandOnPress()) { Text(tx("Cancelar")) } }
        )
    }
    if (showLanguagePicker) {
        ModalBottomSheet(onDismissRequest = { showLanguagePicker = false }) {
            Column(Modifier.fillMaxWidth().padding(horizontal = themeTokens.horizontalPadding), verticalArrangement = Arrangement.spacedBy(themeTokens.sectionSpacing)) {
                Text(tx("Escolher idioma"), modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp), textAlign = TextAlign.Center, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                SonicLocale.languages.forEach { language ->
                    val label = if (language.id == "system") tx("Idioma do sistema") else language.label
                    Surface(modifier = Modifier.expandOnPress(), onClick = {
                        chosenLanguage = language.id
                        preferences.edit().putString("app_language", language.id).apply()
                        showLanguagePicker = false
                        ContextCompat.startForegroundService(context, Intent(context, ConnectionPopupService::class.java).setAction(ConnectionPopupService.ACTION_REFRESH_LIVE_NOTIFICATION))
                    }, shape = RoundedCornerShape(themeTokens.cardCornerRadius), color = if (chosenLanguage == language.id) MaterialTheme.colorScheme.secondaryContainer else themeTokens.groupedSurface) {
                        Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 18.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(label, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                            if (chosenLanguage == language.id) Icon(Icons.Rounded.Check, null, tint = MaterialTheme.colorScheme.onSecondaryContainer)
                        }
                    }
                }
                Spacer(Modifier.height(20.dp))
            }
        }
    }
    if (showPermissions) {
        val permissionRevision = permissionCheckRevision
        val bluetoothPermissions = buildList {
            if (Build.VERSION.SDK_INT >= 31) {
                add(Manifest.permission.BLUETOOTH_CONNECT)
                add(Manifest.permission.BLUETOOTH_SCAN)
            }
            add(Manifest.permission.ACCESS_FINE_LOCATION)
        }.toTypedArray()
        val bluetoothGranted = bluetoothPermissions.all { ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED }
        val notificationsGranted = Build.VERSION.SDK_INT < 33 || ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
        val audioGranted = ContextCompat.checkSelfPermission(context, Manifest.permission.MODIFY_AUDIO_SETTINGS) == PackageManager.PERMISSION_GRANTED
        @Suppress("UNUSED_VARIABLE") val observedPermissionRevision = permissionRevision
        ModalBottomSheet(onDismissRequest = { showPermissions = false }) {
            Column(
                Modifier.fillMaxWidth().heightIn(max = 720.dp).verticalScroll(rememberScrollState())
                    .padding(horizontal = themeTokens.horizontalPadding),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(tx("Permissões"), Modifier.fillMaxWidth().padding(vertical = 12.dp), textAlign = TextAlign.Center,
                    style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                PermissionRow(tx("Bluetooth e dispositivos próximos"), bluetoothGranted, tx("Concedida"), tx("Não concedida")) {
                    if (!bluetoothGranted) permissionSettingsLauncher.launch(bluetoothPermissions)
                    else context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${context.packageName}")))
                }
                PermissionRow(tx("Notificações"), notificationsGranted, tx("Concedida"), tx("Não concedida")) {
                    if (Build.VERSION.SDK_INT >= 33 && !notificationsGranted) permissionSettingsLauncher.launch(arrayOf(Manifest.permission.POST_NOTIFICATIONS))
                    else context.startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName))
                }
                Card(shape = RoundedCornerShape(themeTokens.cardCornerRadius), colors = CardDefaults.cardColors(containerColor = themeTokens.groupedSurface)) {
                    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
                        Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(tx("Live notifications"), fontWeight = FontWeight.SemiBold)
                                Text(tx("Controles ANC na Now Bar enquanto o fone estiver conectado"), fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Switch(checked = liveNotificationsEnabled, onCheckedChange = { enabled ->
                                liveNotificationsEnabled = enabled
                                preferences.edit().putBoolean("live_notifications", enabled).apply()
                                ContextCompat.startForegroundService(context, Intent(context, ConnectionPopupService::class.java).setAction(ConnectionPopupService.ACTION_REFRESH_LIVE_NOTIFICATION))
                            })
                        }
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = .45f))
                        Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(tx("Adaptar ao Material You"), fontWeight = FontWeight.Medium)
                                Text(tx("Usar a cor dinâmica do sistema na Now Bar"), fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Switch(checked = materialYouLiveColor, enabled = liveNotificationsEnabled, onCheckedChange = { enabled ->
                                materialYouLiveColor = enabled
                                preferences.edit().putBoolean("live_notifications_material_you", enabled).apply()
                                ContextCompat.startForegroundService(context, Intent(context, ConnectionPopupService::class.java).setAction(ConnectionPopupService.ACTION_REFRESH_LIVE_NOTIFICATION))
                            })
                        }
                        TextButton(
                            onClick = {
                                if (Build.VERSION.SDK_INT >= 36) {
                                    val intent = Intent(Settings.ACTION_APP_NOTIFICATION_PROMOTION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                                    try { context.startActivity(intent) }
                                    catch (_: android.content.ActivityNotFoundException) {
                                        context.startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName))
                                    }
                                } else {
                                    context.startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName))
                                }
                            }, modifier = Modifier.expandOnPress().align(Alignment.End)
                        ) { Text(tx("Abrir configurações")) }
                    }
                }
                PermissionRow(tx("Ajustar áudio"), audioGranted, tx("Concedida"), tx("Não concedida")) {
                    context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${context.packageName}")))
                }
                PermissionRow(tx("Acesso à internet e serviço em segundo plano"), true, tx("Concedida"), tx("Não concedida")) {
                    context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${context.packageName}")))
                }
                Spacer(Modifier.height(20.dp))
            }
        }
    }
    if (showHeadphoneNameSheet) {
        val focusRequester = remember { FocusRequester() }
        val keyboard = LocalSoftwareKeyboardController.current
        val trimmedName = headphoneNameDraft.trim()
        val nameBytes = trimmedName.toByteArray(Charsets.UTF_8).size
        val characterCount = headphoneNameDraft.codePointCount(0, headphoneNameDraft.length)
        val canSaveName = trimmedName.isNotEmpty() && nameBytes <= 31 && trimmedName != headphoneNameOriginal.trim()
        LaunchedEffect(Unit) {
            delay(250)
            focusRequester.requestFocus()
            keyboard?.show()
        }
        ModalBottomSheet(onDismissRequest = { showHeadphoneNameSheet = false }) {
            Column(
                Modifier.fillMaxWidth().imePadding().padding(horizontal = themeTokens.horizontalPadding).padding(bottom = 20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(tx("Nome do fone"), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                OutlinedTextField(
                    value = headphoneNameDraft,
                    onValueChange = { headphoneNameDraft = it; headphoneNameMessage = "" },
                    modifier = Modifier.fillMaxWidth().focusRequester(focusRequester),
                    singleLine = true,
                    label = { Text(tx("Nome exibido")) },
                    shape = RoundedCornerShape(themeTokens.controlCornerRadius),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    trailingIcon = {
                        if (headphoneNameDraft.isNotEmpty()) IconButton(onClick = { headphoneNameDraft = "" }, modifier = Modifier.expandOnPress()) {
                            Icon(Icons.Rounded.Close, contentDescription = tx("Limpar nome"))
                        }
                    },
                    supportingText = {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(tx("O nome será exibido no SonicFlow e enviado ao fone ao conectar."))
                            Text("$characterCount/31")
                        }
                    }
                )
                if (headphoneNameMessage.isNotBlank()) Text(headphoneNameMessage, color = MaterialTheme.colorScheme.error)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    OutlinedButton(onClick = { keyboard?.hide(); showHeadphoneNameSheet = false }, modifier = Modifier.expandOnPress().weight(1f)) { Text(tx("Cancelar")) }
                    Button(
                        onClick = {
                            val name = trimmedName
                            savedHeadphoneName = name
                            headphoneNameDraft = name
                            bluetoothState = bluetoothState.copy(deviceName = name)
                            preferences.edit().putString("popup_display_name", name).apply()
                            val canAccessBluetooth = Build.VERSION.SDK_INT < 31 ||
                                ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED
                            if (canAccessBluetooth) {
                                ContextCompat.startForegroundService(context, Intent(context, ConnectionPopupService::class.java)
                                    .setAction(ConnectionPopupService.ACTION_RENAME_DEVICE).putExtra("name", name))
                            }
                            keyboard?.hide()
                            showHeadphoneNameSheet = false
                            snackbarScope.launch {
                                snackbarHostState.showSnackbar(tx(if (bluetoothState.connected) "Nome enviado ao fone e salvo no SonicFlow." else "Nome salvo no SonicFlow; será enviado ao conectar o fone."))
                            }
                        },
                        enabled = canSaveName,
                        modifier = Modifier.expandOnPress().weight(1f)
                    ) { Text(tx("Salvar nome")) }
                }
            }
        }
    }
    if (showAboutMe) {
        ModalBottomSheet(onDismissRequest = { showAboutMe = false }) {
            Column(
                Modifier.fillMaxWidth().heightIn(max = 680.dp).verticalScroll(rememberScrollState()).padding(horizontal = themeTokens.horizontalPadding),
                verticalArrangement = Arrangement.spacedBy(themeTokens.sectionSpacing)
            ) {
                Text(tx("Sobre mim"), modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp), textAlign = TextAlign.Center, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                Text("Erivaldo Gelson da Rocha João", modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                Text(tx("Minhas redes sociais"), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 12.dp))
                AboutAction(Icons.Rounded.CameraAlt, "Instagram", "@erivaldo_gelson") {
                    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://www.instagram.com/erivaldo_gelson?vrfl=MWY5bWRqenNybnpzZg==")))
                }
                AboutAction(Icons.Rounded.AlternateEmail, "Threads", "@erivaldo_gelson") {
                    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://www.threads.com/@erivaldo_gelson")))
                }
                AboutAction(Icons.Rounded.Code, "GitHub", "Erivaldogelson") {
                    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/Erivaldogelson")))
                }
                Text(tx("Ajude a investir neste e em novos projetos"), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 14.dp))
                Text(tx("Toque nos dados para copiá-los."), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                DonationAction(Icons.Rounded.AccountBalanceWallet, tx("PIX • Brasil"), "Erivaldojelson8@gmail.com") { copyDonation(context, "PIX", "Erivaldojelson8@gmail.com") }
                DonationAction(Icons.Rounded.AccountBalance, tx("IBAN • Europa"), "LT973250031675568513") { copyDonation(context, "IBAN", "LT973250031675568513") }
                DonationAction(Icons.Rounded.Public, tx("SWIFT • Estados Unidos"), "REVOSGS2") { copyDonation(context, "SWIFT", "REVOSGS2") }
                Spacer(Modifier.height(24.dp))
            }
        }
    }
    if (showDeviceManager) {
        val devices = remember(showDeviceManager) {
            try {
                val adapter = (context.getSystemService(android.content.Context.BLUETOOTH_SERVICE) as? android.bluetooth.BluetoothManager)?.adapter
                adapter?.bondedDevices.orEmpty().filter { device ->
                    val name = try { device.name.orEmpty() } catch (_: SecurityException) { "" }
                    name.contains("qcy", true) || name.contains("h3", true)
                }
            } catch (_: SecurityException) { emptyList() }
        }
        AlertDialog(
            onDismissRequest = { showDeviceManager = false },
            title = { Text(tx("Gerenciar seus aparelhos")) },
            text = {
                Column(Modifier.heightIn(max = 360.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (devices.isEmpty()) {
                        Text(tx("Nenhum fone QCY pareado encontrado."), color = MaterialTheme.colorScheme.onSurfaceVariant)
                    } else {
                        Text(tx("Selecione um aparelho QCY pareado para gerenciar."), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        devices.forEach { device ->
                            val name = try { device.name.orEmpty().ifBlank { "QCY" } } catch (_: SecurityException) { "QCY" }
                            Surface(
                                onClick = {
                                    preferences.edit().putString("qcy_classic_address", device.address).remove("qcy_device_address")
                                        .putBoolean("qcy_setup_complete", true).putBoolean("qcy_user_forgotten", false).apply()
                                    showDeviceManager = false
                                    ContextCompat.startForegroundService(context, Intent(context, ConnectionPopupService::class.java)
                                        .setAction(ConnectionPopupService.ACTION_SELECT_DEVICE).putExtra("address", device.address))
                                },
                                shape = RoundedCornerShape(themeTokens.controlCornerRadius),
                                color = themeTokens.groupedSurface
                            ) {
                                Row(Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Rounded.Headphones, null, tint = MaterialTheme.colorScheme.primary)
                                    Spacer(Modifier.width(12.dp))
                                    Column(Modifier.weight(1f)) { Text(name, fontWeight = FontWeight.SemiBold); Text(tx("Toque para conectar e controlar"), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                                    Icon(Icons.Rounded.ChevronRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showDeviceManager = false; context.startActivity(Intent(Settings.ACTION_BLUETOOTH_SETTINGS)) }, modifier = Modifier.expandOnPress()) { Text(tx("Adicionar fones e buds")) } },
            dismissButton = { TextButton(onClick = { showDeviceManager = false }, modifier = Modifier.expandOnPress()) { Text(tx("Fechar")) } }
        )
    }
    if (showForgetConfirmation) {
        AlertDialog(
            onDismissRequest = { showForgetConfirmation = false },
            title = { Text(tx("Esquecer QCY H3?")) },
            text = { Text(tx("Isso apaga do SonicFlow o nome, as ações dos botões e os dados de conexão deste fone. O pareamento do Android continua salvo.")) },
            confirmButton = {
                TextButton(onClick = {
                    preferences.edit().apply {
                        preferences.all.keys.filter { it.startsWith("qcy_") || it.startsWith(QCY_BUTTON_MAPPING_PREF_PREFIX) || it == "popup_display_name" }
                            .forEach(::remove)
                        putBoolean("qcy_user_forgotten", true)
                        putBoolean("qcy_setup_complete", false)
                        putBoolean("auto_game_mode", false)
                    }.commit()
                    savedButtonMappings = emptyMap()
                    savedHeadphoneName = ""
                    headphoneNameDraft = ""
                    headphoneNameMessage = ""
                    bluetoothState = QcyBleController.State(deviceName = "QCY H3", message = tx("Nenhum QCY H3 configurado"))
                    showForgetConfirmation = false
                    showPairingScreen = true
                    ContextCompat.startForegroundService(context, Intent(context, ConnectionPopupService::class.java).setAction(ConnectionPopupService.ACTION_FORGET_DEVICE))
                }, modifier = Modifier.expandOnPress()) { Text(tx("Esquecer"), color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { showForgetConfirmation = false }, modifier = Modifier.expandOnPress()) { Text(tx("Cancelar")) } }
        )
    }
}
}
}

private data class QcyBleCandidate(val device: android.bluetooth.BluetoothDevice, val name: String)

private fun Modifier.predictiveBackLayer(progress: Float, direction: Float): Modifier = graphicsLayer {
    // Move the active screen toward the gesture edge to reveal the previous
    // screen from the side beneath it.
    translationX = direction * size.width * progress
    alpha = 1f - .08f * progress
}

@Composable
private fun FirstRunFlowScreen(
    modifier: Modifier = Modifier,
    stage: Int,
    name: String,
    onNameChange: (String) -> Unit,
    liveNotificationsEnabled: Boolean,
    materialYouLiveColor: Boolean,
    headphoneDisplayName: String,
    headphoneCurrentMode: String,
    onLiveNotificationsChange: (Boolean) -> Unit,
    onMaterialYouLiveColorChange: (Boolean) -> Unit,
    tx: (String) -> String,
    onContinue: () -> Unit,
    onSkip: () -> Unit,
    onRequestPermissions: () -> Unit,
    onOpenOverlaySettings: () -> Unit
) {
    val context = LocalContext.current
    val isDark = androidx.compose.foundation.isSystemInDarkTheme()
    val surface = MaterialTheme.colorScheme.background
    val featureIndex = stage - 3 // stage 4..9 => feature 1..6
    val title = when (stage) {
        1 -> "Bem-vindo ao SonicFlow"
        2 -> "Apoie este projeto"
        else -> listOf("Controle o cancelamento de ruído", "Veja o pop-up de conexão", "Permissões", "Ative o modo gamer", "Controle o ANC nas notificações ao vivo", "Escolha um nome divertido para seu fone").getOrElse(featureIndex - 1) { "SonicFlow" }
    }
    val description = when (stage) {
        1 -> "Conecte seu QCY H3 e personalize os controles de som em um só lugar."
        2 -> "Ajude a investir neste e em novos projetos. Toque em um dado para copiá-lo."
        else -> listOf(
            "Alterne entre Off, Transparência, Adaptive e Cancelamento de ruído.",
            "O pop-up mostra rapidamente quando o fone se conecta.",
            "Conceda acesso ao Bluetooth, às notificações e aos recursos do SonicFlow.",
            "Reduza a latência do áudio para jogar.",
            "Mude o modo ANC diretamente pela notificação ao vivo enquanto o fone estiver conectado.",
            "Dê ao QCY H3 um nome que combine com você."
        ).getOrElse(featureIndex - 1) { "" }
    }
    Box(modifier.background(surface)) {
        Column(
            Modifier.align(Alignment.TopCenter).widthIn(max = 620.dp).fillMaxWidth().fillMaxHeight().verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp).padding(top = WindowInsets.safeDrawing.asPaddingValues().calculateTopPadding() + 24.dp, bottom = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text("SONICFLOW", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary, letterSpacing = 2.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(18.dp))
            Text(tx(title), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onBackground)
            Spacer(Modifier.height(10.dp))
            Text(tx(description), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
            Spacer(Modifier.height(22.dp))
            if (stage == 2) {
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
                    Column(Modifier.fillMaxWidth().padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Erivaldo Gelson da Rocha João", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                        listOf("Instagram" to "@erivaldo_gelson", "Threads" to "@erivaldo_gelson", "GitHub" to "Erivaldogelson").forEach { (network, handle) ->
                            DonationAction(Icons.Rounded.ContentCopy, network, handle) { copyDonation(context, network, handle) }
                        }
                        HorizontalDivider(Modifier.padding(vertical = 4.dp))
                        Text(tx("Ajude a investir neste e em novos projetos"), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        Text(tx("Toque nos dados para copiá-los."), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        DonationAction(Icons.Rounded.AccountBalanceWallet, tx("PIX • Brasil"), "Erivaldojelson8@gmail.com") { copyDonation(context, "PIX", "Erivaldojelson8@gmail.com") }
                        DonationAction(Icons.Rounded.AccountBalance, tx("IBAN • Europa"), "LT973250031675568513") { copyDonation(context, "IBAN", "LT973250031675568513") }
                        DonationAction(Icons.Rounded.Public, tx("SWIFT • Estados Unidos"), "REVOSGS2") { copyDonation(context, "SWIFT", "REVOSGS2") }
                    }
                }
            } else if (stage == 1) {
                FirstRunIllustration(1, isDark, tx)
            } else {
                FirstRunIllustration(featureIndex, isDark, tx, headphoneDisplayName, headphoneCurrentMode, materialYouLiveColor)
                if (stage == 6) {
                    val bluetoothPermissions = if (Build.VERSION.SDK_INT >= 31) listOf(Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.BLUETOOTH_CONNECT) else listOf(Manifest.permission.ACCESS_FINE_LOCATION)
                    val allowed = bluetoothPermissions.all { ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED }
                    Text(if (allowed) tx("Bluetooth e dispositivos próximos • Permitido") else tx("Bluetooth e dispositivos próximos • Necessário"), modifier = Modifier.padding(top = 12.dp), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface)
                    Button(onClick = onRequestPermissions, modifier = Modifier.expandOnPress().fillMaxWidth().padding(top = 8.dp)) { Text(tx("Conceder permissões")) }
                    if (Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                        Text(tx("As notificações também serão solicitadas."), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)

                    if (!Settings.canDrawOverlays(context)) TextButton(onClick = onOpenOverlaySettings, modifier = Modifier.expandOnPress()) { Text(tx("Permitir pop-up sobre outros apps")) }
                }
                if (stage == 9) {
                    OutlinedTextField(value = name, onValueChange = onNameChange, modifier = Modifier.fillMaxWidth().padding(top = 16.dp), label = { Text(tx("Nome do fone")) }, singleLine = true)
                }
                if (stage == 8) {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(LocalSonicThemeTokens.current.cardCornerRadius),
                        colors = CardDefaults.cardColors(containerColor = LocalSonicThemeTokens.current.groupedSurface)
                    ) {
                        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
                            Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text(tx("Live notifications"), fontWeight = FontWeight.SemiBold)
                                    Text(tx("Controles ANC na Now Bar enquanto o fone estiver conectado"), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                Switch(checked = liveNotificationsEnabled, onCheckedChange = onLiveNotificationsChange)
                            }
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = .45f))
                            Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text(tx("Adaptar ao Material You"), fontWeight = FontWeight.Medium)
                                    Text(tx("Usar a cor dinâmica do sistema na Now Bar"), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                Switch(checked = materialYouLiveColor, enabled = liveNotificationsEnabled, onCheckedChange = onMaterialYouLiveColorChange)
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(24.dp))
            if (stage in 4..9) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    repeat(6) { index -> Box(Modifier.size(if (featureIndex == index + 1) 10.dp else 7.dp).clip(CircleShape).background(if (featureIndex == index + 1) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant)) }
                }
            }
            Spacer(Modifier.height(20.dp))
            Button(onClick = onContinue, modifier = Modifier.expandOnPress().fillMaxWidth().heightIn(min = 52.dp)) { Text(tx("Continuar")) }
            TextButton(onClick = onSkip, modifier = Modifier.expandOnPress().fillMaxWidth()) { Text(tx("Ignorar")) }
        }
    }
}
}

@Composable
private fun FirstRunIllustration(step: Int, dark: Boolean, tx: (String) -> String, headphoneName: String = "QCY H3", currentMode: String = "Off", materialYouColor: Boolean = false) {
    val primary = MaterialTheme.colorScheme.primary
    val container = MaterialTheme.colorScheme.secondaryContainer
    val onContainer = MaterialTheme.colorScheme.onSecondaryContainer
    if (step == 5) {
        Box(Modifier.fillMaxWidth().height(230.dp), contentAlignment = Alignment.Center) {
            Surface(
                Modifier.fillMaxWidth(.82f).height(190.dp),
                shape = RoundedCornerShape(30.dp),
                color = container,
                tonalElevation = 0.dp,
                shadowElevation = 0.dp
            ) {
                NowBarIllustration(headphoneName, currentMode, materialYouColor, tx, Modifier.fillMaxSize())
            }
        }
        return
    }
    val pulse by androidx.compose.animation.core.rememberInfiniteTransition(label = "onboardingIllustration").animateFloat(
        initialValue = .90f, targetValue = 1f,
        animationSpec = androidx.compose.animation.core.infiniteRepeatable(tween(900), repeatMode = androidx.compose.animation.core.RepeatMode.Reverse), label = "illustrationPulse"
    )
    Box(Modifier.fillMaxWidth().height(230.dp), contentAlignment = Alignment.Center) {
        Surface(Modifier.fillMaxWidth(.82f).height(190.dp).graphicsLayer { scaleX = pulse; scaleY = pulse }, shape = RoundedCornerShape(30.dp), color = container) {
            Column(Modifier.fillMaxSize().padding(18.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                when (step) {
                    1 -> {
                        WelcomeHeadphoneIllustration(Modifier.size(156.dp, 112.dp), tx)
                    }
                    2 -> {
                        Row(verticalAlignment = Alignment.CenterVertically) { Icon(Icons.Rounded.Headphones, null, tint = primary); Spacer(Modifier.width(8.dp)); Text("QCY H3 conectado", fontWeight = FontWeight.SemiBold, color = onContainer) }
                        Spacer(Modifier.height(14.dp)); Surface(shape = RoundedCornerShape(18.dp), color = MaterialTheme.colorScheme.surface) { Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) { Icon(Icons.Rounded.BluetoothConnected, null, tint = primary); Text("  SonicFlow", color = MaterialTheme.colorScheme.onSurface) } }
                    }
                    3 -> { Icon(Icons.Rounded.Security, null, modifier = Modifier.size(56.dp), tint = primary); Text("Bluetooth  •  Notificações", color = onContainer, fontWeight = FontWeight.Medium) }
                    4 -> { Icon(Icons.Rounded.SportsEsports, null, modifier = Modifier.size(64.dp), tint = primary); Text("Modo gamer", color = onContainer, fontWeight = FontWeight.SemiBold) }
                    5 -> { Icon(Icons.Rounded.NotificationsActive, null, modifier = Modifier.size(46.dp), tint = primary); Spacer(Modifier.height(8.dp)); Text("QCY H3  ·  ANC", color = onContainer, fontWeight = FontWeight.SemiBold); Row { listOf("Off", "Adaptive", "ANC").forEach { AssistChip(onClick = {}, label = { Text(it) }) } } }
                    else -> { Icon(Icons.Rounded.Edit, null, modifier = Modifier.size(46.dp), tint = primary); Text("Meu fone incrível", color = onContainer, fontWeight = FontWeight.SemiBold) }
                }
            }
        }
        if (step == 1 || step == 5) Icon(Icons.Rounded.AutoAwesome, null, Modifier.align(Alignment.TopEnd).padding(end = 20.dp, top = 10.dp).size(30.dp), tint = primary)
    }
}

@Composable
private fun WelcomeHeadphoneIllustration(modifier: Modifier = Modifier, tx: (String) -> String) {
    val primary = MaterialTheme.colorScheme.primary
    val earcup = MaterialTheme.colorScheme.tertiaryContainer
    val earcupEdge = MaterialTheme.colorScheme.onTertiaryContainer.copy(alpha = .42f)
    val cushion = MaterialTheme.colorScheme.surface
    Canvas(modifier.semantics { contentDescription = tx("Fone de ouvido inclinado emitindo ondas sonoras") }) {
        val scale = minOf(size.width / 180f, size.height / 140f)
        val ox = (size.width - 180f * scale) / 2f
        val oy = (size.height - 140f * scale) / 2f
        fun p(x: Float, y: Float) = Offset(ox + x * scale, oy + y * scale)
        fun rr(color: Color, x: Float, y: Float, w: Float, h: Float, r: Float, style: androidx.compose.ui.graphics.drawscope.DrawStyle = androidx.compose.ui.graphics.drawscope.Fill) {
            drawRoundRect(color, p(x, y), Size(w * scale, h * scale), CornerRadius(r * scale), style)
        }
        withTransform({ rotate(-18f, pivot = p(90f, 70f)) }) {
            val band = Path().apply {
                moveTo(p(34f, 91f).x, p(34f, 91f).y)
                cubicTo(p(35f, 22f).x, p(35f, 22f).y, p(128f, 16f).x, p(128f, 16f).y, p(145f, 87f).x, p(145f, 87f).y)
            }
            drawPath(band, primary, style = Stroke(width = 13f * scale, cap = StrokeCap.Round))
            rr(earcup.copy(alpha = .78f), 23f, 77f, 32f, 47f, 14f)
            rr(earcupEdge, 23f, 77f, 32f, 47f, 14f, Stroke(2f * scale))
            rr(earcup, 121f, 74f, 47f, 62f, 17f)
            rr(earcupEdge, 121f, 74f, 47f, 62f, 17f, Stroke(2f * scale))
            rr(cushion.copy(alpha = .88f), 130f, 82f, 30f, 46f, 12f)
            rr(primary.copy(alpha = .34f), 120f, 79f, 5f, 51f, 2.5f)
        }
        // Sound waves leave the visible earcup on its right side.
        drawArc(primary.copy(alpha = .75f), -55f, 110f, false, p(151f, 45f), Size(35f * scale, 52f * scale), style = Stroke(3f * scale, cap = StrokeCap.Round))
        drawArc(primary.copy(alpha = .38f), -55f, 110f, false, p(160f, 34f), Size(48f * scale, 74f * scale), style = Stroke(2.5f * scale, cap = StrokeCap.Round))
    }
}

@Composable
private fun PairingHint(tx: (String) -> String) {
    val context = LocalContext.current
    val motionDisabled = remember(context) {
        try { Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f } catch (_: Exception) { false }
    }
    val infinite = androidx.compose.animation.core.rememberInfiniteTransition(label = "pairingHintCycle")
    val cycle by infinite.animateFloat(0f, 1f, androidx.compose.animation.core.infiniteRepeatable(tween(5_000, easing = androidx.compose.animation.core.LinearEasing)), label = "pairingHintCycleProgress")
    val progress = if (motionDisabled) 1f else cycle
    val arrow by infinite.animateFloat(0f, 1f, androidx.compose.animation.core.infiniteRepeatable(tween(1_000, easing = androidx.compose.animation.core.FastOutSlowInEasing), repeatMode = androidx.compose.animation.core.RepeatMode.Reverse), label = "pairArrow")
    val phase = if (motionDisabled) 0f else cycle
    val buttonScale = if (!motionDisabled && phase in .15f.. .60f) .93f else 1f
    val pulsePhase = if (motionDisabled) 1f else (cycle * 5_000f % 1_300f) / 1_300f
    val ledOn = motionDisabled || phase >= .92f || (phase >= .60f && ((phase - .60f) / .32f * 6f).toInt() % 2 == 1)
    val barProgress = if (motionDisabled) 1f else ((phase - .08f) / .52f).coerceIn(0f, 1f)
    val themeText = MaterialTheme.colorScheme.onSurface
    val trackColor = MaterialTheme.colorScheme.surfaceVariant
    val accent = Color(0xFF378ADD)
    Column(
        Modifier.fillMaxWidth().aspectRatio(380f / 330f).semantics(mergeDescendants = true) {
            role = Role.Image
            contentDescription = tx("Ilustração animada: segure o botão de ligar do QCY H3 até o LED piscar em azul.")
        }, horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(tx("Segure o botão de ligar"), style = MaterialTheme.typography.titleSmall, color = themeText, fontWeight = FontWeight.SemiBold)
        Canvas(Modifier.weight(1f).fillMaxWidth()) {
            val unit = minOf(size.width / 380f, size.height / 260f)
            val ox = (size.width - 380f * unit) / 2f
            val oy = (size.height - 260f * unit) / 2f
            fun p(x: Float, y: Float) = Offset(ox + x * unit, oy + y * unit)
            fun rect(x: Float, y: Float, w: Float, h: Float) = androidx.compose.ui.geometry.Rect(ox+x*unit, oy+y*unit, ox+(x+w)*unit, oy+(y+h)*unit)
            fun rr(color: Color, x: Float, y: Float, w: Float, h: Float, radius: Float, style: androidx.compose.ui.graphics.drawscope.DrawStyle = androidx.compose.ui.graphics.drawscope.Fill) {
                drawRoundRect(color, topLeft = p(x, y), size = Size(w * unit, h * unit), cornerRadius = CornerRadius(radius * unit), style = style)
            }
            val shell = Color(0xFFEDE4D3); val edge = Color(0xFFCFC3AC); val hardware = Color(0xFFB8AD9A)
            rr(shell, 46f, 64f, 288f, 126f, 52f)
            rr(edge, 46f, 64f, 288f, 126f, 52f, Stroke(2.dp.toPx()))
            // Raised housing and ear cushion, side profile.
            rr(Color(0xFFE4D9C5), 78f, 46f, 134f, 35f, 17f)
            rr(edge, 78f, 46f, 134f, 35f, 17f, Stroke(2.dp.toPx()))
            drawCircle(hardware, 13f*unit, p(283f, 119f)); drawCircle(Color(0xFFE9E1D3), 8f*unit, p(283f, 119f))
            // Volume rocker + / −.
            rr(hardware, 220f, 82f, 49f, 42f, 13f)
            drawLine(Color.White, p(232f, 103f), p(243f, 103f), 2.dp.toPx()); drawLine(Color.White, p(237.5f, 97.5f), p(237.5f, 108.5f), 2.dp.toPx())
            drawLine(Color.White, p(250f, 103f), p(261f, 103f), 2.dp.toPx())
            // P2 and USB-C openings along the lower edge.
            rr(Color(0xFF766F63), 125f, 178f, 34f, 7f, 4f)
            rr(Color(0xFF766F63), 184f, 176f, 29f, 11f, 5f)
            drawCircle(if (ledOn) accent else Color(0xFF9FAAB3), 5f*unit, p(177f, 56f))
            val center = p(101f, 62f)
            if (!motionDisabled) drawCircle(accent.copy(alpha = (1f-pulsePhase)*.65f), 15f*unit + pulsePhase*20f*unit, center, style = Stroke(width = 2.dp.toPx()))
            rr(accent.copy(alpha=.22f), 80f, 42f, 43f, 31f, 11f, Stroke(2.dp.toPx()))
            rr(accent, 83f, 45f, 37f, 24f, 9f)
            // Tiny downward arrow aimed at the power pill, with 1 s bobbing.
            val bob = if (motionDisabled) 0f else arrow*9f
            val path = Path().apply { moveTo(p(101f, 15f + bob).x, p(101f, 15f + bob).y); lineTo(p(101f, 37f + bob).x, p(101f, 37f + bob).y); lineTo(p(95f, 30f + bob).x, p(95f, 30f + bob).y); moveTo(p(101f, 37f + bob).x, p(101f, 37f + bob).y); lineTo(p(107f, 30f + bob).x, p(107f, 30f + bob).y) }
            drawPath(path, accent, style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round, join = androidx.compose.ui.graphics.StrokeJoin.Round))
            val scale = unit
            val bar = rect(68f, 218f, 244f, 12f)
            rr(trackColor, 68f, 218f, 244f, 12f, 6f)
            rr(accent, 68f, 218f, 244f*barProgress, 12f, 6f)
        }
        Text(tx("Segure até a luz piscar em azul"), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
    }
}

@Composable
private fun QcyPairingScreen(
    modifier: Modifier = Modifier,
    tx: (String) -> String,
    scanPermissionGranted: Boolean,
    permissionRevision: Int,
    canGoBack: Boolean,
    onRequestPermission: () -> Unit,
    onBack: () -> Unit,
    onSelectDevice: (String) -> Unit
) {
    val context = LocalContext.current
    var scanAttempt by remember { mutableIntStateOf(0) }
    var candidates by remember { mutableStateOf<List<QcyBleCandidate>>(emptyList()) }
    var scanFailed by remember { mutableStateOf(false) }
    var scanTimedOut by remember { mutableStateOf(false) }
    DisposableEffect(scanAttempt, scanPermissionGranted, permissionRevision) {
        candidates = emptyList()
        scanTimedOut = false
        scanFailed = false
        val adapter = (context.getSystemService(android.content.Context.BLUETOOTH_SERVICE) as? android.bluetooth.BluetoothManager)?.adapter
        val scanner = adapter?.bluetoothLeScanner
        val callback = object : android.bluetooth.le.ScanCallback() {
            override fun onScanResult(callbackType: Int, result: android.bluetooth.le.ScanResult) {
                val record = result.scanRecord
                val advertisedName = record?.deviceName.orEmpty()
                val deviceName = try { result.device.name.orEmpty() } catch (_: SecurityException) { "" }
                val name = advertisedName.ifBlank { deviceName }
                val h3Name = name.contains("QCY H3", ignoreCase = true) || name.contains("H3-APP", ignoreCase = true)
                val productData = record?.getManufacturerSpecificData(0x521C)
                val h3Product = productData != null && productData.size >= 2 &&
                    (productData[0].toInt() and 0xFF) == 0x41 && (productData[1].toInt() and 0xFF) == 0x73
                if (!h3Name && !h3Product) return
                val candidate = QcyBleCandidate(result.device, name.ifBlank { "QCY H3" })
                android.os.Handler(android.os.Looper.getMainLooper()).post {
                    candidates = (candidates.filterNot { it.device.address == candidate.device.address } + candidate)
                    scanTimedOut = false
                }
            }

            override fun onScanFailed(errorCode: Int) {
                scanFailed = true
            }
        }
        if (scanPermissionGranted && scanner != null) {
            try {
                scanner.startScan(
                    null,
                    android.bluetooth.le.ScanSettings.Builder().setScanMode(android.bluetooth.le.ScanSettings.SCAN_MODE_LOW_LATENCY).build(),
                    callback
                )
            } catch (_: SecurityException) { scanFailed = true }
        }
        onDispose { try { scanner?.stopScan(callback) } catch (_: SecurityException) { } }
    }
    LaunchedEffect(scanAttempt, scanPermissionGranted, permissionRevision) {
        if (scanPermissionGranted) {
            kotlinx.coroutines.delay(12_000)
            if (candidates.isEmpty()) scanTimedOut = true
        }
    }
    Box(modifier.background(MaterialTheme.colorScheme.background)) {
        Column(
            Modifier.align(Alignment.TopCenter).widthIn(max = 560.dp).fillMaxWidth().fillMaxHeight().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp)
                .padding(top = WindowInsets.safeDrawing.asPaddingValues().calculateTopPadding() + 64.dp, bottom = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Row(Modifier.fillMaxWidth().height(52.dp), verticalAlignment = Alignment.CenterVertically) {
                Spacer(Modifier.size(48.dp))
                Text(tx("Emparelhar QCY H3"), Modifier.weight(1f), textAlign = TextAlign.Center, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onBackground)
                Spacer(Modifier.size(48.dp))
            }
            Spacer(Modifier.height(8.dp))
            PairingHint(tx)
            Text(tx("Segure o botão de ligar por 3 a 5 segundos até a luz piscar em azul. Depois, selecione o fone na lista."), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface, textAlign = TextAlign.Center)
            Spacer(Modifier.height(14.dp))
            Text(
                tx(when {
                    !scanPermissionGranted -> "Permissão Bluetooth necessária para procurar o QCY H3."
                    candidates.isNotEmpty() -> "QCY H3 encontrado"
                    scanFailed -> "Não foi possível iniciar a busca Bluetooth."
                    scanTimedOut -> "Ainda não encontrei o QCY H3."
                    else -> "Procurando QCY H3 por Bluetooth LE…"
                }),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.Center,
                color = MaterialTheme.colorScheme.onBackground
            )
            Spacer(Modifier.height(18.dp))
            if (candidates.isNotEmpty()) {
                Column(Modifier.fillMaxWidth().heightIn(max = 200.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    candidates.forEach { candidate ->
                        Surface(
                            onClick = { onSelectDevice(candidate.device.address) },
                            shape = RoundedCornerShape(LocalSonicThemeTokens.current.controlCornerRadius),
                            color = MaterialTheme.colorScheme.secondaryContainer
                        ) {
                            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Rounded.Headphones, null, tint = MaterialTheme.colorScheme.onSecondaryContainer)
                                Spacer(Modifier.width(12.dp))
                                Text(candidate.name, Modifier.weight(1f), color = MaterialTheme.colorScheme.onSecondaryContainer, fontWeight = FontWeight.SemiBold)
                                Icon(Icons.Rounded.ChevronRight, null, tint = MaterialTheme.colorScheme.onSecondaryContainer)
                            }
                        }
                    }
                }
            } else if (!scanPermissionGranted) {
                Button(onClick = onRequestPermission, modifier = Modifier.expandOnPress()) { Text(tx("Permitir Bluetooth")) }
            } else if (scanTimedOut || scanFailed) {
                OutlinedButton(onClick = { scanAttempt++ }, modifier = Modifier.expandOnPress()) { Text(tx("Buscar novamente")) }
            } else {
                CircularProgressIndicator(modifier = Modifier.size(30.dp), strokeWidth = 3.dp)
            }
            Spacer(Modifier.weight(.65f))
        }
        if (canGoBack) BackCircleButton(
            onClick = onBack,
            modifier = Modifier.align(Alignment.TopStart).padding(start = 12.dp, top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding() + 4.dp),
            backgroundAlpha = 1f
        )
    }
}

@Composable
private fun AboutAction(icon: ImageVector, title: String, subtitle: String, onClick: () -> Unit) {
    Surface(modifier = Modifier.expandOnPress(), onClick = onClick, shape = RoundedCornerShape(LocalSonicThemeTokens.current.cardCornerRadius), color = LocalSonicThemeTokens.current.groupedSurface) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, null, tint = MaterialTheme.colorScheme.primary); Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) { Text(title, fontWeight = FontWeight.SemiBold); Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            Icon(Icons.Rounded.OpenInNew, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ThemeStyleSettings(
    selectedStyle: ThemeStyle,
    oneUiToColorOs: Float,
    onStyleSelected: (ThemeStyle) -> Unit,
    onBlendChanged: (Float) -> Unit,
    tx: (String) -> String
) {
    val tokens = LocalSonicThemeTokens.current
    Card(
        shape = RoundedCornerShape(tokens.cardCornerRadius),
        colors = CardDefaults.cardColors(containerColor = tokens.groupedSurface)
    ) {
        Column(
            Modifier.fillMaxWidth().padding(tokens.cardContentPadding),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(tx("Estilo visual"), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            Text(tx("Escolha ou combine a linguagem visual"), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                ThemeStyle.entries.forEach { style ->
                    FilterChip(
                        selected = selectedStyle == style,
                        onClick = { onStyleSelected(style) },
                        modifier = Modifier.expandOnPress(),
                        label = { Text(tx(style.label)) },
                        leadingIcon = if (selectedStyle == style) ({ Icon(Icons.Rounded.Check, null, modifier = Modifier.size(18.dp), tint = MaterialTheme.colorScheme.primary) }) else null
                    )
                }
            }
            AnimatedVisibility(visible = selectedStyle == ThemeStyle.COMPOSED, enter = fadeIn(tween(180)) + expandVertically(), exit = fadeOut(tween(140)) + shrinkVertically()) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(tx("Mais One UI"), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(tx("Mais ColorOS"), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Slider(value = oneUiToColorOs, onValueChange = onBlendChanged, valueRange = 0f..1f, steps = 9)
                }
            }
        }
    }
}

@Composable
private fun DonationAction(icon: ImageVector, title: String, value: String, onClick: () -> Unit) {
    Surface(modifier = Modifier.expandOnPress(), onClick = onClick, shape = RoundedCornerShape(LocalSonicThemeTokens.current.cardCornerRadius), color = LocalSonicThemeTokens.current.groupedSurface) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, null, tint = MaterialTheme.colorScheme.primary); Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) { Text(title, fontWeight = FontWeight.SemiBold); Text(value, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            Icon(Icons.Rounded.ContentCopy, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

private fun copyDonation(context: android.content.Context, label: String, value: String) {
    val clipboard = context.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
    clipboard.setPrimaryClip(android.content.ClipData.newPlainText(label, value))
    android.widget.Toast.makeText(context, "$label copiado", android.widget.Toast.LENGTH_SHORT).show()
}

@Composable
private fun PermissionRow(title: String, granted: Boolean, grantedText: String, deniedText: String, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(if (granted) Icons.Rounded.CheckCircle else Icons.Rounded.ErrorOutline, null, tint = if (granted) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) { Text(title, fontWeight = FontWeight.Medium); Text(if (granted) grantedText else deniedText, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        Icon(Icons.Rounded.ChevronRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun ScreenHeader(title: String, trailing: (@Composable () -> Unit)? = null) {
    val tokens = LocalSonicThemeTokens.current
    Column(Modifier.fillMaxWidth().padding(start = 4.dp, top = tokens.headerTopPadding, end = 4.dp, bottom = tokens.headerBottomPadding)) {
        if (trailing != null) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                        androidx.compose.foundation.Image(
                            painter = painterResource(R.drawable.sonicflow_logo_mark), contentDescription = null,
                            modifier = Modifier.size(width = 20.dp, height = 16.dp), contentScale = ContentScale.Fit
                        )
                        Text("SONICFLOW", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary, letterSpacing = 2.sp)
                    }
                    Text(title, fontSize = tokens.headerTitleSize, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onBackground)
                }
                trailing()
            }
        } else if (title != "Equalizador" && title != "Meus fones") {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                androidx.compose.foundation.Image(
                    painter = painterResource(R.drawable.sonicflow_logo_mark),
                    contentDescription = null,
                    modifier = Modifier.size(width = 20.dp, height = 16.dp),
                    contentScale = ContentScale.Fit
                )
                Text("SONICFLOW", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary, letterSpacing = 2.sp)
            }
        }
        if (trailing == null) Text(title, fontSize = tokens.headerTitleSize, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onBackground)
    }
}

private val h3ButtonActions = listOf(
    0 to "Nenhuma ação", 1 to "Reproduzir / pausar", 2 to "Faixa anterior", 3 to "Próxima faixa",
    4 to "Assistente de voz", 5 to "Aumentar volume", 6 to "Diminuir volume", 7 to "Modo Gamer", 11 to "Alternar ANC"
)

private fun loadSavedButtonMappings(preferences: android.content.SharedPreferences): Map<Int, Int> =
    preferences.all.mapNotNull { (key, value) ->
        if (!key.startsWith(QCY_BUTTON_MAPPING_PREF_PREFIX)) return@mapNotNull null
        val eventId = key.removePrefix(QCY_BUTTON_MAPPING_PREF_PREFIX).toIntOrNull() ?: return@mapNotNull null
        val action = value as? Int ?: return@mapNotNull null
        if (eventId in setOf(0x0301, 0x0501, 0x0701, 0x0702, 0x0703, 0x0704) && h3ButtonActions.any { it.first == action }) eventId to action else null
    }.toMap()

@Composable
@OptIn(ExperimentalMaterial3Api::class)
private fun ButtonRemappingScreen(
    mappings: Map<Int, Int>,
    connected: Boolean,
    selectedPhysicalButton: Int,
    tx: (String) -> String,
    onBack: () -> Unit,
    scrollState: androidx.compose.foundation.ScrollState,
    onSelectButton: (Int) -> Unit,
    onSelectAction: (Int, Int) -> Unit
) {
    var choosingEvent by remember { mutableIntStateOf(-1) }
    var showPicker by remember { mutableStateOf(false) }
    val backCircleAlpha by animateFloatAsState(
        targetValue = if (scrollState.value > 0) 1f else 0f,
        animationSpec = tween(180),
        label = "buttonBackCircleVisibility"
    )
    val physicalLabel = when (selectedPhysicalButton) {
        5 -> "Volume +"
        3 -> "Volume −"
        else -> "Multifunção"
    }
    val eventIds = when (selectedPhysicalButton) {
        5 -> listOf(0x0501)
        3 -> listOf(0x0301)
        else -> listOf(0x0701, 0x0702, 0x0703, 0x0704)
    }
    val defaultActions = mapOf(0x0501 to 5, 0x0301 to 6, 0x0701 to 1, 0x0702 to 7, 0x0703 to 4, 0x0704 to 0)
    Box(Modifier.fillMaxSize()) {
        Column(
            Modifier.align(Alignment.TopCenter).widthIn(max = 720.dp).fillMaxWidth().fillMaxHeight().verticalScroll(scrollState).padding(horizontal = LocalSonicThemeTokens.current.horizontalPadding).padding(top = WindowInsets.safeDrawing.asPaddingValues().calculateTopPadding()),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Spacer(Modifier.height(88.dp))
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(tx("Botões"), fontSize = 28.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onBackground)
                Text(tx("Toque em um botão do QCY H3 para personalizar as ações."), fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(LocalSonicThemeTokens.current.cardCornerRadius),
                colors = CardDefaults.cardColors(containerColor = LocalSonicThemeTokens.current.groupedSurface)
            ) {
                ButtonMapIllustration(selectedPhysicalButton, onSelectButton, tx)
            }
            Text(
                tx(physicalLabel).uppercase(Locale.ROOT),
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = .5.sp,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(start = 4.dp, top = 2.dp)
            )
            eventIds.forEachIndexed { index, eventId ->
                val clicks = if (selectedPhysicalButton == 7) index + 1 else 1
                val action = mappings[eventId] ?: defaultActions.getValue(eventId)
                ButtonMappingActionRow(
                    physicalLabel = physicalLabel,
                    clickCount = clicks,
                    action = action,
                    enabled = true,
                    tx = tx
                ) {
                    choosingEvent = eventId
                    showPicker = true
                }
            }
            if (!connected) {
                Text(tx("A ação será salva no app e enviada ao conectar o QCY H3."), fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Spacer(Modifier.height(8.dp))
        }

        BackCircleButton(
            onClick = onBack,
            modifier = Modifier.align(Alignment.TopStart).padding(start = 16.dp, top = WindowInsets.safeDrawing.asPaddingValues().calculateTopPadding() + 24.dp),
            backgroundAlpha = backCircleAlpha
        )

        if (showPicker) {
            val clickCount = when (choosingEvent) {
                0x0701 -> 1; 0x0702 -> 2; 0x0703 -> 3; 0x0704 -> 4; else -> 1
            }
            val currentAction = mappings[choosingEvent] ?: defaultActions[choosingEvent] ?: 0
            ModalBottomSheet(onDismissRequest = { showPicker = false }) {
                Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(tx("Escolher ação"), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(bottom = 8.dp))
                    h3ButtonActions.forEach { (action, label) ->
                        Surface(
                            onClick = {
                                onSelectAction(choosingEvent, action)
                                showPicker = false
                            },
                            modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
                            shape = RoundedCornerShape(18.dp),
                            color = if (action == currentAction) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceContainerLow
                        ) {
                            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                                Icon(buttonActionIcon(action), null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                                Spacer(Modifier.width(12.dp))
                                Text(tx(label), Modifier.weight(1f), color = MaterialTheme.colorScheme.onSurface)
                                if (action == currentAction) Icon(Icons.Rounded.Check, null, tint = MaterialTheme.colorScheme.onSecondaryContainer)
                            }
                        }
                    }
                    Text("${tx(physicalLabel)}, $clickCount ${tx(if (clickCount == 1) "clique" else "cliques")}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(vertical = 12.dp))
                }
            }
        }
    }
}

@Composable
internal fun BackCircleButton(onClick: () -> Unit, modifier: Modifier = Modifier, backgroundAlpha: Float = 1f) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    Box(
        modifier = modifier.expandOnPress().size(48.dp).clip(CircleShape)
            .clickable(
                interactionSource = interactionSource,
                indication = LocalIndication.current,
                role = Role.Button,
                onClick = onClick
            )
            .semantics(mergeDescendants = true) {
                contentDescription = "Voltar"
                role = Role.Button
            },
        contentAlignment = Alignment.Center
    ) {
        Box(
            Modifier.size(40.dp).clip(CircleShape)
                .background((if (pressed) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh).copy(alpha = backgroundAlpha))
                .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = backgroundAlpha), CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Rounded.ArrowBackIosNew,
                contentDescription = null,
                modifier = Modifier.size(20.dp),
                tint = if (pressed) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onSurface
            )
        }
    }
}

@Composable
private fun ButtonMapIllustration(selected: Int, onSelect: (Int) -> Unit, tx: (String) -> String) {
    val selectedScale = remember { Animatable(1f) }
    LaunchedEffect(selected) {
        selectedScale.snapTo(1f)
        selectedScale.animateTo(1.12f, tween(120))
        selectedScale.animateTo(1f, spring(dampingRatio = .55f, stiffness = Spring.StiffnessMediumLow))
    }
    BoxWithConstraints(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 16.dp).aspectRatio(342f / 252f)) {
        val canvasWidth = maxWidth
        Canvas(
            Modifier.fillMaxSize().semantics {
                contentDescription = "Borda do fone QCY H3 com o botão de multifunção, o microfone, o botão de volume com mais e menos, e a entrada de 3,5 mm"
            }
        ) {
            val scale = size.width / 342f
            fun p(x: Float, y: Float) = Offset(x * scale, y * scale)
            fun rect(w: Float, h: Float) = Size(w * scale, h * scale)
            drawRoundRect(Color(0xFFE4DFD6), p(4f, 176f), rect(334f, 62f), CornerRadius(31f * scale))
            val cushionShade = Path().apply {
                val start = p(20f, 190f); val control = p(171f, 198f); val end = p(322f, 190f)
                moveTo(start.x, start.y); quadraticTo(control.x, control.y, end.x, end.y)
            }
            drawPath(cushionShade, Color(0xFFCFC9BF), style = Stroke(2f * scale))
            val shell = Path().apply {
                val start = p(12f, 180f); moveTo(start.x, start.y)
                val a = p(18f, 126f); val b = p(72f, 94f); val c = p(171f, 94f)
                cubicTo(a.x, a.y, b.x, b.y, c.x, c.y)
                val d = p(270f, 94f); val e = p(324f, 126f); val f = p(330f, 180f)
                cubicTo(d.x, d.y, e.x, e.y, f.x, f.y)
                close()
            }
            drawPath(shell, Color(0xFFF5F2EC))
            drawOval(Color.White.copy(alpha = .75f), p(79f, 102f), rect(184f, 16f))

            val inactive = Color(0xFF6B6670)
            val lineColor = { key: Int -> if (selected == key) Color(0xFFD0BCFF) else inactive }
            drawLine(lineColor(7), p(50f, 38f), p(67f, 141f), 2f * scale)
            drawLine(lineColor(5), p(171f, 38f), p(156f, 145f), 2f * scale)
            drawLine(lineColor(3), p(292f, 38f), p(218f, 145f), 2f * scale)
            drawCircle(lineColor(7), 3.5f * scale, p(67f, 141f))
            drawCircle(lineColor(5), 3.5f * scale, p(156f, 145f))
            drawCircle(lineColor(3), 3.5f * scale, p(218f, 145f))

            val multiRect = p(44f, 145f)
            val multiSize = rect(46f, 26f)
            drawRoundRect(Color.White, multiRect, multiSize, CornerRadius(13f * scale))
            drawRoundRect(Color(0xFFD5D0C8), multiRect, multiSize, CornerRadius(13f * scale), style = Stroke(1.5f * scale))
            if (selected == 7) {
                val width = 52f * selectedScale.value
                val height = 32f * selectedScale.value
                drawRoundRect(Color(0xFFD0BCFF).copy(alpha = .10f), p(67f - width / 2f, 158f - height / 2f), rect(width, height), CornerRadius(height / 2f * scale))
                drawRoundRect(Color(0xFF6750A4), p(67f - width / 2f, 158f - height / 2f), rect(width, height), CornerRadius(height / 2f * scale), style = Stroke(2f * scale))
            }
            val multiIcon = if (selected == 7) Color(0xFF381E72) else inactive
            drawCircle(multiIcon, 7f * scale, p(67f, 158f), style = Stroke(2.5f * scale))
            drawCircle(multiIcon, 2.2f * scale, p(67f, 158f))
            drawCircle(Color(0xFF3A3840), 2.5f * scale, p(112f, 158f))

            drawRoundRect(Color.White, p(132f, 145f), rect(110f, 26f), CornerRadius(13f * scale))
            drawRoundRect(Color(0xFFD5D0C8), p(132f, 145f), rect(110f, 26f), CornerRadius(13f * scale), style = Stroke(1.5f * scale))
            if (selected == 5) {
                val width = 56f * selectedScale.value
                val height = 32f * selectedScale.value
                drawRoundRect(Color(0xFFD0BCFF).copy(alpha = .10f), p(156f - width / 2f, 158f - height / 2f), rect(width, height), CornerRadius(height / 2f * scale))
                drawRoundRect(Color(0xFF6750A4), p(156f - width / 2f, 158f - height / 2f), rect(width, height), CornerRadius(height / 2f * scale), style = Stroke(2f * scale))
            } else if (selected == 3) {
                val width = 56f * selectedScale.value
                val height = 32f * selectedScale.value
                drawRoundRect(Color(0xFFD0BCFF).copy(alpha = .10f), p(217f - width / 2f, 158f - height / 2f), rect(width, height), CornerRadius(height / 2f * scale))
                drawRoundRect(Color(0xFF6750A4), p(217f - width / 2f, 158f - height / 2f), rect(width, height), CornerRadius(height / 2f * scale), style = Stroke(2f * scale))
            }
            val plusColor = if (selected == 5) Color(0xFF381E72) else inactive
            val minusColor = if (selected == 3) Color(0xFF381E72) else inactive
            drawLine(plusColor, p(156f, 151f), p(156f, 165f), 2.5f * scale)
            drawLine(plusColor, p(149f, 158f), p(163f, 158f), 2.5f * scale)
            drawLine(minusColor, p(211f, 158f), p(225f, 158f), 2.5f * scale)

            drawCircle(Color(0xFFD8D3CA), 8f * scale, p(300f, 158f))
            drawCircle(Color(0xFF3A3840), 4.5f * scale, p(300f, 158f))
        }

        Row(Modifier.fillMaxWidth().heightIn(min = 48.dp), verticalAlignment = Alignment.Top) {
                ButtonMapChip(tx("Multifunção"), 7, selected, Modifier.weight(100f), onSelect)
            Spacer(Modifier.weight(21f))
            ButtonMapChip(tx("Volume +"), 5, selected, Modifier.weight(100f), onSelect)
            Spacer(Modifier.weight(21f))
            ButtonMapChip(tx("Volume −"), 3, selected, Modifier.weight(100f), onSelect)
        }
        ButtonMapHitTarget(7, canvasWidth, 36f, 136f, 62f, tx, onSelect)
        ButtonMapHitTarget(5, canvasWidth, 127f, 136f, 58f, tx, onSelect)
        ButtonMapHitTarget(3, canvasWidth, 187f, 136f, 60f, tx, onSelect)
    }
}

@Composable
private fun ButtonMapChip(label: String, key: Int, selected: Int, modifier: Modifier = Modifier, onSelect: (Int) -> Unit) {
    val active = key == selected
    val interactionSource = remember(key) { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 1.10f else if (active) 1.02f else 1f,
        animationSpec = spring(dampingRatio = .55f, stiffness = Spring.StiffnessMediumLow),
        label = "buttonMapChipScale$key"
    )
    val chipShape = RoundedCornerShape(50)
    val chipColor = if (active) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent
    val chipBorder = if (active) null else androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
    Box(
        modifier.heightIn(min = 40.dp).graphicsLayer { scaleX = scale; scaleY = scale }.clip(chipShape)
            .background(chipColor, chipShape)
            .then(if (chipBorder != null) Modifier.border(chipBorder, chipShape) else Modifier)
            .semantics { role = Role.Button; contentDescription = label }
            .clickable(interactionSource = interactionSource, indication = LocalIndication.current, role = Role.Button) { onSelect(key) },
        contentAlignment = Alignment.Center
    ) {
        Text(label, modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp), fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = if (active) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onSurface, maxLines = 1)
    }
}

@Composable
private fun ButtonMapHitTarget(key: Int, canvasWidth: androidx.compose.ui.unit.Dp, x: Float, y: Float, width: Float, tx: (String) -> String, onSelect: (Int) -> Unit) {
    val targetWidth = maxOf(48.dp, canvasWidth * (width / 342f))
    Box(
        Modifier.offset(x = canvasWidth * (x / 342f), y = canvasWidth * (y / 342f))
            .width(targetWidth).height(48.dp).semantics { role = Role.Button; contentDescription = tx(when (key) { 7 -> "Selecionar botão multifunção"; 5 -> "Selecionar Volume mais"; else -> "Selecionar Volume menos" }) }
            .clickable(interactionSource = remember(key) { MutableInteractionSource() }, indication = null, role = Role.Button) { onSelect(key) }
    )
}

@Composable
private fun ButtonMappingActionRow(
    physicalLabel: String,
    clickCount: Int,
    action: Int,
    enabled: Boolean,
    tx: (String) -> String,
    onClick: () -> Unit
) {
    val actionText = h3ButtonActions.firstOrNull { it.first == action }?.second ?: "Nenhuma ação"
    Button(
        onClick = onClick,
        enabled = enabled,
        modifier = Modifier.expandOnPress().fillMaxWidth().heightIn(min = 72.dp)
            .semantics { contentDescription = "${tx(physicalLabel)}, $clickCount ${tx(if (clickCount == 1) "clique" else "cliques")}, ${tx(actionText)}" },
        shape = RoundedCornerShape(LocalSonicThemeTokens.current.cardCornerRadius),
        colors = ButtonDefaults.buttonColors(containerColor = LocalSonicThemeTokens.current.groupedSurface, disabledContainerColor = LocalSonicThemeTokens.current.groupedSurface),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp)
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Surface(Modifier.size(width = 60.dp, height = 40.dp), shape = RoundedCornerShape(20.dp), color = MaterialTheme.colorScheme.secondaryContainer) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp, Alignment.CenterHorizontally), verticalAlignment = Alignment.CenterVertically) {
                    repeat(clickCount) { Box(Modifier.size(8.dp).clip(CircleShape).background(MaterialTheme.colorScheme.onSecondaryContainer)) }
                }
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp), horizontalAlignment = Alignment.Start) {
                Text("$clickCount ${tx(if (clickCount == 1) "clique" else "cliques")}", fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = if (action == 0) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface)
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Icon(buttonActionIcon(action), null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                    Text(tx(actionText), fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                }
            }
            Icon(Icons.Rounded.ChevronRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

private fun buttonActionIcon(action: Int): ImageVector = when (action) {
    1 -> Icons.Rounded.PlayArrow
    7 -> Icons.Rounded.SportsEsports
    4 -> Icons.Rounded.AutoAwesome
    0 -> Icons.Rounded.Block
    2 -> Icons.Rounded.SkipPrevious
    3 -> Icons.Rounded.SkipNext
    5 -> Icons.AutoMirrored.Rounded.VolumeUp
    6 -> Icons.AutoMirrored.Rounded.VolumeDown
    else -> Icons.Rounded.Headphones
}

private fun sendMode(context: android.content.Context, mode: Int, scene: Int = 0, strength: Int = 0) {
    ContextCompat.startForegroundService(context, Intent(context, ConnectionPopupService::class.java).setAction(ConnectionPopupService.ACTION_SET_MODE).putExtra("mode", mode).putExtra("scene", scene).putExtra("strength", strength))
}

@Composable
private fun BatteryIndicator(battery: Int?, connected: Boolean, modifier: Modifier = Modifier) {
    val indicatorColor = when {
        !connected || battery == null -> MaterialTheme.colorScheme.outline
        battery <= 15 -> Color(0xFFFF3B30)
        else -> Color(0xFF30D158)
    }
    Box(modifier, contentAlignment = Alignment.Center) {
        val trackColor = MaterialTheme.colorScheme.outlineVariant
        Canvas(Modifier.size(40.dp)) {
            val outline = Stroke(width = 5.dp.toPx(), cap = StrokeCap.Round)
            val ring = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round)
            if (connected) drawArc(Color.Black.copy(alpha = .3f), 135f, 270f, false, style = outline)
            drawArc(trackColor, 135f, 270f, false, style = ring)
            if (connected && battery != null) drawArc(indicatorColor, 135f, 270f * battery / 100f, false, style = ring)
        }
        if (connected) Text(battery?.let { "$it%" } ?: "—", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface, textAlign = TextAlign.Center)
    }
}

@Composable
private fun BottomNavPill(icon: ImageVector, label: String, selected: Boolean, compact: Boolean = false, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(50)
    Surface(
        modifier = modifier.expandOnPress().heightIn(min = 40.dp).clip(shape).clickable(onClick = onClick).semantics { contentDescription = label }.animateContentSize(tween(220)),
        shape = shape,
        color = if (selected) scheme.secondaryContainer else Color.Transparent,
        contentColor = if (selected) scheme.onSecondaryContainer else scheme.onSurfaceVariant
    ) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 3.dp, vertical = if (compact) 6.dp else 8.dp), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, contentDescription = null, modifier = Modifier.size(if (compact) 18.dp else 16.dp))
            if (!compact) {
                Spacer(Modifier.width(4.dp))
                Text(label, fontSize = 10.sp, fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium, maxLines = 1)
            }
        }
    }
}

@Composable
private fun EqualizerScreen(equalizer: AndroidEqualizer, modifier: Modifier = Modifier, scrollState: androidx.compose.foundation.ScrollState) {
    val context = LocalContext.current
    fun tx(value: String) = SonicLocale.text(context, value)
    var selectedProfile by rememberSaveable { mutableStateOf("Personalizado") }
    Box(modifier) {
    Column(Modifier.align(Alignment.TopCenter).widthIn(max = 760.dp).fillMaxWidth().fillMaxHeight().verticalScroll(scrollState).padding(horizontal = LocalSonicThemeTokens.current.horizontalPadding).padding(top = WindowInsets.safeDrawing.asPaddingValues().calculateTopPadding()), verticalArrangement = Arrangement.spacedBy(LocalSonicThemeTokens.current.sectionSpacing)) {
        ScreenHeader(tx("Equalizador"))
        if (equalizer.error != null) {
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer)) {
                Text("${tx("Equalizador indisponível neste aparelho")}: ${equalizer.error}", Modifier.padding(16.dp), color = MaterialTheme.colorScheme.onErrorContainer)
            }
        } else if (equalizer.levels.isEmpty()) {
            Text(tx("O sistema não disponibilizou bandas de equalização."), color = MaterialTheme.colorScheme.onSurfaceVariant)
        } else {
            Text(tx("Perfis de som"), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface)
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("Neutro", "Graves", "Voz", "Rock", "Clássico", "Podcast", "Agudos").forEach { preset ->
                    FilterChip(selected = selectedProfile == preset, onClick = {
                        equalizer.applyPreset(preset)
                        selectedProfile = preset
                    }, label = { Text(tx(preset)) }, modifier = Modifier.expandOnPress())
                }
            }
            Card(shape = RoundedCornerShape(LocalSonicThemeTokens.current.cardCornerRadius), colors = CardDefaults.cardColors(containerColor = LocalSonicThemeTokens.current.groupedSurface)) {
                Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp)) {
                    equalizer.levels.indices.forEach { index ->
                        val level = equalizer.levels[index]
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(frequencyLabel(equalizer.frequencies[index]), modifier = Modifier.width(62.dp), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Slider(value = level, onValueChange = { equalizer.setBand(index, it); selectedProfile = "Personalizado" }, valueRange = equalizer.minDb..equalizer.maxDb, modifier = Modifier.weight(1f))
                            Text(String.format(Locale.getDefault(), "%+.1f", level), modifier = Modifier.width(46.dp), textAlign = TextAlign.End, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurface)
                        }
                    }
                }
            }
                    Text(tx("Os ajustes ficam salvos neste aparelho e aplicados ao áudio do sistema enquanto o SonicFlow estiver aberto."), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(Modifier.height(8.dp))
    }
    }
}

private fun frequencyLabel(hz: Int): String = if (hz >= 1000) {
    val khz = hz / 1000f
    if (khz == khz.toInt().toFloat()) "${khz.toInt()} kHz" else String.format(Locale.getDefault(), "%.1f kHz", khz)
} else "$hz Hz"

@Composable
@OptIn(ExperimentalFoundationApi::class)
private fun NoiseModeSelector(selectedMode: Int?, enabled: Boolean, onSelect: (Int) -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val modes = listOf(
        2 to "Desligado",
        3 to "Transparência",
        4 to "Adaptativo",
        1 to "Cancelamento de ruído"
    )
    val selectedIndex = modes.indexOfFirst { it.first == selectedMode }.takeIf { enabled && it >= 0 }
    val animatedIndex by animateFloatAsState(
        targetValue = (selectedIndex ?: 0).toFloat(),
        animationSpec = spring(dampingRatio = .72f, stiffness = Spring.StiffnessMediumLow),
        label = "ancSelectionPosition"
    )
    val markerAlpha by animateFloatAsState(
        targetValue = if (selectedIndex != null) 1f else 0f,
        animationSpec = tween(180),
        label = "ancSelectionVisibility"
    )
    val targetMarkerColor = when (selectedMode) {
        3 -> scheme.secondary
        4 -> scheme.tertiary
        else -> scheme.primary
    }
    val targetMarkerContainer = when (selectedMode) {
        3 -> scheme.secondaryContainer
        4 -> scheme.tertiaryContainer
        else -> scheme.primaryContainer
    }
    val markerColor by androidx.compose.animation.animateColorAsState(
        targetValue = targetMarkerColor,
        animationSpec = spring(dampingRatio = .82f, stiffness = Spring.StiffnessMedium),
        label = "ancMaterialYouMarkerColor"
    )
    val markerContainer by androidx.compose.animation.animateColorAsState(
        targetValue = targetMarkerContainer,
        animationSpec = spring(dampingRatio = .82f, stiffness = Spring.StiffnessMedium),
        label = "ancMaterialYouMarkerContainer"
    )
    BoxWithConstraints(Modifier.fillMaxWidth().heightIn(min = 142.dp)) {
        val markerSize = minOf(58.dp, maxWidth / 4 - 12.dp)
        val markerStart = maxWidth / 8 - markerSize / 2
        val markerX = markerStart + (maxWidth / 4) * animatedIndex
        Canvas(Modifier.fillMaxWidth().height(60.dp).align(Alignment.TopCenter)) {
            val y = markerSize.toPx() / 2f
            val radius = markerSize.toPx() / 2f
            val centers = (0..3).map { size.width * (1f + 2f * it) / 8f }
            val track = scheme.outlineVariant
            centers.zipWithNext().forEach { (start, end) ->
                drawLine(track, androidx.compose.ui.geometry.Offset(start + radius, y), androidx.compose.ui.geometry.Offset(end - radius, y), 5.dp.toPx(), cap = StrokeCap.Round)
            }
            for (centerX in centers) {
                drawCircle(scheme.surfaceContainerHighest, radius = radius, center = androidx.compose.ui.geometry.Offset(centerX, y))
            }
        }
        Box(
            Modifier.offset(x = markerX - 3.dp, y = (-3).dp).size(markerSize + 6.dp).clip(CircleShape)
                .background(markerContainer.copy(alpha = markerAlpha * .62f))
        )
        Box(
            Modifier.offset(x = markerX, y = 0.dp).size(markerSize).clip(CircleShape)
                .background(markerColor.copy(alpha = markerAlpha))
        )
        Row(Modifier.fillMaxWidth()) {
            modes.forEach { (mode, label) ->
                val selected = enabled && selectedMode == mode
                val interactionSource = remember(mode) { MutableInteractionSource() }
                val pressed by interactionSource.collectIsPressedAsState()
                val iconScale by animateFloatAsState(
                    targetValue = when {
                        pressed -> 1.28f
                        selected -> 1.10f
                        else -> 1f
                    },
                    animationSpec = spring(dampingRatio = .48f, stiffness = Spring.StiffnessMediumLow),
                    label = "ancIconExpand$mode"
                )
                val iconOnAccent = when (mode) {
                    3 -> scheme.onSecondary
                    4 -> scheme.onTertiary
                    else -> scheme.onPrimary
                }
                val modeAccent = when (mode) {
                    3 -> scheme.secondary
                    4 -> scheme.tertiary
                    else -> scheme.primary
                }
                val glyphColor by androidx.compose.animation.animateColorAsState(
                    targetValue = if (selected) iconOnAccent else if (enabled) scheme.onSurfaceVariant else scheme.outline.copy(alpha = .7f),
                    animationSpec = spring(dampingRatio = .86f, stiffness = Spring.StiffnessMedium),
                    label = "ancGlyphColor$mode"
                )
                val labelColor by androidx.compose.animation.animateColorAsState(
                    targetValue = if (selected) modeAccent else if (enabled) scheme.onSurface else scheme.outline,
                    animationSpec = spring(dampingRatio = .86f, stiffness = Spring.StiffnessMedium),
                    label = "ancLabelColor$mode"
                )
                Column(
                    Modifier.weight(1f).padding(horizontal = 2.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Box(
                        Modifier.size(markerSize).clip(CircleShape)
                            .combinedClickable(
                                enabled = enabled,
                                interactionSource = interactionSource,
                                indication = LocalIndication.current,
                                onClick = { onSelect(mode) },
                                onLongClick = { onSelect(mode) }
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        NoiseModeGlyph(mode, glyphColor, Modifier.size(24.dp).graphicsLayer { scaleX = iconScale; scaleY = iconScale })
                    }
                    Spacer(Modifier.height(10.dp))
                    Text(
                        text = SonicLocale.text(LocalContext.current, label),
                        modifier = Modifier.fillMaxWidth(),
                        textAlign = TextAlign.Center,
                        color = labelColor,
                        fontSize = 11.sp,
                        lineHeight = 14.sp,
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                        maxLines = 2
                    )
                }
            }
        }
    }
}

@Composable
private fun NoiseModeGlyph(mode: Int, color: Color, modifier: Modifier = Modifier) {
    Canvas(modifier) {
        val s = size.minDimension
        val cx = size.width / 2f
        val adaptive = mode == 4
        val personCx = if (adaptive) s * .30f else cx
        val headY = s * .34f
        val stroke = Stroke(width = s * .075f, cap = StrokeCap.Round)
        when (mode) {
            2 -> {
                val waves = androidx.compose.ui.geometry.Size(s * .78f, s * .78f)
                drawArc(color.copy(alpha = .78f), 135f, 105f, false, androidx.compose.ui.geometry.Offset(-s * .14f, s * .05f), waves, style = stroke)
                drawArc(color.copy(alpha = .78f), -60f, 105f, false, androidx.compose.ui.geometry.Offset(s * .36f, s * .05f), waves, style = stroke)
            }
            3 -> {
                for (i in 0..8) {
                    val angle = Math.toRadians(180.0 + i * 22.5)
                    val x = cx + kotlin.math.cos(angle).toFloat() * s * .38f
                    val y = s * .45f + kotlin.math.sin(angle).toFloat() * s * .37f
                    drawCircle(color, radius = s * if (i == 4) .055f else .045f, center = androidx.compose.ui.geometry.Offset(x, y))
                }
            }
            1 -> drawCircle(color, radius = s * .43f, center = androidx.compose.ui.geometry.Offset(cx, s * .48f), style = stroke)
        }
        drawCircle(color, radius = s * .105f, center = androidx.compose.ui.geometry.Offset(personCx, headY))
        val shoulders = androidx.compose.ui.graphics.Path().apply {
            moveTo(personCx, s * .53f)
            if (adaptive) {
                cubicTo(s * .20f, s * .53f, s * .11f, s * .64f, s * .09f, s * .88f)
                quadraticTo(s * .31f, s * .96f, s * .54f, s * .88f)
                cubicTo(s * .53f, s * .64f, s * .42f, s * .53f, personCx, s * .53f)
            } else {
                cubicTo(s * .31f, s * .53f, s * .21f, s * .64f, s * .18f, s * .88f)
                quadraticTo(s * .5f, s * .96f, s * .82f, s * .88f)
                cubicTo(s * .79f, s * .64f, s * .69f, s * .53f, personCx, s * .53f)
            }
            close()
        }
        drawPath(shoulders, color)
        if (adaptive) {
            val barWidth = s * .095f
            val bars = listOf(.61f to .79f, .48f to .88f, .63f to .82f)
            bars.forEachIndexed { index, (top, bottom) ->
                val x = s * (.58f + index * .14f)
                drawRoundRect(
                    color,
                    topLeft = androidx.compose.ui.geometry.Offset(x, s * top),
                    size = androidx.compose.ui.geometry.Size(barWidth, s * (bottom - top)),
                    cornerRadius = androidx.compose.ui.geometry.CornerRadius(barWidth / 2f)
                )
            }
        }
    }
}
