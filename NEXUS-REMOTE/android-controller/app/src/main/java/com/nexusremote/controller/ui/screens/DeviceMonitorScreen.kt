@file:OptIn(ExperimentalLayoutApi::class)

package com.nexusremote.controller.ui.screens

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AddLocationAlt
import androidx.compose.material.icons.rounded.Analytics
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Directions
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.Map
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.NearMe
import androidx.compose.material.icons.rounded.Radar
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Smartphone
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.nexusremote.controller.BuildConfig
import com.nexusremote.controller.data.model.DeviceLocationInfo
import com.nexusremote.controller.data.model.DeviceTelemetry
import com.nexusremote.controller.data.model.GeofenceZone
import com.nexusremote.controller.data.model.LocationHistoryPoint
import com.nexusremote.controller.data.model.NexusIdText
import com.nexusremote.controller.data.model.TelemetryHistoryPoint
import com.nexusremote.controller.location.ControllerLocationSnapshot
import com.nexusremote.controller.location.ControllerLocationTracker
import com.nexusremote.controller.location.TargetDistanceMetrics
import com.nexusremote.controller.ui.components.GlassSubNavBar
import com.nexusremote.controller.ui.components.NativeInteractiveGpsMap
import com.nexusremote.controller.ui.components.SubPanelTab
import com.nexusremote.controller.ui.theme.GlassCard
import com.nexusremote.controller.ui.theme.LocalGlassConfig
import com.nexusremote.controller.ui.theme.NexusColors
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DeviceMonitorScreen(
    device: DeviceTelemetry?,
    wsConnected: Boolean,
    isRefreshing: Boolean,
    reconnectingDeviceId: String? = null,
    onRefreshTelemetry: (deviceId: String, showToast: Boolean) -> Unit,
    onUpdateConfig: ((com.nexusremote.controller.ui.theme.NexusGlassConfig) -> com.nexusremote.controller.ui.theme.NexusGlassConfig) -> Unit,
    onReconnectDevice: (deviceId: String) -> Unit = {},
    onRequestGpsLocation: (deviceId: String) -> Unit = {},
    onOpenLocationSettings: (deviceId: String) -> Unit = {},
    onCreateGeofence: (
        deviceId: String,
        name: String,
        latitude: Double,
        longitude: Double,
        radiusMeters: Int,
        alertOnEnter: Boolean,
        alertOnExit: Boolean
    ) -> Unit = { _, _, _, _, _, _, _ -> },
    onToggleGeofence: (deviceId: String, fenceId: String, enabled: Boolean) -> Unit = { _, _, _ -> },
    onDeleteGeofence: (deviceId: String, fenceId: String) -> Unit = { _, _ -> }
) {
    val cfg = LocalGlassConfig.current
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var activePanel by remember { mutableStateOf("overview") }
    var showCreateGeofenceDialog by remember { mutableStateOf(false) }

    val locationTracker = remember(context) { ControllerLocationTracker(context) }
    var myLocation by remember { mutableStateOf(locationTracker.getCurrentSnapshot()) }
    var requestedLocationPermOnce by remember { mutableStateOf(false) }

    val locationPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { _ ->
        myLocation = locationTracker.getCurrentSnapshot()
        if (locationTracker.hasLocationPermission()) {
            locationTracker.startTracking { snap -> myLocation = snap }
        }
    }

    val gpsTabActive = activePanel == "gps" || activePanel == "all"
    LaunchedEffect(gpsTabActive) {
        if (gpsTabActive && !locationTracker.hasLocationPermission() && !requestedLocationPermOnce) {
            requestedLocationPermOnce = true
            locationPermissionLauncher.launch(
                arrayOf(
                    Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.ACCESS_COARSE_LOCATION
                )
            )
        }
    }

    DisposableEffect(gpsTabActive, lifecycleOwner) {
        if (gpsTabActive) {
            if (locationTracker.hasLocationPermission()) {
                locationTracker.startTracking { snap -> myLocation = snap }
            } else {
                myLocation = locationTracker.getCurrentSnapshot()
            }
        }
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME && gpsTabActive) {
                if (locationTracker.hasLocationPermission()) {
                    locationTracker.startTracking { snap -> myLocation = snap }
                } else {
                    myLocation = locationTracker.getCurrentSnapshot()
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            locationTracker.stopTracking()
        }
    }

    if (device == null) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text("Pilih perangkat target terlebih dahulu.", color = NexusColors.TextMuted)
        }
        return
    }

    LaunchedEffect(device.id, device.online, cfg.autoRefreshEnabled, cfg.autoRefreshIntervalSec) {
        if (!cfg.autoRefreshEnabled || !device.online) return@LaunchedEffect
        while (isActive) {
            delay(cfg.autoRefreshIntervalSec * 1000L)
            if (device.online) {
                onRefreshTelemetry(device.id, false)
            }
        }
    }

    val history = device.monitoringHistory.takeLast(cfg.monitoringRetentionCap.coerceIn(10, 60))
    val storagePct = if (device.storageTotalGb > 0) {
        ((device.storageUsedGb / device.storageTotalGb) * 100.0).coerceIn(0.0, 100.0)
    } else 0.0
    val ramPct = if (device.ramTotalMb > 0) {
        ((device.ramUsedMb * 100f) / device.ramTotalMb).coerceIn(0f, 100f)
    } else 0f

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val compact = maxWidth < 360.dp
        val sidePad = if (compact) 12.dp else 16.dp

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = sidePad, end = sidePad, top = 8.dp, bottom = 136.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
        item {
            GlassSubNavBar(
                tabs = listOf(
                    SubPanelTab("overview", "Ringkasan & Baterai"),
                    SubPanelTab("usage", "Penggunaan"),
                    SubPanelTab("memory", "RAM & Storage"),
                    SubPanelTab("network", "Jaringan & Layanan"),
                    SubPanelTab("gps", "Lokasi & Geofence"),
                    SubPanelTab("all", "Semua")
                ),
                selectedKey = activePanel,
                onSelect = { activePanel = it }
            )
        }

        // Kontrol Live Monitoring selalu tampil di atas sebagai ringkasan kontrol
        item {
            GlassCard(modifier = Modifier.fillMaxWidth(), accent = cfg.backgroundStyle.primaryGlow) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Monitor Perangkat — ${device.name}", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = NexusColors.TextPrimary)
                            Text(
                                text = "Sinkron terakhir: ${device.lastSyncAt ?: "Menunggu data Agen"}",
                                fontSize = 11.sp,
                                color = NexusColors.TextMuted
                            )
                        }
                        Box(
                            modifier = Modifier
                                .background(
                                    if (device.online && wsConnected) NexusColors.EmeraldOk.copy(alpha = 0.16f) else NexusColors.AmberWarn.copy(alpha = 0.16f),
                                    RoundedCornerShape(999.dp)
                                )
                                .border(
                                    1.dp,
                                    if (device.online && wsConnected) NexusColors.EmeraldOk.copy(alpha = 0.45f) else NexusColors.AmberWarn.copy(alpha = 0.45f),
                                    RoundedCornerShape(999.dp)
                                )
                                .padding(horizontal = 10.dp, vertical = 4.dp)
                        ) {
                            Text(
                                text = if (device.online && wsConnected) "Live Aktif" else "Agen Terputus",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = if (device.online && wsConnected) NexusColors.EmeraldOk else NexusColors.AmberWarn
                            )
                        }
                    }

                    if (!device.online) {
                        val isReconnecting = reconnectingDeviceId == device.id
                        Text(
                            text = "Perangkat sedang luring (offline). Menampilkan data telemetri terakhir yang tersimpan di server.",
                            fontSize = 12.sp,
                            color = NexusColors.AmberWarn
                        )
                        Button(
                            onClick = { onReconnectDevice(device.id) },
                            enabled = !isReconnecting,
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = NexusColors.AmberWarn,
                                contentColor = NexusColors.CanvasDeep
                            )
                        ) {
                            if (isReconnecting) {
                                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = NexusColors.CanvasDeep)
                            } else {
                                Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                            }
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = if (isReconnecting) "Menghubungkan Kembali..." else "Hubungkan Kembali",
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.sp
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text("Pembaruan Otomatis Hemat Baterai", fontSize = 13.sp, fontWeight = FontWeight.Medium, color = NexusColors.TextPrimary)
                            Text("Interval aktif: setiap ${cfg.autoRefreshIntervalSec} detik", fontSize = 11.sp, color = NexusColors.TextMuted)
                        }
                        Switch(
                            checked = cfg.autoRefreshEnabled,
                            onCheckedChange = { enabled ->
                                onUpdateConfig { it.copy(autoRefreshEnabled = enabled) }
                            }
                        )
                    }

                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf(10, 20, 30).forEach { sec ->
                            FilterChip(
                                selected = cfg.autoRefreshIntervalSec == sec,
                                onClick = { onUpdateConfig { it.copy(autoRefreshIntervalSec = sec) } },
                                label = { Text("${sec}d", maxLines = 1) }
                            )
                        }
                        Button(
                            onClick = { onRefreshTelemetry(device.id, true) },
                            enabled = device.online && !isRefreshing,
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = NexusColors.CyanAccent,
                                contentColor = NexusColors.CanvasDeep
                            )
                        ) {
                            if (isRefreshing) {
                                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = NexusColors.CanvasDeep)
                            } else {
                                Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                            }
                            Spacer(Modifier.width(5.dp))
                            Text("Segarkan", fontWeight = FontWeight.Bold, fontSize = 12.sp, maxLines = 1)
                        }
                    }
                }
            }
        }

        if (activePanel == "overview" || activePanel == "all") {
            item {
                MonitorSectionCard(title = "Info Perangkat", icon = Icons.Rounded.Smartphone, accent = NexusColors.BlueAccent) {
                    MonitorKeyValue("Nama Perangkat", device.name)
                    MonitorKeyValue("Pabrikan & Model", "${device.manufacturer} ${device.model}")
                    MonitorKeyValue("Versi Android & SDK", "Android ${device.androidVersion} (API ${device.sdkVersion})")
                    MonitorKeyValue("Waktu Aktif (Uptime)", formatUptime(device.uptimeMs))
                    MonitorKeyValue("Versi Aplikasi Agen", device.agentVersion)
                    MonitorKeyValue("ID Perangkat", device.id)
                }
            }

            item {
                MonitorSectionCard(title = "Monitor Baterai", icon = Icons.Rounded.BatteryChargingFull, accent = NexusColors.EmeraldOk) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.Bottom
                    ) {
                        Text("${device.batteryLevel}%", fontSize = 28.sp, fontWeight = FontWeight.Bold, color = NexusColors.EmeraldOk)
                        Text(
                            text = if (device.isCharging) "Sedang Mengisi (${device.chargingSource})" else "Tidak Mengisi",
                            fontSize = 12.sp,
                            color = NexusColors.TextPrimary
                        )
                    }
                    LinearProgressIndicator(
                        progress = { (device.batteryLevel / 100f).coerceIn(0f, 1f) },
                        modifier = Modifier.fillMaxWidth().height(8.dp),
                        color = NexusColors.EmeraldOk,
                        trackColor = Color(0x28FFFFFF)
                    )
                    MonitorKeyValue("Kesehatan Baterai", device.batteryHealth)
                    MonitorKeyValue("Suhu Baterai", device.batteryTempC?.let { "$it °C" } ?: "Tidak tersedia")
                    MonitorKeyValue("Sumber Pengisian", device.chargingSource)

                    if (history.size >= 2) {
                        Spacer(Modifier.height(4.dp))
                        Text("Riwayat Baterai (${history.size} titik)", fontSize = 11.sp, color = NexusColors.TextMuted)
                        SparklineChart(
                            values = history.map { it.batteryLevel.toFloat() },
                            maxValue = 100f,
                            lineColor = NexusColors.EmeraldOk
                        )
                    }
                }
            }
        }

        if (activePanel == "memory" || activePanel == "all") {
            item {
                MonitorSectionCard(title = "Monitor Penyimpanan", icon = Icons.Rounded.Storage, accent = NexusColors.CyanAccent) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.Bottom
                    ) {
                        Text(
                            text = "${String.format(Locale.US, "%.1f", device.storageUsedGb)} / ${String.format(Locale.US, "%.1f", device.storageTotalGb)} GB",
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold,
                            color = NexusColors.CyanAccent
                        )
                        Text("${storagePct.toInt()}% Terpakai", fontSize = 12.sp, color = NexusColors.TextPrimary)
                    }
                    LinearProgressIndicator(
                        progress = { (storagePct / 100.0).toFloat().coerceIn(0f, 1f) },
                        modifier = Modifier.fillMaxWidth().height(8.dp),
                        color = NexusColors.CyanAccent,
                        trackColor = Color(0x28FFFFFF)
                    )
                    MonitorKeyValue("Ruang Tersedia", "${String.format(Locale.US, "%.1f", device.storageAvailableGb)} GB")
                    if (history.size >= 2) {
                        Spacer(Modifier.height(4.dp))
                        Text("Tren Penggunaan Penyimpanan", fontSize = 11.sp, color = NexusColors.TextMuted)
                        SparklineChart(
                            values = history.map { pt ->
                                if (pt.storageTotalGb > 0) ((pt.storageUsedGb / pt.storageTotalGb) * 100.0).toFloat() else 0f
                            },
                            maxValue = 100f,
                            lineColor = NexusColors.CyanAccent
                        )
                    }
                }
            }

            item {
                MonitorSectionCard(title = "Monitor Memori (RAM)", icon = Icons.Rounded.Memory, accent = NexusColors.VioletAccent) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.Bottom
                    ) {
                        Text(
                            text = "${device.ramUsedMb} / ${device.ramTotalMb} MB",
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold,
                            color = NexusColors.VioletAccent
                        )
                        Text("${ramPct.toInt()}% Estimasi Terpakai", fontSize = 12.sp, color = NexusColors.TextPrimary)
                    }
                    LinearProgressIndicator(
                        progress = { (ramPct / 100f).coerceIn(0f, 1f) },
                        modifier = Modifier.fillMaxWidth().height(8.dp),
                        color = NexusColors.VioletAccent,
                        trackColor = Color(0x28FFFFFF)
                    )
                    MonitorKeyValue("RAM Tersedia", "${device.ramAvailableMb} MB")
                    Text(
                        text = "Info: Data memori diambil dari ActivityManager.MemoryInfo Android yang tersedia untuk aplikasi.",
                        fontSize = 11.sp,
                        color = NexusColors.TextMuted
                    )
                    if (history.size >= 2) {
                        Spacer(Modifier.height(4.dp))
                        Text("Riwayat Penggunaan RAM", fontSize = 11.sp, color = NexusColors.TextMuted)
                        SparklineChart(
                            values = history.map { pt ->
                                if (pt.ramTotalMb > 0) ((pt.ramUsedMb * 100f) / pt.ramTotalMb) else 0f
                            },
                            maxValue = 100f,
                            lineColor = NexusColors.VioletAccent
                        )
                    }
                }
            }
        }

        if (activePanel == "network" || activePanel == "all") {
            item {
                MonitorSectionCard(title = "Monitor Jaringan", icon = Icons.Rounded.Wifi, accent = NexusColors.CyanAccent) {
                    MonitorKeyValue("Status Koneksi", if (device.online) "Online (Terhubung)" else "Offline (Terputus)")
                    MonitorKeyValue("Ketersediaan Internet", if (device.networkAvailable) "Tersedia" else "Tidak Tersedia")
                    MonitorKeyValue("Wi-Fi", if (device.wifiConnected) "Terhubung" else "Terputus")
                    MonitorKeyValue("Data Seluler", if (device.mobileDataActive) "Aktif" else "Tidak Aktif")
                    MonitorKeyValue("Jenis Jaringan", NexusIdText.networkTypeLabel(device.networkType))
                    MonitorKeyValue(
                        "Kekuatan Sinyal",
                        device.signalStrengthLevel?.let { "$it / 4 bar" } ?: "Tidak tersedia oleh sistem"
                    )
                    MonitorKeyValue("Koneksi Terakhir", device.lastConnectedAt ?: "-")
                    MonitorKeyValue("Sinkronisasi Terakhir", device.lastSyncAt ?: "-")
                }
            }

            item {
                MonitorSectionCard(title = "Status Layanan & Keamanan", icon = Icons.Rounded.Shield, accent = NexusColors.EmeraldOk) {
                    ServiceStatusRow("Layanan Latar Agen", device.online)
                    ServiceStatusRow("Izin Aksesibilitas", device.hasAccessibilityPermission)
                    ServiceStatusRow("Admin Perangkat", device.hasAdminPermission)
                    ServiceStatusRow("Pengunci Aplikasi Aktif", device.appLockerActive)
                    MonitorKeyValue("Mode Penegakan", NexusIdText.lockModeLabel(device.enforcementMode))
                    MonitorKeyValue("Aplikasi Aktif Saat Ini", device.activeForegroundApp ?: "Layar Utama")
                    MonitorKeyValue("Heartbeat Terakhir", device.lastHeartbeatAt ?: "-")
                    if (!device.accessibilityStatusReason.isNullOrBlank()) {
                        Text(
                            text = device.accessibilityStatusReason,
                            fontSize = 11.sp,
                            color = if (device.appLockerActive) NexusColors.TextMuted else NexusColors.RoseAlert
                        )
                    }
                }
            }

            item {
                MonitorSectionCard(title = "Riwayat Koneksi & Retensi", icon = Icons.Rounded.Refresh, accent = NexusColors.BlueAccent) {
                    Text(
                        text = "Linimasa Koneksi (${history.size} rekaman terakhir):",
                        fontSize = 12.sp,
                        color = NexusColors.TextPrimary
                    )
                    if (history.isEmpty()) {
                        Text("Belum ada titik riwayat tersimpan.", fontSize = 11.sp, color = NexusColors.TextMuted)
                    } else {
                        ConnectionTimelineBar(history)
                    }
                    Text("Batas Riwayat Ditampilkan", fontSize = 12.sp, color = NexusColors.TextMuted)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(15, 30, 60).forEach { cap ->
                            FilterChip(
                                selected = cfg.monitoringRetentionCap == cap,
                                onClick = { onUpdateConfig { it.copy(monitoringRetentionCap = cap) } },
                                label = { Text("$cap titik") }
                            )
                        }
                    }
                }
            }
        }

        if (activePanel == "gps" || activePanel == "all") {
            item {
                val loc = device.location
                val distanceMetrics: TargetDistanceMetrics? = remember(loc, myLocation) {
                    val myLat = myLocation.latitude
                    val myLng = myLocation.longitude
                    if (loc != null && myLat != null && myLng != null) {
                        ControllerLocationTracker.calculateDistanceMetrics(
                            myLat = myLat,
                            myLng = myLng,
                            targetLat = loc.latitude,
                            targetLng = loc.longitude
                        )
                    } else {
                        null
                    }
                }

                MonitorSectionCard(title = "Peta & Lokasi GPS Real-Time", icon = Icons.Rounded.LocationOn, accent = NexusColors.CyanAccent) {
                    ServiceStatusRow("Izin Lokasi Target", device.hasLocationPermission)
                    ServiceStatusRow("Lokasi Latar Belakang", device.hasBackgroundLocationPermission)
                    ServiceStatusRow("Sensor GPS Target", device.gpsEnabled)
                    ServiceStatusRow("Lokasi HP Saya (Pengendali)", myLocation.hasPermission && myLocation.providerEnabled)

                    if (distanceMetrics != null) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(NexusColors.CyanAccent.copy(alpha = 0.16f), RoundedCornerShape(14.dp))
                                .border(1.dp, NexusColors.CyanAccent.copy(alpha = 0.55f), RoundedCornerShape(14.dp))
                                .padding(horizontal = 12.dp, vertical = 10.dp)
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                Text(
                                    text = "Jarak Anda ke ${device.name}: ${distanceMetrics.formattedDistance}",
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = NexusColors.CyanAccent
                                )
                                Text(
                                    text = "Arah ${distanceMetrics.compassLabel} (${distanceMetrics.bearingDegrees.roundToInt()}°) · Akurasi Anda ±${myLocation.accuracyMeters?.roundToInt() ?: "-"} m · Target ±${loc?.accuracyMeters?.roundToInt() ?: "-"} m",
                                    fontSize = 11.sp,
                                    color = NexusColors.TextPrimary
                                )
                            }
                        }
                    } else if (!myLocation.hasPermission) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(Color(0x22F59E0B), RoundedCornerShape(14.dp))
                                .border(1.dp, NexusColors.AmberWarn.copy(alpha = 0.45f), RoundedCornerShape(14.dp))
                                .padding(horizontal = 12.dp, vertical = 10.dp)
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(
                                    text = "Aktifkan izin lokasi di HP Anda agar jarak akurat antara Anda dan HP Target tampil di peta.",
                                    fontSize = 11.sp,
                                    color = NexusColors.AmberWarn
                                )
                                Button(
                                    onClick = {
                                        locationPermissionLauncher.launch(
                                            arrayOf(
                                                Manifest.permission.ACCESS_FINE_LOCATION,
                                                Manifest.permission.ACCESS_COARSE_LOCATION
                                            )
                                        )
                                    },
                                    shape = RoundedCornerShape(10.dp),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = NexusColors.AmberWarn,
                                        contentColor = NexusColors.CanvasDeep
                                    )
                                ) {
                                    Icon(Icons.Rounded.NearMe, contentDescription = null, modifier = Modifier.size(15.dp))
                                    Spacer(Modifier.width(5.dp))
                                    Text("Aktifkan Lokasi Saya", fontWeight = FontWeight.Bold, fontSize = 11.sp)
                                }
                            }
                        }
                    } else if (!myLocation.providerEnabled) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(Color(0x22F59E0B), RoundedCornerShape(14.dp))
                                .border(1.dp, NexusColors.AmberWarn.copy(alpha = 0.45f), RoundedCornerShape(14.dp))
                                .padding(horizontal = 12.dp, vertical = 10.dp)
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(
                                    text = "GPS di HP Anda sedang nonaktif. Aktifkan lokasi agar jarak ke HP Target dapat dihitung.",
                                    fontSize = 11.sp,
                                    color = NexusColors.AmberWarn
                                )
                                Button(
                                    onClick = {
                                        runCatching {
                                            context.startActivity(Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS))
                                        }
                                    },
                                    shape = RoundedCornerShape(10.dp),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = NexusColors.AmberWarn,
                                        contentColor = NexusColors.CanvasDeep
                                    )
                                ) {
                                    Icon(Icons.Rounded.Settings, contentDescription = null, modifier = Modifier.size(15.dp))
                                    Spacer(Modifier.width(5.dp))
                                    Text("Aktifkan GPS HP Saya", fontWeight = FontWeight.Bold, fontSize = 11.sp)
                                }
                            }
                        }
                    } else if (myLocation.latitude == null) {
                        Text(
                            text = "Sedang mengunci posisi GPS HP Saya...",
                            fontSize = 11.sp,
                            color = NexusColors.TextMuted
                        )
                    } else if (loc == null) {
                        Text(
                            text = "Posisi HP Saya aktif (±${myLocation.accuracyMeters?.roundToInt() ?: "-"} m). Menunggu koordinat GPS HP Target...",
                            fontSize = 11.sp,
                            color = NexusColors.CyanAccent
                        )
                    }

                    NativeInteractiveGpsMap(
                        deviceName = device.name,
                        location = loc,
                        myLocation = myLocation,
                        distanceLabel = distanceMetrics?.formattedDistance,
                        history = device.locationHistory,
                        geofences = device.geofences
                    )

                    if (loc != null) {
                        MonitorKeyValue(
                            "Koordinat Target",
                            "${String.format(Locale.US, "%.6f", loc.latitude)}, ${String.format(Locale.US, "%.6f", loc.longitude)}"
                        )
                        MonitorKeyValue(
                            "Akurasi & Provider Target",
                            "${loc.accuracyMeters?.let { "${it.roundToInt()} m" } ?: "-"} · ${loc.provider.uppercase()}"
                        )
                        MonitorKeyValue(
                            "Kecepatan Target",
                            loc.speedMps?.let { "${String.format(Locale.US, "%.1f", it * 3.6)} km/j" } ?: "0.0 km/j"
                        )
                        MonitorKeyValue("Jejak Tersimpan", "${device.locationHistory.size} titik posisi")
                        MonitorKeyValue("Pembaruan Lokasi Target", loc.updatedAt.ifBlank { "-" })
                    } else {
                        Text(
                            text = "Koordinat GPS target belum tersedia. Pastikan izin lokasi Agen aktif dan tekan Segarkan GPS.",
                            fontSize = 12.sp,
                            color = NexusColors.AmberWarn
                        )
                    }

                    if (myLocation.latitude != null && myLocation.longitude != null) {
                        MonitorKeyValue(
                            "Koordinat HP Saya",
                            "${String.format(Locale.US, "%.6f", myLocation.latitude)}, ${String.format(Locale.US, "%.6f", myLocation.longitude)} (±${myLocation.accuracyMeters?.roundToInt() ?: "-"} m)"
                        )
                    }

                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = {
                                onRequestGpsLocation(device.id)
                                if (locationTracker.hasLocationPermission()) {
                                    locationTracker.requestSingleRefresh { snap -> myLocation = snap }
                                }
                            },
                            enabled = device.online,
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = NexusColors.CyanAccent,
                                contentColor = NexusColors.CanvasDeep
                            )
                        ) {
                            Icon(Icons.Rounded.MyLocation, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(5.dp))
                            Text("Segarkan GPS", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                        }

                        OutlinedButton(
                            onClick = {
                                if (!locationTracker.hasLocationPermission()) {
                                    locationPermissionLauncher.launch(
                                        arrayOf(
                                            Manifest.permission.ACCESS_FINE_LOCATION,
                                            Manifest.permission.ACCESS_COARSE_LOCATION
                                        )
                                    )
                                } else if (!locationTracker.isLocationEnabled()) {
                                    runCatching {
                                        context.startActivity(Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS))
                                    }
                                } else {
                                    locationTracker.requestSingleRefresh { snap -> myLocation = snap }
                                }
                            },
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(Icons.Rounded.NearMe, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(5.dp))
                            Text("Posisi Saya", fontSize = 12.sp)
                        }

                        if (loc != null && myLocation.latitude != null && myLocation.longitude != null) {
                            OutlinedButton(
                                onClick = {
                                    runCatching {
                                        val dirUri = Uri.parse(
                                            "https://www.google.com/maps/dir/?api=1&origin=${myLocation.latitude},${myLocation.longitude}&destination=${loc.latitude},${loc.longitude}&travelmode=driving"
                                        )
                                        context.startActivity(Intent(Intent.ACTION_VIEW, dirUri))
                                    }
                                },
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Icon(Icons.Rounded.Directions, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(5.dp))
                                Text("Rute ke Target", fontSize = 12.sp)
                            }
                        }

                        if (loc != null) {
                            OutlinedButton(
                                onClick = {
                                    runCatching {
                                        val label = Uri.encode(device.name)
                                        val geoUri = Uri.parse("geo:${loc.latitude},${loc.longitude}?q=${loc.latitude},${loc.longitude}($label)")
                                        context.startActivity(Intent(Intent.ACTION_VIEW, geoUri))
                                    }
                                },
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Icon(Icons.Rounded.Map, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(5.dp))
                                Text("Buka di Peta", fontSize = 12.sp)
                            }
                        }

                        OutlinedButton(
                            onClick = { onOpenLocationSettings(device.id) },
                            enabled = device.online,
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(Icons.Rounded.Settings, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(5.dp))
                            Text("Setelan Lokasi", fontSize = 12.sp)
                        }
                    }
                }
            }

            item {
                MonitorSectionCard(title = "Zona Geofencing (${device.geofences.size})", icon = Icons.Rounded.Radar, accent = NexusColors.EmeraldOk) {
                    Text(
                        text = "Terima peringatan otomatis saat perangkat target memasuki atau meninggalkan radius zona aman.",
                        fontSize = 11.sp,
                        color = NexusColors.TextMuted
                    )

                    Button(
                        onClick = { showCreateGeofenceDialog = true },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = NexusColors.EmeraldOk,
                            contentColor = NexusColors.CanvasDeep
                        )
                    ) {
                        Icon(Icons.Rounded.AddLocationAlt, contentDescription = null, modifier = Modifier.size(17.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Tambah Zona Geofence", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                    }

                    if (device.geofences.isEmpty()) {
                        Text(
                            text = "Belum ada zona geofence untuk perangkat ini.",
                            fontSize = 12.sp,
                            color = NexusColors.TextMuted
                        )
                    } else {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            device.geofences.forEach { fence ->
                                val loc = device.location
                                val distMeters = if (loc != null) {
                                    haversineMeters(loc.latitude, loc.longitude, fence.latitude, fence.longitude).roundToInt()
                                } else null
                                GeofenceZoneCard(
                                    fence = fence,
                                    distanceMeters = distMeters,
                                    onToggle = { enabled -> onToggleGeofence(device.id, fence.id, enabled) },
                                    onDelete = { onDeleteGeofence(device.id, fence.id) }
                                )
                            }
                        }
                    }
                }
            }

            item {
                var selectedHistoryDays by remember { mutableStateOf(1) }
                val filteredHistory = remember(device.locationHistory, selectedHistoryDays) {
                    val cutoffMs = System.currentTimeMillis() - (selectedHistoryDays * 24L * 60L * 60L * 1000L)
                    device.locationHistory.filter { pt ->
                        val ts = parseIsoMillis(pt.timestamp)
                        ts == null || ts >= cutoffMs
                    }
                }
                val totalDistanceKm = remember(filteredHistory) {
                    computeRouteDistanceKm(filteredHistory)
                }

                MonitorSectionCard(
                    title = "Riwayat Lokasi & Rute Harian",
                    icon = Icons.Rounded.Schedule,
                    accent = NexusColors.VioletAccent
                ) {
                    Text(
                        text = "Jejak pergerakan tersimpan otomatis hingga 7 hari (maks. 250 titik posisi).",
                        fontSize = 11.sp,
                        color = NexusColors.TextMuted
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf(1 to "1 Hari", 3 to "3 Hari", 7 to "7 Hari").forEach { (days, label) ->
                            val selected = selectedHistoryDays == days
                            if (selected) {
                                Button(
                                    onClick = { selectedHistoryDays = days },
                                    modifier = Modifier.weight(1f).height(38.dp),
                                    shape = RoundedCornerShape(10.dp),
                                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = NexusColors.VioletAccent,
                                        contentColor = Color.White
                                    )
                                ) {
                                    Text(label, fontSize = 11.5.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                                }
                            } else {
                                OutlinedButton(
                                    onClick = { selectedHistoryDays = days },
                                    modifier = Modifier.weight(1f).height(38.dp),
                                    shape = RoundedCornerShape(10.dp),
                                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp)
                                ) {
                                    Text(label, fontSize = 11.5.sp, maxLines = 1)
                                }
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .background(NexusColors.InnerSurface, RoundedCornerShape(12.dp))
                                .border(1.dp, Color(0x1EFFFFFF), RoundedCornerShape(12.dp))
                                .padding(horizontal = 12.dp, vertical = 8.dp)
                        ) {
                            Text("Total Titik", fontSize = 10.5.sp, color = NexusColors.TextMuted)
                            Text("${filteredHistory.size} posisi", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = NexusColors.TextPrimary)
                        }
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .background(NexusColors.InnerSurface, RoundedCornerShape(12.dp))
                                .border(1.dp, Color(0x1EFFFFFF), RoundedCornerShape(12.dp))
                                .padding(horizontal = 12.dp, vertical = 8.dp)
                        ) {
                            Text("Estimasi Jarak", fontSize = 10.5.sp, color = NexusColors.TextMuted)
                            Text(
                                "${String.format(Locale.US, "%.2f", totalDistanceKm)} km",
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold,
                                color = NexusColors.CyanAccent
                            )
                        }
                    }

                    if (filteredHistory.isEmpty()) {
                        Text(
                            text = "Belum ada riwayat rute pada rentang $selectedHistoryDays hari terakhir.",
                            fontSize = 12.sp,
                            color = NexusColors.TextMuted
                        )
                    } else {
                        val newestFirst = filteredHistory.asReversed().take(25)
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            newestFirst.forEachIndexed { idx, pt ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .background(NexusColors.InnerSurface, RoundedCornerShape(11.dp))
                                        .border(1.dp, Color(0x1AFFFFFF), RoundedCornerShape(11.dp))
                                        .padding(horizontal = 10.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(8.dp)
                                            .background(
                                                if (idx == 0) NexusColors.EmeraldOk else NexusColors.VioletAccent.copy(alpha = 0.8f),
                                                CircleShape
                                            )
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = formatShortTimestampId(pt.timestamp),
                                            fontSize = 11.5.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = NexusColors.TextPrimary
                                        )
                                        Text(
                                            text = "${String.format(Locale.US, "%.5f", pt.latitude)}, ${String.format(Locale.US, "%.5f", pt.longitude)} · ±${pt.accuracyMeters?.roundToInt() ?: "-"} m",
                                            fontSize = 10.5.sp,
                                            color = NexusColors.TextMuted
                                        )
                                    }
                                    TextButton(
                                        onClick = {
                                            runCatching {
                                                val uri = Uri.parse("geo:${pt.latitude},${pt.longitude}?q=${pt.latitude},${pt.longitude}(${Uri.encode(device.name)})")
                                                context.startActivity(Intent(Intent.ACTION_VIEW, uri))
                                            }
                                        },
                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                                    ) {
                                        Text("Peta", fontSize = 11.sp, color = NexusColors.CyanAccent)
                                    }
                                }
                            }
                            if (filteredHistory.size > 25) {
                                Text(
                                    text = "Menampilkan 25 titik terbaru dari ${filteredHistory.size} titik tersimpan.",
                                    fontSize = 10.5.sp,
                                    color = NexusColors.TextMuted
                                )
                            }
                        }
                    }
                }
            }
        }

        if (activePanel == "usage" || activePanel == "all") {
            item {
                val sortedDays = remember(device.usageDays) {
                    device.usageDays.sortedBy { it.date }.takeLast(7)
                }
                val todayRecord = sortedDays.lastOrNull()
                val yesterdayRecord = if (sortedDays.size >= 2) sortedDays[sortedDays.size - 2] else null
                val todayMinutes = todayRecord?.screenMinutes ?: 0
                val yesterdayMinutes = yesterdayRecord?.screenMinutes ?: 0
                val weeklyTotalMinutes = sortedDays.sumOf { it.screenMinutes }
                val deltaMinutes = todayMinutes - yesterdayMinutes
                val peakHour = remember(todayRecord) {
                    val hours = todayRecord?.hourlyMinutes.orEmpty()
                    if (hours.isEmpty()) null
                    else {
                        val maxIdx = hours.indices.maxByOrNull { hours[it] } ?: 0
                        if (hours[maxIdx] > 0) maxIdx to hours[maxIdx] else null
                    }
                }
                val maxDayMins = (sortedDays.maxOfOrNull { it.screenMinutes } ?: 1).coerceAtLeast(1)

                MonitorSectionCard(
                    title = "Laporan Penggunaan Harian & Mingguan",
                    icon = Icons.Rounded.Analytics,
                    accent = NexusColors.CyanAccent
                ) {
                    if (sortedDays.isEmpty()) {
                        Text(
                            text = "Data penggunaan layar belum tersedia dari HP Agen. Pastikan izin \"Akses Penggunaan\" (Usage Access) aktif untuk GHOSTECK di pengaturan HP target.",
                            fontSize = 12.sp,
                            color = NexusColors.AmberWarn
                        )
                    } else {
                        // Ringkasan Hari Ini vs Kemarin & Total 7 Hari
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .background(NexusColors.InnerSurface, RoundedCornerShape(12.dp))
                                    .border(1.dp, NexusColors.CyanAccent.copy(alpha = 0.35f), RoundedCornerShape(12.dp))
                                    .padding(10.dp)
                            ) {
                                Text("Hari Ini", fontSize = 10.5.sp, color = NexusColors.TextMuted)
                                Text(
                                    formatMinutesDuration(todayMinutes),
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = NexusColors.CyanAccent
                                )
                                Text(
                                    text = when {
                                        yesterdayRecord == null -> "Belum ada pembanding"
                                        deltaMinutes > 0 -> "+${formatMinutesDuration(deltaMinutes)} dari kemarin"
                                        deltaMinutes < 0 -> "-${formatMinutesDuration(-deltaMinutes)} dari kemarin"
                                        else -> "Sama dengan kemarin"
                                    },
                                    fontSize = 9.5.sp,
                                    color = if (deltaMinutes > 0) NexusColors.AmberWarn else NexusColors.EmeraldOk
                                )
                            }
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .background(NexusColors.InnerSurface, RoundedCornerShape(12.dp))
                                    .border(1.dp, Color(0x1EFFFFFF), RoundedCornerShape(12.dp))
                                    .padding(10.dp)
                            ) {
                                Text("Total 7 Hari", fontSize = 10.5.sp, color = NexusColors.TextMuted)
                                Text(
                                    formatMinutesDuration(weeklyTotalMinutes),
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = NexusColors.TextPrimary
                                )
                                Text(
                                    text = peakHour?.let { (hr, m) ->
                                        "Puncak: ${String.format(Locale.US, "%02d:00", hr)} (${m}m)"
                                    } ?: "Rata-rata ${formatMinutesDuration(weeklyTotalMinutes / sortedDays.size)}",
                                    fontSize = 9.5.sp,
                                    color = NexusColors.TextMuted
                                )
                            }
                        }

                        // Perbandingan Hari Ini vs Kemarin bar
                        if (yesterdayRecord != null) {
                            val pairMax = maxOf(todayMinutes, yesterdayMinutes, 1)
                            Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                                Text("Perbandingan Hari Ini vs Kemarin", fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold, color = NexusColors.TextPrimary)
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Text("Hari ini", fontSize = 10.5.sp, color = NexusColors.TextMuted, modifier = Modifier.width(54.dp))
                                    LinearProgressIndicator(
                                        progress = { (todayMinutes.toFloat() / pairMax).coerceIn(0f, 1f) },
                                        modifier = Modifier.weight(1f).height(8.dp),
                                        color = NexusColors.CyanAccent,
                                        trackColor = Color(0x28FFFFFF)
                                    )
                                    Text(formatMinutesDuration(todayMinutes), fontSize = 10.5.sp, color = NexusColors.TextPrimary, modifier = Modifier.width(52.dp))
                                }
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Text("Kemarin", fontSize = 10.5.sp, color = NexusColors.TextMuted, modifier = Modifier.width(54.dp))
                                    LinearProgressIndicator(
                                        progress = { (yesterdayMinutes.toFloat() / pairMax).coerceIn(0f, 1f) },
                                        modifier = Modifier.weight(1f).height(8.dp),
                                        color = NexusColors.VioletAccent,
                                        trackColor = Color(0x28FFFFFF)
                                    )
                                    Text(formatMinutesDuration(yesterdayMinutes), fontSize = 10.5.sp, color = NexusColors.TextMuted, modifier = Modifier.width(52.dp))
                                }
                            }
                        }

                        // Grafik Batang 7 Hari
                        Spacer(Modifier.height(2.dp))
                        Text("Grafik Waktu Layar (${sortedDays.size} Hari)", fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold, color = NexusColors.TextPrimary)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(104.dp)
                                .background(NexusColors.InnerSurface, RoundedCornerShape(12.dp))
                                .border(1.dp, Color(0x1EFFFFFF), RoundedCornerShape(12.dp))
                                .padding(horizontal = 8.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.Bottom
                        ) {
                            sortedDays.forEachIndexed { idx, rec ->
                                val ratio = (rec.screenMinutes.toFloat() / maxDayMins).coerceIn(0.06f, 1f)
                                val isToday = idx == sortedDays.lastIndex
                                Column(
                                    modifier = Modifier.weight(1f),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.Bottom
                                ) {
                                    Text(
                                        text = "${rec.screenMinutes}m",
                                        fontSize = 9.sp,
                                        color = if (isToday) NexusColors.CyanAccent else NexusColors.TextMuted,
                                        maxLines = 1
                                    )
                                    Spacer(Modifier.height(4.dp))
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth(0.72f)
                                            .height((56f * ratio).dp)
                                            .background(
                                                if (isToday) NexusColors.CyanAccent else NexusColors.BlueAccent.copy(alpha = 0.65f),
                                                RoundedCornerShape(topStart = 6.dp, topEnd = 6.dp)
                                            )
                                    )
                                    Spacer(Modifier.height(4.dp))
                                    Text(
                                        text = rec.date.takeLast(5),
                                        fontSize = 8.5.sp,
                                        color = NexusColors.TextMuted,
                                        maxLines = 1
                                    )
                                }
                            }
                        }

                        // Aplikasi Paling Sering Dipakai (Hari Ini)
                        val topApps = todayRecord?.topApps.orEmpty()
                        if (topApps.isNotEmpty()) {
                            val maxAppMins = (topApps.maxOfOrNull { it.minutes } ?: 1).coerceAtLeast(1)
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier.padding(top = 4.dp)
                            ) {
                                Icon(Icons.Rounded.Apps, contentDescription = null, tint = NexusColors.EmeraldOk, modifier = Modifier.size(16.dp))
                                Text("Aplikasi Paling Sering Dipakai", fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold, color = NexusColors.TextPrimary)
                            }
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                topApps.take(8).forEach { app ->
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .background(NexusColors.InnerSurface, RoundedCornerShape(10.dp))
                                            .padding(horizontal = 10.dp, vertical = 7.dp),
                                        verticalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Text(
                                                text = app.name,
                                                fontSize = 11.5.sp,
                                                fontWeight = FontWeight.Medium,
                                                color = NexusColors.TextPrimary,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.weight(1f)
                                            )
                                            Spacer(Modifier.width(8.dp))
                                            Text(
                                                text = formatMinutesDuration(app.minutes),
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = NexusColors.EmeraldOk
                                            )
                                        }
                                        LinearProgressIndicator(
                                            progress = { (app.minutes.toFloat() / maxAppMins).coerceIn(0f, 1f) },
                                            modifier = Modifier.fillMaxWidth().height(5.dp),
                                            color = NexusColors.EmeraldOk,
                                            trackColor = Color(0x22FFFFFF)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        item {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(vertical = 8.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "GHOSTECK REMOTE · Distrax · v${BuildConfig.VERSION_NAME} (Build ${BuildConfig.VERSION_CODE})",
                    fontSize = 11.sp,
                    color = NexusColors.TextMuted
                )
            }
        }
    }
    }

    if (showCreateGeofenceDialog) {
        CreateGeofenceDialog(
            initialLat = device.location?.latitude,
            initialLng = device.location?.longitude,
            onDismiss = { showCreateGeofenceDialog = false },
            onConfirm = { name, lat, lng, radius, onEnter, onExit ->
                showCreateGeofenceDialog = false
                onCreateGeofence(device.id, name, lat, lng, radius, onEnter, onExit)
            }
        )
    }
}

@Composable
private fun MonitorSectionCard(
    title: String,
    icon: ImageVector,
    accent: Color,
    content: @Composable () -> Unit
) {
    GlassCard(modifier = Modifier.fillMaxWidth(), accent = accent) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(
                    modifier = Modifier
                        .size(30.dp)
                        .background(accent.copy(alpha = 0.18f), RoundedCornerShape(9.dp))
                        .border(1.dp, accent.copy(alpha = 0.45f), RoundedCornerShape(9.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(17.dp))
                }
                Text(title, fontSize = 15.sp, fontWeight = FontWeight.Bold, color = NexusColors.TextPrimary)
            }
            content()
        }
    }
}

@Composable
private fun MonitorKeyValue(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, fontSize = 12.sp, color = NexusColors.TextMuted)
        Text(value, fontSize = 12.sp, fontWeight = FontWeight.Medium, color = NexusColors.TextPrimary)
    }
}

@Composable
private fun ServiceStatusRow(label: String, active: Boolean) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, fontSize = 12.sp, color = NexusColors.TextMuted)
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            Icon(
                imageVector = if (active) Icons.Rounded.CheckCircle else Icons.Rounded.Warning,
                contentDescription = null,
                tint = if (active) NexusColors.EmeraldOk else NexusColors.AmberWarn,
                modifier = Modifier.size(14.dp)
            )
            Text(
                text = if (active) "Aktif" else "Nonaktif",
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                color = if (active) NexusColors.EmeraldOk else NexusColors.AmberWarn
            )
        }
    }
}

@Composable
private fun SparklineChart(
    values: List<Float>,
    maxValue: Float,
    lineColor: Color
) {
    Canvas(
        modifier = Modifier
            .fillMaxWidth()
            .height(68.dp)
            .background(NexusColors.InnerSurface, RoundedCornerShape(12.dp))
            .border(1.dp, Color(0x1EFFFFFF), RoundedCornerShape(12.dp))
            .padding(horizontal = 10.dp, vertical = 8.dp)
    ) {
        if (values.size < 2) return@Canvas
        val path = Path()
        val safeMax = maxValue.coerceAtLeast(1f)
        val stepX = size.width / (values.size - 1).coerceAtLeast(1)

        values.forEachIndexed { idx, value ->
            val x = idx * stepX
            val normalized = (value / safeMax).coerceIn(0f, 1f)
            val y = size.height - (normalized * size.height)
            if (idx == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }

        drawPath(
            path = path,
            brush = Brush.horizontalGradient(listOf(lineColor.copy(alpha = 0.7f), lineColor)),
            style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round)
        )

        val lastVal = values.last()
        val lastY = size.height - ((lastVal / safeMax).coerceIn(0f, 1f) * size.height)
        drawCircle(color = lineColor, radius = 4.dp.toPx(), center = Offset(size.width, lastY))
    }
}

@Composable
private fun ConnectionTimelineBar(history: List<TelemetryHistoryPoint>) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(14.dp)
            .background(NexusColors.InnerSurface, RoundedCornerShape(999.dp))
            .padding(horizontal = 4.dp, vertical = 3.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        history.forEach { point ->
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(8.dp)
                    .background(
                        if (point.online) NexusColors.EmeraldOk else NexusColors.RoseAlert.copy(alpha = 0.75f),
                        CircleShape
                    )
            )
        }
    }
}


@Composable
private fun GeofenceZoneCard(
    fence: GeofenceZone,
    distanceMeters: Int?,
    onToggle: (Boolean) -> Unit,
    onDelete: () -> Unit
) {
    val statusColor = when {
        !fence.enabled -> NexusColors.TextMuted
        fence.lastStatus == "INSIDE" -> NexusColors.EmeraldOk
        fence.lastStatus == "OUTSIDE" -> NexusColors.CyanAccent
        else -> NexusColors.AmberWarn
    }
    val statusLabel = when {
        !fence.enabled -> "Nonaktif"
        fence.lastStatus == "INSIDE" -> "Di Dalam Zona"
        fence.lastStatus == "OUTSIDE" -> "Di Luar Zona"
        else -> "Menunggu GPS"
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(NexusColors.InnerSurface, RoundedCornerShape(12.dp))
            .border(1.dp, statusColor.copy(alpha = 0.35f), RoundedCornerShape(12.dp))
            .padding(horizontal = 12.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = fence.name,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    color = NexusColors.TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Box(
                    modifier = Modifier
                        .background(statusColor.copy(alpha = 0.16f), RoundedCornerShape(8.dp))
                        .padding(horizontal = 6.dp, vertical = 2.dp)
                ) {
                    Text(statusLabel, fontSize = 10.sp, fontWeight = FontWeight.SemiBold, color = statusColor)
                }
            }
            Text(
                text = "Radius ${fence.radiusMeters} m · ${String.format(Locale.US, "%.5f", fence.latitude)}, ${String.format(Locale.US, "%.5f", fence.longitude)}",
                fontSize = 11.sp,
                color = NexusColors.TextMuted
            )
            val distText = distanceMeters?.let { "Jarak saat ini: $it m · " } ?: ""
            val alertMode = listOfNotNull(
                if (fence.alertOnEnter) "Masuk" else null,
                if (fence.alertOnExit) "Keluar" else null
            ).joinToString(" & ").ifBlank { "Tanpa Notifikasi" }
            Text(
                text = "${distText}Peringatan: $alertMode",
                fontSize = 10.sp,
                color = NexusColors.TextMuted
            )
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Switch(checked = fence.enabled, onCheckedChange = onToggle)
            IconButton(onClick = onDelete) {
                Icon(Icons.Rounded.Delete, contentDescription = "Hapus zona", tint = NexusColors.RoseAlert)
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CreateGeofenceDialog(
    initialLat: Double?,
    initialLng: Double?,
    onDismiss: () -> Unit,
    onConfirm: (name: String, lat: Double, lng: Double, radiusMeters: Int, alertOnEnter: Boolean, alertOnExit: Boolean) -> Unit
) {
    var name by remember { mutableStateOf("") }
    var latText by remember { mutableStateOf(initialLat?.let { String.format(Locale.US, "%.6f", it) } ?: "") }
    var lngText by remember { mutableStateOf(initialLng?.let { String.format(Locale.US, "%.6f", it) } ?: "") }
    var radiusText by remember { mutableStateOf("250") }
    var alertOnEnter by remember { mutableStateOf(true) }
    var alertOnExit by remember { mutableStateOf(true) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    val fieldColors = OutlinedTextFieldDefaults.colors(
        focusedTextColor = NexusColors.TextPrimary,
        unfocusedTextColor = NexusColors.TextPrimary,
        focusedBorderColor = NexusColors.CyanAccent,
        unfocusedBorderColor = Color(0x38FFFFFF),
        focusedLabelColor = NexusColors.CyanAccent,
        unfocusedLabelColor = NexusColors.TextMuted
    )

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Color(0xFF0A1428),
        title = {
            Text("Tambah Zona Geofence", color = NexusColors.TextPrimary, fontWeight = FontWeight.Bold)
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it; errorMsg = null },
                    label = { Text("Nama Zona (mis. Rumah / Sekolah)") },
                    singleLine = true,
                    colors = fieldColors,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = latText,
                        onValueChange = { latText = it; errorMsg = null },
                        label = { Text("Lintang") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        colors = fieldColors,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = lngText,
                        onValueChange = { lngText = it; errorMsg = null },
                        label = { Text("Bujur") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        colors = fieldColors,
                        modifier = Modifier.weight(1f)
                    )
                }
                OutlinedTextField(
                    value = radiusText,
                    onValueChange = { radiusText = it.filter { ch -> ch.isDigit() }; errorMsg = null },
                    label = { Text("Radius (meter: 25 – 100000)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    colors = fieldColors,
                    modifier = Modifier.fillMaxWidth()
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(100 to "100m", 250 to "250m", 500 to "500m", 1000 to "1km", 2000 to "2km").forEach { (r, label) ->
                        FilterChip(
                            selected = radiusText.toIntOrNull() == r,
                            onClick = { radiusText = r.toString() },
                            label = { Text(label, fontSize = 11.sp) }
                        )
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = alertOnEnter, onCheckedChange = { alertOnEnter = it })
                    Text("Notifikasi Masuk", fontSize = 12.sp, color = NexusColors.TextPrimary)
                    Spacer(Modifier.width(8.dp))
                    Checkbox(checked = alertOnExit, onCheckedChange = { alertOnExit = it })
                    Text("Notifikasi Keluar", fontSize = 12.sp, color = NexusColors.TextPrimary)
                }
                if (!errorMsg.isNullOrBlank()) {
                    Text(errorMsg!!, fontSize = 11.sp, color = NexusColors.RoseAlert)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val cleanName = name.trim()
                    val lat = latText.trim().replace(',', '.').toDoubleOrNull()
                    val lng = lngText.trim().replace(',', '.').toDoubleOrNull()
                    val radius = radiusText.trim().toIntOrNull()
                    when {
                        cleanName.isEmpty() -> errorMsg = "Nama zona wajib diisi."
                        lat == null || lat < -90.0 || lat > 90.0 -> errorMsg = "Koordinat lintang tidak valid."
                        lng == null || lng < -180.0 || lng > 180.0 -> errorMsg = "Koordinat bujur tidak valid."
                        radius == null || radius < 25 || radius > 100_000 -> errorMsg = "Radius harus antara 25 hingga 100.000 meter."
                        else -> onConfirm(cleanName, lat, lng, radius, alertOnEnter, alertOnExit)
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = NexusColors.EmeraldOk, contentColor = NexusColors.CanvasDeep)
            ) {
                Text("Simpan Zona", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Batal", color = NexusColors.TextMuted)
            }
        }
    )
}

private fun haversineMeters(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
    val earthRadius = 6_371_000.0
    val dLat = (lat2 - lat1) * PI / 180.0
    val dLon = (lon2 - lon1) * PI / 180.0
    val a = sin(dLat / 2.0).pow(2.0) +
        cos(lat1 * PI / 180.0) * cos(lat2 * PI / 180.0) * sin(dLon / 2.0).pow(2.0)
    val c = 2.0 * atan2(sqrt(a), sqrt(1.0 - a))
    return earthRadius * c
}

private fun formatUptime(uptimeMs: Long): String {
    if (uptimeMs <= 0L) return "Belum tersedia"
    val totalSec = uptimeMs / 1000L
    val hours = totalSec / 3600L
    val mins = (totalSec % 3600L) / 60L
    val secs = totalSec % 60L
    return "${hours}j ${mins}m ${secs}d"
}

private fun parseIsoMillis(raw: String): Long? {
    if (raw.isBlank()) return null
    val patterns = listOf(
        "yyyy-MM-dd'T'HH:mm:ss.SSS'Z'",
        "yyyy-MM-dd'T'HH:mm:ss'Z'",
        "yyyy-MM-dd'T'HH:mm:ss.SSSXXX",
        "yyyy-MM-dd'T'HH:mm:ssXXX"
    )
    for (pat in patterns) {
        val parsed = runCatching {
            SimpleDateFormat(pat, Locale.US).apply {
                if (pat.endsWith("'Z'")) timeZone = TimeZone.getTimeZone("UTC")
            }.parse(raw)?.time
        }.getOrNull()
        if (parsed != null) return parsed
    }
    return null
}

private fun formatShortTimestampId(raw: String): String {
    val ms = parseIsoMillis(raw) ?: return raw.ifBlank { "-" }
    return runCatching {
        SimpleDateFormat("dd MMM · HH:mm:ss", Locale.forLanguageTag("id-ID")).format(Date(ms))
    }.getOrDefault(raw)
}

private fun formatMinutesDuration(minutes: Int): String {
    val safe = minutes.coerceAtLeast(0)
    val h = safe / 60
    val m = safe % 60
    return if (h > 0) "${h}j ${m}m" else "${m}m"
}

private fun computeRouteDistanceKm(points: List<LocationHistoryPoint>): Double {
    if (points.size < 2) return 0.0
    var totalMeters = 0.0
    for (i in 1 until points.size) {
        val a = points[i - 1]
        val b = points[i]
        totalMeters += haversineMeters(a.latitude, a.longitude, b.latitude, b.longitude)
    }
    return totalMeters / 1000.0
}
