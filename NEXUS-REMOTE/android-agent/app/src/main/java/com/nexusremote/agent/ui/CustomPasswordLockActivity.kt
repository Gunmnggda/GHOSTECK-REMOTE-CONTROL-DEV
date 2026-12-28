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
import androidx.compose.animation.core.keyframes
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
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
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
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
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
            pinLength: Int = 4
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
    private var lockedByState = mutableStateOf("Pengendali NEXUS")
    private var pinLengthState = mutableIntStateOf(4)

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

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        readExtras(intent)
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

private val NeonGreen = Color(0xFF00E676)
private val NeonGreenShadow = Color(0xFF00B248)
private val DeepMatrixBgTop = Color(0xFF020705)
private val DeepMatrixBgMid = Color(0xFF040D09)
private val DeepMatrixBgBot = Color(0xFF010403)
private val KeySurface = Color(0xFF06100B)
private val KeyBorder = Color(0xFF1D4D35)
private val MutedMint = Color(0xFF9FB8AA)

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
    var statusBanner by remember { mutableStateOf("KETIK ANGKA PIN") }
    var isErrorBanner by remember { mutableStateOf(false) }
    var lockoutSecondsLeft by remember { mutableLongStateOf(0L) }
    var isChecking by remember { mutableStateOf(false) }
    val shakeOffset = remember { Animatable(0f) }

    var showEmergencyDialog by remember { mutableStateOf(false) }
    var emergencyInput by remember { mutableStateOf("") }
    var emergencyError by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(lockoutSecondsLeft) {
        if (lockoutSecondsLeft <= 0L) return@LaunchedEffect
        while (lockoutSecondsLeft > 0L) {
            statusBanner = "TUNGGU ${lockoutSecondsLeft} DETIK"
            isErrorBanner = true
            delay(1_000L)
            lockoutSecondsLeft -= 1L
        }
        statusBanner = "KETIK ANGKA PIN"
        isErrorBanner = false
    }

    fun triggerErrorShake(msg: String) {
        statusBanner = msg
        isErrorBanner = true
        runCatching { haptic.performHapticFeedback(HapticFeedbackType.LongPress) }
        scope.launch {
            shakeOffset.snapTo(0f)
            shakeOffset.animateTo(
                targetValue = 0f,
                animationSpec = keyframes {
                    durationMillis = 360
                    (-18f) at 60
                    18f at 120
                    (-12f) at 180
                    12f at 240
                    (-6f) at 300
                    0f at 360
                }
            )
            delay(280L)
            pinDigits = ""
        }
    }

    fun submitPin(candidate: String) {
        if (isChecking || lockoutSecondsLeft > 0L) return
        isChecking = true
        when (val result = onVerifyCustomPin(candidate)) {
            is AgentSecureStore.PinCheckResult.Success -> {
                isChecking = false
                isErrorBanner = false
                statusBanner = "PIN BENAR · MEMBUKA..."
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

    fun onDigitTap(digit: String) {
        if (isChecking || lockoutSecondsLeft > 0L) return
        if (pinDigits.length >= safeLen) return
        runCatching { haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove) }
        isErrorBanner = false
        statusBanner = "KETIK ANGKA PIN"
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
        if (isChecking) return
        if (pinDigits.isNotEmpty()) {
            runCatching { haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove) }
            pinDigits = pinDigits.dropLast(1)
            isErrorBanner = false
            if (lockoutSecondsLeft <= 0L) statusBanner = "KETIK ANGKA PIN"
        }
    }

    fun onClearAll() {
        if (isChecking) return
        runCatching { haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove) }
        pinDigits = ""
        isErrorBanner = false
        if (lockoutSecondsLeft <= 0L) statusBanner = "KETIK ANGKA PIN"
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(listOf(DeepMatrixBgTop, DeepMatrixBgMid, DeepMatrixBgBot))
            )
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 22.dp, vertical = 14.dp)
    ) {
        // Subtle emergency PIN hatch in top-right corner
        TextButton(
            onClick = { showEmergencyDialog = true },
            modifier = Modifier.align(Alignment.TopEnd)
        ) {
            Icon(Icons.Rounded.Key, contentDescription = null, tint = MutedMint.copy(alpha = 0.65f), modifier = Modifier.size(14.dp))
            Spacer(Modifier.width(4.dp))
            Text("DARURAT", fontSize = 10.sp, letterSpacing = 1.sp, color = MutedMint.copy(alpha = 0.65f))
        }

        Column(
            modifier = Modifier
                .align(Alignment.Center)
                .fillMaxWidth()
                .widthIn(max = 380.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Neon green skull badge matching user's reference style
            NeonSkullBadge(modifier = Modifier.size(84.dp))

            Spacer(Modifier.height(14.dp))

            // Bold italic uppercase title with neon-green offset drop-shadow
            val displayTitle = title.trim().ifBlank { "PERANGKAT TERKUNCI" }.uppercase(Locale.US)
            Box(contentAlignment = Alignment.Center) {
                Text(
                    text = displayTitle,
                    fontSize = 33.sp,
                    lineHeight = 36.sp,
                    fontWeight = FontWeight.Black,
                    fontStyle = FontStyle.Italic,
                    letterSpacing = 1.sp,
                    color = NeonGreenShadow,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.offset(x = 3.dp, y = 3.dp)
                )
                Text(
                    text = displayTitle,
                    fontSize = 33.sp,
                    lineHeight = 36.sp,
                    fontWeight = FontWeight.Black,
                    fontStyle = FontStyle.Italic,
                    letterSpacing = 1.sp,
                    color = Color.White,
                    textAlign = TextAlign.Center
                )
            }

            Spacer(Modifier.height(8.dp))

            Text(
                text = message.trim().ifBlank { "MASUKKAN PIN UNTUK MELANJUTKAN" }.uppercase(Locale.US),
                fontSize = 12.5.sp,
                lineHeight = 17.sp,
                fontWeight = FontWeight.ExtraBold,
                fontStyle = FontStyle.Italic,
                letterSpacing = 1.4.sp,
                color = MutedMint,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(horizontal = 8.dp)
            )

            Spacer(Modifier.height(22.dp))

            // Circular PIN dots matching exact digit count
            Row(
                modifier = Modifier.offset { IntOffset(shakeOffset.value.roundToInt(), 0) },
                horizontalArrangement = Arrangement.spacedBy(if (safeLen <= 4) 16.dp else if (safeLen <= 6) 13.dp else 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                repeat(safeLen) { idx ->
                    val filled = idx < pinDigits.length
                    val dotColor = when {
                        isErrorBanner && filled -> Color(0xFFFF4D6D)
                        filled -> NeonGreen
                        else -> Color.Transparent
                    }
                    val ringColor = when {
                        isErrorBanner -> Color(0xFFFF4D6D)
                        filled -> NeonGreen
                        else -> KeyBorder
                    }
                    Box(
                        modifier = Modifier
                            .size(if (safeLen <= 6) 20.dp else 16.dp)
                            .then(
                                if (filled) {
                                    Modifier.shadow(10.dp, CircleShape, ambientColor = dotColor, spotColor = dotColor)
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

            Spacer(Modifier.height(20.dp))

            // Rounded pill banner: "KETIK ANGKA PIN"
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(999.dp))
                    .background(Color(0xFF030B07))
                    .border(
                        width = 1.5.dp,
                        color = if (isErrorBanner) Color(0xFFFF4D6D) else KeyBorder,
                        shape = RoundedCornerShape(999.dp)
                    )
                    .padding(horizontal = 32.dp, vertical = 10.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = statusBanner,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Black,
                    fontStyle = FontStyle.Italic,
                    letterSpacing = 1.5.sp,
                    color = if (isErrorBanner) Color(0xFFFF8FA3) else Color.White
                )
            }

            Spacer(Modifier.height(26.dp))

            // Numeric Keypad Grid matching reference screenshot
            val rows = listOf(
                listOf("1" to "", "2" to "ABC", "3" to "DEF"),
                listOf("4" to "GHI", "5" to "JKL", "6" to "MNO"),
                listOf("7" to "PQRS", "8" to "TUV", "9" to "WXYZ")
            )

            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                rows.forEach { row ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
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

                // Bottom row: Clear | 0 | Backspace
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    PinActionKey(
                        label = "HAPUS",
                        modifier = Modifier.weight(1f),
                        onClick = { onClearAll() }
                    )
                    PinKeypadKey(
                        number = "0",
                        letters = "",
                        modifier = Modifier.weight(1f),
                        onClick = { onDigitTap("0") }
                    )
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(74.dp)
                            .clip(RoundedCornerShape(18.dp))
                            .background(KeySurface)
                            .border(1.5.dp, KeyBorder, RoundedCornerShape(18.dp))
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = ripple(color = NeonGreen.copy(alpha = 0.35f)),
                                onClick = { onBackspace() }
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.Backspace,
                            contentDescription = "Hapus satu digit",
                            tint = Color.White,
                            modifier = Modifier.size(24.dp)
                        )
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
            containerColor = Color(0xFF07130D),
            titleContentColor = Color.White,
            textContentColor = Color(0xFFE2F5EA),
            title = { Text("Buka Kunci (PIN Darurat)", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "Masukkan PIN Darurat Pemilik (6–8 digit) jika lupa PIN custom.",
                        fontSize = 12.sp,
                        color = MutedMint
                    )
                    OutlinedTextField(
                        value = emergencyInput,
                        onValueChange = { emergencyInput = it.filter(Char::isDigit).take(8); emergencyError = null },
                        label = { Text("PIN Darurat") },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = NeonGreen,
                            unfocusedBorderColor = KeyBorder,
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
                    colors = ButtonDefaults.buttonColors(containerColor = NeonGreen, contentColor = Color(0xFF020705))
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
            .height(74.dp)
            .clip(RoundedCornerShape(18.dp))
            .background(KeySurface)
            .border(1.5.dp, KeyBorder, RoundedCornerShape(18.dp))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = ripple(color = NeonGreen.copy(alpha = 0.35f)),
                onClick = onClick
            ),
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = number,
                fontSize = 29.sp,
                fontWeight = FontWeight.Black,
                fontStyle = FontStyle.Italic,
                color = Color.White
            )
            if (letters.isNotEmpty()) {
                Text(
                    text = letters,
                    fontSize = 9.5.sp,
                    fontWeight = FontWeight.Bold,
                    fontStyle = FontStyle.Italic,
                    letterSpacing = 1.6.sp,
                    color = MutedMint.copy(alpha = 0.72f)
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
            .height(74.dp)
            .clip(RoundedCornerShape(18.dp))
            .background(KeySurface)
            .border(1.5.dp, KeyBorder, RoundedCornerShape(18.dp))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = ripple(color = NeonGreen.copy(alpha = 0.35f)),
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
            color = MutedMint
        )
    }
}

@Composable
private fun NeonSkullBadge(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val cx = w / 2f

        // Soft neon green aura halo
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(Color(0x5500E676), Color(0x1800E676), Color.Transparent),
                center = Offset(cx, h * 0.44f),
                radius = w * 0.62f
            ),
            radius = w * 0.62f,
            center = Offset(cx, h * 0.44f)
        )

        // Cranium
        drawOval(
            color = NeonGreen,
            topLeft = Offset(w * 0.14f, h * 0.08f),
            size = Size(w * 0.72f, h * 0.66f)
        )
        // Jaw
        drawRoundRect(
            color = NeonGreen,
            topLeft = Offset(w * 0.30f, h * 0.60f),
            size = Size(w * 0.40f, h * 0.28f),
            cornerRadius = CornerRadius(w * 0.08f, w * 0.08f)
        )
        // Left eye socket
        drawOval(
            color = DeepMatrixBgMid,
            topLeft = Offset(w * 0.26f, h * 0.28f),
            size = Size(w * 0.19f, h * 0.22f)
        )
        // Right eye socket
        drawOval(
            color = DeepMatrixBgMid,
            topLeft = Offset(w * 0.55f, h * 0.28f),
            size = Size(w * 0.19f, h * 0.22f)
        )
        // Nose notch triangle
        val nose = Path().apply {
            moveTo(cx, h * 0.48f)
            lineTo(cx - w * 0.055f, h * 0.60f)
            lineTo(cx + w * 0.055f, h * 0.60f)
            close()
        }
        drawPath(nose, color = DeepMatrixBgMid)

        // Teeth slits
        val slitW = w * 0.048f
        val slitH = h * 0.16f
        val slitY = h * 0.73f
        drawRoundRect(
            color = DeepMatrixBgMid,
            topLeft = Offset(cx - w * 0.11f, slitY),
            size = Size(slitW, slitH),
            cornerRadius = CornerRadius(slitW / 2f, slitW / 2f)
        )
        drawRoundRect(
            color = DeepMatrixBgMid,
            topLeft = Offset(cx + w * 0.062f, slitY),
            size = Size(slitW, slitH),
            cornerRadius = CornerRadius(slitW / 2f, slitW / 2f)
        )
    }
}
