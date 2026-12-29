package com.nexusremote.agent.update

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.admin.DevicePolicyManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.app.NotificationCompat
import androidx.core.content.FileProvider
import com.nexusremote.agent.AgentMainActivity
import com.nexusremote.agent.BuildConfig
import com.nexusremote.agent.service.NexusAccessibilityService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.CacheControl
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone
import java.util.concurrent.TimeUnit

data class AgentUpdateInfo(
    val versionCode: Int,
    val versionName: String,
    val downloadUrl: String,
    val releaseNotes: String,
    val changelogItems: List<String> = emptyList(),
    val releaseDate: String = ""
)

data class AgentInstallFeedback(
    val success: Boolean,
    val message: String,
    val cancelled: Boolean = false
)

class AgentUpdateInstallReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)
        when (status) {
            PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                val confirmIntent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    intent.getParcelableExtra(Intent.EXTRA_INTENT, Intent::class.java)
                } else {
                    @Suppress("DEPRECATION")
                    intent.getParcelableExtra(Intent.EXTRA_INTENT)
                }
                if (confirmIntent != null) {
                    confirmIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    val launchCtx = NexusAccessibilityService.instance ?: context
                    runCatching { launchCtx.startActivity(confirmIntent) }.onFailure { err ->
                        AgentUpdateInstallBus.tryEmit(
                            AgentInstallFeedback(
                                success = false,
                                message = "Tidak dapat membuka dialog pemasangan: ${err.message ?: "blokir sistem"}"
                            )
                        )
                    }
                }
            }
            PackageInstaller.STATUS_SUCCESS -> {
                AgentAppUpdater(context.applicationContext).purgeStaleUpdateFiles(forceAll = true)
                AgentUpdateDownloadManager.clearReadyState(context.applicationContext)
                AgentUpdateInstallBus.tryEmit(
                    AgentInstallFeedback(
                        success = true,
                        message = "Pembaruan GHOSTECK berhasil dipasang."
                    )
                )
            }
            PackageInstaller.STATUS_FAILURE_ABORTED -> {
                AgentUpdateInstallBus.tryEmit(
                    AgentInstallFeedback(
                        success = false,
                        cancelled = true,
                        message = "Pemasangan pembaruan dibatalkan."
                    )
                )
            }
            PackageInstaller.STATUS_FAILURE_CONFLICT -> {
                AgentUpdateInstallBus.tryEmit(
                    AgentInstallFeedback(
                        success = false,
                        message = "Gagal pasang: tanda tangan APK berbeda dengan versi terpasang. Hapus APK lama terlebih dahulu jika berasal dari build berbeda."
                    )
                )
            }
            PackageInstaller.STATUS_FAILURE_STORAGE -> {
                AgentUpdateInstallBus.tryEmit(
                    AgentInstallFeedback(
                        success = false,
                        message = "Gagal pasang: ruang penyimpanan perangkat penuh."
                    )
                )
            }
            PackageInstaller.STATUS_FAILURE_INCOMPATIBLE -> {
                AgentUpdateInstallBus.tryEmit(
                    AgentInstallFeedback(
                        success = false,
                        message = "Gagal pasang: APK tidak kompatibel dengan perangkat ini."
                    )
                )
            }
            PackageInstaller.STATUS_FAILURE_INVALID -> {
                AgentUpdateInstallBus.tryEmit(
                    AgentInstallFeedback(
                        success = false,
                        message = "Gagal pasang: berkas APK rusak atau tidak lengkap."
                    )
                )
            }
            else -> {
                val extraMsg = intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE).orEmpty()
                AgentUpdateInstallBus.tryEmit(
                    AgentInstallFeedback(
                        success = false,
                        message = if (extraMsg.isNotBlank()) "Gagal memasang pembaruan: $extraMsg" else "Gagal memasang pembaruan (status $status)."
                    )
                )
            }
        }
    }
}

object AgentUpdateInstallBus {
    private val _events = MutableSharedFlow<AgentInstallFeedback>(extraBufferCapacity = 8)
    val events: SharedFlow<AgentInstallFeedback> = _events.asSharedFlow()

    fun tryEmit(feedback: AgentInstallFeedback) {
        _events.tryEmit(feedback)
    }
}

data class AgentBgDownloadState(
    val isDownloading: Boolean = false,
    val info: AgentUpdateInfo? = null,
    val progressPct: Int? = null,
    val readyApk: File? = null,
    val readyVersionCode: Int? = null,
    val needsInstallPermission: Boolean = false,
    val statusText: String? = null,
    val errorMessage: String? = null,
    val updateTick: Long = 0L
)

object AgentUpdateDownloadManager {
    private const val CHANNEL_ID = "nexus_agent_update_channel"
    private const val NOTIFICATION_ID = 7042

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val _state = MutableStateFlow(AgentBgDownloadState())
    val state: StateFlow<AgentBgDownloadState> = _state.asStateFlow()

    @Volatile
    private var activeJob: Job? = null

    fun startOrAttach(
        context: Context,
        info: AgentUpdateInfo,
        autoInstall: Boolean = true
    ) {
        val appCtx = context.applicationContext
        val current = _state.value
        if (activeJob?.isActive == true && current.info?.versionCode == info.versionCode) {
            return
        }

        val updater = AgentAppUpdater(appCtx)
        if (!updater.isNewerVersion(info.versionCode, info.versionName)) {
            updater.purgeStaleUpdateFiles(forceAll = true)
            clearReadyState(appCtx)
            return
        }
        val cachedReady = updater.getValidCachedApk(info.versionCode)
        if (cachedReady != null) {
            val needPerm = !updater.canInstallPackages() && !updater.hasDeviceOwnerPrivilege()
            _state.value = AgentBgDownloadState(
                isDownloading = false,
                info = info,
                progressPct = null,
                readyApk = cachedReady,
                readyVersionCode = info.versionCode,
                needsInstallPermission = needPerm,
                statusText = if (needPerm) {
                    "Pembaruan v${info.versionName} siap. Izinkan pemasangan aplikasi dari sumber ini lalu kembali."
                } else {
                    "Pembaruan v${info.versionName} siap dipasang."
                },
                errorMessage = null,
                updateTick = System.currentTimeMillis()
            )
            updater.savePendingInstall(cachedReady, info, waitingPermission = needPerm)
            if (autoInstall && !needPerm) {
                scope.launch {
                    updater.installApk(cachedReady).onFailure { err ->
                        _state.value = _state.value.copy(
                            errorMessage = err.message ?: "Gagal membuka pemasang APK.",
                            statusText = err.message ?: "Gagal membuka pemasang APK.",
                            updateTick = System.currentTimeMillis()
                        )
                    }
                }
            }
            return
        }

        if (activeJob?.isActive == true) {
            activeJob?.cancel()
        }

        val initialPct = updater.getSavedPartProgressPct(info.versionCode, info.downloadUrl)
        _state.value = AgentBgDownloadState(
            isDownloading = true,
            info = info,
            progressPct = initialPct ?: 0,
            readyApk = null,
            readyVersionCode = null,
            needsInstallPermission = false,
            statusText = if (initialPct != null && initialPct > 0) {
                "Melanjutkan unduhan v${info.versionName} ($initialPct%)..."
            } else {
                "Mengunduh pembaruan v${info.versionName}..."
            },
            errorMessage = null,
            updateTick = System.currentTimeMillis()
        )
        postProgressNotification(appCtx, "Mengunduh GHOSTECK v${info.versionName}", initialPct ?: 0, ongoing = true)

        activeJob = scope.launch {
            var lastNotifiedPct = -2
            updater.downloadApk(info.downloadUrl, info.versionCode) { pct ->
                _state.value = _state.value.copy(
                    isDownloading = true,
                    progressPct = pct,
                    statusText = "Mengunduh pembaruan v${info.versionName} ($pct%)...",
                    errorMessage = null,
                    updateTick = System.currentTimeMillis()
                )
                if (pct == 100 || pct - lastNotifiedPct >= 2) {
                    lastNotifiedPct = pct
                    postProgressNotification(
                        appCtx,
                        "Mengunduh GHOSTECK v${info.versionName} ($pct%)",
                        pct,
                        ongoing = true
                    )
                }
            }.onSuccess { apk ->
                val needPerm = !updater.canInstallPackages() && !updater.hasDeviceOwnerPrivilege()
                updater.savePendingInstall(apk, info, waitingPermission = needPerm)
                _state.value = AgentBgDownloadState(
                    isDownloading = false,
                    info = info,
                    progressPct = null,
                    readyApk = apk,
                    readyVersionCode = info.versionCode,
                    needsInstallPermission = needPerm,
                    statusText = if (needPerm) {
                        "Pembaruan v${info.versionName} siap. Izinkan pemasangan aplikasi dari sumber ini lalu kembali."
                    } else {
                        "Menyiapkan pemasangan v${info.versionName}..."
                    },
                    errorMessage = null,
                    updateTick = System.currentTimeMillis()
                )
                postReadyNotification(appCtx, "GHOSTECK v${info.versionName} siap dipasang", "Ketuk untuk memasang pembaruan.")
                if (autoInstall && !needPerm) {
                    updater.installApk(apk)
                        .onSuccess {
                            _state.value = _state.value.copy(
                                statusText = "Konfirmasi pemasangan v${info.versionName} dibuka.",
                                updateTick = System.currentTimeMillis()
                            )
                        }
                        .onFailure { err ->
                            _state.value = _state.value.copy(
                                errorMessage = err.message ?: "Gagal membuka pemasang APK.",
                                statusText = err.message ?: "Gagal membuka pemasang APK.",
                                updateTick = System.currentTimeMillis()
                            )
                        }
                }
            }.onFailure { err ->
                val msg = err.message ?: "Gagal mengunduh pembaruan."
                val savedPct = updater.getSavedPartProgressPct(info.versionCode, info.downloadUrl)
                _state.value = _state.value.copy(
                    isDownloading = false,
                    progressPct = null,
                    statusText = if (savedPct != null && savedPct > 0) {
                        "$msg Unduhan tersimpan di $savedPct% dan akan dilanjutkan."
                    } else {
                        msg
                    },
                    errorMessage = msg,
                    updateTick = System.currentTimeMillis()
                )
                postReadyNotification(appCtx, "Unduhan GHOSTECK v${info.versionName} terjeda", "Buka aplikasi untuk melanjutkan.")
            }
        }
    }

    fun clearReadyState(context: Context) {
        val appCtx = context.applicationContext
        runCatching {
            appCtx.getSystemService(NotificationManager::class.java)?.cancel(NOTIFICATION_ID)
        }
        _state.value = AgentBgDownloadState()
    }

    private fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = context.getSystemService(NotificationManager::class.java) ?: return
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Pembaruan GHOSTECK",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                setSound(null, null)
                enableVibration(false)
                setShowBadge(false)
            }
            nm.createNotificationChannel(channel)
        }
    }

    private fun openAppPendingIntent(context: Context): PendingIntent {
        val intent = Intent(context, AgentMainActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        }
        val flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        return PendingIntent.getActivity(context, NOTIFICATION_ID, intent, flags)
    }

    private fun postProgressNotification(context: Context, title: String, pct: Int, ongoing: Boolean) {
        runCatching {
            ensureChannel(context)
            val nm = context.getSystemService(NotificationManager::class.java) ?: return
            val notif = NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(android.R.drawable.stat_sys_download)
                .setContentTitle(title)
                .setContentText("Berjalan di latar belakang • $pct%")
                .setProgress(100, pct.coerceIn(0, 100), false)
                .setOnlyAlertOnce(true)
                .setSilent(true)
                .setOngoing(ongoing)
                .setContentIntent(openAppPendingIntent(context))
                .build()
            nm.notify(NOTIFICATION_ID, notif)
        }
    }

    private fun postReadyNotification(context: Context, title: String, text: String) {
        runCatching {
            ensureChannel(context)
            val nm = context.getSystemService(NotificationManager::class.java) ?: return
            val notif = NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(android.R.drawable.stat_sys_download_done)
                .setContentTitle(title)
                .setContentText(text)
                .setAutoCancel(true)
                .setSilent(true)
                .setContentIntent(openAppPendingIntent(context))
                .build()
            nm.notify(NOTIFICATION_ID, notif)
        }
    }
}

class AgentAppUpdater(private val context: Context) {
    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val apiClient = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(45, TimeUnit.SECONDS)
        .retryOnConnectionFailure(true)
        .followRedirects(true)
        .followSslRedirects(true)
        .build()

    private val downloadClient = OkHttpClient.Builder()
        .connectTimeout(25, TimeUnit.SECONDS)
        .readTimeout(180, TimeUnit.SECONDS)
        .writeTimeout(60, TimeUnit.SECONDS)
        .retryOnConnectionFailure(true)
        .followRedirects(true)
        .followSslRedirects(true)
        .build()

    suspend fun checkForUpdate(serverBaseUrl: String? = null): Result<AgentUpdateInfo?> = withContext(Dispatchers.IO) {
        runCatching {
            purgeStaleUpdateFiles(forceAll = false)
            val configuredUrl = BuildConfig.NEXUS_UPDATE_MANIFEST_URL.trim()
            val ownerRepo = extractGithubOwnerRepo(configuredUrl)
            val repoList = linkedSetOf(ownerRepo, DEFAULT_GITHUB_REPO)

            val manifestCandidates = linkedSetOf<String>()
            if (configuredUrl.isNotBlank()) manifestCandidates.add(configuredUrl)
            for (repo in repoList) {
                manifestCandidates.add("https://github.com/$repo/releases/download/latest/version.json")
                manifestCandidates.add("https://github.com/$repo/releases/latest/download/version.json")
            }

            var hadValidManifestComparison = false
            var lastError: Throwable? = null

            for (manifestUrl in manifestCandidates) {
                try {
                    val json = fetchManifestJson(withCacheBuster(manifestUrl))
                    if (json != null) {
                        val parsed = parseManifestUpdateInfo(json)
                        if (parsed != null) return@runCatching parsed
                        if (hasValidManifestVersion(json)) {
                            hadValidManifestComparison = true
                        }
                    }
                } catch (err: Throwable) {
                    lastError = err
                }
            }

            // Selalu periksa GitHub Releases API bila version.json gagal, null/rusak, atau terkena cache CDN
            for (repo in repoList) {
                try {
                    val apiOutcome = fetchFromGithubReleasesApi(repo)
                    if (apiOutcome.update != null) return@runCatching apiOutcome.update
                    if (apiOutcome.confirmedUpToDate) hadValidManifestComparison = true
                } catch (err: Throwable) {
                    lastError = err
                }
            }

            // Fallback terakhir melalui server backend GHOSTECK bila koneksi langsung ke GitHub diblokir/lambat
            val backendUrl = normalizeBackendManifestUrl(serverBaseUrl)
            if (backendUrl != null) {
                try {
                    val backendJson = fetchManifestJson(withCacheBuster(backendUrl))
                    if (backendJson != null) {
                        val parsed = parseManifestUpdateInfo(backendJson)
                        if (parsed != null) return@runCatching parsed
                        if (hasValidManifestVersion(backendJson)) {
                            hadValidManifestComparison = true
                        }
                    }
                } catch (err: Throwable) {
                    lastError = err
                }
            }

            if (hadValidManifestComparison) {
                return@runCatching null
            }
            if (lastError != null) throw lastError
            null
        }
    }

    private data class ReleaseApiOutcome(
        val update: AgentUpdateInfo?,
        val confirmedUpToDate: Boolean
    )

    private fun withCacheBuster(url: String): String {
        val sep = if (url.contains("?")) "&" else "?"
        return "${url}${sep}t=${System.currentTimeMillis()}"
    }

    private fun normalizeBackendManifestUrl(rawBaseUrl: String?): String? {
        val trimmed = rawBaseUrl?.trim()?.trimEnd('/') ?: return null
        if (trimmed.isBlank() || trimmed.contains("example.com", ignoreCase = true)) return null
        if (!trimmed.startsWith("https://") && !trimmed.startsWith("http://")) return null
        return "$trimmed/api/app/latest-manifest"
    }

    private fun fetchManifestJson(url: String): JSONObject? {
        val req = Request.Builder()
            .url(url)
            .cacheControl(CacheControl.FORCE_NETWORK)
            .header("Accept", "application/json")
            .header("Cache-Control", "no-cache, no-store")
            .header("Pragma", "no-cache")
            .header("User-Agent", USER_AGENT)
            .get()
            .build()
        apiClient.newCall(req).execute().use { res ->
            if (!res.isSuccessful) {
                if (res.code == 404) return null
                throw IllegalStateException("Gagal cek pembaruan (kode ${res.code})")
            }
            val raw = res.body?.string().orEmpty().trim()
            if (!raw.startsWith("{")) return null
            return JSONObject(raw)
        }
    }

    private fun fetchGithubJson(url: String): String? {
        val req = Request.Builder()
            .url(url)
            .cacheControl(CacheControl.FORCE_NETWORK)
            .header("Accept", "application/vnd.github+json")
            .header("Cache-Control", "no-cache, no-store")
            .header("User-Agent", USER_AGENT)
            .get()
            .build()
        apiClient.newCall(req).execute().use { res ->
            if (!res.isSuccessful) {
                if (res.code == 404) return null
                throw IllegalStateException("Gagal cek rilis GitHub (kode ${res.code})")
            }
            return res.body?.string().orEmpty().trim()
        }
    }

    private fun fetchFromGithubReleasesApi(ownerRepo: String): ReleaseApiOutcome {
        val releases = mutableListOf<JSONObject>()
        val latestRaw = fetchGithubJson("https://api.github.com/repos/$ownerRepo/releases/latest")
        if (!latestRaw.isNullOrBlank() && latestRaw.startsWith("{")) {
            releases.add(JSONObject(latestRaw))
        }
        val listRaw = runCatching {
            fetchGithubJson("https://api.github.com/repos/$ownerRepo/releases?per_page=5")
        }.getOrNull()
        if (!listRaw.isNullOrBlank() && listRaw.startsWith("[")) {
            val arr = JSONArray(listRaw)
            for (i in 0 until arr.length()) {
                val item = arr.optJSONObject(i) ?: continue
                if (!item.optBoolean("draft", false)) {
                    releases.add(item)
                }
            }
        }
        if (releases.isEmpty()) {
            return ReleaseApiOutcome(update = null, confirmedUpToDate = false)
        }

        var confirmedUpToDate = false
        var bestUpdate: AgentUpdateInfo? = null

        for (release in releases) {
            val candidate = parseReleaseObject(release)
            if (candidate.update != null) {
                if (bestUpdate == null || compareCandidate(candidate.update, bestUpdate) > 0) {
                    bestUpdate = candidate.update
                }
            } else if (candidate.confirmedUpToDate) {
                confirmedUpToDate = true
            }
        }
        return ReleaseApiOutcome(update = bestUpdate, confirmedUpToDate = confirmedUpToDate)
    }

    private fun parseReleaseObject(release: JSONObject): ReleaseApiOutcome {
        val assets = release.optJSONArray("assets") ?: JSONArray()
        var confirmedUpToDate = false

        val publishedAtRaw = release.optCleanString("published_at")
        for (i in 0 until assets.length()) {
            val asset = assets.optJSONObject(i) ?: continue
            if (asset.optCleanString("name").equals("version.json", ignoreCase = true)) {
                val assetUrl = asset.optCleanString("browser_download_url")
                if (isTrustedGithubUrl(assetUrl)) {
                    val manifest = runCatching { fetchManifestJson(withCacheBuster(assetUrl)) }.getOrNull()
                    if (manifest != null) {
                        val parsed = parseManifestUpdateInfo(manifest, fallbackPublishedAt = publishedAtRaw)
                        if (parsed != null) return ReleaseApiOutcome(parsed, true)
                        if (hasValidManifestVersion(manifest)) confirmedUpToDate = true
                    }
                }
            }
        }

        var agentAssetUrl = ""
        for (i in 0 until assets.length()) {
            val asset = assets.optJSONObject(i) ?: continue
            val name = asset.optCleanString("name").lowercase()
            if (name.contains("agent") && name.endsWith(".apk")) {
                val candidateUrl = asset.optCleanString("browser_download_url")
                if (isTrustedGithubUrl(candidateUrl)) {
                    agentAssetUrl = candidateUrl
                    break
                }
            }
        }
        if (agentAssetUrl.isBlank()) {
            return ReleaseApiOutcome(null, confirmedUpToDate)
        }

        val releaseName = release.optCleanString("name")
        val bodyNotes = release.optCleanString("body")
        val tagName = release.optCleanString("tag_name").removePrefix("v").removePrefix("V")
        val publishedDate = formatReleaseDateId(release.optCleanString("published_at"))

        val extractedBuild = extractBuildNumber(releaseName)
            ?: extractBuildNumber(bodyNotes)
            ?: 0
        val extractedVer = extractSemverString(releaseName)
            ?: extractSemverString(tagName)
            ?: extractSemverString(bodyNotes)
            ?: ""

        if (extractedBuild > 0 || extractedVer.isNotBlank()) {
            if (isNewerVersion(extractedBuild, extractedVer)) {
                val items = extractChangelogItems(null, bodyNotes)
                return ReleaseApiOutcome(
                    update = AgentUpdateInfo(
                        versionCode = if (extractedBuild > 0) extractedBuild else BuildConfig.VERSION_CODE + 1,
                        versionName = extractedVer.ifBlank { BuildConfig.VERSION_NAME },
                        downloadUrl = agentAssetUrl,
                        releaseNotes = bodyNotes.ifBlank { items.joinToString("\n") },
                        changelogItems = items,
                        releaseDate = publishedDate
                    ),
                    confirmedUpToDate = true
                )
            }
            confirmedUpToDate = true
        }
        return ReleaseApiOutcome(null, confirmedUpToDate)
    }

    private fun compareCandidate(a: AgentUpdateInfo, b: AgentUpdateInfo): Int {
        if (a.versionCode != b.versionCode) return a.versionCode.compareTo(b.versionCode)
        return compareSemver(a.versionName, b.versionName)
    }

    private fun extractBuildNumber(text: String): Int? {
        if (text.isBlank()) return null
        val match = Regex("""(?:Build|build)\s*[:#]?\s*(\d{2,6})""").find(text)
        return match?.groupValues?.getOrNull(1)?.toIntOrNull()
    }

    private fun extractSemverString(text: String): String? {
        if (text.isBlank()) return null
        val match = Regex("""(?i)\bv?(\d+\.\d+\.\d+(?:\.\d+)?)\b""").find(text)
        return match?.groupValues?.getOrNull(1)
    }

    private fun hasValidManifestVersion(json: JSONObject): Boolean {
        val code = if (json.isNull("versionCode")) 0 else json.optInt("versionCode", 0)
        val name = json.optCleanString("versionName")
        return code > 0 || parseNumericParts(name).isNotEmpty()
    }

    private fun parseManifestUpdateInfo(json: JSONObject, fallbackPublishedAt: String = ""): AgentUpdateInfo? {
        val remoteCode = if (json.isNull("versionCode")) 0 else json.optInt("versionCode", 0)
        val remoteName = json.optCleanString("versionName")
        val apkUrl = json.optCleanString("agentUrl")
        val notes = json.optCleanString("releaseNotes")
        val changelogArr = json.optJSONArray("changelog")
        val items = extractChangelogItems(changelogArr, notes)
        val releaseDate = formatReleaseDateId(
            json.optCleanString("releaseDate")
                .ifBlank { json.optCleanString("backendUpdatedAt") }
                .ifBlank { fallbackPublishedAt }
        )

        if (isTrustedGithubUrl(apkUrl) && (remoteCode > 0 || remoteName.isNotBlank()) && isNewerVersion(remoteCode, remoteName)) {
            return AgentUpdateInfo(
                versionCode = if (remoteCode > 0) remoteCode else BuildConfig.VERSION_CODE + 1,
                versionName = remoteName.ifBlank { "1.1.$remoteCode" },
                downloadUrl = apkUrl,
                releaseNotes = notes.ifBlank { items.joinToString("\n") },
                changelogItems = items,
                releaseDate = releaseDate
            )
        }
        return null
    }

    private fun formatReleaseDateId(raw: String): String {
        val trimmed = raw.trim()
        if (trimmed.isBlank()) return ""
        val months = listOf("Jan", "Feb", "Mar", "Apr", "Mei", "Jun", "Jul", "Agu", "Sep", "Okt", "Nov", "Des")
        val wibTz = TimeZone.getTimeZone("Asia/Jakarta")
        val isoFormats = listOf(
            "yyyy-MM-dd'T'HH:mm:ss.SSSX",
            "yyyy-MM-dd'T'HH:mm:ssX",
            "yyyy-MM-dd'T'HH:mm:ss.SSS'Z'",
            "yyyy-MM-dd'T'HH:mm:ss'Z'"
        )
        for (pattern in isoFormats) {
            val parsedDate = runCatching {
                SimpleDateFormat(pattern, Locale.US).apply {
                    timeZone = TimeZone.getTimeZone("UTC")
                }.parse(trimmed)
            }.getOrNull()
            if (parsedDate != null) {
                val cal = Calendar.getInstance(wibTz).apply { time = parsedDate }
                val day = cal.get(Calendar.DAY_OF_MONTH)
                val monthName = months.getOrNull(cal.get(Calendar.MONTH)) ?: break
                val year = cal.get(Calendar.YEAR)
                return "$day $monthName $year"
            }
        }
        val isoMatch = Regex("""^(\d{4})-(\d{2})-(\d{2})""").find(trimmed)
        if (isoMatch != null) {
            val year = isoMatch.groupValues[1]
            val monthIdx = isoMatch.groupValues[2].toIntOrNull()?.minus(1) ?: -1
            val day = isoMatch.groupValues[3].toIntOrNull() ?: return trimmed
            val monthName = months.getOrNull(monthIdx) ?: return trimmed
            return "$day $monthName $year"
        }
        return trimmed
    }

    private fun isTrustedGithubUrl(rawUrl: String): Boolean {
        if (rawUrl.isBlank()) return false
        val uri = runCatching { Uri.parse(rawUrl) }.getOrNull() ?: return false
        if (!uri.scheme.equals("https", ignoreCase = true)) return false
        val host = uri.host?.lowercase() ?: return false
        return host == "github.com" ||
            host == "objects.githubusercontent.com" ||
            host == "release-assets.githubusercontent.com" ||
            host == "github-releases.githubusercontent.com" ||
            host.endsWith(".githubusercontent.com")
    }

    private fun JSONObject.optCleanString(key: String): String {
        if (isNull(key)) return ""
        val raw = optString(key, "").trim()
        return if (raw.equals("null", ignoreCase = true) || raw.equals("undefined", ignoreCase = true)) "" else raw
    }

    fun isNewerVersion(remoteCode: Int, remoteName: String): Boolean {
        if (remoteCode > 0) return remoteCode > BuildConfig.VERSION_CODE
        return compareSemver(remoteName, BuildConfig.VERSION_NAME) > 0
    }

    private fun compareSemver(remote: String, local: String): Int {
        val rParts = parseNumericParts(remote)
        val lParts = parseNumericParts(local)
        if (rParts.isEmpty() || lParts.isEmpty()) return 0
        val count = maxOf(rParts.size, lParts.size)
        for (i in 0 until count) {
            val rv = rParts.getOrElse(i) { 0 }
            val lv = lParts.getOrElse(i) { 0 }
            if (rv != lv) return rv.compareTo(lv)
        }
        return 0
    }

    private fun parseNumericParts(version: String): List<Int> {
        val cleaned = version.trim().removePrefix("v").removePrefix("V")
        if (cleaned.isBlank() || !cleaned.first().isDigit()) return emptyList()
        return cleaned.split(".", "-", "_")
            .mapNotNull { seg -> seg.takeWhile { it.isDigit() }.toIntOrNull() }
    }

    private fun extractChangelogItems(changelogArr: JSONArray?, rawNotes: String): List<String> {
        val out = mutableListOf<String>()
        if (changelogArr != null) {
            for (i in 0 until changelogArr.length()) {
                val item = changelogArr.optString(i).trim()
                if (item.isNotBlank()) out.add(item)
            }
        }
        if (out.isEmpty() && rawNotes.isNotBlank()) {
            rawNotes.lines()
                .map { it.trim().removePrefix("-").removePrefix("*").removePrefix("•").trim() }
                .filter { line ->
                    line.isNotBlank() &&
                        !line.startsWith("#") &&
                        !line.startsWith("**") &&
                        !line.startsWith("Pembaruan otomatis", ignoreCase = true) &&
                        !line.startsWith("Pembaruan NEXUS REMOTE vundefined", ignoreCase = true) &&
                        !line.startsWith("Pembaruan GHOSTECK REMOTE vundefined", ignoreCase = true) &&
                        !line.startsWith("APK rilis resmi", ignoreCase = true) &&
                        !line.startsWith("Controller (", ignoreCase = true) &&
                        !line.startsWith("Agen (", ignoreCase = true) &&
                        !line.startsWith("Agent (", ignoreCase = true) &&
                        !line.startsWith("Tanggal Rilis", ignoreCase = true) &&
                        !line.startsWith("Versi Build", ignoreCase = true)
                }
                .forEach { out.add(it) }
        }
        if (out.isEmpty()) {
            out.add("Perbaikan bug dan pembaruan pada versi terbaru.")
        }
        return out.distinct().take(6)
    }

    private fun extractGithubOwnerRepo(url: String): String {
        val match = Regex("""github\.com/([^/]+/[^/]+)/""", RegexOption.IGNORE_CASE).find(url)
        val parsed = match?.groupValues?.getOrNull(1)?.takeIf { it.isNotBlank() }
        if (parsed == null || parsed.equals("gunXofficial/NEXUS-REMOTE", ignoreCase = true)) {
            return DEFAULT_GITHUB_REPO
        }
        return parsed
    }

    fun hasDeviceOwnerPrivilege(): Boolean = isDeviceOwnerApp()

    fun getApkVersionCode(file: File): Long {
        if (!file.exists()) return -1L
        val pkgInfo = runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                context.packageManager.getPackageArchiveInfo(
                    file.absolutePath,
                    PackageManager.PackageInfoFlags.of(0)
                )
            } else {
                @Suppress("DEPRECATION")
                context.packageManager.getPackageArchiveInfo(file.absolutePath, 0)
            }
        }.getOrNull() ?: return -1L
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            pkgInfo.longVersionCode
        } else {
            @Suppress("DEPRECATION")
            pkgInfo.versionCode.toLong()
        }
    }

    fun purgeStaleUpdateFiles(forceAll: Boolean = false) {
        val dir = File(context.cacheDir, "updates")
        val outFile = File(dir, "nexus-agent-update.apk")
        val partFile = File(dir, "nexus-agent-update.apk.part")
        val readyCode = prefs.getInt(KEY_READY_VERSION_CODE, 0)
        val pendingCode = prefs.getInt(KEY_PENDING_VERSION_CODE, 0)
        val partCode = prefs.getInt(KEY_PART_VERSION_CODE, 0)
        val currentCode = BuildConfig.VERSION_CODE

        val apkFileVer = if (outFile.exists()) getApkVersionCode(outFile) else -1L
        val apkIsStale = apkFileVer > 0L && apkFileVer <= currentCode.toLong()

        if (forceAll || apkIsStale || (readyCode > 0 && readyCode <= currentCode)) {
            runCatching { if (outFile.exists()) outFile.delete() }
            prefs.edit().remove(KEY_READY_VERSION_CODE).apply()
        }
        if (forceAll || (partCode > 0 && partCode <= currentCode)) {
            runCatching { if (partFile.exists()) partFile.delete() }
            clearPartMetadata()
        }
        if (forceAll || (pendingCode > 0 && pendingCode <= currentCode)) {
            clearPendingInstall()
        }
        val promptedCode = prefs.getInt(KEY_LAST_PROMPTED_VERSION_CODE, 0)
        if (forceAll || (promptedCode > 0 && promptedCode <= currentCode)) {
            prefs.edit()
                .remove(KEY_LAST_PROMPTED_VERSION_CODE)
                .remove(KEY_LAST_PROMPTED_AT_MS)
                .apply()
        }
    }

    fun markPromptedInstall(versionCode: Int) {
        if (versionCode <= 0) return
        prefs.edit()
            .putInt(KEY_LAST_PROMPTED_VERSION_CODE, versionCode)
            .putLong(KEY_LAST_PROMPTED_AT_MS, System.currentTimeMillis())
            .apply()
    }

    fun hasRecentlyPromptedInstall(versionCode: Int, cooldownMs: Long = 20 * 60 * 1000L): Boolean {
        if (versionCode <= 0) return false
        val savedCode = prefs.getInt(KEY_LAST_PROMPTED_VERSION_CODE, 0)
        if (savedCode != versionCode) return false
        val savedAt = prefs.getLong(KEY_LAST_PROMPTED_AT_MS, 0L)
        return System.currentTimeMillis() - savedAt < cooldownMs
    }

    fun getValidCachedApk(versionCode: Int): File? {
        if (versionCode <= BuildConfig.VERSION_CODE) {
            purgeStaleUpdateFiles(forceAll = false)
            return null
        }
        val dir = File(context.cacheDir, "updates")
        val outFile = File(dir, "nexus-agent-update.apk")
        val cachedCode = prefs.getInt(KEY_READY_VERSION_CODE, prefs.getInt(KEY_PENDING_VERSION_CODE, 0))
        if (cachedCode != versionCode || !outFile.exists() || !isValidApkArchive(outFile)) return null
        val apkCode = getApkVersionCode(outFile)
        if (apkCode > 0L && apkCode <= BuildConfig.VERSION_CODE.toLong()) {
            purgeStaleUpdateFiles(forceAll = false)
            return null
        }
        return outFile
    }

    fun getSavedPartProgressPct(versionCode: Int, url: String): Int? {
        val partFile = File(File(context.cacheDir, "updates"), "nexus-agent-update.apk.part")
        if (!partFile.exists() || partFile.length() <= 0L) return null
        val savedCode = prefs.getInt(KEY_PART_VERSION_CODE, 0)
        val savedUrl = prefs.getString(KEY_PART_URL, "").orEmpty()
        if ((versionCode > 0 && savedCode != versionCode) || savedUrl != url) return null
        val savedTotal = prefs.getLong(KEY_PART_TOTAL_BYTES, 0L)
        return if (savedTotal > 0L) ((partFile.length() * 100L) / savedTotal).toInt().coerceIn(1, 99) else null
    }

    private fun clearPartMetadata() {
        prefs.edit()
            .remove(KEY_PART_VERSION_CODE)
            .remove(KEY_PART_URL)
            .remove(KEY_PART_TOTAL_BYTES)
            .apply()
    }

    suspend fun downloadApk(
        url: String,
        versionCode: Int = 0,
        onProgress: (Int) -> Unit
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            require(isTrustedGithubUrl(url)) { "URL unduhan APK tidak diizinkan (wajib HTTPS GitHub resmi)." }
            val dir = File(context.cacheDir, "updates").apply { mkdirs() }
            val outFile = File(dir, "nexus-agent-update.apk")
            val partFile = File(dir, "nexus-agent-update.apk.part")

            // Jika berkas lengkap untuk versi ini sudah valid di cache, langsung pakai tanpa unduh ulang
            if (versionCode > 0 && outFile.exists() &&
                prefs.getInt(KEY_READY_VERSION_CODE, 0) == versionCode &&
                isValidApkArchive(outFile)
            ) {
                onProgress(100)
                return@runCatching outFile
            }

            // Cek apakah file parsial cocok dengan versi & URL yang sedang diminta
            val savedCode = prefs.getInt(KEY_PART_VERSION_CODE, 0)
            val savedUrl = prefs.getString(KEY_PART_URL, "").orEmpty()
            val matchesPart = (versionCode <= 0 || savedCode == versionCode) && savedUrl == url
            if (!matchesPart) {
                if (partFile.exists()) partFile.delete()
                clearPartMetadata()
            }

            var attempt = 0
            while (attempt < 2) {
                attempt++
                var existingBytes = if (partFile.exists()) partFile.length() else 0L
                val reqBuilder = Request.Builder()
                    .url(url)
                    .cacheControl(CacheControl.FORCE_NETWORK)
                    .header("User-Agent", USER_AGENT)
                    .get()
                if (existingBytes > 0L) {
                    reqBuilder.header("Range", "bytes=$existingBytes-")
                }

                var shouldRetryFromZero = false
                downloadClient.newCall(reqBuilder.build()).execute().use { res ->
                    if (res.code == 416 && existingBytes > 0L) {
                        // File parsial sudah mencapai akhir atau offset tidak valid
                        if (outFile.exists()) outFile.delete()
                        val moved = partFile.renameTo(outFile) || runCatching {
                            partFile.copyTo(outFile, overwrite = true)
                            partFile.delete()
                            true
                        }.getOrDefault(false)
                        if (moved && isValidApkArchive(outFile)) {
                            clearPartMetadata()
                            if (versionCode > 0) prefs.edit().putInt(KEY_READY_VERSION_CODE, versionCode).apply()
                            onProgress(100)
                            return@runCatching outFile
                        }
                        if (partFile.exists()) partFile.delete()
                        if (outFile.exists()) outFile.delete()
                        clearPartMetadata()
                        shouldRetryFromZero = true
                        return@use
                    }

                    if (!res.isSuccessful) {
                        throw IllegalStateException("Gagal mengunduh APK pembaruan (kode ${res.code})")
                    }
                    val body = res.body ?: throw IllegalStateException("Berkas APK pembaruan kosong")
                    val append = res.code == 206 && existingBytes > 0L
                    if (!append && existingBytes > 0L) {
                        existingBytes = 0L
                        if (partFile.exists()) partFile.delete()
                    }
                    val contentRangeTotal = res.header("Content-Range")
                        ?.substringAfterLast("/")
                        ?.trim()
                        ?.toLongOrNull()
                        ?: 0L
                    val total = when {
                        contentRangeTotal > 0L -> contentRangeTotal
                        body.contentLength() > 0L -> existingBytes + body.contentLength()
                        else -> 0L
                    }

                    prefs.edit()
                        .putInt(KEY_PART_VERSION_CODE, versionCode)
                        .putString(KEY_PART_URL, url)
                        .putLong(KEY_PART_TOTAL_BYTES, total)
                        .apply()

                    var downloaded = existingBytes
                    var lastReportedPct = -1
                    if (total > 0L && downloaded > 0L) {
                        val initPct = ((downloaded * 100L) / total).toInt().coerceIn(0, 99)
                        lastReportedPct = initPct
                        onProgress(initPct)
                    }

                    val buf = ByteArray(16 * 1024)
                    body.byteStream().use { input ->
                        FileOutputStream(partFile, append).use { output ->
                            while (true) {
                                val read = input.read(buf)
                                if (read == -1) break
                                output.write(buf, 0, read)
                                downloaded += read
                                val pct = if (total > 0L) {
                                    ((downloaded * 100L) / total).toInt().coerceIn(0, 100)
                                } else {
                                    ((downloaded / 350_000L).toInt() * 2).coerceIn(2, 95)
                                }
                                if (pct != lastReportedPct) {
                                    lastReportedPct = pct
                                    onProgress(pct)
                                }
                            }
                            output.flush()
                        }
                    }
                }

                if (shouldRetryFromZero) continue

                if (outFile.exists()) outFile.delete()
                val finalized = partFile.renameTo(outFile) || runCatching {
                    partFile.copyTo(outFile, overwrite = true)
                    partFile.delete()
                    true
                }.getOrDefault(false)
                if (!finalized || !isValidApkArchive(outFile)) {
                    if (outFile.exists()) outFile.delete()
                    if (partFile.exists()) partFile.delete()
                    clearPartMetadata()
                    throw IllegalStateException("Berkas APK yang diunduh rusak atau bukan paket GHOSTECK yang valid.")
                }
                clearPartMetadata()
                if (versionCode > 0) {
                    prefs.edit().putInt(KEY_READY_VERSION_CODE, versionCode).apply()
                }
                onProgress(100)
                return@runCatching outFile
            }
            throw IllegalStateException("Gagal menyelesaikan unduhan APK pembaruan.")
        }
    }

    fun isValidApkArchive(file: File): Boolean {
        if (!file.exists() || file.length() < 500_000L) return false
        val hasZipMagic = runCatching {
            file.inputStream().use { ins ->
                val b0 = ins.read()
                val b1 = ins.read()
                b0 == 0x50 && b1 == 0x4B
            }
        }.getOrDefault(false)
        if (!hasZipMagic) return false

        val pkgInfo = runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                context.packageManager.getPackageArchiveInfo(
                    file.absolutePath,
                    PackageManager.PackageInfoFlags.of(0)
                )
            } else {
                @Suppress("DEPRECATION")
                context.packageManager.getPackageArchiveInfo(file.absolutePath, 0)
            }
        }.getOrNull()
        return pkgInfo == null || pkgInfo.packageName == context.packageName
    }

    fun canInstallPackages(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            context.packageManager.canRequestPackageInstalls()
        } else {
            true
        }
    }

    fun openInstallPermissionSettings() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val intent = Intent(
                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                Uri.parse("package:${context.packageName}")
            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
        }
    }

    fun savePendingInstall(apkFile: File, info: AgentUpdateInfo, waitingPermission: Boolean) {
        prefs.edit()
            .putString(KEY_PENDING_APK_PATH, apkFile.absolutePath)
            .putInt(KEY_PENDING_VERSION_CODE, info.versionCode)
            .putString(KEY_PENDING_VERSION_NAME, info.versionName)
            .putString(KEY_PENDING_DOWNLOAD_URL, info.downloadUrl)
            .putString(KEY_PENDING_NOTES, info.releaseNotes)
            .putString(KEY_PENDING_CHANGELOG, JSONArray(info.changelogItems).toString())
            .putString(KEY_PENDING_RELEASE_DATE, info.releaseDate)
            .putBoolean(KEY_WAITING_PERMISSION, waitingPermission)
            .apply()
    }

    fun clearPendingInstall() {
        prefs.edit()
            .remove(KEY_PENDING_APK_PATH)
            .remove(KEY_PENDING_VERSION_CODE)
            .remove(KEY_PENDING_VERSION_NAME)
            .remove(KEY_PENDING_DOWNLOAD_URL)
            .remove(KEY_PENDING_NOTES)
            .remove(KEY_PENDING_CHANGELOG)
            .remove(KEY_PENDING_RELEASE_DATE)
            .putBoolean(KEY_WAITING_PERMISSION, false)
            .apply()
    }

    fun loadPendingInstall(): Pair<File, AgentUpdateInfo>? {
        val waiting = prefs.getBoolean(KEY_WAITING_PERMISSION, false)
        if (!waiting) return null
        val path = prefs.getString(KEY_PENDING_APK_PATH, null) ?: return null
        val file = File(path)
        if (!isValidApkArchive(file)) {
            purgeStaleUpdateFiles(forceAll = false)
            clearPendingInstall()
            return null
        }
        val code = prefs.getInt(KEY_PENDING_VERSION_CODE, 0)
        val name = prefs.getString(KEY_PENDING_VERSION_NAME, "").orEmpty()
        val url = prefs.getString(KEY_PENDING_DOWNLOAD_URL, "").orEmpty()
        val notes = prefs.getString(KEY_PENDING_NOTES, "").orEmpty()
        val releaseDate = prefs.getString(KEY_PENDING_RELEASE_DATE, "").orEmpty()
        val changelogRaw = prefs.getString(KEY_PENDING_CHANGELOG, "[]").orEmpty()
        val arr = runCatching { JSONArray(changelogRaw) }.getOrNull()
        val items = extractChangelogItems(arr, notes)
        val apkVer = getApkVersionCode(file)
        if (name.isBlank() || !isNewerVersion(code, name) || (apkVer > 0L && apkVer <= BuildConfig.VERSION_CODE.toLong())) {
            purgeStaleUpdateFiles(forceAll = true)
            return null
        }
        return file to AgentUpdateInfo(
            versionCode = code,
            versionName = name,
            downloadUrl = url,
            releaseNotes = notes,
            changelogItems = items,
            releaseDate = releaseDate
        )
    }

    fun hasInternetConnection(): Boolean {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return false
        val network = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(network) ?: return false
        val hasTransport = caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
            caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) ||
            caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)
        return hasTransport && caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }

    private fun isDeviceOwnerApp(): Boolean {
        val dpm = context.getSystemService(Context.DEVICE_POLICY_SERVICE) as? DevicePolicyManager ?: return false
        return runCatching { dpm.isDeviceOwnerApp(context.packageName) }.getOrDefault(false)
    }

    suspend fun performSilentBackgroundAutoUpdate(serverBaseUrl: String? = null): Boolean {
        if (!hasInternetConnection()) return false
        val now = System.currentTimeMillis()
        val lastCheckAt = prefs.getLong(KEY_BG_LAST_CHECK_AT, 0L)
        if (now - lastCheckAt < 5 * 60 * 1000L) {
            // Tetap coba pasang APK pending jika izin baru saja aktif
            val pending = loadPendingInstall()
            if (pending != null && (canInstallPackages() || isDeviceOwnerApp())) {
                val lastInstallTry = prefs.getLong(KEY_BG_LAST_INSTALL_TRY_AT, 0L)
                if (now - lastInstallTry >= 3 * 60 * 1000L) {
                    prefs.edit().putLong(KEY_BG_LAST_INSTALL_TRY_AT, now).apply()
                    return installApk(pending.first).isSuccess
                }
            }
            return false
        }
        prefs.edit().putLong(KEY_BG_LAST_CHECK_AT, now).apply()

        val info = checkForUpdate(serverBaseUrl).getOrNull() ?: return false
        val existingPending = loadPendingInstall()
        val apkFile = if (existingPending != null &&
            existingPending.second.versionCode == info.versionCode &&
            isValidApkArchive(existingPending.first)
        ) {
            existingPending.first
        } else {
            val cachedFile = File(File(context.cacheDir, "updates"), "nexus-agent-update.apk")
            if (cachedFile.exists() && isValidApkArchive(cachedFile) &&
                prefs.getInt(KEY_READY_VERSION_CODE, prefs.getInt(KEY_PENDING_VERSION_CODE, 0)) == info.versionCode
            ) {
                cachedFile
            } else {
                downloadApk(info.downloadUrl, info.versionCode) {}.getOrNull() ?: return false
            }
        }

        val canSilentOrPermitted = isDeviceOwnerApp() || canInstallPackages()
        if (!canSilentOrPermitted) {
            savePendingInstall(apkFile, info, waitingPermission = true)
            return false
        }

        val lastAttemptCode = prefs.getInt(KEY_BG_LAST_INSTALL_CODE, 0)
        val lastInstallTry = prefs.getLong(KEY_BG_LAST_INSTALL_TRY_AT, 0L)
        if (lastAttemptCode == info.versionCode && now - lastInstallTry < 15 * 60 * 1000L) {
            return false
        }

        savePendingInstall(apkFile, info, waitingPermission = false)
        prefs.edit()
            .putInt(KEY_BG_LAST_INSTALL_CODE, info.versionCode)
            .putLong(KEY_BG_LAST_INSTALL_TRY_AT, now)
            .apply()
        return installApk(apkFile).isSuccess
    }

    suspend fun installApk(apkFile: File): Result<Unit> = withContext(Dispatchers.IO) {
        if (!isValidApkArchive(apkFile)) {
            return@withContext Result.failure(IllegalStateException("Berkas APK tidak valid atau korup."))
        }
        val apkVer = getApkVersionCode(apkFile)
        if (apkVer > 0L && apkVer <= BuildConfig.VERSION_CODE.toLong()) {
            purgeStaleUpdateFiles(forceAll = true)
            return@withContext Result.failure(IllegalStateException("GHOSTECK sudah memakai versi terbaru."))
        }
        val deviceOwner = isDeviceOwnerApp()
        val packageInstallerAttempt = runCatching {
            val installer = context.packageManager.packageInstaller
            val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL).apply {
                setAppPackageName(context.packageName)
                setInstallReason(
                    if (deviceOwner) PackageManager.INSTALL_REASON_POLICY
                    else PackageManager.INSTALL_REASON_USER
                )
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED)
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                    runCatching { setRequestUpdateOwnership(true) }
                }
            }
            val sessionId = installer.createSession(params)
            val session = installer.openSession(sessionId)
            try {
                FileInputStream(apkFile).use { input ->
                    session.openWrite("nexus-agent-update", 0, apkFile.length()).use { out ->
                        input.copyTo(out, bufferSize = 32 * 1024)
                        session.fsync(out)
                    }
                }
                val callbackIntent = Intent(context, AgentUpdateInstallReceiver::class.java).apply {
                    action = ACTION_INSTALL_COMMIT
                }
                val piFlags = PendingIntent.FLAG_UPDATE_CURRENT or
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) PendingIntent.FLAG_MUTABLE else 0
                val statusPendingIntent = PendingIntent.getBroadcast(context, sessionId, callbackIntent, piFlags)
                session.commit(statusPendingIntent.intentSender)
            } catch (err: Throwable) {
                runCatching { session.abandon() }
                throw err
            }
        }
        if (packageInstallerAttempt.isSuccess) {
            return@withContext Result.success(Unit)
        }

        val viewAttempt = runCatching {
            val uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                apkFile
            )
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            val launchCtx = NexusAccessibilityService.instance ?: context
            launchCtx.startActivity(intent)
        }
        if (viewAttempt.isSuccess) {
            return@withContext Result.success(Unit)
        }

        val rootErr = viewAttempt.exceptionOrNull() ?: packageInstallerAttempt.exceptionOrNull()
        Result.failure(IllegalStateException(rootErr?.message ?: "Sistem menolak membuka pemasang APK."))
    }

    companion object {
        private const val DEFAULT_GITHUB_REPO = "Gunmnggda/NEXUS-REMOTE"
        private const val USER_AGENT = "GHOSTECK-AGENT-Updater/2.0"
        private const val PREFS_NAME = "nexus_agent_updater_prefs"
        private const val ACTION_INSTALL_COMMIT = "com.nexusremote.agent.UPDATE_INSTALL_COMMIT"
        private const val KEY_PENDING_APK_PATH = "pending_apk_path"
        private const val KEY_PENDING_VERSION_CODE = "pending_version_code"
        private const val KEY_PENDING_VERSION_NAME = "pending_version_name"
        private const val KEY_PENDING_DOWNLOAD_URL = "pending_download_url"
        private const val KEY_PENDING_NOTES = "pending_notes"
        private const val KEY_PENDING_CHANGELOG = "pending_changelog"
        private const val KEY_PENDING_RELEASE_DATE = "pending_release_date"
        private const val KEY_WAITING_PERMISSION = "waiting_install_permission"
        private const val KEY_BG_LAST_CHECK_AT = "bg_last_check_at"
        private const val KEY_BG_LAST_INSTALL_TRY_AT = "bg_last_install_try_at"
        private const val KEY_BG_LAST_INSTALL_CODE = "bg_last_install_code"
        private const val KEY_LAST_PROMPTED_VERSION_CODE = "last_prompted_version_code"
        private const val KEY_LAST_PROMPTED_AT_MS = "last_prompted_at_ms"
        private const val KEY_PART_VERSION_CODE = "dl_part_version_code"
        private const val KEY_PART_URL = "dl_part_url"
        private const val KEY_PART_TOTAL_BYTES = "dl_part_total_bytes"
        private const val KEY_READY_VERSION_CODE = "dl_ready_version_code"
    }
}
