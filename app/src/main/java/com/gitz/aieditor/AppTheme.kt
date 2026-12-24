package com.gitz.aieditor

import android.content.Context
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

enum class AppThemeMode(val storedValue: String) {
    DARK("dark"),
    LIGHT("light"),
    SYSTEM("system");

    companion object {
        fun from(value: String?): AppThemeMode =
            entries.firstOrNull { it.storedValue == value } ?: DARK
    }
}

object AppThemeStore {
    private const val PREFS = "gitz_editor_preferences"
    private const val KEY_THEME = "app_theme"

    fun read(context: Context): AppThemeMode =
        AppThemeMode.from(
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .getString(KEY_THEME, AppThemeMode.DARK.storedValue)
        )

    fun write(context: Context, mode: AppThemeMode) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putString(KEY_THEME, mode.storedValue).apply()
    }
}

val LocalAppThemeMode = compositionLocalOf { AppThemeMode.DARK }
val LocalSetAppThemeMode = staticCompositionLocalOf<(AppThemeMode) -> Unit> { {} }

@Composable
fun ProvideAppTheme(
    mode: AppThemeMode,
    onModeChange: (AppThemeMode) -> Unit,
    content: @Composable () -> Unit
) {
    val systemDark = isSystemInDarkTheme()
    val useDark = when (mode) {
        AppThemeMode.DARK -> true
        AppThemeMode.LIGHT -> false
        AppThemeMode.SYSTEM -> systemDark
    }
    val colors = if (useDark) {
        darkColorScheme(
            primary = Color(0xFF8B5CF6),
            background = Color(0xFF090B10),
            surface = Color(0xFF151923),
            onBackground = Color.White,
            onSurface = Color.White
        )
    } else {
        lightColorScheme(
            primary = Color(0xFF7042C8),
            background = Color(0xFFF7F7FA),
            surface = Color.White,
            onBackground = Color(0xFF171923),
            onSurface = Color(0xFF171923)
        )
    }

    CompositionLocalProvider(
        LocalAppThemeMode provides mode,
        LocalSetAppThemeMode provides onModeChange
    ) {
        MaterialTheme(colorScheme = colors, content = content)
    }
}
