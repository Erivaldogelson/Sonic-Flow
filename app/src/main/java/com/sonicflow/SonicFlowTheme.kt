package com.sonicflow

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.animateColorAsState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.material3.ColorScheme

/** Visual presets only. They do not own or change connection or device state. */
enum class ThemeStyle(val preferenceValue: String, val label: String) {
    MATERIAL_YOU("material_you", "Material You"),
    ONE_UI_9_5_HYBRID("one_ui_9_5_hybrid", "One UI 9.5 híbrido"),
    COLOR_OS_17_HYBRID("color_os_17_hybrid", "ColorOS 17 híbrido"),
    COMPOSED("composed", "Misturar");

    companion object {
        fun fromPreference(value: String?): ThemeStyle =
            entries.firstOrNull { it.preferenceValue == value } ?: MATERIAL_YOU
    }
}

/** UI-only design tokens shared by the app's Compose screens. */
data class SonicThemeTokens(
    val horizontalPadding: Dp,
    val sectionSpacing: Dp,
    val headerTopPadding: Dp,
    val headerBottomPadding: Dp,
    val headerTitleSize: TextUnit,
    val cardCornerRadius: Dp,
    val controlCornerRadius: Dp,
    val cardContentPadding: Dp,
    val groupedSurface: Color
)

val LocalSonicThemeTokens = compositionLocalOf {
    SonicThemeTokens(
        horizontalPadding = 20.dp,
        sectionSpacing = 14.dp,
        headerTopPadding = 14.dp,
        headerBottomPadding = 16.dp,
        headerTitleSize = 27.sp,
        cardCornerRadius = 24.dp,
        controlCornerRadius = 18.dp,
        cardContentPadding = 16.dp,
        groupedSurface = Color.White
    )
}

/** Animates only visual tokens so switching styles does not disturb app state or ANC motion. */
@Composable
fun rememberSonicThemeTokens(
    style: ThemeStyle,
    oneUiToColorOs: Float,
    colorScheme: ColorScheme
): SonicThemeTokens {
    val blend = oneUiToColorOs.coerceIn(0f, 1f)
    val target = when (style) {
        ThemeStyle.MATERIAL_YOU -> SonicThemeTokens(
            horizontalPadding = 20.dp,
            sectionSpacing = 14.dp,
            headerTopPadding = 14.dp,
            headerBottomPadding = 16.dp,
            headerTitleSize = 27.sp,
            cardCornerRadius = 24.dp,
            controlCornerRadius = 18.dp,
            cardContentPadding = 16.dp,
            groupedSurface = colorScheme.surfaceContainerLow
        )
        ThemeStyle.ONE_UI_9_5_HYBRID -> SonicThemeTokens(
            horizontalPadding = 22.dp,
            sectionSpacing = 13.dp,
            headerTopPadding = 25.dp,
            headerBottomPadding = 18.dp,
            headerTitleSize = 31.sp,
            cardCornerRadius = 25.dp,
            controlCornerRadius = 19.dp,
            cardContentPadding = 18.dp,
            groupedSurface = colorScheme.surfaceContainerLow
        )
        ThemeStyle.COLOR_OS_17_HYBRID -> SonicThemeTokens(
            horizontalPadding = 20.dp,
            sectionSpacing = 16.dp,
            headerTopPadding = 16.dp,
            headerBottomPadding = 20.dp,
            headerTitleSize = 29.sp,
            cardCornerRadius = 31.dp,
            controlCornerRadius = 23.dp,
            cardContentPadding = 18.dp,
            groupedSurface = colorScheme.surfaceContainerHigh
        )
        ThemeStyle.COMPOSED -> SonicThemeTokens(
            horizontalPadding = mix(22.dp, 20.dp, blend),
            sectionSpacing = mix(13.dp, 16.dp, blend),
            headerTopPadding = mix(25.dp, 16.dp, blend),
            headerBottomPadding = mix(18.dp, 20.dp, blend),
            headerTitleSize = (31f + (29f - 31f) * blend).sp,
            cardCornerRadius = mix(25.dp, 31.dp, blend),
            controlCornerRadius = mix(19.dp, 23.dp, blend),
            cardContentPadding = mix(18.dp, 18.dp, blend),
            groupedSurface = lerp(colorScheme.surfaceContainerLow, colorScheme.surfaceContainerHigh, blend)
        )
    }

    val horizontal by animateDpAsState(target.horizontalPadding, spring(stiffness = Spring.StiffnessMediumLow), label = "themeHorizontalPadding")
    val spacing by animateDpAsState(target.sectionSpacing, spring(stiffness = Spring.StiffnessMediumLow), label = "themeSectionSpacing")
    val headerTop by animateDpAsState(target.headerTopPadding, spring(stiffness = Spring.StiffnessMediumLow), label = "themeHeaderTop")
    val headerBottom by animateDpAsState(target.headerBottomPadding, spring(stiffness = Spring.StiffnessMediumLow), label = "themeHeaderBottom")
    val titleSize by animateFloatAsState(target.headerTitleSize.value, spring(stiffness = Spring.StiffnessMediumLow), label = "themeHeaderTitleSize")
    val cardRadius by animateDpAsState(target.cardCornerRadius, spring(stiffness = Spring.StiffnessMediumLow), label = "themeCardRadius")
    val controlRadius by animateDpAsState(target.controlCornerRadius, spring(stiffness = Spring.StiffnessMediumLow), label = "themeControlRadius")
    val contentPadding by animateDpAsState(target.cardContentPadding, spring(stiffness = Spring.StiffnessMediumLow), label = "themeCardPadding")
    val surface by animateColorAsState(target.groupedSurface, spring(stiffness = Spring.StiffnessMediumLow), label = "themeGroupedSurface")

    return target.copy(
        horizontalPadding = horizontal,
        sectionSpacing = spacing,
        headerTopPadding = headerTop,
        headerBottomPadding = headerBottom,
        headerTitleSize = titleSize.sp,
        cardCornerRadius = cardRadius,
        controlCornerRadius = controlRadius,
        cardContentPadding = contentPadding,
        groupedSurface = surface
    )
}

private fun mix(start: Dp, stop: Dp, fraction: Float): Dp = start + (stop - start) * fraction
