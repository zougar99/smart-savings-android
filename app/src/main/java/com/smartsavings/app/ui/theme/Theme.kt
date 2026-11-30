package com.smartsavings.app.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp

// Brand palette: deep indigo primary, emerald secondary, amber accent.
private val LightColors = lightColorScheme(
    primary = Color(0xFF2B5CE6),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFDCE4FF),
    onPrimaryContainer = Color(0xFF0B2370),
    secondary = Color(0xFF0E9F6E),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFD3F5E7),
    onSecondaryContainer = Color(0xFF003D29),
    tertiary = Color(0xFFE8A317),
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFFFEFC9),
    onTertiaryContainer = Color(0xFF4A3200),
    background = Color(0xFFF4F6FC),
    onBackground = Color(0xFF111827),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF111827),
    surfaceVariant = Color(0xFFE7ECF7),
    onSurfaceVariant = Color(0xFF4B5568),
    outline = Color(0xFF98A2B3),
    error = Color(0xFFD92D20),
    onError = Color.White,
    errorContainer = Color(0xFFFFE4E1),
    onErrorContainer = Color(0xFF7A1C14)
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFF9DB7FF),
    onPrimary = Color(0xFF0B2370),
    primaryContainer = Color(0xFF1B3AA8),
    onPrimaryContainer = Color(0xFFDCE4FF),
    secondary = Color(0xFF5BD9A8),
    onSecondary = Color(0xFF003D29),
    secondaryContainer = Color(0xFF065F46),
    onSecondaryContainer = Color(0xFFD3F5E7),
    tertiary = Color(0xFFFFCC66),
    onTertiary = Color(0xFF4A3200),
    tertiaryContainer = Color(0xFF6B4A00),
    onTertiaryContainer = Color(0xFFFFEFC9),
    background = Color(0xFF0C1220),
    onBackground = Color(0xFFE8EEFC),
    surface = Color(0xFF141C2D),
    onSurface = Color(0xFFE8EEFC),
    surfaceVariant = Color(0xFF1F2A3E),
    onSurfaceVariant = Color(0xFFAAB6CC),
    outline = Color(0xFF5B687F),
    error = Color(0xFFFFB4AB),
    onError = Color(0xFF690005),
    errorContainer = Color(0xFF93000A),
    onErrorContainer = Color(0xFFFFDAD6)
)

private val OceanColors = lightColorScheme(
    primary = Color(0xFF0077B6),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFCAF0F8),
    onPrimaryContainer = Color(0xFF003049),
    secondary = Color(0xFF00B4D8),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFD8F3FF),
    onSecondaryContainer = Color(0xFF003049),
    tertiary = Color(0xFFFFB703),
    background = Color(0xFFF1FAFE),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF102A43),
    surfaceVariant = Color(0xFFD9EEF7),
    onSurfaceVariant = Color(0xFF486581)
)

private val SmartShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(30.dp)
)

@Composable
fun SmartSavingsTheme(
    appearance: String = "system",
    dynamicColor: Boolean = false,
    content: @Composable () -> Unit
) {
    val dark = when (appearance) {
        "dark" -> true
        "light", "ocean" -> false
        else -> isSystemInDarkTheme()
    }
    val context = LocalContext.current
    val colors = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        appearance == "ocean" -> OceanColors
        dark -> DarkColors
        else -> LightColors
    }
    MaterialTheme(
        colorScheme = colors,
        typography = SmartTypography,
        shapes = SmartShapes,
        content = content
    )
}
