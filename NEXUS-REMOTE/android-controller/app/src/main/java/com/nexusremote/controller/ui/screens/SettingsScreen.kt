@file:OptIn(ExperimentalLayoutApi::class)

package com.nexusremote.controller.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nexusremote.controller.BuildConfig
import com.nexusremote.controller.R
import com.nexusremote.controller.data.model.DeviceTelemetry
import com.nexusremote.controller.data.model.UserAccountInfo
import com.nexusremote.controller.ui.components.GlassSubNavBar
import com.nexusremote.controller.ui.components.SubPanelTab
import com.nexusremote.controller.ui.theme.GlassCard
import com.nexusremote.controller.ui.theme.LocalGlassConfig
import com.nexusremote.controller.ui.theme.NexusBackgroundStyle
import com.nexusremote.controller.ui.theme.NexusColors
import com.nexusremote.controller.ui.theme.NexusGlassConfig
import com.nexusremote.controller.ui.theme.hueShiftColorMatrix
import com.nexusremote.controller.ui.theme.shiftColorHue
import com.nexusremote.controller.ui.viewmodel.ControllerUpdateUiState
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    selectedDevice: DeviceTelemetry?,
    updateState: ControllerUpdateUiState,
    currentUser: UserAccountInfo?,
    onUpdateGlassConfig: ((NexusGlassConfig) -> NexusGlassConfig) -> Unit,
    onResetGlassConfig: () -> Unit,
    onCheckForUpdates: () -> Unit,
    onInstallUpdate: () -> Unit,
    onOpenInstallPermission: () -> Unit,
    onUpdateEmergencyPin: (deviceId: String, pin: String) -> Unit,
    onLogout: () -> Unit
) {
    val cfg = LocalGlassConfig.current
    val isPureClear = cfg.backgroundStyle.isPureClear
    var activeTab by remember { mutableStateOf("glass") }
    var pinDraft by remember { mutableStateOf("") }
    var pinError by remember { mutableStateOf<String?>(null) }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val sidePad = if (maxWidth < 360.dp) 12.dp else 16.dp
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .navigationBarsPadding(),
            contentPadding = PaddingValues(start = sidePad, end = sidePad, top = 8.dp, bottom = 136.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                GlassSubNavBar(
                    tabs = listOf(
                        SubPanelTab("glass", "Tampilan Kaca"),
                        SubPanelTab("security", "Keamanan & Kunci"),
                        SubPanelTab("app", "Aplikasi & Update")
                    ),
                    selectedKey = activeTab,
                    onSelect = { activeTab = it }
                )
            }

            if (activeTab == "glass") {
                item {
                    GlassCard(modifier = Modifier.fillMaxWidth(), accent = cfg.backgroundStyle.primaryGlow) {
                        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            FlowRow(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Icon(Icons.Rounded.Tune, contentDescription = null, tint = NexusColors.CyanAccent)
                                    Column {
                                        Text("Pilihan Tema & Liquid Glass", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = NexusColors.TextPrimary)
                                        Text("Mengubah seluruh dasbor, latar belakang, dan panel APK", fontSize = 11.sp, color = NexusColors.TextMuted)
                                    }
                                }
                                OutlinedButton(onClick = onResetGlassConfig, shape = RoundedCornerShape(12.dp)) {
                                    Icon(Icons.Rounded.Refresh, contentDescription = null)
                                    Spacer(Modifier.width(4.dp))
                                    Text("Reset", fontSize = 11.sp)
                                }
                            }

                            val isManga = cfg.backgroundStyle.isMangaPaper
                            // Pratinjau langsung
                            val previewFillAlpha = ((1f - cfg.glassTransparency) * 0.22f + 0.03f).coerceIn(0.03f, 0.25f)
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(if (isManga) 6.dp else cfg.glassRadius.dp))
                                    .background(
                                        when {
                                            isManga -> Color(0xFFF6ECDA)
                                            isPureClear -> Color.White.copy(alpha = previewFillAlpha)
                                            else -> Color(0x33020617)
                                        }
                                    )
                                    .border(
                                        if (isManga) 2.dp else 1.dp,
                                        if (isManga) Color(0xFF111111) else shiftColorHue(cfg.backgroundStyle.primaryGlow, cfg.themeHueShift).copy(alpha = cfg.borderOpacity.coerceIn(0.18f, 0.85f)),
                                        RoundedCornerShape(if (isManga) 6.dp else cfg.glassRadius.dp)
                                    )
                                    .padding(12.dp)
                            ) {
                                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(
                                        text = "Tema Aktif: ${cfg.backgroundStyle.label}",
                                        fontSize = 12.sp,
                                        color = NexusColors.CyanAccent,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = "Transparansi ${(cfg.glassTransparency * 100).toInt()}% · Blur ${cfg.blurIntensity.toInt()} dp",
                                        fontSize = 11.sp,
                                        color = NexusColors.TextMuted
                                    )
                                }
                            }

                            // 1. Pilihan Tema Lengkap (8 Tema Resmi GHOSTECK)
                            Text("1. Pilihan Tema Tampilan", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = NexusColors.TextPrimary)
                            val hueShiftFilter = remember(cfg.themeHueShift) {
                                if (cfg.themeHueShift != 0f) ColorFilter.colorMatrix(hueShiftColorMatrix(cfg.themeHueShift)) else null
                            }
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                NexusBackgroundStyle.entries.forEach { style ->
                                    val selected = cfg.backgroundStyle == style
                                    val shiftedPrimary = shiftColorHue(style.primaryGlow, cfg.themeHueShift)
                                    val thumbRes = when {
                                        style.isRobotGlass -> R.drawable.nexus_theme_robot_avatar
                                        style.isMangaPaper -> R.drawable.nexus_theme_saitama_suit
                                        style.isAnimeDark -> R.drawable.nexus_theme_anime_bg
                                        style.isCobaltLiquid -> R.drawable.nexus_theme_liquid_blue_bg
                                        style.isConanComic -> R.drawable.nexus_theme_conan_glass
                                        style.isSaitamaComic -> R.drawable.nexus_theme_saitama_chibi
                                        style.isCrimsonLady -> R.drawable.nexus_theme_crimson_lady
                                        else -> null
                                    }
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(if (isManga) 6.dp else 14.dp))
                                            .background(
                                                when {
                                                    selected && isManga -> Color(0xFFEBE0C8)
                                                    selected && style.isCobaltLiquid -> shiftedPrimary.copy(alpha = 0.24f)
                                                    selected && style.isConanComic -> shiftedPrimary.copy(alpha = 0.22f)
                                                    selected && style.isSaitamaComic -> shiftedPrimary.copy(alpha = 0.22f)
                                                    selected && style.isCrimsonLady -> shiftedPrimary.copy(alpha = 0.24f)
                                                    selected -> Color.White.copy(alpha = 0.16f)
                                                    else -> NexusColors.InnerSurface
                                                }
                                            )
                                            .border(
                                                width = if (selected) (if (isManga) 2.2.dp else 1.3.dp) else 0.9.dp,
                                                color = when {
                                                    isManga && selected -> Color(0xFF111111)
                                                    isManga -> Color(0x66111111)
                                                    selected -> shiftedPrimary.copy(alpha = 0.90f)
                                                    else -> Color.White.copy(alpha = 0.18f)
                                                },
                                                shape = RoundedCornerShape(if (isManga) 6.dp else 14.dp)
                                            )
                                            .clickable {
                                                onUpdateGlassConfig { prev ->
                                                    prev.copy(
                                                        backgroundStyle = style,
                                                        glassTransparency = prev.glassTransparency.coerceAtLeast(0.75f),
                                                        borderOpacity = prev.borderOpacity.coerceAtLeast(0.36f)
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
                                                .clip(RoundedCornerShape(10.dp))
                                                .background(
                                                    Brush.linearGradient(
                                                        listOf(Color.White.copy(alpha = 0.45f), Color(0xFF0A0B0E))
                                                    )
                                                )
                                                .border(
                                                    1.1.dp,
                                                    shiftedPrimary.copy(alpha = 0.85f),
                                                    RoundedCornerShape(10.dp)
                                                )
                                        ) {
                                            if (thumbRes != null) {
                                                Image(
                                                    painter = painterResource(id = thumbRes),
                                                    contentDescription = style.label,
                                                    contentScale = ContentScale.Crop,
                                                    alignment = Alignment.TopCenter,
                                                    colorFilter = if (selected) hueShiftFilter else null,
                                                    modifier = Modifier.fillMaxSize()
                                                )
                                            }
                                        }
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = style.label,
                                                fontSize = 13.sp,
                                                fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold,
                                                color = NexusColors.TextPrimary
                                            )
                                            Text(
                                                text = style.subtitle,
                                                fontSize = 10.5.sp,
                                                color = NexusColors.TextMuted
                                            )
                                        }
                                        if (selected) {
                                            Icon(
                                                imageVector = Icons.Rounded.CheckCircle,
                                                contentDescription = null,
                                                tint = shiftedPrimary,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                    }
                                }
                            }

                            // 1b. Ubah Warna Tema (Gambar Tetap Sama)
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(if (isManga) 6.dp else 14.dp))
                                    .background(NexusColors.InnerSurface)
                                    .border(
                                        if (isManga) 1.5.dp else 1.dp,
                                        if (isManga) Color(0xFF111111) else NexusColors.GlassBorder.copy(alpha = 0.5f),
                                        RoundedCornerShape(if (isManga) 6.dp else 14.dp)
                                    )
                                    .padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "Warna Tema (Gambar Tetap Sama)",
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = NexusColors.TextPrimary
                                        )
                                        Text(
                                            text = "Hanya warna wallpaper & aksen yang berubah. Gambar tetap sama.",
                                            fontSize = 10.5.sp,
                                            color = NexusColors.TextMuted
                                        )
                                    }
                                    Text(
                                        text = "${cfg.themeHueShift.toInt()}°",
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = NexusColors.CyanAccent
                                    )
                                }
                                val colorPresets = listOf(
                                    0f to "Asli" to Color(0xFF38BDF8),
                                    30f to "Ungu" to Color(0xFF818CF8),
                                    85f to "Magenta" to Color(0xFFE879F9),
                                    145f to "Mawar" to Color(0xFFFB7185),
                                    195f to "Oranye" to Color(0xFFFB923C),
                                    230f to "Emas" to Color(0xFFFACC15),
                                    295f to "Zamrud" to Color(0xFF34D399),
                                    335f to "Toska" to Color(0xFF2DD4BF)
                                )
                                FlowRow(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    colorPresets.forEach { (degAndLabel, dotColor) ->
                                        val (deg, label) = degAndLabel
                                        val activeHue = kotlin.math.abs(cfg.themeHueShift - deg) < 10f
                                        Row(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(if (isManga) 6.dp else 10.dp))
                                                .background(if (activeHue) dotColor.copy(alpha = 0.24f) else Color.White.copy(alpha = 0.06f))
                                                .border(
                                                    width = if (activeHue) 1.4.dp else 0.8.dp,
                                                    color = if (activeHue) dotColor else Color.White.copy(alpha = 0.16f),
                                                    shape = RoundedCornerShape(if (isManga) 6.dp else 10.dp)
                                                )
                                                .clickable { onUpdateGlassConfig { it.copy(themeHueShift = deg) } }
                                                .padding(horizontal = 8.dp, vertical = 5.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .size(9.dp)
                                                    .clip(CircleShape)
                                                    .background(dotColor)
                                            )
                                            Text(
                                                text = label,
                                                fontSize = 10.5.sp,
                                                fontWeight = if (activeHue) FontWeight.Bold else FontWeight.Medium,
                                                color = NexusColors.TextPrimary
                                            )
                                        }
                                    }
                                }
                                Slider(
                                    value = cfg.themeHueShift,
                                    onValueChange = { deg -> onUpdateGlassConfig { it.copy(themeHueShift = deg) } },
                                    valueRange = 0f..360f,
                                    colors = SliderDefaults.colors(
                                        thumbColor = NexusColors.CyanAccent,
                                        activeTrackColor = NexusColors.CyanAccent,
                                        inactiveTrackColor = if (isManga) Color(0x33111111) else Color(0x28FFFFFF)
                                    )
                                )
                            }

                            GlassSliderControl(
                                label = "2. Tingkat Transparansi Kaca",
                                valueText = "${(cfg.glassTransparency * 100).toInt()}%",
                                value = cfg.glassTransparency,
                                range = 0.15f..0.95f,
                                isPureClear = isPureClear,
                                onChange = { v -> onUpdateGlassConfig { it.copy(glassTransparency = v) } }
                            )

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                listOf(0.15f to "15%", 0.50f to "50%", 0.75f to "75%", 0.90f to "90%").forEach { (preset, label) ->
                                    val activePreset = kotlin.math.abs(cfg.glassTransparency - preset) < 0.04f
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .clip(RoundedCornerShape(if (isManga) 6.dp else 10.dp))
                                            .background(
                                                when {
                                                    activePreset && isManga -> Color(0xFF111111)
                                                    activePreset && isPureClear -> Color.White.copy(alpha = 0.22f)
                                                    activePreset -> Color(0x443B82F6)
                                                    else -> NexusColors.InnerSurface
                                                }
                                            )
                                            .border(
                                                if (isManga) 1.5.dp else 0.9.dp,
                                                when {
                                                    isManga -> Color(0xFF111111)
                                                    activePreset && isPureClear -> Color.White.copy(alpha = 0.85f)
                                                    activePreset -> Color(0xFF93C5FD)
                                                    else -> Color.White.copy(alpha = 0.18f)
                                                },
                                                RoundedCornerShape(if (isManga) 6.dp else 10.dp)
                                            )
                                            .clickable { onUpdateGlassConfig { it.copy(glassTransparency = preset) } }
                                            .padding(vertical = 6.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = label,
                                            fontSize = 11.sp,
                                            fontWeight = if (activePreset) FontWeight.Bold else FontWeight.Medium,
                                            color = if (activePreset && isManga) Color(0xFFFCF8EF) else NexusColors.TextPrimary
                                        )
                                    }
                                }
                            }

                            GlassSliderControl(
                                label = "3. Intensitas Blur Kaca",
                                valueText = "${cfg.blurIntensity.toInt()} dp",
                                value = cfg.blurIntensity,
                                range = 0f..36f,
                                isPureClear = isPureClear,
                                onChange = { v -> onUpdateGlassConfig { it.copy(blurIntensity = v) } }
                            )

                            GlassSliderControl(
                                label = "4. Opasitas Garis Kristal",
                                valueText = "${(cfg.borderOpacity * 100).toInt()}%",
                                value = cfg.borderOpacity,
                                range = 0.08f..0.68f,
                                isPureClear = isPureClear,
                                onChange = { v -> onUpdateGlassConfig { it.copy(borderOpacity = v) } }
                            )

                            GlassSliderControl(
                                label = "5. Kilau & Refleksi Cahaya",
                                valueText = "${(cfg.glowIntensity * 100).toInt()}%",
                                value = cfg.glowIntensity,
                                range = 0f..1f,
                                isPureClear = isPureClear,
                                onChange = { v -> onUpdateGlassConfig { it.copy(glowIntensity = v) } }
                            )

                            GlassSliderControl(
                                label = "6. Kecepatan Animasi Cairan",
                                valueText = "${String.format(Locale.US, "%.1f", cfg.animationSpeed)}x",
                                value = cfg.animationSpeed,
                                range = 0.4f..2.0f,
                                isPureClear = isPureClear,
                                onChange = { v -> onUpdateGlassConfig { it.copy(animationSpeed = v) } }
                            )

                            GlassSliderControl(
                                label = "7. Radius Sudut Kaca",
                                valueText = "${cfg.glassRadius.toInt()} dp",
                                value = cfg.glassRadius,
                                range = 12f..32f,
                                isPureClear = isPureClear,
                                onChange = { v -> onUpdateGlassConfig { it.copy(glassRadius = v) } }
                            )

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("Kurangi Animasi (Hemat Daya)", fontSize = 12.sp, color = NexusColors.TextPrimary)
                                Switch(
                                    checked = cfg.reducedAnimation,
                                    onCheckedChange = { r -> onUpdateGlassConfig { it.copy(reducedAnimation = r) } },
                                    colors = SwitchDefaults.colors(
                                        checkedThumbColor = if (isPureClear) Color(0xFF090A0D) else Color(0xFF040814),
                                        checkedTrackColor = NexusColors.CyanAccent,
                                        uncheckedThumbColor = Color(0xFFD4D4D8),
                                        uncheckedTrackColor = Color(0x26FFFFFF)
                                    )
                                )
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("Efek Cahaya Kaustik Dinamis", fontSize = 12.sp, color = NexusColors.TextPrimary)
                                    Text("Refleksi tepi & kilau meniskus kaca cair halus", fontSize = 11.sp, color = NexusColors.TextMuted)
                                }
                                Switch(
                                    checked = cfg.dynamicLightEffects,
                                    onCheckedChange = { enabled -> onUpdateGlassConfig { it.copy(dynamicLightEffects = enabled) } },
                                    colors = SwitchDefaults.colors(
                                        checkedThumbColor = if (isPureClear) Color(0xFF090A0D) else Color(0xFF040814),
                                        checkedTrackColor = NexusColors.CyanAccent,
                                        uncheckedThumbColor = Color(0xFFD4D4D8),
                                        uncheckedTrackColor = Color(0x26FFFFFF)
                                    )
                                )
                            }
                        }
                    }
                }
            }

            if (activeTab == "security") {
                if (currentUser != null) {
                    item {
                        GlassCard(modifier = Modifier.fillMaxWidth(), accent = NexusColors.CyanAccent) {
                            Row(
                                modifier = Modifier.padding(14.dp).fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(36.dp)
                                        .clip(CircleShape)
                                        .background(NexusColors.CyanAccent.copy(alpha = 0.16f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(Icons.Rounded.Person, contentDescription = null, tint = NexusColors.CyanAccent)
                                }
                                Column {
                                    Text("Masuk sebagai ${currentUser.name}", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = NexusColors.TextPrimary)
                                    Text("Akun terhubung di perangkat ini", fontSize = 11.sp, color = NexusColors.TextMuted)
                                }
                            }
                        }
                    }
                }

                item {
                    GlassCard(modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Icon(Icons.Rounded.Key, contentDescription = null, tint = NexusColors.CyanAccent)
                                Text("PIN Darurat HP Target", fontWeight = FontWeight.SemiBold, color = NexusColors.TextPrimary)
                            }
                            Text(
                                text = if (selectedDevice != null) {
                                    "Perangkat terpilih: ${selectedDevice.name}. PIN digunakan pemilik HP di aplikasi GHOSTECK saat luring untuk membuka aplikasi terkunci."
                                } else {
                                    "Pilih perangkat di Manajer Perangkat untuk mengatur PIN Darurat."
                                },
                                fontSize = 12.sp,
                                color = NexusColors.TextMuted
                            )
                            if (selectedDevice != null) {
                                OutlinedTextField(
                                    value = pinDraft,
                                    onValueChange = { pinDraft = it.filter(Char::isDigit).take(8) },
                                    label = { Text("PIN Darurat Baru (6–8 digit)") },
                                    visualTransformation = PasswordVisualTransformation(),
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                                    singleLine = true,
                                    shape = RoundedCornerShape(14.dp),
                                    colors = OutlinedTextFieldDefaults.colors(
                                        focusedBorderColor = NexusColors.CyanAccent,
                                        unfocusedBorderColor = Color(0x33FFFFFF),
                                        focusedTextColor = NexusColors.TextPrimary,
                                        unfocusedTextColor = NexusColors.TextPrimary
                                    ),
                                    modifier = Modifier.fillMaxWidth()
                                )
                                if (pinError != null) {
                                    Text(pinError.orEmpty(), fontSize = 12.sp, color = NexusColors.RoseAlert)
                                }
                                Button(
                                    onClick = {
                                        if (pinDraft.length < 6) {
                                            pinError = "PIN Darurat minimal 6 digit angka."
                                        } else {
                                            pinError = null
                                            onUpdateEmergencyPin(selectedDevice.id, pinDraft)
                                            pinDraft = ""
                                        }
                                    },
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(14.dp),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = NexusColors.CyanAccent,
                                        contentColor = NexusColors.CanvasDeep
                                    )
                                ) {
                                    Text("Simpan & Sinkronkan PIN Darurat", fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }

                item {
                    GlassCard(modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text("Kunci Sesi Aplikasi", fontWeight = FontWeight.SemiBold, color = NexusColors.TextPrimary)
                            Text("Kunci aplikasi ini agar memerlukan nama pengguna & kata sandi kembali saat dibuka.", fontSize = 12.sp, color = NexusColors.TextMuted)
                            OutlinedButton(onClick = onLogout, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp)) {
                                Text("Keluar & Kunci Aplikasi")
                            }
                        }
                    }
                }
            }

            if (activeTab == "app") {
                item {
                    GlassCard(modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Icon(Icons.Rounded.SystemUpdate, contentDescription = null, tint = NexusColors.EmeraldOk)
                                Text(
                                    text = if (updateState.available != null) {
                                        "Pembaruan tersedia: v${updateState.available.versionName}"
                                    } else {
                                        "Versi terpasang: v${BuildConfig.VERSION_NAME} (Build ${BuildConfig.VERSION_CODE})"
                                    },
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = NexusColors.TextPrimary
                                )
                            }
                            if (!updateState.statusText.isNullOrBlank()) {
                                Text(updateState.statusText, fontSize = 11.sp, color = NexusColors.TextMuted)
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(
                                    onClick = onCheckForUpdates,
                                    enabled = !updateState.checking && updateState.downloadingProgress == null,
                                    modifier = Modifier.weight(1f),
                                    shape = RoundedCornerShape(12.dp)
                                ) {
                                    Text(if (updateState.checking) "Memeriksa..." else "Cek Pembaruan", fontSize = 12.sp)
                                }
                                if (updateState.available != null) {
                                    Button(
                                        onClick = {
                                            if (updateState.needsInstallPermission) {
                                                onOpenInstallPermission()
                                            } else {
                                                onInstallUpdate()
                                            }
                                        },
                                        enabled = updateState.downloadingProgress == null,
                                        modifier = Modifier.weight(1f),
                                        shape = RoundedCornerShape(12.dp),
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = NexusColors.EmeraldOk,
                                            contentColor = NexusColors.CanvasDeep
                                        )
                                    ) {
                                        Text(
                                            text = when {
                                                updateState.needsInstallPermission -> "Izinkan Instal"
                                                updateState.downloadingProgress != null -> "${updateState.downloadingProgress}%"
                                                else -> "Lihat & Perbarui"
                                            },
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            item {
                Box(modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp), contentAlignment = Alignment.Center) {
                    Text(
                        text = "GHOSTECK REMOTE · Distrax · v${BuildConfig.VERSION_NAME} (Build ${BuildConfig.VERSION_CODE})",
                        fontSize = 11.sp,
                        color = NexusColors.TextMuted
                    )
                }
            }
        }
    }
}

@Composable
private fun GlassSliderControl(
    label: String,
    valueText: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    isPureClear: Boolean,
    onChange: (Float) -> Unit
) {
    val isManga = LocalGlassConfig.current.backgroundStyle.isMangaPaper
    Column {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(label, fontSize = 12.sp, color = NexusColors.TextPrimary)
            Text(valueText, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = NexusColors.CyanAccent)
        }
        Slider(
            value = value.coerceIn(range.start, range.endInclusive),
            onValueChange = onChange,
            valueRange = range,
            colors = SliderDefaults.colors(
                thumbColor = when {
                    isManga -> Color(0xFF111111)
                    isPureClear -> Color.White
                    else -> NexusColors.CyanAccent
                },
                activeTrackColor = when {
                    isManga -> Color(0xFF111111)
                    isPureClear -> Color.White.copy(alpha = 0.85f)
                    else -> NexusColors.CyanAccent
                },
                inactiveTrackColor = if (isManga) Color(0x33111111) else Color.White.copy(alpha = 0.18f)
            )
        )
    }
}
