package com.nexusremote.controller.ui.theme

import android.content.Context
import androidx.compose.ui.graphics.Color

enum class NexusBackgroundStyle(
    val key: String,
    val label: String,
    val subtitle: String,
    val topColor: Color,
    val midColor: Color,
    val bottomColor: Color,
    val primaryGlow: Color,
    val secondaryGlow: Color,
    val isPureClear: Boolean = false,
    val isAnimeDark: Boolean = false,
    val isCobaltLiquid: Boolean = false,
    val isConanComic: Boolean = false,
    val isSaitamaComic: Boolean = false,
    val isCrimsonLady: Boolean = false,
    val isMangaPaper: Boolean = false,
    val isRobotGlass: Boolean = false
) {
    MANGA_KERTAS_KOMIK(
        key = "MANGA_KERTAS_KOMIK",
        label = "Manga Kertas Komik",
        subtitle = "Kertas manga krem vintage · border tinta hitam tebal & bayangan komik",
        topColor = Color(0xFFFBF4E6),
        midColor = Color(0xFFF1E4CD),
        bottomColor = Color(0xFFE6D5B6),
        primaryGlow = Color(0xFF111111),
        secondaryGlow = Color(0xFF544738),
        isMangaPaper = true
    ),
    KACA_GELAP_ANIME(
        key = "KACA_GELAP_ANIME",
        label = "Kaca Gelap Anime",
        subtitle = "Kaca asap gelap monokrom · ilustrasi anime & aksen ///",
        topColor = Color(0xFF0A0B0E),
        midColor = Color(0xFF050608),
        bottomColor = Color(0xFF020203),
        primaryGlow = Color(0xFFFFFFFF),
        secondaryGlow = Color(0xFFD4D4D8),
        isPureClear = true,
        isAnimeDark = true
    ),
    KACA_BENING(
        key = "KACA_BENING",
        label = "Kaca Bening",
        subtitle = "Kaca obsidian jernih monokrom · tanpa warna biru/ungu",
        topColor = Color(0xFF0B0C0F),
        midColor = Color(0xFF050608),
        bottomColor = Color(0xFF020203),
        primaryGlow = Color(0xFFFFFFFF),
        secondaryGlow = Color(0xFFE4E4E7),
        isPureClear = true
    ),
    KACA_CAIR_BENING(
        key = "KACA_CAIR_BENING",
        label = "Kaca Cair Bening",
        subtitle = "Gelombang kaca cair biru kobalt · kilau lensa & tetesan air",
        topColor = Color(0xFF0C2A6E),
        midColor = Color(0xFF06163C),
        bottomColor = Color(0xFF020718),
        primaryGlow = Color(0xFF60A5FA),
        secondaryGlow = Color(0xFF38BDF8),
        isCobaltLiquid = true
    ),
    KACA_BIRU_ROBOT(
        key = "KACA_BIRU_ROBOT",
        label = "Kaca Biru",
        subtitle = "Kaca cair biru menyala & maskot robot GHOSTECK mengambang",
        topColor = Color(0xFF0C368A),
        midColor = Color(0xFF061B4D),
        bottomColor = Color(0xFF02091E),
        primaryGlow = Color(0xFF38BDF8),
        secondaryGlow = Color(0xFF60A5FA),
        isCobaltLiquid = true,
        isRobotGlass = true
    ),
    DETEKTIF_CONAN_KOMIK(
        key = "DETEKTIF_CONAN_KOMIK",
        label = "Detektif Conan Komik",
        subtitle = "Kolase komik manga & kaca pembesar emas-merah ala detektif",
        topColor = Color(0xFF1F1610),
        midColor = Color(0xFF100C09),
        bottomColor = Color(0xFF070504),
        primaryGlow = Color(0xFFFBBF24),
        secondaryGlow = Color(0xFFEF4444),
        isConanComic = true
    ),
    SAITAMA_KOMIK(
        key = "SAITAMA_KOMIK",
        label = "Saitama Komik",
        subtitle = "Panel manga One-Punch & jas koran dengan aksen kuning pahlawan",
        topColor = Color(0xFF18181D),
        midColor = Color(0xFF0D0D11),
        bottomColor = Color(0xFF050507),
        primaryGlow = Color(0xFFFACC15),
        secondaryGlow = Color(0xFFEF4444),
        isSaitamaComic = true
    ),
    PUTRI_PITA_MERAH(
        key = "PUTRI_PITA_MERAH",
        label = "Putri Pita Merah",
        subtitle = "Obsidian pekat & kaca cair sutra merah delima elegan",
        topColor = Color(0xFF280712),
        midColor = Color(0xFF120308),
        bottomColor = Color(0xFF050103),
        primaryGlow = Color(0xFFF43F5E),
        secondaryGlow = Color(0xFFFCA5A5),
        isCrimsonLady = true
    );

    val hasComicHalftone: Boolean
        get() = isConanComic || isSaitamaComic || isMangaPaper

    val hasHeroShowcase: Boolean
        get() = isAnimeDark || isConanComic || isSaitamaComic || isCrimsonLady

    companion object {
        fun fromKey(key: String?): NexusBackgroundStyle = when (key?.uppercase()) {
            "MANGA_KERTAS_KOMIK" -> MANGA_KERTAS_KOMIK
            "KACA_GELAP_ANIME" -> KACA_GELAP_ANIME
            "KACA_BENING" -> KACA_BENING
            "KACA_CAIR_BENING", "AURORA_BIRU", "SIAN_ELEKTRIK" -> KACA_CAIR_BENING
            "KACA_BIRU_ROBOT" -> KACA_BIRU_ROBOT
            "DETEKTIF_CONAN_KOMIK" -> DETEKTIF_CONAN_KOMIK
            "SAITAMA_KOMIK" -> SAITAMA_KOMIK
            "PUTRI_PITA_MERAH" -> PUTRI_PITA_MERAH
            else -> KACA_BENING
        }
    }
}

data class NexusGlassConfig(
    val glassTransparency: Float = 0.85f,
    val blurIntensity: Float = 24f,
    val borderOpacity: Float = 0.42f,
    val glowIntensity: Float = 0.65f,
    val animationSpeed: Float = 1.0f,
    val reducedAnimation: Boolean = false,
    val glassRadius: Float = 24f,
    val backgroundStyle: NexusBackgroundStyle = NexusBackgroundStyle.KACA_BENING,
    val themeHueShift: Float = 0f,
    val dynamicLightEffects: Boolean = true,
    val monitoringRetentionCap: Int = 60,
    val autoRefreshEnabled: Boolean = true,
    val autoRefreshIntervalSec: Int = 20
)

class GlassSettingsStore(context: Context) {
    private val prefs = context.getSharedPreferences("nexus_liquid_glass_prefs", Context.MODE_PRIVATE)
    private val backupPrefs = context.getSharedPreferences("nexus_theme_backup_prefs", Context.MODE_PRIVATE)

    private fun readString(key: String, default: String): String {
        return prefs.getString(key, null)
            ?: backupPrefs.getString(key, null)
            ?: default
    }

    private fun readFloat(key: String, default: Float): Float {
        return when {
            prefs.contains(key) -> prefs.getFloat(key, default)
            backupPrefs.contains(key) -> backupPrefs.getFloat(key, default)
            else -> default
        }
    }

    private fun readBoolean(key: String, default: Boolean): Boolean {
        return when {
            prefs.contains(key) -> prefs.getBoolean(key, default)
            backupPrefs.contains(key) -> backupPrefs.getBoolean(key, default)
            else -> default
        }
    }

    private fun readInt(key: String, default: Int): Int {
        return when {
            prefs.contains(key) -> prefs.getInt(key, default)
            backupPrefs.contains(key) -> backupPrefs.getInt(key, default)
            else -> default
        }
    }

    private fun normalizeHue(degrees: Float): Float {
        if (!degrees.isFinite()) return 0f
        var h = degrees % 360f
        if (h < 0f) h += 360f
        return h
    }

    fun load(): NexusGlassConfig {
        val rawStyle = readString("background_style", NexusBackgroundStyle.KACA_BENING.key)
        val migratedStyle = NexusBackgroundStyle.fromKey(rawStyle)
        val config = NexusGlassConfig(
            glassTransparency = readFloat("glass_transparency", 0.85f).coerceIn(0.15f, 0.95f),
            blurIntensity = readFloat("blur_intensity", 24f).coerceIn(0f, 36f),
            borderOpacity = readFloat("border_opacity", 0.42f).coerceIn(0.08f, 0.68f),
            glowIntensity = readFloat("glow_intensity", 0.65f).coerceIn(0f, 1f),
            animationSpeed = readFloat("animation_speed", 1.0f).coerceIn(0.4f, 2.0f),
            reducedAnimation = readBoolean("reduced_animation", false),
            glassRadius = readFloat("glass_radius", 24f).coerceIn(12f, 32f),
            backgroundStyle = migratedStyle,
            themeHueShift = normalizeHue(readFloat("theme_hue_shift", 0f)),
            dynamicLightEffects = readBoolean("dynamic_light_effects", true),
            monitoringRetentionCap = readInt("monitoring_retention_cap", 60).coerceIn(15, 60),
            autoRefreshEnabled = readBoolean("auto_refresh_enabled", true),
            autoRefreshIntervalSec = readInt("auto_refresh_interval_sec", 20).coerceIn(5, 60)
        )
        // Non-destructive sync: only backfill missing keys or normalize legacy enum names without overwriting user choices
        if (!prefs.contains("background_style") || rawStyle.uppercase() != migratedStyle.key || prefs.getInt("theme_schema_version", 0) < 4) {
            save(config)
        }
        return config
    }

    fun loadServerBaseUrl(defaultUrl: String): String {
        val saved = prefs.getString("server_base_url", null)?.trim()
        return if (!saved.isNullOrBlank()) saved else defaultUrl.trimEnd('/')
    }

    fun saveServerBaseUrl(url: String) {
        prefs.edit().putString("server_base_url", url.trim().trimEnd('/')).commit()
    }

    fun loadLastUsername(): String {
        return prefs.getString("last_username", "")?.trim().orEmpty()
    }

    fun saveLastUsername(username: String) {
        prefs.edit().putString("last_username", username.trim()).commit()
    }

    fun save(config: NexusGlassConfig) {
        val hue = normalizeHue(config.themeHueShift)
        val writeTo: (android.content.SharedPreferences) -> Unit = { target ->
            target.edit()
                .putInt("theme_schema_version", 4)
                .putFloat("glass_transparency", config.glassTransparency.coerceIn(0.15f, 0.95f))
                .putFloat("blur_intensity", config.blurIntensity.coerceIn(0f, 36f))
                .putFloat("border_opacity", config.borderOpacity.coerceIn(0.08f, 0.68f))
                .putFloat("glow_intensity", config.glowIntensity.coerceIn(0f, 1f))
                .putFloat("animation_speed", config.animationSpeed.coerceIn(0.4f, 2.0f))
                .putBoolean("reduced_animation", config.reducedAnimation)
                .putFloat("glass_radius", config.glassRadius.coerceIn(12f, 32f))
                .putString("background_style", config.backgroundStyle.key)
                .putFloat("theme_hue_shift", hue)
                .putBoolean("dynamic_light_effects", config.dynamicLightEffects)
                .putInt("monitoring_retention_cap", config.monitoringRetentionCap)
                .putBoolean("auto_refresh_enabled", config.autoRefreshEnabled)
                .putInt("auto_refresh_interval_sec", config.autoRefreshIntervalSec)
                .commit()
        }
        writeTo(prefs)
        writeTo(backupPrefs)
    }
}
