package com.fanix.connect.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

val Cyan = Color(0xFF22D3EE)
val Green = Color(0xFF22C55E)
val Red = Color(0xFFEF4444)
val Orange = Color(0xFFF59E0B)

@Immutable
class Fx(
    val bgTop: Color,
    val bgBottom: Color,
    val card: Color,
    val cardBorder: Color,
    val text: Color,
    val sub: Color,
)

val DarkFx = Fx(
    bgTop = Color(0xFF0B1A33), bgBottom = Color(0xFF05080F),
    card = Color(0xFF111B30), cardBorder = Color(0xFF1E2C4A),
    text = Color(0xFFEAF2FF), sub = Color(0xFF8DA2C4),
)
val LightFx = Fx(
    bgTop = Color(0xFFDDEEFF), bgBottom = Color(0xFFF8FBFF),
    card = Color(0xFFFFFFFF), cardBorder = Color(0xFFD5E2F5),
    text = Color(0xFF0E1A2F), sub = Color(0xFF52627F),
)

val LocalFx = staticCompositionLocalOf { DarkFx }

@Composable
fun FanixTheme(dark: Boolean, lang: String, content: @Composable () -> Unit) {
    val fx = if (dark) DarkFx else LightFx
    val scheme = if (dark) {
        darkColorScheme(
            primary = Cyan, onPrimary = Color(0xFF00222A),
            background = fx.bgBottom, onBackground = fx.text,
            surface = fx.card, onSurface = fx.text,
            surfaceVariant = fx.card, onSurfaceVariant = fx.sub,
            outline = fx.cardBorder,
        )
    } else {
        lightColorScheme(
            primary = Color(0xFF0891B2), onPrimary = Color.White,
            background = fx.bgBottom, onBackground = fx.text,
            surface = fx.card, onSurface = fx.text,
            surfaceVariant = fx.card, onSurfaceVariant = fx.sub,
            outline = fx.cardBorder,
        )
    }
    CompositionLocalProvider(LocalFx provides fx, LocalLang provides lang) {
        MaterialTheme(colorScheme = scheme, content = content)
    }
}
