@file:OptIn(ExperimentalLayoutApi::class)

package com.nexusremote.agent

import android.Manifest
import android.app.Activity
import android.app.admin.DevicePolicyManager
import android.content.ClipData
import android.content.ClipboardManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.media.projection.MediaProjectionManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import com.nexusremote.agent.ui.AgentWelcomeDoorScreen
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccessibilityNew
import androidx.compose.material.icons.rounded.AdminPanelSettings
import androidx.compose.material.icons.rounded.Analytics
import androidx.compose.material.icons.rounded.BatterySaver
import androidx.compose.material.icons.rounded.CastConnected
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Smartphone
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.journeyapps.barcodescanner.ScanContract
import com.journeyapps.barcodescanner.ScanOptions
import com.nexusremote.agent.hardware.HardwareController
import com.nexusremote.agent.live.AgentLiveState
import com.nexusremote.agent.live.LiveProjectionVault
import com.nexusremote.agent.security.AgentSecureStore
import com.nexusremote.agent.service.NexusAccessibilityService
import com.nexusremote.agent.service.NexusDeviceAdminReceiver
import com.nexusremote.agent.service.NexusForegroundService
import com.nexusremote.agent.service.NexusKeepAliveReceiver
import com.nexusremote.agent.service.NexusReconnectJobService
import com.nexusremote.agent.service.NexusScreenShareService
import com.nexusremote.agent.ui.CustomPasswordLockActivity
import com.nexusremote.agent.ui.FullScreenMessageActivity
import com.nexusremote.agent.ui.LiveScreenConsentActivity
import com.nexusremote.agent.update.AgentAppUpdater
import com.nexusremote.agent.update.AgentUpdateDownloadManager
import com.nexusremote.agent.update.AgentUpdateInfo
import com.nexusremote.agent.update.AgentUpdateInstallBus
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

private enum class AgentNavTab(val label: String, val icon: ImageVector) {
    HOME("Beranda", Icons.Rounded.Home),
    PERMISSIONS("Izin", Icons.Rounded.VerifiedUser),
    SECURITY("Keamanan", Icons.Rounded.Security),
    HISTORY("Riwayat", Icons.Rounded.History),
    THEME("Tema", Icons.Rounded.Tune)
}

private fun shiftAgentColorHue(color: Color, degrees: Float): Color {
    val norm = ((degrees % 360f) + 360f) % 360f
    if (norm < 0.5f || norm > 359.5f || color.alpha <= 0.001f) return color
    val hsv = FloatArray(3)
    android.graphics.Color.colorToHSV(color.toArgb(), hsv)
    if (hsv[1] < 0.06f) return color
    hsv[0] = (hsv[0] + norm) % 360f
    return Color(android.graphics.Color.HSVToColor((color.alpha * 255f).toInt().coerceIn(0, 255), hsv))
}

private fun agentHueShiftColorMatrix(degrees: Float): ColorMatrix {
    val rad = Math.toRadians((((degrees % 360f) + 360f) % 360f).toDouble())
    val cosA = kotlin.math.cos(rad).toFloat()
    val sinA = kotlin.math.sin(rad).toFloat()
    val lumR = 0.213f
    val lumG = 0.715f
    val lumB = 0.072f
    return ColorMatrix(
        floatArrayOf(
            lumR + cosA * (1f - lumR) + sinA * (-lumR),
            lumG + cosA * (-lumG) + sinA * (-lumG),
            lumB + cosA * (-lumB) + sinA * (1f - lumB),
            0f, 0f,

            lumR + cosA * (-lumR) + sinA * 0.143f,
            lumG + cosA * (1f - lumG) + sinA * 0.140f,
            lumB + cosA * (-lumB) + sinA * (-0.283f),
            0f, 0f,

            lumR + cosA * (-lumR) + sinA * (-(1f - lumR)),
            lumG + cosA * (-lumG) + sinA * lumG,
            lumB + cosA * (1f - lumB) + sinA * lumB,
            0f, 0f,

            0f, 0f, 0f, 1f, 0f
        )
    )
}

private enum class AgentBackgroundStyle(
    val key: String,
    val label: String,
    val subtitle: String,
    val isPureClear: Boolean,
    val isAnimeDark: Boolean,
    val isCobaltLiquid: Boolean,
    val isConanComic: Boolean,
    val isSaitamaComic: Boolean,
    val isCrimsonLady: Boolean,
    val isMangaPaper: Boolean = false,
    val isRobotGlass: Boolean = false,
    val centerTint: Color,
    val midBg: Color,
    val deepBg: Color,
    val topOrb: Color,
    val bottomOrb: Color,
    val primaryGlow: Color,
    val secondaryGlow: Color
) {
    MANGA_KERTAS_KOMIK(
        key = "MANGA_KERTAS_KOMIK",
        label = "Manga Kertas Komik",
        subtitle = "Kertas perkamen vintage, panel tinta hitam tegas, bayangan komik & dot halftone",
        isPureClear = false,
        isAnimeDark = false,
        isCobaltLiquid = false,
        isConanComic = false,
        isSaitamaComic = false,
        isCrimsonLady = false,
        isMangaPaper = true,
        centerTint = Color(0xFFFBF4E6),
        midBg = Color(0xFFF1E4CD),
        deepBg = Color(0xFFE6D5B6),
        topOrb = Color(0x14111111),
        bottomOrb = Color(0x10544738),
        primaryGlow = Color(0xFF111111),
        secondaryGlow = Color(0xFF544738)
    ),
    KACA_GELAP_ANIME(
        key = "KACA_GELAP_ANIME",
        label = "Kaca Gelap Anime",
        subtitle = "Artwork monokrom gelap asap perak dengan panel kaca berasap & aksen ///",
        isPureClear = true,
        isAnimeDark = true,
        isCobaltLiquid = false,
        isConanComic = false,
        isSaitamaComic = false,
        isCrimsonLady = false,
        centerTint = Color(0xFF14151A),
        midBg = Color(0xFF08090C),
        deepBg = Color(0xFF030304),
        topOrb = Color(0x22FFFFFF),
        bottomOrb = Color(0x16D4D4D8),
        primaryGlow = Color(0xFFFFFFFF),
        secondaryGlow = Color(0xFFD4D4D8)
    ),
    KACA_BENING(
        key = "KACA_BENING",
        label = "Kaca Bening",
        subtitle = "Kaca kristal gelap monokrom bersih berkilau di atas obsidian pekat",
        isPureClear = true,
        isAnimeDark = false,
        isCobaltLiquid = false,
        isConanComic = false,
        isSaitamaComic = false,
        isCrimsonLady = false,
        centerTint = Color(0xFF111216),
        midBg = Color(0xFF07080A),
        deepBg = Color(0xFF020203),
        topOrb = Color(0x1CFFFFFF),
        bottomOrb = Color(0x12E4E4E7),
        primaryGlow = Color(0xFFFFFFFF),
        secondaryGlow = Color(0xFFE4E4E7)
    ),
    KACA_CAIR_BENING(
        key = "KACA_CAIR_BENING",
        label = "Kaca Cair Bening",
        subtitle = "Panel kaca cair biru safir kobalt bercahaya dengan efek tetesan air",
        isPureClear = false,
        isAnimeDark = false,
        isCobaltLiquid = true,
        isConanComic = false,
        isSaitamaComic = false,
        isCrimsonLady = false,
        centerTint = Color(0xFF1642A6),
        midBg = Color(0xFF071A4A),
        deepBg = Color(0xFF020718),
        topOrb = Color(0x4060A5FA),
        bottomOrb = Color(0x3038BDF8),
        primaryGlow = Color(0xFF60A5FA),
        secondaryGlow = Color(0xFF38BDF8)
    ),
    KACA_BIRU_ROBOT(
        key = "KACA_BIRU_ROBOT",
        label = "Kaca Biru",
        subtitle = "Kaca cair biru menyala & maskot robot GHOSTECK mengambang",
        isPureClear = false,
        isAnimeDark = false,
        isCobaltLiquid = true,
        isConanComic = false,
        isSaitamaComic = false,
        isCrimsonLady = false,
        isRobotGlass = true,
        centerTint = Color(0xFF0C368A),
        midBg = Color(0xFF061B4D),
        deepBg = Color(0xFF02091E),
        topOrb = Color(0x4638BDF8),
        bottomOrb = Color(0x3660A5FA),
        primaryGlow = Color(0xFF38BDF8),
        secondaryGlow = Color(0xFF60A5FA)
    ),
    DETEKTIF_CONAN_KOMIK(
        key = "DETEKTIF_CONAN_KOMIK",
        label = "Detektif Conan Komik",
        subtitle = "Kolase komik manga & kaca pembesar emas-merah ala detektif",
        isPureClear = false,
        isAnimeDark = false,
        isCobaltLiquid = false,
        isConanComic = true,
        isSaitamaComic = false,
        isCrimsonLady = false,
        centerTint = Color(0xFF281B11),
        midBg = Color(0xFF120C08),
        deepBg = Color(0xFF070504),
        topOrb = Color(0x34FBBF24),
        bottomOrb = Color(0x28EF4444),
        primaryGlow = Color(0xFFFBBF24),
        secondaryGlow = Color(0xFFEF4444)
    ),
    SAITAMA_KOMIK(
        key = "SAITAMA_KOMIK",
        label = "Saitama Komik",
        subtitle = "Panel manga One-Punch & jas koran dengan aksen kuning pahlawan",
        isPureClear = false,
        isAnimeDark = false,
        isCobaltLiquid = false,
        isConanComic = false,
        isSaitamaComic = true,
        isCrimsonLady = false,
        centerTint = Color(0xFF1D1D24),
        midBg = Color(0xFF0D0D11),
        deepBg = Color(0xFF050507),
        topOrb = Color(0x30FACC15),
        bottomOrb = Color(0x24EF4444),
        primaryGlow = Color(0xFFFACC15),
        secondaryGlow = Color(0xFFEF4444)
    ),
    PUTRI_PITA_MERAH(
        key = "PUTRI_PITA_MERAH",
        label = "Putri Pita Merah",
        subtitle = "Obsidian pekat & kaca cair sutra merah delima elegan",
        isPureClear = false,
        isAnimeDark = false,
        isCobaltLiquid = false,
        isConanComic = false,
        isSaitamaComic = false,
        isCrimsonLady = true,
        centerTint = Color(0xFF340816),
        midBg = Color(0xFF140309),
        deepBg = Color(0xFF050103),
        topOrb = Color(0x38F43F5E),
        bottomOrb = Color(0x26FCA5A5),
        primaryGlow = Color(0xFFF43F5E),
        secondaryGlow = Color(0xFFFCA5A5)
    );

    val hasComicHalftone: Boolean
        get() = isConanComic || isSaitamaComic || isMangaPaper

    val hasHeroShowcase: Boolean
        get() = isAnimeDark || isConanComic || isSaitamaComic || isCrimsonLady || isMangaPaper

    companion object {
        fun fromKey(key: String?): AgentBackgroundStyle = when (key?.uppercase()) {
            "MANGA_KERTAS_KOMIK" -> MANGA_KERTAS_KOMIK
            "KACA_GELAP_ANIME" -> KACA_GELAP_ANIME
            "KACA_CAIR_BENING", "AURORA_BIRU", "SIAN_ELEKTRIK" -> KACA_CAIR_BENING
            "KACA_BIRU_ROBOT" -> KACA_BIRU_ROBOT
            "DETEKTIF_CONAN_KOMIK" -> DETEKTIF_CONAN_KOMIK
            "SAITAMA_KOMIK" -> SAITAMA_KOMIK
            "PUTRI_PITA_MERAH" -> PUTRI_PITA_MERAH
            "KACA_BENING" -> KACA_BENING
            else -> KACA_BENING
        }
    }
}

private data class AgentGlassConfig(
    val style: AgentBackgroundStyle = AgentBackgroundStyle.KACA_BENING,
    val transparency: Float = 0.85f,
    val blurDp: Float = 24f,
    val borderOpacity: Float = 0.40f,
    val glowIntensity: Float = 0.65f,
    val cornerRadius: Float = 24f,
    val hueShift: Float = 0f
) {
    val isPureClear: Boolean get() = style.isPureClear
    val isAnimeDark: Boolean get() = style.isAnimeDark
    val isCobaltLiquid: Boolean get() = style.isCobaltLiquid
    val isConanComic: Boolean get() = style.isConanComic
    val isSaitamaComic: Boolean get() = style.isSaitamaComic
    val isCrimsonLady: Boolean get() = style.isCrimsonLady
    val isMangaPaper: Boolean get() = style.isMangaPaper
    val isRobotGlass: Boolean get() = style.isRobotGlass
    val hasComicHalftone: Boolean get() = style.hasComicHalftone
    val hasHeroShowcase: Boolean get() = style.hasHeroShowcase
}

private val LocalAgentGlassConfig = compositionLocalOf { AgentGlassConfig() }

private object AgentPalette {
    val IsPureClear: Boolean
        @Composable get() = LocalAgentGlassConfig.current.isPureClear

    val IsAnimeDark: Boolean
        @Composable get() = LocalAgentGlassConfig.current.isAnimeDark

    val IsCobaltLiquid: Boolean
        @Composable get() = LocalAgentGlassConfig.current.isCobaltLiquid

    val IsConanComic: Boolean
        @Composable get() = LocalAgentGlassConfig.current.isConanComic

    val IsSaitamaComic: Boolean
        @Composable get() = LocalAgentGlassConfig.current.isSaitamaComic

    val IsCrimsonLady: Boolean
        @Composable get() = LocalAgentGlassConfig.current.isCrimsonLady

    val IsMangaPaper: Boolean
        @Composable get() = LocalAgentGlassConfig.current.isMangaPaper

    val IsRobotGlass: Boolean
        @Composable get() = LocalAgentGlassConfig.current.isRobotGlass

    val PrimaryAccent: Color
        @Composable get() {
            val hue = LocalAgentGlassConfig.current.hueShift
            val base = when {
                IsMangaPaper -> Color(0xFF111111)
                IsConanComic -> Color(0xFFFBBF24)
                IsSaitamaComic -> Color(0xFFFACC15)
                IsCrimsonLady -> Color(0xFFF43F5E)
                IsRobotGlass -> Color(0xFF38BDF8)
                IsCobaltLiquid -> Color(0xFF93C5FD)
                else -> Color(0xFFFAFAFA)
            }
            return if (IsMangaPaper) base else shiftAgentColorHue(base, hue)
        }

    val SecondaryAccent: Color
        @Composable get() {
            val hue = LocalAgentGlassConfig.current.hueShift
            val base = when {
                IsMangaPaper -> Color(0xFF2E2720)
                IsConanComic -> Color(0xFFFDE68A)
                IsSaitamaComic -> Color(0xFFEF4444)
                IsCrimsonLady -> Color(0xFFFCA5A5)
                IsCobaltLiquid -> Color(0xFF60A5FA)
                else -> Color(0xFFE4E4E7)
            }
            return if (IsMangaPaper) base else shiftAgentColorHue(base, hue)
        }

    val VioletAccent: Color
        @Composable get() {
            val hue = LocalAgentGlassConfig.current.hueShift
            val base = when {
                IsMangaPaper -> Color(0xFF544738)
                IsConanComic -> Color(0xFFEF4444)
                IsSaitamaComic -> Color(0xFFFDE047)
                IsCrimsonLady -> Color(0xFFFB7185)
                IsCobaltLiquid -> Color(0xFF38BDF8)
                else -> Color(0xFFD4D4D8)
            }
            return if (IsMangaPaper) base else shiftAgentColorHue(base, hue)
        }

    val VioletChipText: Color
        @Composable get() {
            val hue = LocalAgentGlassConfig.current.hueShift
            val base = when {
                IsMangaPaper -> Color(0xFF111111)
                IsConanComic -> Color(0xFFFEF3C7)
                IsSaitamaComic -> Color(0xFFFEF9C3)
                IsCrimsonLady -> Color(0xFFFFE4E6)
                IsCobaltLiquid -> Color(0xFFDBEAFE)
                else -> Color(0xFFF4F4F5)
            }
            return if (IsMangaPaper) base else shiftAgentColorHue(base, hue)
        }

    val VioletChipBg: Color
        @Composable get() {
            val hue = LocalAgentGlassConfig.current.hueShift
            val base = when {
                IsMangaPaper -> Color(0x1A111111)
                IsConanComic -> Color(0x36B45309)
                IsSaitamaComic -> Color(0x36CA8A04)
                IsCrimsonLady -> Color(0x38BE123C)
                IsCobaltLiquid -> Color(0x361D4ED8)
                else -> Color(0x1EFFFFFF)
            }
            return if (IsMangaPaper) base else shiftAgentColorHue(base, hue)
        }

    val EmeraldOk: Color
        @Composable get() {
            val hue = LocalAgentGlassConfig.current.hueShift
            val base = when {
                IsMangaPaper -> Color(0xFF0F5132)
                IsConanComic -> Color(0xFFFDE68A)
                IsSaitamaComic -> Color(0xFFFACC15)
                IsCrimsonLady -> Color(0xFFFDA4AF)
                IsCobaltLiquid -> Color(0xFF34D399)
                IsAnimeDark -> Color(0xFF22C55E)
                else -> Color(0xFFFAFAFA)
            }
            return if (IsMangaPaper || IsCobaltLiquid || IsAnimeDark) base else shiftAgentColorHue(base, hue)
        }

    val EmeraldStrong: Color
        @Composable get() {
            val hue = LocalAgentGlassConfig.current.hueShift
            val base = when {
                IsMangaPaper -> Color(0xFF0F5132)
                IsConanComic -> Color(0xFFFBBF24)
                IsSaitamaComic -> Color(0xFFEAB308)
                IsCrimsonLady -> Color(0xFFF43F5E)
                IsCobaltLiquid -> Color(0xFF10B981)
                IsAnimeDark -> Color(0xFF22C55E)
                else -> Color(0xFFE4E4E7)
            }
            return if (IsMangaPaper || IsCobaltLiquid || IsAnimeDark) base else shiftAgentColorHue(base, hue)
        }

    val EmeraldSoftText: Color
        @Composable get() {
            val hue = LocalAgentGlassConfig.current.hueShift
            val base = when {
                IsMangaPaper -> Color(0xFF0F5132)
                IsConanComic -> Color(0xFFFEF3C7)
                IsSaitamaComic -> Color(0xFFFEF9C3)
                IsCrimsonLady -> Color(0xFFFFE4E6)
                IsCobaltLiquid -> Color(0xFFA7F3D0)
                else -> Color(0xFFF4F4F5)
            }
            return if (IsMangaPaper || IsCobaltLiquid) base else shiftAgentColorHue(base, hue)
        }

    val EmeraldBg: Color
        @Composable get() {
            val hue = LocalAgentGlassConfig.current.hueShift
            val base = when {
                IsMangaPaper -> Color(0x180F5132)
                IsConanComic -> Color(0x28FBBF24)
                IsSaitamaComic -> Color(0x28FACC15)
                IsCrimsonLady -> Color(0x2AF43F5E)
                IsCobaltLiquid -> Color(0x2810B981)
                else -> Color(0x1EFFFFFF)
            }
            return if (IsMangaPaper || IsCobaltLiquid) base else shiftAgentColorHue(base, hue)
        }

    val EmeraldBorder: Color
        @Composable get() {
            val hue = LocalAgentGlassConfig.current.hueShift
            val base = when {
                IsMangaPaper -> Color(0x660F5132)
                IsConanComic -> Color(0x58FBBF24)
                IsSaitamaComic -> Color(0x58FACC15)
                IsCrimsonLady -> Color(0x58F43F5E)
                IsCobaltLiquid -> Color(0x5534D399)
                else -> Color(0x40FFFFFF)
            }
            return if (IsMangaPaper || IsCobaltLiquid) base else shiftAgentColorHue(base, hue)
        }

    val AmberWarn: Color
        @Composable get() {
            val hue = LocalAgentGlassConfig.current.hueShift
            val base = when {
                IsMangaPaper -> Color(0xFF9A3412)
                IsConanComic -> Color(0xFFFBBF24)
                IsSaitamaComic -> Color(0xFFFACC15)
                IsCrimsonLady -> Color(0xFFFDA4AF)
                IsCobaltLiquid -> Color(0xFF93C5FD)
                else -> Color(0xFFE4E4E7)
            }
            return if (IsMangaPaper) base else shiftAgentColorHue(base, hue)
        }

    val AmberSoftText: Color
        @Composable get() {
            val hue = LocalAgentGlassConfig.current.hueShift
            val base = when {
                IsMangaPaper -> Color(0xFF9A3412)
                IsConanComic -> Color(0xFFFEF3C7)
                IsSaitamaComic -> Color(0xFFFEF08A)
                IsCrimsonLady -> Color(0xFFFFE4E6)
                IsCobaltLiquid -> Color(0xFFDBEAFE)
                else -> Color(0xFFE4E4E7)
            }
            return if (IsMangaPaper) base else shiftAgentColorHue(base, hue)
        }

    val AmberStrong: Color
        @Composable get() {
            val hue = LocalAgentGlassConfig.current.hueShift
            val base = when {
                IsMangaPaper -> Color(0xFF9A3412)
                IsConanComic -> Color(0xFFEF4444)
                IsSaitamaComic -> Color(0xFFF59E0B)
                IsCrimsonLady -> Color(0xFFE11D48)
                IsCobaltLiquid -> Color(0xFF60A5FA)
                else -> Color(0xFFD4D4D8)
            }
            return if (IsMangaPaper) base else shiftAgentColorHue(base, hue)
        }

    val AmberBg: Color
        @Composable get() {
            val hue = LocalAgentGlassConfig.current.hueShift
            val base = when {
                IsMangaPaper -> Color(0x189A3412)
                IsConanComic -> Color(0x26EF4444)
                IsSaitamaComic -> Color(0x26FACC15)
                IsCrimsonLady -> Color(0x26E11D48)
                IsCobaltLiquid -> Color(0x263B82F6)
                else -> Color(0x18FFFFFF)
            }
            return if (IsMangaPaper) base else shiftAgentColorHue(base, hue)
        }

    val RoseAlert: Color
        @Composable get() = when {
            IsMangaPaper -> Color(0xFF9F1239)
            IsConanComic || IsSaitamaComic -> Color(0xFFEF4444)
            IsCrimsonLady -> shiftAgentColorHue(Color(0xFFE11D48), LocalAgentGlassConfig.current.hueShift)
            IsCobaltLiquid -> Color(0xFFFB7185)
            else -> Color(0xFFE4E4E7)
        }

    val RoseLight: Color
        @Composable get() = when {
            IsMangaPaper -> Color(0xFF9F1239)
            IsConanComic || IsSaitamaComic -> Color(0xFFFCA5A5)
            IsCrimsonLady -> shiftAgentColorHue(Color(0xFFFDA4AF), LocalAgentGlassConfig.current.hueShift)
            IsCobaltLiquid -> Color(0xFFFDA4AF)
            else -> Color(0xFFF4F4F5)
        }

    val RoseBg: Color
        @Composable get() = when {
            IsMangaPaper -> Color(0x189F1239)
            IsConanComic || IsSaitamaComic -> Color(0x22EF4444)
            IsCrimsonLady -> shiftAgentColorHue(Color(0x24F43F5E), LocalAgentGlassConfig.current.hueShift)
            IsCobaltLiquid -> Color(0x1EF43F5E)
            else -> Color(0x18FFFFFF)
        }

    val CanvasDeep: Color
        @Composable get() {
            val hue = LocalAgentGlassConfig.current.hueShift
            return when {
                IsMangaPaper -> Color(0xFFFCF8EF)
                IsCrimsonLady -> Color.White
                IsCobaltLiquid -> shiftAgentColorHue(Color(0xFF030A1C), hue)
                else -> Color(0xFF090A0D)
            }
        }

    val InnerSurface: Color
        @Composable get() {
            val cfg = LocalAgentGlassConfig.current
            val hue = cfg.hueShift
            return when {
                cfg.isMangaPaper -> Color(0xFFF0E3CA)
                cfg.isConanComic -> shiftAgentColorHue(Color(0x701B130D), hue)
                cfg.isSaitamaComic -> shiftAgentColorHue(Color(0x70121216), hue)
                cfg.isCrimsonLady -> shiftAgentColorHue(Color(0x6E270712), hue)
                cfg.isCobaltLiquid -> shiftAgentColorHue(Color(0x36103278), hue)
                cfg.isAnimeDark -> Color(0x660B0C10)
                else -> Color.White.copy(alpha = ((1f - cfg.transparency) * 0.14f + 0.045f).coerceIn(0.04f, 0.20f))
            }
        }

    val InnerBorder: Color
        @Composable get() {
            val hue = LocalAgentGlassConfig.current.hueShift
            return when {
                IsMangaPaper -> Color(0xFF111111)
                IsConanComic -> shiftAgentColorHue(Color(0x52FBBF24), hue)
                IsSaitamaComic -> shiftAgentColorHue(Color(0x4CFACC15), hue)
                IsCrimsonLady -> shiftAgentColorHue(Color(0x55F43F5E), hue)
                IsCobaltLiquid -> shiftAgentColorHue(Color(0x5893C5FD), hue)
                else -> Color(0x38FFFFFF)
            }
        }

    val TextPrimary: Color
        @Composable get() = if (IsMangaPaper) Color(0xFF111111) else Color(0xFFFAFAFA)

    val TextBody: Color
        @Composable get() = when {
            IsMangaPaper -> Color(0xFF2E2720)
            IsConanComic -> Color(0xFFF5EBDC)
            IsSaitamaComic -> Color(0xFFF4F4F5)
            IsCrimsonLady -> shiftAgentColorHue(Color(0xFFFFEBF0), LocalAgentGlassConfig.current.hueShift)
            IsCobaltLiquid -> Color(0xFFE2E8F0)
            else -> Color(0xFFE4E4E7)
        }

    val TextMuted: Color
        @Composable get() = when {
            IsMangaPaper -> Color(0xFF544738)
            IsConanComic -> Color(0xFFD6BFA2)
            IsSaitamaComic -> Color(0xFFA1A1AA)
            IsCrimsonLady -> shiftAgentColorHue(Color(0xFFFDA4AF), LocalAgentGlassConfig.current.hueShift)
            IsCobaltLiquid -> Color(0xFFCBD5E1)
            else -> Color(0xFFA1A1AA)
        }

    val HintText: Color
        @Composable get() {
            val hue = LocalAgentGlassConfig.current.hueShift
            return when {
                IsMangaPaper -> Color(0xFF2E2720)
                IsConanComic -> shiftAgentColorHue(Color(0xFFFDE68A), hue)
                IsSaitamaComic -> shiftAgentColorHue(Color(0xFFFEF08A), hue)
                IsCrimsonLady -> shiftAgentColorHue(Color(0xFFFCA5A5), hue)
                IsCobaltLiquid -> shiftAgentColorHue(Color(0xFF93C5FD), hue)
                else -> Color(0xFFD4D4D8)
            }
        }
}

private val AgentMangaPaperColorScheme = lightColorScheme(
    primary = Color(0xFF111111),
    onPrimary = Color(0xFFFCF8EF),
    secondary = Color(0xFF2E2720),
    onSecondary = Color(0xFFFCF8EF),
    tertiary = Color(0xFF544738),
    background = Color(0xFFF3E9D8),
    surface = Color(0xFFFCF8EF),
    onBackground = Color(0xFF111111),
    onSurface = Color(0xFF111111),
    outline = Color(0xFF111111),
    outlineVariant = Color(0x55111111)
)

private val AgentPureClearColorScheme = darkColorScheme(
    primary = Color(0xFFFAFAFA),
    onPrimary = Color(0xFF090A0D),
    secondary = Color(0xFFE4E4E7),
    onSecondary = Color(0xFF090A0D),
    tertiary = Color(0xFFD4D4D8),
    background = Color(0xFF020203),
    surface = Color(0xFF0A0B0E),
    onBackground = Color(0xFFFAFAFA),
    onSurface = Color(0xFFFAFAFA),
    outline = Color(0x55FFFFFF),
    outlineVariant = Color(0x28FFFFFF)
)

private val AgentCobaltColorScheme = darkColorScheme(
    primary = Color(0xFF60A5FA),
    onPrimary = Color(0xFF030A1C),
    secondary = Color(0xFF38BDF8),
    onSecondary = Color(0xFF030A1C),
    tertiary = Color(0xFF93C5FD),
    background = Color(0xFF020718),
    surface = Color(0xFF07163C),
    onBackground = Color(0xFFF8FAFC),
    onSurface = Color(0xFFF8FAFC),
    outline = Color(0x7093C5FD),
    outlineVariant = Color(0x3693C5FD)
)

private val AgentConanColorScheme = darkColorScheme(
    primary = Color(0xFFFBBF24),
    onPrimary = Color(0xFF140D05),
    secondary = Color(0xFFEF4444),
    onSecondary = Color.White,
    tertiary = Color(0xFFFDE68A),
    background = Color(0xFF070504),
    surface = Color(0xFF150E09),
    onBackground = Color(0xFFFAFAFA),
    onSurface = Color(0xFFFAFAFA),
    outline = Color(0x70FBBF24),
    outlineVariant = Color(0x38EF4444)
)

private val AgentSaitamaColorScheme = darkColorScheme(
    primary = Color(0xFFFACC15),
    onPrimary = Color(0xFF09090B),
    secondary = Color(0xFFEF4444),
    onSecondary = Color.White,
    tertiary = Color(0xFFFEF08A),
    background = Color(0xFF050507),
    surface = Color(0xFF141418),
    onBackground = Color(0xFFFAFAFA),
    onSurface = Color(0xFFFAFAFA),
    outline = Color(0x70FACC15),
    outlineVariant = Color(0x38EF4444)
)

private val AgentCrimsonColorScheme = darkColorScheme(
    primary = Color(0xFFF43F5E),
    onPrimary = Color.White,
    secondary = Color(0xFFFCA5A5),
    onSecondary = Color(0xFF140207),
    tertiary = Color(0xFFE11D48),
    background = Color(0xFF050103),
    surface = Color(0xFF20060F),
    onBackground = Color(0xFFFAFAFA),
    onSurface = Color(0xFFFAFAFA),
    outline = Color(0x70F43F5E),
    outlineVariant = Color(0x38FCA5A5)
)

private enum class UpfrontPermStep(val title: String, val subtitle: String, val index: Int) {
    RUNTIME_LOC_CAM(
        "Lokasi & Kamera QR",
        "Untuk pemindai QR pemasangan dan sinkronisasi lokasi.",
        1
    ),
    ACCESSIBILITY(
        "Aksesibilitas GHOSTECK",
        "Inti pengunci aplikasi dan kendali jarak jauh.",
        2
    ),
    BATTERY(
        "Bebas Hemat Baterai",
        "Agar koneksi tetap stabil di latar belakang.",
        3
    )
}

class AgentMainActivity : ComponentActivity() {
    private val pendingInviteUri = MutableStateFlow<Uri?>(null)

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        intent.data?.takeIf { it.scheme.equals("nexusagent", ignoreCase = true) && it.host.equals("join", ignoreCase = true) }?.let {
            pendingInviteUri.value = it
        }
    }

    @OptIn(ExperimentalLayoutApi::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        intent?.data?.takeIf { it.scheme.equals("nexusagent", ignoreCase = true) && it.host.equals("join", ignoreCase = true) }?.let {
            pendingInviteUri.value = it
        }
        val store = AgentSecureStore(applicationContext)
        val hardware = HardwareController(applicationContext)
        val updater = AgentAppUpdater(applicationContext)
        val httpClient = OkHttpClient()

        if (store.isFullscreenMessageActive()) {
            FullScreenMessageActivity.show(
                context = this,
                title = store.getActiveFullscreenMessageTitle(),
                body = store.getActiveFullscreenMessageBody(),
                sentBy = store.getActiveFullscreenMessageSentBy(),
                endsAtMs = store.getActiveFullscreenMessageEndsAtMs()
            )
        } else if (store.isCustomLockActive()) {
            CustomPasswordLockActivity.show(
                context = this,
                title = store.getCustomLockTitle(),
                message = store.getCustomLockMessage(),
                lockedBy = store.getCustomLockLockedBy(),
                pinLength = store.getCustomLockPinLength()
            )
        }

        fun normalizeServerUrl(input: String): String {
            var cleaned = input.trim().trimEnd('/')
            if (cleaned.isBlank()) return ""
            if (!cleaned.startsWith("http://", ignoreCase = true) && !cleaned.startsWith("https://", ignoreCase = true)) {
                cleaned = if (cleaned.contains(":") && cleaned.first().isDigit()) {
                    "http://$cleaned"
                } else {
                    "https://$cleaned"
                }
            }
            return cleaned.trimEnd('/')
        }

        fun requestBatteryOptimizationExemption() {
            val intent = Intent(
                Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                Uri.parse("package:$packageName")
            )
            runCatching { startActivity(intent) }.onFailure {
                runCatching {
                    startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
                }
            }
        }

        setContent {
            var agentGlassConfig by remember {
                mutableStateOf(
                    AgentGlassConfig(
                        style = AgentBackgroundStyle.fromKey(store.agentThemeStyle),
                        transparency = store.agentGlassTransparency,
                        blurDp = store.agentGlassBlur,
                        borderOpacity = store.agentBorderOpacity,
                        glowIntensity = store.agentGlowIntensity,
                        cornerRadius = store.agentGlassRadius,
                        hueShift = store.agentThemeHueShift
                    )
                )
            }

            fun updateAgentGlassConfig(transform: (AgentGlassConfig) -> AgentGlassConfig) {
                val next = transform(agentGlassConfig)
                agentGlassConfig = next
                store.agentThemeStyle = next.style.key
                store.agentGlassTransparency = next.transparency
                store.agentGlassBlur = next.blurDp
                store.agentBorderOpacity = next.borderOpacity
                store.agentGlowIntensity = next.glowIntensity
                store.agentGlassRadius = next.cornerRadius
                store.agentThemeHueShift = next.hueShift
            }

            CompositionLocalProvider(LocalAgentGlassConfig provides agentGlassConfig) {
                val baseAgentScheme = when {
                    agentGlassConfig.isMangaPaper -> AgentMangaPaperColorScheme
                    agentGlassConfig.isConanComic -> AgentConanColorScheme
                    agentGlassConfig.isSaitamaComic -> AgentSaitamaColorScheme
                    agentGlassConfig.isCrimsonLady -> AgentCrimsonColorScheme
                    agentGlassConfig.isCobaltLiquid -> AgentCobaltColorScheme
                    else -> AgentPureClearColorScheme
                }
                val shiftedAgentScheme = if (!agentGlassConfig.isMangaPaper && agentGlassConfig.hueShift != 0f) {
                    val h = agentGlassConfig.hueShift
                    baseAgentScheme.copy(
                        primary = shiftAgentColorHue(baseAgentScheme.primary, h),
                        secondary = shiftAgentColorHue(baseAgentScheme.secondary, h),
                        tertiary = shiftAgentColorHue(baseAgentScheme.tertiary, h),
                        background = shiftAgentColorHue(baseAgentScheme.background, h),
                        surface = shiftAgentColorHue(baseAgentScheme.surface, h),
                        outline = shiftAgentColorHue(baseAgentScheme.outline, h),
                        outlineVariant = shiftAgentColorHue(baseAgentScheme.outlineVariant, h)
                    )
                } else {
                    baseAgentScheme
                }
                MaterialTheme(
                    colorScheme = shiftedAgentScheme
                ) {
                    var showSplash by remember { mutableStateOf(true) }
                    val mainEnterAlpha = remember { Animatable(0f) }

                    LaunchedEffect(showSplash) {
                        if (!showSplash) {
                            mainEnterAlpha.animateTo(
                                targetValue = 1f,
                                animationSpec = tween(
                                    durationMillis = 520,
                                    easing = CubicBezierEasing(0.22f, 1f, 0.36f, 1f),
                                ),
                            )
                        }
                    }

                    Box(modifier = Modifier.fillMaxSize()) {

                val scope = rememberCoroutineScope()
                var activeTab by remember { mutableStateOf(AgentNavTab.HOME) }
                var serverUrlDraft by remember {
                    mutableStateOf((store.serverBaseUrl ?: BuildConfig.GHOSTECK_BASE_URL).trimEnd('/'))
                }
                var pairingPin by remember { mutableStateOf("") }
                var deviceName by remember { mutableStateOf(Build.MODEL) }
                var emergencyPin by remember { mutableStateOf("") }
                var isPaired by remember {
                    mutableStateOf(!store.deviceId.isNullOrBlank() && !store.agentToken.isNullOrBlank())
                }
                var claimingInvite by remember { mutableStateOf(false) }
                var autoInviteChecked by remember { mutableStateOf(false) }
                var lastAutoInviteAttemptCode by remember { mutableStateOf<String?>(null) }
                var status by remember {
                    mutableStateOf(
                        NexusForegroundService.consumeRevokeReason()
                            ?: if (!store.deviceId.isNullOrBlank() && !store.agentToken.isNullOrBlank()) {
                                "Terpasang & Berjalan di Latar"
                            } else {
                                "Siap Dipasangkan ke Pengendali"
                            }
                    )
                }

                var accessibilityReady by remember { mutableStateOf(hardware.isAccessibilityServiceReady()) }
                var accessibilityInSettings by remember { mutableStateOf(hardware.isAccessibilityEnabledInSettings()) }
                var batteryExempted by remember { mutableStateOf(hardware.isIgnoringBatteryOptimizations()) }
                var overlayActive by remember { mutableStateOf(hardware.canDrawOverlays()) }
                var adminActive by remember { mutableStateOf(hardware.isAdminActive()) }
                var isDeviceOwner by remember { mutableStateOf(hardware.isDeviceOwner()) }
                var locationGranted by remember { mutableStateOf(hardware.hasLocationPermission()) }
                var bgLocationGranted by remember { mutableStateOf(hardware.hasBackgroundLocationPermission()) }
                var gpsEnabled by remember { mutableStateOf(hardware.isGpsEnabled()) }
                var usageStatsGranted by remember { mutableStateOf(hardware.hasUsageStatsPermission()) }
                var installPermGranted by remember {
                    mutableStateOf(updater.canInstallPackages() || hardware.isDeviceOwner())
                }
                var socketConnected by remember { mutableStateOf(NexusForegroundService.isSocketConnected) }
                var lockedPackages by remember { mutableStateOf(store.getLockedPackages().toList()) }
                var enforcementMode by remember { mutableStateOf(hardware.getEnforcementMode()) }
                var activityLogs by remember { mutableStateOf(store.getActivityLogs()) }
                var permissionsSetupDone by remember { mutableStateOf(store.permissionsSetupDone) }
                var liveAlwaysAllowed by remember { mutableStateOf(store.liveScreenAlwaysAllowed) }
                var liveControlAlwaysAllowed by remember { mutableStateOf(store.liveControlAlwaysAllowed) }
                var liveGrantReady by remember {
                    mutableStateOf(store.liveScreenAlwaysAllowed && LiveProjectionVault.hasReusableGrant(applicationContext))
                }
                var upfrontWizardActive by remember { mutableStateOf(false) }
                var currentWizardStep by remember { mutableStateOf<UpfrontPermStep?>(null) }
                var wizardAutoStarted by remember { mutableStateOf(false) }
                val liveSnap by AgentLiveState.snapshot.collectAsState()

                var showModeDetails by remember { mutableStateOf(false) }

                // Buka Kunci Darurat Luring langsung dari tab Keamanan
                var emergencyUnlockPinInput by remember { mutableStateOf("") }
                var emergencyUnlockStatus by remember { mutableStateOf<String?>(null) }

                // State Auto-Updater
                var updateChecking by remember { mutableStateOf(false) }
                var availableUpdate by remember { mutableStateOf<AgentUpdateInfo?>(null) }
                var updateDownloadPct by remember { mutableStateOf<Int?>(null) }
                var readyUpdateApk by remember { mutableStateOf<File?>(null) }
                var readyUpdateVersionCode by remember { mutableStateOf<Int?>(null) }
                var needsInstallPermission by remember { mutableStateOf(false) }
                var updateStatusText by remember { mutableStateOf<String?>(null) }
                var showUpdateOverlay by remember { mutableStateOf(false) }
                var autoPromptedVersionCode by remember { mutableStateOf<Int?>(null) }
                var sessionPromptedInstallCode by remember { mutableStateOf<Int?>(null) }
                var lastUpdateCheckAtMs by remember { mutableLongStateOf(0L) }

                fun triggerInstallApk(apk: File, info: AgentUpdateInfo) {
                    val apkVer = updater.getApkVersionCode(apk)
                    if (!updater.isNewerVersion(info.versionCode, info.versionName) || (apkVer > 0L && apkVer <= BuildConfig.VERSION_CODE.toLong())) {
                        updater.purgeStaleUpdateFiles(forceAll = true)
                        AgentUpdateDownloadManager.clearReadyState(applicationContext)
                        availableUpdate = null
                        readyUpdateApk = null
                        readyUpdateVersionCode = null
                        needsInstallPermission = false
                        showUpdateOverlay = false
                        updateStatusText = "GHOSTECK sudah menggunakan versi terbaru (v${BuildConfig.VERSION_NAME} · Build ${BuildConfig.VERSION_CODE})."
                        return
                    }
                    if (!updater.canInstallPackages()) {
                        updater.savePendingInstall(apk, info, waitingPermission = true)
                        needsInstallPermission = true
                        showUpdateOverlay = true
                        updateStatusText = "Pembaruan v${info.versionName} siap. Izinkan pemasangan aplikasi dari sumber ini lalu kembali."
                        return
                    }
                    sessionPromptedInstallCode = info.versionCode
                    updater.markPromptedInstall(info.versionCode)
                    updater.savePendingInstall(apk, info, waitingPermission = false)
                    needsInstallPermission = false
                    updateStatusText = "Menyiapkan pemasangan v${info.versionName}..."
                    scope.launch {
                        updater.installApk(apk)
                            .onSuccess {
                                updateStatusText = "Konfirmasi pemasangan v${info.versionName} dibuka."
                            }
                            .onFailure { err ->
                                updateStatusText = err.message ?: "Gagal membuka pemasang APK."
                                showUpdateOverlay = true
                            }
                    }
                }

                fun startDownloadAndInstall(info: AgentUpdateInfo, autoLaunch: Boolean = true) {
                    if (!updater.isNewerVersion(info.versionCode, info.versionName)) {
                        updater.purgeStaleUpdateFiles(forceAll = true)
                        AgentUpdateDownloadManager.clearReadyState(applicationContext)
                        availableUpdate = null
                        readyUpdateApk = null
                        readyUpdateVersionCode = null
                        updateDownloadPct = null
                        needsInstallPermission = false
                        showUpdateOverlay = false
                        return
                    }
                    val existing = readyUpdateApk
                    if (existing != null &&
                        readyUpdateVersionCode == info.versionCode &&
                        updater.isValidApkArchive(existing)
                    ) {
                        val apkVer = updater.getApkVersionCode(existing)
                        if (apkVer > 0L && apkVer <= BuildConfig.VERSION_CODE.toLong()) {
                            updater.purgeStaleUpdateFiles(forceAll = true)
                            readyUpdateApk = null
                            readyUpdateVersionCode = null
                        } else if (autoLaunch) {
                            triggerInstallApk(existing, info)
                            return
                        } else {
                            return
                        }
                    }
                    AgentUpdateDownloadManager.startOrAttach(
                        context = applicationContext,
                        info = info,
                        autoInstall = autoLaunch
                    )
                }

                fun runUpdateCheck(
                    autoDownload: Boolean = false,
                    forceShowOverlay: Boolean = false,
                    isManual: Boolean = false
                ) {
                    if (updateChecking) return
                    lastUpdateCheckAtMs = System.currentTimeMillis()
                    scope.launch {
                        updateChecking = true
                        if (isManual && !autoDownload) {
                            updateStatusText = "Memeriksa versi APK terbaru..."
                        }
                        updater.checkForUpdate(store.serverBaseUrl)
                            .onSuccess { info ->
                                updateChecking = false
                                availableUpdate = info
                                if (info == null) {
                                    updater.purgeStaleUpdateFiles(forceAll = true)
                                    AgentUpdateDownloadManager.clearReadyState(applicationContext)
                                    readyUpdateApk = null
                                    readyUpdateVersionCode = null
                                    updateDownloadPct = null
                                    needsInstallPermission = false
                                    showUpdateOverlay = false
                                    if (isManual && !autoDownload) {
                                        updateStatusText = "GHOSTECK sudah menggunakan versi terbaru (v${BuildConfig.VERSION_NAME} · Build ${BuildConfig.VERSION_CODE})."
                                    }
                                } else {
                                    updateStatusText = "Versi baru v${info.versionName} (Build ${info.versionCode}) tersedia"
                                    if (autoDownload) {
                                        val alreadyPrompted = sessionPromptedInstallCode == info.versionCode ||
                                            updater.hasRecentlyPromptedInstall(info.versionCode)
                                        val canAutoLaunch = forceShowOverlay || isManual || !alreadyPrompted
                                        startDownloadAndInstall(info, autoLaunch = canAutoLaunch)
                                    } else {
                                        val shouldPrompt = forceShowOverlay || isManual ||
                                            (autoPromptedVersionCode != info.versionCode && !updater.hasRecentlyPromptedInstall(info.versionCode))
                                        if (shouldPrompt) {
                                            autoPromptedVersionCode = info.versionCode
                                            showUpdateOverlay = true
                                        }
                                    }
                                }
                            }
                            .onFailure { err ->
                                updateChecking = false
                                if (!isManual) {
                                    lastUpdateCheckAtMs = 0L
                                }
                                if (isManual && !autoDownload) {
                                    updateStatusText = err.message ?: "Gagal memeriksa pembaruan dari GitHub."
                                }
                            }
                    }
                }

                fun resumePendingInstallIfReady() {
                    val pending = updater.loadPendingInstall()
                    if (pending != null && readyUpdateApk == null) {
                        val (pendingFile, pendingInfo) = pending
                        availableUpdate = pendingInfo
                        readyUpdateApk = pendingFile
                        readyUpdateVersionCode = pendingInfo.versionCode
                        autoPromptedVersionCode = pendingInfo.versionCode
                    }
                    val apk = readyUpdateApk
                    val info = availableUpdate
                    if (apk != null && info != null) {
                        val apkVer = updater.getApkVersionCode(apk)
                        if (!updater.isNewerVersion(info.versionCode, info.versionName) || (apkVer > 0L && apkVer <= BuildConfig.VERSION_CODE.toLong())) {
                            updater.purgeStaleUpdateFiles(forceAll = true)
                            AgentUpdateDownloadManager.clearReadyState(applicationContext)
                            availableUpdate = null
                            readyUpdateApk = null
                            readyUpdateVersionCode = null
                            needsInstallPermission = false
                            showUpdateOverlay = false
                            return
                        }
                    }
                    if (apk != null && info != null && (needsInstallPermission || pending != null)) {
                        if (updater.canInstallPackages() && updater.isValidApkArchive(apk)) {
                            if (sessionPromptedInstallCode != info.versionCode && !updater.hasRecentlyPromptedInstall(info.versionCode)) {
                                needsInstallPermission = false
                                updater.savePendingInstall(apk, info, waitingPermission = false)
                                triggerInstallApk(apk, info)
                            }
                        } else {
                            needsInstallPermission = true
                            showUpdateOverlay = true
                        }
                    }
                }

                fun resetUiToUnpaired(reason: String?) {
                    isPaired = false
                    socketConnected = false
                    lockedPackages = emptyList()
                    pairingPin = ""
                    emergencyPin = ""
                    emergencyUnlockPinInput = ""
                    emergencyUnlockStatus = null
                    liveAlwaysAllowed = false
                    liveControlAlwaysAllowed = false
                    liveGrantReady = false
                    activeTab = AgentNavTab.HOME
                    activityLogs = store.getActivityLogs()
                    status = reason?.takeIf { it.isNotBlank() } ?: NexusForegroundService.DEFAULT_REVOKE_MESSAGE
                }

                fun refreshAgentState() {
                    accessibilityReady = hardware.isAccessibilityServiceReady()
                    accessibilityInSettings = hardware.isAccessibilityEnabledInSettings()
                    batteryExempted = hardware.isIgnoringBatteryOptimizations()
                    overlayActive = hardware.canDrawOverlays()
                    adminActive = hardware.isAdminActive()
                    isDeviceOwner = hardware.isDeviceOwner()
                    locationGranted = hardware.hasLocationPermission()
                    bgLocationGranted = hardware.hasBackgroundLocationPermission()
                    gpsEnabled = hardware.isGpsEnabled()
                    usageStatsGranted = hardware.hasUsageStatsPermission()
                    installPermGranted = updater.canInstallPackages() || hardware.isDeviceOwner()
                    socketConnected = NexusForegroundService.isSocketConnected
                    lockedPackages = store.getLockedPackages().toList()
                    enforcementMode = hardware.getEnforcementMode()
                    val nowPaired = !store.deviceId.isNullOrBlank() && !store.agentToken.isNullOrBlank()
                    val wasPaired = isPaired
                    isPaired = nowPaired
                    activityLogs = store.getActivityLogs()
                    liveAlwaysAllowed = store.liveScreenAlwaysAllowed
                    liveControlAlwaysAllowed = store.liveControlAlwaysAllowed
                    liveGrantReady = store.liveScreenAlwaysAllowed && LiveProjectionVault.hasReusableGrant(applicationContext)
                    permissionsSetupDone = store.permissionsSetupDone
                    if (wasPaired && !nowPaired) {
                        resetUiToUnpaired(NexusForegroundService.consumeRevokeReason())
                    }
                }

                fun nextPendingUpfrontStep(): UpfrontPermStep? {
                    val hasLoc = hardware.hasLocationPermission()
                    val accessReady = hardware.isDeviceOwner() || hardware.isAccessibilityServiceReady()
                    val batOk = hardware.isIgnoringBatteryOptimizations()

                    return when {
                        !hasLoc && !store.promptedRuntimePerms -> UpfrontPermStep.RUNTIME_LOC_CAM
                        !accessReady && !store.promptedAccessibility -> UpfrontPermStep.ACCESSIBILITY
                        !batOk && !store.promptedBatteryOpt -> UpfrontPermStep.BATTERY
                        else -> null
                    }
                }

                fun completeUpfrontWizard() {
                    upfrontWizardActive = false
                    currentWizardStep = null
                    store.permissionsSetupDone = true
                    permissionsSetupDone = true
                    refreshAgentState()
                    if (store.deviceId != null) {
                        NexusForegroundService.refreshPermissions(applicationContext)
                    }
                    status = if (hardware.isAppLockerEnforcementReady() && hardware.isIgnoringBatteryOptimizations()) {
                        "Setup cepat selesai & siap di latar"
                    } else {
                        "Setup awal selesai (bisa dilengkapi di tab Izin)"
                    }
                }

                fun skipAllRemainingWizardSteps() {
                    store.promptedRuntimePerms = true
                    store.promptedAccessibility = true
                    store.promptedBatteryOpt = true
                    completeUpfrontWizard()
                }

                var launchWizardStepFn: (UpfrontPermStep) -> Unit by remember { mutableStateOf({}) }

                fun advanceWizardStep() {
                    refreshAgentState()
                    val next = nextPendingUpfrontStep()
                    if (next == null) {
                        completeUpfrontWizard()
                    } else {
                        currentWizardStep = next
                        launchWizardStepFn(next)
                    }
                }

                val runtimePermsLauncher = rememberLauncherForActivityResult(
                    ActivityResultContracts.RequestMultiplePermissions()
                ) {
                    store.promptedRuntimePerms = true
                    refreshAgentState()
                    if (hardware.hasLocationPermission() && store.deviceId != null) {
                        NexusForegroundService.refreshPermissions(applicationContext)
                    }
                    if (upfrontWizardActive) {
                        advanceWizardStep()
                    }
                }

                val bgLocationLauncher = rememberLauncherForActivityResult(
                    ActivityResultContracts.RequestPermission()
                ) {
                    store.promptedBgLocation = true
                    refreshAgentState()
                    if (upfrontWizardActive) {
                        advanceWizardStep()
                    }
                }

                val accessibilitySettingsLauncher = rememberLauncherForActivityResult(
                    ActivityResultContracts.StartActivityForResult()
                ) {
                    store.promptedAccessibility = true
                    refreshAgentState()
                    NexusForegroundService.notifyEnforcementStateChanged()
                    if (upfrontWizardActive) {
                        advanceWizardStep()
                    }
                }

                val batteryOptLauncher = rememberLauncherForActivityResult(
                    ActivityResultContracts.StartActivityForResult()
                ) {
                    store.promptedBatteryOpt = true
                    refreshAgentState()
                    if (upfrontWizardActive) {
                        advanceWizardStep()
                    }
                }

                val overlaySettingsLauncher = rememberLauncherForActivityResult(
                    ActivityResultContracts.StartActivityForResult()
                ) {
                    store.promptedOverlay = true
                    refreshAgentState()
                    if (upfrontWizardActive) {
                        advanceWizardStep()
                    }
                }

                val deviceAdminLauncher = rememberLauncherForActivityResult(
                    ActivityResultContracts.StartActivityForResult()
                ) {
                    store.promptedAdmin = true
                    refreshAgentState()
                    if (upfrontWizardActive) {
                        advanceWizardStep()
                    }
                }

                val liveProjectionPregrantLauncher = rememberLauncherForActivityResult(
                    ActivityResultContracts.StartActivityForResult()
                ) { res ->
                    store.promptedLiveProjection = true
                    val data = res.data
                    if (res.resultCode == Activity.RESULT_OK && data != null) {
                        store.liveScreenAlwaysAllowed = true
                        store.liveControlAlwaysAllowed = hardware.isAccessibilityServiceReady()
                        LiveProjectionVault.saveGrant(res.resultCode, data)
                        NexusScreenShareService.prewarmStandby(applicationContext, res.resultCode, data)
                        status = "Izin Live Screen (1x) berhasil disimpan"
                    }
                    refreshAgentState()
                    if (upfrontWizardActive) {
                        advanceWizardStep()
                    }
                }

                launchWizardStepFn = { step ->
                    currentWizardStep = step
                    when (step) {
                        UpfrontPermStep.RUNTIME_LOC_CAM -> {
                            store.promptedRuntimePerms = true
                            runtimePermsLauncher.launch(
                                arrayOf(
                                    Manifest.permission.ACCESS_FINE_LOCATION,
                                    Manifest.permission.ACCESS_COARSE_LOCATION,
                                    Manifest.permission.CAMERA
                                )
                            )
                        }
                        UpfrontPermStep.ACCESSIBILITY -> {
                            store.promptedAccessibility = true
                            runCatching {
                                accessibilitySettingsLauncher.launch(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
                            }.onFailure { advanceWizardStep() }
                        }
                        UpfrontPermStep.BATTERY -> {
                            store.promptedBatteryOpt = true
                            runCatching {
                                batteryOptLauncher.launch(
                                    Intent(
                                        Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                                        Uri.parse("package:$packageName")
                                    )
                                )
                            }.onFailure {
                                runCatching {
                                    batteryOptLauncher.launch(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
                                }.onFailure { advanceWizardStep() }
                            }
                        }
                    }
                }

                fun launchNextMissingPermission() {
                    val accessOk = hardware.isDeviceOwner() || hardware.isAccessibilityServiceReady()
                    when {
                        !hardware.hasLocationPermission() -> runtimePermsLauncher.launch(
                            arrayOf(
                                Manifest.permission.ACCESS_FINE_LOCATION,
                                Manifest.permission.ACCESS_COARSE_LOCATION,
                                Manifest.permission.CAMERA
                            )
                        )
                        !accessOk -> accessibilitySettingsLauncher.launch(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
                        !hardware.isIgnoringBatteryOptimizations() -> requestBatteryOptimizationExemption()
                        else -> {
                            store.permissionsSetupDone = true
                            permissionsSetupDone = true
                            status = "Semua izin inti sudah aktif"
                        }
                    }
                }

                fun parseNexusInviteToken(raw: String?): Pair<String, String>? {
                    val text = raw?.trim().orEmpty()
                    if (text.isBlank()) return null
                    if (text.startsWith("NEXUS_INVITE|v1|", ignoreCase = true)) {
                        val parts = text.split("|")
                        if (parts.size >= 4) {
                            val srv = normalizeServerUrl(parts[2])
                            val code = parts[3].trim().uppercase().replace(Regex("[^A-Z0-9-]"), "")
                            if (srv.isNotBlank() && code.startsWith("NX-")) {
                                return srv to code
                            }
                        }
                    }
                    if (text.startsWith("nexusagent://", ignoreCase = true)) {
                        val uri = runCatching { Uri.parse(text) }.getOrNull() ?: return null
                        if (uri.host.equals("join", ignoreCase = true)) {
                            val code = uri.getQueryParameter("code")?.trim()?.uppercase()?.replace(Regex("[^A-Z0-9-]"), "").orEmpty()
                            val srv = normalizeServerUrl(uri.getQueryParameter("server").orEmpty())
                            if (srv.isNotBlank() && code.startsWith("NX-")) {
                                return srv to code
                            }
                        }
                    }
                    return null
                }

                fun clearClipboardSafely() {
                    runCatching {
                        val cm = getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                            cm.clearPrimaryClip()
                        } else {
                            cm.setPrimaryClip(ClipData.newPlainText("", ""))
                        }
                    }
                }

                fun readClipboardInvite(): Pair<String, String>? {
                    val cm = getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return null
                    val clip = runCatching { cm.primaryClip }.getOrNull() ?: return null
                    if (clip.itemCount <= 0) return null
                    val text = runCatching { clip.getItemAt(0).coerceToText(this@AgentMainActivity)?.toString() }.getOrNull()
                    return parseNexusInviteToken(text)
                }

                fun claimInviteCode(serverUrl: String, code: String, fromManualButton: Boolean) {
                    if (claimingInvite || isPaired) return
                    val cleanUrl = normalizeServerUrl(serverUrl)
                    val cleanCode = code.trim().uppercase()
                    if (cleanUrl.isBlank() || cleanCode.isBlank()) {
                        if (fromManualButton) status = "Kode undangan tidak valid atau belum lengkap"
                        return
                    }
                    if (!fromManualButton && store.lastClaimedInviteCode.equals(cleanCode, ignoreCase = true)) {
                        return
                    }
                    if (!fromManualButton && lastAutoInviteAttemptCode.equals(cleanCode, ignoreCase = true)) {
                        return
                    }
                    lastAutoInviteAttemptCode = cleanCode
                    claimingInvite = true
                    status = "Menghubungkan otomatis dengan kode $cleanCode..."
                    scope.launch {
                        val res = runCatching {
                            withContext(Dispatchers.IO) {
                                val payload = JSONObject()
                                    .put("code", cleanCode)
                                    .put("deviceName", deviceName.ifBlank { Build.MODEL })
                                    .put("manufacturer", Build.MANUFACTURER)
                                    .put("model", Build.MODEL)
                                    .put("androidVersion", Build.VERSION.RELEASE)
                                    .put("sdkVersion", Build.VERSION.SDK_INT)
                                    .put("agentVersion", BuildConfig.VERSION_NAME)
                                    .put("isDeviceOwner", hardware.isDeviceOwner())
                                    .put("hasAccessibilityPermission", hardware.isAccessibilityServiceReady())
                                    .put("hasOverlayPermission", hardware.canDrawOverlays())
                                    .put("hasAdminPermission", hardware.isAdminActive())
                                    .put("hasLocationPermission", hardware.hasLocationPermission())
                                    .put("hasBackgroundLocationPermission", hardware.hasBackgroundLocationPermission())
                                    .put("gpsEnabled", hardware.isGpsEnabled())
                                    .put("apps", hardware.getInstalledAppsJson())
                                    .toString()
                                    .toRequestBody("application/json; charset=utf-8".toMediaType())

                                val req = Request.Builder()
                                    .url("$cleanUrl/api/invites/claim")
                                    .post(payload)
                                    .build()
                                httpClient.newCall(req).execute().use { r ->
                                    val raw = r.body?.string().orEmpty().trim()
                                    if (raw.startsWith("<")) {
                                        throw IllegalStateException("Respons server bukan format API SERVER GHOSTECK")
                                    }
                                    val json = if (raw.startsWith("{")) JSONObject(raw) else JSONObject()
                                    Triple(r.isSuccessful, r.code, json)
                                }
                            }
                        }
                        claimingInvite = false
                        val (ok, httpCode, json) = res.getOrElse {
                            status = "Gagal menghubungkan otomatis: ${it.message ?: "periksa internet"}"
                            if (fromManualButton) lastAutoInviteAttemptCode = null
                            return@launch
                        }
                        if (!ok) {
                            val msg = json.optString("error").ifBlank { "Kode undangan tidak dapat dipakai ($httpCode)" }
                            status = msg
                            if (httpCode in listOf(404, 409, 410)) {
                                clearClipboardSafely()
                            }
                            if (fromManualButton) lastAutoInviteAttemptCode = null
                            return@launch
                        }

                        val newDeviceId = json.optString("deviceId")
                        val newToken = json.optString("agentToken")
                        val resolvedServer = normalizeServerUrl(json.optString("serverBaseUrl").ifBlank { cleanUrl })
                        val ownerName = json.optString("ownerName").ifBlank { "GHOSTECK REMOTE" }
                        if (newDeviceId.isBlank() || newToken.isBlank()) {
                            status = "Respons undangan tidak lengkap dari server"
                            return@launch
                        }

                        store.serverBaseUrl = resolvedServer
                        serverUrlDraft = resolvedServer
                        store.deviceId = newDeviceId
                        store.agentToken = newToken
                        store.lastClaimedInviteCode = cleanCode
                        clearClipboardSafely()
                        isPaired = true
                        store.addActivityLog(
                            "Terhubung Otomatis",
                            "Berhasil terhubung ke akun $ownerName lewat tautan undangan ($cleanCode)",
                            false
                        )
                        ContextCompat.startForegroundService(
                            this@AgentMainActivity,
                            Intent(this@AgentMainActivity, NexusForegroundService::class.java)
                        )
                        NexusKeepAliveReceiver.scheduleNextCheck(applicationContext)
                        NexusReconnectJobService.schedulePeriodicAndNetworkRecovery(applicationContext)
                        status = "Terhubung otomatis ke $ownerName"
                        if (!store.permissionsSetupDone) {
                            val firstStep = nextPendingUpfrontStep()
                            if (firstStep != null) {
                                upfrontWizardActive = true
                                currentWizardStep = firstStep
                            }
                        }
                    }
                }

                fun checkPendingInvite(forceFromManual: Boolean = false) {
                    if (isPaired || claimingInvite) return
                    val deepUri = pendingInviteUri.value
                    if (deepUri != null) {
                        val parsed = parseNexusInviteToken(deepUri.toString())
                        pendingInviteUri.value = null
                        if (parsed != null) {
                            claimInviteCode(parsed.first, parsed.second, fromManualButton = forceFromManual)
                            return
                        }
                    }
                    val clipParsed = readClipboardInvite()
                    if (clipParsed != null) {
                        claimInviteCode(clipParsed.first, clipParsed.second, fromManualButton = forceFromManual)
                    } else if (forceFromManual) {
                        status = "Belum ada kode undangan di papan klip. Salin dari halaman undangan lalu coba lagi."
                    }
                }

                LaunchedEffect(Unit) {
                    launch {
                        pendingInviteUri.collect { uri ->
                            if (uri != null && !isPaired) {
                                checkPendingInvite(forceFromManual = false)
                            }
                        }
                    }
                    launch {
                        delay(300L)
                        if (!autoInviteChecked && !isPaired) {
                            autoInviteChecked = true
                            checkPendingInvite(forceFromManual = false)
                        }
                    }
                    launch {
                        AgentUpdateInstallBus.events.collect { feedback ->
                            updateStatusText = feedback.message
                            if (feedback.success) {
                                updater.purgeStaleUpdateFiles(forceAll = true)
                                AgentUpdateDownloadManager.clearReadyState(applicationContext)
                                availableUpdate = null
                                readyUpdateApk = null
                                readyUpdateVersionCode = null
                                needsInstallPermission = false
                                showUpdateOverlay = false
                            } else if (!feedback.cancelled) {
                                showUpdateOverlay = true
                            }
                        }
                    }
                    launch {
                        AgentUpdateDownloadManager.state.collect { bg ->
                            if (bg.info != null && !updater.isNewerVersion(bg.info.versionCode, bg.info.versionName)) {
                                updater.purgeStaleUpdateFiles(forceAll = true)
                                AgentUpdateDownloadManager.clearReadyState(applicationContext)
                                return@collect
                            }
                            if (bg.info != null) {
                                val existingDate = availableUpdate?.releaseDate.orEmpty()
                                availableUpdate = if (bg.info.releaseDate.isBlank() && existingDate.isNotBlank()) {
                                    bg.info.copy(releaseDate = existingDate)
                                } else {
                                    bg.info
                                }
                            }
                            if (bg.isDownloading) {
                                updateDownloadPct = bg.progressPct ?: 0
                                needsInstallPermission = false
                                bg.statusText?.let { updateStatusText = it }
                            } else if (bg.updateTick > 0L) {
                                updateDownloadPct = null
                                if (bg.readyApk != null) {
                                    readyUpdateApk = bg.readyApk
                                    readyUpdateVersionCode = bg.readyVersionCode
                                    needsInstallPermission = bg.needsInstallPermission
                                    if (bg.needsInstallPermission) {
                                        showUpdateOverlay = true
                                    }
                                }
                                bg.statusText?.let { updateStatusText = it }
                                if (bg.errorMessage != null) {
                                    showUpdateOverlay = true
                                }
                            }
                        }
                    }
                    launch {
                        var lastHandledRevokeSeq = NexusForegroundService.revokedEventSeq.value
                        NexusForegroundService.revokedEventSeq.collect { seq ->
                            if (seq > lastHandledRevokeSeq) {
                                lastHandledRevokeSeq = seq
                                if (store.deviceId.isNullOrBlank() || store.agentToken.isNullOrBlank()) {
                                    resetUiToUnpaired(NexusForegroundService.consumeRevokeReason())
                                }
                            }
                        }
                    }
                    resumePendingInstallIfReady()
                    runUpdateCheck(autoDownload = true, forceShowOverlay = false)
                    if (!store.permissionsSetupDone && !wizardAutoStarted) {
                        wizardAutoStarted = true
                        val firstStep = nextPendingUpfrontStep()
                        if (firstStep != null) {
                            upfrontWizardActive = true
                            currentWizardStep = firstStep
                        } else {
                            completeUpfrontWizard()
                        }
                    }
                    if (store.deviceId != null && store.agentToken != null) {
                        ContextCompat.startForegroundService(
                            this@AgentMainActivity,
                            Intent(this@AgentMainActivity, NexusForegroundService::class.java)
                        )
                        NexusKeepAliveReceiver.scheduleNextCheck(applicationContext)
                        NexusReconnectJobService.schedulePeriodicAndNetworkRecovery(applicationContext)
                    }
                    while (isActive) {
                        refreshAgentState()
                        if (socketConnected && availableUpdate == null && lastUpdateCheckAtMs == 0L && updateDownloadPct == null) {
                            runUpdateCheck(autoDownload = true, forceShowOverlay = false, isManual = false)
                        }
                        delay(1500)
                    }
                }

                val lifecycleOwner = LocalLifecycleOwner.current
                DisposableEffect(lifecycleOwner) {
                    val observer = LifecycleEventObserver { _, event ->
                        if (event == Lifecycle.Event.ON_RESUME) {
                            if (store.isFullscreenMessageActive()) {
                                FullScreenMessageActivity.show(
                                    context = this@AgentMainActivity,
                                    title = store.getActiveFullscreenMessageTitle(),
                                    body = store.getActiveFullscreenMessageBody(),
                                    sentBy = store.getActiveFullscreenMessageSentBy(),
                                    endsAtMs = store.getActiveFullscreenMessageEndsAtMs()
                                )
                                return@LifecycleEventObserver
                            } else if (store.isCustomLockActive()) {
                                CustomPasswordLockActivity.show(
                                    context = this@AgentMainActivity,
                                    title = store.getCustomLockTitle(),
                                    message = store.getCustomLockMessage(),
                                    lockedBy = store.getCustomLockLockedBy(),
                                    pinLength = store.getCustomLockPinLength()
                                )
                                return@LifecycleEventObserver
                            }
                            refreshAgentState()
                            NexusForegroundService.notifyEnforcementStateChanged()
                            resumePendingInstallIfReady()
                            if (!isPaired && !claimingInvite) {
                                scope.launch {
                                    delay(250L)
                                    checkPendingInvite(forceFromManual = false)
                                }
                            }
                            val now = System.currentTimeMillis()
                            val interval = if (availableUpdate == null) 25_000L else 120_000L
                            if (now - lastUpdateCheckAtMs >= interval && updateDownloadPct == null) {
                                val currentAvail = availableUpdate
                                val alreadyHandled = currentAvail != null && (
                                    readyUpdateVersionCode == currentAvail.versionCode ||
                                        sessionPromptedInstallCode == currentAvail.versionCode ||
                                        updater.hasRecentlyPromptedInstall(currentAvail.versionCode)
                                    )
                                runUpdateCheck(autoDownload = !alreadyHandled, forceShowOverlay = false)
                            }
                        }
                    }
                    lifecycleOwner.lifecycle.addObserver(observer)
                    onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
                }

                val qrLauncher = rememberLauncherForActivityResult(ScanContract()) { result ->
                    val raw = result.contents ?: return@rememberLauncherForActivityResult
                    runCatching {
                        val json = JSONObject(raw)
                        val scannedPin = json.optString("pin")
                        val scannedUrl = json.optString("serverUrl")
                        if (scannedPin.length == 6) {
                            pairingPin = scannedPin
                            if (scannedUrl.startsWith("http://") || scannedUrl.startsWith("https://")) {
                                val normalized = scannedUrl.trimEnd('/')
                                store.serverBaseUrl = normalized
                                serverUrlDraft = normalized
                            }
                            status = "Kode QR terbaca · PIN $scannedPin siap dikirim"
                        } else {
                            status = "Kode QR tidak memiliki PIN 6 digit yang valid"
                        }
                    }.onFailure {
                        status = "Format Kode QR tidak valid"
                    }
                }

                val coreReadyCount = (if (accessibilityReady || isDeviceOwner) 1 else 0) +
                    (if (batteryExempted) 1 else 0)
                val readinessProgress by animateFloatAsState(
                    targetValue = (coreReadyCount / 2f).coerceIn(0f, 1f),
                    animationSpec = tween(400),
                    label = "readiness"
                )
                val lockerReady = isDeviceOwner || accessibilityReady
                val fullyOptimized = lockerReady && batteryExempted

                    val glassCfg = LocalAgentGlassConfig.current
                    val isPureClear = glassCfg.isPureClear
                    val isAnimeDark = glassCfg.isAnimeDark
                    val isCobaltLiquid = glassCfg.isCobaltLiquid
                    val isConanComic = glassCfg.isConanComic
                    val isSaitamaComic = glassCfg.isSaitamaComic
                    val isCrimsonLady = glassCfg.isCrimsonLady
                    val isMangaPaper = glassCfg.isMangaPaper
                    val isRobotGlass = glassCfg.isRobotGlass
                    val hasHeroShowcase = glassCfg.hasHeroShowcase
                    val agentHue = glassCfg.hueShift
                    val agentHueFilter = remember(agentHue) {
                        if (agentHue != 0f) ColorFilter.colorMatrix(agentHueShiftColorMatrix(agentHue)) else null
                    }

                    BoxWithConstraints(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(shiftAgentColorHue(glassCfg.style.deepBg, agentHue))
                            .graphicsLayer {
                                val t = mainEnterAlpha.value
                                alpha = t
                                val s = 0.96f + 0.04f * t
                                scaleX = s
                                scaleY = s
                            }
                            .background(
                                Brush.radialGradient(
                                    listOf(
                                        shiftAgentColorHue(glassCfg.style.centerTint, agentHue),
                                        shiftAgentColorHue(glassCfg.style.midBg, agentHue),
                                        shiftAgentColorHue(glassCfg.style.deepBg, agentHue)
                                    )
                                )
                            )
                    ) {
                        val compactScreen = maxWidth < 360.dp
                        val tabletScreen = maxWidth >= 600.dp
                        val horizontalPad = when {
                            compactScreen -> 12.dp
                            tabletScreen -> 24.dp
                            else -> 16.dp
                        }
                        val cardPad = if (compactScreen) 13.dp else 16.dp
                        val contentMaxWidth = if (tabletScreen) 680.dp else 580.dp
                        val glowStrength = glassCfg.glowIntensity.coerceIn(0f, 1f)

                        when {
                            isMangaPaper -> {
                                Canvas(modifier = Modifier.fillMaxSize()) {
                                    val w = size.width
                                    val h = size.height
                                    drawRect(
                                        brush = Brush.verticalGradient(
                                            listOf(Color(0xFFFBF4E6), Color(0xFFF3E7CE), Color(0xFFEADAB9))
                                        )
                                    )
                                    val grainColor = Color(0xFF544738).copy(alpha = 0.08f)
                                    val step = 18.dp.toPx()
                                    var y = 6.dp.toPx()
                                    var rowIdx = 0
                                    while (y < h) {
                                        var x = if (rowIdx % 2 == 0) 6.dp.toPx() else 15.dp.toPx()
                                        while (x < w) {
                                            drawCircle(color = grainColor, radius = 0.9.dp.toPx(), center = Offset(x, y))
                                            x += step
                                        }
                                        y += step
                                        rowIdx++
                                    }
                                    val dotInk = Color(0xFF111111)
                                    val dStep = 7.dp.toPx()
                                    for (r in 0..5) {
                                        for (c in 0..(6 - r)) {
                                            val alpha = (0.16f - r * 0.018f - c * 0.014f).coerceAtLeast(0.03f)
                                            drawCircle(
                                                color = dotInk.copy(alpha = alpha),
                                                radius = (2.1f - r * 0.22f).dp.toPx().coerceAtLeast(0.6.dp.toPx()),
                                                center = Offset(10.dp.toPx() + c * dStep, 10.dp.toPx() + r * dStep)
                                            )
                                            drawCircle(
                                                color = dotInk.copy(alpha = alpha),
                                                radius = (2.1f - r * 0.22f).dp.toPx().coerceAtLeast(0.6.dp.toPx()),
                                                center = Offset(w - 10.dp.toPx() - c * dStep, h - 10.dp.toPx() - r * dStep)
                                            )
                                        }
                                    }
                                    drawRect(
                                        color = Color(0x28111111),
                                        topLeft = Offset(6.dp.toPx(), 6.dp.toPx()),
                                        size = Size((w - 12.dp.toPx()).coerceAtLeast(1f), (h - 12.dp.toPx()).coerceAtLeast(1f)),
                                        style = Stroke(width = 1.2.dp.toPx())
                                    )
                                }
                            }

                            isAnimeDark -> {
                                Image(
                                    painter = painterResource(id = R.drawable.nexus_theme_anime_bg),
                                    contentDescription = null,
                                    contentScale = ContentScale.Crop,
                                    alignment = Alignment.TopCenter,
                                    colorFilter = agentHueFilter,
                                    modifier = Modifier.fillMaxSize().alpha(0.92f)
                                )
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .background(
                                            Brush.verticalGradient(
                                                0.0f to Color(0x18000000),
                                                0.24f to Color(0x36000000),
                                                0.50f to Color(0x88030406),
                                                1.0f to Color(0xCF020203)
                                            )
                                        )
                                )
                            }

                            isConanComic -> {
                                Image(
                                    painter = painterResource(id = R.drawable.nexus_theme_conan_manga),
                                    contentDescription = null,
                                    contentScale = ContentScale.Crop,
                                    alignment = Alignment.Center,
                                    colorFilter = agentHueFilter,
                                    modifier = Modifier.fillMaxSize().alpha(0.24f)
                                )
                                Image(
                                    painter = painterResource(id = R.drawable.nexus_theme_conan_glass),
                                    contentDescription = null,
                                    contentScale = ContentScale.Crop,
                                    alignment = Alignment.TopCenter,
                                    colorFilter = agentHueFilter,
                                    modifier = Modifier.fillMaxSize().alpha(0.84f)
                                )
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .background(
                                            Brush.verticalGradient(
                                                0.0f to shiftAgentColorHue(Color(0x1E0D0906), agentHue),
                                                0.26f to shiftAgentColorHue(Color(0x3E120B07), agentHue),
                                                0.56f to shiftAgentColorHue(Color(0xAA0C0805), agentHue),
                                                1.0f to shiftAgentColorHue(Color(0xDC060403), agentHue)
                                            )
                                        )
                                )
                            }

                            isSaitamaComic -> {
                                Image(
                                    painter = painterResource(id = R.drawable.nexus_theme_saitama_manga),
                                    contentDescription = null,
                                    contentScale = ContentScale.Crop,
                                    alignment = Alignment.Center,
                                    colorFilter = agentHueFilter,
                                    modifier = Modifier.fillMaxSize().alpha(0.26f)
                                )
                                Image(
                                    painter = painterResource(id = R.drawable.nexus_theme_saitama_suit),
                                    contentDescription = null,
                                    contentScale = ContentScale.Crop,
                                    alignment = Alignment.TopCenter,
                                    colorFilter = agentHueFilter,
                                    modifier = Modifier.fillMaxSize().alpha(0.82f)
                                )
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .background(
                                            Brush.verticalGradient(
                                                0.0f to shiftAgentColorHue(Color(0x1808080A), agentHue),
                                                0.28f to shiftAgentColorHue(Color(0x3C0B0B0F), agentHue),
                                                0.58f to shiftAgentColorHue(Color(0xAD070709), agentHue),
                                                1.0f to shiftAgentColorHue(Color(0xDF040406), agentHue)
                                            )
                                        )
                                )
                            }

                            isCrimsonLady -> {
                                Image(
                                    painter = painterResource(id = R.drawable.nexus_theme_crimson_lady),
                                    contentDescription = null,
                                    contentScale = ContentScale.Crop,
                                    alignment = Alignment.TopCenter,
                                    colorFilter = agentHueFilter,
                                    modifier = Modifier.fillMaxSize().alpha(0.92f)
                                )
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .background(
                                            Brush.verticalGradient(
                                                0.0f to shiftAgentColorHue(Color(0x16090104), agentHue),
                                                0.28f to shiftAgentColorHue(Color(0x34130309), agentHue),
                                                0.58f to shiftAgentColorHue(Color(0xA8120308), agentHue),
                                                1.0f to shiftAgentColorHue(Color(0xDC060103), agentHue)
                                            )
                                        )
                                )
                            }

                            isCobaltLiquid -> {
                                Image(
                                    painter = painterResource(id = R.drawable.nexus_theme_liquid_blue_bg),
                                    contentDescription = null,
                                    contentScale = ContentScale.Crop,
                                    alignment = Alignment.Center,
                                    colorFilter = agentHueFilter,
                                    modifier = Modifier.fillMaxSize().alpha(0.96f)
                                )
                                if (isRobotGlass) {
                                    Box(
                                        modifier = Modifier
                                            .align(Alignment.TopEnd)
                                            .offset(x = 8.dp, y = 54.dp)
                                            .size(220.dp)
                                            .alpha(0.88f)
                                    ) {
                                        Image(
                                            painter = painterResource(id = R.drawable.nexus_theme_robot_mascot),
                                            contentDescription = null,
                                            contentScale = ContentScale.Fit,
                                            colorFilter = agentHueFilter,
                                            modifier = Modifier.fillMaxSize()
                                        )
                                    }
                                }
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .background(
                                            Brush.verticalGradient(
                                                0.0f to shiftAgentColorHue(Color(0x22020A22), agentHue),
                                                0.5f to shiftAgentColorHue(Color(0x34030C28), agentHue),
                                                1.0f to shiftAgentColorHue(Color(0x66020616), agentHue)
                                            )
                                        )
                                )
                            }

                            else -> {
                                Canvas(modifier = Modifier.fillMaxSize()) {
                                    val w = size.width
                                    val h = size.height
                                    val streakPath = Path().apply {
                                        moveTo(w * 0.35f, 0f)
                                        lineTo(w * 0.72f, 0f)
                                        lineTo(w * 0.16f, h * 0.85f)
                                        lineTo(0f, h * 0.85f)
                                        close()
                                    }
                                    drawPath(
                                        path = streakPath,
                                        brush = Brush.linearGradient(
                                            colors = listOf(
                                                Color.White.copy(alpha = 0.045f * (0.4f + glowStrength)),
                                                Color.White.copy(alpha = 0.015f),
                                                Color.Transparent
                                            ),
                                            start = Offset(w * 0.5f, 0f),
                                            end = Offset(0f, h * 0.8f)
                                        )
                                    )
                                    drawCircle(
                                        brush = Brush.radialGradient(
                                            colors = listOf(
                                                Color.White.copy(alpha = 0.09f * glowStrength),
                                                Color.Transparent
                                            ),
                                            center = Offset(size.width * 0.78f, size.height * 0.18f),
                                            radius = size.minDimension * 0.62f
                                        ),
                                        radius = size.minDimension * 0.62f,
                                        center = Offset(size.width * 0.78f, size.height * 0.18f)
                                    )
                                }
                            }
                        }

                        if (!hasHeroShowcase && glowStrength > 0.02f) {
                            Box(
                                modifier = Modifier
                                    .size(260.dp)
                                    .align(Alignment.TopEnd)
                                    .then(if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) Modifier.blur(64.dp) else Modifier)
                                    .background(glassCfg.style.topOrb.copy(alpha = glassCfg.style.topOrb.alpha * glowStrength), CircleShape)
                            )
                            Box(
                                modifier = Modifier
                                    .size(240.dp)
                                    .align(Alignment.BottomStart)
                                    .then(if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) Modifier.blur(64.dp) else Modifier)
                                    .background(glassCfg.style.bottomOrb.copy(alpha = glassCfg.style.bottomOrb.alpha * glowStrength), CircleShape)
                            )
                        }

                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .statusBarsPadding()
                                .displayCutoutPadding()
                                .imePadding(),
                            contentAlignment = Alignment.TopCenter
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .widthIn(max = contentMaxWidth)
                            ) {
                                // 1. Floating Liquid Glass / Comic Panel Header
                                val headerRadiusDp = when {
                                    isMangaPaper -> 6.dp
                                    isSaitamaComic -> 10.dp
                                    isConanComic -> 12.dp
                                    isAnimeDark -> (glassCfg.cornerRadius - 6f).coerceAtLeast(10f).dp
                                    isCrimsonLady -> (glassCfg.cornerRadius + 4f).coerceAtMost(32f).dp
                                    else -> glassCfg.cornerRadius.dp
                                }
                                val headerShape = RoundedCornerShape(headerRadiusDp)
                                val headerClarity = glassCfg.transparency.coerceIn(0.15f, 0.95f)
                                val headerBrush = when {
                                    isMangaPaper -> Brush.linearGradient(listOf(Color(0xFFFCF8EF), Color(0xFFF3E7CE)))
                                    isAnimeDark -> {
                                        val ba = ((1f - headerClarity) * 0.32f + 0.44f).coerceIn(0.40f, 0.80f)
                                        Brush.linearGradient(listOf(Color(0xFF14151A).copy(alpha = ba), Color(0xFF060608).copy(alpha = ba)))
                                    }
                                    isConanComic -> {
                                        val ba = ((1f - headerClarity) * 0.34f + 0.44f).coerceIn(0.38f, 0.82f)
                                        Brush.linearGradient(
                                            listOf(
                                                shiftAgentColorHue(Color(0xFF231A13), glassCfg.hueShift).copy(alpha = ba),
                                                shiftAgentColorHue(Color(0xFF0C0805), glassCfg.hueShift).copy(alpha = ba)
                                            )
                                        )
                                    }
                                    isSaitamaComic -> {
                                        val ba = ((1f - headerClarity) * 0.34f + 0.44f).coerceIn(0.38f, 0.82f)
                                        Brush.linearGradient(
                                            listOf(
                                                shiftAgentColorHue(Color(0xFF1C1C22), glassCfg.hueShift).copy(alpha = ba),
                                                shiftAgentColorHue(Color(0xFF070709), glassCfg.hueShift).copy(alpha = ba)
                                            )
                                        )
                                    }
                                    isCrimsonLady -> {
                                        val ba = ((1f - headerClarity) * 0.34f + 0.42f).coerceIn(0.36f, 0.80f)
                                        Brush.linearGradient(
                                            listOf(
                                                shiftAgentColorHue(Color(0xFF340A18), glassCfg.hueShift).copy(alpha = ba),
                                                shiftAgentColorHue(Color(0xFF0E0206), glassCfg.hueShift).copy(alpha = ba)
                                            )
                                        )
                                    }
                                    isCobaltLiquid -> {
                                        val ba = ((1f - headerClarity) * 0.42f + 0.24f).coerceIn(0.22f, 0.68f)
                                        Brush.linearGradient(
                                            listOf(
                                                shiftAgentColorHue(Color(0xFF1B4DB8), glassCfg.hueShift).copy(alpha = ba * 0.72f),
                                                shiftAgentColorHue(Color(0xFF061436), glassCfg.hueShift).copy(alpha = ba * 0.80f)
                                            )
                                        )
                                    }
                                    else -> {
                                        Brush.linearGradient(
                                            listOf(
                                                Color.White.copy(alpha = ((1f - headerClarity) * 0.20f + 0.03f).coerceIn(0.025f, 0.22f)),
                                                Color.Black.copy(alpha = ((1f - headerClarity) * 0.24f + 0.04f).coerceIn(0.03f, 0.26f))
                                            )
                                        )
                                    }
                                }
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = horizontalPad, vertical = 10.dp)
                                        .drawBehind {
                                            val cr = headerRadiusDp.toPx()
                                            if (isMangaPaper) {
                                                val off = 3.5.dp.toPx()
                                                drawRoundRect(
                                                    color = Color(0xFF111111),
                                                    topLeft = Offset(off, off),
                                                    size = size,
                                                    cornerRadius = CornerRadius(cr, cr)
                                                )
                                            } else if (isSaitamaComic) {
                                                val off = 3.dp.toPx()
                                                drawRoundRect(
                                                    color = Color(0xCCEF4444),
                                                    topLeft = Offset(off, off),
                                                    size = size,
                                                    cornerRadius = CornerRadius(cr, cr)
                                                )
                                            } else if (isAnimeDark) {
                                                val off = 2.dp.toPx()
                                                drawRoundRect(
                                                    color = Color(0x40FFFFFF),
                                                    topLeft = Offset(off, off),
                                                    size = size,
                                                    cornerRadius = CornerRadius(cr, cr)
                                                )
                                            }
                                        }
                                        .clip(headerShape)
                                        .background(headerBrush, headerShape)
                                        .drawWithContent {
                                            drawContent()
                                            val cr = headerRadiusDp.toPx()
                                            if (isMangaPaper) {
                                                drawRoundRect(
                                                    color = Color(0xFF111111),
                                                    topLeft = Offset(1.dp.toPx(), 1.dp.toPx()),
                                                    size = Size((size.width - 2.dp.toPx()).coerceAtLeast(1f), (size.height - 2.dp.toPx()).coerceAtLeast(1f)),
                                                    cornerRadius = CornerRadius(cr, cr),
                                                    style = Stroke(width = 2.dp.toPx())
                                                )
                                            } else {
                                                drawRoundRect(
                                                    brush = Brush.verticalGradient(
                                                        colors = listOf(Color.White.copy(alpha = if (isCobaltLiquid || isCrimsonLady) 0.22f else 0.18f), Color.Transparent),
                                                        startY = 0f,
                                                        endY = size.height * 0.45f
                                                    ),
                                                    topLeft = Offset.Zero,
                                                    size = Size(size.width, size.height * 0.46f),
                                                    cornerRadius = CornerRadius(cr, cr)
                                                )
                                                drawRoundRect(
                                                    brush = Brush.sweepGradient(
                                                        when {
                                                            isConanComic -> listOf(
                                                                shiftAgentColorHue(Color(0xFFFDE68A), glassCfg.hueShift).copy(alpha = 0.92f),
                                                                shiftAgentColorHue(Color(0xFFFBBF24), glassCfg.hueShift).copy(alpha = 0.82f),
                                                                shiftAgentColorHue(Color(0xFFEF4444), glassCfg.hueShift).copy(alpha = 0.78f),
                                                                shiftAgentColorHue(Color(0xFFFDE68A), glassCfg.hueShift).copy(alpha = 0.92f)
                                                            )
                                                            isSaitamaComic -> listOf(
                                                                shiftAgentColorHue(Color(0xFFFACC15), glassCfg.hueShift).copy(alpha = 0.92f),
                                                                Color.White.copy(alpha = 0.82f),
                                                                shiftAgentColorHue(Color(0xFFEF4444), glassCfg.hueShift).copy(alpha = 0.80f),
                                                                shiftAgentColorHue(Color(0xFFFACC15), glassCfg.hueShift).copy(alpha = 0.92f)
                                                            )
                                                            isCrimsonLady -> listOf(
                                                                shiftAgentColorHue(Color(0xFFFDA4AF), glassCfg.hueShift).copy(alpha = 0.92f),
                                                                shiftAgentColorHue(Color(0xFFF43F5E), glassCfg.hueShift).copy(alpha = 0.86f),
                                                                shiftAgentColorHue(Color(0xFFE11D48), glassCfg.hueShift).copy(alpha = 0.76f),
                                                                shiftAgentColorHue(Color(0xFFFDA4AF), glassCfg.hueShift).copy(alpha = 0.92f)
                                                            )
                                                            isCobaltLiquid -> listOf(
                                                                Color.White.copy(alpha = 0.94f),
                                                                shiftAgentColorHue(Color(0xFF60A5FA), glassCfg.hueShift).copy(alpha = 0.88f),
                                                                shiftAgentColorHue(Color(0xFF38BDF8), glassCfg.hueShift).copy(alpha = 0.76f),
                                                                shiftAgentColorHue(Color(0xFF93C5FD), glassCfg.hueShift).copy(alpha = 0.84f),
                                                                Color.White.copy(alpha = 0.94f)
                                                            )
                                                            else -> listOf(
                                                                Color.White.copy(alpha = (glassCfg.borderOpacity * 1.48f).coerceIn(0.24f, 0.88f)),
                                                                Color(0xFFE4E4E7).copy(alpha = (glassCfg.borderOpacity * 0.55f).coerceIn(0.10f, 0.36f)),
                                                                Color.White.copy(alpha = (glassCfg.borderOpacity * 1.15f).coerceIn(0.16f, 0.68f)),
                                                                Color(0xFFA1A1AA).copy(alpha = (glassCfg.borderOpacity * 0.45f).coerceIn(0.08f, 0.30f)),
                                                                Color.White.copy(alpha = (glassCfg.borderOpacity * 1.48f).coerceIn(0.24f, 0.88f))
                                                            )
                                                        },
                                                        center = Offset(size.width * 0.5f, size.height * 0.5f)
                                                    ),
                                                    topLeft = Offset(0.75.dp.toPx(), 0.75.dp.toPx()),
                                                    size = Size((size.width - 1.5.dp.toPx()).coerceAtLeast(1f), (size.height - 1.5.dp.toPx()).coerceAtLeast(1f)),
                                                    cornerRadius = CornerRadius(cr, cr),
                                                    style = Stroke(width = if (isSaitamaComic) 1.8.dp.toPx() else 1.25.dp.toPx())
                                                )
                                            }
                                        }
                                        .padding(horizontal = 14.dp, vertical = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Row(
                                        modifier = Modifier.weight(1f),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(38.dp)
                                                .background(
                                                    when {
                                                        isMangaPaper -> Color(0xFFF0E3CA)
                                                        isConanComic -> Color(0x36FBBF24)
                                                        isSaitamaComic -> Color(0x36FACC15)
                                                        isCrimsonLady -> Color(0x36F43F5E)
                                                        isCobaltLiquid -> Color(0x443B82F6)
                                                        else -> Color(0x22FFFFFF)
                                                    },
                                                    RoundedCornerShape(if (isMangaPaper) 6.dp else 12.dp)
                                                )
                                                .border(
                                                    if (isMangaPaper) 1.8.dp else 1.dp,
                                                    when {
                                                        isMangaPaper -> Color(0xFF111111)
                                                        isConanComic -> Color(0xAAFDE68A)
                                                        isSaitamaComic -> Color(0xAAFACC15)
                                                        isCrimsonLady -> Color(0xAAF43F5E)
                                                        isCobaltLiquid -> Color(0xAA93C5FD)
                                                        else -> Color(0x66FFFFFF)
                                                    },
                                                    RoundedCornerShape(if (isMangaPaper) 6.dp else 12.dp)
                                                ),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            Icons.Rounded.Shield,
                                            contentDescription = null,
                                            tint = AgentPalette.PrimaryAccent,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                    Column {
                                        Text(
                                            text = "GHOSTECK · ${activeTab.label}",
                                            fontSize = if (compactScreen) 15.sp else 17.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = AgentPalette.TextPrimary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = status,
                                            fontSize = 11.sp,
                                            color = AgentPalette.TextMuted,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(32.dp)
                                            .clip(RoundedCornerShape(if (isMangaPaper) 6.dp else 10.dp))
                                            .background(AgentPalette.InnerSurface)
                                            .border(if (isMangaPaper) 1.5.dp else 1.dp, AgentPalette.InnerBorder, RoundedCornerShape(if (isMangaPaper) 6.dp else 10.dp))
                                            .clickable { activeTab = AgentNavTab.THEME },
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            Icons.Rounded.Tune,
                                            contentDescription = "Tema & Transparansi",
                                            tint = AgentPalette.PrimaryAccent,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                    Box(
                                        modifier = Modifier
                                            .background(
                                                if (socketConnected) AgentPalette.EmeraldBg else AgentPalette.AmberBg,
                                                RoundedCornerShape(if (isMangaPaper) 6.dp else 999.dp)
                                            )
                                            .border(
                                                if (isMangaPaper) 1.5.dp else 1.dp,
                                                when {
                                                    isMangaPaper -> Color(0xFF111111)
                                                    isPureClear -> if (socketConnected) Color(0x45FFFFFF) else Color(0x35FFFFFF)
                                                    else -> if (socketConnected) Color(0x6610B981) else Color(0x66F59E0B)
                                                },
                                                RoundedCornerShape(if (isMangaPaper) 6.dp else 999.dp)
                                            )
                                            .padding(horizontal = 10.dp, vertical = 5.dp)
                                    ) {
                                        Text(
                                            text = if (socketConnected) "Terhubung" else if (isPaired) "Menyambung" else "Siaga",
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = if (socketConnected) AgentPalette.EmeraldOk else AgentPalette.AmberWarn
                                        )
                                    }
                                }
                            }

                            // 2. Konten Tab Utama (Rapi, Terpisah per Panel, Tidak Menumpuk)
                            AnimatedContent(
                                targetState = activeTab,
                                transitionSpec = {
                                    val ease = CubicBezierEasing(0.16f, 1f, 0.3f, 1f)
                                    fadeIn(tween(220, easing = ease)).togetherWith(fadeOut(tween(150)))
                                },
                                label = "agent_tab_content",
                                modifier = Modifier.weight(1f)
                            ) { tab ->
                                Column(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .verticalScroll(rememberScrollState())
                                        .navigationBarsPadding()
                                        .padding(start = horizontalPad, end = horizontalPad, top = 4.dp, bottom = 128.dp),
                                    verticalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    // Spanduk Pemberitahuan Pembaruan (hanya pemberitahuan — konfirmasi di popup dialog)
                                    AnimatedVisibility(
                                        visible = availableUpdate != null,
                                        enter = fadeIn(tween(220)) + expandVertically(tween(220)),
                                        exit = fadeOut(tween(180)) + shrinkVertically(tween(180))
                                    ) {
                                        val info = availableUpdate
                                        if (info != null) {
                                            AgentGlassCard(accent = AgentPalette.PrimaryAccent, cardPadding = cardPad) {
                                                Column(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .clickable { showUpdateOverlay = true },
                                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                                ) {
                                                    Row(
                                                        modifier = Modifier.fillMaxWidth(),
                                                        verticalAlignment = Alignment.CenterVertically,
                                                        horizontalArrangement = Arrangement.SpaceBetween
                                                    ) {
                                                        Text(
                                                            text = "PEMBARUAN APK",
                                                            fontSize = 10.sp,
                                                            fontWeight = FontWeight.Bold,
                                                            color = AgentPalette.PrimaryAccent
                                                        )
                                                        if (info.releaseDate.isNotBlank()) {
                                                            Text(
                                                                text = "Rilis ${info.releaseDate}",
                                                                fontSize = 10.sp,
                                                                fontWeight = FontWeight.SemiBold,
                                                                color = AgentPalette.PrimaryAccent
                                                            )
                                                        }
                                                    }
                                                    Row(
                                                        modifier = Modifier.fillMaxWidth(),
                                                        verticalAlignment = Alignment.CenterVertically,
                                                        horizontalArrangement = Arrangement.SpaceBetween
                                                    ) {
                                                        Row(
                                                            verticalAlignment = Alignment.CenterVertically,
                                                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                                                            modifier = Modifier.weight(1f)
                                                        ) {
                                                            Icon(Icons.Rounded.SystemUpdate, contentDescription = null, tint = AgentPalette.PrimaryAccent)
                                                            Column {
                                                                Text(
                                                                    text = "Versi baru v${info.versionName} tersedia",
                                                                    fontWeight = FontWeight.Bold,
                                                                    color = AgentPalette.TextPrimary,
                                                                    fontSize = 13.sp
                                                                )
                                                                Text(
                                                                    text = "Ketuk untuk melihat apa yang baru & konfirmasi perbarui.",
                                                                    fontSize = 11.sp,
                                                                    color = AgentPalette.TextMuted
                                                                )
                                                            }
                                                        }
                                                        Text(
                                                            text = "Lihat",
                                                            fontWeight = FontWeight.Bold,
                                                            fontSize = 12.sp,
                                                            color = AgentPalette.PrimaryAccent
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }

                                    when (tab) {
                                        AgentNavTab.HOME -> {
                                            if (hasHeroShowcase) {
                                                Box(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .height(126.dp)
                                                ) {
                                                    when {
                                                        isMangaPaper -> {
                                                            Row(
                                                                modifier = Modifier
                                                                    .fillMaxSize()
                                                                    .drawBehind {
                                                                        drawRoundRect(
                                                                            color = Color(0xFF111111),
                                                                            topLeft = Offset(3.5.dp.toPx(), 3.5.dp.toPx()),
                                                                            size = size,
                                                                            cornerRadius = CornerRadius(6.dp.toPx(), 6.dp.toPx())
                                                                        )
                                                                    }
                                                                    .clip(RoundedCornerShape(6.dp))
                                                                    .background(Brush.linearGradient(listOf(Color(0xFFFCF8EF), Color(0xFFF3E7CE))))
                                                                    .border(2.2.dp, Color(0xFF111111), RoundedCornerShape(6.dp))
                                                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                                                                verticalAlignment = Alignment.CenterVertically,
                                                                horizontalArrangement = Arrangement.SpaceBetween
                                                            ) {
                                                                Column(
                                                                    modifier = Modifier.weight(1f),
                                                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                                                ) {
                                                                    Box(
                                                                        modifier = Modifier
                                                                            .background(Color(0xFF111111), RoundedCornerShape(4.dp))
                                                                            .padding(horizontal = 7.dp, vertical = 2.dp)
                                                                    ) {
                                                                        Text(
                                                                            text = "MANGA EDITION · AGEN",
                                                                            fontSize = 9.sp,
                                                                            fontWeight = FontWeight.Black,
                                                                            letterSpacing = 0.6.sp,
                                                                            color = Color(0xFFFCF8EF)
                                                                        )
                                                                    }
                                                                    Text(
                                                                        text = "GHOSTECK · Distrax",
                                                                        fontSize = 19.sp,
                                                                        fontWeight = FontWeight.Black,
                                                                        fontStyle = FontStyle.Italic,
                                                                        color = Color(0xFF111111)
                                                                    )
                                                                    Text(
                                                                        text = "Panel tinta klasik siap siaga.",
                                                                        fontSize = 11.sp,
                                                                        fontWeight = FontWeight.SemiBold,
                                                                        color = Color(0xFF544738)
                                                                    )
                                                                }
                                                                Image(
                                                                    painter = painterResource(id = R.drawable.nexus_theme_saitama_suit),
                                                                    contentDescription = "Saitama Manga",
                                                                    contentScale = ContentScale.Crop,
                                                                    alignment = Alignment.TopCenter,
                                                                    modifier = Modifier
                                                                        .size(width = 84.dp, height = 104.dp)
                                                                        .clip(RoundedCornerShape(4.dp))
                                                                        .border(2.dp, Color(0xFF111111), RoundedCornerShape(4.dp))
                                                                )
                                                            }
                                                        }

                                                        isAnimeDark -> {
                                                            Column(
                                                                modifier = Modifier
                                                                    .align(Alignment.BottomEnd)
                                                                    .padding(end = 6.dp, bottom = 4.dp),
                                                                horizontalAlignment = Alignment.CenterHorizontally
                                                            ) {
                                                                Canvas(modifier = Modifier.size(width = 22.dp, height = 13.dp)) {
                                                                    val crown = Path().apply {
                                                                        moveTo(size.width * 0.1f, size.height * 0.9f)
                                                                        lineTo(size.width * 0.05f, size.height * 0.2f)
                                                                        lineTo(size.width * 0.32f, size.height * 0.58f)
                                                                        lineTo(size.width * 0.5f, size.height * 0.05f)
                                                                        lineTo(size.width * 0.68f, size.height * 0.58f)
                                                                        lineTo(size.width * 0.95f, size.height * 0.2f)
                                                                        lineTo(size.width * 0.9f, size.height * 0.9f)
                                                                        close()
                                                                    }
                                                                    drawPath(
                                                                        path = crown,
                                                                        color = Color.White.copy(alpha = 0.85f),
                                                                        style = Stroke(width = 1.5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                                                                    )
                                                                }
                                                                Text(
                                                                    text = "GHOSTECK\nDISTRAX",
                                                                    fontSize = 14.sp,
                                                                    lineHeight = 14.sp,
                                                                    fontWeight = FontWeight.Black,
                                                                    fontStyle = FontStyle.Italic,
                                                                    color = Color.White.copy(alpha = 0.92f)
                                                                )
                                                            }
                                                        }

                                                        isConanComic -> {
                                                            Column(
                                                                modifier = Modifier
                                                                    .align(Alignment.BottomEnd)
                                                                    .padding(end = 4.dp, bottom = 4.dp),
                                                                horizontalAlignment = Alignment.End
                                                            ) {
                                                                Box(
                                                                    modifier = Modifier
                                                                        .background(shiftAgentColorHue(Color(0xD91A1109), glassCfg.hueShift), RoundedCornerShape(10.dp))
                                                                        .border(1.2.dp, shiftAgentColorHue(Color(0xFFFBBF24), glassCfg.hueShift), RoundedCornerShape(10.dp))
                                                                        .padding(horizontal = 10.dp, vertical = 4.dp)
                                                                ) {
                                                                    Text(
                                                                        text = "CASE #1412 · CONAN",
                                                                        fontSize = 10.5.sp,
                                                                        fontWeight = FontWeight.ExtraBold,
                                                                        letterSpacing = 0.7.sp,
                                                                        color = shiftAgentColorHue(Color(0xFFFDE68A), glassCfg.hueShift)
                                                                    )
                                                                }
                                                                Spacer(Modifier.height(3.dp))
                                                                Text(
                                                                    text = "TRUTH PREVAILS",
                                                                    fontSize = 9.5.sp,
                                                                    fontWeight = FontWeight.Bold,
                                                                    color = shiftAgentColorHue(Color(0xFFEF4444), glassCfg.hueShift)
                                                                )
                                                            }
                                                        }

                                                        isSaitamaComic -> {
                                                            Row(
                                                                modifier = Modifier
                                                                    .align(Alignment.BottomEnd)
                                                                    .padding(end = 4.dp, bottom = 2.dp),
                                                                verticalAlignment = Alignment.Bottom,
                                                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                                                            ) {
                                                                Box(
                                                                    modifier = Modifier
                                                                        .background(shiftAgentColorHue(Color(0xFFFACC15), glassCfg.hueShift), RoundedCornerShape(10.dp))
                                                                        .border(1.5.dp, Color(0xFF09090B), RoundedCornerShape(10.dp))
                                                                        .padding(horizontal = 9.dp, vertical = 4.dp)
                                                                ) {
                                                                    Text(
                                                                        text = "ONE PUNCH!",
                                                                        fontSize = 10.5.sp,
                                                                        fontWeight = FontWeight.Black,
                                                                        fontStyle = FontStyle.Italic,
                                                                        color = Color(0xFF09090B)
                                                                    )
                                                                }
                                                                Image(
                                                                    painter = painterResource(id = R.drawable.nexus_theme_saitama_chibi),
                                                                    contentDescription = "Chibi Saitama",
                                                                    contentScale = ContentScale.Crop,
                                                                    alignment = Alignment.TopCenter,
                                                                    modifier = Modifier
                                                                        .size(54.dp)
                                                                        .clip(CircleShape)
                                                                        .border(2.dp, shiftAgentColorHue(Color(0xFFFACC15), glassCfg.hueShift), CircleShape)
                                                                )
                                                            }
                                                        }

                                                        isCrimsonLady -> {
                                                            Box(
                                                                modifier = Modifier
                                                                    .align(Alignment.BottomEnd)
                                                                    .padding(end = 4.dp, bottom = 4.dp)
                                                                    .background(shiftAgentColorHue(Color(0xCC240610), glassCfg.hueShift), RoundedCornerShape(10.dp))
                                                                    .border(1.dp, shiftAgentColorHue(Color(0x99F43F5E), glassCfg.hueShift), RoundedCornerShape(10.dp))
                                                                    .padding(horizontal = 10.dp, vertical = 4.dp)
                                                            ) {
                                                                Text(
                                                                    text = "CRIMSON SILK · GHOSTECK",
                                                                    fontSize = 10.sp,
                                                                    fontWeight = FontWeight.Bold,
                                                                    letterSpacing = 0.6.sp,
                                                                    color = shiftAgentColorHue(Color(0xFFFDA4AF), glassCfg.hueShift)
                                                                )
                                                            }
                                                        }
                                                    }
                                                }
                                            }

                                            // Bar Cepat Tema & Transparansi
                                            val quickBarRadius = if (isMangaPaper) 6.dp else if (isSaitamaComic) 10.dp else if (isConanComic) 12.dp else 16.dp
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .clip(RoundedCornerShape(quickBarRadius))
                                                    .background(AgentPalette.InnerSurface)
                                                    .border(if (isMangaPaper) 1.8.dp else 1.dp, AgentPalette.InnerBorder, RoundedCornerShape(quickBarRadius))
                                                    .clickable { activeTab = AgentNavTab.THEME }
                                                    .padding(horizontal = 12.dp, vertical = 9.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.SpaceBetween
                                            ) {
                                                Row(
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                                    modifier = Modifier.weight(1f)
                                                ) {
                                                    Icon(
                                                        Icons.Rounded.Tune,
                                                        contentDescription = null,
                                                        tint = AgentPalette.PrimaryAccent,
                                                        modifier = Modifier.size(16.dp)
                                                    )
                                                    Text(
                                                        text = "Tema: ${glassCfg.style.label} - ${(glassCfg.transparency * 100).roundToInt()}%",
                                                        fontSize = 11.5.sp,
                                                        fontWeight = FontWeight.SemiBold,
                                                        color = AgentPalette.TextPrimary,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                }
                                                Row(verticalAlignment = Alignment.CenterVertically) {
                                                    Text(
                                                        text = "Ubah Tema",
                                                        fontSize = 11.sp,
                                                        fontWeight = FontWeight.Bold,
                                                        color = AgentPalette.TextPrimary
                                                    )
                                                    Icon(
                                                        imageVector = Icons.Rounded.ChevronRight,
                                                        contentDescription = null,
                                                        tint = AgentPalette.TextPrimary,
                                                        modifier = Modifier.size(15.dp)
                                                    )
                                                }
                                            }

                                            // Kartu Permintaan / Sesi Live Screen Aktif (selalu transparan & bisa dihentikan pemilik)
                                            val pendingLive = liveSnap.pendingPrompt
                                            if (pendingLive != null) {
                                                AgentGlassCard(accent = AgentPalette.PrimaryAccent, cardPadding = cardPad) {
                                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                                        Icon(Icons.Rounded.CastConnected, contentDescription = null, tint = AgentPalette.PrimaryAccent)
                                                        Text("Permintaan Live Screen Masuk", fontWeight = FontWeight.Bold, color = AgentPalette.TextPrimary, fontSize = 14.sp)
                                                    }
                                                    Text(
                                                        text = "${pendingLive.requesterName} meminta izin melihat layar${if (pendingLive.requestedRemoteControl) " + kendali sentuh jarak jauh" else ""}.",
                                                        fontSize = 12.sp,
                                                        color = AgentPalette.TextBody
                                                    )
                                                    Row(
                                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                                        modifier = Modifier.fillMaxWidth()
                                                    ) {
                                                        Button(
                                                            onClick = {
                                                                startActivity(
                                                                    LiveScreenConsentActivity.createIntent(
                                                                        context = applicationContext,
                                                                        sessionId = pendingLive.sessionId,
                                                                        requesterName = pendingLive.requesterName,
                                                                        requestedControl = pendingLive.requestedRemoteControl,
                                                                        iceServersJson = pendingLive.iceServersJson
                                                                    )
                                                                )
                                                            },
                                                            modifier = Modifier.weight(1f).height(42.dp),
                                                            shape = RoundedCornerShape(12.dp),
                                                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                                                            colors = ButtonDefaults.buttonColors(containerColor = AgentPalette.PrimaryAccent, contentColor = AgentPalette.CanvasDeep)
                                                        ) {
                                                            Text("Tinjau Izin", fontWeight = FontWeight.Bold, fontSize = 12.sp, maxLines = 1)
                                                        }
                                                        OutlinedButton(
                                                            onClick = {
                                                                NexusForegroundService.sendLiveSignal(
                                                                    JSONObject()
                                                                        .put("type", "live:reject")
                                                                        .put("sessionId", pendingLive.sessionId)
                                                                        .put("reason", "Ditolak dari beranda agen")
                                                                )
                                                                AgentLiveState.clearPendingPrompt(pendingLive.sessionId)
                                                            },
                                                            modifier = Modifier.weight(1f).height(42.dp),
                                                            shape = RoundedCornerShape(12.dp),
                                                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)
                                                        ) {
                                                            Text("Tolak", color = AgentPalette.RoseLight, fontSize = 12.sp, maxLines = 1)
                                                        }
                                                    }
                                                }
                                            }

                                            if (liveSnap.activeSessionId != null && liveSnap.status != "IDLE") {
                                                AgentGlassCard(accent = AgentPalette.EmeraldStrong, cardPadding = cardPad) {
                                                    FlowRow(
                                                        modifier = Modifier.fillMaxWidth(),
                                                        horizontalArrangement = Arrangement.SpaceBetween,
                                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                                    ) {
                                                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                                            Icon(Icons.Rounded.CastConnected, contentDescription = null, tint = AgentPalette.EmeraldOk)
                                                            Column {
                                                                Text("Live Screen Sedang Berjalan", fontWeight = FontWeight.Bold, color = AgentPalette.TextPrimary, fontSize = 14.sp)
                                                                Text(
                                                                    text = "${liveSnap.connectionMode} · ${liveSnap.qualityTier} · ${liveSnap.fps} fps · ${liveSnap.rttMs} ms",
                                                                    fontSize = 11.sp,
                                                                    color = AgentPalette.TextMuted
                                                                )
                                                            }
                                                        }
                                                        StatusChipBadge(
                                                            text = if (liveSnap.controlApproved) "LAYAR + KENDALI" else "HANYA LIHAT",
                                                            bgColor = if (liveSnap.controlApproved) AgentPalette.VioletChipBg else AgentPalette.EmeraldBg,
                                                            textColor = if (liveSnap.controlApproved) AgentPalette.VioletChipText else AgentPalette.EmeraldOk
                                                        )
                                                    }
                                                    Row(
                                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                                        modifier = Modifier.fillMaxWidth()
                                                    ) {
                                                        if (liveSnap.controlApproved) {
                                                            OutlinedButton(
                                                                onClick = { NexusScreenShareService.revokeRemoteControl(applicationContext) },
                                                                modifier = Modifier.weight(1f).height(42.dp),
                                                                shape = RoundedCornerShape(12.dp),
                                                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)
                                                            ) {
                                                                Text("Cabut Kendali", fontSize = 11.5.sp, color = AgentPalette.AmberWarn, maxLines = 1)
                                                            }
                                                        }
                                                        Button(
                                                            onClick = { NexusScreenShareService.stopActiveShare(applicationContext, "Dihentikan dari beranda GHOSTECK") },
                                                            modifier = Modifier.weight(1f).height(42.dp),
                                                            shape = RoundedCornerShape(12.dp),
                                                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                                                            colors = ButtonDefaults.buttonColors(containerColor = AgentPalette.RoseAlert, contentColor = AgentPalette.CanvasDeep)
                                                        ) {
                                                            Icon(Icons.Rounded.Close, contentDescription = null, modifier = Modifier.size(16.dp))
                                                            Spacer(Modifier.width(4.dp))
                                                            Text("Hentikan Live", fontWeight = FontWeight.Bold, fontSize = 12.sp, maxLines = 1)
                                                        }
                                                    }
                                                }
                                            }

                                            // Ringkasan Status Agen & Latar Belakang
                                            AgentGlassCard(
                                                accent = if (fullyOptimized) AgentPalette.EmeraldStrong else AgentPalette.AmberStrong,
                                                cardPadding = cardPad
                                            ) {
                                                Row(
                                                    modifier = Modifier.fillMaxWidth(),
                                                    horizontalArrangement = Arrangement.SpaceBetween,
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    Column(modifier = Modifier.weight(1f)) {
                                                        Text(
                                                            text = if (fullyOptimized) {
                                                                "Agen Siap & Tetap Aktif di Latar"
                                                            } else if (lockerReady) {
                                                                "Force Close Aktif · Optimalkan Latar"
                                                            } else {
                                                                "Lengkapi Izin Agen ($coreReadyCount/2)"
                                                            },
                                                            fontSize = 15.sp,
                                                            fontWeight = FontWeight.Bold,
                                                            color = AgentPalette.TextPrimary
                                                        )
                                                        Text(
                                                            text = if (fullyOptimized) {
                                                                "Kunci otomatis menutup paksa aplikasi & layanan latar terlindungi."
                                                            } else {
                                                                "Buka tab Izin untuk mengaktifkan Aksesibilitas & Bebas Penghemat Baterai."
                                                            },
                                                            fontSize = 11.sp,
                                                            color = AgentPalette.TextBody
                                                        )
                                                    }
                                                    StatusChipBadge(
                                                        text = when (enforcementMode) {
                                                            "DEVICE_OWNER_SUSPEND" -> "Device Owner"
                                                            "ACCESSIBILITY_OVERLAY" -> "Force Close"
                                                            else -> "Perlu Izin"
                                                        },
                                                        bgColor = if (lockerReady) AgentPalette.EmeraldBg else AgentPalette.AmberBg,
                                                        textColor = if (lockerReady) AgentPalette.EmeraldOk else AgentPalette.AmberWarn
                                                    )
                                                }

                                                Box(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .height(8.dp)
                                                        .clip(RoundedCornerShape(999.dp))
                                                        .background(Color(0x22FFFFFF))
                                                ) {
                                                    Box(
                                                        modifier = Modifier
                                                            .fillMaxHeight()
                                                            .fillMaxWidth(readinessProgress)
                                                            .clip(RoundedCornerShape(999.dp))
                                                            .background(
                                                                Brush.horizontalGradient(
                                                                    when {
                                                                        isConanComic -> listOf(
                                                                            shiftAgentColorHue(Color(0xFFFDE68A), glassCfg.hueShift),
                                                                            shiftAgentColorHue(Color(0xFFFBBF24), glassCfg.hueShift),
                                                                            shiftAgentColorHue(Color(0xFFEF4444), glassCfg.hueShift)
                                                                        )
                                                                        isSaitamaComic -> listOf(
                                                                            shiftAgentColorHue(Color(0xFFFEF08A), glassCfg.hueShift),
                                                                            shiftAgentColorHue(Color(0xFFFACC15), glassCfg.hueShift),
                                                                            shiftAgentColorHue(Color(0xFFEF4444), glassCfg.hueShift)
                                                                        )
                                                                        isCrimsonLady -> listOf(
                                                                            shiftAgentColorHue(Color(0xFFFDA4AF), glassCfg.hueShift),
                                                                            shiftAgentColorHue(Color(0xFFF43F5E), glassCfg.hueShift),
                                                                            shiftAgentColorHue(Color(0xFFE11D48), glassCfg.hueShift)
                                                                        )
                                                                        isPureClear -> listOf(Color(0xFFFFFFFF), Color(0xFFD4D4D8))
                                                                        fullyOptimized -> listOf(
                                                                            shiftAgentColorHue(Color(0xFF22D3EE), glassCfg.hueShift),
                                                                            Color(0xFF10B981)
                                                                        )
                                                                        else -> listOf(
                                                                            shiftAgentColorHue(Color(0xFFF59E0B), glassCfg.hueShift),
                                                                            shiftAgentColorHue(Color(0xFF38BDF8), glassCfg.hueShift)
                                                                        )
                                                                    }
                                                                )
                                                            )
                                                    )
                                                }

                                                if (compactScreen) {
                                                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                                        QuickMiniStat(
                                                            label = "Force Close",
                                                            value = if (lockerReady) "Siap" else "Belum Aktif",
                                                            color = if (lockerReady) AgentPalette.EmeraldOk else AgentPalette.AmberWarn,
                                                            modifier = Modifier.fillMaxWidth()
                                                        )
                                                        QuickMiniStat(
                                                            label = "Layanan Latar",
                                                            value = if (batteryExempted) "Bebas Hemat Daya" else "Bisa Terhenti",
                                                            color = if (batteryExempted) AgentPalette.PrimaryAccent else AgentPalette.AmberWarn,
                                                            modifier = Modifier.fillMaxWidth()
                                                        )
                                                        QuickMiniStat(
                                                            label = "Aplikasi Terkunci",
                                                            value = "${lockedPackages.size} Aplikasi",
                                                            color = AgentPalette.VioletAccent,
                                                            modifier = Modifier.fillMaxWidth()
                                                        )
                                                    }
                                                } else {
                                                    Row(
                                                        modifier = Modifier.fillMaxWidth(),
                                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                                    ) {
                                                        QuickMiniStat(
                                                            label = "Force Close",
                                                            value = if (lockerReady) "Siap" else "Nonaktif",
                                                            color = if (lockerReady) AgentPalette.EmeraldOk else AgentPalette.AmberWarn,
                                                            modifier = Modifier.weight(1f)
                                                        )
                                                        QuickMiniStat(
                                                            label = "Latar Belakang",
                                                            value = if (batteryExempted) "Terlindungi" else "Terbatas",
                                                            color = if (batteryExempted) AgentPalette.PrimaryAccent else AgentPalette.AmberWarn,
                                                            modifier = Modifier.weight(1f)
                                                        )
                                                        QuickMiniStat(
                                                            label = "Terkunci",
                                                            value = "${lockedPackages.size} App",
                                                            color = AgentPalette.VioletAccent,
                                                            modifier = Modifier.weight(1f)
                                                        )
                                                    }
                                                }

                                                if (!fullyOptimized && !permissionsSetupDone) {
                                                    Button(
                                                        onClick = { launchNextMissingPermission() },
                                                        modifier = Modifier.fillMaxWidth().height(42.dp),
                                                        shape = RoundedCornerShape(12.dp),
                                                        colors = ButtonDefaults.buttonColors(
                                                            containerColor = AgentPalette.PrimaryAccent,
                                                            contentColor = AgentPalette.CanvasDeep
                                                        )
                                                    ) {
                                                        Icon(Icons.Rounded.VerifiedUser, contentDescription = null, modifier = Modifier.size(16.dp))
                                                        Spacer(Modifier.width(6.dp))
                                                        Text(
                                                            text = when {
                                                                !locationGranted -> "Setup Cepat (1/3: Lokasi & Kamera)"
                                                                !lockerReady -> "Setup Cepat (2/3: Aksesibilitas)"
                                                                else -> "Setup Cepat (3/3: Baterai Latar)"
                                                            },
                                                            fontSize = 12.sp,
                                                            fontWeight = FontWeight.Bold,
                                                            maxLines = 1
                                                        )
                                                    }
                                                } else if (fullyOptimized) {
                                                    Row(
                                                        verticalAlignment = Alignment.CenterVertically,
                                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                                    ) {
                                                        Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = AgentPalette.EmeraldOk, modifier = Modifier.size(15.dp))
                                                        Text(
                                                            text = "Semua izin inti sudah aktif permanen (cukup sekali pasang).",
                                                            fontSize = 11.sp,
                                                            color = AgentPalette.EmeraldOk
                                                        )
                                                    }
                                                }
                                            }

                                            // Kartu Hubungkan ke Pengendali atau Status Koneksi Perangkat
                                            if (!isPaired) {
                                                AgentGlassCard(accent = AgentPalette.PrimaryAccent, cardPadding = cardPad) {
                                                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                                        Text("Hubungkan Perangkat", fontWeight = FontWeight.Bold, color = AgentPalette.TextPrimary, fontSize = 15.sp)
                                                        Text("Pilih pindai QR, kode undangan otomatis, atau input PIN 6 digit", fontSize = 11.sp, color = AgentPalette.TextMuted)
                                                    }

                                                    Row(
                                                        modifier = Modifier.fillMaxWidth(),
                                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                                    ) {
                                                        OutlinedButton(
                                                            onClick = {
                                                                val opts = ScanOptions().apply {
                                                                    setPrompt("Pindai Kode QR dari GHOSTECK REMOTE")
                                                                    setBeepEnabled(false)
                                                                }
                                                                qrLauncher.launch(opts)
                                                            },
                                                            modifier = Modifier.weight(1f).height(40.dp),
                                                            shape = RoundedCornerShape(12.dp),
                                                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)
                                                        ) {
                                                            Icon(Icons.Rounded.QrCodeScanner, contentDescription = null, tint = AgentPalette.PrimaryAccent, modifier = Modifier.size(16.dp))
                                                            Spacer(Modifier.width(5.dp))
                                                            Text("Pindai QR", color = AgentPalette.PrimaryAccent, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                                                        }
                                                        OutlinedButton(
                                                            onClick = { checkPendingInvite(forceFromManual = true) },
                                                            enabled = !claimingInvite,
                                                            modifier = Modifier.weight(1f).height(40.dp),
                                                            shape = RoundedCornerShape(12.dp),
                                                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)
                                                        ) {
                                                            Icon(Icons.Rounded.Link, contentDescription = null, tint = AgentPalette.PrimaryAccent, modifier = Modifier.size(16.dp))
                                                            Spacer(Modifier.width(5.dp))
                                                            Text(
                                                                text = if (claimingInvite) "Memuat..." else "Kode Undangan",
                                                                color = AgentPalette.PrimaryAccent,
                                                                fontSize = 11.5.sp,
                                                                fontWeight = FontWeight.SemiBold,
                                                                maxLines = 1
                                                            )
                                                        }
                                                    }

                                                    val agentUrlNeedsSetup = serverUrlDraft.isBlank() ||
                                                        serverUrlDraft.contains("your-ghosteck-server.example.com", ignoreCase = true) ||
                                                        serverUrlDraft.contains("your-nexus-server.example.com", ignoreCase = true)
                                                    if (agentUrlNeedsSetup) {
                                                        OutlinedTextField(
                                                            value = serverUrlDraft,
                                                            onValueChange = { serverUrlDraft = it },
                                                            label = { Text("URL Layanan (otomatis terisi saat scan QR)") },
                                                            leadingIcon = { Icon(Icons.Rounded.Dns, contentDescription = null, tint = AgentPalette.PrimaryAccent) },
                                                            singleLine = true,
                                                            modifier = Modifier.fillMaxWidth(),
                                                            shape = RoundedCornerShape(14.dp),
                                                            colors = OutlinedTextFieldDefaults.colors(
                                                                focusedBorderColor = AgentPalette.SecondaryAccent,
                                                                unfocusedBorderColor = Color(0x33FFFFFF)
                                                            )
                                                        )
                                                    }
                                                    OutlinedTextField(
                                                        value = pairingPin,
                                                        onValueChange = { pairingPin = it.filter(Char::isDigit).take(6) },
                                                        label = { Text("PIN Pemasangan 6 Digit") },
                                                        singleLine = true,
                                                        modifier = Modifier.fillMaxWidth(),
                                                        shape = RoundedCornerShape(14.dp),
                                                        colors = OutlinedTextFieldDefaults.colors(
                                                            focusedBorderColor = AgentPalette.SecondaryAccent,
                                                            unfocusedBorderColor = Color(0x33FFFFFF)
                                                        )
                                                    )
                                                    OutlinedTextField(
                                                        value = deviceName,
                                                        onValueChange = { deviceName = it },
                                                        label = { Text("Nama Perangkat") },
                                                        singleLine = true,
                                                        modifier = Modifier.fillMaxWidth(),
                                                        shape = RoundedCornerShape(14.dp),
                                                        colors = OutlinedTextFieldDefaults.colors(
                                                            focusedBorderColor = AgentPalette.SecondaryAccent,
                                                            unfocusedBorderColor = Color(0x33FFFFFF)
                                                        )
                                                    )
                                                    OutlinedTextField(
                                                        value = emergencyPin,
                                                        onValueChange = { emergencyPin = it.filter(Char::isDigit).take(8) },
                                                        label = { Text("PIN Darurat Pemilik (6–8 digit)") },
                                                        visualTransformation = PasswordVisualTransformation(),
                                                        singleLine = true,
                                                        modifier = Modifier.fillMaxWidth(),
                                                        shape = RoundedCornerShape(14.dp),
                                                        colors = OutlinedTextFieldDefaults.colors(
                                                            focusedBorderColor = AgentPalette.SecondaryAccent,
                                                            unfocusedBorderColor = Color(0x33FFFFFF)
                                                        )
                                                    )
                                                    Button(
                                                        onClick = {
                                                            if (pairingPin.length != 6 || emergencyPin.length < 6) {
                                                                status = "Masukkan PIN Pemasangan 6 digit dan PIN Darurat 6–8 digit"
                                                                return@Button
                                                            }
                                                            val activeBaseUrl = normalizeServerUrl(serverUrlDraft)
                                                            if (activeBaseUrl.isBlank() ||
                                                                activeBaseUrl.contains("your-ghosteck-server.example.com", ignoreCase = true) ||
                                                                activeBaseUrl.contains("your-nexus-server.example.com", ignoreCase = true)
                                                            ) {
                                                                status = "Pindai QR pemasangan terlebih dahulu agar alamat layanan terisi otomatis."
                                                                return@Button
                                                            }
                                                            store.serverBaseUrl = activeBaseUrl
                                                            serverUrlDraft = activeBaseUrl
                                                            store.setOfflineEmergencyPin(emergencyPin)
                                                            scope.launch {
                                                                status = "Mengirim permintaan pemasangan..."
                                                                val result = runCatching {
                                                                    withContext(Dispatchers.IO) {
                                                                        val payload = JSONObject()
                                                                            .put("pin", pairingPin)
                                                                            .put("deviceName", deviceName)
                                                                            .put("manufacturer", Build.MANUFACTURER)
                                                                            .put("model", Build.MODEL)
                                                                            .put("androidVersion", Build.VERSION.RELEASE)
                                                                            .put("sdkVersion", Build.VERSION.SDK_INT)
                                                                            .put("agentVersion", BuildConfig.VERSION_NAME)
                                                                            .put("emergencyPin", emergencyPin)
                                                                            .put("isDeviceOwner", hardware.isDeviceOwner())
                                                                            .put("hasAccessibilityPermission", accessibilityReady)
                                                                            .put("hasOverlayPermission", overlayActive)
                                                                            .put("hasLocationPermission", hardware.hasLocationPermission())
                                                                            .put("hasBackgroundLocationPermission", hardware.hasBackgroundLocationPermission())
                                                                            .put("gpsEnabled", hardware.isGpsEnabled())
                                                                            .put("apps", hardware.getInstalledAppsJson())
                                                                            .toString()
                                                                            .toRequestBody("application/json; charset=utf-8".toMediaType())

                                                                        val req = Request.Builder()
                                                                            .url("$activeBaseUrl/api/pairing/agent-request")
                                                                            .post(payload)
                                                                            .build()
                                                                        httpClient.newCall(req).execute().use { res ->
                                                                            val raw = res.body?.string().orEmpty().trim()
                                                                            if (raw.startsWith("<")) {
                                                                                throw IllegalStateException("Layanan belum merespons format API yang sesuai. Pindai ulang QR pemasangan.")
                                                                            }
                                                                            JSONObject(raw)
                                                                        }
                                                                    }
                                                                }.getOrElse {
                                                                    status = "Gagal menghubungi server: ${it.message}"
                                                                    return@launch
                                                                }

                                                                val pId = result.optString("pairingId")
                                                                val waitToken = result.optString("waitToken")
                                                                if (pId.isBlank()) {
                                                                    val rawErr = result.optString("error")
                                                                    status = when (rawErr) {
                                                                        "Invalid or expired pairing PIN" -> "PIN pemasangan tidak valid atau sudah kedaluwarsa"
                                                                        "Owner Emergency PIN must be 6 to 8 digits" -> "PIN Darurat Pemilik harus 6 sampai 8 digit angka"
                                                                        else -> rawErr.ifBlank { "Permintaan pemasangan gagal" }
                                                                    }
                                                                    return@launch
                                                                }
                                                                status = "Menunggu persetujuan di GHOSTECK REMOTE..."
                                                                repeat(60) {
                                                                    delay(2000)
                                                                    val poll = runCatching {
                                                                        withContext(Dispatchers.IO) {
                                                                            val req = Request.Builder()
                                                                                .url("$activeBaseUrl/api/pairing/status/$pId")
                                                                                .header("x-wait-token", waitToken)
                                                                                .get()
                                                                                .build()
                                                                            httpClient.newCall(req).execute().use { r ->
                                                                                val rawPoll = r.body?.string().orEmpty().trim()
                                                                                if (rawPoll.startsWith("{")) JSONObject(rawPoll) else null
                                                                            }
                                                                        }
                                                                    }.getOrNull() ?: return@repeat

                                                                    if (poll.optString("status") == "approved") {
                                                                        store.deviceId = poll.getString("deviceId")
                                                                        store.agentToken = poll.getString("agentToken")
                                                                        isPaired = true
                                                                        store.addActivityLog(
                                                                            "Perangkat Terpasang",
                                                                            "Berhasil terhubung ke Pengendali sebagai $deviceName",
                                                                            false
                                                                        )
                                                                        ContextCompat.startForegroundService(
                                                                            this@AgentMainActivity,
                                                                            Intent(this@AgentMainActivity, NexusForegroundService::class.java)
                                                                        )
                                                                        NexusKeepAliveReceiver.scheduleNextCheck(applicationContext)
                                                                        NexusReconnectJobService.schedulePeriodicAndNetworkRecovery(applicationContext)
                                                                        status = "Terpasang & Berjalan di Latar Belakang"
                                                                        return@launch
                                                                    } else if (poll.optString("status") == "rejected") {
                                                                        status = "Permintaan pemasangan ditolak oleh Pengendali"
                                                                        return@launch
                                                                    }
                                                                }
                                                                status = "Waktu tunggu pemasangan habis"
                                                            }
                                                        },
                                                        modifier = Modifier.fillMaxWidth().height(44.dp),
                                                        shape = RoundedCornerShape(14.dp),
                                                        colors = ButtonDefaults.buttonColors(
                                                            containerColor = AgentPalette.PrimaryAccent,
                                                            contentColor = AgentPalette.CanvasDeep
                                                        )
                                                    ) {
                                                        Text("Hubungkan & Pasangkan Perangkat", fontWeight = FontWeight.Bold, maxLines = 1)
                                                    }
                                                }
                                            } else {
                                                AgentGlassCard(
                                                    accent = if (socketConnected) AgentPalette.SecondaryAccent else AgentPalette.AmberStrong,
                                                    cardPadding = cardPad
                                                ) {
                                                    Row(
                                                        verticalAlignment = Alignment.CenterVertically,
                                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                                    ) {
                                                        Icon(
                                                            Icons.Rounded.Smartphone,
                                                            contentDescription = null,
                                                            tint = if (socketConnected) AgentPalette.SecondaryAccent else AgentPalette.AmberWarn
                                                        )
                                                        Text(
                                                            text = if (socketConnected) "Perangkat Terhubung ke Pengendali" else "Koneksi ke Pengendali Terputus",
                                                            fontWeight = FontWeight.Bold,
                                                            color = AgentPalette.TextPrimary,
                                                            fontSize = 14.sp
                                                        )
                                                    }
                                                    Text(
                                                        text = "Model: ${Build.MANUFACTURER} ${Build.MODEL} · Android ${Build.VERSION.RELEASE} (SDK ${Build.VERSION.SDK_INT})",
                                                        fontSize = 12.sp,
                                                        color = AgentPalette.TextBody
                                                    )
                                                    Text(
                                                        text = if (socketConnected) {
                                                            "Mekanisme kunci aktif: Aplikasi terkunci akan langsung keluar otomatis (Force Close) setiap kali dibuka di perangkat ini."
                                                        } else {
                                                            "Perangkat sudah terpasang. Ketuk tombol di bawah untuk menyambungkan kembali ke server tanpa memasukkan PIN atau QR ulang."
                                                        },
                                                        fontSize = 11.sp,
                                                        color = if (socketConnected) AgentPalette.TextMuted else AgentPalette.AmberSoftText
                                                    )
                                                    Button(
                                                        onClick = {
                                                            NexusForegroundService.reconnectNow(applicationContext)
                                                            NexusKeepAliveReceiver.scheduleNextCheck(applicationContext)
                                                            NexusReconnectJobService.schedulePeriodicAndNetworkRecovery(applicationContext)
                                                            NexusForegroundService.notifyEnforcementStateChanged()
                                                            store.addActivityLog(
                                                                if (socketConnected) "Sinkronisasi Latar" else "Sambung Ulang Manual",
                                                                if (socketConnected) {
                                                                    "Koneksi latar belakang & aturan Force Close disegarkan"
                                                                } else {
                                                                    "Menyambungkan kembali koneksi latar belakang ke Pengendali"
                                                                },
                                                                false
                                                            )
                                                            activityLogs = store.getActivityLogs()
                                                            status = if (socketConnected) {
                                                                "Terhubung & Layanan Latar Disegarkan"
                                                            } else {
                                                                "Menyambungkan kembali ke server..."
                                                            }
                                                        },
                                                        modifier = Modifier.fillMaxWidth(),
                                                        shape = RoundedCornerShape(14.dp),
                                                        colors = ButtonDefaults.buttonColors(
                                                            containerColor = if (socketConnected) AgentPalette.SecondaryAccent else AgentPalette.AmberWarn,
                                                            contentColor = AgentPalette.CanvasDeep
                                                        )
                                                    ) {
                                                        Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                                                        Spacer(Modifier.width(8.dp))
                                                        Text(
                                                            text = if (socketConnected) "Segarkan Koneksi Latar Belakang" else "Hubungkan Kembali",
                                                            fontWeight = FontWeight.Bold
                                                        )
                                                    }
                                                }
                                            }
                                        }

                                        AgentNavTab.PERMISSIONS -> {
                                            AnimatedVisibility(
                                                visible = !isDeviceOwner && !accessibilityReady,
                                                enter = fadeIn(tween(240)) + expandVertically(tween(240)),
                                                exit = fadeOut(tween(180)) + shrinkVertically(tween(180))
                                            ) {
                                                AgentGlassCard(accent = AgentPalette.RoseAlert, cardPadding = cardPad) {
                                                    Row(
                                                        verticalAlignment = Alignment.CenterVertically,
                                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                                    ) {
                                                        Icon(Icons.Rounded.Warning, contentDescription = null, tint = AgentPalette.RoseAlert)
                                                        Text(
                                                            "Penjaga Force Close Belum Aktif",
                                                            fontWeight = FontWeight.Bold,
                                                            color = AgentPalette.RoseLight,
                                                            fontSize = 14.sp
                                                        )
                                                    }
                                                    Text(
                                                        text = if (accessibilityInSettings) {
                                                            "Sakelar Aksesibilitas terlihat aktif di Setelan, namun layanan sistem belum merespons. Matikan lalu aktifkan ulang 'GHOSTECK Penjaga Kunci Aplikasi'."
                                                        } else {
                                                            "Aktifkan Layanan Aksesibilitas agar setiap aplikasi terkunci yang dibuka langsung ditutup otomatis."
                                                        },
                                                        fontSize = 12.sp,
                                                        color = AgentPalette.TextBody
                                                    )
                                                }
                                            }

                                            AgentGlassCard(cardPadding = cardPad) {
                                                Text("Izin Agen Sekali Saja & Latar Belakang", fontWeight = FontWeight.Bold, color = AgentPalette.TextPrimary, fontSize = 15.sp)
                                                Text(
                                                    "Aktifkan izin inti di bawah cukup 1 kali saja. Setelah aktif, GHOSTECK berjalan terus di latar belakang tanpa meminta izin berulang.",
                                                    fontSize = 11.sp,
                                                    color = AgentPalette.TextMuted
                                                )

                                                if (!fullyOptimized) {
                                                    Button(
                                                        onClick = { launchNextMissingPermission() },
                                                        modifier = Modifier.fillMaxWidth(),
                                                        shape = RoundedCornerShape(12.dp),
                                                        colors = ButtonDefaults.buttonColors(
                                                            containerColor = AgentPalette.PrimaryAccent,
                                                            contentColor = AgentPalette.CanvasDeep
                                                        )
                                                    ) {
                                                        Icon(Icons.Rounded.VerifiedUser, contentDescription = null, modifier = Modifier.size(16.dp))
                                                        Spacer(Modifier.width(6.dp))
                                                        Text(
                                                            text = if (!lockerReady) "Langkah 1/2: Aktifkan Aksesibilitas"
                                                            else "Langkah 2/2: Bebaskan Penghemat Baterai",
                                                            fontWeight = FontWeight.Bold,
                                                            fontSize = 12.sp
                                                        )
                                                    }
                                                } else {
                                                    Row(
                                                        modifier = Modifier
                                                            .fillMaxWidth()
                                                            .background(AgentPalette.EmeraldBg, RoundedCornerShape(12.dp))
                                                            .border(1.dp, AgentPalette.EmeraldBorder, RoundedCornerShape(12.dp))
                                                            .padding(10.dp),
                                                        verticalAlignment = Alignment.CenterVertically,
                                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                                    ) {
                                                        Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = AgentPalette.EmeraldOk, modifier = Modifier.size(18.dp))
                                                        Text(
                                                            "Semua izin inti aktif permanen. Tidak perlu pengaturan ulang.",
                                                            fontSize = 12.sp,
                                                            fontWeight = FontWeight.SemiBold,
                                                            color = AgentPalette.EmeraldSoftText
                                                        )
                                                    }
                                                }

                                                PermissionGuideCard(
                                                    icon = Icons.Rounded.AccessibilityNew,
                                                    title = "1. Layanan Aksesibilitas (Auto Force Close)",
                                                    priorityLabel = "WAJIB",
                                                    priorityColor = AgentPalette.RoseAlert,
                                                    granted = accessibilityReady,
                                                    description = "Mendeteksi saat aplikasi terkunci dibuka lalu langsung mengembalikannya ke layar utama dan menutup prosesnya otomatis.",
                                                    howToEnable = "Ketuk tombol -> Aplikasi Terpasang / Unduhan -> GHOSTECK Penjaga Kunci Aplikasi -> Aktifkan.",
                                                    actionLabel = if (accessibilityReady) "Cek Setelan Aksesibilitas" else "Aktifkan Aksesibilitas",
                                                    onAction = { accessibilitySettingsLauncher.launch(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }
                                                )

                                                PermissionGuideCard(
                                                    icon = Icons.Rounded.BatterySaver,
                                                    title = "2. Berjalan Terus di Latar Belakang",
                                                    priorityLabel = "WAJIB LATAR",
                                                    priorityColor = AgentPalette.PrimaryAccent,
                                                    granted = batteryExempted,
                                                    description = "Membebaskan GHOSTECK dari penghemat baterai/Doze Android agar selalu terhubung ke GHOSTECK REMOTE meski aplikasi ditutup.",
                                                    howToEnable = "Ketuk tombol -> Pilih 'Izinkan' agar sistem tidak menghentikan layanan latar belakang.",
                                                    actionLabel = if (batteryExempted) "Bebas Penghemat Baterai Aktif" else "Izinkan Berjalan di Latar Belakang",
                                                    onAction = { requestBatteryOptimizationExemption() }
                                                )

                                                PermissionGuideCard(
                                                    icon = Icons.Rounded.LocationOn,
                                                    title = "3. Lokasi GPS & Geofencing",
                                                    priorityLabel = "GPS & ZONA",
                                                    priorityColor = AgentPalette.EmeraldOk,
                                                    granted = locationGranted && bgLocationGranted,
                                                    description = "Melacak lokasi perangkat secara real-time dan mendeteksi masuk/keluar zona Geofence otomatis di latar belakang.",
                                                    howToEnable = if (!locationGranted) {
                                                        "Ketuk tombol lalu pilih 'Saat aplikasi digunakan' atau 'Izinkan sepanjang waktu'."
                                                    } else if (!bgLocationGranted && Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                                                        "Izin lokasi sudah aktif. Pilih 'Izinkan sepanjang waktu' agar pelacakan Geofence berjalan di latar belakang."
                                                    } else if (!gpsEnabled) {
                                                        "Izin aktif, namun GPS perangkat masih mati. Nyalakan Layanan Lokasi HP."
                                                    } else {
                                                        "Lokasi akurat & latar belakang sudah aktif."
                                                    },
                                                    actionLabel = when {
                                                        !locationGranted -> "Izinkan Lokasi GPS"
                                                        !bgLocationGranted && Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q -> "Izinkan Lokasi Latar Belakang"
                                                        !gpsEnabled -> "Aktifkan GPS Perangkat"
                                                        else -> "Izin Lokasi & Latar Aktif"
                                                    },
                                                    onAction = {
                                                        when {
                                                            !locationGranted -> runtimePermsLauncher.launch(
                                                                arrayOf(
                                                                    Manifest.permission.ACCESS_FINE_LOCATION,
                                                                    Manifest.permission.ACCESS_COARSE_LOCATION
                                                                )
                                                            )
                                                            !bgLocationGranted && Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q ->
                                                                bgLocationLauncher.launch(Manifest.permission.ACCESS_BACKGROUND_LOCATION)
                                                            else -> startActivity(Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS))
                                                        }
                                                    }
                                                )

                                                PermissionGuideCard(
                                                    icon = Icons.Rounded.CastConnected,
                                                    title = "4. Izin Live Screen (1x Pre-Grant)",
                                                    priorityLabel = "LIVE 1X",
                                                    priorityColor = AgentPalette.SecondaryAccent,
                                                    granted = liveGrantReady,
                                                    description = "Menyimpan otorisasi tangkapan layar sekali di awal agar Pengendali bisa melihat layar langsung tanpa pop-up berulang.",
                                                    howToEnable = "Ketuk tombol lalu pilih 'Mulai sekarang' pada dialog tangkapan layar Android.",
                                                    actionLabel = if (liveGrantReady) "Izin Live Screen 1x Aktif" else "Simpan Izin Live Screen (1x)",
                                                    onAction = {
                                                        val projMgr = getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
                                                        liveProjectionPregrantLauncher.launch(projMgr.createScreenCaptureIntent())
                                                    }
                                                )

                                                PermissionGuideCard(
                                                    icon = Icons.Rounded.AdminPanelSettings,
                                                    title = "5. Admin Perangkat (Kunci Layar)",
                                                    priorityLabel = "OPSIONAL",
                                                    priorityColor = AgentPalette.VioletAccent,
                                                    granted = adminActive,
                                                    description = "Hanya diperlukan bila Pengendali mengirim perintah Kunci Layar jarak jauh.",
                                                    howToEnable = "Ketuk tombol lalu pilih 'Aktifkan aplikasi admin perangkat ini'.",
                                                    actionLabel = if (adminActive) "Admin Perangkat Aktif" else "Aktifkan Admin Perangkat",
                                                    onAction = {
                                                        val intent = Intent(DevicePolicyManager.ACTION_ADD_DEVICE_ADMIN).apply {
                                                            putExtra(
                                                                DevicePolicyManager.EXTRA_DEVICE_ADMIN,
                                                                ComponentName(this@AgentMainActivity, NexusDeviceAdminReceiver::class.java)
                                                            )
                                                            putExtra(
                                                                DevicePolicyManager.EXTRA_ADD_EXPLANATION,
                                                                "Digunakan untuk fitur Kunci Layar jarak jauh dari GHOSTECK REMOTE."
                                                            )
                                                        }
                                                        deviceAdminLauncher.launch(intent)
                                                    }
                                                )

                                                PermissionGuideCard(
                                                    icon = Icons.Rounded.Layers,
                                                    title = "6. Tampil di Atas Aplikasi Lain",
                                                    priorityLabel = "OPSIONAL",
                                                    priorityColor = AgentPalette.TextMuted,
                                                    granted = overlayActive,
                                                    description = "Opsional pada mode Force Close otomatis. Tidak wajib kecuali dibutuhkan di tipe perangkat tertentu.",
                                                    howToEnable = "Ketuk tombol -> Cari GHOSTECK -> Aktifkan jika diperlukan.",
                                                    actionLabel = if (overlayActive) "Izin Overlay Aktif" else "Atur Izin Overlay",
                                                    onAction = {
                                                        overlaySettingsLauncher.launch(
                                                            Intent(
                                                                Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                                                                Uri.parse("package:$packageName")
                                                            )
                                                        )
                                                    }
                                                )

                                                PermissionGuideCard(
                                                    icon = Icons.Rounded.Analytics,
                                                    title = "7. Akses Penggunaan Aplikasi",
                                                    priorityLabel = "LAPORAN",
                                                    priorityColor = AgentPalette.EmeraldOk,
                                                    granted = usageStatsGranted,
                                                    description = "Diperlukan agar Pengendali dapat membaca durasi waktu layar & aplikasi teratas harian/mingguan.",
                                                    howToEnable = "Ketuk tombol -> Pilih GHOSTECK -> Aktifkan 'Izinkan akses penggunaan'.",
                                                    actionLabel = if (usageStatsGranted) "Akses Penggunaan Aktif" else "Aktifkan Akses Penggunaan",
                                                    onAction = {
                                                        runCatching {
                                                            startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS))
                                                        }
                                                    }
                                                )

                                                PermissionGuideCard(
                                                    icon = Icons.Rounded.SystemUpdate,
                                                    title = "8. Pembaruan Otomatis Agen",
                                                    priorityLabel = "AUTO-UPDATE",
                                                    priorityColor = AgentPalette.EmeraldOk,
                                                    granted = installPermGranted,
                                                    description = "Mengizinkan Agen mengunduh & memasang pembaruan terbaru otomatis lewat Wi-Fi maupun data seluler tanpa konfirmasi berulang.",
                                                    howToEnable = "Ketuk tombol -> Aktifkan 'Izinkan dari sumber ini' untuk GHOSTECK.",
                                                    actionLabel = if (installPermGranted) "Auto-Update Diizinkan" else "Izinkan Pembaruan Otomatis",
                                                    onAction = {
                                                        updater.openInstallPermissionSettings()
                                                    }
                                                )

                                                Column(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .background(AgentPalette.InnerSurface, RoundedCornerShape(14.dp))
                                                        .border(1.dp, AgentPalette.InnerBorder, RoundedCornerShape(14.dp))
                                                        .clickable { showModeDetails = !showModeDetails }
                                                        .padding(12.dp),
                                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                                ) {
                                                    Row(
                                                        modifier = Modifier.fillMaxWidth(),
                                                        horizontalArrangement = Arrangement.SpaceBetween,
                                                        verticalAlignment = Alignment.CenterVertically
                                                    ) {
                                                        Text(
                                                            text = if (isDeviceOwner) {
                                                                "Mode Sistem: Pemilik Perangkat Aktif"
                                                            } else {
                                                                "Info Mode Penguncian & Keamanan"
                                                            },
                                                            fontSize = 12.sp,
                                                            fontWeight = FontWeight.SemiBold,
                                                            color = AgentPalette.PrimaryAccent
                                                        )
                                                        Icon(
                                                            imageVector = if (showModeDetails) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                                                            contentDescription = null,
                                                            tint = AgentPalette.PrimaryAccent,
                                                            modifier = Modifier.size(18.dp)
                                                        )
                                                    }
                                                    AnimatedVisibility(
                                                        visible = showModeDetails,
                                                        enter = fadeIn(tween(200)) + expandVertically(tween(220)),
                                                        exit = fadeOut(tween(150)) + shrinkVertically(tween(180))
                                                    ) {
                                                        Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                                                            Text(
                                                                "• Mode Normal (Auto Force Close): Saat aplikasi target dibuka, Aksesibilitas langsung menutupnya otomatis kembali ke layar utama & menghentikan proses latarnya.",
                                                                fontSize = 11.sp,
                                                                color = AgentPalette.TextBody
                                                            )
                                                            Text(
                                                                "• Mode Pemilik Perangkat (Device Owner): Membekukan aplikasi penuh di tingkat sistem Android.",
                                                                fontSize = 11.sp,
                                                                color = AgentPalette.TextBody
                                                            )
                                                        }
                                                    }
                                                }
                                            }
                                        }

                                        AgentNavTab.SECURITY -> {
                                            // 1. Daftar Aplikasi Terkunci + Buka Darurat Offline
                                            AgentGlassCard(accent = AgentPalette.SecondaryAccent, cardPadding = cardPad) {
                                                Row(
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                                ) {
                                                    Icon(Icons.Rounded.Lock, contentDescription = null, tint = AgentPalette.SecondaryAccent)
                                                    Text(
                                                        text = "Aplikasi Terkunci Saat Ini (${lockedPackages.size})",
                                                        fontWeight = FontWeight.Bold,
                                                        color = AgentPalette.TextPrimary,
                                                        fontSize = 15.sp
                                                    )
                                                }
                                                if (lockedPackages.isEmpty()) {
                                                    Text(
                                                        "Belum ada aplikasi yang dikunci dari GHOSTECK REMOTE.",
                                                        fontSize = 12.sp,
                                                        color = AgentPalette.TextMuted
                                                    )
                                                } else {
                                                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                                        lockedPackages.forEach { pkg ->
                                                            Row(
                                                                modifier = Modifier
                                                                    .fillMaxWidth()
                                                                    .background(AgentPalette.InnerSurface, RoundedCornerShape(12.dp))
                                                                    .border(1.dp, AgentPalette.InnerBorder, RoundedCornerShape(12.dp))
                                                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                                verticalAlignment = Alignment.CenterVertically
                                                            ) {
                                                                Column(modifier = Modifier.weight(1f)) {
                                                                    Text(hardware.getAppLabel(pkg), fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = AgentPalette.TextPrimary)
                                                                    Text(pkg, fontSize = 10.sp, color = AgentPalette.TextMuted)
                                                                }
                                                                StatusChipBadge(
                                                                    text = "FORCE CLOSE",
                                                                    bgColor = AgentPalette.RoseBg,
                                                                    textColor = AgentPalette.RoseLight
                                                                )
                                                            }
                                                        }
                                                    }
                                                }
                                            }

                                            // 2. Buka Kunci Darurat (Luring)
                                            AgentGlassCard(accent = AgentPalette.PrimaryAccent, cardPadding = cardPad) {
                                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                                    Icon(Icons.Rounded.Key, contentDescription = null, tint = AgentPalette.PrimaryAccent)
                                                    Text("Buka Kunci Darurat (Luring)", fontWeight = FontWeight.Bold, color = AgentPalette.TextPrimary, fontSize = 15.sp)
                                                }
                                                Text(
                                                    "Masukkan PIN Darurat 6–8 digit yang dibuat saat pemasangan perangkat jika perlu membuka aplikasi terkunci saat perangkat luring (dibatasi 5 percobaan salah).",
                                                    fontSize = 11.sp,
                                                    color = AgentPalette.TextBody
                                                )
                                                OutlinedTextField(
                                                    value = emergencyUnlockPinInput,
                                                    onValueChange = { emergencyUnlockPinInput = it.filter(Char::isDigit).take(8) },
                                                    label = { Text("PIN Darurat Pemilik") },
                                                    visualTransformation = PasswordVisualTransformation(),
                                                    singleLine = true,
                                                    modifier = Modifier.fillMaxWidth(),
                                                    shape = RoundedCornerShape(14.dp),
                                                    colors = OutlinedTextFieldDefaults.colors(
                                                        focusedBorderColor = AgentPalette.SecondaryAccent,
                                                        unfocusedBorderColor = Color(0x33FFFFFF)
                                                    )
                                                )
                                                if (!emergencyUnlockStatus.isNullOrBlank()) {
                                                    Text(
                                                        text = emergencyUnlockStatus.orEmpty(),
                                                        fontSize = 12.sp,
                                                        color = if (emergencyUnlockStatus!!.contains("berhasil", ignoreCase = true)) AgentPalette.EmeraldOk else AgentPalette.RoseLight
                                                    )
                                                }
                                                Button(
                                                    onClick = {
                                                        when (val res = store.verifyEmergencyPinOffline(emergencyUnlockPinInput)) {
                                                            is AgentSecureStore.PinCheckResult.Success -> {
                                                                val unlockedList = store.getLockedPackages().toList()
                                                                store.unlockPackages(unlockedList)
                                                                hardware.setPackagesSuspendedIfDeviceOwner(unlockedList, false)
                                                                unlockedList.forEach { pkg ->
                                                                    store.queuePendingOfflineUnlock(pkg)
                                                                    store.appendOfflineAudit("EMERGENCY_PIN_UNLOCK", pkg)
                                                                }
                                                                NexusForegroundService.flushPendingOfflineState()
                                                                NexusForegroundService.sendConfirmationUpdate(unlockedList)
                                                                lockedPackages = emptyList()
                                                                emergencyUnlockPinInput = ""
                                                                emergencyUnlockStatus = "Berhasil membuka ${unlockedList.size} aplikasi terkunci."
                                                            }
                                                            is AgentSecureStore.PinCheckResult.Invalid -> {
                                                                store.appendOfflineAudit("EMERGENCY_PIN_FAILED", "ALL")
                                                                emergencyUnlockStatus = "PIN salah (${res.remainingAttempts} percobaan tersisa)"
                                                            }
                                                            is AgentSecureStore.PinCheckResult.LockedOut -> {
                                                                emergencyUnlockStatus = "Terlalu banyak percobaan salah. Coba lagi dalam ${res.secondsRemaining} detik."
                                                            }
                                                            is AgentSecureStore.PinCheckResult.NotConfigured -> {
                                                                emergencyUnlockStatus = "PIN Darurat Pemilik belum dikonfigurasi."
                                                            }
                                                        }
                                                    },
                                                    enabled = lockedPackages.isNotEmpty() && emergencyUnlockPinInput.length >= 6,
                                                    modifier = Modifier.fillMaxWidth(),
                                                    shape = RoundedCornerShape(14.dp),
                                                    colors = ButtonDefaults.buttonColors(
                                                        containerColor = AgentPalette.PrimaryAccent,
                                                        contentColor = AgentPalette.CanvasDeep
                                                    )
                                                ) {
                                                    Icon(Icons.Rounded.LockOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                                                    Spacer(Modifier.width(6.dp))
                                                    Text("Buka Semua Kunci Darurat", fontWeight = FontWeight.Bold)
                                                }
                                            }

                                            // 3. Kontrol Izin Live Screen Otomatis (1x Persetujuan)
                                            AgentGlassCard(
                                                accent = if (liveAlwaysAllowed) AgentPalette.EmeraldStrong else AgentPalette.TextMuted,
                                                cardPadding = cardPad
                                            ) {
                                                Row(
                                                    modifier = Modifier.fillMaxWidth(),
                                                    horizontalArrangement = Arrangement.SpaceBetween,
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    Row(
                                                        verticalAlignment = Alignment.CenterVertically,
                                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                                        modifier = Modifier.weight(1f)
                                                    ) {
                                                        Icon(
                                                            Icons.Rounded.CastConnected,
                                                            contentDescription = null,
                                                            tint = if (liveAlwaysAllowed) AgentPalette.EmeraldOk else AgentPalette.TextMuted
                                                        )
                                                        Text(
                                                            "Izin Live Screen Otomatis",
                                                            fontWeight = FontWeight.Bold,
                                                            color = AgentPalette.TextPrimary,
                                                            fontSize = 14.sp
                                                        )
                                                    }
                                                    StatusChipBadge(
                                                        text = if (liveAlwaysAllowed) "IZIN 1X AKTIF" else "TANYA TIAP SESI",
                                                        bgColor = if (liveAlwaysAllowed) AgentPalette.EmeraldBg else Color(0x20FFFFFF),
                                                        textColor = if (liveAlwaysAllowed) AgentPalette.EmeraldOk else AgentPalette.TextBody
                                                    )
                                                }
                                                Text(
                                                    text = if (liveAlwaysAllowed) {
                                                        "Persetujuan Live Screen cukup 1 kali dan berjalan tanpa batas waktu hingga dihentikan pengguna. ${if (liveControlAlwaysAllowed) "Kendali sentuh juga otomatis diizinkan." else "Mode hanya-lihat otomatis."}"
                                                    } else {
                                                        "Saat Anda menyetujui Live Screen pertama kali dengan opsi 'Selalu izinkan', sesi berikutnya akan dimulai otomatis tanpa dialog berulang."
                                                    },
                                                    fontSize = 11.sp,
                                                    color = AgentPalette.TextBody
                                                )
                                                if (liveAlwaysAllowed) {
                                                    FlowRow(
                                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                                        verticalArrangement = Arrangement.spacedBy(8.dp),
                                                        modifier = Modifier.fillMaxWidth()
                                                    ) {
                                                        OutlinedButton(
                                                            onClick = {
                                                                val nextCtrl = !liveControlAlwaysAllowed
                                                                store.liveControlAlwaysAllowed = nextCtrl
                                                                liveControlAlwaysAllowed = nextCtrl
                                                                status = if (nextCtrl) "Kendali sentuh otomatis diaktifkan" else "Diubah ke mode lihat saja otomatis"
                                                            },
                                                            modifier = Modifier.weight(1f).widthIn(min = 120.dp),
                                                            shape = RoundedCornerShape(12.dp)
                                                        ) {
                                                            Text(
                                                                text = if (liveControlAlwaysAllowed) "Hanya Lihat" else "Izinkan Kendali",
                                                                fontSize = 11.sp,
                                                                color = AgentPalette.PrimaryAccent
                                                            )
                                                        }
                                                        OutlinedButton(
                                                            onClick = {
                                                                NexusScreenShareService.revokeSavedPermission(applicationContext)
                                                                liveAlwaysAllowed = false
                                                                liveControlAlwaysAllowed = false
                                                                status = "Izin Live Screen otomatis dicabut"
                                                            },
                                                            modifier = Modifier.weight(1f).widthIn(min = 130.dp),
                                                            shape = RoundedCornerShape(12.dp)
                                                        ) {
                                                            Text("Cabut Izin Otomatis", fontSize = 11.sp, color = AgentPalette.RoseLight)
                                                        }
                                                    }
                                                }
                                            }
                                        }

                                        AgentNavTab.HISTORY -> {
                                            AgentGlassCard(cardPadding = cardPad) {
                                                Row(
                                                    modifier = Modifier.fillMaxWidth(),
                                                    horizontalArrangement = Arrangement.SpaceBetween,
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    Row(
                                                        verticalAlignment = Alignment.CenterVertically,
                                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                                    ) {
                                                        Icon(Icons.Rounded.History, contentDescription = null, tint = AgentPalette.PrimaryAccent, modifier = Modifier.size(18.dp))
                                                        Text("Riwayat Aktivitas HP Ini", fontWeight = FontWeight.Bold, color = AgentPalette.TextPrimary, fontSize = 15.sp)
                                                    }
                                                    Text("${activityLogs.size} catatan", fontSize = 11.sp, color = AgentPalette.TextMuted)
                                                }

                                                if (activityLogs.isEmpty()) {
                                                    Text(
                                                        "Belum ada aktivitas Force Close atau perintah dari Pengendali.",
                                                        fontSize = 12.sp,
                                                        color = AgentPalette.TextMuted
                                                    )
                                                } else {
                                                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                                        activityLogs.forEach { log ->
                                                            val timeText = remember(log.timestamp) {
                                                                SimpleDateFormat("HH:mm:ss", Locale.forLanguageTag("id-ID")).format(Date(log.timestamp))
                                                            }
                                                            Column(
                                                                modifier = Modifier
                                                                    .fillMaxWidth()
                                                                    .background(
                                                                        if (log.isAlert) AgentPalette.RoseBg else AgentPalette.InnerSurface,
                                                                        RoundedCornerShape(12.dp)
                                                                    )
                                                                    .border(
                                                                        1.dp,
                                                                        if (log.isAlert) (if (isPureClear) Color(0x45FFFFFF) else Color(0x44FB7185)) else AgentPalette.InnerBorder,
                                                                        RoundedCornerShape(12.dp)
                                                                    )
                                                                    .padding(10.dp),
                                                                verticalArrangement = Arrangement.spacedBy(3.dp)
                                                            ) {
                                                                Row(
                                                                    modifier = Modifier.fillMaxWidth(),
                                                                    horizontalArrangement = Arrangement.SpaceBetween
                                                                ) {
                                                                    Text(
                                                                        text = log.title,
                                                                        fontSize = 12.sp,
                                                                        fontWeight = FontWeight.SemiBold,
                                                                        color = if (log.isAlert) AgentPalette.RoseLight else AgentPalette.PrimaryAccent
                                                                    )
                                                                    Text(
                                                                        text = timeText,
                                                                        fontSize = 10.sp,
                                                                        color = AgentPalette.TextMuted
                                                                    )
                                                                }
                                                                Text(
                                                                    text = log.details,
                                                                    fontSize = 11.sp,
                                                                    color = AgentPalette.TextBody
                                                                )
                                                            }
                                                        }
                                                    }
                                                }
                                            }
                                        }

                                        AgentNavTab.THEME -> {
                                            val sliderColors = SliderDefaults.colors(
                                                thumbColor = AgentPalette.PrimaryAccent,
                                                activeTrackColor = AgentPalette.PrimaryAccent,
                                                inactiveTrackColor = if (isMangaPaper) Color(0x33111111) else Color(0x28FFFFFF)
                                            )

                                            // 1. Pratinjau Langsung Tema
                                            AgentGlassCard(accent = AgentPalette.PrimaryAccent, cardPadding = cardPad) {
                                                Row(
                                                    modifier = Modifier.fillMaxWidth(),
                                                    horizontalArrangement = Arrangement.SpaceBetween,
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    Row(
                                                        verticalAlignment = Alignment.CenterVertically,
                                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                                        modifier = Modifier.weight(1f)
                                                    ) {
                                                        Icon(
                                                            Icons.Rounded.Tune,
                                                            contentDescription = null,
                                                            tint = AgentPalette.PrimaryAccent,
                                                            modifier = Modifier.size(18.dp)
                                                        )
                                                        Column {
                                                            Text(
                                                                if (isMangaPaper) "Pratinjau Kertas Komik Aktif" else "Pratinjau Kaca Cair Aktif",
                                                                fontWeight = FontWeight.Bold,
                                                                color = AgentPalette.TextPrimary,
                                                                fontSize = 15.sp
                                                            )
                                                            Text(
                                                                "Berlaku ke seluruh beranda, kartu, header, dock & popup APK",
                                                                fontSize = 11.sp,
                                                                color = AgentPalette.TextMuted
                                                            )
                                                        }
                                                    }
                                                    StatusChipBadge(
                                                        text = if (isMangaPaper) "INK MODE" else "${(glassCfg.transparency * 100).roundToInt()}% BENING",
                                                        bgColor = if (isMangaPaper) Color(0xFF111111) else Color(0x1EFFFFFF),
                                                        textColor = if (isMangaPaper) Color(0xFFFCF8EF) else AgentPalette.PrimaryAccent
                                                    )
                                                }

                                                Column(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .clip(RoundedCornerShape(if (isMangaPaper) 6.dp else 16.dp))
                                                        .background(AgentPalette.InnerSurface)
                                                        .border(if (isMangaPaper) 1.5.dp else 1.dp, AgentPalette.InnerBorder, RoundedCornerShape(if (isMangaPaper) 6.dp else 16.dp))
                                                        .padding(12.dp),
                                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                                ) {
                                                    Text(
                                                        text = glassCfg.style.label,
                                                        fontSize = 13.sp,
                                                        fontWeight = FontWeight.Bold,
                                                        color = AgentPalette.TextPrimary
                                                    )
                                                    Text(
                                                        text = glassCfg.style.subtitle,
                                                        fontSize = 11.sp,
                                                        color = AgentPalette.TextBody
                                                    )
                                                    Text(
                                                        text = "Transparansi ${(glassCfg.transparency * 100).roundToInt()}% · Blur ${glassCfg.blurDp.roundToInt()} dp · Radius ${glassCfg.cornerRadius.roundToInt()} dp",
                                                        fontSize = 10.sp,
                                                        color = AgentPalette.TextMuted
                                                    )
                                                }
                                            }

                                            // 2. Pilihan Tema Tampilan (8 Tema Resmi GHOSTECK)
                                            AgentGlassCard(cardPadding = cardPad) {
                                                Text(
                                                    "1. Pilihan Tema Tampilan (8 Tema Resmi)",
                                                    fontWeight = FontWeight.Bold,
                                                    color = AgentPalette.TextPrimary,
                                                    fontSize = 15.sp
                                                )
                                                Text(
                                                    "Setiap tema mengubah desain seluruh dashboard — bukan hanya latar belakangnya.",
                                                    fontSize = 11.sp,
                                                    color = AgentPalette.TextMuted
                                                )
                                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                                    AgentBackgroundStyle.entries.forEach { option ->
                                                        val selected = glassCfg.style == option
                                                        val optionRadius = if (isMangaPaper) 6.dp else if (option.isSaitamaComic) 10.dp else if (option.isConanComic) 12.dp else 16.dp
                                                        val shiftedOptionGlow = shiftAgentColorHue(option.primaryGlow, glassCfg.hueShift)
                                                        val activeBg = when {
                                                            selected && isMangaPaper -> Color(0xFF111111)
                                                            selected && (option.isConanComic || option.isSaitamaComic || option.isCrimsonLady || option.isCobaltLiquid) -> shiftedOptionGlow.copy(alpha = 0.24f)
                                                            selected -> Color(0x28FFFFFF)
                                                            else -> AgentPalette.InnerSurface
                                                        }
                                                        val activeBorder = when {
                                                            selected && isMangaPaper -> Color(0xFF111111)
                                                            selected -> shiftedOptionGlow.copy(alpha = 0.92f)
                                                            else -> AgentPalette.InnerBorder
                                                        }
                                                        val itemTitleColor = if (selected && isMangaPaper) Color(0xFFFCF8EF) else AgentPalette.TextPrimary
                                                        val itemSubColor = if (selected && isMangaPaper) Color(0xFFE6D5B6) else AgentPalette.TextMuted
                                                        Row(
                                                            modifier = Modifier
                                                                .fillMaxWidth()
                                                                .clip(RoundedCornerShape(optionRadius))
                                                                .background(activeBg)
                                                                .border(
                                                                    width = if (isMangaPaper) 1.8.dp else if (selected) 1.4.dp else 1.dp,
                                                                    color = activeBorder,
                                                                    shape = RoundedCornerShape(optionRadius)
                                                                )
                                                                .clickable {
                                                                    updateAgentGlassConfig { cur ->
                                                                        cur.copy(
                                                                            style = option,
                                                                            transparency = cur.transparency.coerceAtLeast(0.75f),
                                                                            borderOpacity = cur.borderOpacity.coerceAtLeast(0.36f)
                                                                        )
                                                                    }
                                                                }
                                                                .padding(horizontal = 12.dp, vertical = 10.dp),
                                                            verticalAlignment = Alignment.CenterVertically,
                                                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                                                        ) {
                                                            Box(
                                                                modifier = Modifier
                                                                    .size(38.dp)
                                                                    .clip(RoundedCornerShape(if (option.isMangaPaper || isMangaPaper) 6.dp else 11.dp))
                                                                    .background(
                                                                        when {
                                                                            option.isMangaPaper -> Brush.linearGradient(
                                                                                listOf(Color(0xFFFCF8EF), Color(0xFFEADAB9))
                                                                            )
                                                                            option.isCobaltLiquid -> Brush.linearGradient(
                                                                                listOf(
                                                                                    shiftAgentColorHue(Color(0xFF60A5FA), glassCfg.hueShift),
                                                                                    shiftAgentColorHue(Color(0xFF1D4ED8), glassCfg.hueShift),
                                                                                    shiftAgentColorHue(Color(0xFF040D26), glassCfg.hueShift)
                                                                                )
                                                                            )
                                                                            else -> Brush.linearGradient(
                                                                                listOf(Color.White.copy(alpha = 0.36f), Color(0xFF0A0B0E))
                                                                            )
                                                                        }
                                                                    )
                                                                    .border(
                                                                        if (option.isMangaPaper || isMangaPaper) 1.5.dp else 1.2.dp,
                                                                        if (selected && isMangaPaper) Color(0xFFFCF8EF) else option.primaryGlow.copy(alpha = 0.85f),
                                                                        RoundedCornerShape(if (option.isMangaPaper || isMangaPaper) 6.dp else 11.dp)
                                                                    )
                                                            ) {
                                                                when {
                                                                    option.isMangaPaper -> Image(
                                                                        painter = painterResource(id = R.drawable.nexus_theme_saitama_suit),
                                                                        contentDescription = null,
                                                                        contentScale = ContentScale.Crop,
                                                                        alignment = Alignment.TopCenter,
                                                                        modifier = Modifier.fillMaxSize().alpha(0.88f)
                                                                    )
                                                                    option.isAnimeDark -> Image(
                                                                        painter = painterResource(id = R.drawable.nexus_theme_anime_bg),
                                                                        contentDescription = null,
                                                                        contentScale = ContentScale.Crop,
                                                                        alignment = Alignment.TopCenter,
                                                                        modifier = Modifier.fillMaxSize()
                                                                    )
                                                                    option.isConanComic -> {
                                                                        Image(
                                                                            painter = painterResource(id = R.drawable.nexus_theme_conan_manga),
                                                                            contentDescription = null,
                                                                            contentScale = ContentScale.Crop,
                                                                            modifier = Modifier.fillMaxSize().alpha(0.35f)
                                                                        )
                                                                        Image(
                                                                            painter = painterResource(id = R.drawable.nexus_theme_conan_glass),
                                                                            contentDescription = null,
                                                                            contentScale = ContentScale.Crop,
                                                                            alignment = Alignment.Center,
                                                                            modifier = Modifier.fillMaxSize()
                                                                        )
                                                                    }
                                                                    option.isSaitamaComic -> {
                                                                        Image(
                                                                            painter = painterResource(id = R.drawable.nexus_theme_saitama_suit),
                                                                            contentDescription = null,
                                                                            contentScale = ContentScale.Crop,
                                                                            alignment = Alignment.TopCenter,
                                                                            modifier = Modifier.fillMaxSize()
                                                                        )
                                                                    }
                                                                    option.isCrimsonLady -> Image(
                                                                        painter = painterResource(id = R.drawable.nexus_theme_crimson_lady),
                                                                        contentDescription = null,
                                                                        contentScale = ContentScale.Crop,
                                                                        alignment = Alignment.TopCenter,
                                                                        modifier = Modifier.fillMaxSize()
                                                                    )
                                                                    option.isRobotGlass -> Image(
                                                                        painter = painterResource(id = R.drawable.nexus_theme_robot_avatar),
                                                                        contentDescription = null,
                                                                        contentScale = ContentScale.Crop,
                                                                        colorFilter = if (selected) agentHueFilter else null,
                                                                        modifier = Modifier.fillMaxSize()
                                                                    )
                                                                    option.isCobaltLiquid -> Image(
                                                                        painter = painterResource(id = R.drawable.nexus_theme_liquid_blue_bg),
                                                                        contentDescription = null,
                                                                        contentScale = ContentScale.Crop,
                                                                        colorFilter = if (selected) agentHueFilter else null,
                                                                        modifier = Modifier.fillMaxSize()
                                                                    )
                                                                }
                                                            }
                                                            Column(modifier = Modifier.weight(1f)) {
                                                                Text(
                                                                    text = option.label,
                                                                    fontSize = 13.sp,
                                                                    fontWeight = FontWeight.Bold,
                                                                    color = itemTitleColor
                                                                )
                                                                Text(
                                                                    text = option.subtitle,
                                                                    fontSize = 11.sp,
                                                                    color = itemSubColor
                                                                )
                                                            }
                                                            if (selected) {
                                                                Icon(
                                                                    Icons.Rounded.CheckCircle,
                                                                    contentDescription = "Aktif",
                                                                    tint = if (isMangaPaper) Color(0xFFFCF8EF) else shiftedOptionGlow,
                                                                    modifier = Modifier.size(20.dp)
                                                                )
                                                            }
                                                        }
                                                    }
                                                }
                                            }

                                            // 2b. Warna Tema (Gambar Tetap Sama)
                                            AgentGlassCard(cardPadding = cardPad) {
                                                Row(
                                                    modifier = Modifier.fillMaxWidth(),
                                                    horizontalArrangement = Arrangement.SpaceBetween,
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    Column(modifier = Modifier.weight(1f)) {
                                                        Text(
                                                            "Warna Tema (Gambar Tetap Sama)",
                                                            fontWeight = FontWeight.Bold,
                                                            color = AgentPalette.TextPrimary,
                                                            fontSize = 14.sp
                                                        )
                                                        Text(
                                                            "Hanya warna wallpaper & aksen yang berubah. Gambar tetap sama.",
                                                            fontSize = 11.sp,
                                                            color = AgentPalette.TextMuted
                                                        )
                                                    }
                                                    Text(
                                                        "${glassCfg.hueShift.roundToInt()}°",
                                                        fontSize = 12.sp,
                                                        fontWeight = FontWeight.Bold,
                                                        color = AgentPalette.PrimaryAccent
                                                    )
                                                }
                                                val hueRows = listOf(
                                                    listOf(
                                                        Triple(0f, "Asli", Color(0xFF38BDF8)),
                                                        Triple(30f, "Ungu", Color(0xFF818CF8)),
                                                        Triple(85f, "Magenta", Color(0xFFE879F9)),
                                                        Triple(145f, "Mawar", Color(0xFFFB7185))
                                                    ),
                                                    listOf(
                                                        Triple(195f, "Oranye", Color(0xFFFB923C)),
                                                        Triple(230f, "Emas", Color(0xFFFACC15)),
                                                        Triple(295f, "Zamrud", Color(0xFF34D399)),
                                                        Triple(335f, "Toska", Color(0xFF2DD4BF))
                                                    )
                                                )
                                                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                                    hueRows.forEach { rowItems ->
                                                        Row(
                                                            modifier = Modifier.fillMaxWidth(),
                                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                                        ) {
                                                            rowItems.forEach { (deg, label, dotColor) ->
                                                                val activeHue = kotlin.math.abs(glassCfg.hueShift - deg) < 10f
                                                                Row(
                                                                    modifier = Modifier
                                                                        .weight(1f)
                                                                        .clip(RoundedCornerShape(if (isMangaPaper) 6.dp else 10.dp))
                                                                        .background(if (activeHue) dotColor.copy(alpha = 0.24f) else AgentPalette.InnerSurface)
                                                                        .border(
                                                                            width = if (activeHue) 1.4.dp else 0.8.dp,
                                                                            color = if (activeHue) dotColor else AgentPalette.InnerBorder,
                                                                            shape = RoundedCornerShape(if (isMangaPaper) 6.dp else 10.dp)
                                                                        )
                                                                        .clickable { updateAgentGlassConfig { it.copy(hueShift = deg) } }
                                                                        .padding(horizontal = 6.dp, vertical = 6.dp),
                                                                    verticalAlignment = Alignment.CenterVertically,
                                                                    horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterHorizontally)
                                                                ) {
                                                                    Box(
                                                                        modifier = Modifier
                                                                            .size(8.dp)
                                                                            .clip(CircleShape)
                                                                            .background(dotColor)
                                                                    )
                                                                    Text(
                                                                        text = label,
                                                                        fontSize = 10.sp,
                                                                        fontWeight = if (activeHue) FontWeight.Bold else FontWeight.Medium,
                                                                        color = AgentPalette.TextPrimary,
                                                                        maxLines = 1
                                                                    )
                                                                }
                                                            }
                                                        }
                                                    }
                                                }
                                                Slider(
                                                    value = glassCfg.hueShift,
                                                    onValueChange = { deg ->
                                                        updateAgentGlassConfig { it.copy(hueShift = deg) }
                                                    },
                                                    valueRange = 0f..360f,
                                                    colors = sliderColors
                                                )
                                            }

                                            // 3. Pengaturan Transparansi & Optik Kaca Cair
                                            AgentGlassCard(cardPadding = cardPad) {
                                                Text(
                                                    "2. Tingkat Transparansi Kaca",
                                                    fontWeight = FontWeight.Bold,
                                                    color = AgentPalette.TextPrimary,
                                                    fontSize = 15.sp
                                                )
                                                Text(
                                                    "Geser ke kanan untuk kaca yang semakin bening tembus pandang (15%–95%).",
                                                    fontSize = 11.sp,
                                                    color = AgentPalette.TextMuted
                                                )

                                                Row(
                                                    modifier = Modifier.fillMaxWidth(),
                                                    horizontalArrangement = Arrangement.SpaceBetween
                                                ) {
                                                    Text("Kebeningan Panel", fontSize = 12.sp, color = AgentPalette.TextBody)
                                                    Text(
                                                        "${(glassCfg.transparency * 100).roundToInt()}%",
                                                        fontSize = 12.sp,
                                                        fontWeight = FontWeight.Bold,
                                                        color = AgentPalette.PrimaryAccent
                                                    )
                                                }
                                                Slider(
                                                    value = glassCfg.transparency,
                                                    onValueChange = { v ->
                                                        updateAgentGlassConfig { it.copy(transparency = v.coerceIn(0.15f, 0.95f)) }
                                                    },
                                                    valueRange = 0.15f..0.95f,
                                                    colors = sliderColors
                                                )

                                                Row(
                                                    modifier = Modifier.fillMaxWidth(),
                                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                                ) {
                                                    listOf(0.15f to "15%", 0.50f to "50%", 0.75f to "75%", 0.90f to "90%").forEach { (preset, label) ->
                                                        val activePreset = abs(glassCfg.transparency - preset) < 0.04f
                                                        val presetRadius = if (isMangaPaper) 6.dp else 10.dp
                                                        Box(
                                                            modifier = Modifier
                                                                .weight(1f)
                                                                .clip(RoundedCornerShape(presetRadius))
                                                                .background(
                                                                    if (activePreset) {
                                                                        when {
                                                                            isMangaPaper -> Color(0xFF111111)
                                                                            isConanComic -> Color(0x44B45309)
                                                                            isSaitamaComic -> Color(0x44CA8A04)
                                                                            isCrimsonLady -> Color(0x44BE123C)
                                                                            isCobaltLiquid -> Color(0x443B82F6)
                                                                            else -> Color.White.copy(alpha = 0.22f)
                                                                        }
                                                                    } else {
                                                                        AgentPalette.InnerSurface
                                                                    }
                                                                )
                                                                .border(
                                                                    if (isMangaPaper) 1.5.dp else 0.9.dp,
                                                                    when {
                                                                        isMangaPaper -> Color(0xFF111111)
                                                                        activePreset -> glassCfg.style.primaryGlow.copy(alpha = 0.90f)
                                                                        else -> AgentPalette.InnerBorder
                                                                    },
                                                                    RoundedCornerShape(presetRadius)
                                                                )
                                                                .clickable { updateAgentGlassConfig { it.copy(transparency = preset) } }
                                                                .padding(vertical = 6.dp),
                                                            contentAlignment = Alignment.Center
                                                        ) {
                                                            Text(
                                                                text = label,
                                                                fontSize = 11.sp,
                                                                fontWeight = if (activePreset) FontWeight.Bold else FontWeight.Medium,
                                                                color = if (activePreset && isMangaPaper) Color(0xFFFCF8EF) else AgentPalette.TextPrimary
                                                            )
                                                        }
                                                    }
                                                }

                                                Spacer(Modifier.height(4.dp))
                                                Row(
                                                    modifier = Modifier.fillMaxWidth(),
                                                    horizontalArrangement = Arrangement.SpaceBetween
                                                ) {
                                                    Text("Ketebalan Garis Kristal", fontSize = 12.sp, color = AgentPalette.TextBody)
                                                    Text(
                                                        "${(glassCfg.borderOpacity * 100).roundToInt()}%",
                                                        fontSize = 12.sp,
                                                        fontWeight = FontWeight.Bold,
                                                        color = AgentPalette.PrimaryAccent
                                                    )
                                                }
                                                Slider(
                                                    value = glassCfg.borderOpacity,
                                                    onValueChange = { v ->
                                                        updateAgentGlassConfig { it.copy(borderOpacity = v.coerceIn(0.08f, 0.68f)) }
                                                    },
                                                    valueRange = 0.08f..0.68f,
                                                    colors = sliderColors
                                                )

                                                Row(
                                                    modifier = Modifier.fillMaxWidth(),
                                                    horizontalArrangement = Arrangement.SpaceBetween
                                                ) {
                                                    Text("Kilau Cahaya Latar", fontSize = 12.sp, color = AgentPalette.TextBody)
                                                    Text(
                                                        "${(glassCfg.glowIntensity * 100).roundToInt()}%",
                                                        fontSize = 12.sp,
                                                        fontWeight = FontWeight.Bold,
                                                        color = AgentPalette.PrimaryAccent
                                                    )
                                                }
                                                Slider(
                                                    value = glassCfg.glowIntensity,
                                                    onValueChange = { v ->
                                                        updateAgentGlassConfig { it.copy(glowIntensity = v.coerceIn(0f, 1f)) }
                                                    },
                                                    valueRange = 0f..1f,
                                                    colors = sliderColors
                                                )

                                                Row(
                                                    modifier = Modifier.fillMaxWidth(),
                                                    horizontalArrangement = Arrangement.SpaceBetween
                                                ) {
                                                    Text("Intensitas Blur Latar", fontSize = 12.sp, color = AgentPalette.TextBody)
                                                    Text(
                                                        "${glassCfg.blurDp.roundToInt()} dp",
                                                        fontSize = 12.sp,
                                                        fontWeight = FontWeight.Bold,
                                                        color = AgentPalette.PrimaryAccent
                                                    )
                                                }
                                                Slider(
                                                    value = glassCfg.blurDp,
                                                    onValueChange = { v ->
                                                        updateAgentGlassConfig { it.copy(blurDp = v.coerceIn(0f, 36f)) }
                                                    },
                                                    valueRange = 0f..36f,
                                                    colors = sliderColors
                                                )

                                                Row(
                                                    modifier = Modifier.fillMaxWidth(),
                                                    horizontalArrangement = Arrangement.SpaceBetween
                                                ) {
                                                    Text("Radius Sudut Kaca", fontSize = 12.sp, color = AgentPalette.TextBody)
                                                    Text(
                                                        "${glassCfg.cornerRadius.roundToInt()} dp",
                                                        fontSize = 12.sp,
                                                        fontWeight = FontWeight.Bold,
                                                        color = AgentPalette.PrimaryAccent
                                                    )
                                                }
                                                Slider(
                                                    value = glassCfg.cornerRadius,
                                                    onValueChange = { v ->
                                                        updateAgentGlassConfig { it.copy(cornerRadius = v.coerceIn(12f, 32f)) }
                                                    },
                                                    valueRange = 12f..32f,
                                                    colors = sliderColors
                                                )

                                                Button(
                                                    onClick = {
                                                        updateAgentGlassConfig { AgentGlassConfig() }
                                                        status = "Tema direset ke Kaca Bening (85%)"
                                                    },
                                                    modifier = Modifier.fillMaxWidth(),
                                                    shape = RoundedCornerShape(14.dp),
                                                    colors = ButtonDefaults.buttonColors(
                                                        containerColor = AgentPalette.PrimaryAccent,
                                                        contentColor = AgentPalette.CanvasDeep
                                                    )
                                                ) {
                                                    Text("Reset ke Tema Bawaan", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                                                }
                                            }
                                        }
                                    }

                                    // Kartu Versi APK & Update selalu rapi di bagian paling bawah setiap tab
                                    AgentGlassCard(cardPadding = cardPad) {
                                        Column(
                                            modifier = Modifier.fillMaxWidth(),
                                            verticalArrangement = Arrangement.spacedBy(10.dp)
                                        ) {
                                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                                Text(
                                                    text = "GHOSTECK · Distrax · v${BuildConfig.VERSION_NAME} (Build ${BuildConfig.VERSION_CODE})",
                                                    fontSize = 12.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = AgentPalette.TextPrimary
                                                )
                                                Text(
                                                    text = "Rilis ${BuildConfig.RELEASE_DATE} · Gunn Manggda",
                                                    fontSize = 10.5.sp,
                                                    fontWeight = FontWeight.Medium,
                                                    color = AgentPalette.PrimaryAccent
                                                )
                                                Text(
                                                    text = updateStatusText ?: "Update otomatis siap memeriksa rilis terbaru.",
                                                    fontSize = 10.5.sp,
                                                    color = AgentPalette.TextMuted
                                                )
                                            }
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                OutlinedButton(
                                                    onClick = { runUpdateCheck(autoDownload = false, forceShowOverlay = true, isManual = true) },
                                                    enabled = !updateChecking && updateDownloadPct == null,
                                                    modifier = Modifier.weight(1f).height(38.dp),
                                                    shape = RoundedCornerShape(12.dp),
                                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)
                                                ) {
                                                    Text(
                                                        text = if (updateChecking) "Memeriksa..." else "Cek Update",
                                                        color = AgentPalette.PrimaryAccent,
                                                        fontSize = 11.5.sp,
                                                        fontWeight = FontWeight.SemiBold,
                                                        maxLines = 1
                                                    )
                                                }
                                                if (availableUpdate != null) {
                                                    Button(
                                                        onClick = { showUpdateOverlay = true },
                                                        enabled = updateDownloadPct == null,
                                                        modifier = Modifier.weight(1f).height(38.dp),
                                                        shape = RoundedCornerShape(12.dp),
                                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                                                        colors = ButtonDefaults.buttonColors(
                                                            containerColor = AgentPalette.EmeraldOk,
                                                            contentColor = AgentPalette.CanvasDeep
                                                        )
                                                    ) {
                                                        Text(
                                                            text = "Perbarui",
                                                            fontSize = 11.5.sp,
                                                            fontWeight = FontWeight.Bold,
                                                            maxLines = 1
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        // 3. Floating Liquid Glass Lens Dock untuk Agen
                        AgentFloatingLiquidGlassDock(
                            activeTab = activeTab,
                            compactScreen = compactScreen,
                            onSelectTab = { activeTab = it },
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .widthIn(max = contentMaxWidth)
                                .fillMaxWidth()
                                .navigationBarsPadding()
                                .padding(horizontal = horizontalPad, vertical = 10.dp)
                        )
                    }

                    if (upfrontWizardActive && currentWizardStep != null) {
                        val stepNow = currentWizardStep!!
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(if (isPureClear) Color(0x98040507) else Color(0x78020617))
                                .navigationBarsPadding()
                                .padding(horizontal = horizontalPad, vertical = 18.dp),
                            contentAlignment = Alignment.BottomCenter
                        ) {
                            Box(modifier = Modifier.widthIn(max = 420.dp).fillMaxWidth()) {
                                AgentGlassCard(accent = AgentPalette.PrimaryAccent, cardPadding = cardPad) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(34.dp)
                                                .background(AgentPalette.InnerSurface, RoundedCornerShape(10.dp))
                                                .border(1.dp, AgentPalette.InnerBorder, RoundedCornerShape(10.dp)),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(
                                                imageVector = when (stepNow) {
                                                    UpfrontPermStep.RUNTIME_LOC_CAM -> Icons.Rounded.MyLocation
                                                    UpfrontPermStep.ACCESSIBILITY -> Icons.Rounded.AccessibilityNew
                                                    UpfrontPermStep.BATTERY -> Icons.Rounded.BatterySaver
                                                },
                                                contentDescription = null,
                                                tint = AgentPalette.PrimaryAccent,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = "Setup Cepat (${stepNow.index}/3)",
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.Medium,
                                                color = AgentPalette.TextMuted
                                            )
                                            Text(
                                                text = stepNow.title,
                                                fontSize = 14.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                color = AgentPalette.TextPrimary
                                            )
                                        }
                                    }
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        (1..3).forEach { idx ->
                                            Box(
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .height(4.dp)
                                                    .clip(RoundedCornerShape(4.dp))
                                                    .background(
                                                        if (idx <= stepNow.index) AgentPalette.PrimaryAccent
                                                        else AgentPalette.InnerBorder
                                                    )
                                            )
                                        }
                                    }
                                    Text(
                                        text = "${stepNow.subtitle} Izin lain bersifat opsional di tab Izin.",
                                        fontSize = 12.sp,
                                        color = AgentPalette.TextBody
                                    )
                                    FlowRow(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        OutlinedButton(
                                            onClick = { skipAllRemainingWizardSteps() },
                                            modifier = Modifier.weight(1f).widthIn(min = 96.dp),
                                            shape = RoundedCornerShape(12.dp)
                                        ) {
                                            Text("Lewati", fontSize = 12.sp, color = AgentPalette.TextBody)
                                        }
                                        Button(
                                            onClick = { launchWizardStepFn(stepNow) },
                                            modifier = Modifier.weight(1.4f).widthIn(min = 120.dp),
                                            shape = RoundedCornerShape(12.dp),
                                            colors = ButtonDefaults.buttonColors(
                                                containerColor = AgentPalette.PrimaryAccent,
                                                contentColor = AgentPalette.CanvasDeep
                                            )
                                        ) {
                                            Text("Aktifkan", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                                        }
                                    }
                                }
                            }
                        }
                    }

                    if (showUpdateOverlay && availableUpdate != null) {
                        val overlayInfo = availableUpdate!!
                        AgentUpdateOverlayDialog(
                            updateInfo = overlayInfo,
                            downloadProgress = updateDownloadPct,
                            needsInstallPermission = needsInstallPermission,
                            statusText = updateStatusText,
                            isPureClear = isPureClear,
                            glassTransparency = glassCfg.transparency,
                            themeStyleKey = glassCfg.style.key,
                            onDismiss = { showUpdateOverlay = false },
                            onUpdateNow = { startDownloadAndInstall(overlayInfo, autoLaunch = true) },
                            onOpenInstallPermission = {
                                val apk = readyUpdateApk
                                if (apk != null) {
                                    updater.savePendingInstall(apk, overlayInfo, waitingPermission = true)
                                }
                                updater.openInstallPermissionSettings()
                            }
                        )
                    }

                        AnimatedVisibility(
                            visible = showSplash,
                            enter = EnterTransition.None,
                            exit = fadeOut(
                                tween(
                                    durationMillis = 520,
                                    easing = CubicBezierEasing(0.22f, 1f, 0.36f, 1f),
                                )
                            ) + scaleOut(
                                tween(
                                    durationMillis = 520,
                                    easing = CubicBezierEasing(0.22f, 1f, 0.36f, 1f),
                                ),
                                targetScale = 1.03f,
                            )
                        ) {
                            AgentWelcomeDoorScreen(
                                onDoorOpened = { showSplash = false }
                            )
                        }
                    }
                }
            }
        }
    }
}
}

@Composable
private fun AgentFloatingLiquidGlassDock(
    activeTab: AgentNavTab,
    compactScreen: Boolean,
    onSelectTab: (AgentNavTab) -> Unit,
    modifier: Modifier = Modifier
) {
    val cfg = LocalAgentGlassConfig.current
    val isPureClear = cfg.isPureClear
    val clarity = cfg.transparency.coerceIn(0.15f, 0.95f)

    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val tabs = AgentNavTab.entries
    val tabCount = tabs.size
    val activeIdx = activeTab.ordinal

    val lensPos = remember { Animatable(activeIdx.toFloat()) }
    var isDragging by remember { mutableStateOf(false) }
    var trackWidthPx by remember { mutableFloatStateOf(0f) }

    LaunchedEffect(activeIdx, isDragging) {
        if (!isDragging) {
            lensPos.animateTo(
                targetValue = activeIdx.toFloat(),
                animationSpec = spring(dampingRatio = 0.68f, stiffness = 340f)
            )
        }
    }

    val floatIdx = lensPos.value.coerceIn(0f, (tabCount - 1).toFloat())
    val motionDist = abs(floatIdx - floatIdx.roundToInt())
    val stretch = if (isDragging) 0.14f else (motionDist * 0.24f).coerceIn(0f, 0.16f)
    val lensScaleX = (if (isDragging) 1.12f else 1.04f) + stretch
    val lensScaleY = (if (isDragging) 1.14f else 1.05f) - stretch * 0.25f

    val isAnimeDark = cfg.isAnimeDark
    val isCobaltLiquid = cfg.isCobaltLiquid
    val isConanComic = cfg.isConanComic
    val isSaitamaComic = cfg.isSaitamaComic
    val isCrimsonLady = cfg.isCrimsonLady
    val isMangaPaper = cfg.isMangaPaper

    val dockOuterRadiusDp = when {
        isMangaPaper -> 6.dp
        isSaitamaComic -> 12.dp
        isConanComic -> 14.dp
        isAnimeDark -> 18.dp
        isCrimsonLady -> 32.dp
        else -> 28.dp
    }
    val dockPillRadiusDp = when {
        isMangaPaper -> 4.dp
        isSaitamaComic -> 9.dp
        isConanComic -> 10.dp
        isAnimeDark -> 14.dp
        isCrimsonLady -> 26.dp
        else -> 22.dp
    }

    val dockBrush = when {
        isMangaPaper -> Brush.linearGradient(listOf(Color(0xFFFCF8EF), Color(0xFFF3E7CE)))
        isAnimeDark -> {
            val ba = ((1f - clarity) * 0.34f + 0.48f).coerceIn(0.42f, 0.84f)
            Brush.linearGradient(listOf(Color(0xFF14151A).copy(alpha = ba), Color(0xFF050507).copy(alpha = ba)))
        }
        isConanComic -> {
            val ba = ((1f - clarity) * 0.36f + 0.46f).coerceIn(0.38f, 0.82f)
            Brush.linearGradient(
                listOf(
                    shiftAgentColorHue(Color(0xFF231A13), cfg.hueShift).copy(alpha = ba),
                    shiftAgentColorHue(Color(0xFF0C0805), cfg.hueShift).copy(alpha = ba)
                )
            )
        }
        isSaitamaComic -> {
            val ba = ((1f - clarity) * 0.36f + 0.46f).coerceIn(0.38f, 0.82f)
            Brush.linearGradient(
                listOf(
                    shiftAgentColorHue(Color(0xFF1C1C22), cfg.hueShift).copy(alpha = ba),
                    shiftAgentColorHue(Color(0xFF070709), cfg.hueShift).copy(alpha = ba)
                )
            )
        }
        isCrimsonLady -> {
            val ba = ((1f - clarity) * 0.38f + 0.42f).coerceIn(0.34f, 0.80f)
            Brush.linearGradient(
                listOf(
                    shiftAgentColorHue(Color(0xFF340A18), cfg.hueShift).copy(alpha = ba),
                    shiftAgentColorHue(Color(0xFF0E0206), cfg.hueShift).copy(alpha = ba)
                )
            )
        }
        isCobaltLiquid -> {
            val ba = ((1f - clarity) * 0.42f + 0.24f).coerceIn(0.22f, 0.70f)
            Brush.linearGradient(
                listOf(
                    shiftAgentColorHue(Color(0xFF1B4DB8), cfg.hueShift).copy(alpha = ba * 0.74f),
                    shiftAgentColorHue(Color(0xFF051132), cfg.hueShift).copy(alpha = ba * 0.84f)
                )
            )
        }
        else -> {
            Brush.linearGradient(
                listOf(
                    Color.White.copy(alpha = ((1f - clarity) * 0.22f + 0.03f).coerceIn(0.025f, 0.24f)),
                    Color.Black.copy(alpha = ((1f - clarity) * 0.26f + 0.05f).coerceIn(0.04f, 0.28f))
                )
            )
        }
    }

    Box(
        modifier = modifier
            .drawBehind {
                val cr = dockOuterRadiusDp.toPx()
                if (isMangaPaper) {
                    val off = 4.dp.toPx()
                    drawRoundRect(
                        color = Color(0xFF111111),
                        topLeft = Offset(off, off),
                        size = size,
                        cornerRadius = CornerRadius(cr, cr)
                    )
                } else if (isSaitamaComic) {
                    val off = 3.5.dp.toPx()
                    drawRoundRect(
                        color = Color(0xCCEF4444),
                        topLeft = Offset(off, off),
                        size = size,
                        cornerRadius = CornerRadius(cr, cr)
                    )
                }
            }
            .clip(RoundedCornerShape(dockOuterRadiusDp))
            .background(dockBrush, RoundedCornerShape(dockOuterRadiusDp))
            .drawWithContent {
                drawContent()
                val cr = dockOuterRadiusDp.toPx()
                if (isMangaPaper) {
                    drawRoundRect(
                        color = Color(0xFF111111),
                        topLeft = Offset(1.dp.toPx(), 1.dp.toPx()),
                        size = Size((size.width - 2.dp.toPx()).coerceAtLeast(1f), (size.height - 2.dp.toPx()).coerceAtLeast(1f)),
                        cornerRadius = CornerRadius(cr, cr),
                        style = Stroke(width = 2.2.dp.toPx())
                    )
                } else {
                    drawRoundRect(
                        brush = Brush.verticalGradient(
                            colors = listOf(Color.White.copy(alpha = if (isCobaltLiquid || isCrimsonLady) 0.22f else 0.18f), Color.Transparent),
                            startY = 0f,
                            endY = size.height * 0.44f
                        ),
                        topLeft = Offset.Zero,
                        size = Size(size.width, size.height * 0.45f),
                        cornerRadius = CornerRadius(cr, cr)
                    )
                    drawRoundRect(
                        brush = Brush.sweepGradient(
                            when {
                                isConanComic -> listOf(
                                    shiftAgentColorHue(Color(0xFFFDE68A), cfg.hueShift).copy(alpha = 0.94f),
                                    shiftAgentColorHue(Color(0xFFFBBF24), cfg.hueShift).copy(alpha = 0.86f),
                                    shiftAgentColorHue(Color(0xFFEF4444), cfg.hueShift).copy(alpha = 0.78f),
                                    shiftAgentColorHue(Color(0xFFFDE68A), cfg.hueShift).copy(alpha = 0.94f)
                                )
                                isSaitamaComic -> listOf(
                                    shiftAgentColorHue(Color(0xFFFACC15), cfg.hueShift).copy(alpha = 0.94f),
                                    Color.White.copy(alpha = 0.86f),
                                    shiftAgentColorHue(Color(0xFFEF4444), cfg.hueShift).copy(alpha = 0.80f),
                                    shiftAgentColorHue(Color(0xFFFACC15), cfg.hueShift).copy(alpha = 0.94f)
                                )
                                isCrimsonLady -> listOf(
                                    shiftAgentColorHue(Color(0xFFFDA4AF), cfg.hueShift).copy(alpha = 0.94f),
                                    shiftAgentColorHue(Color(0xFFF43F5E), cfg.hueShift).copy(alpha = 0.86f),
                                    shiftAgentColorHue(Color(0xFFE11D48), cfg.hueShift).copy(alpha = 0.78f),
                                    shiftAgentColorHue(Color(0xFFFDA4AF), cfg.hueShift).copy(alpha = 0.94f)
                                )
                                isCobaltLiquid -> listOf(
                                    Color.White.copy(alpha = 0.94f),
                                    shiftAgentColorHue(Color(0xFF60A5FA), cfg.hueShift).copy(alpha = if (cfg.isRobotGlass) 0.95f else 0.88f),
                                    shiftAgentColorHue(Color(0xFF38BDF8), cfg.hueShift).copy(alpha = if (cfg.isRobotGlass) 0.88f else 0.78f),
                                    shiftAgentColorHue(Color(0xFF93C5FD), cfg.hueShift).copy(alpha = 0.86f),
                                    Color.White.copy(alpha = 0.94f)
                                )
                                else -> listOf(
                                    Color.White.copy(alpha = (cfg.borderOpacity * 1.48f).coerceIn(0.24f, 0.88f)),
                                    Color(0xFFE4E4E7).copy(alpha = (cfg.borderOpacity * 0.55f).coerceIn(0.10f, 0.36f)),
                                    Color.White.copy(alpha = (cfg.borderOpacity * 1.15f).coerceIn(0.16f, 0.68f)),
                                    Color(0xFFA1A1AA).copy(alpha = (cfg.borderOpacity * 0.45f).coerceIn(0.08f, 0.30f)),
                                    Color.White.copy(alpha = (cfg.borderOpacity * 1.48f).coerceIn(0.24f, 0.88f))
                                )
                            },
                            center = Offset(size.width * 0.5f, size.height * 0.5f)
                        ),
                        topLeft = Offset(0.75.dp.toPx(), 0.75.dp.toPx()),
                        size = Size((size.width - 1.5.dp.toPx()).coerceAtLeast(1f), (size.height - 1.5.dp.toPx()).coerceAtLeast(1f)),
                        cornerRadius = CornerRadius(cr, cr),
                        style = Stroke(width = if (isSaitamaComic) 1.8.dp.toPx() else 1.25.dp.toPx())
                    )
                }
            }
            .padding(horizontal = 5.dp, vertical = 5.dp)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .onSizeChanged { trackWidthPx = it.width.toFloat() }
                .pointerInput(tabCount) {
                    detectHorizontalDragGestures(
                        onDragStart = { startOffset ->
                            isDragging = true
                            val w = size.width.toFloat().coerceAtLeast(1f)
                            val slotW = w / tabCount
                            val target = ((startOffset.x - slotW * 0.5f) / slotW)
                                .coerceIn(0f, (tabCount - 1).toFloat())
                            scope.launch { lensPos.snapTo(target) }
                        },
                        onHorizontalDrag = { change, _ ->
                            change.consume()
                            val w = size.width.toFloat().coerceAtLeast(1f)
                            val slotW = w / tabCount
                            val target = ((change.position.x - slotW * 0.5f) / slotW)
                                .coerceIn(0f, (tabCount - 1).toFloat())
                            scope.launch { lensPos.snapTo(target) }
                        },
                        onDragEnd = {
                            isDragging = false
                            val snapped = lensPos.value.roundToInt().coerceIn(0, tabCount - 1)
                            scope.launch {
                                lensPos.animateTo(
                                    snapped.toFloat(),
                                    spring(dampingRatio = 0.66f, stiffness = 360f)
                                )
                            }
                            val picked = tabs[snapped]
                            if (picked != activeTab) {
                                onSelectTab(picked)
                            }
                        },
                        onDragCancel = {
                            isDragging = false
                            val snapped = lensPos.value.roundToInt().coerceIn(0, tabCount - 1)
                            scope.launch {
                                lensPos.animateTo(
                                    snapped.toFloat(),
                                    spring(dampingRatio = 0.72f, stiffness = 360f)
                                )
                            }
                        }
                    )
                }
        ) {
            val slotPx = if (trackWidthPx > 0f) trackWidthPx / tabCount else 0f
            val slotWidthDp = with(density) { slotPx.toDp() }
            if (slotPx > 1f) {
                Canvas(
                    modifier = Modifier
                        .offset { IntOffset((floatIdx * slotPx).roundToInt(), 0) }
                        .width(slotWidthDp)
                        .height(52.dp)
                        .graphicsLayer {
                            scaleX = lensScaleX
                            scaleY = lensScaleY
                        }
                ) {
                    val cr = dockPillRadiusDp.toPx()
                    val w = size.width
                    val h = size.height
                    if (isMangaPaper) {
                        drawRoundRect(
                            color = Color(0xFF111111),
                            topLeft = Offset.Zero,
                            size = Size(w, h),
                            cornerRadius = CornerRadius(cr, cr)
                        )
                    } else {
                        drawRoundRect(
                            brush = Brush.verticalGradient(
                                colors = listOf(
                                    Color.White.copy(alpha = if (isPureClear) 0.30f else 0.34f),
                                    Color.White.copy(alpha = if (isPureClear) 0.08f else 0.11f),
                                    Color.White.copy(alpha = if (isPureClear) 0.18f else 0.22f)
                                )
                            ),
                            topLeft = Offset.Zero,
                            size = Size(w, h),
                            cornerRadius = CornerRadius(cr, cr)
                        )
                        drawRoundRect(
                            brush = Brush.verticalGradient(
                                colors = listOf(Color.White.copy(alpha = 0.58f), Color.Transparent),
                                startY = 1.dp.toPx(),
                                endY = h * 0.44f
                            ),
                            topLeft = Offset(w * 0.10f, 1.5.dp.toPx()),
                            size = Size(w * 0.80f, h * 0.40f),
                            cornerRadius = CornerRadius(cr * 0.7f, cr * 0.7f)
                        )
                        drawRoundRect(
                            brush = Brush.sweepGradient(
                                colors = when {
                                    isConanComic -> listOf(
                                        Color.White.copy(alpha = 0.96f),
                                        Color(0xFFFBBF24).copy(alpha = 0.92f),
                                        Color(0xFFEF4444).copy(alpha = 0.84f),
                                        Color(0xFFFDE68A).copy(alpha = 0.92f),
                                        Color.White.copy(alpha = 0.96f)
                                    )
                                    isSaitamaComic -> listOf(
                                        Color.White.copy(alpha = 0.96f),
                                        Color(0xFFFACC15).copy(alpha = 0.94f),
                                        Color(0xFFEF4444).copy(alpha = 0.86f),
                                        Color(0xFFFEF08A).copy(alpha = 0.90f),
                                        Color.White.copy(alpha = 0.96f)
                                    )
                                    isCrimsonLady -> listOf(
                                        Color.White.copy(alpha = 0.96f),
                                        Color(0xFFF43F5E).copy(alpha = 0.94f),
                                        Color(0xFFE11D48).copy(alpha = 0.86f),
                                        Color(0xFFFDA4AF).copy(alpha = 0.92f),
                                        Color.White.copy(alpha = 0.96f)
                                    )
                                    isPureClear -> listOf(
                                        Color.White.copy(alpha = 0.96f),
                                        Color(0xFFE4E4E7).copy(alpha = 0.45f),
                                        Color.White.copy(alpha = 0.90f),
                                        Color(0xFFD4D4D8).copy(alpha = 0.40f),
                                        Color.White.copy(alpha = 0.96f)
                                    )
                                    else -> listOf(
                                        Color.White.copy(alpha = 0.98f),
                                        Color(0xFF60A5FA).copy(alpha = 0.94f),
                                        Color(0xFF38BDF8).copy(alpha = 0.85f),
                                        Color(0xFF93C5FD).copy(alpha = 0.92f),
                                        Color(0xFF3B82F6).copy(alpha = 0.84f),
                                        Color.White.copy(alpha = 0.98f)
                                    )
                                },
                                center = Offset(w * 0.5f, h * 0.5f)
                            ),
                            topLeft = Offset(0.8.dp.toPx(), 0.8.dp.toPx()),
                            size = Size((w - 1.6.dp.toPx()).coerceAtLeast(1f), (h - 1.6.dp.toPx()).coerceAtLeast(1f)),
                            cornerRadius = CornerRadius(cr, cr),
                            style = Stroke(width = 1.6.dp.toPx())
                        )
                    }
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                tabs.forEachIndexed { idx, navTab ->
                    val proximity = (1f - abs(floatIdx - idx)).coerceIn(0f, 1f)
                    val highlighted = proximity > 0.45f
                    val scale = 0.95f + proximity * 0.16f
                    val fgColor = when {
                        isMangaPaper && highlighted -> Color(0xFFFCF8EF)
                        isMangaPaper -> Color(0xFF544738)
                        highlighted -> Color.White
                        isPureClear -> Color(0xFFA1A1AA)
                        else -> Color(0xFF94A3B8)
                    }
                    val interaction = remember { MutableInteractionSource() }

                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .graphicsLayer {
                                scaleX = scale
                                scaleY = scale
                            }
                            .clip(RoundedCornerShape(dockPillRadiusDp))
                            .clickable(
                                interactionSource = interaction,
                                indication = null
                            ) { onSelectTab(navTab) }
                            .padding(vertical = 6.dp, horizontal = 2.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Icon(
                            imageVector = navTab.icon,
                            contentDescription = navTab.label,
                            tint = fgColor,
                            modifier = Modifier.size(19.dp)
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = navTab.label,
                            fontSize = if (compactScreen) 9.sp else 10.sp,
                            fontWeight = if (highlighted) FontWeight.Bold else FontWeight.Medium,
                            color = fgColor,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AgentGlassCard(
    accent: Color = Color(0x33FFFFFF),
    cardPadding: Dp = 16.dp,
    content: @Composable ColumnScope.() -> Unit
) {
    val cfg = LocalAgentGlassConfig.current
    val isPureClear = cfg.isPureClear
    val isAnimeDark = cfg.isAnimeDark
    val isCobaltLiquid = cfg.isCobaltLiquid
    val isConanComic = cfg.isConanComic
    val isSaitamaComic = cfg.isSaitamaComic
    val isCrimsonLady = cfg.isCrimsonLady
    val isMangaPaper = cfg.isMangaPaper
    val hasComicHalftone = cfg.hasComicHalftone
    val clarity = cfg.transparency.coerceIn(0.15f, 0.95f)
    val radiusDp = when {
        isMangaPaper -> 6.dp
        isSaitamaComic -> 10.dp
        isConanComic -> 12.dp
        isAnimeDark -> (cfg.cornerRadius - 6f).coerceAtLeast(10f).dp
        isCrimsonLady -> (cfg.cornerRadius + 4f).coerceAtMost(32f).dp
        else -> cfg.cornerRadius.dp
    }
    val shape = RoundedCornerShape(radiusDp)

    val fillBrush = when {
        isMangaPaper -> Brush.linearGradient(
            listOf(Color(0xFFFCF8EF), Color(0xFFF6EDE0), Color(0xFFF0E3CA))
        )
        isAnimeDark -> {
            val baseAlpha = ((1f - clarity) * 0.34f + 0.46f).coerceIn(0.42f, 0.82f)
            Brush.linearGradient(
                listOf(
                    Color(0xFF14151A).copy(alpha = baseAlpha),
                    Color(0xFF090A0D).copy(alpha = (baseAlpha + 0.08f).coerceAtMost(0.90f)),
                    Color(0xFF040406).copy(alpha = (baseAlpha + 0.12f).coerceAtMost(0.92f))
                )
            )
        }
        isConanComic -> {
            val baseAlpha = ((1f - clarity) * 0.36f + 0.44f).coerceIn(0.38f, 0.84f)
            Brush.linearGradient(
                listOf(
                    shiftAgentColorHue(Color(0xFF231A13), cfg.hueShift).copy(alpha = baseAlpha),
                    shiftAgentColorHue(Color(0xFF140E09), cfg.hueShift).copy(alpha = (baseAlpha + 0.08f).coerceAtMost(0.90f)),
                    shiftAgentColorHue(Color(0xFF0A0705), cfg.hueShift).copy(alpha = (baseAlpha + 0.12f).coerceAtMost(0.92f))
                )
            )
        }
        isSaitamaComic -> {
            val baseAlpha = ((1f - clarity) * 0.36f + 0.44f).coerceIn(0.38f, 0.84f)
            Brush.linearGradient(
                listOf(
                    shiftAgentColorHue(Color(0xFF1C1C22), cfg.hueShift).copy(alpha = baseAlpha),
                    shiftAgentColorHue(Color(0xFF0F0F13), cfg.hueShift).copy(alpha = (baseAlpha + 0.08f).coerceAtMost(0.90f)),
                    shiftAgentColorHue(Color(0xFF070709), cfg.hueShift).copy(alpha = (baseAlpha + 0.12f).coerceAtMost(0.92f))
                )
            )
        }
        isCrimsonLady -> {
            val baseAlpha = ((1f - clarity) * 0.38f + 0.40f).coerceIn(0.34f, 0.82f)
            Brush.linearGradient(
                listOf(
                    shiftAgentColorHue(Color(0xFF380917), cfg.hueShift).copy(alpha = baseAlpha),
                    shiftAgentColorHue(Color(0xFF1D040C), cfg.hueShift).copy(alpha = (baseAlpha + 0.08f).coerceAtMost(0.88f)),
                    shiftAgentColorHue(Color(0xFF0B0205), cfg.hueShift).copy(alpha = (baseAlpha + 0.12f).coerceAtMost(0.92f))
                )
            )
        }
        isCobaltLiquid -> {
            val blueAlpha = ((1f - clarity) * 0.42f + 0.22f).coerceIn(0.20f, 0.68f)
            val tintMult = if (cfg.isRobotGlass) 0.86f else 0.72f
            Brush.linearGradient(
                listOf(
                    shiftAgentColorHue(Color(0xFF1B4DB8), cfg.hueShift).copy(alpha = blueAlpha * tintMult),
                    shiftAgentColorHue(Color(0xFF0B2562), cfg.hueShift).copy(alpha = blueAlpha * 0.68f),
                    shiftAgentColorHue(Color(0xFF051132), cfg.hueShift).copy(alpha = blueAlpha * 0.80f)
                )
            )
        }
        else -> {
            val topAlpha = ((1f - clarity) * 0.22f + 0.06f).coerceIn(0.05f, 0.28f)
            val midAlpha = (topAlpha * 0.45f).coerceIn(0.02f, 0.14f)
            val botAlpha = ((1f - clarity) * 0.28f + 0.16f).coerceIn(0.14f, 0.48f)
            Brush.linearGradient(
                listOf(
                    Color.White.copy(alpha = topAlpha),
                    Color(0xFFD4D4D8).copy(alpha = midAlpha),
                    Color(0xFF090A0C).copy(alpha = botAlpha)
                )
            )
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .animateContentSize(
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioNoBouncy,
                    stiffness = Spring.StiffnessMediumLow
                )
            )
            .drawBehind {
                val cr = radiusDp.toPx()
                if (isMangaPaper) {
                    val off = 4.dp.toPx()
                    drawRoundRect(
                        color = Color(0xFF111111),
                        topLeft = Offset(off, off),
                        size = size,
                        cornerRadius = CornerRadius(cr, cr)
                    )
                } else if (isSaitamaComic) {
                    val off = 3.5.dp.toPx()
                    drawRoundRect(
                        color = Color(0xCCEF4444),
                        topLeft = Offset(off, off),
                        size = size,
                        cornerRadius = CornerRadius(cr, cr)
                    )
                } else if (isAnimeDark) {
                    val off = 2.5.dp.toPx()
                    drawRoundRect(
                        color = Color(0x36FFFFFF),
                        topLeft = Offset(off, off),
                        size = size,
                        cornerRadius = CornerRadius(cr, cr)
                    )
                }
            }
            .clip(shape)
            .background(fillBrush, shape)
            .drawWithContent {
                drawContent()
                val cr = radiusDp.toPx()
                if (!isMangaPaper) {
                    drawRoundRect(
                        brush = Brush.verticalGradient(
                            colors = listOf(
                                Color.White.copy(alpha = if (isCobaltLiquid || isCrimsonLady) 0.24f else 0.18f),
                                Color.White.copy(alpha = 0.03f),
                                Color.Transparent
                            ),
                            startY = 0f,
                            endY = size.height * 0.42f
                        ),
                        topLeft = Offset.Zero,
                        size = Size(size.width, size.height * 0.44f),
                        cornerRadius = CornerRadius(cr, cr)
                    )
                }

                if (!isMangaPaper && !isAnimeDark && !hasComicHalftone) {
                    val streak = Path().apply {
                        moveTo(size.width * 0.52f, 0f)
                        lineTo(size.width * 0.84f, 0f)
                        lineTo(size.width * 0.42f, size.height)
                        lineTo(size.width * 0.14f, size.height)
                        close()
                    }
                    drawPath(
                        path = streak,
                        brush = Brush.linearGradient(
                            colors = listOf(
                                Color.White.copy(alpha = if (isCobaltLiquid || isCrimsonLady) 0.09f else 0.065f),
                                Color.Transparent
                            ),
                            start = Offset(size.width * 0.7f, 0f),
                            end = Offset(size.width * 0.2f, size.height)
                        )
                    )
                }

                if (hasComicHalftone && size.height >= 42.dp.toPx() && size.width >= 100.dp.toPx()) {
                    val dotColor = when {
                        isMangaPaper -> Color(0xFF111111)
                        isConanComic -> shiftAgentColorHue(Color(0xFFFBBF24), cfg.hueShift)
                        else -> shiftAgentColorHue(Color(0xFFFACC15), cfg.hueShift)
                    }
                    val dotStep = 6.dp.toPx()
                    val dotOriginX = size.width - 28.dp.toPx()
                    val dotOriginY = 9.dp.toPx()
                    for (r in 0..2) {
                        for (c in 0..(3 - r)) {
                            val cx = dotOriginX + c * dotStep
                            val cy = dotOriginY + r * dotStep
                            val alpha = (if (isMangaPaper) 0.20f else 0.26f - r * 0.05f - c * 0.03f).coerceAtLeast(0.08f)
                            drawCircle(
                                color = dotColor.copy(alpha = alpha),
                                radius = (2.2f - r * 0.35f).dp.toPx().coerceAtLeast(0.8.dp.toPx()),
                                center = Offset(cx, cy)
                            )
                        }
                    }
                }

                if ((isAnimeDark || isSaitamaComic) && size.height >= 44.dp.toPx() && size.width >= 120.dp.toPx()) {
                    val slashBaseX = size.width - 34.dp.toPx()
                    val slashBottomY = size.height - 6.dp.toPx()
                    val slashTopY = size.height - 18.dp.toPx()
                    val step = 8.dp.toPx()
                    val tilt = 9.dp.toPx()
                    val slashTint = if (isSaitamaComic) shiftAgentColorHue(Color(0xFFFACC15), cfg.hueShift).copy(alpha = 0.28f) else Color.White.copy(alpha = 0.24f)
                    for (idx in 0..2) {
                        val sx = slashBaseX + idx * step
                        val p = Path().apply {
                            moveTo(sx, slashBottomY)
                            lineTo(sx + 4.dp.toPx(), slashBottomY)
                            lineTo(sx + 4.dp.toPx() + tilt, slashTopY)
                            lineTo(sx + tilt, slashTopY)
                            close()
                        }
                        drawPath(path = p, color = slashTint)
                    }
                }

                if (isMangaPaper) {
                    drawRoundRect(
                        color = Color(0xFF111111),
                        topLeft = Offset(1.1.dp.toPx(), 1.1.dp.toPx()),
                        size = Size((size.width - 2.2.dp.toPx()).coerceAtLeast(1f), (size.height - 2.2.dp.toPx()).coerceAtLeast(1f)),
                        cornerRadius = CornerRadius(cr, cr),
                        style = Stroke(width = 2.2.dp.toPx())
                    )
                } else if (isConanComic) {
                    drawRoundRect(
                        brush = Brush.sweepGradient(
                            colors = listOf(
                                shiftAgentColorHue(Color(0xFFFDE68A), cfg.hueShift).copy(alpha = 0.94f),
                                shiftAgentColorHue(Color(0xFFFBBF24), cfg.hueShift).copy(alpha = 0.84f),
                                shiftAgentColorHue(Color(0xFFEF4444), cfg.hueShift).copy(alpha = 0.78f),
                                shiftAgentColorHue(Color(0xFFFDE68A), cfg.hueShift).copy(alpha = 0.94f)
                            ),
                            center = Offset(size.width * 0.5f, size.height * 0.5f)
                        ),
                        topLeft = Offset(0.75.dp.toPx(), 0.75.dp.toPx()),
                        size = Size((size.width - 1.5.dp.toPx()).coerceAtLeast(1f), (size.height - 1.5.dp.toPx()).coerceAtLeast(1f)),
                        cornerRadius = CornerRadius(cr, cr),
                        style = Stroke(width = 1.6.dp.toPx())
                    )
                    if (size.width > 40.dp.toPx() && size.height > 40.dp.toPx()) {
                        val inset = 4.dp.toPx()
                        drawRoundRect(
                            color = shiftAgentColorHue(Color(0x44EF4444), cfg.hueShift),
                            topLeft = Offset(inset, inset),
                            size = Size((size.width - inset * 2).coerceAtLeast(1f), (size.height - inset * 2).coerceAtLeast(1f)),
                            cornerRadius = CornerRadius((cr - inset).coerceAtLeast(2f), (cr - inset).coerceAtLeast(2f)),
                            style = Stroke(width = 0.8.dp.toPx())
                        )
                    }
                } else {
                    drawRoundRect(
                        brush = Brush.sweepGradient(
                            colors = when {
                                isSaitamaComic -> listOf(
                                    shiftAgentColorHue(Color(0xFFFACC15), cfg.hueShift).copy(alpha = 0.96f),
                                    Color.White.copy(alpha = 0.86f),
                                    shiftAgentColorHue(Color(0xFFEF4444), cfg.hueShift).copy(alpha = 0.82f),
                                    shiftAgentColorHue(Color(0xFFFACC15), cfg.hueShift).copy(alpha = 0.96f)
                                )
                                isCrimsonLady -> listOf(
                                    shiftAgentColorHue(Color(0xFFFDA4AF), cfg.hueShift).copy(alpha = 0.94f),
                                    shiftAgentColorHue(Color(0xFFF43F5E), cfg.hueShift).copy(alpha = 0.88f),
                                    shiftAgentColorHue(Color(0xFFE11D48), cfg.hueShift).copy(alpha = 0.76f),
                                    shiftAgentColorHue(Color(0xFFFDA4AF), cfg.hueShift).copy(alpha = 0.94f)
                                )
                                isCobaltLiquid -> listOf(
                                    Color.White.copy(alpha = 0.94f),
                                    shiftAgentColorHue(Color(0xFF60A5FA), cfg.hueShift).copy(alpha = 0.88f),
                                    shiftAgentColorHue(Color(0xFF38BDF8), cfg.hueShift).copy(alpha = 0.74f),
                                    shiftAgentColorHue(Color(0xFF93C5FD), cfg.hueShift).copy(alpha = 0.84f),
                                    Color.White.copy(alpha = 0.94f)
                                )
                                else -> listOf(
                                    Color.White.copy(alpha = (cfg.borderOpacity * 1.55f).coerceIn(0.28f, 0.92f)),
                                    Color(0xFFE4E4E7).copy(alpha = (cfg.borderOpacity * 0.55f).coerceIn(0.10f, 0.44f)),
                                    Color.White.copy(alpha = (cfg.borderOpacity * 1.25f).coerceIn(0.20f, 0.84f)),
                                    Color(0xFFA1A1AA).copy(alpha = (cfg.borderOpacity * 0.45f).coerceIn(0.08f, 0.38f)),
                                    Color.White.copy(alpha = (cfg.borderOpacity * 1.55f).coerceIn(0.28f, 0.92f))
                                )
                            },
                            center = Offset(size.width * 0.5f, size.height * 0.5f)
                        ),
                        topLeft = Offset(0.75.dp.toPx(), 0.75.dp.toPx()),
                        size = Size((size.width - 1.5.dp.toPx()).coerceAtLeast(1f), (size.height - 1.5.dp.toPx()).coerceAtLeast(1f)),
                        cornerRadius = CornerRadius(cr, cr),
                        style = Stroke(width = if (isSaitamaComic) 2.dp.toPx() else if (isPureClear && !isAnimeDark) 1.15.dp.toPx() else 1.35.dp.toPx())
                    )
                }
            }
            .border(
                width = if (isMangaPaper) 0.dp else 0.6.dp,
                color = when {
                    isMangaPaper -> Color.Transparent
                    isConanComic -> shiftAgentColorHue(Color(0x66FBBF24), cfg.hueShift)
                    isSaitamaComic -> shiftAgentColorHue(Color(0x66FACC15), cfg.hueShift)
                    isCrimsonLady -> shiftAgentColorHue(Color(0x66F43F5E), cfg.hueShift)
                    isCobaltLiquid -> shiftAgentColorHue(Color(0x6693C5FD), cfg.hueShift)
                    else -> Color.White.copy(alpha = (cfg.borderOpacity * 0.68f).coerceIn(0.12f, 0.48f))
                },
                shape = shape
            )
            .padding(cardPadding),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        content = content
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PermissionGuideCard(
    icon: ImageVector,
    title: String,
    priorityLabel: String,
    priorityColor: Color,
    granted: Boolean,
    description: String,
    howToEnable: String,
    actionLabel: String,
    onAction: () -> Unit
) {
    val isManga = LocalAgentGlassConfig.current.isMangaPaper
    val cardR = if (isManga) 6.dp else 16.dp
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(AgentPalette.InnerSurface, RoundedCornerShape(cardR))
            .border(
                if (isManga) 1.5.dp else 1.dp,
                when {
                    isManga -> Color(0xFF111111)
                    granted -> AgentPalette.EmeraldBorder
                    else -> priorityColor.copy(alpha = 0.42f)
                },
                RoundedCornerShape(cardR)
            )
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(30.dp)
                        .background(
                            if (granted) AgentPalette.EmeraldBg else priorityColor.copy(alpha = 0.16f),
                            RoundedCornerShape(if (isManga) 6.dp else 10.dp)
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = if (granted) AgentPalette.EmeraldOk else priorityColor,
                        modifier = Modifier.size(17.dp)
                    )
                }
                Column {
                    Text(title, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = AgentPalette.TextPrimary)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        StatusChipBadge(
                            text = priorityLabel,
                            bgColor = priorityColor.copy(alpha = 0.16f),
                            textColor = priorityColor
                        )
                        StatusChipBadge(
                            text = if (granted) "AKTIF" else "PERLU DIAKTIFKAN",
                            bgColor = if (granted) AgentPalette.EmeraldBg else AgentPalette.AmberBg,
                            textColor = if (granted) AgentPalette.EmeraldOk else AgentPalette.AmberWarn
                        )
                    }
                }
            }
            Icon(
                imageVector = if (granted) Icons.Rounded.CheckCircle else Icons.Rounded.Warning,
                contentDescription = null,
                tint = if (granted) AgentPalette.EmeraldOk else AgentPalette.AmberWarn,
                modifier = Modifier.size(18.dp)
            )
        }

        Text(description, fontSize = 11.sp, color = AgentPalette.TextBody)

        if (!granted) {
            Text(
                text = "Cara mengaktifkan: $howToEnable",
                fontSize = 11.sp,
                color = AgentPalette.HintText
            )
        }

        OutlinedButton(
            onClick = onAction,
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(if (isManga) 6.dp else 12.dp)
        ) {
            Text(actionLabel, fontSize = 12.sp, fontWeight = FontWeight.Medium)
        }
    }
}

@Composable
private fun StatusChipBadge(
    text: String,
    bgColor: Color,
    textColor: Color
) {
    val isManga = LocalAgentGlassConfig.current.isMangaPaper
    val r = if (isManga) 4.dp else 999.dp
    Box(
        modifier = Modifier
            .background(bgColor, RoundedCornerShape(r))
            .border(1.dp, if (isManga) Color(0xFF111111) else textColor.copy(alpha = 0.45f), RoundedCornerShape(r))
            .padding(horizontal = 7.dp, vertical = 2.dp)
    ) {
        Text(text, fontSize = 9.sp, fontWeight = FontWeight.Bold, color = textColor)
    }
}

@Composable
private fun QuickMiniStat(
    label: String,
    value: String,
    color: Color,
    modifier: Modifier = Modifier
) {
    val isManga = LocalAgentGlassConfig.current.isMangaPaper
    val r = if (isManga) 6.dp else 12.dp
    Column(
        modifier = modifier
            .background(AgentPalette.InnerSurface, RoundedCornerShape(r))
            .border(if (isManga) 1.5.dp else 1.dp, if (isManga) Color(0xFF111111) else color.copy(alpha = 0.28f), RoundedCornerShape(r))
            .padding(horizontal = 9.dp, vertical = 7.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Text(value, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = color, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(label, fontSize = 10.sp, color = AgentPalette.TextMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}
