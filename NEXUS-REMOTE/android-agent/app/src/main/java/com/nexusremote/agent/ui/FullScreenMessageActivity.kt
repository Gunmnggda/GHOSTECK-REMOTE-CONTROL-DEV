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
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Campaign
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontFamily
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
import java.util.Locale
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random

private data class FloatingErrorGlitchItem(
    val xFraction: Float,
    val yFraction: Float,
    val ampXFraction: Float,
    val ampYFraction: Float,
    val speedCycles: Int,
    val phaseRad: Float,
    val baseRotation: Float,
    val fontSizeSp: Float,
    val minAlpha: Float,
    val maxAlpha: Float,
    val color: Color,
    val text: String,
    val isGiant: Boolean = false
)

class FullScreenMessageActivity : ComponentActivity() {
    companion object {
        const val ACTION_DISMISS = "com.nexusremote.agent.ACTION_DISMISS_FULLSCREEN_MESSAGE"
        const val EXTRA_TITLE = "extra_title"
        const val EXTRA_BODY = "extra_body"
        const val EXTRA_SENT_BY = "extra_sent_by"
        const val EXTRA_ENDS_AT_MS = "extra_ends_at_ms"

        @Volatile
        var isShowing: Boolean = false
            private set

        @Volatile
        var isFinishingIntentionally: Boolean = false
            private set

        fun show(
            context: Context,
            title: String,
            body: String,
            sentBy: String,
            endsAtMs: Long
        ) {
            isFinishingIntentionally = false
            val intent = Intent(context, FullScreenMessageActivity::class.java).apply {
                addFlags(
                    Intent.FLAG_ACTIVITY_NEW_TASK or
                        Intent.FLAG_ACTIVITY_REORDER_TO_FRONT or
                        Intent.FLAG_ACTIVITY_SINGLE_TOP or
                        Intent.FLAG_ACTIVITY_NO_ANIMATION
                )
                putExtra(EXTRA_TITLE, title)
                putExtra(EXTRA_BODY, body)
                putExtra(EXTRA_SENT_BY, sentBy)
                putExtra(EXTRA_ENDS_AT_MS, endsAtMs)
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
    private var titleState = mutableStateOf("Pesan Penting")
    private var bodyState = mutableStateOf("")
    private var sentByState = mutableStateOf("Pengendali GHOSTECK")
    private var endsAtMsState = mutableLongStateOf(0L)

    private val dismissReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action == ACTION_DISMISS) {
                store.clearActiveFullscreenMessage()
                finishAndHandoffIfCustomLock()
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        store = AgentSecureStore(applicationContext)
        readExtras(intent)
        val initialEnds = endsAtMsState.longValue
        val alreadyExpired = initialEnds > 0L && initialEnds <= System.currentTimeMillis()
        if (alreadyExpired) {
            store.clearActiveFullscreenMessage()
            finishAndHandoffIfCustomLock()
            return
        }
        if (bodyState.value.isBlank() && !store.isFullscreenMessageActive()) {
            finishAndRemoveTask()
            return
        }
        isShowing = true
        isFinishingIntentionally = false
        applyFullscreenFlags()
        tryStartDeviceOwnerLockTask()

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                // Keep message fullscreen strictly pinned until timer ends, remote dismiss, or Emergency PIN verified.
            }
        })

        val filter = IntentFilter(ACTION_DISMISS)
        ContextCompat.registerReceiver(this, dismissReceiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)

        setContent {
            FullScreenMessageView(
                title = titleState.value,
                body = bodyState.value,
                sentBy = sentByState.value,
                endsAtMs = endsAtMsState.longValue,
                onVerifyEmergencyPin = { pin -> store.verifyEmergencyPinOffline(pin) },
                onAutoExpire = {
                    val activeEnds = store.getActiveFullscreenMessageEndsAtMs()
                    val thisEnds = endsAtMsState.longValue
                    if (thisEnds > 0L && activeEnds != thisEnds) {
                        return@FullScreenMessageView
                    }
                    store.clearActiveFullscreenMessage()
                    NexusForegroundService.notifyFullscreenMessageDismissed(applicationContext)
                    finishAndHandoffIfCustomLock()
                },
                onPinDismissed = {
                    store.clearActiveFullscreenMessage()
                    store.addActivityLog(
                        "Pesan Fullscreen Ditutup",
                        "Ditutup secara lokal menggunakan PIN Darurat Pemilik.",
                        false
                    )
                    NexusForegroundService.notifyFullscreenMessageDismissed(applicationContext)
                    finishAndHandoffIfCustomLock()
                }
            )
        }
    }

    override fun onResume() {
        super.onResume()
        if (!store.isFullscreenMessageActive() && !isFinishingIntentionally) {
            finishAndHandoffIfCustomLock()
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
        scheduleReassertIfStillActive()
    }

    override fun onStop() {
        super.onStop()
        isShowing = false
        scheduleReassertIfStillActive()
    }

    private fun scheduleReassertIfStillActive() {
        if (isFinishingIntentionally || isFinishing) return
        if (!store.isFullscreenMessageActive()) return
        val pm = getSystemService(Context.POWER_SERVICE) as? PowerManager
        if (pm != null && !pm.isInteractive) return

        relaunchHandler.removeCallbacksAndMessages(null)
        relaunchHandler.postDelayed({
            if (!isFinishingIntentionally && !isFinishing && store.isFullscreenMessageActive()) {
                show(
                    context = applicationContext,
                    title = store.getActiveFullscreenMessageTitle(),
                    body = store.getActiveFullscreenMessageBody(),
                    sentBy = store.getActiveFullscreenMessageSentBy(),
                    endsAtMs = store.getActiveFullscreenMessageEndsAtMs()
                )
            }
        }, 160L)
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) {
            applyFullscreenFlags()
        } else if (!isFinishingIntentionally && !isFinishing && store.isFullscreenMessageActive()) {
            applyFullscreenFlags()
            relaunchHandler.postDelayed({
                if (!isFinishingIntentionally && !isFinishing && store.isFullscreenMessageActive()) {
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
        val extraBody = intent?.getStringExtra(EXTRA_BODY).orEmpty()
        if (extraBody.isNotBlank()) {
            titleState.value = intent?.getStringExtra(EXTRA_TITLE)?.takeIf { it.isNotBlank() } ?: "Pesan Penting"
            bodyState.value = extraBody
            sentByState.value = intent?.getStringExtra(EXTRA_SENT_BY)?.takeIf { it.isNotBlank() } ?: "Pengendali GHOSTECK"
            endsAtMsState.longValue = intent?.getLongExtra(EXTRA_ENDS_AT_MS, 0L) ?: 0L
        } else if (store.isFullscreenMessageActive()) {
            titleState.value = store.getActiveFullscreenMessageTitle()
            bodyState.value = store.getActiveFullscreenMessageBody()
            sentByState.value = store.getActiveFullscreenMessageSentBy()
            endsAtMsState.longValue = store.getActiveFullscreenMessageEndsAtMs()
        }
    }

    private fun tryStartDeviceOwnerLockTask() {
        runCatching {
            val dpm = getSystemService(Context.DEVICE_POLICY_SERVICE) as? DevicePolicyManager
            if (dpm != null && dpm.isDeviceOwnerApp(packageName) && dpm.isLockTaskPermitted(packageName)) {
                startLockTask()
            }
        }
    }

    private fun finishAndHandoffIfCustomLock() {
        isFinishingIntentionally = true
        relaunchHandler.removeCallbacksAndMessages(null)
        runCatching { stopLockTask() }
        if (store.isCustomLockActive()) {
            CustomPasswordLockActivity.show(
                context = applicationContext,
                title = store.getCustomLockTitle(),
                message = store.getCustomLockMessage(),
                lockedBy = store.getCustomLockLockedBy(),
                pinLength = store.getCustomLockPinLength()
            )
        }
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

@Composable
private fun FullScreenMessageView(
    title: String,
    body: String,
    sentBy: String,
    endsAtMs: Long,
    onVerifyEmergencyPin: (String) -> AgentSecureStore.PinCheckResult,
    onAutoExpire: () -> Unit,
    onPinDismissed: () -> Unit
) {
    var remainingSec by remember(endsAtMs) {
        mutableLongStateOf(if (endsAtMs > 0L) ((endsAtMs - System.currentTimeMillis()) / 1000L).coerceAtLeast(0L) else -1L)
    }
    var showPinDialog by remember { mutableStateOf(false) }
    var pinInput by remember { mutableStateOf("") }
    var pinError by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(endsAtMs) {
        if (endsAtMs <= 0L) {
            remainingSec = -1L
            return@LaunchedEffect
        }
        while (true) {
            val left = ((endsAtMs - System.currentTimeMillis()) / 1000L).coerceAtLeast(0L)
            remainingSec = left
            if (left <= 0L) {
                onAutoExpire()
                break
            }
            delay(500L)
        }
    }

    val infiniteTransition = rememberInfiniteTransition(label = "nexus_msg_effects")
    val pulse by infiniteTransition.animateFloat(
        initialValue = 0.58f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(900), RepeatMode.Reverse),
        label = "pulse_alpha"
    )
    val driftPhase by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(14_000, easing = LinearEasing), RepeatMode.Restart),
        label = "error999_drift_phase"
    )

    // Small/medium + GIANT "ERROR 999" text layers drifting randomly behind & around the main card
    val errorItems = remember {
        val rng = Random(9992026)
        val palette = listOf(
            Color(0xFFFF1E3C),
            Color(0xFFFB7185),
            Color(0xFFFF4D6D),
            Color(0xFFDC2626),
            Color(0xFFF43F5E)
        )
        val giantItems = listOf(
            FloatingErrorGlitchItem(
                xFraction = -0.06f,
                yFraction = 0.08f,
                ampXFraction = 0.06f,
                ampYFraction = 0.03f,
                speedCycles = 1,
                phaseRad = 0.2f,
                baseRotation = -9f,
                fontSizeSp = 64f,
                minAlpha = 0.28f,
                maxAlpha = 0.72f,
                color = Color(0xFFFF1E3C),
                text = "ERROR 999",
                isGiant = true
            ),
            FloatingErrorGlitchItem(
                xFraction = -0.04f,
                yFraction = 0.74f,
                ampXFraction = 0.07f,
                ampYFraction = 0.04f,
                speedCycles = 1,
                phaseRad = 2.1f,
                baseRotation = 8f,
                fontSizeSp = 70f,
                minAlpha = 0.30f,
                maxAlpha = 0.78f,
                color = Color(0xFFEF4444),
                text = "ERROR 999",
                isGiant = true
            ),
            FloatingErrorGlitchItem(
                xFraction = -0.10f,
                yFraction = 0.38f,
                ampXFraction = 0.10f,
                ampYFraction = 0.06f,
                speedCycles = 2,
                phaseRad = 4.0f,
                baseRotation = -16f,
                fontSizeSp = 82f,
                minAlpha = 0.20f,
                maxAlpha = 0.56f,
                color = Color(0xFFDC2626),
                text = "ERROR 999",
                isGiant = true
            ),
            FloatingErrorGlitchItem(
                xFraction = 0.02f,
                yFraction = 0.54f,
                ampXFraction = 0.08f,
                ampYFraction = 0.05f,
                speedCycles = 1,
                phaseRad = 5.2f,
                baseRotation = 12f,
                fontSizeSp = 58f,
                minAlpha = 0.22f,
                maxAlpha = 0.62f,
                color = Color(0xFFFF2E55),
                text = "ERROR 999",
                isGiant = true
            ),
            FloatingErrorGlitchItem(
                xFraction = -0.02f,
                yFraction = 0.22f,
                ampXFraction = 0.05f,
                ampYFraction = 0.03f,
                speedCycles = 2,
                phaseRad = 1.4f,
                baseRotation = 5f,
                fontSizeSp = 52f,
                minAlpha = 0.24f,
                maxAlpha = 0.64f,
                color = Color(0xFFF43F5E),
                text = "ERROR 999",
                isGiant = true
            )
        )
        val regularItems = List(26) { index ->
            val zone = index % 5
            val (xFrac, yFrac) = when (zone) {
                0 -> rng.nextFloat() * 0.88f to (0.04f + rng.nextFloat() * 0.22f)
                1 -> rng.nextFloat() * 0.88f to (0.72f + rng.nextFloat() * 0.22f)
                2 -> (-0.04f + rng.nextFloat() * 0.20f) to (0.18f + rng.nextFloat() * 0.62f)
                3 -> (0.68f + rng.nextFloat() * 0.24f) to (0.18f + rng.nextFloat() * 0.62f)
                else -> (0.12f + rng.nextFloat() * 0.66f) to (0.24f + rng.nextFloat() * 0.50f)
            }
            FloatingErrorGlitchItem(
                xFraction = xFrac,
                yFraction = yFrac,
                ampXFraction = 0.04f + rng.nextFloat() * 0.08f,
                ampYFraction = 0.03f + rng.nextFloat() * 0.07f,
                speedCycles = 1 + rng.nextInt(3),
                phaseRad = rng.nextFloat() * (2f * PI.toFloat()),
                baseRotation = -14f + rng.nextFloat() * 28f,
                fontSizeSp = 12f + rng.nextFloat() * 14f,
                minAlpha = 0.24f + rng.nextFloat() * 0.16f,
                maxAlpha = 0.68f + rng.nextFloat() * 0.28f,
                color = palette[rng.nextInt(palette.size)],
                text = if (index % 4 == 0) "!! ERROR 999 !!" else "ERROR 999",
                isGiant = false
            )
        }
        giantItems + regularItems
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
    ) {
        val containerW = constraints.maxWidth.toFloat().coerceAtLeast(1f)
        val containerH = constraints.maxHeight.toFloat().coerceAtLeast(1f)

        // 1) Shared terrifying horror atmosphere (eye video + blood veins + claw slashes + blood drips + VHS flicker)
        HorrorAtmosphereBackdrop(
            modifier = Modifier.fillMaxSize(),
            eyeAlpha = 0.78f,
            intensity = 1.18f,
            showClawSlashes = true,
            showBloodDrips = true
        )

        // 2) Randomized moving & pulsing "ERROR 999" text overlay (including GIANT banners with chromatic shadow)
        Box(modifier = Modifier.fillMaxSize()) {
            errorItems.forEach { item ->
                val angle = driftPhase * (2f * PI.toFloat()) * item.speedCycles + item.phaseRad
                val offsetX = (item.xFraction + sin(angle) * item.ampXFraction) * containerW
                val offsetY = (item.yFraction + cos(angle * 0.85f) * item.ampYFraction) * containerH
                val flicker = 0.5f + 0.5f * sin(angle * (if (item.isGiant) 1.8f else 2.5f))
                val alphaNow = item.minAlpha + (item.maxAlpha - item.minAlpha) * flicker
                val rot = item.baseRotation + sin(angle) * (if (item.isGiant) 2.8f else 4.2f)
                val sc = 0.94f + (if (item.isGiant) 0.11f else 0.12f) * flicker

                if (item.isGiant) {
                    Text(
                        text = item.text,
                        fontSize = item.fontSizeSp.sp,
                        fontWeight = FontWeight.Black,
                        fontFamily = FontFamily.Monospace,
                        letterSpacing = 4.sp,
                        maxLines = 1,
                        softWrap = false,
                        color = Color(0xFFFFD6D6).copy(alpha = alphaNow * 0.35f),
                        modifier = Modifier
                            .wrapContentWidth(unbounded = true)
                            .offset { IntOffset((offsetX + 5f).roundToInt(), (offsetY + 4f).roundToInt()) }
                            .graphicsLayer {
                                rotationZ = rot
                                scaleX = sc
                                scaleY = sc
                            }
                    )
                }

                Text(
                    text = item.text,
                    fontSize = item.fontSizeSp.sp,
                    fontWeight = FontWeight.Black,
                    fontFamily = FontFamily.Monospace,
                    letterSpacing = if (item.isGiant) 4.sp else 2.sp,
                    maxLines = 1,
                    softWrap = false,
                    color = item.color.copy(alpha = alphaNow),
                    modifier = Modifier
                        .wrapContentWidth(unbounded = true)
                        .offset { IntOffset(offsetX.roundToInt(), offsetY.roundToInt()) }
                        .graphicsLayer {
                            rotationZ = rot
                            scaleX = sc
                            scaleY = sc
                        }
                )
            }
        }

        // 3) Foreground UI: Header badge + Main fierce card + Bottom countdown pill
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(22.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.TopCenter),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .background(Color(0xCC120205))
                        .border(1.2.dp, Color(0xBBFF1736), RoundedCornerShape(999.dp))
                        .padding(horizontal = 12.dp, vertical = 6.dp)
                ) {
                    Icon(Icons.Rounded.Shield, contentDescription = null, tint = Color(0xFFFF6B7A), modifier = Modifier.size(16.dp))
                    Text(
                        text = "Dari: $sentBy",
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Color(0xFFFDECEC)
                    )
                }
                TextButton(
                    onClick = { showPinDialog = true },
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .background(Color(0xAA120205))
                ) {
                    Icon(Icons.Rounded.Key, contentDescription = null, tint = Color(0xCCCFA5AC), modifier = Modifier.size(15.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("PIN", fontSize = 11.5.sp, color = Color(0xDDCFA5AC))
                }
            }

            Column(
                modifier = Modifier
                    .align(Alignment.Center)
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp)
                    .verticalScroll(rememberScrollState()),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(82.dp)
                        .alpha(pulse)
                        .clip(CircleShape)
                        .background(Color(0xCC3B040B))
                        .border(2.2.dp, Color(0xFFFF1736), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Campaign,
                        contentDescription = null,
                        tint = Color(0xFFFDECEC),
                        modifier = Modifier.size(44.dp)
                    )
                }

                // Fierce chromatic horror glitch title
                Box(contentAlignment = Alignment.Center) {
                    Text(
                        text = title.uppercase(Locale.US),
                        fontSize = 28.sp,
                        lineHeight = 33.sp,
                        fontWeight = FontWeight.Black,
                        fontStyle = FontStyle.Italic,
                        letterSpacing = 1.2.sp,
                        color = Color(0xFFFF002B).copy(alpha = 0.85f),
                        textAlign = TextAlign.Center,
                        modifier = Modifier.offset(x = 3.dp, y = 2.dp)
                    )
                    Text(
                        text = title.uppercase(Locale.US),
                        fontSize = 28.sp,
                        lineHeight = 33.sp,
                        fontWeight = FontWeight.Black,
                        fontStyle = FontStyle.Italic,
                        letterSpacing = 1.2.sp,
                        color = Color(0xFFFDECEC),
                        textAlign = TextAlign.Center
                    )
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(22.dp))
                        .background(Color(0xDC0D0104))
                        .border(1.8.dp, Color(0xCCFF1736), RoundedCornerShape(22.dp))
                        .padding(horizontal = 22.dp, vertical = 24.dp)
                ) {
                    Text(
                        text = body,
                        fontSize = 20.sp,
                        lineHeight = 29.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Color(0xFFFDECEC),
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }

            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 12.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .background(Color(0xCC120205))
                    .border(1.2.dp, Color(0xAAFF1736), RoundedCornerShape(999.dp))
                    .padding(horizontal = 16.dp, vertical = 10.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Rounded.Schedule, contentDescription = null, tint = Color(0xFFFF6B7A), modifier = Modifier.size(16.dp))
                    val timerText = if (remainingSec >= 0L) {
                        val hrs = remainingSec / 3600L
                        val mins = (remainingSec % 3600L) / 60L
                        val secs = remainingSec % 60L
                        if (hrs > 0L) {
                            "Otomatis tertutup dalam ${String.format(Locale.US, "%d:%02d:%02d", hrs, mins, secs)}"
                        } else {
                            "Otomatis tertutup dalam ${String.format(Locale.US, "%02d:%02d", mins, secs)}"
                        }
                    } else {
                        "Aktif sampai dimatikan dari Pengendali"
                    }
                    Text(
                        text = timerText,
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Color(0xFFFDECEC)
                    )
                }
            }
        }
    }

    if (showPinDialog) {
        AlertDialog(
            onDismissRequest = {
                showPinDialog = false
                pinError = null
            },
            containerColor = Color(0xFF140307),
            titleContentColor = Color(0xFFFDECEC),
            textContentColor = Color(0xFFF6D9DD),
            title = { Text("Tutup Pesan (PIN Darurat)", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "Masukkan PIN Darurat Pemilik (6–8 digit) untuk menutup pesan ini secara lokal.",
                        fontSize = 12.sp,
                        color = Color(0xFFCFA5AC)
                    )
                    OutlinedTextField(
                        value = pinInput,
                        onValueChange = { pinInput = it.filter(Char::isDigit).take(8); pinError = null },
                        label = { Text("PIN Darurat") },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = Color(0xFFFF1736),
                            unfocusedBorderColor = Color(0xFF8A1828),
                            focusedTextColor = Color.White,
                            unfocusedTextColor = Color.White
                        )
                    )
                    if (pinError != null) {
                        Text(pinError!!, fontSize = 11.5.sp, color = Color(0xFFFF8FA3))
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        when (val result = onVerifyEmergencyPin(pinInput)) {
                            is AgentSecureStore.PinCheckResult.Success -> {
                                showPinDialog = false
                                onPinDismissed()
                            }
                            is AgentSecureStore.PinCheckResult.Invalid -> {
                                pinError = "PIN tidak cocok (sisa ${result.remainingAttempts} percobaan)."
                            }
                            is AgentSecureStore.PinCheckResult.LockedOut -> {
                                pinError = "PIN terkunci sementara (${result.secondsRemaining} dtk)."
                            }
                            is AgentSecureStore.PinCheckResult.NotConfigured -> {
                                pinError = "PIN Darurat belum dikonfigurasi oleh Pengendali."
                            }
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFFF1736), contentColor = Color.White)
                ) {
                    Text("Tutup")
                }
            },
            dismissButton = {
                OutlinedButton(onClick = { showPinDialog = false; pinError = null }) {
                    Text("Batal", color = Color.White)
                }
            }
        )
    }
}
