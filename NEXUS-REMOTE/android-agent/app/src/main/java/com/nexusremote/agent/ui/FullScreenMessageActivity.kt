package com.nexusremote.agent.ui

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.activity.compose.setContent
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.nexusremote.agent.security.AgentSecureStore
import kotlinx.coroutines.delay
import java.util.Locale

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

        fun show(
            context: Context,
            title: String,
            body: String,
            sentBy: String,
            endsAtMs: Long
        ) {
            val intent = Intent(context, FullScreenMessageActivity::class.java).apply {
                addFlags(
                    Intent.FLAG_ACTIVITY_NEW_TASK or
                        Intent.FLAG_ACTIVITY_CLEAR_TOP or
                        Intent.FLAG_ACTIVITY_SINGLE_TOP
                )
                putExtra(EXTRA_TITLE, title)
                putExtra(EXTRA_BODY, body)
                putExtra(EXTRA_SENT_BY, sentBy)
                putExtra(EXTRA_ENDS_AT_MS, endsAtMs)
            }
            runCatching { context.startActivity(intent) }
        }

        fun dismiss(context: Context) {
            val b = Intent(ACTION_DISMISS).setPackage(context.packageName)
            context.sendBroadcast(b)
        }
    }

    private var titleState = mutableStateOf("Pesan Penting")
    private var bodyState = mutableStateOf("")
    private var sentByState = mutableStateOf("Pengendali NEXUS")
    private var endsAtMsState = mutableLongStateOf(0L)

    private val dismissReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action == ACTION_DISMISS) {
                finishAndRemoveTask()
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        isShowing = true
        applyFullscreenFlags()
        readExtras(intent)

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                // Keep message fullscreen until manually dismissed remotely, timer ends, or Emergency PIN verified.
            }
        })

        val filter = IntentFilter(ACTION_DISMISS)
        ContextCompat.registerReceiver(this, dismissReceiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)

        val store = AgentSecureStore(applicationContext)
        setContent {
            FullScreenMessageView(
                title = titleState.value,
                body = bodyState.value,
                sentBy = sentByState.value,
                endsAtMs = endsAtMsState.longValue,
                onVerifyEmergencyPin = { pin -> store.verifyEmergencyPinOffline(pin) },
                onAutoExpire = { finishAndRemoveTask() },
                onPinDismissed = {
                    store.addActivityLog(
                        "Pesan Fullscreen Ditutup",
                        "Ditutup secara lokal menggunakan PIN Darurat Pemilik.",
                        false
                    )
                    finishAndRemoveTask()
                }
            )
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        readExtras(intent)
    }

    override fun onDestroy() {
        isShowing = false
        runCatching { unregisterReceiver(dismissReceiver) }
        super.onDestroy()
    }

    private fun readExtras(intent: Intent?) {
        if (intent == null) return
        titleState.value = intent.getStringExtra(EXTRA_TITLE)?.takeIf { it.isNotBlank() } ?: "Pesan Penting"
        bodyState.value = intent.getStringExtra(EXTRA_BODY).orEmpty()
        sentByState.value = intent.getStringExtra(EXTRA_SENT_BY)?.takeIf { it.isNotBlank() } ?: "Pengendali NEXUS"
        endsAtMsState.longValue = intent.getLongExtra(EXTRA_ENDS_AT_MS, 0L)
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

    val pulse by rememberInfiniteTransition(label = "msg_pulse").animateFloat(
        initialValue = 0.55f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(900), RepeatMode.Reverse),
        label = "pulse_alpha"
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(Color(0xFF061538), Color(0xFF0B2560), Color(0xFF040D22))
                )
            )
            .padding(24.dp)
    ) {
        // Header badge & Emergency PIN safety hatch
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
                    .background(Color(0x28FFFFFF))
                    .border(1.dp, Color(0x55FFFFFF), RoundedCornerShape(999.dp))
                    .padding(horizontal = 12.dp, vertical = 6.dp)
            ) {
                Icon(Icons.Rounded.Shield, contentDescription = null, tint = Color(0xFF60A5FA), modifier = Modifier.size(16.dp))
                Text(
                    text = "Dari: $sentBy",
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Color.White
                )
            }
            TextButton(onClick = { showPinDialog = true }) {
                Icon(Icons.Rounded.Key, contentDescription = null, tint = Color(0xAAFFFFFF), modifier = Modifier.size(15.dp))
                Spacer(Modifier.width(4.dp))
                Text("PIN", fontSize = 11.5.sp, color = Color(0xCCFFFFFF))
            }
        }

        // Main fullscreen announcement card
        Column(
            modifier = Modifier
                .align(Alignment.Center)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(86.dp)
                    .alpha(pulse)
                    .clip(CircleShape)
                    .background(Color(0x333B82F6))
                    .border(2.dp, Color(0xFF93C5FD), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.Campaign,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(46.dp)
                )
            }

            Text(
                text = title,
                fontSize = 28.sp,
                lineHeight = 34.sp,
                fontWeight = FontWeight.Black,
                color = Color.White,
                textAlign = TextAlign.Center
            )

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(24.dp))
                    .background(Color(0x22FFFFFF))
                    .border(1.2.dp, Color(0x55FFFFFF), RoundedCornerShape(24.dp))
                    .padding(horizontal = 22.dp, vertical = 24.dp)
            ) {
                Text(
                    text = body,
                    fontSize = 20.sp,
                    lineHeight = 29.sp,
                    fontWeight = FontWeight.Medium,
                    color = Color(0xFFF1F5F9),
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }

        // Bottom timer / manual status pill
        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 12.dp)
                .clip(RoundedCornerShape(999.dp))
                .background(Color(0x26FFFFFF))
                .border(1.dp, Color(0x44FFFFFF), RoundedCornerShape(999.dp))
                .padding(horizontal = 16.dp, vertical = 10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(Icons.Rounded.Schedule, contentDescription = null, tint = Color(0xFF93C5FD), modifier = Modifier.size(16.dp))
                val timerText = if (remainingSec >= 0L) {
                    val mins = remainingSec / 60L
                    val secs = remainingSec % 60L
                    "Otomatis tertutup dalam ${String.format(Locale.US, "%02d:%02d", mins, secs)}"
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

    if (showPinDialog) {
        AlertDialog(
            onDismissRequest = {
                showPinDialog = false
                pinError = null
            },
            containerColor = Color(0xFF0A1B42),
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
                            focusedBorderColor = Color(0xFF60A5FA),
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
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF3B82F6), contentColor = Color.White)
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
