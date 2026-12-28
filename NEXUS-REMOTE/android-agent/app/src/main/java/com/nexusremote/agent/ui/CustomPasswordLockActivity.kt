package com.nexusremote.agent.ui

import android.app.admin.DevicePolicyManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.activity.compose.setContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Backspace
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.nexusremote.agent.security.AgentSecureStore
import com.nexusremote.agent.service.NexusForegroundService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale
import kotlin.math.roundToInt

class CustomPasswordLockActivity : ComponentActivity() {
    companion object {
        const val ACTION_DISMISS = "com.nexusremote.agent.ACTION_DISMISS_CUSTOM_PASSWORD_LOCK"
        const val EXTRA_TITLE = "extra_title"
        const val EXTRA_MESSAGE = "extra_message"
        const val EXTRA_LOCKED_BY = "extra_locked_by"
        const val EXTRA_PIN_LENGTH = "extra_pin_length"

        @Volatile
        var isShowing: Boolean = false
            private set

        @Volatile
        var isFinishingIntentionally: Boolean = false
            private set

        fun show(
            context: Context,
            title: String,
            message: String,
            lockedBy: String,
            pinLength: Int = 6
        ) {
            isFinishingIntentionally = false
            val intent = Intent(context, CustomPasswordLockActivity::class.java).apply {
                addFlags(
                    Intent.FLAG_ACTIVITY_NEW_TASK or
                        Intent.FLAG_ACTIVITY_REORDER_TO_FRONT or
                        Intent.FLAG_ACTIVITY_SINGLE_TOP or
                        Intent.FLAG_ACTIVITY_NO_ANIMATION
                )
                putExtra(EXTRA_TITLE, title)
                putExtra(EXTRA_MESSAGE, message)
                putExtra(EXTRA_LOCKED_BY, lockedBy)
                putExtra(EXTRA_PIN_LENGTH, pinLength.coerceIn(4, 8))
            }
            runCatching { context.startActivity(intent) }
        }

        fun dismiss(context: Context) {
            isFinishingIntentionally = true
            val b = Intent(ACTION_DISMISS).setPackage(context.packageName)
            context.sendBroadcast(b)
        }
    }

    private val relaunchHandler = Handler(Looper.getMainLooper())
    private lateinit var store: AgentSecureStore
    private var titleState = mutableStateOf("PERANGKAT TERKUNCI")
    private var messageState = mutableStateOf("MASUKKAN PIN UNTUK MELANJUTKAN")
    private var lockedByState = mutableStateOf("Pengendali GHOSTECK")
    private var pinLengthState = mutableIntStateOf(6)

    private val dismissReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action == ACTION_DISMISS) {
                releaseLockTaskAndFinish()
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        store = AgentSecureStore(applicationContext)
        if (!store.isCustomLockActive()) {
            // Only display this screen when the feature is actively enabled
            finishAndRemoveTask()
            return
        }
        isShowing = true
        isFinishingIntentionally = false
        applyFullscreenFlags()
        readExtras(intent)
        tryStartDeviceOwnerLockTask()

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                // Fully block Back navigation until numeric PIN matches or remote unlock is issued.
            }
        })

        val filter = IntentFilter(ACTION_DISMISS)
        ContextCompat.registerReceiver(this, dismissReceiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)

        setContent {
            CustomNumericPinLockView(
                title = titleState.value,
                message = messageState.value,
                pinLength = pinLengthState.intValue,
                onVerifyCustomPin = { pin -> store.verifyCustomLockPassword(pin) },
                onVerifyEmergencyPin = { pin -> store.verifyEmergencyPinOffline(pin) },
                onUnlocked = { method ->
                    isFinishingIntentionally = true
                    val lockId = store.getCustomLockId()
                    store.clearCustomLock()
                    store.setPendingCustomLockUnlock(lockId, method)
                    val label = if (method == "emergency_pin") "PIN Darurat Pemilik" else "PIN Angka Custom"
                    store.addActivityLog(
                        "Kunci Layar Dibuka ($label)",
                        "Kunci layar PIN custom dibuka langsung di perangkat.",
                        false
                    )
                    NexusForegroundService.notifyCustomLockUnlocked(applicationContext, lockId, method)
                    releaseLockTaskAndFinish()
                }
            )
        }
    }

    override fun onResume() {
        super.onResume()
        if (!store.isCustomLockActive() && !isFinishingIntentionally) {
            releaseLockTaskAndFinish()
            return
        }
        isShowing = true
        isFinishingIntentionally = false
        applyFullscreenFlags()
        tryStartDeviceOwnerLockTask()
        relaunchHandler.removeCallbacksAndMessages(null)
    }

    override fun onPause() {
        super.onPause()
        scheduleReassertIfStillLocked()
    }

    override fun onStop() {
        super.onStop()
        isShowing = false
        scheduleReassertIfStillLocked()
    }

    private fun scheduleReassertIfStillLocked() {
        if (isFinishingIntentionally || isFinishing) return
        if (!store.isCustomLockActive()) return
        if (store.isFullscreenMessageActive()) return
        val pm = getSystemService(Context.POWER_SERVICE) as? PowerManager
        if (pm != null && !pm.isInteractive) return

        relaunchHandler.removeCallbacksAndMessages(null)
        relaunchHandler.postDelayed({
            if (!isFinishingIntentionally && !isFinishing && store.isCustomLockActive() && !store.isFullscreenMessageActive()) {
                show(
                    context = applicationContext,
                    title = store.getCustomLockTitle(),
                    message = store.getCustomLockMessage(),
                    lockedBy = store.getCustomLockLockedBy(),
                    pinLength = store.getCustomLockPinLength()
                )
            }
        }, 160L)
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) {
            applyFullscreenFlags()
        } else if (!isFinishingIntentionally && !isFinishing && store.isCustomLockActive() && !store.isFullscreenMessageActive()) {
            applyFullscreenFlags()
            relaunchHandler.postDelayed({
                if (!isFinishingIntentionally && !isFinishing && store.isCustomLockActive() && !store.isFullscreenMessageActive()) {
                    applyFullscreenFlags()
                }
            }, 120L)
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        isFinishingIntentionally = false
        readExtras(intent)
        applyFullscreenFlags()
    }

    override fun onDestroy() {
        isShowing = false
        relaunchHandler.removeCallbacksAndMessages(null)
        runCatching { unregisterReceiver(dismissReceiver) }
        super.onDestroy()
    }

    private fun readExtras(intent: Intent?) {
        titleState.value = intent?.getStringExtra(EXTRA_TITLE)?.takeIf { it.isNotBlank() }
            ?: store.getCustomLockTitle()
        messageState.value = intent?.getStringExtra(EXTRA_MESSAGE)?.takeIf { it.isNotBlank() }
            ?: store.getCustomLockMessage()
        lockedByState.value = intent?.getStringExtra(EXTRA_LOCKED_BY)?.takeIf { it.isNotBlank() }
            ?: store.getCustomLockLockedBy()
        val extraLen = intent?.getIntExtra(EXTRA_PIN_LENGTH, 0) ?: 0
        pinLengthState.intValue = (if (extraLen in 4..8) extraLen else store.getCustomLockPinLength()).coerceIn(4, 8)
    }

    private fun tryStartDeviceOwnerLockTask() {
        runCatching {
            val dpm = getSystemService(Context.DEVICE_POLICY_SERVICE) as? DevicePolicyManager
            if (dpm != null && dpm.isDeviceOwnerApp(packageName) && dpm.isLockTaskPermitted(packageName)) {
                startLockTask()
            }
        }
    }

    private fun releaseLockTaskAndFinish() {
        isFinishingIntentionally = true
        relaunchHandler.removeCallbacksAndMessages(null)
        runCatching { stopLockTask() }
        finishAndRemoveTask()
    }

    @Suppress("DEPRECATION")
    private fun applyFullscreenFlags() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        } else {
            window.addFlags(
                WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                    WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON
            )
        }
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        WindowInsetsControllerCompat(window, window.decorView).let { ctrl ->
            ctrl.hide(WindowInsetsCompat.Type.systemBars())
            ctrl.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }
    }
}

private val BloodCrimson = Color(0xFFFF1736)
private val BloodShadow = Color(0xFF8B0014)
private val ObsidianKeySurface = Color(0xD60C0204)
private val CrimsonKeyBorder = Color(0xFF8A1828)
private val BoneWhite = Color(0xFFFDECEC)
private val AshenRose = Color(0xFFCFA5AC)

@Composable
private fun CustomNumericPinLockView(
    title: String,
    message: String,
    pinLength: Int,
    onVerifyCustomPin: (String) -> AgentSecureStore.PinCheckResult,
    onVerifyEmergencyPin: (String) -> AgentSecureStore.PinCheckResult,
    onUnlocked: (method: String) -> Unit
) {
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val safeLen = pinLength.coerceIn(4, 8)

    var pinDigits by remember { mutableStateOf("") }
    var statusBanner by remember { mutableStateOf("MASUKKAN 6 ANGKA PIN") }
    var isErrorBanner by remember { mutableStateOf(false) }
    var lockoutSecondsLeft by remember { mutableLongStateOf(0L) }
    var isChecking by remember { mutableStateOf(false) }
    var isShaking by remember { mutableStateOf(false) }
    val shakeOffset = remember { Animatable(0f) }

    var showEmergencyDialog by remember { mutableStateOf(false) }
    var emergencyInput by remember { mutableStateOf("") }
    var emergencyError by remember { mutableStateOf<String?>(null) }

    val inf = rememberInfiniteTransition(label = "horror_lock_fx")
    val pulse by inf.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(720, easing = LinearEasing), RepeatMode.Reverse),
        label = "skull_pulse"
    )
    val jitterPhase by inf.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(2_400, easing = LinearEasing), RepeatMode.Restart),
        label = "title_jitter"
    )
    val glitchShift = if (jitterPhase > 0.90f) ((jitterPhase - 0.90f) * 35f) else 0f

    LaunchedEffect(safeLen) {
        if (!isErrorBanner && lockoutSecondsLeft <= 0L) {
            statusBanner = "MASUKKAN $safeLen ANGKA PIN"
        }
    }

    LaunchedEffect(lockoutSecondsLeft) {
        if (lockoutSecondsLeft <= 0L) return@LaunchedEffect
        while (lockoutSecondsLeft > 0L) {
            statusBanner = "TERKUNCI ${lockoutSecondsLeft} DETIK"
            isErrorBanner = true
            delay(1_000L)
            lockoutSecondsLeft -= 1L
        }
        statusBanner = "MASUKKAN $safeLen ANGKA PIN"
        isErrorBanner = false
    }

    fun triggerErrorShake(msg: String) {
        statusBanner = msg
        isErrorBanner = true
        isShaking = true
        runCatching { haptic.performHapticFeedback(HapticFeedbackType.LongPress) }
        scope.launch {
            shakeOffset.snapTo(0f)
            shakeOffset.animateTo(
                targetValue = 0f,
                animationSpec = keyframes {
                    durationMillis = 400
                    (-22f) at 55
                    22f at 110
                    (-16f) at 170
                    16f at 230
                    (-8f) at 295
                    0f at 400
                }
            )
            delay(280L)
            pinDigits = ""
            isShaking = false
        }
    }

    fun submitPin(candidate: String) {
        if (isChecking || isShaking || lockoutSecondsLeft > 0L) return
        isChecking = true
        scope.launch {
            val result = withContext(Dispatchers.Default) {
                onVerifyCustomPin(candidate)
            }
            when (result) {
                is AgentSecureStore.PinCheckResult.Success -> {
                    isChecking = false
                    isErrorBanner = false
                    statusBanner = "AKSES TERBUKA..."
                    onUnlocked("custom_password")
                }
                is AgentSecureStore.PinCheckResult.Invalid -> {
                    isChecking = false
                    triggerErrorShake("PIN SALAH · SISA ${result.remainingAttempts}x")
                }
                is AgentSecureStore.PinCheckResult.LockedOut -> {
                    isChecking = false
                    lockoutSecondsLeft = result.secondsRemaining
                    triggerErrorShake("TERKUNCI ${result.secondsRemaining} DETIK")
                }
                is AgentSecureStore.PinCheckResult.NotConfigured -> {
                    isChecking = false
                    triggerErrorShake("PIN BELUM DIATUR")
                }
            }
        }
    }

    fun onDigitTap(digit: String) {
        if (isChecking || isShaking || lockoutSecondsLeft > 0L) return
        if (pinDigits.length >= safeLen) return
        runCatching { haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove) }
        isErrorBanner = false
        statusBanner = "MASUKKAN $safeLen ANGKA PIN"
        val next = pinDigits + digit
        pinDigits = next
        if (next.length == safeLen) {
            scope.launch {
                delay(90L)
                submitPin(next)
            }
        }
    }

    fun onBackspace() {
        if (isChecking || isShaking) return
        if (pinDigits.isNotEmpty()) {
            runCatching { haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove) }
            pinDigits = pinDigits.dropLast(1)
            isErrorBanner = false
            if (lockoutSecondsLeft <= 0L) statusBanner = "MASUKKAN $safeLen ANGKA PIN"
        }
    }

    fun onClearAll() {
        if (isChecking || isShaking) return
        runCatching { haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove) }
        pinDigits = ""
        isErrorBanner = false
        if (lockoutSecondsLeft <= 0L) statusBanner = "MASUKKAN $safeLen ANGKA PIN"
    }

    Box(modifier = Modifier.fillMaxSize()) {
        // Shared terrifying horror atmosphere (eye video + blood veins + claw slashes + drips + flicker)
        HorrorAtmosphereBackdrop(
            modifier = Modifier.fillMaxSize(),
            eyeAlpha = 0.60f,
            intensity = 1.08f,
            showClawSlashes = true,
            showBloodDrips = true
        )

        Box(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 22.dp, vertical = 14.dp)
        ) {
            // Discreet owner emergency recovery button
            TextButton(
                onClick = { showEmergencyDialog = true },
                modifier = Modifier.align(Alignment.TopEnd)
            ) {
                Icon(Icons.Rounded.Key, contentDescription = null, tint = AshenRose.copy(alpha = 0.55f), modifier = Modifier.size(14.dp))
                Spacer(Modifier.width(4.dp))
                Text("DARURAT", fontSize = 10.sp, letterSpacing = 1.sp, color = AshenRose.copy(alpha = 0.55f))
            }

            Column(
                modifier = Modifier
                    .align(Alignment.Center)
                    .fillMaxWidth()
                    .widthIn(max = 380.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                // Fierce cracked demon skull with burning blood-red eyes & dripping blood
                HorrorDemonSkullBadge(
                    pulse = pulse,
                    modifier = Modifier
                        .size(98.dp)
                        .offset(x = (glitchShift * 0.6f).dp)
                )

                Spacer(Modifier.height(10.dp))

                // Slanted horror uppercase title with double blood-crimson chromatic drop-shadow
                val displayTitle = title.trim().ifBlank { "PERANGKAT TERKUNCI" }.uppercase(Locale.US)
                Box(contentAlignment = Alignment.Center) {
                    Text(
                        text = displayTitle,
                        fontSize = 32.sp,
                        lineHeight = 35.sp,
                        fontWeight = FontWeight.Black,
                        fontStyle = FontStyle.Italic,
                        letterSpacing = 1.2.sp,
                        color = BloodCrimson.copy(alpha = 0.85f),
                        textAlign = TextAlign.Center,
                        modifier = Modifier.offset(x = (4f + glitchShift).dp, y = 3.dp)
                    )
                    Text(
                        text = displayTitle,
                        fontSize = 32.sp,
                        lineHeight = 35.sp,
                        fontWeight = FontWeight.Black,
                        fontStyle = FontStyle.Italic,
                        letterSpacing = 1.2.sp,
                        color = BloodShadow,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.offset(x = (-2f - glitchShift * 0.5f).dp, y = (-1).dp)
                    )
                    Text(
                        text = displayTitle,
                        fontSize = 32.sp,
                        lineHeight = 35.sp,
                        fontWeight = FontWeight.Black,
                        fontStyle = FontStyle.Italic,
                        letterSpacing = 1.2.sp,
                        color = BoneWhite,
                        textAlign = TextAlign.Center
                    )
                }

                Spacer(Modifier.height(6.dp))

                Text(
                    text = message.trim().ifBlank { "MASUKKAN PIN UNTUK MELANJUTKAN" }.uppercase(Locale.US),
                    fontSize = 12.sp,
                    lineHeight = 16.sp,
                    fontWeight = FontWeight.ExtraBold,
                    fontStyle = FontStyle.Italic,
                    letterSpacing = 1.5.sp,
                    color = AshenRose,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(horizontal = 8.dp)
                )

                Spacer(Modifier.height(18.dp))

                // 6 circular blood-glow PIN dots
                Row(
                    modifier = Modifier.offset { IntOffset(shakeOffset.value.roundToInt(), 0) },
                    horizontalArrangement = Arrangement.spacedBy(if (safeLen <= 6) 13.dp else 9.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    repeat(safeLen) { idx ->
                        val filled = idx < pinDigits.length
                        val dotColor = when {
                            isErrorBanner && filled -> Color(0xFFFF6B6B)
                            filled -> BloodCrimson
                            else -> Color(0x55120205)
                        }
                        val ringColor = when {
                            isErrorBanner -> Color(0xFFFF4D6D)
                            filled -> Color(0xFFFF5E73)
                            else -> CrimsonKeyBorder
                        }
                        Box(
                            modifier = Modifier
                                .size(if (safeLen <= 6) 20.dp else 16.dp)
                                .then(
                                    if (filled) {
                                        Modifier.shadow(14.dp, CircleShape, ambientColor = BloodCrimson, spotColor = BloodCrimson)
                                    } else {
                                        Modifier
                                    }
                                )
                                .clip(CircleShape)
                                .background(dotColor)
                                .border(2.dp, ringColor, CircleShape)
                        )
                    }
                }

                Spacer(Modifier.height(16.dp))

                // Ominous status pill banner
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .background(Color(0xDA120205))
                        .border(
                            width = 1.6.dp,
                            color = if (isErrorBanner) Color(0xFFFF3355) else BloodCrimson.copy(alpha = 0.65f + 0.30f * pulse),
                            shape = RoundedCornerShape(999.dp)
                        )
                        .padding(horizontal = 28.dp, vertical = 9.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = statusBanner,
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.Black,
                        fontStyle = FontStyle.Italic,
                        letterSpacing = 1.6.sp,
                        color = if (isErrorBanner) Color(0xFFFF8FA3) else BoneWhite
                    )
                }

                Spacer(Modifier.height(22.dp))

                // Numeric Keypad strictly ordered from 0 to 9
                val rows = listOf(
                    listOf("0" to "", "1" to "", "2" to "ABC"),
                    listOf("3" to "DEF", "4" to "GHI", "5" to "JKL"),
                    listOf("6" to "MNO", "7" to "PQRS", "8" to "TUV")
                )

                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(11.dp)
                ) {
                    rows.forEach { row ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(11.dp)
                        ) {
                            row.forEach { (num, letters) ->
                                PinKeypadKey(
                                    number = num,
                                    letters = letters,
                                    modifier = Modifier.weight(1f),
                                    onClick = { onDigitTap(num) }
                                )
                            }
                        }
                    }

                    // Bottom row: Clear | 9 | Backspace (completing 0–9 sequence)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(11.dp)
                    ) {
                        PinActionKey(
                            label = "HAPUS",
                            modifier = Modifier.weight(1f),
                            onClick = { onClearAll() }
                        )
                        PinKeypadKey(
                            number = "9",
                            letters = "WXYZ",
                            modifier = Modifier.weight(1f),
                            onClick = { onDigitTap("9") }
                        )
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(72.dp)
                                .clip(RoundedCornerShape(16.dp))
                                .background(ObsidianKeySurface)
                                .border(1.5.dp, CrimsonKeyBorder, RoundedCornerShape(16.dp))
                                .clickable(
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication = ripple(color = BloodCrimson.copy(alpha = 0.45f)),
                                    onClick = { onBackspace() }
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.Backspace,
                                contentDescription = "Hapus satu digit",
                                tint = BoneWhite,
                                modifier = Modifier.size(24.dp)
                            )
                        }
                    }
                }
            }
        }
    }

    if (showEmergencyDialog) {
        AlertDialog(
            onDismissRequest = {
                showEmergencyDialog = false
                emergencyError = null
            },
            containerColor = Color(0xFF140307),
            titleContentColor = BoneWhite,
            textContentColor = Color(0xFFF6D9DD),
            title = { Text("Buka Kunci (PIN Darurat)", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "Masukkan PIN Darurat Pemilik (6–8 digit) jika lupa PIN custom.",
                        fontSize = 12.sp,
                        color = AshenRose
                    )
                    OutlinedTextField(
                        value = emergencyInput,
                        onValueChange = { emergencyInput = it.filter(Char::isDigit).take(8); emergencyError = null },
                        label = { Text("PIN Darurat") },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = BloodCrimson,
                            unfocusedBorderColor = CrimsonKeyBorder,
                            focusedTextColor = Color.White,
                            unfocusedTextColor = Color.White
                        )
                    )
                    if (emergencyError != null) {
                        Text(emergencyError!!, fontSize = 11.5.sp, color = Color(0xFFFF8FA3))
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        when (val result = onVerifyEmergencyPin(emergencyInput)) {
                            is AgentSecureStore.PinCheckResult.Success -> {
                                showEmergencyDialog = false
                                onUnlocked("emergency_pin")
                            }
                            is AgentSecureStore.PinCheckResult.Invalid -> {
                                emergencyError = "PIN Darurat salah (sisa ${result.remainingAttempts}x)."
                            }
                            is AgentSecureStore.PinCheckResult.LockedOut -> {
                                emergencyError = "Terkunci sementara (${result.secondsRemaining} dtk)."
                            }
                            is AgentSecureStore.PinCheckResult.NotConfigured -> {
                                emergencyError = "PIN Darurat belum diatur."
                            }
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = BloodCrimson, contentColor = Color.White)
                ) {
                    Text("Buka", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                OutlinedButton(onClick = { showEmergencyDialog = false; emergencyError = null }) {
                    Text("Batal", color = Color.White)
                }
            }
        )
    }
}

@Composable
private fun PinKeypadKey(
    number: String,
    letters: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Box(
        modifier = modifier
            .height(72.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(
                Brush.verticalGradient(
                    listOf(Color(0xDC180408), ObsidianKeySurface)
                )
            )
            .border(1.5.dp, CrimsonKeyBorder, RoundedCornerShape(16.dp))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = ripple(color = BloodCrimson.copy(alpha = 0.45f)),
                onClick = onClick
            ),
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = number,
                fontSize = 30.sp,
                fontWeight = FontWeight.Black,
                fontStyle = FontStyle.Italic,
                color = BoneWhite
            )
            if (letters.isNotEmpty()) {
                Text(
                    text = letters,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Bold,
                    fontStyle = FontStyle.Italic,
                    letterSpacing = 1.6.sp,
                    color = AshenRose.copy(alpha = 0.65f)
                )
            }
        }
    }
}

@Composable
private fun PinActionKey(
    label: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Box(
        modifier = modifier
            .height(72.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(ObsidianKeySurface)
            .border(1.5.dp, CrimsonKeyBorder, RoundedCornerShape(16.dp))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = ripple(color = BloodCrimson.copy(alpha = 0.45f)),
                onClick = onClick
            ),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            fontSize = 12.sp,
            fontWeight = FontWeight.ExtraBold,
            fontStyle = FontStyle.Italic,
            letterSpacing = 1.2.sp,
            color = AshenRose
        )
    }
}

/**
 * Fierce cracked horror demon skull badge with burning crimson eyes,
 * lightning forehead crack, snarling fangs, and dripping blood tears.
 */
@Composable
private fun HorrorDemonSkullBadge(
    pulse: Float,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val cx = w / 2f

        // Menacing pulsing crimson aura
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    Color(0xAAFF002B).copy(alpha = 0.45f + 0.35f * pulse),
                    Color(0x447F0010),
                    Color.Transparent
                ),
                center = Offset(cx, h * 0.46f),
                radius = w * 0.64f
            ),
            radius = w * 0.64f,
            center = Offset(cx, h * 0.46f)
        )

        // Small demonic side horns
        val leftHorn = Path().apply {
            moveTo(w * 0.24f, h * 0.24f)
            lineTo(w * 0.08f, h * 0.05f)
            lineTo(w * 0.32f, h * 0.16f)
            close()
        }
        val rightHorn = Path().apply {
            moveTo(w * 0.76f, h * 0.24f)
            lineTo(w * 0.92f, h * 0.05f)
            lineTo(w * 0.68f, h * 0.16f)
            close()
        }
        drawPath(leftHorn, color = Color(0xFF991B1B))
        drawPath(rightHorn, color = Color(0xFF991B1B))
        drawPath(leftHorn, color = BloodCrimson, style = Stroke(width = 2f))
        drawPath(rightHorn, color = BloodCrimson, style = Stroke(width = 2f))

        // Angular cranium & menacing cheekbones
        val skull = Path().apply {
            moveTo(cx, h * 0.08f)
            cubicTo(w * 0.78f, h * 0.08f, w * 0.87f, h * 0.30f, w * 0.84f, h * 0.48f)
            lineTo(w * 0.76f, h * 0.62f)
            lineTo(w * 0.69f, h * 0.67f)
            lineTo(w * 0.66f, h * 0.88f)
            lineTo(w * 0.56f, h * 0.91f)
            lineTo(cx, h * 0.88f)
            lineTo(w * 0.44f, h * 0.91f)
            lineTo(w * 0.34f, h * 0.88f)
            lineTo(w * 0.31f, h * 0.67f)
            lineTo(w * 0.24f, h * 0.62f)
            lineTo(w * 0.16f, h * 0.48f)
            cubicTo(w * 0.13f, h * 0.30f, w * 0.22f, h * 0.08f, cx, h * 0.08f)
            close()
        }
        drawPath(
            skull,
            brush = Brush.verticalGradient(
                colors = listOf(Color(0xFF2B060B), Color(0xFF140205), Color(0xFF0A0103))
            )
        )
        drawPath(skull, color = BloodCrimson, style = Stroke(width = 3.2f, join = StrokeJoin.Round))

        // Jagged forehead crack
        val crack = Path().apply {
            moveTo(cx - w * 0.04f, h * 0.10f)
            lineTo(cx + w * 0.03f, h * 0.21f)
            lineTo(cx - w * 0.02f, h * 0.29f)
            lineTo(cx + w * 0.05f, h * 0.36f)
        }
        drawPath(crack, color = BloodCrimson.copy(alpha = 0.85f), style = Stroke(width = 2.2f, cap = StrokeCap.Round))

        // Fierce angled predator eye sockets
        val leftEye = Path().apply {
            moveTo(w * 0.22f, h * 0.35f)
            lineTo(w * 0.44f, h * 0.44f)
            lineTo(w * 0.40f, h * 0.56f)
            lineTo(w * 0.24f, h * 0.51f)
            close()
        }
        val rightEye = Path().apply {
            moveTo(w * 0.78f, h * 0.35f)
            lineTo(w * 0.56f, h * 0.44f)
            lineTo(w * 0.60f, h * 0.56f)
            lineTo(w * 0.76f, h * 0.51f)
            close()
        }
        drawPath(leftEye, color = Color(0xFF050001))
        drawPath(rightEye, color = Color(0xFF050001))
        drawPath(leftEye, color = BloodCrimson, style = Stroke(width = 1.8f))
        drawPath(rightEye, color = BloodCrimson, style = Stroke(width = 1.8f))

        // Burning glowing red pupils
        val pupilR = w * (0.048f + 0.015f * pulse)
        drawCircle(color = Color(0xFFFF002B), radius = pupilR * 1.45f, center = Offset(w * 0.33f, h * 0.47f))
        drawCircle(color = Color(0xFFFFD6D6), radius = pupilR * 0.58f, center = Offset(w * 0.33f, h * 0.47f))
        drawCircle(color = Color(0xFFFF002B), radius = pupilR * 1.45f, center = Offset(w * 0.67f, h * 0.47f))
        drawCircle(color = Color(0xFFFFD6D6), radius = pupilR * 0.58f, center = Offset(w * 0.67f, h * 0.47f))

        // Blood tears dripping from both eye sockets
        drawLine(
            color = Color(0xFFFF1736),
            start = Offset(w * 0.30f, h * 0.54f),
            end = Offset(w * 0.28f, h * (0.68f + 0.05f * pulse)),
            strokeWidth = 3.2f,
            cap = StrokeCap.Round
        )
        drawLine(
            color = Color(0xFFFF1736),
            start = Offset(w * 0.70f, h * 0.54f),
            end = Offset(w * 0.72f, h * (0.66f + 0.06f * pulse)),
            strokeWidth = 3.2f,
            cap = StrokeCap.Round
        )

        // Sharp hollow inverted-heart nose cavity
        val nose = Path().apply {
            moveTo(cx, h * 0.52f)
            lineTo(cx - w * 0.06f, h * 0.65f)
            lineTo(cx, h * 0.62f)
            lineTo(cx + w * 0.06f, h * 0.65f)
            close()
        }
        drawPath(nose, color = BloodCrimson.copy(alpha = 0.72f))

        // Snarling jagged fangs / teeth slits
        val teethXs = listOf(0.39f, 0.45f, 0.51f, 0.57f, 0.62f)
        teethXs.forEachIndexed { idx, xFrac ->
            val topY = h * 0.72f
            val botY = h * (if (idx == 0 || idx == 4) 0.87f else 0.84f)
            drawLine(
                color = BoneWhite.copy(alpha = 0.88f),
                start = Offset(w * xFrac, topY),
                end = Offset(w * xFrac, botY),
                strokeWidth = 3.0f,
                cap = StrokeCap.Round
            )
        }
        drawLine(
            color = Color(0xFFFF1736).copy(alpha = 0.75f),
            start = Offset(w * 0.36f, h * 0.78f),
            end = Offset(w * 0.64f, h * 0.78f),
            strokeWidth = 2.0f
        )
    }
}

