@file:OptIn(ExperimentalLayoutApi::class)

package com.nexusremote.controller.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ChildCare
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.QrCode2
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Smartphone
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.Store
import androidx.compose.material.icons.rounded.TabletAndroid
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material.icons.rounded.Work
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.google.zxing.BarcodeFormat
import com.google.zxing.qrcode.QRCodeWriter
import com.nexusremote.controller.BuildConfig
import com.nexusremote.controller.data.model.DeviceTelemetry
import com.nexusremote.controller.data.model.InviteSession
import com.nexusremote.controller.data.model.NexusIdText
import com.nexusremote.controller.data.model.PairingSession
import com.nexusremote.controller.ui.components.GlassSubNavBar
import com.nexusremote.controller.ui.components.SubPanelTab
import com.nexusremote.controller.ui.theme.GlassCard
import com.nexusremote.controller.ui.theme.LocalGlassConfig
import com.nexusremote.controller.ui.theme.NexusColors

private fun deviceAvatarIcon(key: String?): ImageVector = when (key) {
    "tablet" -> Icons.Rounded.TabletAndroid
    "child" -> Icons.Rounded.ChildCare
    "work" -> Icons.Rounded.Work
    "store" -> Icons.Rounded.Store
    "home" -> Icons.Rounded.Home
    "shield" -> Icons.Rounded.Shield
    "star" -> Icons.Rounded.Star
    else -> Icons.Rounded.Smartphone
}

private val DEVICE_AVATAR_OPTIONS = listOf(
    "smartphone" to "HP",
    "tablet" to "Tablet",
    "child" to "Anak",
    "work" to "Kerja",
    "store" to "Toko",
    "home" to "Rumah",
    "shield" to "Aman",
    "star" to "Utama"
)

private val QUICK_GROUP_SUGGESTIONS = listOf("Anak", "Kerja", "Toko", "Pribadi", "Keluarga")

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DeviceManagerScreen(
    devices: List<DeviceTelemetry>,
    selectedDeviceId: String?,
    activePairing: PairingSession?,
    pendingPairings: List<PairingSession>,
    reconnectingDeviceId: String? = null,
    activeInvite: InviteSession? = null,
    inviteLoading: Boolean = false,
    inviteHistory: List<InviteSession> = emptyList(),
    onSelectDevice: (String) -> Unit,
    onGeneratePairing: () -> Unit,
    onClearPairing: () -> Unit = {},
    onGenerateInvite: (Int, Int, (InviteSession) -> Unit) -> Unit = { _, _, _ -> },
    onRefreshInvites: () -> Unit = {},
    onRevokeInvite: (String) -> Unit = {},
    onUpdateDeviceProfile: (String, String, String?, String) -> Unit = { _, _, _, _ -> },
    onApprovePairing: (String) -> Unit,
    onRejectPairing: (String) -> Unit,
    onRevokeDevice: (String) -> Unit,
    onReconnectDevice: (String) -> Unit = {}
) {
    val cfg = LocalGlassConfig.current
    val context = LocalContext.current
    var pendingRevokeDevice by remember { mutableStateOf<DeviceTelemetry?>(null) }
    var editingDevice by remember { mutableStateOf<DeviceTelemetry?>(null) }
    var activeTab by remember { mutableStateOf("list") }
    var selectedGroup by remember { mutableStateOf("Semua") }

    // Pairing manual split: hidden until explicitly requested, separated into QR vs PIN options
    var pairMethod by remember { mutableStateOf("qr") } // "qr" or "pin"
    var qrRevealed by remember { mutableStateOf(false) }
    var pinRevealed by remember { mutableStateOf(false) }

    // Invite creation options & history expansion
    var inviteHours by remember { mutableIntStateOf(24) }
    var inviteMaxUses by remember { mutableIntStateOf(1) }
    var showInviteHistory by remember { mutableStateOf(false) }

    LaunchedEffect(activeTab) {
        if (activeTab == "pair") {
            onRefreshInvites()
        }
    }

    LaunchedEffect(activePairing) {
        if (activePairing == null) {
            qrRevealed = false
            pinRevealed = false
        }
    }

    if (pendingRevokeDevice != null) {
        val target = pendingRevokeDevice!!
        Dialog(onDismissRequest = { pendingRevokeDevice = null }) {
            GlassCard(modifier = Modifier.fillMaxWidth(), accent = NexusColors.RoseAlert) {
                Column(modifier = Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Rounded.Warning, contentDescription = null, tint = NexusColors.RoseAlert)
                        Text("Cabut Akses Perangkat?", fontWeight = FontWeight.Bold, fontSize = 16.sp, color = NexusColors.TextPrimary)
                    }
                    Text(
                        text = "Kredensial untuk ${target.name} (${target.model}) akan dihapus dan sesi GHOSTECK akan dihentikan.",
                        fontSize = 13.sp,
                        color = NexusColors.TextMuted
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = { pendingRevokeDevice = null },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Text("Batal")
                        }
                        Button(
                            onClick = {
                                onRevokeDevice(target.id)
                                pendingRevokeDevice = null
                            },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = NexusColors.RoseAlert, contentColor = Color.White)
                        ) {
                            Text("Cabut Akses")
                        }
                    }
                }
            }
        }
    }

    if (editingDevice != null) {
        val target = editingDevice!!
        var nameDraft by remember(target.id) { mutableStateOf(target.name) }
        var groupDraft by remember(target.id) { mutableStateOf(target.groupLabel.orEmpty()) }
        var avatarDraft by remember(target.id) { mutableStateOf(target.avatarKey.ifBlank { "smartphone" }) }
        Dialog(onDismissRequest = { editingDevice = null }) {
            GlassCard(modifier = Modifier.fillMaxWidth(), accent = NexusColors.CyanAccent) {
                Column(modifier = Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Rounded.Edit, contentDescription = null, tint = NexusColors.CyanAccent)
                        Text("Edit Profil Perangkat", fontWeight = FontWeight.Bold, fontSize = 16.sp, color = NexusColors.TextPrimary)
                    }
                    OutlinedTextField(
                        value = nameDraft,
                        onValueChange = { nameDraft = it.take(48) },
                        label = { Text("Nama Panggilan") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = NexusColors.CyanAccent,
                            unfocusedBorderColor = Color(0x33FFFFFF)
                        )
                    )
                    OutlinedTextField(
                        value = groupDraft,
                        onValueChange = { groupDraft = it.take(24) },
                        label = { Text("Grup (opsional)") },
                        placeholder = { Text("Misal: Anak, Toko, Kerja") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = NexusColors.CyanAccent,
                            unfocusedBorderColor = Color(0x33FFFFFF)
                        )
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        QUICK_GROUP_SUGGESTIONS.forEach { suggestion ->
                            FilterChip(
                                selected = groupDraft.equals(suggestion, ignoreCase = true),
                                onClick = { groupDraft = if (groupDraft == suggestion) "" else suggestion },
                                label = { Text(suggestion, fontSize = 11.sp) }
                            )
                        }
                    }
                    Text("Ikon Perangkat", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = NexusColors.TextMuted)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        DEVICE_AVATAR_OPTIONS.forEach { (key, label) ->
                            val isPicked = avatarDraft == key
                            Column(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(if (isPicked) NexusColors.CyanAccent.copy(alpha = 0.22f) else NexusColors.InnerSurface)
                                    .border(
                                        1.dp,
                                        if (isPicked) NexusColors.CyanAccent else Color(0x28FFFFFF),
                                        RoundedCornerShape(12.dp)
                                    )
                                    .clickable { avatarDraft = key }
                                    .padding(horizontal = 10.dp, vertical = 8.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                Icon(
                                    imageVector = deviceAvatarIcon(key),
                                    contentDescription = label,
                                    tint = if (isPicked) NexusColors.CyanAccent else NexusColors.TextMuted,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(label, fontSize = 10.sp, color = if (isPicked) NexusColors.TextPrimary else NexusColors.TextMuted)
                            }
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = { editingDevice = null },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Text("Batal")
                        }
                        Button(
                            onClick = {
                                val cleanedName = nameDraft.trim().ifBlank { target.name }
                                onUpdateDeviceProfile(target.id, cleanedName, groupDraft.trim().ifBlank { null }, avatarDraft)
                                editingDevice = null
                            },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = NexusColors.CyanAccent, contentColor = NexusColors.CanvasDeep)
                        ) {
                            Text("Simpan", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }

    val allGroups = remember(devices) {
        val unique = devices.mapNotNull { it.groupLabel?.trim()?.takeIf { g -> g.isNotBlank() } }.distinct()
        if (unique.isEmpty()) emptyList() else listOf("Semua") + unique
    }
    val visibleDevices = remember(devices, selectedGroup) {
        if (selectedGroup == "Semua") devices
        else devices.filter { it.groupLabel.equals(selectedGroup, ignoreCase = true) }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val sidePad = if (maxWidth < 360.dp) 12.dp else 16.dp
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .navigationBarsPadding(),
            contentPadding = PaddingValues(start = sidePad, end = sidePad, top = 8.dp, bottom = 136.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                GlassSubNavBar(
                    tabs = listOf(
                        SubPanelTab("list", "Terdaftar (${devices.size})"),
                        SubPanelTab("pair", "Pasangkan HP"),
                        SubPanelTab("pending", "Menunggu (${pendingPairings.size})")
                    ),
                    selectedKey = activeTab,
                    onSelect = { activeTab = it }
                )
            }

            if (activeTab == "pair") {
                // ── Feature #2: Undangan Otomatis + Options + History ──
                item {
                    fun shareInvite(inv: InviteSession) {
                        val shareText = "Buka tautan ini di HP target untuk memasang & menghubungkan GHOSTECK (Distrax) otomatis ke akun ${inv.ownerName}:\n${inv.joinUrl}\n\nKode cadangan: ${inv.code}"
                        val sendIntent = Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(Intent.EXTRA_SUBJECT, "Undangan GHOSTECK (Distrax)")
                            putExtra(Intent.EXTRA_TEXT, shareText)
                        }
                        runCatching {
                            context.startActivity(Intent.createChooser(sendIntent, "Bagikan Tautan Undangan GHOSTECK"))
                        }
                    }
                    fun copyText(label: String, value: String, toastMsg: String) {
                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
                        cm.setPrimaryClip(ClipData.newPlainText(label, value))
                        Toast.makeText(context, toastMsg, Toast.LENGTH_SHORT).show()
                    }
                    val activeInvitesCount = inviteHistory.count { it.status == "active" }

                    GlassCard(modifier = Modifier.fillMaxWidth(), accent = NexusColors.CyanAccent) {
                        Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(Icons.Rounded.Link, contentDescription = null, tint = NexusColors.CyanAccent, modifier = Modifier.size(20.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("Undangan Otomatis (Tanpa PIN/QR)", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = NexusColors.TextPrimary)
                                    Text("Bagikan 1 tautan ke HP target. Setelah diinstal & dibuka 1x, otomatis terhubung ke akun Anda.", fontSize = 11.sp, color = NexusColors.TextMuted)
                                }
                            }

                            // Expiry & Max Uses selectors
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                listOf(1 to "1 Jam", 24 to "24 Jam", 168 to "7 Hari").forEach { (h, lbl) ->
                                    FilterChip(
                                        selected = inviteHours == h,
                                        onClick = { inviteHours = h },
                                        label = { Text(lbl, fontSize = 11.sp) }
                                    )
                                }
                                listOf(1, 5, 10).forEach { uses ->
                                    FilterChip(
                                        selected = inviteMaxUses == uses,
                                        onClick = { inviteMaxUses = uses },
                                        label = { Text("${uses}x", fontSize = 11.sp) }
                                    )
                                }
                            }

                            if (activeInvite != null) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .background(NexusColors.InnerSurface, RoundedCornerShape(14.dp))
                                        .border(1.dp, NexusColors.CyanAccent.copy(alpha = 0.3f), RoundedCornerShape(14.dp))
                                        .padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Text(
                                        text = "Kode: ${activeInvite.code} (${activeInvite.usedCount}/${activeInvite.maxUses} pakai)",
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = NexusColors.CyanAccent
                                    )
                                    Text(
                                        text = activeInvite.joinUrl,
                                        fontSize = 11.sp,
                                        color = NexusColors.TextMuted
                                    )
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Button(
                                    onClick = {
                                        if (activeInvite != null) {
                                            shareInvite(activeInvite)
                                        } else {
                                            onGenerateInvite(inviteHours, inviteMaxUses) { shareInvite(it) }
                                        }
                                    },
                                    enabled = !inviteLoading,
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(40.dp),
                                    shape = RoundedCornerShape(12.dp),
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = NexusColors.CyanAccent,
                                        contentColor = NexusColors.CanvasDeep
                                    )
                                ) {
                                    if (inviteLoading) {
                                        CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp, color = NexusColors.CanvasDeep)
                                    } else {
                                        Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(15.dp))
                                    }
                                    Spacer(Modifier.width(5.dp))
                                    Text(
                                        text = if (activeInvite == null) "Buat & Bagikan Link" else "Bagikan",
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 11.5.sp,
                                        maxLines = 1
                                    )
                                }
                                if (activeInvite != null) {
                                    OutlinedButton(
                                        onClick = { copyText("GHOSTECK Join URL", activeInvite.joinUrl, "Tautan undangan disalin") },
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(40.dp),
                                        shape = RoundedCornerShape(12.dp),
                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)
                                    ) {
                                        Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(14.dp))
                                        Spacer(Modifier.width(5.dp))
                                        Text("Salin", fontSize = 11.5.sp, maxLines = 1)
                                    }
                                    OutlinedButton(
                                        onClick = { onGenerateInvite(inviteHours, inviteMaxUses) { shareInvite(it) } },
                                        enabled = !inviteLoading,
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(40.dp),
                                        shape = RoundedCornerShape(12.dp),
                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)
                                    ) {
                                        Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(14.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("Baru", fontSize = 11.5.sp, maxLines = 1)
                                    }
                                }
                            }

                            // Expandable invite history list
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        showInviteHistory = !showInviteHistory
                                        if (showInviteHistory) onRefreshInvites()
                                    }
                                    .padding(top = 4.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Riwayat Tautan (${inviteHistory.size} · $activeInvitesCount Aktif)",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = NexusColors.TextPrimary
                                )
                                Icon(
                                    imageVector = if (showInviteHistory) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                                    contentDescription = null,
                                    tint = NexusColors.TextMuted
                                )
                            }

                            if (showInviteHistory) {
                                if (inviteHistory.isEmpty()) {
                                    Text("Belum ada riwayat tautan undangan.", fontSize = 11.sp, color = NexusColors.TextMuted)
                                } else {
                                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                        inviteHistory.take(10).forEach { inv ->
                                            val badgeColor = when (inv.status) {
                                                "active" -> NexusColors.EmeraldOk
                                                "used" -> NexusColors.CyanAccent
                                                "revoked" -> NexusColors.RoseAlert
                                                else -> NexusColors.TextMuted
                                            }
                                            val badgeLabel = when (inv.status) {
                                                "active" -> "Aktif"
                                                "used" -> "Terpakai"
                                                "revoked" -> "Dicabut"
                                                else -> "Kedaluwarsa"
                                            }
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .background(NexusColors.InnerSurface, RoundedCornerShape(12.dp))
                                                    .border(1.dp, Color(0x22FFFFFF), RoundedCornerShape(12.dp))
                                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Column(modifier = Modifier.weight(1f)) {
                                                    Text(inv.code, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = NexusColors.TextPrimary)
                                                    Text(
                                                        text = "$badgeLabel · ${inv.usedCount}/${inv.maxUses} pakai",
                                                        fontSize = 10.sp,
                                                        color = badgeColor
                                                    )
                                                }
                                                if (inv.status == "active") {
                                                    Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                                                        TextButton(onClick = { copyText("GHOSTECK Join URL", inv.joinUrl, "Tautan disalin") }) {
                                                            Text("Salin", fontSize = 11.sp, color = NexusColors.CyanAccent)
                                                        }
                                                        TextButton(onClick = { onRevokeInvite(inv.code) }) {
                                                            Text("Cabut", fontSize = 11.sp, color = NexusColors.RoseAlert)
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // ── Split Pairing Card: Hidden until requested, 2 separate options (QR vs PIN) ──
                item {
                    fun copyPin(pin: String) {
                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
                        cm.setPrimaryClip(ClipData.newPlainText("GHOSTECK PIN", pin))
                        Toast.makeText(context, "Kode pairing $pin disalin", Toast.LENGTH_SHORT).show()
                    }

                    GlassCard(modifier = Modifier.fillMaxWidth(), accent = cfg.backgroundStyle.primaryGlow) {
                        Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text("Pemasangan HP Target", fontSize = 17.sp, fontWeight = FontWeight.Bold, color = NexusColors.TextPrimary)
                                Text("Pilih metode pemasangan manual. Kode hanya dibuat saat Anda memintanya.", fontSize = 12.sp, color = NexusColors.TextMuted)
                            }

                            // Two distinct option tabs: Kode QR | Kode Pairing
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(NexusColors.InnerSurface, RoundedCornerShape(14.dp))
                                    .border(1.dp, Color(0x22FFFFFF), RoundedCornerShape(14.dp))
                                    .padding(4.dp),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                val isQrTab = pairMethod == "qr"
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(if (isQrTab) cfg.backgroundStyle.primaryGlow.copy(alpha = 0.25f) else Color.Transparent)
                                        .border(
                                            1.dp,
                                            if (isQrTab) cfg.backgroundStyle.primaryGlow.copy(alpha = 0.65f) else Color.Transparent,
                                            RoundedCornerShape(10.dp)
                                        )
                                        .clickable { pairMethod = "qr" }
                                        .padding(vertical = 10.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Icon(Icons.Rounded.QrCode2, contentDescription = null, modifier = Modifier.size(16.dp), tint = if (isQrTab) NexusColors.TextPrimary else NexusColors.TextMuted)
                                        Text("Kode QR", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = if (isQrTab) NexusColors.TextPrimary else NexusColors.TextMuted)
                                    }
                                }
                                val isPinTab = pairMethod == "pin"
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(if (isPinTab) cfg.backgroundStyle.primaryGlow.copy(alpha = 0.25f) else Color.Transparent)
                                        .border(
                                            1.dp,
                                            if (isPinTab) cfg.backgroundStyle.primaryGlow.copy(alpha = 0.65f) else Color.Transparent,
                                            RoundedCornerShape(10.dp)
                                        )
                                        .clickable { pairMethod = "pin" }
                                        .padding(vertical = 10.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Icon(Icons.Rounded.Key, contentDescription = null, modifier = Modifier.size(16.dp), tint = if (isPinTab) NexusColors.TextPrimary else NexusColors.TextMuted)
                                        Text("Kode Pairing", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = if (isPinTab) NexusColors.TextPrimary else NexusColors.TextMuted)
                                    }
                                }
                            }

                            if (pairMethod == "qr") {
                                if (!qrRevealed || activePairing == null) {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .background(NexusColors.InnerSurface, RoundedCornerShape(16.dp))
                                            .border(1.dp, Color(0x22FFFFFF), RoundedCornerShape(16.dp))
                                            .padding(20.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Icon(Icons.Rounded.QrCode2, contentDescription = null, tint = NexusColors.TextMuted, modifier = Modifier.size(44.dp))
                                        Text(
                                            text = "Kode QR disembunyikan demi keamanan sampai Anda memintanya.",
                                            fontSize = 12.sp,
                                            color = NexusColors.TextMuted
                                        )
                                        Button(
                                            onClick = {
                                                qrRevealed = true
                                                if (activePairing == null) onGeneratePairing()
                                            },
                                            shape = RoundedCornerShape(14.dp),
                                            colors = ButtonDefaults.buttonColors(
                                                containerColor = NexusColors.CyanAccent,
                                                contentColor = NexusColors.CanvasDeep
                                            )
                                        ) {
                                            Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(6.dp))
                                            Text("Tampilkan Kode QR", fontWeight = FontWeight.Bold)
                                        }
                                    }
                                } else {
                                    val qrBitmap = remember(activePairing.qrPayload) { generateQrBitmap(activePairing.qrPayload) }
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .background(NexusColors.InnerSurface, RoundedCornerShape(18.dp))
                                            .border(1.dp, cfg.backgroundStyle.primaryGlow.copy(alpha = 0.35f), RoundedCornerShape(18.dp))
                                            .padding(16.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        if (qrBitmap != null) {
                                            Box(
                                                modifier = Modifier
                                                    .background(Color.White, RoundedCornerShape(16.dp))
                                                    .padding(10.dp)
                                            ) {
                                                Image(
                                                    bitmap = qrBitmap.asImageBitmap(),
                                                    contentDescription = "Kode QR Pemasangan GHOSTECK",
                                                    modifier = Modifier.size(185.dp)
                                                )
                                            }
                                        }
                                        Text(
                                            text = "Berlaku 5 menit · Pindai dari aplikasi GHOSTECK",
                                            fontSize = 11.sp,
                                            color = NexusColors.TextMuted
                                        )
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            OutlinedButton(
                                                onClick = { onGeneratePairing() },
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .height(40.dp),
                                                shape = RoundedCornerShape(12.dp),
                                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)
                                            ) {
                                                Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(15.dp))
                                                Spacer(Modifier.width(5.dp))
                                                Text("Perbarui QR", fontSize = 12.sp, maxLines = 1)
                                            }
                                            OutlinedButton(
                                                onClick = {
                                                    qrRevealed = false
                                                    pinRevealed = false
                                                    onClearPairing()
                                                },
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .height(40.dp),
                                                shape = RoundedCornerShape(12.dp),
                                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)
                                            ) {
                                                Icon(Icons.Rounded.VisibilityOff, contentDescription = null, modifier = Modifier.size(15.dp), tint = NexusColors.TextMuted)
                                                Spacer(Modifier.width(5.dp))
                                                Text("Sembunyikan", fontSize = 12.sp, color = NexusColors.TextMuted, maxLines = 1)
                                            }
                                        }
                                    }
                                }
                            } else {
                                if (!pinRevealed || activePairing == null) {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .background(NexusColors.InnerSurface, RoundedCornerShape(16.dp))
                                            .border(1.dp, Color(0x22FFFFFF), RoundedCornerShape(16.dp))
                                            .padding(20.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Icon(Icons.Rounded.Key, contentDescription = null, tint = NexusColors.TextMuted, modifier = Modifier.size(44.dp))
                                        Text(
                                            text = "Kode pairing 6 digit disembunyikan sampai Anda memintanya.",
                                            fontSize = 12.sp,
                                            color = NexusColors.TextMuted
                                        )
                                        Button(
                                            onClick = {
                                                pinRevealed = true
                                                if (activePairing == null) onGeneratePairing()
                                            },
                                            shape = RoundedCornerShape(14.dp),
                                            colors = ButtonDefaults.buttonColors(
                                                containerColor = NexusColors.CyanAccent,
                                                contentColor = NexusColors.CanvasDeep
                                            )
                                        ) {
                                            Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(6.dp))
                                            Text("Tampilkan Kode Pairing", fontWeight = FontWeight.Bold)
                                        }
                                    }
                                } else {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .background(NexusColors.InnerSurface, RoundedCornerShape(18.dp))
                                            .border(1.dp, cfg.backgroundStyle.primaryGlow.copy(alpha = 0.35f), RoundedCornerShape(18.dp))
                                            .padding(20.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Text("Kode Pairing 6 Digit", fontSize = 12.sp, color = NexusColors.TextMuted)
                                        Text(
                                            text = activePairing.pin,
                                            fontSize = 36.sp,
                                            fontWeight = FontWeight.Black,
                                            letterSpacing = 6.sp,
                                            color = NexusColors.CyanAccent
                                        )
                                        Text(
                                            text = "Berlaku 5 menit · Masukkan di aplikasi GHOSTECK",
                                            fontSize = 11.sp,
                                            color = NexusColors.TextMuted
                                        )
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Button(
                                                onClick = { copyPin(activePairing.pin) },
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .height(40.dp),
                                                shape = RoundedCornerShape(12.dp),
                                                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
                                                colors = ButtonDefaults.buttonColors(
                                                    containerColor = NexusColors.CyanAccent,
                                                    contentColor = NexusColors.CanvasDeep
                                                )
                                            ) {
                                                Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(14.dp))
                                                Spacer(Modifier.width(4.dp))
                                                Text("Salin", fontSize = 11.5.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                                            }
                                            OutlinedButton(
                                                onClick = { onGeneratePairing() },
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .height(40.dp),
                                                shape = RoundedCornerShape(12.dp),
                                                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp)
                                            ) {
                                                Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(14.dp))
                                                Spacer(Modifier.width(4.dp))
                                                Text("Baru", fontSize = 11.5.sp, maxLines = 1)
                                            }
                                            OutlinedButton(
                                                onClick = {
                                                    qrRevealed = false
                                                    pinRevealed = false
                                                    onClearPairing()
                                                },
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .height(40.dp),
                                                shape = RoundedCornerShape(12.dp),
                                                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp)
                                            ) {
                                                Icon(Icons.Rounded.VisibilityOff, contentDescription = null, modifier = Modifier.size(14.dp), tint = NexusColors.TextMuted)
                                                Spacer(Modifier.width(4.dp))
                                                Text("Tutup", fontSize = 11.5.sp, color = NexusColors.TextMuted, maxLines = 1)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            if (activeTab == "pending") {
                if (pendingPairings.isEmpty()) {
                    item {
                        GlassCard(modifier = Modifier.fillMaxWidth()) {
                            Text(
                                text = "Tidak ada permintaan persetujuan pemasangan saat ini.",
                                fontSize = 12.sp,
                                color = NexusColors.TextMuted,
                                modifier = Modifier.padding(16.dp)
                            )
                        }
                    }
                } else {
                    items(pendingPairings, key = { it.id }) { pending ->
                        GlassCard(modifier = Modifier.fillMaxWidth(), accent = NexusColors.AmberWarn) {
                            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Text(pending.deviceName ?: "Perangkat Android", fontWeight = FontWeight.SemiBold, color = NexusColors.TextPrimary)
                                Text(
                                    text = "${pending.model} · Android ${pending.androidVersion} · PIN ${pending.pin}",
                                    fontSize = 12.sp,
                                    color = NexusColors.TextMuted
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Button(
                                        onClick = { onApprovePairing(pending.id) },
                                        modifier = Modifier.weight(1f).height(42.dp),
                                        shape = RoundedCornerShape(12.dp)
                                    ) {
                                        Text("Setujui", fontWeight = FontWeight.Bold, maxLines = 1)
                                    }
                                    OutlinedButton(
                                        onClick = { onRejectPairing(pending.id) },
                                        modifier = Modifier.weight(1f).height(42.dp),
                                        shape = RoundedCornerShape(12.dp)
                                    ) {
                                        Text("Tolak", maxLines = 1)
                                    }
                                }
                            }
                        }
                    }
                }
            }

            if (activeTab == "list") {
                if (allGroups.isNotEmpty()) {
                    item {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            allGroups.forEach { group ->
                                FilterChip(
                                    selected = selectedGroup == group,
                                    onClick = { selectedGroup = group },
                                    label = { Text(group, fontSize = 12.sp) }
                                )
                            }
                        }
                    }
                }

                if (visibleDevices.isEmpty()) {
                    item {
                        GlassCard(modifier = Modifier.fillMaxWidth()) {
                            Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(
                                    text = if (devices.isEmpty()) "Belum ada perangkat terdaftar." else "Tidak ada perangkat di grup \"$selectedGroup\".",
                                    fontWeight = FontWeight.SemiBold,
                                    color = NexusColors.TextPrimary
                                )
                                OutlinedButton(onClick = { activeTab = "pair" }, shape = RoundedCornerShape(12.dp)) {
                                    Text("Buka Panel Pasangkan HP")
                                }
                            }
                        }
                    }
                } else {
                    items(visibleDevices, key = { it.id }) { device ->
                        val selected = device.id == selectedDeviceId
                        GlassCard(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onSelectDevice(device.id) },
                            accent = if (selected) NexusColors.CyanAccent else null
                        ) {
                            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(40.dp)
                                            .clip(CircleShape)
                                            .background(
                                                if (selected) NexusColors.CyanAccent.copy(alpha = 0.22f)
                                                else NexusColors.InnerSurface
                                            )
                                            .border(
                                                1.dp,
                                                if (selected) NexusColors.CyanAccent.copy(alpha = 0.6f) else Color(0x28FFFFFF),
                                                CircleShape
                                            ),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = deviceAvatarIcon(device.avatarKey),
                                            contentDescription = null,
                                            tint = if (selected) NexusColors.CyanAccent else NexusColors.TextPrimary,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                    Column(modifier = Modifier.weight(1f)) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Text(
                                                text = if (selected) "${device.name} (Aktif)" else device.name,
                                                fontWeight = FontWeight.Bold,
                                                color = if (selected) NexusColors.CyanAccent else NexusColors.TextPrimary
                                            )
                                            if (!device.groupLabel.isNullOrBlank()) {
                                                Text(
                                                    text = device.groupLabel,
                                                    fontSize = 10.sp,
                                                    fontWeight = FontWeight.SemiBold,
                                                    color = NexusColors.CyanAccent,
                                                    modifier = Modifier
                                                        .background(NexusColors.CyanAccent.copy(alpha = 0.14f), RoundedCornerShape(6.dp))
                                                        .padding(horizontal = 6.dp, vertical = 2.dp)
                                                )
                                            }
                                        }
                                        Text("${device.manufacturer} ${device.model} · Android ${device.androidVersion}", fontSize = 12.sp, color = NexusColors.TextMuted)
                                    }
                                    Text(
                                        text = if (device.online) "Aktif" else "Terputus",
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = if (device.online) NexusColors.EmeraldOk else NexusColors.TextMuted
                                    )
                                }

                                Text(
                                    text = "Baterai ${device.batteryLevel}% · Jaringan ${NexusIdText.networkTypeLabel(device.networkType)} · ${NexusIdText.lockModeLabel(device.enforcementMode)}",
                                    fontSize = 12.sp,
                                    color = NexusColors.TextMuted
                                )

                                if (device.focusMode.active) {
                                    Text(
                                        text = "Mode Fokus aktif · ${device.focusMode.packages.size} aplikasi hiburan dikunci",
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = NexusColors.AmberWarn
                                    )
                                }

                                if (!device.online) {
                                    val isReconnecting = reconnectingDeviceId == device.id
                                    Button(
                                        onClick = { onReconnectDevice(device.id) },
                                        enabled = !isReconnecting,
                                        modifier = Modifier.fillMaxWidth(),
                                        shape = RoundedCornerShape(12.dp),
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = NexusColors.AmberWarn,
                                            contentColor = NexusColors.CanvasDeep
                                        )
                                    ) {
                                        if (isReconnecting) {
                                            CircularProgressIndicator(modifier = Modifier.size(15.dp), strokeWidth = 2.dp, color = NexusColors.CanvasDeep)
                                        } else {
                                            Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                                        }
                                        Spacer(Modifier.width(6.dp))
                                        Text(
                                            text = if (isReconnecting) "Menghubungkan Kembali..." else "Hubungkan Kembali",
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 12.sp
                                        )
                                    }
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    OutlinedButton(
                                        onClick = { onSelectDevice(device.id) },
                                        modifier = Modifier.weight(1f).height(38.dp),
                                        shape = RoundedCornerShape(12.dp),
                                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp)
                                    ) {
                                        Text(if (selected) "Terpilih" else "Pilih", fontSize = 11.5.sp, maxLines = 1)
                                    }
                                    OutlinedButton(
                                        onClick = { editingDevice = device },
                                        modifier = Modifier.weight(1f).height(38.dp),
                                        shape = RoundedCornerShape(12.dp),
                                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp)
                                    ) {
                                        Icon(Icons.Rounded.Edit, contentDescription = null, modifier = Modifier.size(14.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("Edit", fontSize = 11.5.sp, maxLines = 1)
                                    }
                                    OutlinedButton(
                                        onClick = { pendingRevokeDevice = device },
                                        modifier = Modifier.weight(1f).height(38.dp),
                                        shape = RoundedCornerShape(12.dp),
                                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp)
                                    ) {
                                        Icon(Icons.Rounded.Delete, contentDescription = null, tint = NexusColors.RoseAlert, modifier = Modifier.size(14.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("Cabut", color = NexusColors.RoseAlert, fontSize = 11.5.sp, maxLines = 1)
                                    }
                                }
                            }
                        }
                    }
                }
            }

            item {
                Box(modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp), contentAlignment = Alignment.Center) {
                    Text(
                        text = "GHOSTECK REMOTE · Distrax · v${BuildConfig.VERSION_NAME} (Build ${BuildConfig.VERSION_CODE}) · Rilis ${BuildConfig.RELEASE_DATE}",
                        fontSize = 11.sp,
                        color = NexusColors.TextMuted
                    )
                }
            }
        }
    }
}

private fun generateQrBitmap(content: String): Bitmap? = runCatching {
    val matrix = QRCodeWriter().encode(content, BarcodeFormat.QR_CODE, 420, 420)
    val bmp = Bitmap.createBitmap(420, 420, Bitmap.Config.RGB_565)
    for (x in 0 until 420) {
        for (y in 0 until 420) {
            bmp.setPixel(x, y, if (matrix[x, y]) android.graphics.Color.BLACK else android.graphics.Color.WHITE)
        }
    }
    bmp
}.getOrNull()
