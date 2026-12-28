package com.photoai.prioritymode.v9

import com.photoai.prioritymode.PriorityLogic

enum class DialStyle(val label: String) {
    RING("Minimal Ring"),
    TICKS("Braun Ticks"),
    DOTTED("Dotted Arc"),
    SLIM("Slim Bar")
}

enum class CardStyle(val label: String) {
    SOFT("Soft Cards"),
    HAIRLINE("Hairline"),
    BORDERLESS("Zen Open"),
    GLASS("Frosted")
}

enum class HeaderStyle(val label: String) {
    SERIF("Serif Greeting"),
    DATE("Bold Date"),
    CLOCK("Big Clock"),
    MINIMAL("Minimal")
}

enum class FontStyle(val label: String) {
    DEFAULT("Clean Sans"),
    SERIF("Editorial Serif"),
    MONO("Precision Mono")
}

val DEFAULT_MODULE_ORDER = listOf("focus", "metrics", "tasks", "habits", "dock")
val CURRENCY_OPTIONS = listOf("₹", "$", "€", "£")

data class ThemePreset(
    val id: String,
    val name: String,
    val tag: String,
    val isDark: Boolean,
    val bg: Long,
    val surface: Long,
    val surfaceSoft: Long,
    val border: Long,
    val text: Long,
    val muted: Long,
    val defaultAccent: Long,
    val defaultDial: DialStyle,
    val defaultCard: CardStyle,
    val defaultHeader: HeaderStyle
)

data class AccentSwatch(val name: String, val argb: Long)

data class AppearanceConfig(
    val presetId: String = "editorial",
    val accentArgb: Long = 0xFF5F7161,
    val dialStyle: DialStyle = DialStyle.RING,
    val cardStyle: CardStyle = CardStyle.HAIRLINE,
    val headerStyle: HeaderStyle = HeaderStyle.SERIF,
    val fontStyle: FontStyle = FontStyle.DEFAULT,
    val cornerRadiusDp: Int = 20,
    val showFocus: Boolean = true,
    val showTasks: Boolean = true,
    val showMetrics: Boolean = true,
    val showHabits: Boolean = true,
    val showDock: Boolean = true,
    val monoIcons: Boolean = false,
    val currencySymbol: String = "₹",
    val hideBalances: Boolean = false,
    val autoThemeByMode: Boolean = false,
    val followSystemDark: Boolean = false,
    val hapticsEnabled: Boolean = true,
    val moduleOrder: List<String> = DEFAULT_MODULE_ORDER
) {
    val preset: ThemePreset get() = AppearanceCatalog.presetById(presetId)
    val clampedRadiusDp: Int get() = cornerRadiusDp.coerceIn(4, 28)
    val safeCurrency: String get() = currencySymbol.takeIf { it in CURRENCY_OPTIONS } ?: "₹"
    val normalizedModuleOrder: List<String> get() {
        val valid = moduleOrder.filter { it in DEFAULT_MODULE_ORDER }.distinct()
        return valid + DEFAULT_MODULE_ORDER.filter { it !in valid }
    }
    val onAccentArgb: Long get() = PriorityLogic.readableOn(
        accentArgb.toInt(),
        darkInk = 0xFF111111.toInt(),
        lightInk = 0xFFFFFFFF.toInt()
    ).toLong() and 0xFFFFFFFFL

    fun withPreset(preset: ThemePreset): AppearanceConfig = copy(
        presetId = preset.id,
        accentArgb = preset.defaultAccent,
        dialStyle = preset.defaultDial,
        cardStyle = preset.defaultCard,
        headerStyle = preset.defaultHeader
    )

    fun moveModule(key: String, delta: Int): AppearanceConfig {
        val list = normalizedModuleOrder.toMutableList()
        val idx = list.indexOf(key)
        if (idx < 0) return this
        val target = (idx + delta).coerceIn(0, list.lastIndex)
        if (target == idx) return this
        val item = list.removeAt(idx)
        list.add(target, item)
        return copy(moduleOrder = list)
    }

    fun summaryLine(): String =
        "${preset.name} · ${dialStyle.label} · ${cardStyle.label} · ${fontStyle.label} · ${clampedRadiusDp}dp"
}

object AppearanceCatalog {
    val presets: List<ThemePreset> = listOf(
        ThemePreset(
            id = "editorial",
            name = "Warm Editorial",
            tag = "Light · Calm",
            isDark = false,
            bg = 0xFFF7F5F0,
            surface = 0xFFFFFFFF,
            surfaceSoft = 0xFFE6ECE3,
            border = 0xFFE3DDD2,
            text = 0xFF18181B,
            muted = 0xFF6B675E,
            defaultAccent = 0xFF5F7161,
            defaultDial = DialStyle.RING,
            defaultCard = CardStyle.HAIRLINE,
            defaultHeader = HeaderStyle.SERIF
        ),
        ThemePreset(
            id = "oled",
            name = "OLED Mono",
            tag = "Pure Black",
            isDark = true,
            bg = 0xFF000000,
            surface = 0xFF0B0B0B,
            surfaceSoft = 0xFF141414,
            border = 0xFF262626,
            text = 0xFFF5F5F5,
            muted = 0xFF8C8C8C,
            defaultAccent = 0xFFFF5A36,
            defaultDial = DialStyle.DOTTED,
            defaultCard = CardStyle.BORDERLESS,
            defaultHeader = HeaderStyle.CLOCK
        ),
        ThemePreset(
            id = "swiss",
            name = "Swiss Paper",
            tag = "Braun · Light",
            isDark = false,
            bg = 0xFFFAF9F6,
            surface = 0xFFFFFFFF,
            surfaceSoft = 0xFFF2F0EA,
            border = 0xFFD9D6CE,
            text = 0xFF111111,
            muted = 0xFF64625D,
            defaultAccent = 0xFFC92A1D,
            defaultDial = DialStyle.TICKS,
            defaultCard = CardStyle.HAIRLINE,
            defaultHeader = HeaderStyle.DATE
        ),
        ThemePreset(
            id = "zen",
            name = "Zen Mist",
            tag = "Ultra Sparse",
            isDark = false,
            bg = 0xFFF4F4F2,
            surface = 0xFFECECE8,
            surfaceSoft = 0xFFE8ECE6,
            border = 0xFFDEDEDA,
            text = 0xFF1C1C1E,
            muted = 0xFF6E6E73,
            defaultAccent = 0xFF5F7161,
            defaultDial = DialStyle.SLIM,
            defaultCard = CardStyle.BORDERLESS,
            defaultHeader = HeaderStyle.SERIF
        ),
        ThemePreset(
            id = "espresso",
            name = "Warm Espresso",
            tag = "Cozy Dark",
            isDark = true,
            bg = 0xFF141210,
            surface = 0xFF1D1A17,
            surfaceSoft = 0xFF26211C,
            border = 0xFF322C26,
            text = 0xFFF2ECE4,
            muted = 0xFF9E9386,
            defaultAccent = 0xFFD9825B,
            defaultDial = DialStyle.RING,
            defaultCard = CardStyle.SOFT,
            defaultHeader = HeaderStyle.SERIF
        ),
        ThemePreset(
            id = "leica",
            name = "Dot Leica",
            tag = "OLED Pro",
            isDark = true,
            bg = 0xFF050505,
            surface = 0xFF101010,
            surfaceSoft = 0xFF171717,
            border = 0xFF2C2C2C,
            text = 0xFFFAFAFA,
            muted = 0xFF8E8E93,
            defaultAccent = 0xFFFF3B30,
            defaultDial = DialStyle.DOTTED,
            defaultCard = CardStyle.HAIRLINE,
            defaultHeader = HeaderStyle.CLOCK
        ),
        ThemePreset(
            id = "slate",
            name = "Nord Slate",
            tag = "Cool Dark",
            isDark = true,
            bg = 0xFF0E131B,
            surface = 0xFF161D28,
            surfaceSoft = 0xFF1D2634,
            border = 0xFF283447,
            text = 0xFFEEF2F7,
            muted = 0xFF8FA0B5,
            defaultAccent = 0xFF7DD3FC,
            defaultDial = DialStyle.RING,
            defaultCard = CardStyle.SOFT,
            defaultHeader = HeaderStyle.DATE
        ),
        ThemePreset(
            id = "obsidian",
            name = "Obsidian Mint",
            tag = "Glass Dark",
            isDark = true,
            bg = 0xFF090C12,
            surface = 0xFF131922,
            surfaceSoft = 0xFF14231E,
            border = 0xFF24303F,
            text = 0xFFF3F6FA,
            muted = 0xFF8A97A8,
            defaultAccent = 0xFF34D399,
            defaultDial = DialStyle.RING,
            defaultCard = CardStyle.GLASS,
            defaultHeader = HeaderStyle.SERIF
        )
    )

    val accents: List<AccentSwatch> = listOf(
        AccentSwatch("Signal Coral", 0xFFFF5A36),
        AccentSwatch("Braun Red", 0xFFC92A1D),
        AccentSwatch("Sage Olive", 0xFF5F7161),
        AccentSwatch("Terracotta", 0xFFD9825B),
        AccentSwatch("Emerald", 0xFF34D399),
        AccentSwatch("Acid Lime", 0xFFB7F04F),
        AccentSwatch("Nord Sky", 0xFF7DD3FC),
        AccentSwatch("Ink Mono", 0xFF18181B),
        AccentSwatch("Pure Bone", 0xFFF5F5F5)
    )

    fun presetById(id: String?): ThemePreset =
        presets.firstOrNull { it.id == id } ?: presets.first()

    /** Automatically maps Focus Mode -> curated theme when autoThemeByMode is enabled. */
    fun presetIdForMode(mode: String): String = when (mode.lowercase()) {
        "work" -> "swiss"
        "study" -> "zen"
        "sleep" -> "oled"
        "driving" -> "leica"
        "personal" -> "espresso"
        "emergency" -> "obsidian"
        else -> "editorial"
    }

    /** Parses a #RRGGBB or RRGGBB hex string into an opaque ARGB Long, or null if invalid. */
    fun parseHexColor(raw: String): Long? {
        val clean = raw.trim().removePrefix("#").uppercase()
        if (!clean.matches(Regex("[0-9A-F]{6}"))) return null
        return (0xFF000000L or clean.toLong(16))
    }

    fun isBackupStale(lastBackupAtMs: Long, nowMs: Long, maxAgeDays: Int = 14): Boolean {
        if (lastBackupAtMs <= 0L) return true
        return (nowMs - lastBackupAtMs) > maxAgeDays * 86_400_000L
    }

    fun parseDial(name: String?, fallback: DialStyle = DialStyle.RING): DialStyle =
        DialStyle.entries.firstOrNull { it.name == name } ?: fallback

    fun parseCard(name: String?, fallback: CardStyle = CardStyle.HAIRLINE): CardStyle =
        CardStyle.entries.firstOrNull { it.name == name } ?: fallback

    fun parseHeader(name: String?, fallback: HeaderStyle = HeaderStyle.SERIF): HeaderStyle =
        HeaderStyle.entries.firstOrNull { it.name == name } ?: fallback

    fun parseFont(name: String?, fallback: FontStyle = FontStyle.DEFAULT): FontStyle =
        FontStyle.entries.firstOrNull { it.name == name } ?: fallback
}

object OnboardingLogic {
    data class PermissionStatus(
        val key: String,
        val required: Boolean,
        val granted: Boolean
    )

    fun shouldShowOnboarding(onboardingDone: Boolean): Boolean = !onboardingDone

    fun requiredCount(items: List<PermissionStatus>): Pair<Int, Int> {
        val req = items.filter { it.required }
        return req.count { it.granted } to req.size
    }

    fun allRequiredGranted(items: List<PermissionStatus>): Boolean =
        items.filter { it.required }.all { it.granted }
}
