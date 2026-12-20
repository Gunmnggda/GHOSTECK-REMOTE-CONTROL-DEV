package com.nexusremote.controller.ui.screens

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
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.nexusremote.controller.R
import kotlinx.coroutines.delay

/**
 * Halaman pembuka video mata ASCII/matrix merah asli beserta suara aslinya.
 * Menggunakan TextureView agar tampil stabil di dalam Compose NavHost/graphicsLayer di semua ROM Android.
 * Memutar terus tanpa tombol lewati hingga pengguna mengetuk layar untuk masuk.
 */
@Composable
fun SplashScreen(onFinished: () -> Unit) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current

    var completionDispatched by remember { mutableStateOf(false) }
    var showTapHint by remember { mutableStateOf(false) }
    var videoReady by remember { mutableStateOf(false) }
    var triggerExit by remember { mutableStateOf(false) }
    val fadeOutAlpha = remember { Animatable(1f) }

    val mediaPlayerRef = remember { arrayOfNulls<MediaPlayer>(1) }
    val surfaceRef = remember { arrayOfNulls<Surface>(1) }
    val disposedRef = remember { booleanArrayOf(false) }
    val screenInteraction = remember { MutableInteractionSource() }

    fun releasePlayerAndSurface() {
        runCatching {
            mediaPlayerRef[0]?.let { mp ->
                mp.setOnPreparedListener(null)
                mp.setOnCompletionListener(null)
                mp.setOnVideoSizeChangedListener(null)
                mp.setOnInfoListener(null)
                mp.setOnErrorListener(null)
                runCatching {
                    if (mp.isPlaying) mp.stop()
                }
                mp.release()
            }
        }
        mediaPlayerRef[0] = null
        runCatching { surfaceRef[0]?.release() }
        surfaceRef[0] = null
    }

    fun applyCenterFitTransform(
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
            scaleX = 1f
            scaleY = viewRatio / videoRatio
        } else {
            scaleX = videoRatio / viewRatio
            scaleY = 1f
        }
        val matrix = Matrix()
        matrix.setScale(scaleX, scaleY, viewWidth / 2f, viewHeight / 2f)
        textureView.setTransform(matrix)
    }

    val dispatchFinish: () -> Unit = {
        if (!triggerExit && !completionDispatched) {
            triggerExit = true
        }
    }

    LaunchedEffect(Unit) {
        delay(550L)
        showTapHint = true
    }

    LaunchedEffect(triggerExit) {
        if (!triggerExit || completionDispatched) return@LaunchedEffect
        runCatching {
            mediaPlayerRef[0]?.let { mp ->
                if (mp.isPlaying) mp.pause()
            }
        }
        fadeOutAlpha.animateTo(
            targetValue = 0f,
            animationSpec = tween(durationMillis = 320),
        )
        completionDispatched = true
        onFinished()
    }

    DisposableEffect(Unit) {
        disposedRef[0] = false
        onDispose {
            disposedRef[0] = true
            releasePlayerAndSurface()
        }
    }

    val videoUri = remember(context) {
        Uri.parse("android.resource://${context.packageName}/${R.raw.nexus_eye_intro}")
    }

    val pulseTransition = rememberInfiniteTransition(label = "eye_tap_hint_pulse")
    val hintAlpha by pulseTransition.animateFloat(
        initialValue = 0.35f,
        targetValue = 0.90f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1350, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "hintAlpha",
    )

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .graphicsLayer { alpha = fadeOutAlpha.value }
            .clickable(
                interactionSource = screenInteraction,
                indication = null,
                role = Role.Button,
            ) {
                runCatching { haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove) }
                dispatchFinish()
            }
            .semantics {
                contentDescription = "Halaman pembuka animasi mata NEXUS dengan audio asli. Ketuk layar untuk masuk."
            },
        contentAlignment = Alignment.Center,
    ) {
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { ctx ->
                val container = FrameLayout(ctx).apply {
                    setBackgroundColor(AndroidColor.BLACK)
                }
                val textureView = TextureView(ctx).apply {
                    isOpaque = true
                    layoutParams = FrameLayout.LayoutParams(
                        FrameLayout.LayoutParams.MATCH_PARENT,
                        FrameLayout.LayoutParams.MATCH_PARENT,
                    )
                }
                container.addView(textureView)

                fun startVideoPlayback(surfaceTexture: SurfaceTexture, width: Int, height: Int, useUriFallback: Boolean) {
                    if (disposedRef[0] || completionDispatched || triggerExit) return
                    releasePlayerAndSurface()
                    val surface = Surface(surfaceTexture)
                    surfaceRef[0] = surface

                    runCatching {
                        val mp = MediaPlayer().apply {
                            setAudioAttributes(
                                AudioAttributes.Builder()
                                    .setUsage(AudioAttributes.USAGE_MEDIA)
                                    .setContentType(AudioAttributes.CONTENT_TYPE_MOVIE)
                                    .build(),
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
                            setVolume(1f, 1f)
                            setOnVideoSizeChangedListener { _, vw, vh ->
                                textureView.post {
                                    val w = if (textureView.width > 0) textureView.width else width
                                    val h = if (textureView.height > 0) textureView.height else height
                                    applyCenterFitTransform(textureView, w, h, vw, vh)
                                }
                            }
                            setOnInfoListener { _, what, _ ->
                                if (what == MediaPlayer.MEDIA_INFO_VIDEO_RENDERING_START) {
                                    videoReady = true
                                }
                                false
                            }
                            setOnPreparedListener { player ->
                                if (!disposedRef[0] && !completionDispatched && !triggerExit) {
                                    textureView.post {
                                        val w = if (textureView.width > 0) textureView.width else width
                                        val h = if (textureView.height > 0) textureView.height else height
                                        applyCenterFitTransform(textureView, w, h, player.videoWidth, player.videoHeight)
                                    }
                                    runCatching { player.start() }
                                    videoReady = true
                                }
                            }
                            setOnErrorListener { _, what, extra ->
                                Log.e("NexusSplash", "MediaPlayer error what=$what extra=$extra fallback=$useUriFallback")
                                if (!useUriFallback && !disposedRef[0] && !triggerExit) {
                                    textureView.post {
                                        textureView.surfaceTexture?.let { st ->
                                            startVideoPlayback(st, textureView.width, textureView.height, useUriFallback = true)
                                        }
                                    }
                                }
                                true
                            }
                            prepareAsync()
                        }
                        mediaPlayerRef[0] = mp
                    }.onFailure { err ->
                        Log.e("NexusSplash", "Failed to init eye intro video (fallback=$useUriFallback)", err)
                        if (!useUriFallback && !disposedRef[0] && !triggerExit) {
                            textureView.post {
                                textureView.surfaceTexture?.let { st ->
                                    startVideoPlayback(st, textureView.width, textureView.height, useUriFallback = true)
                                }
                            }
                        }
                    }
                }

                textureView.surfaceTextureListener = object : TextureView.SurfaceTextureListener {
                    override fun onSurfaceTextureAvailable(surface: SurfaceTexture, width: Int, height: Int) {
                        startVideoPlayback(surface, width, height, useUriFallback = false)
                    }

                    override fun onSurfaceTextureSizeChanged(surface: SurfaceTexture, width: Int, height: Int) {
                        val mp = mediaPlayerRef[0] ?: return
                        runCatching {
                            applyCenterFitTransform(textureView, width, height, mp.videoWidth, mp.videoHeight)
                        }
                    }

                    override fun onSurfaceTextureDestroyed(surface: SurfaceTexture): Boolean {
                        releasePlayerAndSurface()
                        return true
                    }

                    override fun onSurfaceTextureUpdated(surface: SurfaceTexture) {
                        if (!videoReady) {
                            videoReady = true
                        }
                    }
                }

                container
            },
        )

        // Vignette tipis agar video menyatu mulus ke layar ponsel penuh
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        0.0f to Color(0x80000000),
                        0.16f to Color.Transparent,
                        0.82f to Color.Transparent,
                        1.0f to Color(0xBA000000),
                    ),
                ),
        )

        // Petunjuk halus tanpa tombol lewati — ketuk di mana saja untuk masuk
        AnimatedVisibility(
            visible = showTapHint && !triggerExit,
            enter = fadeIn(tween(550)),
            exit = fadeOut(tween(180)),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(bottom = 34.dp),
        ) {
            Text(
                text = "KETUK LAYAR UNTUK MASUK",
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium,
                fontFamily = FontFamily.Monospace,
                letterSpacing = 2.sp,
                color = Color(0xFFFEE2E2).copy(alpha = hintAlpha),
            )
        }
    }
}
