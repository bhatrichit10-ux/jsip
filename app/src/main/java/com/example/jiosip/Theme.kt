package com.example.jiosip

import android.os.Build
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp

/** Material 3 motion: emphasized easing curves and the standard duration tokens. */
object Motion {
    val Emphasized = CubicBezierEasing(0.2f, 0f, 0f, 1f)
    val EmphasizedDecelerate = CubicBezierEasing(0.05f, 0.7f, 0.1f, 1f)
    val EmphasizedAccelerate = CubicBezierEasing(0.3f, 0f, 0.8f, 0.15f)
    const val Short = 150
    const val Medium = 300
    const val Long = 500
}

val CallGreen = Color(0xFF1E8E3E)

private val LightColors = lightColorScheme(
    primary = Color(0xFF146C43), onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFA0F4BD), onPrimaryContainer = Color(0xFF002111),
    secondary = Color(0xFF4D6355), onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFCFE9D6), onSecondaryContainer = Color(0xFF0A1F13),
    tertiary = Color(0xFF3B6470), onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFBFE9F8), onTertiaryContainer = Color(0xFF001F27),
    background = Color(0xFFF6FBF5), onBackground = Color(0xFF171D19),
    surface = Color(0xFFF6FBF5), onSurface = Color(0xFF171D19),
    surfaceVariant = Color(0xFFDCE5DC), onSurfaceVariant = Color(0xFF404943),
    outline = Color(0xFF717972), outlineVariant = Color(0xFFC0C9C0),
    surfaceContainerLowest = Color(0xFFFFFFFF), surfaceContainerLow = Color(0xFFF0F5F0),
    surfaceContainer = Color(0xFFEAF0EA), surfaceContainerHigh = Color(0xFFE5EAE4),
    surfaceContainerHighest = Color(0xFFDFE4DE)
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFF85D7A2), onPrimary = Color(0xFF00391F),
    primaryContainer = Color(0xFF005230), onPrimaryContainer = Color(0xFFA0F4BD),
    secondary = Color(0xFFB3CCBA), onSecondary = Color(0xFF1F352A),
    secondaryContainer = Color(0xFF354B3E), onSecondaryContainer = Color(0xFFCFE9D6),
    tertiary = Color(0xFFA3CDDB), onTertiary = Color(0xFF023541),
    tertiaryContainer = Color(0xFF214C58), onTertiaryContainer = Color(0xFFBFE9F8),
    background = Color(0xFF0F1511), onBackground = Color(0xFFDFE4DE),
    surface = Color(0xFF0F1511), onSurface = Color(0xFFDFE4DE),
    surfaceVariant = Color(0xFF404943), onSurfaceVariant = Color(0xFFC0C9C0),
    outline = Color(0xFF8A938B), outlineVariant = Color(0xFF404943),
    surfaceContainerLowest = Color(0xFF0A0F0C), surfaceContainerLow = Color(0xFF171D19),
    surfaceContainer = Color(0xFF1B211D), surfaceContainerHigh = Color(0xFF262B27),
    surfaceContainerHighest = Color(0xFF313632)
)

private val AppShapes = Shapes(
    extraSmall = RoundedCornerShape(4.dp), small = RoundedCornerShape(8.dp), medium = RoundedCornerShape(12.dp),
    large = RoundedCornerShape(16.dp), extraLarge = RoundedCornerShape(28.dp)
)

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun AppTheme(content: @Composable () -> Unit) {
    val dark = isSystemInDarkTheme()
    val ctx = LocalContext.current
    val scheme = when {
        Build.VERSION.SDK_INT >= 31 -> if (dark) dynamicDarkColorScheme(ctx) else dynamicLightColorScheme(ctx)
        dark -> DarkColors
        else -> LightColors
    }
    // Material 3 type scale (display / headline / title / body / label) with the system font.
    MaterialTheme(colorScheme = scheme, shapes = AppShapes, typography = Typography(), motionScheme = MotionScheme.expressive(), content = content)
}
