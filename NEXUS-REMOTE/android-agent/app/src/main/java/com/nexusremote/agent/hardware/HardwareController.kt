package com.nexusremote.agent.hardware

import android.app.ActivityManager
import android.app.AppOpsManager
import android.app.admin.DevicePolicyManager
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.media.ToneGenerator
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.BatteryManager
import android.os.Build
import android.os.Environment
import android.os.PowerManager
import android.os.Process
import android.os.StatFs
import android.os.SystemClock
import android.provider.Settings
import android.text.TextUtils
import com.nexusremote.agent.BuildConfig
import com.nexusremote.agent.location.AgentLocationTracker
import com.nexusremote.agent.security.AgentSecureStore
import com.nexusremote.agent.service.NexusAccessibilityService
import com.nexusremote.agent.service.NexusDeviceAdminReceiver
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.roundToInt

class HardwareController(private val context: Context) {
    private val cameraManager = context.getSystemService(Context.CAMERA_SERVICE) as CameraManager
    private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private val dpm = context.getSystemService(Context.DEVICE_POLICY_SERVICE) as DevicePolicyManager
    private val activityManager = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
    private val powerManager = context.getSystemService(Context.POWER_SERVICE) as PowerManager
    private val adminComponent = ComponentName(context, NexusDeviceAdminReceiver::class.java)
    private val locationTracker by lazy {
        AgentLocationTracker(context.applicationContext, AgentSecureStore(context.applicationContext))
    }

    @Volatile
    var flashlightOn: Boolean = false
        private set

    @Volatile
    var alarmActive: Boolean = false
        private set

    private var alarmPlayer: MediaPlayer? = null
    private var alarmToneGen: ToneGenerator? = null
    private var alarmOriginalVolume: Int? = null
    private var alarmStrobeThread: Thread? = null
    private val alarmRunning = AtomicBoolean(false)
    private var lastUsageReportAtMs: Long = 0L
    private var cachedUsageTodayJson: JSONObject? = null

    private val baseCriticalPackages = setOf(
        "android",
        "com.android.systemui",
        "com.android.settings",
        "com.android.phone",
        "com.android.providers.settings",
        "com.android.launcher3",
        context.packageName
    )

    fun getDefaultLauncherPackage(): String? {
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
        return context.packageManager.resolveActivity(intent, PackageManager.MATCH_DEFAULT_ONLY)
            ?.activityInfo?.packageName
    }

    fun isSystemCriticalPackage(packageName: String): Boolean {
        if (baseCriticalPackages.contains(packageName)) return true
        return packageName == getDefaultLauncherPackage()
    }

    fun isAccessibilityEnabledInSettings(): Boolean {
        val expected = ComponentName(context, NexusAccessibilityService::class.java).flattenToString()
        val enabled = Settings.Secure.getString(
            context.contentResolver,
            Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
        ) ?: return false
        val splitter = TextUtils.SimpleStringSplitter(':')
        splitter.setString(enabled)
        while (splitter.hasNext()) {
            if (splitter.next().equals(expected, ignoreCase = true)) return true
        }
        return false
    }

    fun isAccessibilityServiceReady(): Boolean =
        isAccessibilityEnabledInSettings() && NexusAccessibilityService.instance != null

    fun isIgnoringBatteryOptimizations(): Boolean =
        powerManager.isIgnoringBatteryOptimizations(context.packageName)

    fun canDrawOverlays(): Boolean = Settings.canDrawOverlays(context)

    fun isAdminActive(): Boolean = dpm.isAdminActive(adminComponent)

    fun isDeviceOwner(): Boolean = dpm.isDeviceOwnerApp(context.packageName)

    fun hasLocationPermission(): Boolean = locationTracker.hasLocationPermission()

    fun hasBackgroundLocationPermission(): Boolean = locationTracker.hasBackgroundLocationPermission()

    fun isGpsEnabled(): Boolean = locationTracker.isGpsProviderEnabled()

    fun hasUsageStatsPermission(): Boolean {
        return runCatching {
            val appOps = context.getSystemService(Context.APP_OPS_SERVICE) as? AppOpsManager ?: return false
            val mode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                appOps.unsafeCheckOpNoThrow(
                    AppOpsManager.OPSTR_GET_USAGE_STATS,
                    Process.myUid(),
                    context.packageName
                )
            } else {
                @Suppress("DEPRECATION")
                appOps.checkOpNoThrow(
                    AppOpsManager.OPSTR_GET_USAGE_STATS,
                    Process.myUid(),
                    context.packageName
                )
            }
            mode == AppOpsManager.MODE_ALLOWED
        }.getOrDefault(false)
    }

    fun isAppLockerEnforcementReady(): Boolean = isDeviceOwner() || isAccessibilityServiceReady()

    fun getEnforcementMode(): String {
        return when {
            isDeviceOwner() -> "DEVICE_OWNER_SUSPEND"
            isAccessibilityServiceReady() -> "ACCESSIBILITY_OVERLAY"
            else -> "NONE"
        }
    }

    fun getAccessibilityStatusReason(): String {
        return when {
            isDeviceOwner() -> "Mode Pemilik Perangkat aktif (pembatasan sistem penuh)"
            isAccessibilityServiceReady() ->
                "Layanan Aksesibilitas aktif (Mode Force Close Otomatis siap menutup aplikasi terkunci)"
            isAccessibilityEnabledInSettings() ->
                "Izin Aksesibilitas aktif di setelan, menunggu pengikatan layanan Android"
            else ->
                "Izin Aksesibilitas belum aktif atau dicabut di perangkat target"
        }
    }

    fun forceClosePackage(packageName: String) {
        if (packageName.isBlank() || isSystemCriticalPackage(packageName)) return
        runCatching {
            activityManager.killBackgroundProcesses(packageName)
        }
        if (isDeviceOwner()) {
            setPackagesSuspendedIfDeviceOwner(listOf(packageName), true)
        }
    }

    fun setFlashlight(enabled: Boolean): Boolean {
        return runCatching {
            val cameraId = cameraManager.cameraIdList.firstOrNull { id ->
                cameraManager.getCameraCharacteristics(id)
                    .get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
            } ?: return false
            cameraManager.setTorchMode(cameraId, enabled)
            flashlightOn = enabled
            true
        }.getOrDefault(false)
    }

    fun startFindAlarm(durationSeconds: Int = 120, onAutoStopped: (() -> Unit)? = null): Boolean {
        val safeSecs = durationSeconds.coerceIn(10, 300)
        stopFindAlarm()
        return runCatching {
            val maxVol = audioManager.getStreamMaxVolume(AudioManager.STREAM_ALARM)
            alarmOriginalVolume = audioManager.getStreamVolume(AudioManager.STREAM_ALARM)
            runCatching {
                audioManager.setStreamVolume(AudioManager.STREAM_ALARM, maxVol, 0)
            }

            val alarmUri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
                ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)
                ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)

            if (alarmUri != null) {
                val mp = MediaPlayer().apply {
                    setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_ALARM)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                            .build()
                    )
                    setDataSource(context, alarmUri)
                    isLooping = true
                    prepare()
                    start()
                }
                alarmPlayer = mp
            } else {
                alarmToneGen = ToneGenerator(AudioManager.STREAM_ALARM, 100).also {
                    it.startTone(ToneGenerator.TONE_CDMA_EMERGENCY_RINGBACK, safeSecs * 1000)
                }
            }

            alarmRunning.set(true)
            alarmActive = true
            val endAtMs = SystemClock.elapsedRealtime() + safeSecs * 1000L
            alarmStrobeThread = Thread {
                var torch = false
                while (alarmRunning.get() && SystemClock.elapsedRealtime() < endAtMs) {
                    torch = !torch
                    setFlashlight(torch)
                    runCatching { Thread.sleep(360L) }
                }
                if (alarmRunning.compareAndSet(true, false)) {
                    alarmStrobeThread = null
                    stopFindAlarm()
                    onAutoStopped?.invoke()
                }
            }.apply {
                isDaemon = true
                start()
            }
            true
        }.getOrElse {
            stopFindAlarm()
            false
        }
    }

    fun stopFindAlarm(): Boolean {
        alarmRunning.set(false)
        alarmActive = false
        runCatching { alarmStrobeThread?.interrupt() }
        alarmStrobeThread = null
        runCatching {
            alarmPlayer?.let {
                if (it.isPlaying) it.stop()
                it.release()
            }
        }
        alarmPlayer = null
        runCatching {
            alarmToneGen?.stopTone()
            alarmToneGen?.release()
        }
        alarmToneGen = null
        alarmOriginalVolume?.let { orig ->
            runCatching { audioManager.setStreamVolume(AudioManager.STREAM_ALARM, orig, 0) }
        }
        alarmOriginalVolume = null
        setFlashlight(false)
        return true
    }

    private fun buildUsageTodayJson(force: Boolean = false): JSONObject? {
        val nowMs = System.currentTimeMillis()
        if (!force && cachedUsageTodayJson != null && nowMs - lastUsageReportAtMs < 45_000L) {
            return cachedUsageTodayJson
        }
        val result = runCatching {
            val usm = context.getSystemService(Context.USAGE_STATS_SERVICE) as? UsageStatsManager ?: return null
            val cal = Calendar.getInstance().apply {
                set(Calendar.HOUR_OF_DAY, 0)
                set(Calendar.MINUTE, 0)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }
            val startMs = cal.timeInMillis
            val dateKey = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date(nowMs))
            val stats = usm.queryUsageStats(UsageStatsManager.INTERVAL_DAILY, startMs, nowMs).orEmpty()
            val appMinutesMap = HashMap<String, Long>()
            for (s in stats) {
                val fg = s.totalTimeInForeground
                if (fg >= 30_000L && s.packageName != context.packageName) {
                    appMinutesMap[s.packageName] = (appMinutesMap[s.packageName] ?: 0L) + fg
                }
            }
            val hourlyMs = LongArray(24)
            runCatching {
                val events = usm.queryEvents(startMs, nowMs)
                val ev = UsageEvents.Event()
                var lastFgStart = 0L
                while (events.hasNextEvent()) {
                    events.getNextEvent(ev)
                    @Suppress("DEPRECATION")
                    if (ev.eventType == UsageEvents.Event.MOVE_TO_FOREGROUND || ev.eventType == UsageEvents.Event.ACTIVITY_RESUMED) {
                        lastFgStart = ev.timeStamp
                    } else if (
                        (ev.eventType == UsageEvents.Event.MOVE_TO_BACKGROUND || ev.eventType == UsageEvents.Event.ACTIVITY_PAUSED) &&
                        lastFgStart > 0L &&
                        ev.timeStamp > lastFgStart
                    ) {
                        val dur = (ev.timeStamp - lastFgStart).coerceAtMost(2 * 60 * 60_000L)
                        val hCal = Calendar.getInstance().apply { timeInMillis = lastFgStart }
                        val hr = hCal.get(Calendar.HOUR_OF_DAY).coerceIn(0, 23)
                        hourlyMs[hr] += dur
                        lastFgStart = 0L
                    }
                }
            }
            val totalFgMs = appMinutesMap.values.sum()
            val screenMinutes = (totalFgMs / 60_000L).toInt().coerceIn(0, 1440)
            val topArr = JSONArray()
            appMinutesMap.entries
                .sortedByDescending { it.value }
                .take(10)
                .forEach { (pkg, ms) ->
                    val mins = (ms / 60_000L).toInt()
                    if (mins > 0) {
                        topArr.put(
                            JSONObject()
                                .put("packageName", pkg)
                                .put("name", getAppLabel(pkg))
                                .put("minutes", mins)
                        )
                    }
                }
            val hourlyArr = JSONArray()
            for (h in 0 until 24) {
                hourlyArr.put((hourlyMs[h] / 60_000L).toInt().coerceIn(0, 60))
            }
            JSONObject()
                .put("date", dateKey)
                .put("screenMinutes", screenMinutes)
                .put("hourlyMinutes", hourlyArr)
                .put("topApps", topArr)
        }.getOrNull()
        if (result != null) {
            cachedUsageTodayJson = result
            lastUsageReportAtMs = nowMs
        }
        return cachedUsageTodayJson
    }

    fun volumeUp(): Int {
        audioManager.adjustStreamVolume(
            AudioManager.STREAM_MUSIC,
            AudioManager.ADJUST_RAISE,
            AudioManager.FLAG_SHOW_UI
        )
        return getVolumePercent()
    }

    fun volumeDown(): Int {
        audioManager.adjustStreamVolume(
            AudioManager.STREAM_MUSIC,
            AudioManager.ADJUST_LOWER,
            AudioManager.FLAG_SHOW_UI
        )
        return getVolumePercent()
    }

    fun toggleMute(): Boolean {
        val currentlyMuted = audioManager.isStreamMute(AudioManager.STREAM_MUSIC)
        val direction = if (currentlyMuted) AudioManager.ADJUST_UNMUTE else AudioManager.ADJUST_MUTE
        audioManager.adjustStreamVolume(AudioManager.STREAM_MUSIC, direction, 0)
        return !currentlyMuted
    }

    fun getVolumePercent(): Int {
        val current = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC)
        val max = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
        return ((current * 100f) / max).toInt()
    }

    fun isMuted(): Boolean = audioManager.isStreamMute(AudioManager.STREAM_MUSIC)

    fun lockScreen(): Boolean {
        return if (dpm.isAdminActive(adminComponent)) {
            dpm.lockNow()
            true
        } else {
            false
        }
    }

    fun setPackagesSuspendedIfDeviceOwner(packages: List<String>, suspended: Boolean): Boolean {
        if (!isDeviceOwner() || packages.isEmpty()) return false
        val safePackages = packages.filterNot { isSystemCriticalPackage(it) }.toTypedArray()
        if (safePackages.isEmpty()) return false
        return runCatching {
            dpm.setPackagesSuspended(adminComponent, safePackages, suspended)
            true
        }.getOrDefault(false)
    }

    fun rebootIfDeviceOwner(): Boolean {
        return if (isDeviceOwner()) {
            runCatching {
                dpm.reboot(adminComponent)
                true
            }.getOrDefault(false)
        } else {
            false
        }
    }

    fun launchApp(packageName: String): Boolean {
        val intent = context.packageManager.getLaunchIntentForPackage(packageName) ?: return false
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return runCatching {
            context.startActivity(intent)
            true
        }.getOrDefault(false)
    }

    fun getAppLabel(packageName: String): String {
        return runCatching {
            val info = context.packageManager.getApplicationInfo(packageName, 0)
            context.packageManager.getApplicationLabel(info).toString()
        }.getOrDefault(packageName)
    }

    fun openConnectivitySettings(action: String): Pair<Boolean, String> {
        val launcherContext: Context = NexusAccessibilityService.instance ?: context
        val candidates: List<Intent> = when (action) {
            "OPEN_WIFI_SETTINGS" -> buildList {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    add(Intent(Settings.Panel.ACTION_WIFI))
                }
                add(Intent(Settings.ACTION_WIFI_SETTINGS))
            }
            "OPEN_MOBILE_DATA_SETTINGS" -> buildList {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    add(Intent(Settings.Panel.ACTION_INTERNET_CONNECTIVITY))
                }
                add(Intent(Settings.ACTION_DATA_ROAMING_SETTINGS))
                add(Intent(Settings.ACTION_WIRELESS_SETTINGS))
            }
            "OPEN_HOTSPOT_SETTINGS" -> listOf(
                Intent().setComponent(
                    ComponentName("com.android.settings", "com.android.settings.TetherSettings")
                ),
                Intent("android.settings.TETHER_SETTINGS"),
                Intent(Settings.ACTION_WIRELESS_SETTINGS)
            )
            "OPEN_BLUETOOTH_SETTINGS" -> listOf(
                Intent(Settings.ACTION_BLUETOOTH_SETTINGS)
            )
            "OPEN_LOCATION_SETTINGS" -> listOf(
                Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS)
            )
            else -> return false to "Perintah panel konektivitas tidak dikenal"
        }

        val label = when (action) {
            "OPEN_WIFI_SETTINGS" -> "Panel Wi-Fi"
            "OPEN_MOBILE_DATA_SETTINGS" -> "Panel Data Seluler & Internet"
            "OPEN_HOTSPOT_SETTINGS" -> "Setelan Hotspot Seluler"
            "OPEN_BLUETOOTH_SETTINGS" -> "Setelan Bluetooth"
            "OPEN_LOCATION_SETTINGS" -> "Setelan Lokasi"
            else -> "Panel Setelan"
        }

        for (intent in candidates) {
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            val launched = runCatching {
                launcherContext.startActivity(intent)
                true
            }.getOrDefault(false)
            if (launched) {
                return true to "$label dibuka di layar perangkat target untuk konfirmasi"
            }
        }
        return false to "Gagal membuka $label di perangkat target (pastikan izin Aksesibilitas atau Overlay aktif)"
    }

    fun getInstalledAppsJson(): JSONArray {
        val pm = context.packageManager
        val packages = pm.getInstalledApplications(PackageManager.GET_META_DATA)
        val arr = JSONArray()
        for (appInfo in packages) {
            if (pm.getLaunchIntentForPackage(appInfo.packageName) == null && !isSystemCriticalPackage(appInfo.packageName)) {
                continue
            }
            val label = pm.getApplicationLabel(appInfo).toString()
            val isSystem = (appInfo.flags and ApplicationInfo.FLAG_SYSTEM) != 0
            val critical = isSystemCriticalPackage(appInfo.packageName)
            val versionName = runCatching {
                pm.getPackageInfo(appInfo.packageName, 0).versionName ?: "1.0"
            }.getOrDefault("1.0")
            arr.put(
                JSONObject()
                    .put("packageName", appInfo.packageName)
                    .put("name", label)
                    .put("category", if (isSystem) "Sistem" else "Aplikasi")
                    .put("version", versionName)
                    .put("isSystemCritical", critical)
                    .put("iconKey", "app")
            )
        }
        return arr
    }

    fun buildTelemetryJson(): JSONObject {
        val batteryIntent = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val level = batteryIntent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = batteryIntent?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
        val batteryPct = if (level >= 0 && scale > 0) (level * 100) / scale else 0
        val status = batteryIntent?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
        val isCharging = status == BatteryManager.BATTERY_STATUS_CHARGING ||
            status == BatteryManager.BATTERY_STATUS_FULL

        val healthInt = batteryIntent?.getIntExtra(BatteryManager.EXTRA_HEALTH, BatteryManager.BATTERY_HEALTH_UNKNOWN)
            ?: BatteryManager.BATTERY_HEALTH_UNKNOWN
        val batteryHealth = when (healthInt) {
            BatteryManager.BATTERY_HEALTH_GOOD -> "Baik"
            BatteryManager.BATTERY_HEALTH_OVERHEAT -> "Panas Berlebih"
            BatteryManager.BATTERY_HEALTH_DEAD -> "Rusak"
            BatteryManager.BATTERY_HEALTH_OVER_VOLTAGE -> "Tegangan Berlebih"
            BatteryManager.BATTERY_HEALTH_COLD -> "Terlalu Dingin"
            else -> "Tidak Diketahui"
        }

        val tempTenths = batteryIntent?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0) ?: 0
        val batteryTempC = if (tempTenths > 0) ((tempTenths / 10.0) * 10.0).roundToInt() / 10.0 else JSONObject.NULL

        val plugged = batteryIntent?.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) ?: 0
        val chargingSource = when {
            (plugged and BatteryManager.BATTERY_PLUGGED_AC) != 0 -> "AC / Adaptor"
            (plugged and BatteryManager.BATTERY_PLUGGED_USB) != 0 -> "USB"
            (plugged and BatteryManager.BATTERY_PLUGGED_WIRELESS) != 0 -> "Nirkabel"
            else -> "Baterai"
        }

        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val activeNetwork = cm.activeNetwork
        val caps = if (activeNetwork != null) cm.getNetworkCapabilities(activeNetwork) else null
        val networkAvailable = caps != null && caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
        val wifiConnected = caps?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true
        val mobileDataActive = caps?.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) == true
        val networkType = when {
            caps == null -> "Terputus"
            wifiConnected -> "Wi-Fi"
            mobileDataActive -> "Seluler"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> "Ethernet"
            else -> "Terhubung"
        }
        val networkName = when {
            wifiConnected -> "Wi-Fi"
            mobileDataActive -> "Data Seluler"
            networkAvailable -> "Jaringan Terhubung"
            else -> "Terputus"
        }
        val signalStrengthLevel: Any = if (
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q &&
            caps != null &&
            caps.signalStrength != NetworkCapabilities.SIGNAL_STRENGTH_UNSPECIFIED
        ) {
            val dbm = caps.signalStrength
            when {
                dbm >= -55 -> 4
                dbm >= -70 -> 3
                dbm >= -85 -> 2
                dbm >= -100 -> 1
                else -> 0
            }
        } else {
            JSONObject.NULL
        }

        val stat = StatFs(Environment.getDataDirectory().path)
        val totalGb = stat.totalBytes.toDouble() / (1024.0 * 1024.0 * 1024.0)
        val availableGb = stat.availableBytes.toDouble() / (1024.0 * 1024.0 * 1024.0)
        val usedGb = (totalGb - availableGb).coerceAtLeast(0.0)

        val memInfo = ActivityManager.MemoryInfo()
        activityManager.getMemoryInfo(memInfo)
        val ramTotalMb = (memInfo.totalMem / (1024L * 1024L)).toInt()
        val ramAvailableMb = (memInfo.availMem / (1024L * 1024L)).toInt()
        val ramUsedMb = (ramTotalMb - ramAvailableMb).coerceAtLeast(0)

        val locSnapshot = locationTracker.getSnapshot()

        return JSONObject()
            .put("type", "device:telemetry")
            .put("manufacturer", Build.MANUFACTURER.replaceFirstChar { it.uppercase(Locale.getDefault()) })
            .put("model", Build.MODEL)
            .put("androidVersion", Build.VERSION.RELEASE)
            .put("sdkVersion", Build.VERSION.SDK_INT)
            .put("uptimeMs", SystemClock.elapsedRealtime())
            .put("agentVersion", BuildConfig.VERSION_NAME)
            .put("batteryLevel", batteryPct)
            .put("isCharging", isCharging)
            .put("batteryHealth", batteryHealth)
            .put("batteryTempC", batteryTempC)
            .put("chargingSource", chargingSource)
            .put("networkType", networkType)
            .put("networkName", networkName)
            .put("networkAvailable", networkAvailable)
            .put("wifiConnected", wifiConnected)
            .put("mobileDataActive", mobileDataActive)
            .put("signalStrengthLevel", signalStrengthLevel)
            .put("storageUsedGb", String.format(Locale.US, "%.1f", usedGb).toDouble())
            .put("storageAvailableGb", String.format(Locale.US, "%.1f", availableGb).toDouble())
            .put("storageTotalGb", String.format(Locale.US, "%.1f", totalGb).toDouble())
            .put("ramTotalMb", ramTotalMb)
            .put("ramAvailableMb", ramAvailableMb)
            .put("ramUsedMb", ramUsedMb)
            .put("flashlightOn", flashlightOn)
            .put("alarmActive", alarmActive)
            .put("usageToday", buildUsageTodayJson() ?: JSONObject.NULL)
            .put("volumeLevel", getVolumePercent())
            .put("isMuted", isMuted())
            .put("isDeviceOwner", isDeviceOwner())
            .put("hasAccessibilityPermission", isAccessibilityServiceReady())
            .put("hasOverlayPermission", canDrawOverlays())
            .put("hasAdminPermission", isAdminActive())
            .put("hasLocationPermission", locSnapshot.hasLocationPermission)
            .put("hasBackgroundLocationPermission", locSnapshot.hasBackgroundLocationPermission)
            .put("gpsEnabled", locSnapshot.gpsEnabled)
            .put("location", locSnapshot.toJson() ?: JSONObject.NULL)
            .put("appLockerActive", isAppLockerEnforcementReady())
            .put("enforcementMode", getEnforcementMode())
            .put("accessibilityStatusReason", getAccessibilityStatusReason())
            .put("activeForegroundApp", NexusAccessibilityService.currentForegroundPackage ?: JSONObject.NULL)
    }
}
