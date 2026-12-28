package com.photoai.prioritymode.v9

import android.content.Context
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

object ThemeStore {
    private const val PREF = "pm_v9_theme"

    private fun p(c: Context) = c.getSharedPreferences(PREF, Context.MODE_PRIVATE)

    fun load(c: Context): AppearanceConfig {
        val prefs = p(c)
        val preset = AppearanceCatalog.presetById(prefs.getString("preset_id", "editorial"))
        return AppearanceConfig(
            presetId = preset.id,
            accentArgb = prefs.getLong("accent_argb", preset.defaultAccent),
            dialStyle = AppearanceCatalog.parseDial(prefs.getString("dial_style", null), preset.defaultDial),
            cardStyle = AppearanceCatalog.parseCard(prefs.getString("card_style", null), preset.defaultCard),
            headerStyle = AppearanceCatalog.parseHeader(prefs.getString("header_style", null), preset.defaultHeader),
            cornerRadiusDp = prefs.getInt("corner_radius_dp", 20).coerceIn(4, 28),
            showFocus = prefs.getBoolean("show_focus", true),
            showTasks = prefs.getBoolean("show_tasks", true),
            showMetrics = prefs.getBoolean("show_metrics", true),
            showHabits = prefs.getBoolean("show_habits", true),
            showDock = prefs.getBoolean("show_dock", true)
        )
    }

    fun save(c: Context, cfg: AppearanceConfig) {
        p(c).edit()
            .putString("preset_id", cfg.presetId)
            .putLong("accent_argb", cfg.accentArgb)
            .putString("dial_style", cfg.dialStyle.name)
            .putString("card_style", cfg.cardStyle.name)
            .putString("header_style", cfg.headerStyle.name)
            .putInt("corner_radius_dp", cfg.clampedRadiusDp)
            .putBoolean("show_focus", cfg.showFocus)
            .putBoolean("show_tasks", cfg.showTasks)
            .putBoolean("show_metrics", cfg.showMetrics)
            .putBoolean("show_habits", cfg.showHabits)
            .putBoolean("show_dock", cfg.showDock)
            .apply()
    }

    fun isOnboardingDone(c: Context): Boolean = p(c).getBoolean("onboarding_done", false)
    fun setOnboardingDone(c: Context, done: Boolean) = p(c).edit().putBoolean("onboarding_done", done).apply()
}

data class PmColors(
    val isDark: Boolean,
    val bg: Color,
    val surface: Color,
    val surfaceSoft: Color,
    val border: Color,
    val text: Color,
    val muted: Color,
    val accent: Color,
    val onAccent: Color,
    val high: Color = Color(0xFFE85D54),
    val medium: Color = Color(0xFFD9A441),
    val low: Color = Color(0xFF6B9E78)
)

fun AppearanceConfig.toPmColors(): PmColors {
    val pr = preset
    return PmColors(
        isDark = pr.isDark,
        bg = Color(pr.bg),
        surface = Color(pr.surface),
        surfaceSoft = Color(pr.surfaceSoft),
        border = Color(pr.border),
        text = Color(pr.text),
        muted = Color(pr.muted),
        accent = Color(accentArgb),
        onAccent = Color(onAccentArgb)
    )
}

val LocalPmColors = staticCompositionLocalOf { AppearanceConfig().toPmColors() }
val LocalAppearance = staticCompositionLocalOf { AppearanceConfig() }

@Composable
fun PriorityV9Theme(config: AppearanceConfig, content: @Composable () -> Unit) {
    val c = config.toPmColors()
    val scheme = if (c.isDark) {
        darkColorScheme(
            primary = c.accent,
            onPrimary = c.onAccent,
            background = c.bg,
            onBackground = c.text,
            surface = c.surface,
            onSurface = c.text,
            surfaceVariant = c.surfaceSoft,
            onSurfaceVariant = c.muted,
            outline = c.border,
            secondary = c.accent,
            onSecondary = c.onAccent
        )
    } else {
        lightColorScheme(
            primary = c.accent,
            onPrimary = c.onAccent,
            background = c.bg,
            onBackground = c.text,
            surface = c.surface,
            onSurface = c.text,
            surfaceVariant = c.surfaceSoft,
            onSurfaceVariant = c.muted,
            outline = c.border,
            secondary = c.accent,
            onSecondary = c.onAccent
        )
    }
    CompositionLocalProvider(LocalPmColors provides c, LocalAppearance provides config) {
        MaterialTheme(colorScheme = scheme, content = content)
    }
}

/** Adaptive card honoring the user's chosen CardStyle and corner roundness. */
@Composable
fun PmCard(
    modifier: Modifier = Modifier,
    softTint: Boolean = false,
    padding: PaddingValues = PaddingValues(16.dp),
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val c = LocalPmColors.current
    val cfg = LocalAppearance.current
    val shape = RoundedCornerShape(cfg.clampedRadiusDp.dp)

    val containerColor = when (cfg.cardStyle) {
        CardStyle.BORDERLESS -> if (softTint) c.surfaceSoft else Color.Transparent
        CardStyle.GLASS -> if (c.isDark) Color.White.copy(alpha = if (softTint) 0.08f else 0.05f)
        else Color.White.copy(alpha = if (softTint) 0.85f else 0.68f)
        CardStyle.HAIRLINE, CardStyle.SOFT -> if (softTint) c.surfaceSoft else c.surface
    }
    val border = when (cfg.cardStyle) {
        CardStyle.HAIRLINE, CardStyle.GLASS -> BorderStroke(1.dp, c.border)
        CardStyle.BORDERLESS -> if (softTint) BorderStroke(1.dp, c.border.copy(alpha = 0.7f)) else null
        CardStyle.SOFT -> null
    }

    if (onClick != null) {
        Surface(
            modifier = modifier.fillMaxWidth(),
            shape = shape,
            color = containerColor,
            contentColor = c.text,
            border = border,
            onClick = onClick
        ) {
            Column(modifier = Modifier.padding(padding), content = content)
        }
    } else {
        Surface(
            modifier = modifier.fillMaxWidth(),
            shape = shape,
            color = containerColor,
            contentColor = c.text,
            border = border
        ) {
            Column(modifier = Modifier.padding(padding), content = content)
        }
    }
}
