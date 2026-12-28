package com.nexusremote.agent.ui

import android.graphics.Color as AndroidColor
import android.graphics.Matrix
import android.graphics.SurfaceTexture
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.net.Uri
import android.util.Log
import android.view.Surface
import android.view.TextureView
import android.widget.FrameLayout
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.nexusremote.agent.R
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

internal data class HorrorBloodDrip(
    val xFrac: Float,
    val baseLenFrac: Float,
    val widthPx: Float,
    val speedCycles: Int,
    val phase: Float
)

internal data class HorrorEmber(
    val xFrac: Float,
    val phase: Float,
    val radiusPx: Float,
    val driftAmp: Float,
    val bright: Boolean
)

/**
 * Shared terrifying, visceral horror backdrop used by both the fullscreen message
 * overlay and the 6-digit PIN lock screen. Combines the looping muted menacing
 * eye video with pulsing blood veins, diagonal claw slash marks, dripping blood
 * trails, creeping abyss fog, film scanlines, floating embers, and eerie crimson
 * horror flicker flashes.
 */
@Composable
internal fun HorrorAtmosphereBackdrop(
    modifier: Modifier = Modifier,
    eyeAlpha: Float = 0.72f,
    intensity: Float = 1.0f,
    showClawSlashes: Boolean = true,
    showBloodDrips: Boolean = true
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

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
        videoHeight: Int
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

    val inf = rememberInfiniteTransition(label = "horror_backdrop_fx")
    val heartbeat by inf.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(820, easing = LinearEasing), RepeatMode.Reverse),
        label = "horror_heartbeat"
    )
    val cycle by inf.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(11_000, easing = LinearEasing), RepeatMode.Restart),
        label = "horror_cycle"
    )
    val glitchClock by inf.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(2_900, easing = LinearEasing), RepeatMode.Restart),
        label = "horror_glitch"
    )

    val bloodDrips = remember {
        val rng = Random(66609)
        List(16) { idx ->
            HorrorBloodDrip(
                xFrac = (idx + 0.25f + rng.nextFloat() * 0.5f) / 16f,
                baseLenFrac = 0.06f + rng.nextFloat() * 0.22f,
                widthPx = 3.5f + rng.nextFloat() * 9.5f,
                speedCycles = 1 + rng.nextInt(2),
                phase = rng.nextFloat()
            )
        }
    }

    val embers = remember {
        val rng = Random(99966)
        List(28) {
            HorrorEmber(
                xFrac = rng.nextFloat(),
                phase = rng.nextFloat(),
                radiusPx = 1.6f + rng.nextFloat() * 4.2f,
                driftAmp = 0.015f + rng.nextFloat() * 0.04f,
                bright = rng.nextFloat() > 0.45f
            )
        }
    }

    // Erratic horror strobe surge (subtle enough not to ruin readability, fierce enough to feel terrifying)
    val strobeWave = sin(glitchClock * 2f * PI.toFloat() * 3f) * sin(glitchClock * 2f * PI.toFloat() * 11f)
    val flashAlpha = (if (strobeWave > 0.86f) (strobeWave - 0.86f) * 1.45f else 0f) * intensity.coerceIn(0.6f, 1.3f)

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        Color(0xFF070001),
                        Color(0xFF140004),
                        Color(0xFF050001)
                    )
                )
            )
    ) {
        // 1) Vector abyssal blood eye fallback (visible immediately before video prepares)
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            val cx = w / 2f
            val cy = h * 0.46f
            val baseR = size.minDimension * 0.38f

            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        Color(0x88B91C1C).copy(alpha = (0.38f + 0.25f * heartbeat) * intensity),
                        Color(0x44450A0A),
                        Color.Transparent
                    ),
                    center = Offset(cx, cy),
                    radius = baseR * 2.1f
                ),
                radius = baseR * 2.1f,
                center = Offset(cx, cy)
            )

            // Menacing slit eye silhouette
            val eyePath = Path().apply {
                moveTo(cx - baseR * 1.05f, cy)
                quadraticTo(cx, cy - baseR * 0.62f, cx + baseR * 1.05f, cy)
                quadraticTo(cx, cy + baseR * 0.62f, cx - baseR * 1.05f, cy)
                close()
            }
            drawPath(eyePath, color = Color(0x337F1D1D))
            drawPath(eyePath, color = Color(0xAAEF4444), style = Stroke(width = 3.2f))

            drawCircle(
                color = Color(0x99DC2626),
                radius = baseR * (0.38f + 0.04f * heartbeat),
                center = Offset(cx, cy)
            )
            // Razor demonic vertical pupil slit
            val pupilPath = Path().apply {
                moveTo(cx, cy - baseR * 0.34f)
                quadraticTo(cx + baseR * 0.11f, cy, cx, cy + baseR * 0.34f)
                quadraticTo(cx - baseR * 0.11f, cy, cx, cy - baseR * 0.34f)
                close()
            }
            drawPath(pupilPath, color = Color(0xFF060001))
        }

        // 2) Looping muted menacing eye video
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { ctx ->
                val container = FrameLayout(ctx).apply {
                    setBackgroundColor(AndroidColor.TRANSPARENT)
                }
                val textureView = TextureView(ctx).apply {
                    isOpaque = false
                    alpha = eyeAlpha.coerceIn(0.15f, 1f)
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
                                Log.w("HorrorBackdrop", "Eye video error what=$what extra=$extra fallback=$useUriFallback")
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
                        Log.w("HorrorBackdrop", "Eye video failed (fallback=$useUriFallback)", err)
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

        // 3) Deep blood-crimson tint + suffocating abyss vignette
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.radialGradient(
                        colors = listOf(
                            Color(0x38991B1B).copy(alpha = 0.22f + 0.14f * heartbeat),
                            Color(0xAA2A0206),
                            Color(0xEB030001)
                        )
                    )
                )
        )

        // 4) Procedural fierce horror effects: pulsing blood veins, claw slashes, dripping blood, embers, scanlines, VHS tears
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            val cx = w / 2f
            val cy = h / 2f

            // Pulsing jagged blood veins & cracks creeping inward from all four edges
            val veinAlpha = (0.34f + 0.34f * heartbeat) * intensity.coerceAtMost(1.2f)
            val veinColor = Color(0xFFDC2626).copy(alpha = veinAlpha)
            val darkVeinColor = Color(0xFF450A0A).copy(alpha = 0.78f)

            val veinSeeds = listOf(
                listOf(Offset(0f, h * 0.08f), Offset(w * 0.11f, h * 0.14f), Offset(w * 0.19f, h * 0.11f), Offset(w * 0.29f, h * 0.21f)),
                listOf(Offset(0f, h * 0.32f), Offset(w * 0.09f, h * 0.35f), Offset(w * 0.16f, h * 0.43f), Offset(w * 0.25f, h * 0.41f)),
                listOf(Offset(0f, h * 0.76f), Offset(w * 0.12f, h * 0.70f), Offset(w * 0.21f, h * 0.74f), Offset(w * 0.31f, h * 0.64f)),
                listOf(Offset(w, h * 0.12f), Offset(w * 0.87f, h * 0.18f), Offset(w * 0.79f, h * 0.15f), Offset(w * 0.68f, h * 0.26f)),
                listOf(Offset(w, h * 0.48f), Offset(w * 0.89f, h * 0.44f), Offset(w * 0.80f, h * 0.52f), Offset(w * 0.72f, h * 0.49f)),
                listOf(Offset(w, h * 0.82f), Offset(w * 0.86f, h * 0.76f), Offset(w * 0.76f, h * 0.80f), Offset(w * 0.67f, h * 0.68f)),
                listOf(Offset(w * 0.18f, 0f), Offset(w * 0.22f, h * 0.09f), Offset(w * 0.17f, h * 0.16f), Offset(w * 0.25f, h * 0.22f)),
                listOf(Offset(w * 0.78f, 0f), Offset(w * 0.73f, h * 0.08f), Offset(w * 0.79f, h * 0.15f), Offset(w * 0.70f, h * 0.23f)),
                listOf(Offset(w * 0.24f, h), Offset(w * 0.29f, h * 0.89f), Offset(w * 0.23f, h * 0.82f), Offset(w * 0.33f, h * 0.75f)),
                listOf(Offset(w * 0.74f, h), Offset(w * 0.69f, h * 0.90f), Offset(w * 0.75f, h * 0.83f), Offset(w * 0.64f, h * 0.74f))
            )

            veinSeeds.forEachIndexed { idx, pts ->
                val p = Path().apply {
                    moveTo(pts.first().x, pts.first().y)
                    for (k in 1 until pts.size) {
                        val wobble = sin((cycle * 2f * PI.toFloat()) + idx + k) * 4f
                        lineTo(pts[k].x + wobble, pts[k].y - wobble * 0.6f)
                    }
                }
                drawPath(p, color = darkVeinColor, style = Stroke(width = 7.5f, cap = StrokeCap.Round, join = StrokeJoin.Round))
                drawPath(p, color = veinColor, style = Stroke(width = 2.8f, cap = StrokeCap.Round, join = StrokeJoin.Round))
                // Small jagged branch off middle point
                val mid = pts[1]
                val branch = Path().apply {
                    moveTo(mid.x, mid.y)
                    val dx = if (mid.x < cx) w * 0.055f else -w * 0.055f
                    val dy = if (mid.y < cy) h * 0.055f else -h * 0.055f
                    lineTo(mid.x + dx, mid.y + dy * 0.4f)
                    lineTo(mid.x + dx * 1.45f, mid.y + dy * 1.1f)
                }
                drawPath(branch, color = veinColor.copy(alpha = veinAlpha * 0.75f), style = Stroke(width = 1.6f, cap = StrokeCap.Round))
            }

            // Three brutal diagonal claw slash marks across screen
            if (showClawSlashes) {
                val slashAlpha = (0.28f + 0.28f * heartbeat) * intensity.coerceAtMost(1.25f)
                val slashOffsets = listOf(-0.07f, 0f, 0.075f)
                slashOffsets.forEachIndexed { idx, shift ->
                    val start = Offset(w * (0.04f + shift), h * (0.06f + idx * 0.035f))
                    val end = Offset(w * (0.94f + shift * 0.6f), h * (0.88f + idx * 0.025f))
                    val ctrl = Offset(
                        (start.x + end.x) / 2f + w * 0.03f,
                        (start.y + end.y) / 2f - h * 0.04f
                    )
                    val slashPath = Path().apply {
                        moveTo(start.x, start.y)
                        quadraticTo(ctrl.x, ctrl.y, end.x, end.y)
                    }
                    // Dark scorched wound backing
                    drawPath(slashPath, color = Color(0xFF1F0004).copy(alpha = slashAlpha * 0.9f), style = Stroke(width = 14f, cap = StrokeCap.Round))
                    // Glowing crimson tear edge
                    drawPath(slashPath, color = Color(0xFFFF002B).copy(alpha = slashAlpha), style = Stroke(width = 4.2f, cap = StrokeCap.Round))
                    // Razor white-hot scratch core
                    drawPath(slashPath, color = Color(0xFFFFB4B4).copy(alpha = slashAlpha * 0.45f), style = Stroke(width = 1.2f, cap = StrokeCap.Round))
                }
            }

            // Creeping dark mist bands drifting across background
            for (b in 0 until 3) {
                val bandY = h * (0.22f + b * 0.28f) + sin(cycle * 2f * PI.toFloat() + b * 2f) * h * 0.03f
                val bandX = (cos(cycle * 2f * PI.toFloat() * (b + 1) * 0.5f) * 0.2f + 0.5f) * w
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(Color(0x36000000), Color.Transparent),
                        center = Offset(bandX, bandY),
                        radius = w * 0.58f
                    ),
                    radius = w * 0.58f,
                    center = Offset(bandX, bandY)
                )
            }

            // Rising blood embers & dark ash spores
            embers.forEach { e ->
                val t = (cycle * 1.4f + e.phase) % 1f
                val ey = h * (1.05f - t * 1.15f)
                val ex = w * (e.xFrac + sin(t * 2f * PI.toFloat() * 2f + e.phase * 10f) * e.driftAmp)
                val alpha = (sin(t * PI.toFloat())).coerceIn(0f, 1f) * (if (e.bright) 0.72f else 0.42f)
                val color = if (e.bright) Color(0xFFFF1E3C).copy(alpha = alpha) else Color(0xFF7F1D1D).copy(alpha = alpha)
                drawCircle(color = color, radius = e.radiusPx, center = Offset(ex, ey))
            }

            // Dripping blood streaks running down from top edge
            if (showBloodDrips) {
                // Dark crimson top splatter header bar
                drawRect(
                    brush = Brush.verticalGradient(
                        colors = listOf(Color(0xDD450009), Color(0x557F0010), Color.Transparent),
                        startY = 0f,
                        endY = h * 0.10f
                    ),
                    topLeft = Offset.Zero,
                    size = androidx.compose.ui.geometry.Size(w, h * 0.10f)
                )
                bloodDrips.forEach { d ->
                    val dripCycle = (cycle * d.speedCycles + d.phase) % 1f
                    val len = h * (d.baseLenFrac + dripCycle * 0.16f)
                    val x = w * d.xFrac
                    drawLine(
                        brush = Brush.verticalGradient(
                            colors = listOf(Color(0xFF5A000A), Color(0xFFB91C1C), Color(0xFFFF1736)),
                            startY = 0f,
                            endY = len
                        ),
                        start = Offset(x, 0f),
                        end = Offset(x, len),
                        strokeWidth = d.widthPx,
                        cap = StrokeCap.Round
                    )
                    // Glossy hanging drop tip
                    drawCircle(
                        color = Color(0xFFFF2442).copy(alpha = 0.90f),
                        radius = d.widthPx * 0.85f,
                        center = Offset(x, len)
                    )
                    drawCircle(
                        color = Color(0x99FFD5D5),
                        radius = d.widthPx * 0.25f,
                        center = Offset(x - d.widthPx * 0.22f, len - d.widthPx * 0.22f)
                    )
                }
            }

            // Subtle raw found-footage scanlines
            val step = 10f
            var sy = 0f
            while (sy < h) {
                drawLine(
                    color = Color(0x18000000),
                    start = Offset(0f, sy),
                    end = Offset(w, sy),
                    strokeWidth = 2f
                )
                sy += step
            }

            // Occasional VHS horizontal glitch tear bands
            if (abs(strobeWave) > 0.68f) {
                for (g in 0 until 4) {
                    val gy = h * ((glitchClock * (g + 2.3f)) % 1f)
                    val gh = 4f + (g * 5f)
                    val gx = ((glitchClock * 917f + g * 131f) % 40f) - 20f
                    drawRect(
                        color = if (g % 2 == 0) Color(0x4DFF002B) else Color(0x33FFFFFF),
                        topLeft = Offset(gx, gy),
                        size = androidx.compose.ui.geometry.Size(w, gh)
                    )
                }
            }

            // Heartbeat crimson screen-edge border pulse
            val borderAlpha = (0.35f + 0.45f * heartbeat) * intensity.coerceAtMost(1.2f)
            drawRect(
                color = Color(0xFFFF002B).copy(alpha = borderAlpha),
                topLeft = Offset(2f, 2f),
                size = androidx.compose.ui.geometry.Size(w - 4f, h - 4f),
                style = Stroke(width = 6f)
            )
        }

        // 5) Brief terrifying crimson lightning flicker flash
        if (flashAlpha > 0.01f) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color(0xFF990012).copy(alpha = flashAlpha.coerceAtMost(0.30f)))
            )
        }
    }
}
