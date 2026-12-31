package dev.kapture.x.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.luminance
import org.junit.Assert.assertTrue
import org.junit.Test

class ThemeContrastTest {
    @Test fun textStaysReadableAcrossBrandedSurfaces() {
        for (scheme in listOf(KaptureDark, KaptureLight)) {
            readable(scheme.onPrimary, scheme.primary)
            readable(scheme.onSecondary, scheme.secondary)
            readable(scheme.onSecondaryContainer, scheme.secondaryContainer)
            readable(scheme.onBackground, scheme.background)
            readable(scheme.onSurface, scheme.surface)
            readable(scheme.onSurfaceVariant, scheme.surface)
            readable(scheme.secondary, scheme.surface)
        }
        val topEdge = KaptureColors.Blood.copy(alpha = 0.52f).compositeOver(KaptureColors.Carbon)
        readable(KaptureDark.onSurfaceVariant, topEdge)
        readable(KaptureColors.Carbon, KaptureColors.Silver)
    }

    private fun readable(ink: Color, background: Color) {
        val a = ink.luminance()
        val b = background.luminance()
        val contrast = (maxOf(a, b) + 0.05f) / (minOf(a, b) + 0.05f)
        assertTrue("Contrast of $ink on $background was $contrast", contrast >= 4.5f)
    }
}
