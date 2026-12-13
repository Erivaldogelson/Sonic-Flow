package com.sonicflow

import org.junit.Assert.assertEquals
import org.junit.Test

class NowBarIllustrationTest {
    @Test fun initialFrameIsCollapsedAndReducedMotionIsStaticExpanded() {
        assertEquals(NowBarFrame(0f, null), nowBarFrameAt(0L, reducedMotion = false))
        assertEquals(NowBarFrame(1f, null), nowBarFrameAt(3_000L, reducedMotion = true))
    }

    @Test fun accessibilityDescriptionCoversEverySupportedLanguage() {
        val supported = setOf("en", "zh", "ko", "ja", "ru", "af", "kea", "kmb", "pt")
        assertEquals(supported, NowBarTranslations.localized.keys)
    }
}
