package dev.kapture.x.ui

import android.os.Build
import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat

private val Night = darkColorScheme(
    background = Color(0xFF0F1115), surface = Color(0xFF1A1D24),
    surfaceContainer = Color(0xFF1A1D24), surfaceContainerHigh = Color(0xFF222731),
    surfaceVariant = Color(0xFF2A2F3A),
    outline = Color(0xFF2A2F3A), outlineVariant = Color(0xFF2A2F3A),
    onBackground = Color(0xFFF4F6F8), onSurface = Color(0xFFF4F6F8),
    onSurfaceVariant = Color(0xFF8E95A2),
    primary = Color(0xFFFF3B30), onPrimary = Color.Black,
    secondary = Color(0xFF00E5FF), onSecondary = Color.Black,
    secondaryContainer = Color(0xFF12333C), onSecondaryContainer = Color(0xFF97F2FE),
    tertiary = Color(0xFF32D74B), error = Color(0xFFFF837B)
)

private val Day = lightColorScheme(
    background = Color(0xFFF8F9FA), surface = Color.White,
    surfaceContainer = Color.White, surfaceContainerHigh = Color(0xFFF1F5F9),
    surfaceVariant = Color(0xFFE2E8F0),
    outline = Color(0xFFE2E8F0), outlineVariant = Color(0xFFE2E8F0),
    onBackground = Color(0xFF0F172A), onSurface = Color(0xFF0F172A),
    onSurfaceVariant = Color(0xFF64748B),
    primary = Color(0xFFE63946), onPrimary = Color.Black,
    secondary = Color(0xFF2563EB), onSecondary = Color.White,
    secondaryContainer = Color(0xFFDDEAFF), onSecondaryContainer = Color(0xFF153C88),
    tertiary = Color(0xFF11762B), error = Color(0xFFB5212D)
)

@Composable
internal fun KaptureTheme(theme: String, content: @Composable () -> Unit) {
    val dark = when (theme) {
        "Dark", "AMOLED" -> true
        "Light" -> false
        else -> isSystemInDarkTheme()
    }
    val scheme = when {
        theme == "Dynamic" && Build.VERSION.SDK_INT >= 31 -> {
            val colors = if (dark) dynamicDarkColorScheme(LocalContext.current)
            else dynamicLightColorScheme(LocalContext.current)
            colors.copy(secondary = colors.primary, onSecondary = colors.onPrimary,
                primary = if (dark) Night.primary else Day.primary, onPrimary = Color.Black)
        }
        theme == "AMOLED" -> Night.copy(background = Color.Black, surface = Night.background)
        dark -> Night
        else -> Day
    }
    val window = LocalActivity.current?.window
    val view = LocalView.current
    SideEffect {
        if (window != null) {
            WindowCompat.getInsetsController(window, view).apply {
                isAppearanceLightStatusBars = !dark
                isAppearanceLightNavigationBars = !dark
            }
        }
    }
    MaterialTheme(
        colorScheme = scheme,
        shapes = Shapes(medium = RoundedCornerShape(18.dp), large = RoundedCornerShape(24.dp)),
        content = content
    )
}

/** Original 24-unit stroked icons. Each path is parsed at most once. */
internal enum class Mark(path: String) {
    Home("M3 10 L12 2.8 L21 10 V19.5 Q21 21 19.5 21 H15 V14 H9 V21 H4.5 Q3 21 3 19.5 Z"),
    Library("M6 4 H18 M4 8 H20 Q22 8 22 10 V19 Q22 21 20 21 H4 Q2 21 2 19 V10 Q2 8 4 8 Z M10.5 12 L15 14.5 L10.5 17 Z"),
    Tools("M3 4 H10 V11 H3 Z M14 14 H21 V21 H14 Z M3 15 H10 V21 H3 Z M14 7 H22 M18 3 V11"),
    Live("M5 5 Q-1 12 5 19 M19 5 Q25 12 19 19 M8 8 Q4.5 12 8 16 M16 8 Q19.5 12 16 16 M12 10 A2 2 0 1 1 11.99 10 Z"),
    Settings("M3 5 H13 M17 5 H21 M3 12 H7 M11 12 H21 M3 19 H13 M17 19 H21 M15 3 A2 2 0 1 1 14.99 3 Z M9 10 A2 2 0 1 1 8.99 10 Z M15 17 A2 2 0 1 1 14.99 17 Z"),
    Down("M6 9 L12 15 L18 9"),
    Next("M9 6 L15 12 L9 18"),
    Check("M4 12 L9 17 L20 6"),
    Video("M4 5 H14 Q16 5 16 7 V17 Q16 19 14 19 H4 Q2 19 2 17 V7 Q2 5 4 5 Z M16 10 L22 6.5 V17.5 L16 14"),
    Audio("M3 10 V14 M7.5 6 V18 M12 3 V21 M16.5 8 V16 M21 10 V14"),
    Screen("M4 4 H20 Q22 4 22 6 V16 Q22 18 20 18 H4 Q2 18 2 16 V6 Q2 4 4 4 Z M8 21 H16"),
    Fps("M3 8 V5 Q3 3 5 3 H8 M16 3 H19 Q21 3 21 5 V8 M21 16 V19 Q21 21 19 21 H16 M8 21 H5 Q3 21 3 19 V16 M10 8 L16 12 L10 16 Z"),
    Storage("M2 14 L5 5 H19 L22 14 V18 Q22 20 20 20 H4 Q2 20 2 18 Z M2 13 H22 M6 16.5 H8 M11 16.5 H11.1"),
    Pause("M8 5 V19 M16 5 V19"),
    Play("M7 4 L20 12 L7 20 Z"),
    Clock("M12 4 A9 9 0 1 1 11.99 4 Z M12 8 V13 L15 15 M10 1 H14"),
    Layers("M2 8 L12 3 L22 8 L12 13 Z M2 12 L12 17 L22 12 M2 16 L12 21 L22 16"),
    Shield("M12 2 L21 6 Q21 18 12 22 Q3 18 3 6 Z M8 12 L11 15 L16 9");

    val image by lazy {
        ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f).apply {
            addPath(
                pathData = PathParser().parsePathString(path).toNodes(),
                stroke = SolidColor(Color.Black), strokeLineWidth = 1.85f,
                strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round
            )
        }.build()
    }
}

@Composable
internal fun Glyph(mark: Mark, size: Dp = 22.dp, tint: Color = LocalContentColor.current) {
    Icon(mark.image, contentDescription = null, modifier = Modifier.size(size), tint = tint)
}
