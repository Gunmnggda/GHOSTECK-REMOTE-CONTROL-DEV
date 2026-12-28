package com.nexusremote.agent.ui

import android.app.admin.DevicePolicyManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Color as AndroidColor
import android.graphics.Matrix
import android.graphics.SurfaceTexture
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.util.Log
import android.view.Surface
import android.view.TextureView
import android.view.WindowManager
import android.widget.FrameLayout
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.activity.compose.setContent
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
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
import androidx.compose.runtime.DisposableEffect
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.nexusremote.agent.R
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
    private var sentByState = mutableStateOf("Pengendali NEXUS")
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
        val extraBody = intent?.getStringExtra(EXTRA_BODY).orEmpty()
        if (extraBody.isNotBlank()) {
            titleState.value = intent?.getStringExtra(EXTRA_TITLE)?.takeIf { it.isNotBlank() } ?: "Pesan Penting"
            bodyState.value = extraBody
            sentByState.value = intent?.getStringExtra(EXTRA_SENT_BY)?.takeIf { it.isNotBlank() } ?: "Pengendali NEXUS"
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
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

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

    val mediaPlayerRef = remember { arrayOfNulls<MediaPlayer>(1) }
    val surfaceRef = remember { arrayOfNulls<Surface>(1) }
    val disposedRef = remember { booleanArrayOf(false) }
    val preparedRef = remember { booleanArrayOf(false) }
    val foregroundRef = remember {
        booleanArrayOf(lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED))
    }

    fun releaseVideo() {
        preparedRef[0] = false
        runCatching {
            mediaPlayerRef[0]?.let { mp ->
                mp.setOnPreparedListener(null)
                mp.setOnVideoSizeChangedListener(null)
                mp.setOnErrorListener(null)
                runCatching { mp.setVolume(0f, 0f) }
                runCatching { if (mp.isPlaying) mp.stop() }
                mp.release()
            }
        }
        mediaPlayerRef[0] = null
        runCatching { surfaceRef[0]?.release() }
        surfaceRef[0] = null
    }

    fun applyCenterCropTransform(
        textureView: TextureView,
        viewWidth: Int,
        viewHeight: Int,
        videoWidth: Int,
        videoHeight: Int,
    ) {
        if (viewWidth <= 0 || viewHeight <= 0 || videoWidth <= 0 || videoHeight <= 0) return
        val videoRatio = videoWidth.toFloat() / videoHeight.toFloat()
        val viewRatio = viewWidth.toFloat() / viewHeight.toFloat()
        val scaleX: Float
        val scaleY: Float
        if (videoRatio > viewRatio) {
            scaleX = videoRatio / viewRatio
            scaleY = 1f
        } else {
            scaleX = 1f
            scaleY = viewRatio / videoRatio
        }
        val matrix = Matrix()
        matrix.setScale(scaleX, scaleY, viewWidth / 2f, viewHeight / 2f)
        textureView.setTransform(matrix)
    }

    DisposableEffect(lifecycleOwner) {
        disposedRef[0] = false
        foregroundRef[0] = lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> {
                    foregroundRef[0] = true
                    if (preparedRef[0]) {
                        runCatching {
                            mediaPlayerRef[0]?.let { mp ->
                                mp.setVolume(0f, 0f)
                                if (!mp.isPlaying) mp.start()
                            }
                        }
                    }
                }
                Lifecycle.Event.ON_PAUSE,
                Lifecycle.Event.ON_STOP,
                Lifecycle.Event.ON_DESTROY -> {
                    foregroundRef[0] = false
                    runCatching {
                        mediaPlayerRef[0]?.let { mp ->
                            if (mp.isPlaying) mp.pause()
                        }
                    }
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            disposedRef[0] = true
            foregroundRef[0] = false
            lifecycleOwner.lifecycle.removeObserver(observer)
            releaseVideo()
        }
    }

    val videoUri = remember(context) {
        Uri.parse("android.resource://${context.packageName}/${R.raw.nexus_eye_intro}")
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

        // 1) Eye backdrop (vector fallback + looping muted R.raw.nexus_eye_intro video)
        Canvas(modifier = Modifier.fillMaxSize()) {
            val cx = size.width / 2f
            val cy = size.height / 2f
            val radius = size.minDimension * 0.34f
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(Color(0x55DC2626), Color(0x227F1D1D), Color.Transparent),
                    center = Offset(cx, cy),
                    radius = radius * 1.8f
                ),
                radius = radius * 1.8f,
                center = Offset(cx, cy)
            )
            drawCircle(
                color = Color(0x66EF4444),
                radius = radius * (0.94f + 0.06f * pulse),
                center = Offset(cx, cy),
                style = Stroke(width = 3f)
            )
            drawCircle(
                color = Color(0x88F87171),
                radius = radius * 0.42f,
                center = Offset(cx, cy)
            )
        }

        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { ctx ->
                val container = FrameLayout(ctx).apply {
                    setBackgroundColor(AndroidColor.TRANSPARENT)
                }
                val textureView = TextureView(ctx).apply {
                    isOpaque = false
                    layoutParams = FrameLayout.LayoutParams(
                        FrameLayout.LayoutParams.MATCH_PARENT,
                        FrameLayout.LayoutParams.MATCH_PARENT
                    )
                }
                container.addView(textureView)

                fun startEyeBackdrop(surfaceTexture: SurfaceTexture, w: Int, h: Int, useUriFallback: Boolean) {
                    if (disposedRef[0]) return
                    releaseVideo()
                    val surface = Surface(surfaceTexture)
                    surfaceRef[0] = surface

                    runCatching {
                        val mp = MediaPlayer().apply {
                            setAudioAttributes(
                                AudioAttributes.Builder()
                                    .setUsage(AudioAttributes.USAGE_MEDIA)
                                    .setContentType(AudioAttributes.CONTENT_TYPE_MOVIE)
                                    .build()
                            )
                            if (!useUriFallback) {
                                val afd = ctx.resources.openRawResourceFd(R.raw.nexus_eye_intro)
                                if (afd != null) {
                                    afd.use { fd ->
                                        setDataSource(fd.fileDescriptor, fd.startOffset, fd.length)
                                    }
                                } else {
                                    setDataSource(ctx, videoUri)
                                }
                            } else {
                                setDataSource(ctx, videoUri)
                            }
                            setSurface(surface)
                            isLooping = true
                            setVolume(0f, 0f)
                            setOnVideoSizeChangedListener { _, vw, vh ->
                                textureView.post {
                                    val tw = if (textureView.width > 0) textureView.width else w
                                    val th = if (textureView.height > 0) textureView.height else h
                                    applyCenterCropTransform(textureView, tw, th, vw, vh)
                                }
                            }
                            setOnPreparedListener { player ->
                                preparedRef[0] = true
                                if (!disposedRef[0]) {
                                    textureView.post {
                                        val tw = if (textureView.width > 0) textureView.width else w
                                        val th = if (textureView.height > 0) textureView.height else h
                                        applyCenterCropTransform(textureView, tw, th, player.videoWidth, player.videoHeight)
                                    }
                                    player.setVolume(0f, 0f)
                                    if (foregroundRef[0]) {
                                        runCatching { player.start() }
                                    }
                                }
                            }
                            setOnErrorListener { _, what, extra ->
                                Log.w("NexusFullscreenMsg", "Eye video error what=$what extra=$extra fallback=$useUriFallback")
                                preparedRef[0] = false
                                if (!useUriFallback && !disposedRef[0]) {
                                    textureView.post {
                                        textureView.surfaceTexture?.let { st ->
                                            startEyeBackdrop(st, textureView.width, textureView.height, useUriFallback = true)
                                        }
                                    }
                                }
                                true
                            }
                            prepareAsync()
                        }
                        mediaPlayerRef[0] = mp
                    }.onFailure { err ->
                        Log.w("NexusFullscreenMsg", "Eye video failed (fallback=$useUriFallback)", err)
                    }
                }

                textureView.surfaceTextureListener = object : TextureView.SurfaceTextureListener {
                    override fun onSurfaceTextureAvailable(surface: SurfaceTexture, width: Int, height: Int) {
                        startEyeBackdrop(surface, width, height, useUriFallback = false)
                    }

                    override fun onSurfaceTextureSizeChanged(surface: SurfaceTexture, width: Int, height: Int) {
                        val mp = mediaPlayerRef[0] ?: return
                        runCatching {
                            applyCenterCropTransform(textureView, width, height, mp.videoWidth, mp.videoHeight)
                        }
                    }

                    override fun onSurfaceTextureDestroyed(surface: SurfaceTexture): Boolean {
                        releaseVideo()
                        return true
                    }

                    override fun onSurfaceTextureUpdated(surface: SurfaceTexture) = Unit
                }

                container
            }
        )

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.radialGradient(
                        colors = listOf(Color(0x44000000), Color(0x96050206), Color(0xC8000000))
                    )
                )
        )

        // 2) Randomized moving & pulsing "ERROR 999" text overlay (including GIANT banners)
        Box(modifier = Modifier.fillMaxSize()) {
            errorItems.forEach { item ->
                val angle = driftPhase * (2f * PI.toFloat()) * item.speedCycles + item.phaseRad
                val offsetX = (item.xFraction + sin(angle) * item.ampXFraction) * containerW
                val offsetY = (item.yFraction + cos(angle * 0.85f) * item.ampYFraction) * containerH
                val flicker = 0.5f + 0.5f * sin(angle * (if (item.isGiant) 1.8f else 2.5f))
                val alphaNow = item.minAlpha + (item.maxAlpha - item.minAlpha) * flicker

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
                        .offset { IntOffset(offsetX.roundToInt(), offsetY.roundToInt()) }
                        .graphicsLayer {
                            rotationZ = item.baseRotation + sin(angle) * (if (item.isGiant) 2.5f else 4f)
                            scaleX = 0.94f + (if (item.isGiant) 0.10f else 0.12f) * flicker
                            scaleY = 0.94f + (if (item.isGiant) 0.10f else 0.12f) * flicker
                        }
                )
            }
        }

        // 3) Foreground UI: Header badge + Main readable card + Bottom countdown pill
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
                        .background(Color(0xAA0A0D18))
                        .border(1.dp, Color(0x88EF4444), RoundedCornerShape(999.dp))
                        .padding(horizontal = 12.dp, vertical = 6.dp)
                ) {
                    Icon(Icons.Rounded.Shield, contentDescription = null, tint = Color(0xFFFCA5A5), modifier = Modifier.size(16.dp))
                    Text(
                        text = "Dari: $sentBy",
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Color.White
                    )
                }
                TextButton(
                    onClick = { showPinDialog = true },
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .background(Color(0x880A0D18))
                ) {
                    Icon(Icons.Rounded.Key, contentDescription = null, tint = Color(0xDDFFFFFF), modifier = Modifier.size(15.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("PIN", fontSize = 11.5.sp, color = Color(0xEEFFFFFF))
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
                        .size(78.dp)
                        .alpha(pulse)
                        .clip(CircleShape)
                        .background(Color(0xAA450A0A))
                        .border(2.dp, Color(0xFFF87171), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Campaign,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(42.dp)
                    )
                }

                Text(
                    text = title,
                    fontSize = 27.sp,
                    lineHeight = 33.sp,
                    fontWeight = FontWeight.Black,
                    color = Color.White,
                    textAlign = TextAlign.Center
                )

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(24.dp))
                        .background(Color(0xD4090D18))
                        .border(1.4.dp, Color(0xAAEF4444), RoundedCornerShape(24.dp))
                        .padding(horizontal = 22.dp, vertical = 24.dp)
                ) {
                    Text(
                        text = body,
                        fontSize = 20.sp,
                        lineHeight = 29.sp,
                        fontWeight = FontWeight.Medium,
                        color = Color(0xFFF8FAFC),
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
                    .background(Color(0xB8090D18))
                    .border(1.dp, Color(0x77EF4444), RoundedCornerShape(999.dp))
                    .padding(horizontal = 16.dp, vertical = 10.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Rounded.Schedule, contentDescription = null, tint = Color(0xFFFCA5A5), modifier = Modifier.size(16.dp))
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
                        color = Color.White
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
            containerColor = Color(0xFF101322),
            titleContentColor = Color.White,
            textContentColor = Color(0xFFE2E8F0),
            title = { Text("Tutup Pesan (PIN Darurat)", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "Masukkan PIN Darurat Pemilik (6–8 digit) untuk menutup pesan ini secara lokal.",
                        fontSize = 12.sp,
                        color = Color(0xFFCBD5E1)
                    )
                    OutlinedTextField(
                        value = pinInput,
                        onValueChange = { pinInput = it.filter(Char::isDigit).take(8); pinError = null },
                        label = { Text("PIN Darurat") },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = Color(0xFFF87171),
                            unfocusedBorderColor = Color(0x55FFFFFF),
                            focusedTextColor = Color.White,
                            unfocusedTextColor = Color.White
                        )
                    )
                    if (pinError != null) {
                        Text(pinError!!, fontSize = 11.5.sp, color = Color(0xFFFCA5A5))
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
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFDC2626), contentColor = Color.White)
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
