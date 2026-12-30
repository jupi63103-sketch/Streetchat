package com.example.ui.screens

import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Directions
import androidx.compose.material.icons.filled.Forum
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.NotificationsOff
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.AlarmReason
import com.example.data.AlarmStatus
import com.example.data.ConvoyAlarm
import com.example.data.ConvoyMember
import com.example.data.DirectMessage
import com.example.data.GeoMath
import com.example.data.GroupMessage
import com.example.data.MemberRole
import com.example.data.MessageKind
import com.example.data.UiState
import com.example.ui.theme.CockpitBorder
import com.example.ui.theme.CockpitCard
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.OfflineSlate
import com.example.ui.theme.OnlineEmerald
import com.example.ui.theme.SignalAmber
import com.example.ui.theme.SirenRed
import com.example.ui.theme.TelemetryCyan
import java.text.SimpleDateFormat
import java.util.Locale

@Composable
fun MembersTabContent(
    groupCode: String,
    groupName: String,
    destinationName: String,
    members: List<ConvoyMember>,
    currentUserId: String,
    isLeader: Boolean,
    myLocation: Pair<Double, Double>,
    onNavigateMember: (ConvoyMember) -> Unit,
    onCallMember: (ConvoyMember) -> Unit,
    onMessageMember: (ConvoyMember) -> Unit,
    onAssignRole: (String, MemberRole) -> Unit
) {
    val context = LocalContext.current

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        item {
            Surface(
                color = SignalAmber.copy(alpha = 0.12f),
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, SignalAmber.copy(alpha = 0.45f), RoundedCornerShape(18.dp))
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Kode Undangan: $groupCode",
                            style = MaterialTheme.typography.titleMedium,
                            color = SignalAmber,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Bagikan agar anggota baru langsung muncul di peta live.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                    Button(
                        onClick = {
                            val shareText = "Gabung konvoi \"$groupName\" di aplikasi Konvoi!\n" +
                                "Kode undangan: $groupCode\n" +
                                "Titik kumpul: $destinationName"
                            val intent = Intent(Intent.ACTION_SEND).apply {
                                type = "text/plain"
                                putExtra(Intent.EXTRA_TEXT, shareText)
                            }
                            context.startActivity(Intent.createChooser(intent, "Bagikan Undangan Konvoi"))
                        },
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = SignalAmber, contentColor = ObsidianBg),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                        modifier = Modifier.testTag("members_share_invite_button")
                    ) {
                        Icon(Icons.Filled.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Undang", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        items(members, key = { it.uid.ifBlank { it.id } }) { member ->
            val isMe = member.uid == currentUserId
            val dist = if (isMe) 0.0 else GeoMath.distanceMeters(
                myLocation.first, myLocation.second,
                member.latitude, member.longitude
            )
            val roleColor = when (member.safeRole) {
                MemberRole.LEADER -> SignalAmber
                MemberRole.SWEEPER -> TelemetryCyan
                MemberRole.MEMBER -> if (member.online) OnlineEmerald else OfflineSlate
            }

            Surface(
                color = CockpitCard,
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, CockpitBorder, RoundedCornerShape(18.dp))
                    .testTag("member_card_${member.uid}")
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(44.dp)
                                .background(roleColor.copy(alpha = 0.2f), CircleShape)
                                .border(2.dp, roleColor, CircleShape)
                        ) {
                            Text(
                                text = GeoMath.initialsOf(member.displayName),
                                style = MaterialTheme.typography.titleMedium,
                                color = roleColor,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = if (isMe) "${member.displayName} (Anda)" else member.displayName,
                                    style = MaterialTheme.typography.titleMedium,
                                    maxLines = 1
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = member.safeRole.labelId,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = ObsidianBg,
                                    modifier = Modifier
                                        .background(roleColor, RoundedCornerShape(6.dp))
                                        .padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                            Text(
                                text = member.vehicleLabel.ifBlank { if (member.online) "Online" else "Offline" },
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    Spacer(Modifier.height(10.dp))

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        MetricBadge(Icons.Filled.LocationOn, if (isMe) "0 m" else GeoMath.formatDistance(dist), TelemetryCyan)
                        MetricBadge(Icons.Filled.Speed, "${member.speedKmh.toInt()} km/j", SignalAmber)
                        MetricBadge(Icons.Filled.BatteryChargingFull, "${member.safeBattery}%", if (member.safeBattery < 20) SirenRed else OnlineEmerald)
                    }

                    if (!isMe) {
                        Spacer(Modifier.height(10.dp))
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            OutlinedButton(
                                onClick = { onNavigateMember(member) },
                                shape = RoundedCornerShape(10.dp),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                            ) {
                                Icon(Icons.Filled.Directions, contentDescription = null, modifier = Modifier.size(16.dp), tint = SignalAmber)
                                Spacer(Modifier.width(4.dp))
                                Text("Arahkan", color = SignalAmber)
                            }
                            IconButton(onClick = { onCallMember(member) }) {
                                Icon(Icons.Filled.Call, contentDescription = "Telepon ${member.displayName}", tint = OnlineEmerald)
                            }
                            IconButton(onClick = { onMessageMember(member) }) {
                                Icon(Icons.Filled.Forum, contentDescription = "Pesan pribadi", tint = TelemetryCyan)
                            }
                            if (isLeader && member.safeRole != MemberRole.LEADER) {
                                TextButton(
                                    onClick = {
                                        val next = if (member.safeRole == MemberRole.SWEEPER) MemberRole.MEMBER else MemberRole.SWEEPER
                                        onAssignRole(member.uid, next)
                                    }
                                ) {
                                    Text(
                                        text = if (member.safeRole == MemberRole.SWEEPER) "Lepas Sweeper" else "Jadikan Sweeper",
                                        style = MaterialTheme.typography.labelLarge
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MetricBadge(icon: androidx.compose.ui.graphics.vector.ImageVector, text: String, tint: Color) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(14.dp))
        Spacer(Modifier.width(3.dp))
        Text(text, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurface)
    }
}

@Composable
fun ChatTabContent(
    groupMessagesState: UiState<List<GroupMessage>>,
    directMessagesState: UiState<List<DirectMessage>>,
    members: List<ConvoyMember>,
    currentUserId: String,
    myLocation: Pair<Double, Double>,
    activeDmRecipient: ConvoyMember?,
    onSelectDmRecipient: (ConvoyMember?) -> Unit,
    onSendGroupMessage: (String, MessageKind) -> Unit,
    onSendDirectMessage: (ConvoyMember, String) -> Unit
) {
    var draft by remember { mutableStateOf("") }
    val listState = rememberLazyListState()
    val timeFormat = remember { SimpleDateFormat("HH:mm", Locale.getDefault()) }

    val otherMembers = remember(members, currentUserId) { members.filter { it.uid != currentUserId } }
    val groupMessages = (groupMessagesState as? UiState.Success)?.data.orEmpty()
    val allDms = (directMessagesState as? UiState.Success)?.data.orEmpty()
    val filteredDms = remember(allDms, activeDmRecipient) {
        if (activeDmRecipient == null) emptyList()
        else allDms.filter {
            it.senderId == activeDmRecipient.uid || it.recipientId == activeDmRecipient.uid
        }
    }

    LaunchedEffect(groupMessages.size, filteredDms.size, activeDmRecipient) {
        val count = if (activeDmRecipient == null) groupMessages.size else filteredDms.size
        if (count > 0) listState.animateScrollToItem(count - 1)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .imePadding()
    ) {
        // Channel Switcher (Group vs Private DM)
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp)
        ) {
            FilterChip(
                selected = activeDmRecipient == null,
                onClick = { onSelectDmRecipient(null) },
                label = { Text("Grup Konvoi") }
            )
            otherMembers.forEach { member ->
                FilterChip(
                    selected = activeDmRecipient?.uid == member.uid,
                    onClick = { onSelectDmRecipient(member) },
                    label = { Text("DM: ${member.displayName.substringBefore(" ")}") }
                )
            }
        }

        // Messages List
        LazyColumn(
            state = listState,
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
        ) {
            if (activeDmRecipient == null) {
                if (groupMessages.isEmpty()) {
                    item {
                        EmptyHintCard("Mulai koordinasi", "Kirim status jalan atau lokasi Anda ke seluruh rombongan.")
                    }
                } else {
                    items(groupMessages, key = { it.id }) { msg ->
                        val isMine = msg.senderId == currentUserId
                        val isAlarm = msg.safeKind == MessageKind.ALARM
                        val time = timeFormat.format((msg.createdAt ?: com.google.firebase.Timestamp.now()).toDate())
                        ChatBubble(
                            senderName = msg.senderName,
                            text = msg.text,
                            time = time,
                            isMine = isMine,
                            highlightError = isAlarm
                        )
                    }
                }
            } else {
                if (filteredDms.isEmpty()) {
                    item {
                        EmptyHintCard(
                            "Pesan Privat Terenkripsi Akses",
                            "Hanya Anda dan ${activeDmRecipient.displayName} yang dapat membaca percakapan ini."
                        )
                    }
                } else {
                    items(filteredDms, key = { it.id }) { dm ->
                        val time = timeFormat.format((dm.createdAt ?: com.google.firebase.Timestamp.now()).toDate())
                        ChatBubble(
                            senderName = dm.senderName,
                            text = dm.text,
                            time = time,
                            isMine = dm.senderId == currentUserId,
                            highlightError = false
                        )
                    }
                }
            }
        }

        // Quick Touring Status Chips
        val quickReplies = listOf("Aman, lanjut!", "Lampu merah", "Isi bensin", "Tunggu di depan")
        Row(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 4.dp)
        ) {
            quickReplies.forEach { reply ->
                Surface(
                    color = CockpitCard,
                    shape = RoundedCornerShape(50),
                    modifier = Modifier
                        .border(1.dp, CockpitBorder, RoundedCornerShape(50))
                        .clickable {
                            if (activeDmRecipient == null) onSendGroupMessage(reply, MessageKind.TEXT)
                            else onSendDirectMessage(activeDmRecipient, reply)
                        }
                ) {
                    Text(
                        text = reply,
                        style = MaterialTheme.typography.labelLarge,
                        color = TelemetryCyan,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                    )
                }
            }
        }

        // Input Bar
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp)
        ) {
            if (activeDmRecipient == null) {
                IconButton(
                    onClick = {
                        val locText = String.format(
                            Locale.US,
                            "📍 Lokasi saya: %.5f, %.5f",
                            myLocation.first,
                            myLocation.second
                        )
                        onSendGroupMessage(locText, MessageKind.LOCATION)
                    },
                    modifier = Modifier.testTag("share_location_chat_button")
                ) {
                    Icon(Icons.Filled.LocationOn, contentDescription = "Bagikan koordinat", tint = SignalAmber)
                }
            }
            OutlinedTextField(
                value = draft,
                onValueChange = { draft = it.take(500) },
                placeholder = {
                    Text(if (activeDmRecipient == null) "Pesan ke grup..." else "DM ke ${activeDmRecipient.displayName}...")
                },
                singleLine = true,
                shape = RoundedCornerShape(24.dp),
                modifier = Modifier
                    .weight(1f)
                    .testTag("chat_input")
            )
            Spacer(Modifier.width(6.dp))
            IconButton(
                onClick = {
                    val text = draft.trim()
                    if (text.isNotEmpty()) {
                        if (activeDmRecipient == null) onSendGroupMessage(text, MessageKind.TEXT)
                        else onSendDirectMessage(activeDmRecipient, text)
                        draft = ""
                    }
                },
                modifier = Modifier
                    .background(SignalAmber, CircleShape)
                    .testTag("send_chat_button")
            ) {
                Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "Kirim pesan", tint = ObsidianBg)
            }
        }
    }
}

@Composable
private fun ChatBubble(
    senderName: String,
    text: String,
    time: String,
    isMine: Boolean,
    highlightError: Boolean
) {
    val bgColor = when {
        highlightError -> SirenRed.copy(alpha = 0.25f)
        isMine -> SignalAmber.copy(alpha = 0.22f)
        else -> CockpitCard
    }
    Column(
        horizontalAlignment = if (isMine) Alignment.End else Alignment.Start,
        modifier = Modifier.fillMaxWidth()
    ) {
        Surface(
            color = bgColor,
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier
                .widthIn(max = 300.dp)
                .border(1.dp, if (highlightError) SirenRed else CockpitBorder, RoundedCornerShape(16.dp))
        ) {
            Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                if (!isMine || highlightError) {
                    Text(
                        text = senderName,
                        style = MaterialTheme.typography.labelMedium,
                        color = if (highlightError) SirenRed else TelemetryCyan,
                        fontWeight = FontWeight.Bold
                    )
                }
                Text(text = text, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface)
                Text(
                    text = time,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.align(Alignment.End)
                )
            }
        }
    }
}

@Composable
fun AlarmTabContent(
    alarmsState: UiState<List<ConvoyAlarm>>,
    hasLocationPermission: Boolean,
    hasNotificationPermission: Boolean,
    isTrackingActive: Boolean,
    onTriggerAlarm: (AlarmReason, String) -> Unit,
    onResolveAlarm: (String) -> Unit,
    onNavigateToAlarm: (ConvoyAlarm) -> Unit,
    onTestSiren: () -> Unit,
    onStopSiren: () -> Unit,
    onRequestPermissions: () -> Unit,
    onToggleTracking: () -> Unit
) {
    val context = LocalContext.current
    val alarms = (alarmsState as? UiState.Success)?.data.orEmpty()

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        // Emergency SOS Grid
        item {
            Surface(
                color = SirenRed.copy(alpha = 0.14f),
                shape = RoundedCornerShape(22.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, SirenRed.copy(alpha = 0.6f), RoundedCornerShape(22.dp))
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.Warning, contentDescription = null, tint = SirenRed)
                        Spacer(Modifier.width(8.dp))
                        Text("Panel Alarm Darurat (SOS)", style = MaterialTheme.typography.titleLarge, color = SirenRed)
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = "Tekan untuk memicu sirine keras dan mengirim koordinat langsung ke seluruh grup.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(12.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        Button(
                            colors = ButtonDefaults.buttonColors(containerColor = SirenRed, contentColor = Color.White),
                            onClick = { onTriggerAlarm(AlarmReason.DARURAT, "Butuh bantuan segera!") },
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.weight(1f).height(52.dp).testTag("alarm_darurat_button")
                        ) {
                            Text("DARURAT!", fontWeight = FontWeight.Bold)
                        }
                        Button(
                            colors = ButtonDefaults.buttonColors(containerColor = SignalAmber, contentColor = ObsidianBg),
                            onClick = { onTriggerAlarm(AlarmReason.MOGOK, "Kendaraan bermasalah") },
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.weight(1f).height(52.dp).testTag("alarm_mogok_button")
                        ) {
                            Text("MOGOK", fontWeight = FontWeight.Bold)
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        OutlinedButton(
                            onClick = { onTriggerAlarm(AlarmReason.TERTINGGAL, "Terpisah dari rombongan") },
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.weight(1f).height(48.dp)
                        ) {
                            Text("Tertinggal")
                        }
                        OutlinedButton(
                            onClick = { onTriggerAlarm(AlarmReason.ISTIRAHAT, "Mohon menepi sejenak") },
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.weight(1f).height(48.dp)
                        ) {
                            Text("Istirahat")
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        OutlinedButton(
                            onClick = onTestSiren,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1f).testTag("test_siren_button")
                        ) {
                            Icon(Icons.Filled.VolumeUp, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Uji Sirine")
                        }
                        OutlinedButton(
                            onClick = onStopSiren,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1f).testTag("stop_siren_button")
                        ) {
                            Icon(Icons.Filled.NotificationsOff, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Matikan")
                        }
                    }
                }
            }
        }

        // Device Readiness Checklist (for real touring reliability)
        item {
            Surface(
                color = CockpitCard,
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, CockpitBorder, RoundedCornerShape(18.dp))
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.Security, contentDescription = null, tint = TelemetryCyan, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Kesiapan HP untuk Touring", style = MaterialTheme.typography.titleMedium)
                    }
                    ReadinessRow("Izin Lokasi GPS Presisi", hasLocationPermission, onRequestPermissions)
                    ReadinessRow("Izin Notifikasi Alarm", hasNotificationPermission, onRequestPermissions)
                    ReadinessRow("Pelacakan Foreground Aktif", isTrackingActive, onToggleTracking)
                    TextButton(
                        onClick = {
                            try {
                                context.startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
                            } catch (_: Exception) { }
                        }
                    ) {
                        Icon(Icons.Filled.NotificationsActive, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Buka Pengaturan Optimasi Baterai")
                    }
                }
            }
        }

        // Alarm Log
        item {
            Text(
                text = "RIWAYAT ALARM GRUP",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        if (alarms.isEmpty()) {
            item {
                EmptyHintCard("Situasi aman", "Belum ada alarm darurat yang tercatat pada konvoi ini.")
            }
        } else {
            items(alarms, key = { it.id }) { alarm ->
                val active = alarm.safeStatus == AlarmStatus.ACTIVE
                Surface(
                    color = if (active) SirenRed.copy(alpha = 0.18f) else CockpitCard,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, if (active) SirenRed else CockpitBorder, RoundedCornerShape(16.dp))
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = "${alarm.safeReason.titleId} • ${alarm.senderName}",
                                style = MaterialTheme.typography.titleMedium,
                                color = if (active) SirenRed else MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = if (active) "AKTIF" else "SELESAI",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (active) SirenRed else OnlineEmerald,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        if (alarm.note.isNotBlank()) {
                            Spacer(Modifier.height(4.dp))
                            Text(alarm.note, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Spacer(Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                onClick = { onNavigateToAlarm(alarm) },
                                shape = RoundedCornerShape(10.dp),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                            ) {
                                Icon(Icons.Filled.Directions, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Buka Peta")
                            }
                            if (active) {
                                Button(
                                    onClick = { onResolveAlarm(alarm.id) },
                                    colors = ButtonDefaults.buttonColors(containerColor = OnlineEmerald, contentColor = ObsidianBg),
                                    shape = RoundedCornerShape(10.dp),
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                                ) {
                                    Icon(Icons.Filled.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Selesai", fontWeight = FontWeight.Bold)
                                }
                            } else if (alarm.resolvedByName.isNotBlank()) {
                                Text(
                                    text = "Ditangani: ${alarm.resolvedByName}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = OnlineEmerald,
                                    modifier = Modifier.align(Alignment.CenterVertically)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ReadinessRow(label: String, ok: Boolean, onFix: () -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                imageVector = Icons.Filled.CheckCircle,
                contentDescription = null,
                tint = if (ok) OnlineEmerald else OfflineSlate,
                modifier = Modifier.size(18.dp)
            )
            Spacer(Modifier.width(8.dp))
            Text(label, style = MaterialTheme.typography.bodyMedium)
        }
        if (!ok) {
            TextButton(onClick = onFix) {
                Text("Aktifkan", color = SignalAmber)
            }
        } else {
            Text("Siap", style = MaterialTheme.typography.labelMedium, color = OnlineEmerald)
        }
    }
}

@Composable
private fun EmptyHintCard(title: String, subtitle: String) {
    Surface(
        color = CockpitCard,
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, CockpitBorder, RoundedCornerShape(16.dp))
    ) {
        Column(modifier = Modifier.padding(18.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(4.dp))
            Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
