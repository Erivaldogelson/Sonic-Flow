package com.sonicflow

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.gestures.snapping.SnapPosition
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.draw.alpha
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.snapshotFlow
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlin.math.abs

private const val AUTO_POWER_OFF_PICKER_MAX_MINUTES = 50

@Composable
internal fun AutoPowerOffScreen(
    modifier: Modifier = Modifier,
    scrollState: ScrollState = rememberScrollState(),
    connected: Boolean,
    minutesOnDevice: Int?,
    onBack: () -> Unit,
    onRead: () -> Unit,
    onApply: (minutes: Int) -> Unit,
    tx: (String) -> String
) {
    var enabled by rememberSaveable { mutableStateOf(false) }
    var minutes by rememberSaveable { mutableIntStateOf(15) }
    var pendingMinutes by remember { mutableStateOf<Int?>(null) }
    var feedback by remember { mutableStateOf("") }

    LaunchedEffect(connected, minutesOnDevice) { if (AUTO_POWER_OFF_PROTOCOL_VERIFIED && connected && minutesOnDevice == null) onRead() }
    LaunchedEffect(minutesOnDevice) {
        if (minutesOnDevice != null) {
            enabled = minutesOnDevice > 0
            if (minutesOnDevice > 0) minutes = minutesOnDevice.coerceIn(1, AUTO_POWER_OFF_PICKER_MAX_MINUTES)
            if (pendingMinutes == minutesOnDevice) {
                pendingMinutes = null
                feedback = tx("Configuração confirmada pelo fone.")
            }
        }
    }
    LaunchedEffect(pendingMinutes) {
        if (pendingMinutes != null) {
            delay(3_000)
            if (pendingMinutes != null) {
                pendingMinutes = null
                feedback = tx("Não foi possível confirmar a configuração no fone.")
            }
        }
    }

    val safeInsets = WindowInsets.safeDrawing.asPaddingValues()
    val backCircleAlpha by animateFloatAsState(if (scrollState.value > 0) 1f else 0f, tween(180), label = "powerOffBackCircleVisibility")
    Box(modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        Column(
            Modifier.fillMaxSize().verticalScroll(scrollState)
                .padding(horizontal = 20.dp)
                .padding(top = safeInsets.calculateTopPadding() + 16.dp, bottom = safeInsets.calculateBottomPadding() + 24.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            Spacer(Modifier.height(56.dp))
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(tx("Desligamento por inatividade"), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
                Text(tx("Defina após quantos minutos sem uso o QCY H3 desligará."), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }

            Card(shape = RoundedCornerShape(26.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
                Column(Modifier.fillMaxWidth().padding(18.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.PowerSettingsNew, null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(tx("Desligar automaticamente"), fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface)
                            Text(tx(if (enabled) "Ativado" else "Desativado"), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Switch(
                            checked = enabled,
                            enabled = AUTO_POWER_OFF_PROTOCOL_VERIFIED && connected && pendingMinutes == null,
                            onCheckedChange = { turnOn ->
                                val setting = if (turnOn) minutes else 0
                                enabled = turnOn
                                pendingMinutes = setting
                                feedback = tx("Enviando configuração ao fone…")
                                onApply(setting)
                            }
                        )
                    }

                    if (enabled || connected) {
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.Timer, null, tint = MaterialTheme.colorScheme.primary)
                            Spacer(Modifier.width(10.dp))
                            Text(tx("Tempo até desligar"), Modifier.weight(1f), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
                        }
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Text(tx("Minutos"), Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text("$minutes ${tx("min")}", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                        }
                        MinuteWheelPicker(
                            value = minutes,
                            syncValue = minutesOnDevice,
                            enabled = AUTO_POWER_OFF_PROTOCOL_VERIFIED && connected && pendingMinutes == null,
                            tx = tx,
                            onValueChange = { minutes = it }
                        )
                        Text(tx("De 1 a %d minutos").format(AUTO_POWER_OFF_PICKER_MAX_MINUTES), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }

            if (!AUTO_POWER_OFF_PROTOCOL_VERIFIED) {
                AutoPowerOffInfo(tx("O comando de desligamento automático do QCY H3 ainda não foi validado neste protocolo. Para evitar alterar outra configuração do fone, o app não envia esse comando."))
            } else if (!connected) {
                AutoPowerOffInfo(tx("Conecte o fone para ler ou alterar essa configuração."))
            } else if (minutesOnDevice == null) {
                AutoPowerOffInfo(tx("Lendo a configuração atual do fone…"))
                OutlinedButton(onClick = onRead, modifier = Modifier.expandOnPress().fillMaxWidth()) {
                    Icon(Icons.Rounded.Refresh, null); Spacer(Modifier.width(8.dp)); Text(tx("Ler novamente"))
                }
            }

            if (connected && AUTO_POWER_OFF_PROTOCOL_VERIFIED) {
                Button(
                    onClick = {
                        val setting = if (enabled) minutes else 0
                        if (setting == minutesOnDevice) {
                            feedback = tx("Configuração confirmada pelo fone.")
                        } else {
                            pendingMinutes = setting
                            feedback = tx("Enviando configuração ao fone…")
                            onApply(setting)
                        }
                    },
                    enabled = pendingMinutes == null,
                    modifier = Modifier.expandOnPress().fillMaxWidth()
                ) { Text(tx(if (pendingMinutes == null) "Salvar no fone" else "Aguardando confirmação…")) }
            }

            if (feedback.isNotBlank()) Text(feedback, style = MaterialTheme.typography.bodySmall, color = if (feedback.contains("Não foi possível")) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant)
        }
        BackCircleButton(
            onClick = onBack,
            modifier = Modifier.align(Alignment.TopStart).padding(start = 16.dp, top = safeInsets.calculateTopPadding() + 24.dp),
            backgroundAlpha = backCircleAlpha
        )
    }
}

@Composable
private fun MinuteWheelPicker(
    value: Int,
    syncValue: Int?,
    enabled: Boolean,
    tx: (String) -> String,
    onValueChange: (Int) -> Unit
) {
    val initialIndex = (value - 1).coerceIn(0, AUTO_POWER_OFF_PICKER_MAX_MINUTES - 1)
    val listState = rememberLazyListState(initialFirstVisibleItemIndex = initialIndex)
    val snapBehavior = rememberSnapFlingBehavior(listState, snapPosition = SnapPosition.Center)
    val hapticFeedback = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    var userTouchActive by remember { mutableStateOf(false) }
    val currentEnabled by rememberUpdatedState(enabled)
    val currentUserTouchActive by rememberUpdatedState(userTouchActive)
    val rowHeight = 48.dp
    val density = LocalDensity.current

    LaunchedEffect(syncValue) {
        val requested = syncValue?.takeIf { it in 1..AUTO_POWER_OFF_PICKER_MAX_MINUTES } ?: return@LaunchedEffect
        val centerOffset = with(density) { ((240.dp - rowHeight) / 2).roundToPx() }
        listState.animateScrollToItem(requested - 1, scrollOffset = -centerOffset)
    }
    LaunchedEffect(listState) {
        var lastIndex = initialIndex
        snapshotFlow {
            val layout = listState.layoutInfo
            val center = (layout.viewportStartOffset + layout.viewportEndOffset) / 2
            layout.visibleItemsInfo.minByOrNull { item -> abs(item.offset + item.size / 2 - center) }?.index
        }.distinctUntilChanged().collect { centeredIndex ->
            if (centeredIndex != null && centeredIndex in 0 until AUTO_POWER_OFF_PICKER_MAX_MINUTES && centeredIndex != lastIndex) {
                lastIndex = centeredIndex
                onValueChange(centeredIndex + 1)
                if (currentEnabled && currentUserTouchActive) hapticFeedback.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            }
        }
    }

    Box(Modifier.fillMaxWidth().height(240.dp), contentAlignment = Alignment.Center) {
        LazyColumn(
            state = listState,
            flingBehavior = snapBehavior,
            contentPadding = PaddingValues(vertical = 96.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            userScrollEnabled = enabled,
            modifier = Modifier.fillMaxSize().pointerInput(enabled) {
                if (enabled) {
                    awaitEachGesture {
                        awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                        userTouchActive = true
                        try {
                            do {
                                val event = awaitPointerEvent(PointerEventPass.Initial)
                            } while (event.changes.any { it.pressed })
                        } finally {
                            userTouchActive = false
                        }
                    }
                }
            }
        ) {
            items(AUTO_POWER_OFF_PICKER_MAX_MINUTES, key = { it }) { index ->
                val minute = index + 1
                val selected = minute == value
                Box(
                    Modifier.fillMaxWidth().height(rowHeight)
                        .then(if (enabled) Modifier.clickable {
                            scope.launch {
                                val centerOffset = with(density) { ((240.dp - rowHeight) / 2).roundToPx() }
                                listState.animateScrollToItem(index, scrollOffset = -centerOffset)
                            }
                        } else Modifier),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        "$minute ${tx("min")}",
                        color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        style = if (selected) MaterialTheme.typography.titleLarge else MaterialTheme.typography.titleMedium,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                        modifier = Modifier.alpha(if (selected) 1f else .62f)
                    )
                }
            }
        }
        Box(
            Modifier.fillMaxWidth().height(rowHeight)
                .background(MaterialTheme.colorScheme.primary.copy(alpha = .08f), RoundedCornerShape(14.dp))
        )
    }
}

@Composable
private fun AutoPowerOffInfo(message: String) {
    Card(shape = RoundedCornerShape(22.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
        Text(message, Modifier.fillMaxWidth().padding(18.dp), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
