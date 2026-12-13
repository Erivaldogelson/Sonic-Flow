package com.sonicflow

import android.provider.Settings
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

internal data class NowBarFrame(val expansion: Float, val activeChip: Int?)

internal fun nowBarFrameAt(elapsedMillis: Long, reducedMotion: Boolean): NowBarFrame {
    if (reducedMotion) return NowBarFrame(1f, null)
    val t = (elapsedMillis % NOW_BAR_CYCLE_MS).toFloat() / 1_000f
    val expansion = when {
        t < 1.2f -> 0f
        t < 2f -> smooth((t - 1.2f) / .8f)
        t < 4.4f -> 1f
        t < 5.2f -> 1f - smooth((t - 4.4f) / .8f)
        else -> 0f
    }
    val active = when {
        t in 2f..2.8f -> 1
        t in 2.8f..3.6f -> 2
        t in 3.6f..4.4f -> 3
        else -> null
    }
    return NowBarFrame(expansion, active)
}

private const val NOW_BAR_CYCLE_MS = 6_000L
private fun smooth(value: Float) = value * value * (3f - 2f * value)

@Composable
internal fun NowBarIllustration(
    headphoneName: String,
    currentMode: String,
    materialYouColor: Boolean,
    tx: (String) -> String,
    modifier: Modifier = Modifier,
    reducedMotionOverride: Boolean? = null
) {
    val context = LocalContext.current
    val systemReducedMotion = remember(context) { runCatching { Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f }.getOrDefault(false) }
    val reduced = reducedMotionOverride ?: systemReducedMotion
    if (reduced) {
        NowBarIllustrationFrame(1f, null, headphoneName, currentMode, materialYouColor, tx, modifier)
    } else {
        val elapsed = rememberInfiniteTransition(label = "nowBarLoop").animateFloat(
            0f, NOW_BAR_CYCLE_MS.toFloat(), infiniteRepeatable(tween(NOW_BAR_CYCLE_MS.toInt(), easing = LinearEasing), RepeatMode.Restart), label = "nowBarElapsed"
        )
        val frame = nowBarFrameAt(elapsed.value.toLong(), false)
        NowBarIllustrationFrame(frame.expansion, frame.activeChip, headphoneName, currentMode, materialYouColor, tx, modifier)
    }
}

@Composable
private fun NowBarIllustrationFrame(
    expansion: Float,
    activeChip: Int?,
    headphoneName: String,
    currentMode: String,
    materialYouColor: Boolean,
    tx: (String) -> String,
    modifier: Modifier
) {
    val pillColor = if (materialYouColor) MaterialTheme.colorScheme.primary else Color(0xFF3478F6)
    val description = tx("Tela de bloqueio em que a Now Bar expande mostrando os modos de ANC e volta ao normal")
    BoxWithConstraints(modifier.fillMaxWidth().height(190.dp).semantics { contentDescription = description }) {
        val scale = maxWidth.value / 300f
        Canvas(Modifier.fillMaxSize()) {
            val s = size.width / 300f
            drawRoundRect(Color(0xFF1A1A1C), Offset(44f * s, -31f * s), Size(212f * s, 270f * s), androidx.compose.ui.geometry.CornerRadius(26f * s))
            drawRoundRect(Color(0xFF707072), Offset(44f * s, -31f * s), Size(212f * s, 270f * s), androidx.compose.ui.geometry.CornerRadius(26f * s), style = Stroke(4f * s))
            val circlesAlpha = 1f - .75f * expansion
            drawCircle(Color(0xFF4A4A4C).copy(alpha = circlesAlpha), 11f * s, Offset(76f * s, 158f * s))
            drawCircle(Color(0xFF4A4A4C).copy(alpha = circlesAlpha), 11f * s, Offset(224f * s, 158f * s))
        }
        Text("45", Modifier.align(Alignment.TopCenter).offset(y = 7.dp), color = Color(0xFF9C9C9E), fontSize = 50.sp, fontWeight = FontWeight.Light)
        val pillWidth = ((90f + 66f * expansion) * scale).dp
        val pillHeight = ((24f + 40f * expansion) * scale).dp
        Surface(
            modifier = Modifier.align(Alignment.TopCenter).offset(y = ((146f - 39f * expansion) * scale).dp)
                .width(pillWidth).height(pillHeight),
            shape = RoundedCornerShape((12f + 10f * expansion).dp), color = pillColor.copy(alpha = if (materialYouColor) .96f else .95f),
            tonalElevation = 0.dp, shadowElevation = 0.dp
        ) {
            if (expansion > .92f) {
                Column(Modifier.fillMaxSize().padding(horizontal = 7.dp, vertical = 4.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                    Text("${headphoneName.ifBlank { "QCY H3" }} · $currentMode", maxLines = 1, overflow = TextOverflow.Ellipsis, fontSize = 9.sp, lineHeight = 10.sp, color = MaterialTheme.colorScheme.onPrimary, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
                    Spacer(Modifier.height(3.dp))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                        listOf("Desligado", "Adaptativo", "ANC").forEachIndexed { index, key ->
                            val selected = activeChip == index + 1
                            Box(Modifier.weight(1f).clip(CircleShape).background(MaterialTheme.colorScheme.onPrimary.copy(alpha = if (selected) .35f else .14f)).padding(horizontal = 1.dp, vertical = 2.dp), contentAlignment = Alignment.Center) {
                                Text(tx(key), maxLines = 1, overflow = TextOverflow.Ellipsis, fontSize = 7.sp, lineHeight = 8.sp, color = MaterialTheme.colorScheme.onPrimary, textAlign = TextAlign.Center)
                            }
                        }
                    }
                }
            }
        }
    }
}
