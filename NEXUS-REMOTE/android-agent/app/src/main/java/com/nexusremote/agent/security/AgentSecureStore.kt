package com.nexusremote.agent.security

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import org.json.JSONArray
import org.json.JSONObject
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

class AgentSecureStore(context: Context) {
    private val prefs: SharedPreferences

    init {
        val masterKey = MasterKey.Builder(context)
            .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
            .build()
        prefs = EncryptedSharedPreferences.create(
            context,
            "nexus_agent_secure_prefs",
            masterKey,
            EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
            EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
        )
    }

    var deviceId: String?
        get() = prefs.getString("device_id", null)
        set(value) = prefs.edit().putString("device_id", value).apply()

    var agentToken: String?
        get() = prefs.getString("agent_token", null)
        set(value) = prefs.edit().putString("agent_token", value).apply()

    var serverBaseUrl: String?
        get() = prefs.getString("server_base_url", null)
        set(value) = prefs.edit().putString("server_base_url", value).apply()

    // Intentionally NOT cleared inside clearPairingState() so a revoked device won't auto-reclaim the same invite
    var lastClaimedInviteCode: String?
        get() = prefs.getString("last_claimed_invite_code", null)
        set(value) = prefs.edit().putString("last_claimed_invite_code", value).apply()

    var lastEnforcementMode: String
        get() = prefs.getString("last_enforcement_mode", "NONE") ?: "NONE"
        set(value) = prefs.edit().putString("last_enforcement_mode", value).apply()

    var lastEnforcementError: String?
        get() = prefs.getString("last_enforcement_error", null)
        set(value) = prefs.edit().putString("last_enforcement_error", value).apply()

    var lastLockSyncAt: Long
        get() = prefs.getLong("last_lock_sync_at", 0L)
        set(value) = prefs.edit().putLong("last_lock_sync_at", value).apply()

    var permissionsSetupDone: Boolean
        get() = prefs.getBoolean("permissions_setup_done", false)
        set(value) = prefs.edit().putBoolean("permissions_setup_done", value).apply()

    var promptedRuntimePerms: Boolean
        get() = prefs.getBoolean("prompted_runtime_perms", false)
        set(value) = prefs.edit().putBoolean("prompted_runtime_perms", value).apply()

    var promptedBgLocation: Boolean
        get() = prefs.getBoolean("prompted_bg_location", false)
        set(value) = prefs.edit().putBoolean("prompted_bg_location", value).apply()

    var promptedAccessibility: Boolean
        get() = prefs.getBoolean("prompted_accessibility", false)
        set(value) = prefs.edit().putBoolean("prompted_accessibility", value).apply()

    var promptedBatteryOpt: Boolean
        get() = prefs.getBoolean("prompted_battery_opt", false)
        set(value) = prefs.edit().putBoolean("prompted_battery_opt", value).apply()

    var promptedOverlay: Boolean
        get() = prefs.getBoolean("prompted_overlay", false)
        set(value) = prefs.edit().putBoolean("prompted_overlay", value).apply()

    var promptedAdmin: Boolean
        get() = prefs.getBoolean("prompted_admin", false)
        set(value) = prefs.edit().putBoolean("prompted_admin", value).apply()

    var promptedLiveProjection: Boolean
        get() = prefs.getBoolean("prompted_live_projection", false)
        set(value) = prefs.edit().putBoolean("prompted_live_projection", value).apply()

    var liveScreenAlwaysAllowed: Boolean
        get() = prefs.getBoolean("live_screen_always_allowed", false)
        set(value) = prefs.edit().putBoolean("live_screen_always_allowed", value).apply()

    var liveControlAlwaysAllowed: Boolean
        get() = prefs.getBoolean("live_control_always_allowed", false)
        set(value) = prefs.edit().putBoolean("live_control_always_allowed", value).apply()

    private val themePrefs: SharedPreferences =
        context.getSharedPreferences("nexus_agent_theme_prefs", Context.MODE_PRIVATE)

    private fun normalizeAgentHue(degrees: Float): Float {
        if (!degrees.isFinite()) return 0f
        var h = degrees % 360f
        if (h < 0f) h += 360f
        return h
    }

    private fun readThemeFloat(key: String, default: Float): Float {
        return when {
            themePrefs.contains(key) -> themePrefs.getFloat(key, default)
            prefs.contains(key) -> {
                val legacy = prefs.getFloat(key, default)
                themePrefs.edit().putFloat(key, legacy).commit()
                legacy
            }
            else -> default
        }
    }

    var agentThemeStyle: String
        get() {
            val raw = themePrefs.getString("agent_theme_style", null)
                ?: prefs.getString("agent_theme_style", null)
                ?: "KACA_BENING"
            val normalized = when (raw.uppercase()) {
                "AURORA_BIRU", "SIAN_ELEKTRIK" -> "KACA_CAIR_BENING"
                "MANGA_KERTAS_KOMIK",
                "KACA_GELAP_ANIME",
                "KACA_BENING",
                "KACA_CAIR_BENING",
                "KACA_BIRU_ROBOT",
                "DETEKTIF_CONAN_KOMIK",
                "SAITAMA_KOMIK",
                "PUTRI_PITA_MERAH" -> raw.uppercase()
                else -> "KACA_BENING"
            }
            // Non-destructive sync: preserve the user's saved theme across APK updates
            if (!themePrefs.contains("agent_theme_style") || raw.uppercase() != normalized) {
                themePrefs.edit()
                    .putInt("agent_theme_schema", 4)
                    .putString("agent_theme_style", normalized)
                    .commit()
            }
            return normalized
        }
        set(value) {
            themePrefs.edit()
                .putInt("agent_theme_schema", 4)
                .putString("agent_theme_style", value)
                .commit()
        }

    var agentThemeHueShift: Float
        get() = normalizeAgentHue(readThemeFloat("agent_theme_hue_shift", 0f))
        set(value) {
            themePrefs.edit()
                .putFloat("agent_theme_hue_shift", normalizeAgentHue(value))
                .commit()
        }

    var agentGlassTransparency: Float
        get() = readThemeFloat("agent_glass_transparency", 0.85f).coerceIn(0.15f, 0.95f)
        set(value) {
            themePrefs.edit()
                .putFloat("agent_glass_transparency", value.coerceIn(0.15f, 0.95f))
                .commit()
        }

    var agentGlassBlur: Float
        get() = readThemeFloat("agent_glass_blur", 24f).coerceIn(0f, 36f)
        set(value) {
            themePrefs.edit()
                .putFloat("agent_glass_blur", value.coerceIn(0f, 36f))
                .commit()
        }

    var agentBorderOpacity: Float
        get() = readThemeFloat("agent_border_opacity", 0.40f).coerceIn(0.08f, 0.68f)
        set(value) {
            themePrefs.edit()
                .putFloat("agent_border_opacity", value.coerceIn(0.08f, 0.68f))
                .commit()
        }

    var agentGlowIntensity: Float
        get() = readThemeFloat("agent_glow_intensity", 0.65f).coerceIn(0f, 1f)
        set(value) {
            themePrefs.edit()
                .putFloat("agent_glow_intensity", value.coerceIn(0f, 1f))
                .commit()
        }

    var agentGlassRadius: Float
        get() = readThemeFloat("agent_glass_radius", 24f).coerceIn(12f, 32f)
        set(value) {
            themePrefs.edit()
                .putFloat("agent_glass_radius", value.coerceIn(12f, 32f))
                .commit()
        }

    fun getGeofencesJson(): String = prefs.getString("synced_geofences_json", "[]") ?: "[]"

    fun setGeofencesJson(rawJson: String) {
        prefs.edit().putString("synced_geofences_json", rawJson).apply()
    }

    fun getGeofenceStatusMap(): MutableMap<String, String> {
        val raw = prefs.getString("geofence_status_map", "{}") ?: "{}"
        val obj = runCatching { JSONObject(raw) }.getOrElse { JSONObject() }
        val out = mutableMapOf<String, String>()
        val keys = obj.keys()
        while (keys.hasNext()) {
            val k = keys.next()
            out[k] = obj.optString(k, "UNKNOWN")
        }
        return out
    }

    fun saveGeofenceStatusMap(map: Map<String, String>) {
        val obj = JSONObject()
        map.forEach { (k, v) -> obj.put(k, v) }
        prefs.edit().putString("geofence_status_map", obj.toString()).apply()
    }

    fun getLastLocationJson(): JSONObject? {
        val raw = prefs.getString("last_location_json", null) ?: return null
        return runCatching { JSONObject(raw) }.getOrNull()
    }

    fun saveLastLocationJson(obj: JSONObject) {
        prefs.edit().putString("last_location_json", obj.toString()).apply()
    }

    fun getLockedPackages(): Set<String> {
        val raw = prefs.getString("locked_packages", "[]") ?: "[]"
        val arr = JSONArray(raw)
        return buildSet {
            for (i in 0 until arr.length()) add(arr.getString(i))
        }
    }

    fun isPackageLocked(packageName: String): Boolean = getLockedPackages().contains(packageName)

    fun setAppSchedulesJson(rawJson: String) {
        prefs.edit().putString("app_schedules_json", rawJson).apply()
    }

    fun getAppSchedulesJson(): String = prefs.getString("app_schedules_json", "[]") ?: "[]"

    fun setAppDailyLimitsJson(rawJson: String) {
        prefs.edit().putString("app_daily_limits_json", rawJson).apply()
    }

    fun getAppDailyLimitsJson(): String = prefs.getString("app_daily_limits_json", "[]") ?: "[]"

    private fun todayDateKey(): String {
        val cal = java.util.Calendar.getInstance()
        return "%04d-%02d-%02d".format(
            cal.get(java.util.Calendar.YEAR),
            cal.get(java.util.Calendar.MONTH) + 1,
            cal.get(java.util.Calendar.DAY_OF_MONTH)
        )
    }

    fun addUsageMillis(packageName: String, deltaMs: Long) {
        if (packageName.isBlank() || deltaMs <= 0L) return
        val today = todayDateKey()
        val storedDate = prefs.getString("usage_date_key", null)
        val raw = if (storedDate == today) prefs.getString("usage_ms_map", "{}") ?: "{}" else "{}"
        val obj = runCatching { JSONObject(raw) }.getOrElse { JSONObject() }
        val prev = obj.optLong(packageName, 0L)
        obj.put(packageName, prev + deltaMs.coerceAtMost(60_000L))
        prefs.edit()
            .putString("usage_date_key", today)
            .putString("usage_ms_map", obj.toString())
            .apply()
    }

    fun getTodayUsageMinutes(packageName: String): Int {
        val today = todayDateKey()
        if (prefs.getString("usage_date_key", null) != today) return 0
        val raw = prefs.getString("usage_ms_map", "{}") ?: "{}"
        val obj = runCatching { JSONObject(raw) }.getOrNull() ?: return 0
        return (obj.optLong(packageName, 0L) / 60_000L).toInt()
    }

    fun isPackageBlockedByRule(packageName: String): Boolean {
        if (packageName.isBlank()) return false
        // Check active time schedules (supports overnight windows like 21:00–06:00)
        val schedRaw = getAppSchedulesJson()
        val schedArr = runCatching { JSONArray(schedRaw) }.getOrNull()
        if (schedArr != null && schedArr.length() > 0) {
            val cal = java.util.Calendar.getInstance()
            val todayDow = cal.get(java.util.Calendar.DAY_OF_WEEK) - 1 // 0=Sun..6=Sat
            val nowMin = cal.get(java.util.Calendar.HOUR_OF_DAY) * 60 + cal.get(java.util.Calendar.MINUTE)
            for (i in 0 until schedArr.length()) {
                val s = schedArr.optJSONObject(i) ?: continue
                if (!s.optBoolean("enabled", true)) continue
                val pkgs = s.optJSONArray("packages") ?: continue
                var containsPkg = false
                for (j in 0 until pkgs.length()) {
                    if (pkgs.optString(j) == packageName) { containsPkg = true; break }
                }
                if (!containsPkg) continue
                val days = s.optJSONArray("days")
                if (days != null && days.length() > 0) {
                    var dayMatch = false
                    for (j in 0 until days.length()) {
                        if (days.optInt(j, -1) == todayDow) { dayMatch = true; break }
                    }
                    if (!dayMatch) continue
                }
                val startParts = s.optString("startTime", "21:00").split(":")
                val endParts = s.optString("endTime", "06:00").split(":")
                val startMin = (startParts.getOrNull(0)?.toIntOrNull() ?: 21) * 60 + (startParts.getOrNull(1)?.toIntOrNull() ?: 0)
                val endMin = (endParts.getOrNull(0)?.toIntOrNull() ?: 6) * 60 + (endParts.getOrNull(1)?.toIntOrNull() ?: 0)
                val inside = if (startMin <= endMin) {
                    nowMin in startMin until endMin
                } else {
                    nowMin >= startMin || nowMin < endMin
                }
                if (inside) return true
            }
        }
        // Check daily screen-time limits
        val limitRaw = getAppDailyLimitsJson()
        val limitArr = runCatching { JSONArray(limitRaw) }.getOrNull()
        if (limitArr != null && limitArr.length() > 0) {
            val usedMin = getTodayUsageMinutes(packageName)
            for (i in 0 until limitArr.length()) {
                val l = limitArr.optJSONObject(i) ?: continue
                if (!l.optBoolean("enabled", true)) continue
                if (l.optString("packageName") == packageName) {
                    val maxMin = l.optInt("dailyLimitMinutes", 60)
                    if (maxMin > 0 && usedMin >= maxMin) return true
                }
            }
        }
        return false
    }

    fun isPackageEffectivelyBlocked(packageName: String): Boolean =
        isPackageLocked(packageName) || isPackageBlockedByRule(packageName)

    fun setLockedPackages(packages: Set<String>) {
        val arr = JSONArray(packages.toList())
        prefs.edit()
            .putString("locked_packages", arr.toString())
            .putLong("last_lock_sync_at", System.currentTimeMillis())
            .apply()
    }

    fun lockPackages(packages: Collection<String>) {
        val current = getLockedPackages().toMutableSet()
        current.addAll(packages)
        setLockedPackages(current)
    }

    fun unlockPackages(packages: Collection<String>) {
        val current = getLockedPackages().toMutableSet()
        current.removeAll(packages.toSet())
        setLockedPackages(current)
    }

    fun queuePendingOfflineUnlock(packageName: String) {
        val current = getPendingOfflineUnlocks().toMutableList()
        current.add(
            JSONObject()
                .put("packageName", packageName)
                .put("timestamp", System.currentTimeMillis())
        )
        prefs.edit().putString("pending_offline_unlocks", JSONArray(current).toString()).apply()
    }

    fun getPendingOfflineUnlocks(): List<JSONObject> {
        val raw = prefs.getString("pending_offline_unlocks", "[]") ?: "[]"
        val arr = JSONArray(raw)
        return List(arr.length()) { i -> arr.getJSONObject(i) }
    }

    fun clearPendingOfflineUnlocks() {
        prefs.edit().remove("pending_offline_unlocks").apply()
    }

    fun setOfflineEmergencyPin(pin: String) {
        val salt = ByteArray(16).also { SecureRandom().nextBytes(it) }
        val hash = pbkdf2(pin, salt)
        prefs.edit()
            .putString("emergency_salt_b64", android.util.Base64.encodeToString(salt, android.util.Base64.NO_WRAP))
            .putString("emergency_hash_b64", android.util.Base64.encodeToString(hash, android.util.Base64.NO_WRAP))
            .putInt("pin_failed_attempts", 0)
            .putLong("pin_lockout_until", 0L)
            .apply()
    }

    fun saveSyncedEmergencyPinHash(saltB64: String?, hashB64: String?) {
        if (saltB64.isNullOrBlank() || hashB64.isNullOrBlank()) return
        prefs.edit()
            .putString("emergency_salt_b64", saltB64)
            .putString("emergency_hash_b64", hashB64)
            .putInt("pin_failed_attempts", 0)
            .putLong("pin_lockout_until", 0L)
            .apply()
    }

    fun hasEmergencyPin(): Boolean =
        !prefs.getString("emergency_hash_b64", null).isNullOrBlank()

    sealed class PinCheckResult {
        object Success : PinCheckResult()
        data class Invalid(val remainingAttempts: Int) : PinCheckResult()
        data class LockedOut(val secondsRemaining: Long) : PinCheckResult()
        object NotConfigured : PinCheckResult()
    }

    fun verifyEmergencyPinOffline(pin: String): PinCheckResult {
        val saltB64 = prefs.getString("emergency_salt_b64", null)
        val hashB64 = prefs.getString("emergency_hash_b64", null)
        if (saltB64.isNullOrBlank() || hashB64.isNullOrBlank()) {
            return PinCheckResult.NotConfigured
        }

        val now = System.currentTimeMillis()
        val lockoutUntil = prefs.getLong("pin_lockout_until", 0L)
        if (lockoutUntil > now) {
            return PinCheckResult.LockedOut(((lockoutUntil - now) / 1000L).coerceAtLeast(1L))
        }

        val salt = android.util.Base64.decode(saltB64, android.util.Base64.NO_WRAP)
        val expected = android.util.Base64.decode(hashB64, android.util.Base64.NO_WRAP)
        val actual = pbkdf2(pin, salt)

        return if (MessageDigest.isEqual(expected, actual)) {
            prefs.edit().putInt("pin_failed_attempts", 0).putLong("pin_lockout_until", 0L).apply()
            PinCheckResult.Success
        } else {
            val fails = prefs.getInt("pin_failed_attempts", 0) + 1
            if (fails >= 5) {
                val until = now + 5 * 60 * 1000L
                prefs.edit().putInt("pin_failed_attempts", fails).putLong("pin_lockout_until", until).apply()
                PinCheckResult.LockedOut(300L)
            } else {
                prefs.edit().putInt("pin_failed_attempts", fails).apply()
                PinCheckResult.Invalid(5 - fails)
            }
        }
    }

    fun saveCustomLock(
        lockId: String,
        title: String,
        message: String,
        lockedBy: String,
        pinLength: Int,
        pbkdf2SaltB64: String,
        pbkdf2HashB64: String
    ) {
        if (pbkdf2SaltB64.isBlank() || pbkdf2HashB64.isBlank()) return
        val safeLen = pinLength.coerceIn(4, 8)
        prefs.edit()
            .putBoolean("custom_lock_active", true)
            .putString("custom_lock_id", lockId)
            .putString("custom_lock_title", title)
            .putString("custom_lock_message", message)
            .putString("custom_lock_by", lockedBy)
            .putInt("custom_lock_pin_length", safeLen)
            .putString("custom_lock_salt_b64", pbkdf2SaltB64)
            .putString("custom_lock_hash_b64", pbkdf2HashB64)
            .putInt("custom_lock_failed_attempts", 0)
            .putLong("custom_lock_lockout_until", 0L)
            .remove("pending_custom_unlock_id")
            .remove("pending_custom_unlock_method")
            .commit()
    }

    fun isCustomLockActive(): Boolean =
        prefs.getBoolean("custom_lock_active", false) &&
            !prefs.getString("custom_lock_hash_b64", null).isNullOrBlank()

    fun getCustomLockId(): String =
        prefs.getString("custom_lock_id", "") ?: ""

    fun getCustomLockTitle(): String =
        prefs.getString("custom_lock_title", "Perangkat Terkunci")?.takeIf { it.isNotBlank() } ?: "Perangkat Terkunci"

    fun getCustomLockMessage(): String =
        prefs.getString("custom_lock_message", "Masukkan PIN untuk melanjutkan.")
            ?.takeIf { it.isNotBlank() }
            ?: "Masukkan PIN untuk melanjutkan."

    fun getCustomLockLockedBy(): String =
        prefs.getString("custom_lock_by", "Pengendali GHOSTECK")?.takeIf { it.isNotBlank() } ?: "Pengendali GHOSTECK"

    fun getCustomLockPinLength(): Int =
        prefs.getInt("custom_lock_pin_length", 6).coerceIn(4, 8)

    fun verifyCustomLockPassword(password: String): PinCheckResult {
        val saltB64 = prefs.getString("custom_lock_salt_b64", null)
        val hashB64 = prefs.getString("custom_lock_hash_b64", null)
        if (saltB64.isNullOrBlank() || hashB64.isNullOrBlank()) {
            return PinCheckResult.NotConfigured
        }

        val now = System.currentTimeMillis()
        val lockoutUntil = prefs.getLong("custom_lock_lockout_until", 0L)
        if (lockoutUntil > now) {
            return PinCheckResult.LockedOut(((lockoutUntil - now) / 1000L).coerceAtLeast(1L))
        }

        val salt = android.util.Base64.decode(saltB64, android.util.Base64.NO_WRAP)
        val expected = android.util.Base64.decode(hashB64, android.util.Base64.NO_WRAP)
        val actual = pbkdf2(password, salt)

        return if (MessageDigest.isEqual(expected, actual)) {
            prefs.edit()
                .putInt("custom_lock_failed_attempts", 0)
                .putLong("custom_lock_lockout_until", 0L)
                .apply()
            PinCheckResult.Success
        } else {
            val fails = prefs.getInt("custom_lock_failed_attempts", 0) + 1
            if (fails >= 5) {
                val until = now + 60_000L
                prefs.edit()
                    .putInt("custom_lock_failed_attempts", fails)
                    .putLong("custom_lock_lockout_until", until)
                    .apply()
                PinCheckResult.LockedOut(60L)
            } else {
                prefs.edit().putInt("custom_lock_failed_attempts", fails).apply()
                PinCheckResult.Invalid(5 - fails)
            }
        }
    }

    fun clearCustomLock() {
        prefs.edit()
            .putBoolean("custom_lock_active", false)
            .remove("custom_lock_id")
            .remove("custom_lock_title")
            .remove("custom_lock_message")
            .remove("custom_lock_by")
            .remove("custom_lock_pin_length")
            .remove("custom_lock_salt_b64")
            .remove("custom_lock_hash_b64")
            .remove("custom_lock_failed_attempts")
            .remove("custom_lock_lockout_until")
            .commit()
    }

    fun saveActiveFullscreenMessage(
        title: String,
        body: String,
        sentBy: String,
        endsAtMs: Long
    ) {
        if (body.isBlank()) return
        prefs.edit()
            .putBoolean("fs_msg_active", true)
            .putString("fs_msg_title", title.ifBlank { "Pesan Penting" })
            .putString("fs_msg_body", body)
            .putString("fs_msg_sent_by", sentBy.ifBlank { "Pengendali GHOSTECK" })
            .putLong("fs_msg_ends_at_ms", endsAtMs)
            .commit()
    }

    fun isFullscreenMessageActive(): Boolean {
        val active = prefs.getBoolean("fs_msg_active", false)
        if (!active) return false
        val body = prefs.getString("fs_msg_body", "").orEmpty()
        if (body.isBlank()) {
            clearActiveFullscreenMessage()
            return false
        }
        val endsAt = prefs.getLong("fs_msg_ends_at_ms", 0L)
        if (endsAt > 0L && System.currentTimeMillis() >= endsAt) {
            clearActiveFullscreenMessage()
            return false
        }
        return true
    }

    fun getActiveFullscreenMessageTitle(): String =
        prefs.getString("fs_msg_title", "Pesan Penting")?.takeIf { it.isNotBlank() } ?: "Pesan Penting"

    fun getActiveFullscreenMessageBody(): String =
        prefs.getString("fs_msg_body", "").orEmpty()

    fun getActiveFullscreenMessageSentBy(): String =
        prefs.getString("fs_msg_sent_by", "Pengendali GHOSTECK")?.takeIf { it.isNotBlank() } ?: "Pengendali GHOSTECK"

    fun getActiveFullscreenMessageEndsAtMs(): Long =
        prefs.getLong("fs_msg_ends_at_ms", 0L)

    fun clearActiveFullscreenMessage() {
        prefs.edit()
            .putBoolean("fs_msg_active", false)
            .remove("fs_msg_title")
            .remove("fs_msg_body")
            .remove("fs_msg_sent_by")
            .remove("fs_msg_ends_at_ms")
            .commit()
    }

    fun setPendingCustomLockUnlock(lockId: String, method: String) {
        prefs.edit()
            .putString("pending_custom_unlock_id", lockId)
            .putString("pending_custom_unlock_method", method)
            .apply()
    }

    fun getPendingCustomLockUnlock(): Pair<String, String>? {
        val method = prefs.getString("pending_custom_unlock_method", null) ?: return null
        val id = prefs.getString("pending_custom_unlock_id", "") ?: ""
        return id to method
    }

    fun clearPendingCustomLockUnlock() {
        prefs.edit()
            .remove("pending_custom_unlock_id")
            .remove("pending_custom_unlock_method")
            .apply()
    }

    fun appendOfflineAudit(action: String, details: String) {
        val raw = prefs.getString("offline_audit", "[]") ?: "[]"
        val arr = JSONArray(raw)
        arr.put("${System.currentTimeMillis()}|$action|$details")
        prefs.edit().putString("offline_audit", arr.toString()).apply()
    }

    fun getOfflineAudits(): List<String> {
        val raw = prefs.getString("offline_audit", "[]") ?: "[]"
        val arr = JSONArray(raw)
        return List(arr.length()) { i -> arr.getString(i) }
    }

    fun clearOfflineAudits() {
        prefs.edit().remove("offline_audit").apply()
    }

    fun clearPairingState() {
        prefs.edit()
            .remove("device_id")
            .remove("agent_token")
            .remove("locked_packages")
            .remove("pending_offline_unlocks")
            .remove("offline_audit")
            .remove("synced_geofences_json")
            .remove("geofence_status_map")
            .remove("app_schedules_json")
            .remove("app_daily_limits_json")
            .remove("usage_date_key")
            .remove("usage_ms_map")
            .remove("last_location_json")
            .remove("last_lock_sync_at")
            .remove("last_enforcement_mode")
            .remove("last_enforcement_error")
            .remove("emergency_salt_b64")
            .remove("emergency_hash_b64")
            .remove("pin_failed_attempts")
            .remove("pin_lockout_until")
            .remove("custom_lock_active")
            .remove("custom_lock_id")
            .remove("custom_lock_title")
            .remove("custom_lock_message")
            .remove("custom_lock_by")
            .remove("custom_lock_pin_length")
            .remove("custom_lock_salt_b64")
            .remove("custom_lock_hash_b64")
            .remove("custom_lock_failed_attempts")
            .remove("custom_lock_lockout_until")
            .remove("fs_msg_active")
            .remove("fs_msg_title")
            .remove("fs_msg_body")
            .remove("fs_msg_sent_by")
            .remove("fs_msg_ends_at_ms")
            .remove("pending_custom_unlock_id")
            .remove("pending_custom_unlock_method")
            .remove("live_screen_always_allowed")
            .remove("live_control_always_allowed")
            .apply()
    }

    fun clearCredentials() {
        clearPairingState()
    }

    data class AgentActivityItem(
        val id: String,
        val timestamp: Long,
        val title: String,
        val details: String,
        val isAlert: Boolean
    )

    fun addActivityLog(title: String, details: String, isAlert: Boolean = false) {
        val raw = prefs.getString("agent_activity_logs", "[]") ?: "[]"
        val arr = runCatching { JSONArray(raw) }.getOrElse { JSONArray() }
        val next = JSONArray()
        next.put(
            JSONObject()
                .put("id", "${System.currentTimeMillis()}_${arr.length()}")
                .put("timestamp", System.currentTimeMillis())
                .put("title", title)
                .put("details", details)
                .put("isAlert", isAlert)
        )
        val keep = minOf(arr.length(), 19)
        for (i in 0 until keep) {
            next.put(arr.getJSONObject(i))
        }
        prefs.edit().putString("agent_activity_logs", next.toString()).apply()
    }

    fun getActivityLogs(): List<AgentActivityItem> {
        val raw = prefs.getString("agent_activity_logs", "[]") ?: "[]"
        val arr = runCatching { JSONArray(raw) }.getOrElse { JSONArray() }
        return List(arr.length()) { idx ->
            val obj = arr.getJSONObject(idx)
            AgentActivityItem(
                id = obj.optString("id", idx.toString()),
                timestamp = obj.optLong("timestamp", 0L),
                title = obj.optString("title", "Aktivitas"),
                details = obj.optString("details", ""),
                isAlert = obj.optBoolean("isAlert", false)
            )
        }
    }

    private fun pbkdf2(pin: String, salt: ByteArray): ByteArray {
        val spec = PBEKeySpec(pin.toCharArray(), salt, 120_000, 256)
        return SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
    }
}
