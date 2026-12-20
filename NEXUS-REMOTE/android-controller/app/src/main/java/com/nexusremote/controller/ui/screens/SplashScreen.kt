package com.nexusremote.controller.ui.screens

import android.graphics.Color as AndroidColor
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.net.Uri
import android.view.Gravity
import android.view.SurfaceHolder
import android.view.SurfaceView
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
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.draw.clip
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
 * Animasi masuk video mata ASCII/matrix merah asli beserta suara aslinya.
 * Menggantikan animasi pintu ganda sebelumnya secara menyeluruh.
 */
@Composable
fun SplashScreen(onFinished: () -> Unit) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current

    var completionDispatched by remember { mutableStateOf(false) }
    var showSkip by remember { mutableStateOf(false) }
    var playbackError by remember { mutableStateOf(false) }
    val fadeOutAlpha = remember { Animatable(1f) }
    var triggerExit by remember { mutableStateOf(false) }

    val mediaPlayerRef = remember { arrayOfNulls<MediaPlayer>(1) }

    val dispatchFinish: () -> Unit = {
        if (!triggerExit && !completionDispatched) {
            triggerExit = true
        }
    }

    LaunchedEffect(Unit) {
        delay(1600L)
        showSkip = true
    }

    // Fallback pengaman agar aplikasi tidak pernah terjebak jika decoder gagal
    LaunchedEffect(playbackError) {
        if (playbackError) {
            delay(650L)
            dispatchFinish()
        }
    }

    LaunchedEffect(Unit) {
        delay(16500L)
        dispatchFinish()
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
            animationSpec = tween(durationMillis = 360),
        )
        completionDispatched = true
        onFinished()
    }

    DisposableEffect(Unit) {
        onDispose {
            runCatching {
                mediaPlayerRef[0]?.let { mp ->
                    mp.setOnPreparedListener(null)
                    mp.setOnCompletionListener(null)
                    mp.setOnErrorListener(null)
                    if (mp.isPlaying) mp.stop()
                    mp.release()
                }
                mediaPlayerRef[0] = null
            }
        }
    }

    val videoUri = remember(context) {
        Uri.parse("android.resource://${context.packageName}/${R.raw.nexus_eye_intro}")
    }

    val pulseTransition = rememberInfiniteTransition(label = "eye_skip_pulse")
    val skipGlow by pulseTransition.animateFloat(
        initialValue = 0.55f,
        targetValue = 0.92f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1200, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "skipGlow",
    )

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .graphicsLayer { alpha = fadeOutAlpha.value }
            .semantics {
                contentDescription = "Animasi masuk mata NEXUS dengan audio asli."
            },
        contentAlignment = Alignment.Center,
    ) {
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { ctx ->
                val container = FrameLayout(ctx).apply {
                    setBackgroundColor(AndroidColor.BLACK)
                }
                val surfaceView = SurfaceView(ctx).apply {
                    layoutParams = FrameLayout.LayoutParams(
                        FrameLayout.LayoutParams.MATCH_PARENT,
                        FrameLayout.LayoutParams.MATCH_PARENT,
                        Gravity.CENTER,
                    )
                }
                container.addView(surfaceView)

                surfaceView.holder.addCallback(object : SurfaceHolder.Callback {
                    override fun surfaceCreated(holder: SurfaceHolder) {
                        if (completionDispatched || triggerExit) return
                        runCatching {
                            val mp = MediaPlayer().apply {
                                setAudioAttributes(
                                    AudioAttributes.Builder()
                                        .setUsage(AudioAttributes.USAGE_MEDIA)
                                        .setContentType(AudioAttributes.CONTENT_TYPE_MOVIE)
                                        .build(),
                                )
                                setDataSource(ctx, videoUri)
                                setDisplay(holder)
                                isLooping = false
                                setVolume(1f, 1f)
                                setOnVideoSizeChangedListener { player, vw, vh ->
                                    if (vw > 0 && vh > 0 && container.width > 0 && container.height > 0) {
                                        val containerW = container.width.toFloat()
                                        val containerH = container.height.toFloat()
                                        val videoRatio = vw.toFloat() / vh.toFloat()
                                        val containerRatio = containerW / containerH
                                        val lp = surfaceView.layoutParams as FrameLayout.LayoutParams
                                        if (videoRatio > containerRatio) {
                                            // Video lebih lebar: skala penuh lebar agar seluruh mata terlihat utuh
                                            lp.width = container.width
                                            lp.height = (containerW / videoRatio).toInt()
                                        } else {
                                            // Video lebih tinggi: skala penuh tinggi
                                            lp.height = container.height
                                            lp.width = (containerH * videoRatio).toInt()
                                        }
                                        lp.gravity = Gravity.CENTER
                                        surfaceView.layoutParams = lp
                                    }
                                    player.setVideoScalingMode(MediaPlayer.VIDEO_SCALING_MODE_SCALE_TO_FIT)
                                }
                                setOnPreparedListener { player ->
                                    if (!completionDispatched && !triggerExit) {
                                        player.start()
                                    }
                                }
                                setOnCompletionListener {
                                    dispatchFinish()
                                }
                                setOnErrorListener { _, _, _ ->
                                    playbackError = true
                                    true
                                }
                                prepareAsync()
                            }
                            mediaPlayerRef[0] = mp
                        }.onFailure {
                            playbackError = true
                        }
                    }

                    override fun surfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) {
                        val mp = mediaPlayerRef[0] ?: return
                        val vw = mp.videoWidth
                        val vh = mp.videoHeight
                        if (vw > 0 && vh > 0 && width > 0 && height > 0) {
                            val videoRatio = vw.toFloat() / vh.toFloat()
                            val containerRatio = width.toFloat() / height.toFloat()
                            val lp = surfaceView.layoutParams as FrameLayout.LayoutParams
                            if (videoRatio > containerRatio) {
                                lp.width = width
                                lp.height = (width / videoRatio).toInt()
                            } else {
                                lp.height = height
                                lp.width = (height * videoRatio).toInt()
                            }
                            lp.gravity = Gravity.CENTER
                            surfaceView.layoutParams = lp
                        }
                    }

                    override fun surfaceDestroyed(holder: SurfaceHolder) {
                        runCatching {
                            mediaPlayerRef[0]?.let { mp ->
                                mp.setDisplay(null)
                                if (mp.isPlaying) mp.pause()
                            }
                        }
                    }
                })
                container
            },
        )

        // Vignette merah tipis agar video kotak menyatu mulus ke layar ponsel penuh
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        0.0f to Color(0x99000000),
                        0.16f to Color.Transparent,
                        0.84f to Color.Transparent,
                        1.0f to Color(0xBB000000),
                    ),
                ),
        )

        // Tombol lewati opsional agar pengguna bisa langsung masuk kapan saja
        AnimatedVisibility(
            visible = showSkip && !triggerExit,
            enter = fadeIn(tween(380)),
            exit = fadeOut(tween(180)),
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 22.dp, bottom = 36.dp),
        ) {
            val interactionSource = remember { MutableInteractionSource() }
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(999.dp))
                    .background(Color(0x990B0204))
                    .border(
                        width = 1.dp,
                        color = Color(0xFFEF4444).copy(alpha = skipGlow * 0.72f),
                        shape = RoundedCornerShape(999.dp),
                    )
                    .clickable(
                        interactionSource = interactionSource,
                        indication = null,
                        role = Role.Button,
                    ) {
                        runCatching { haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove) }
                        dispatchFinish()
                    }
                    .padding(horizontal = 16.dp, vertical = 8.dp),
            ) {
                Text(
                    text = "LEWATI ›",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace,
                    letterSpacing = 1.6.sp,
                    color = Color(0xFFFEE2E2).copy(alpha = skipGlow),
                )
            }
        }
    }
}
