package file.manager.app.ui

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import file.manager.app.AppSettings
import file.manager.app.ThemeMode

fun Context.findActivity(): Activity? {
    var c: Context? = this
    while (c is ContextWrapper) {
        if (c is Activity) return c
        c = c.baseContext
    }
    return null
}

private fun buildScheme(accent: Color, dark: Boolean, amoled: Boolean): ColorScheme {
    val bg = when {
        dark && amoled -> Color.Black
        dark -> Color(0xFF111316)
        else -> Color(0xFFFAFAFC)
    }
    val on = if (dark) Color(0xFFE5E7EB) else Color(0xFF16181D)
    val primary = if (dark) lerp(accent, Color.White, 0.18f) else accent
    val onPrimary = if (primary.luminance() > 0.5f) Color.Black else Color.White
    val container = lerp(bg, accent, if (dark) 0.30f else 0.16f)
    val base = if (dark) darkColorScheme() else lightColorScheme()
    return base.copy(
        primary = primary,
        onPrimary = onPrimary,
        primaryContainer = container,
        onPrimaryContainer = on,
        secondary = primary,
        onSecondary = onPrimary,
        secondaryContainer = container,
        onSecondaryContainer = on,
        tertiary = primary,
        onTertiary = onPrimary,
        background = bg,
        onBackground = on,
        surface = bg,
        onSurface = on,
        surfaceVariant = lerp(bg, on, 0.08f),
        onSurfaceVariant = lerp(on, bg, 0.30f),
        surfaceTint = primary,
        outline = lerp(on, bg, 0.55f),
        outlineVariant = lerp(on, bg, 0.80f),
        surfaceContainerLowest = bg,
        surfaceContainerLow = lerp(bg, on, 0.03f),
        surfaceContainer = lerp(bg, on, 0.05f),
        surfaceContainerHigh = lerp(bg, on, 0.08f),
        surfaceContainerHighest = lerp(bg, on, 0.11f),
    )
}

@Composable
fun FileManagerTheme(settings: AppSettings, content: @Composable () -> Unit) {
    val systemDark = isSystemInDarkTheme()
    val dark = when (settings.themeMode) {
        ThemeMode.SYSTEM -> systemDark
        ThemeMode.LIGHT -> false
        ThemeMode.DARK, ThemeMode.AMOLED -> true
    }
    val amoled = settings.themeMode == ThemeMode.AMOLED
    val ctx = LocalContext.current
    val scheme = if (settings.dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        val base = if (dark) dynamicDarkColorScheme(ctx) else dynamicLightColorScheme(ctx)
        if (amoled) base.copy(background = Color.Black, surface = Color.Black) else base
    } else {
        buildScheme(Color(settings.accent), dark, amoled)
    }
    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = view.context.findActivity()?.window ?: return@SideEffect
            val controller = WindowCompat.getInsetsController(window, view)
            controller.isAppearanceLightStatusBars = !dark
            controller.isAppearanceLightNavigationBars = !dark
        }
    }
    MaterialTheme(colorScheme = scheme, typography = Typography(), content = content)
}
