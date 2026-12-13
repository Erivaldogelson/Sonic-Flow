package com.sonicflow

import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import org.junit.Rule
import org.junit.Test

class NowBarIllustrationComposeTest {
    @get:Rule val compose = createComposeRule()

    @Test fun nowBarIllustrationRendersStaticExpandedStateForReducedMotion() {
        compose.setContent {
            MaterialTheme {
                NowBarIllustration("Meu QCY H3", "Adaptive", false, { it }, reducedMotionOverride = true)
            }
        }
        compose.onNodeWithContentDescription("Tela de bloqueio em que a Now Bar expande mostrando os modos de ANC e volta ao normal").fetchSemanticsNode()
        compose.onNodeWithText("Meu QCY H3 · Adaptive").fetchSemanticsNode()
        compose.onNodeWithText("ANC").fetchSemanticsNode()
    }
}
