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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.nexusremote.agent.security.AgentSecureStore
import com.nexusremote.agent.service.NexusForegroundService

class CustomPasswordLockActivity : ComponentActivity() {
    companion object {
        const val ACTION_DISMISS = "com.nexusremote.agent.ACTION_DISMISS_CUSTOM_PASSWORD_LOCK"
        const val EXTRA_TITLE = "extra_title"
        const val EXTRA_MESSAGE = "extra_message"
        const val EXTRA_LOCKED_BY = "extra_locked_by"

        @Volatile
        var isShowing: Boolean = false
            private set

        fun show(
            context: Context,
            title: String,
            message: String,
            lockedBy: String
        ) {
            val intent = Intent(context, CustomPasswordLockActivity::class.java).apply {
                addFlags(
                    Intent.FLAG_ACTIVITY_NEW_TASK or
                        Intent.FLAG_ACTIVITY_CLEAR_TOP or
                        Intent.FLAG_ACTIVITY_SINGLE_TOP
                )
                putExtra(EXTRA_TITLE, title)
                putExtra(EXTRA_MESSAGE, message)
                putExtra(EXTRA_LOCKED_BY, lockedBy)
            }
            runCatching { context.startActivity(intent) }
        }

        fun dismiss(context: Context) {
            val b = Intent(ACTION_DISMISS).setPackage(context.packageName)
            context.sendBroadcast(b)
        }
    }

    private var titleState = mutableStateOf("Perangkat Dikunci")
    private var messageState = mutableStateOf("Masukkan password custom untuk membuka kunci layar.")
    private var lockedByState = mutableStateOf("Pengendali NEXUS")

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

        val store = AgentSecureStore(applicationContext)
        readExtras(intent, store)

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                // Keep lock screen active until custom password, remote unlock, or Emergency PIN is entered.
            }
        })

        val filter = IntentFilter(ACTION_DISMISS)
        ContextCompat.registerReceiver(this, dismissReceiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)

        setContent {
            CustomPasswordLockView(
                title = titleState.value,
                message = messageState.value,
                lockedBy = lockedByState.value,
                onVerifyCustomPassword = { pwd -> store.verifyCustomLockPassword(pwd) },
                onVerifyEmergencyPin = { pin -> store.verifyEmergencyPinOffline(pin) },
                onUnlocked = { method ->
                    val lockId = store.getCustomLockId()
                    store.clearCustomLock()
                    store.setPendingCustomLockUnlock(lockId, method)
                    val label = if (method == "emergency_pin") "PIN Darurat Pemilik" else "Password Custom"
                    store.addActivityLog(
                        "Kunci Layar Dibuka ($label)",
                        "Kunci layar password custom dibuka langsung di perangkat.",
                        false
                    )
                    NexusForegroundService.notifyCustomLockUnlocked(applicationContext, lockId, method)
                    finishAndRemoveTask()
                }
            )
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        val store = AgentSecureStore(applicationContext)
        readExtras(intent, store)
    }

    override fun onDestroy() {
        isShowing = false
        runCatching { unregisterReceiver(dismissReceiver) }
        super.onDestroy()
    }

    private fun readExtras(intent: Intent?, store: AgentSecureStore) {
        titleState.value = intent?.getStringExtra(EXTRA_TITLE)?.takeIf { it.isNotBlank() }
            ?: store.getCustomLockTitle()
        messageState.value = intent?.getStringExtra(EXTRA_MESSAGE)?.takeIf { it.isNotBlank() }
            ?: store.getCustomLockMessage()
        lockedByState.value = intent?.getStringExtra(EXTRA_LOCKED_BY)?.takeIf { it.isNotBlank() }
            ?: store.getCustomLockLockedBy()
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
            ctrl.hide(WindowInsetsCompat.Type.navigationBars())
            ctrl.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }
    }
}

@Composable
private fun CustomPasswordLockView(
    title: String,
    message: String,
    lockedBy: String,
    onVerifyCustomPassword: (String) -> AgentSecureStore.PinCheckResult,
    onVerifyEmergencyPin: (String) -> AgentSecureStore.PinCheckResult,
    onUnlocked: (method: String) -> Unit
) {
    var passwordInput by remember { mutableStateOf("") }
    var passwordVisible by remember { mutableStateOf(false) }
    var passwordError by remember { mutableStateOf<String?>(null) }

    var showPinDialog by remember { mutableStateOf(false) }
    var pinInput by remember { mutableStateOf("") }
    var pinError by remember { mutableStateOf<String?>(null) }

    fun submitCustomPassword() {
        val candidate = passwordInput.trim()
        if (candidate.isEmpty()) {
            passwordError = "Masukkan password terlebih dahulu."
            return
        }
        when (val result = onVerifyCustomPassword(candidate)) {
            is AgentSecureStore.PinCheckResult.Success -> {
                passwordError = null
                onUnlocked("custom_password")
            }
            is AgentSecureStore.PinCheckResult.Invalid -> {
                passwordError = "Password salah! Sisa ${result.remainingAttempts} percobaan."
            }
            is AgentSecureStore.PinCheckResult.LockedOut -> {
                passwordError = "Terlalu banyak percobaan. Tunggu ${result.secondsRemaining} detik."
            }
            is AgentSecureStore.PinCheckResult.NotConfigured -> {
                passwordError = "Kunci belum dikonfigurasi."
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(Color(0xFF040918), Color(0xFF091B3A), Color(0xFF040712))
                )
            )
            .imePadding()
            .padding(24.dp)
    ) {
        // Top status pill & Emergency PIN hatch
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
                    .background(Color(0x22FFFFFF))
                    .border(1.dp, Color(0x44FFFFFF), RoundedCornerShape(999.dp))
                    .padding(horizontal = 12.dp, vertical = 6.dp)
            ) {
                Icon(Icons.Rounded.Shield, contentDescription = null, tint = Color(0xFF67E8F9), modifier = Modifier.size(16.dp))
                Text(
                    text = "Dikunci: $lockedBy",
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Color.White
                )
            }
            TextButton(onClick = { showPinDialog = true }) {
                Icon(Icons.Rounded.Key, contentDescription = null, tint = Color(0xBBFFFFFF), modifier = Modifier.size(15.dp))
                Spacer(Modifier.width(4.dp))
                Text("PIN Darurat", fontSize = 11.5.sp, color = Color(0xCCFFFFFF))
            }
        }

        // Center unlock card
        Column(
            modifier = Modifier
                .align(Alignment.Center)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(82.dp)
                    .clip(CircleShape)
                    .background(Color(0x2938BDF8))
                    .border(2.dp, Color(0xFF67E8F9), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.Lock,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(40.dp)
                )
            }

            Text(
                text = title,
                fontSize = 25.sp,
                fontWeight = FontWeight.Black,
                color = Color.White,
                textAlign = TextAlign.Center
            )

            Text(
                text = message,
                fontSize = 14.sp,
                lineHeight = 20.sp,
                color = Color(0xFFCBD5E1),
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(horizontal = 8.dp)
            )

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(22.dp))
                    .background(Color(0x1CFFFFFF))
                    .border(1.2.dp, Color(0x4D67E8F9), RoundedCornerShape(22.dp))
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                OutlinedTextField(
                    value = passwordInput,
                    onValueChange = {
                        if (it.length <= 64) {
                            passwordInput = it
                            passwordError = null
                        }
                    },
                    label = { Text("Password Custom") },
                    singleLine = true,
                    visualTransformation = if (passwordVisible) VisualTransformation.None else PasswordVisualTransformation(),
                    trailingIcon = {
                        IconButton(onClick = { passwordVisible = !passwordVisible }) {
                            Icon(
                                imageVector = if (passwordVisible) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                contentDescription = if (passwordVisible) "Sembunyikan" else "Tampilkan",
                                tint = Color(0xFF94A3B8)
                            )
                        }
                    },
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Password,
                        imeAction = ImeAction.Done
                    ),
                    keyboardActions = KeyboardActions(onDone = { submitCustomPassword() }),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = Color(0xFF67E8F9),
                        unfocusedBorderColor = Color(0x55FFFFFF),
                        focusedTextColor = Color.White,
                        unfocusedTextColor = Color.White,
                        focusedLabelColor = Color(0xFF67E8F9),
                        unfocusedLabelColor = Color(0xFFCBD5E1)
                    ),
                    modifier = Modifier.fillMaxWidth()
                )

                if (passwordError != null) {
                    Text(
                        text = passwordError!!,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Color(0xFFFCA5A5)
                    )
                }

                Button(
                    onClick = { submitCustomPassword() },
                    modifier = Modifier.fillMaxWidth().height(46.dp),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color(0xFF22D3EE),
                        contentColor = Color(0xFF040918)
                    )
                ) {
                    Icon(Icons.Rounded.LockOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Buka Kunci", fontWeight = FontWeight.Bold, fontSize = 13.5.sp)
                }
            }

            Text(
                text = "Anda juga dapat dibuka kuncinya langsung oleh Pengendali dari jarak jauh.",
                fontSize = 11.5.sp,
                color = Color(0x99CBD5E1),
                textAlign = TextAlign.Center
            )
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
            title = { Text("Buka Kunci (PIN Darurat)", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "Masukkan PIN Darurat Pemilik (6–8 digit) jika password custom lupa atau darurat.",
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
                            focusedBorderColor = Color(0xFF67E8F9),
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
                                onUnlocked("emergency_pin")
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
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF22D3EE), contentColor = Color(0xFF040918))
                ) {
                    Text("Buka Kunci", fontWeight = FontWeight.Bold)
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
