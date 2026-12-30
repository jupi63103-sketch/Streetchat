package com.example.ui.screens

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ExitToApp
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Directions
import androidx.compose.material.icons.filled.EditLocationAlt
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.Forum
import androidx.compose.material.icons.filled.GpsFixed
import androidx.compose.material.icons.filled.GpsOff
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.NotificationsOff
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.AlarmReason
import com.example.data.AlarmStatus
import com.example.data.ConvoyAlarm
import com.example.data.ConvoyGroup
import com.example.data.ConvoyMember
import com.example.data.DirectMessage
import com.example.data.GeoMath
import com.example.data.GroupMessage
import com.example.data.MemberRole
import com.example.data.MessageKind
import com.example.data.POPULAR_TOURING_DESTINATIONS
import com.example.data.UiState
import com.example.ui.components.ConvoyLiveMapView
import com.example.ui.components.MapFocusRequest
import com.example.ui.theme.CockpitBorder
import com.example.ui.theme.CockpitCard
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.OfflineSlate
import com.example.ui.theme.OnlineEmerald
import com.example.ui.theme.SignalAmber
import com.example.ui.theme.SirenRed
import com.example.ui.theme.TelemetryCyan

private enum class RoomTab(val label: String, val icon: ImageVector) {
    MAP("Peta", Icons.Filled.LocationOn),
    MEMBERS("Anggota", Icons.Filled.Group),
    CHAT("Obrolan", Icons.Filled.Forum),
    ALARM("Darurat", Icons.Filled.Warning)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ConvoyRoomScreen(
    groupState: UiState<ConvoyGroup?>,
    membersState: UiState<List<ConvoyMember>>,
    groupMessagesState: UiState<List<GroupMessage>>,
    directMessagesState: UiState<List<DirectMessage>>,
    alarmsState: UiState<List<ConvoyAlarm>>,
    currentUserId: String,
    myLocation: Pair<Double, Double>,
    mySpeedKmh: Double,
    isTrackingActive: Boolean,
    hasLocationPermission: Boolean,
    hasNotificationPermission: Boolean,
    onBack: () -> Unit,
    onToggleTracking: () -> Unit,
    onRequestPermissions: () -> Unit,
    onStopSiren: () -> Unit,
    onTestSiren: () -> Unit,
    onTriggerAlarm: (AlarmReason, String) -> Unit,
    onResolveAlarm: (String) -> Unit,
    onSendGroupMessage: (String, MessageKind) -> Unit,
    onSendDirectMessage: (ConvoyMember, String) -> Unit,
    onAssignRole: (String, MemberRole) -> Unit,
    onUpdateDestination: (String, Double, Double) -> Unit,
    onLeaveOrComplete: (Boolean) -> Unit,
    onNotify: (String) -> Unit
) {
    BackHandler { onBack() }

    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current

    var selectedTab by remember { mutableStateOf(RoomTab.MAP) }
    var selectedMemberUid by remember { mutableStateOf<String?>(null) }
    var dmRecipient by remember { mutableStateOf<ConvoyMember?>(null) }
    var showSosDialog by remember { mutableStateOf(false) }
    var showDestinationDialog by remember { mutableStateOf(false) }
    var showLeaveDialog by remember { mutableStateOf(false) }

    val group = (groupState as? UiState.Success)?.data
    val members = (membersState as? UiState.Success)?.data.orEmpty()
    val alarms = (alarmsState as? UiState.Success)?.data.orEmpty()
    val activeAlarms = remember(alarms) { alarms.filter { it.safeStatus == AlarmStatus.ACTIVE } }
    val isLeader = group?.leaderId == currentUserId

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 600.dp

        Scaffold(
            containerColor = MaterialTheme.colorScheme.background,
            contentWindowInsets = WindowInsets.navigationBars,
            topBar = {
                TopAppBar(
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surface),
                    navigationIcon = {
                        IconButton(onClick = onBack, modifier = Modifier.testTag("room_back_button")) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Kembali ke daftar grup")
                        }
                    },
                    title = {
                        Column {
                            Text(
                                text = group?.name ?: "Memuat Grup...",
                                style = MaterialTheme.typography.titleLarge,
                                maxLines = 1
                            )
                            if (group != null) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.clickable {
                                        clipboard.setText(AnnotatedString(group.code))
                                        onNotify("Kode ${group.code} disalin.")
                                    }
                                ) {
                                    Text(
                                        text = "KODE: ${group.code}",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = TelemetryCyan
                                    )
                                    Spacer(Modifier.width(4.dp))
                                    Icon(Icons.Filled.ContentCopy, contentDescription = "Salin kode", tint = TelemetryCyan, modifier = Modifier.size(12.dp))
                                    Spacer(Modifier.width(10.dp))
                                    Text(
                                        text = "${members.size} rider",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    },
                    actions = {
                        IconButton(
                            onClick = onToggleTracking,
                            modifier = Modifier.testTag("toggle_tracking_button")
                        ) {
                            Icon(
                                imageVector = if (isTrackingActive) Icons.Filled.GpsFixed else Icons.Filled.GpsOff,
                                contentDescription = if (isTrackingActive) "Hentikan pelacakan GPS" else "Mulai pelacakan GPS",
                                tint = if (isTrackingActive) OnlineEmerald else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        IconButton(
                            onClick = { showLeaveDialog = true },
                            modifier = Modifier.testTag("leave_or_complete_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ExitToApp,
                                contentDescription = if (isLeader) "Selesaikan konvoi" else "Keluar grup",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                )
            },
            bottomBar = {
                if (!useRail) {
                    NavigationBar(containerColor = MaterialTheme.colorScheme.surface) {
                        RoomTab.entries.forEach { tab ->
                            NavigationBarItem(
                                selected = selectedTab == tab,
                                onClick = { selectedTab = tab },
                                icon = {
                                    if (tab == RoomTab.ALARM && activeAlarms.isNotEmpty()) {
                                        BadgedBox(badge = { Badge(containerColor = SirenRed) { Text("${activeAlarms.size}") } }) {
                                            Icon(tab.icon, contentDescription = tab.label)
                                        }
                                    } else {
                                        Icon(tab.icon, contentDescription = tab.label)
                                    }
                                },
                                label = { Text(tab.label) },
                                modifier = Modifier.testTag("tab_${tab.name.lowercase()}")
                            )
                        }
                    }
                }
            },
            floatingActionButton = { }
        ) { padding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
            ) {
                if (useRail) {
                    NavigationRail(
                        containerColor = MaterialTheme.colorScheme.surface,
                        modifier = Modifier.fillMaxHeight()
                    ) {
                        RoomTab.entries.forEach { tab ->
                            NavigationRailItem(
                                selected = selectedTab == tab,
                                onClick = { selectedTab = tab },
                                icon = {
                                    if (tab == RoomTab.ALARM && activeAlarms.isNotEmpty()) {
                                        BadgedBox(badge = { Badge(containerColor = SirenRed) { Text("${activeAlarms.size}") } }) {
                                            Icon(tab.icon, contentDescription = tab.label)
                                        }
                                    } else {
                                        Icon(tab.icon, contentDescription = tab.label)
                                    }
                                },
                                label = { Text(tab.label) }
                            )
                        }
                    }
                }

                Column(modifier = Modifier.fillMaxSize()) {
                    // Persistent Active Emergency Alarm Banner
                    AnimatedVisibility(visible = activeAlarms.isNotEmpty()) {
                        val urgent = activeAlarms.first()
                        Surface(
                            color = SirenRed,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "🚨 ${urgent.safeReason.titleId.uppercase()} — ${urgent.senderName}",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = Color.White,
                                        fontWeight = FontWeight.Bold
                                    )
                                    if (urgent.note.isNotBlank()) {
                                        Text(
                                            text = urgent.note,
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = Color.White.copy(alpha = 0.9f),
                                            maxLines = 1
                                        )
                                    }
                                }
                                Row {
                                    IconButton(onClick = onStopSiren, modifier = Modifier.testTag("banner_stop_siren")) {
                                        Icon(Icons.Filled.NotificationsOff, contentDescription = "Matikan sirine", tint = Color.White)
                                    }
                                    IconButton(
                                        onClick = { openGoogleMapsNav(context, urgent.latitude, urgent.longitude, urgent.senderName) },
                                        modifier = Modifier.testTag("banner_nav_alarm")
                                    ) {
                                        Icon(Icons.Filled.Directions, contentDescription = "Arahkan ke lokasi alarm", tint = Color.White)
                                    }
                                }
                            }
                        }
                    }

                    if (group == null) {
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            if (groupState is UiState.Error) {
                                Text(groupState.message, color = MaterialTheme.colorScheme.error)
                            } else {
                                CircularProgressIndicator(color = SignalAmber)
                            }
                        }
                    } else {
                        when (selectedTab) {
                            RoomTab.MAP -> {
                                MapTabContent(
                                    group = group,
                                    members = members,
                                    activeAlarms = activeAlarms,
                                    currentUserId = currentUserId,
                                    myLocation = myLocation,
                                    mySpeedKmh = mySpeedKmh,
                                    isTrackingActive = isTrackingActive,
                                    isLeader = isLeader,
                                    selectedMemberUid = selectedMemberUid,
                                    onSelectMember = { selectedMemberUid = it.uid },
                                    onClearSelection = { selectedMemberUid = null },
                                    onToggleTracking = onToggleTracking,
                                    onOpenSos = { showSosDialog = true },
                                    onEditDestination = { if (isLeader) showDestinationDialog = true else openGoogleMapsNav(context, group.destinationLat, group.destinationLng, group.destinationName) },
                                    onNavigateTo = { lat, lng, label -> openGoogleMapsNav(context, lat, lng, label) },
                                    onCallMember = { member -> openDialer(context, member.phone, onNotify) },
                                    onDmMember = { member ->
                                        dmRecipient = member
                                        selectedTab = RoomTab.CHAT
                                    }
                                )
                            }
                            RoomTab.MEMBERS -> {
                                MembersTabContent(
                                    groupCode = group.code,
                                    groupName = group.name,
                                    destinationName = group.destinationName,
                                    members = members,
                                    currentUserId = currentUserId,
                                    isLeader = isLeader,
                                    myLocation = myLocation,
                                    onNavigateMember = { openGoogleMapsNav(context, it.latitude, it.longitude, it.displayName) },
                                    onCallMember = { openDialer(context, it.phone, onNotify) },
                                    onMessageMember = {
                                        dmRecipient = it
                                        selectedTab = RoomTab.CHAT
                                    },
                                    onAssignRole = onAssignRole
                                )
                            }
                            RoomTab.CHAT -> {
                                ChatTabContent(
                                    groupMessagesState = groupMessagesState,
                                    directMessagesState = directMessagesState,
                                    members = members,
                                    currentUserId = currentUserId,
                                    myLocation = myLocation,
                                    activeDmRecipient = dmRecipient,
                                    onSelectDmRecipient = { dmRecipient = it },
                                    onSendGroupMessage = onSendGroupMessage,
                                    onSendDirectMessage = onSendDirectMessage
                                )
                            }
                            RoomTab.ALARM -> {
                                AlarmTabContent(
                                    alarmsState = alarmsState,
                                    hasLocationPermission = hasLocationPermission,
                                    hasNotificationPermission = hasNotificationPermission,
                                    isTrackingActive = isTrackingActive,
                                    onTriggerAlarm = onTriggerAlarm,
                                    onResolveAlarm = onResolveAlarm,
                                    onNavigateToAlarm = { openGoogleMapsNav(context, it.latitude, it.longitude, it.senderName) },
                                    onTestSiren = onTestSiren,
                                    onStopSiren = onStopSiren,
                                    onRequestPermissions = onRequestPermissions,
                                    onToggleTracking = onToggleTracking
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showSosDialog) {
        QuickSosDialog(
            onDismiss = { showSosDialog = false },
            onSend = { reason, note ->
                showSosDialog = false
                onTriggerAlarm(reason, note)
            }
        )
    }

    if (showDestinationDialog && group != null) {
        DestinationPickerDialog(
            onDismiss = { showDestinationDialog = false },
            onSelect = { name, lat, lng ->
                showDestinationDialog = false
                onUpdateDestination(name, lat, lng)
            }
        )
    }

    if (showLeaveDialog && group != null) {
        AlertDialog(
            onDismissRequest = { showLeaveDialog = false },
            title = { Text(if (isLeader) "Selesaikan Touring?" else "Keluar dari Grup?") },
            text = {
                Text(
                    if (isLeader) "Perjalanan \"${group.name}\" akan ditandai selesai dan dikunci."
                    else "Anda akan berhenti berbagi lokasi dengan grup \"${group.name}\"."
                )
            },
            confirmButton = {
                Button(
                    colors = ButtonDefaults.buttonColors(containerColor = SirenRed, contentColor = Color.White),
                    onClick = {
                        showLeaveDialog = false
                        onLeaveOrComplete(isLeader)
                    }
                ) {
                    Text(if (isLeader) "Selesaikan" else "Keluar")
                }
            },
            dismissButton = {
                TextButton(onClick = { showLeaveDialog = false }) { Text("Batal") }
            }
        )
    }
}

@Composable
private fun MapTabContent(
    group: ConvoyGroup,
    members: List<ConvoyMember>,
    activeAlarms: List<ConvoyAlarm>,
    currentUserId: String,
    myLocation: Pair<Double, Double>,
    mySpeedKmh: Double,
    isTrackingActive: Boolean,
    isLeader: Boolean,
    selectedMemberUid: String?,
    onSelectMember: (ConvoyMember) -> Unit,
    onClearSelection: () -> Unit,
    onToggleTracking: () -> Unit,
    onOpenSos: () -> Unit,
    onEditDestination: () -> Unit,
    onNavigateTo: (Double, Double, String) -> Unit,
    onCallMember: (ConvoyMember) -> Unit,
    onDmMember: (ConvoyMember) -> Unit
) {
    var focusRequest by remember { mutableStateOf<MapFocusRequest?>(null) }
    var focusCounter by remember { mutableIntStateOf(0) }

    val selectedMember = members.firstOrNull { it.uid == selectedMemberUid && it.uid != currentUserId }
    val destDistance = GeoMath.distanceMeters(
        myLocation.first, myLocation.second,
        group.destinationLat, group.destinationLng
    )
    val etaMinutes = ((destDistance / 1000.0) / 45.0 * 60.0).toInt().coerceAtLeast(1)
    val etaLabel = when {
        etaMinutes < 60 -> "$etaMinutes mnt"
        else -> "${etaMinutes / 60}j ${etaMinutes % 60}m"
    }
    val laggingMember = remember(members, currentUserId, myLocation) {
        members
            .filter { it.uid != currentUserId }
            .map { it to GeoMath.distanceMeters(myLocation.first, myLocation.second, it.latitude, it.longitude) }
            .filter { it.second > 1500.0 }
            .maxByOrNull { it.second }
    }
    val onlineCount = members.count { it.online }
    val alarmingUids = remember(activeAlarms) { activeAlarms.map { it.senderId }.toSet() }

    fun focusOn(lat: Double, lng: Double, zoom: Double = 16.5) {
        focusCounter += 1
        focusRequest = MapFocusRequest(lat, lng, zoom, focusCounter.toLong())
    }

    Column(modifier = Modifier.fillMaxSize()) {
        // Spacious full-bleed interactive OpenStreetMap (WhatsApp Live Location style)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
        ) {
            ConvoyLiveMapView(
                group = group,
                members = members,
                activeAlarms = activeAlarms,
                currentUserId = currentUserId,
                myLocation = myLocation,
                selectedMemberUid = selectedMemberUid,
                focusRequest = focusRequest,
                onSelectMember = { member ->
                    onSelectMember(member)
                },
                onClearSelection = onClearSelection,
                onSelectDestination = onEditDestination,
                modifier = Modifier.fillMaxSize()
            )

            // Floating Top Telemetry Ribbon + Warning Pills
            Column(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp)
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    TelemetryTile(
                        label = "KECEPATAN",
                        value = "${mySpeedKmh.toInt()} km/j",
                        accent = TelemetryCyan,
                        modifier = Modifier.weight(1f)
                    )
                    TelemetryTile(
                        label = "LIVE",
                        value = "$onlineCount/${members.size}",
                        accent = OnlineEmerald,
                        modifier = Modifier.weight(0.85f)
                    )
                    TelemetryTile(
                        label = "TUJUAN • $etaLabel",
                        value = GeoMath.formatDistance(destDistance),
                        accent = SignalAmber,
                        modifier = Modifier.weight(1.15f)
                    )
                }

                // GPS standby prompt pill so users immediately know how to share live location
                AnimatedVisibility(visible = !isTrackingActive) {
                    Surface(
                        color = ObsidianBg.copy(alpha = 0.90f),
                        shape = RoundedCornerShape(14.dp),
                        shadowElevation = 4.dp,
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, OnlineEmerald.copy(alpha = 0.75f), RoundedCornerShape(14.dp))
                            .clickable(onClick = onToggleTracking)
                            .testTag("start_live_location_pill")
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                Icon(
                                    imageVector = Icons.Filled.GpsOff,
                                    contentDescription = null,
                                    tint = SignalAmber,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = "Lokasi live Anda belum aktif",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = Color.White,
                                    maxLines = 1
                                )
                            }
                            Text(
                                text = "MULAI BAGIKAN",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = OnlineEmerald
                            )
                        }
                    }
                }

                // Anti-Tertinggal Warning Pill when a rider falls > 1.5 km away
                AnimatedVisibility(visible = laggingMember != null) {
                    val (rider, distMeters) = laggingMember ?: return@AnimatedVisibility
                    Surface(
                        color = ObsidianBg.copy(alpha = 0.92f),
                        shape = RoundedCornerShape(14.dp),
                        shadowElevation = 4.dp,
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, com.example.ui.theme.WarningOrange, RoundedCornerShape(14.dp))
                            .clickable {
                                onSelectMember(rider)
                                focusOn(rider.latitude, rider.longitude, 15.8)
                            }
                            .testTag("lagging_rider_banner")
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 4.dp)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                Icon(
                                    imageVector = Icons.Filled.Warning,
                                    contentDescription = null,
                                    tint = com.example.ui.theme.WarningOrange,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = "${rider.displayName} berjarak ${GeoMath.formatDistance(distMeters)}!",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = com.example.ui.theme.WarningOrange,
                                    maxLines = 1
                                )
                            }
                            Row {
                                IconButton(onClick = { onCallMember(rider) }) {
                                    Icon(Icons.Filled.Call, contentDescription = "Telepon rider tertinggal", tint = OnlineEmerald, modifier = Modifier.size(18.dp))
                                }
                                IconButton(onClick = { onNavigateTo(rider.latitude, rider.longitude, rider.displayName) }) {
                                    Icon(Icons.Filled.Directions, contentDescription = "Cek arah rider tertinggal", tint = SignalAmber, modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                    }
                }
            }

            // Compact SOS Button anchored cleanly above bottom sheet on bottom-end
            ExtendedFloatingActionButton(
                onClick = onOpenSos,
                containerColor = SirenRed,
                contentColor = Color.White,
                icon = { Icon(Icons.Filled.Warning, contentDescription = null, modifier = Modifier.size(18.dp)) },
                text = { Text("SOS", fontWeight = FontWeight.Bold) },
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = 12.dp, bottom = 12.dp)
                    .testTag("map_sos_fab")
            )
        }

        // WhatsApp Live Location-style Bottom Panel: Member Strip + Selected Card / Destination
        Surface(
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 6.dp,
            shadowElevation = 8.dp,
            shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 10.dp, bottom = 12.dp)
            ) {
                // Horizontal live member chips — tap any rider to pan map straight to them
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    contentPadding = PaddingValues(horizontal = 14.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    val ordered = members.sortedWith(
                        compareByDescending<ConvoyMember> { alarmingUids.contains(it.uid) }
                            .thenByDescending { it.uid == currentUserId }
                            .thenByDescending { it.safeRole == MemberRole.LEADER }
                            .thenByDescending { it.online }
                    )
                    items(ordered, key = { it.uid }) { member ->
                        val isMe = member.uid == currentUserId
                        val isAlarm = alarmingUids.contains(member.uid)
                        val isSelected = selectedMemberUid == member.uid
                        val lat = if (isMe) myLocation.first else member.latitude
                        val lng = if (isMe) myLocation.second else member.longitude
                        val dist = if (isMe) 0.0 else GeoMath.distanceMeters(
                            myLocation.first, myLocation.second, lat, lng
                        )
                        val chipAccent = when {
                            isAlarm -> SirenRed
                            member.safeRole == MemberRole.LEADER -> SignalAmber
                            member.safeRole == MemberRole.SWEEPER -> TelemetryCyan
                            member.online -> OnlineEmerald
                            else -> OfflineSlate
                        }
                        Surface(
                            color = if (isSelected) chipAccent.copy(alpha = 0.20f) else CockpitCard,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .border(
                                    width = if (isSelected || isAlarm) 1.5.dp else 1.dp,
                                    color = if (isSelected || isAlarm) chipAccent else CockpitBorder,
                                    shape = RoundedCornerShape(14.dp)
                                )
                                .clickable {
                                    if (!isMe) onSelectMember(member) else onClearSelection()
                                    focusOn(lat, lng, 16.5)
                                }
                                .testTag("live_chip_${member.uid}")
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)
                            ) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .size(30.dp)
                                        .background(chipAccent, CircleShape)
                                ) {
                                    Text(
                                        text = if (isAlarm) "!" else GeoMath.initialsOf(member.displayName),
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = if (chipAccent == SignalAmber || chipAccent == TelemetryCyan) ObsidianBg else Color.White
                                    )
                                }
                                Spacer(Modifier.width(8.dp))
                                Column {
                                    Text(
                                        text = if (isMe) "Anda" else member.displayName.substringBefore(" "),
                                        style = MaterialTheme.typography.labelLarge,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1
                                    )
                                    Text(
                                        text = when {
                                            isAlarm -> "DARURAT!"
                                            isMe -> "${mySpeedKmh.toInt()} km/j"
                                            else -> GeoMath.formatDistance(dist)
                                        },
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (isAlarm) SirenRed else MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                    }
                }

                // Selected Member Quick Action Card OR Destination Card
                Box(modifier = Modifier.padding(horizontal = 14.dp)) {
                    if (selectedMember != null) {
                        val dist = GeoMath.distanceMeters(
                            myLocation.first, myLocation.second,
                            selectedMember.latitude, selectedMember.longitude
                        )
                        Surface(
                            color = CockpitCard,
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .border(1.dp, CockpitBorder, RoundedCornerShape(16.dp))
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                                modifier = Modifier.padding(start = 12.dp, end = 4.dp, top = 8.dp, bottom = 8.dp)
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "${selectedMember.displayName} • ${selectedMember.safeRole.labelId}",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1
                                    )
                                    Text(
                                        text = "${GeoMath.formatDistance(dist)} • ${selectedMember.speedKmh.toInt()} km/j • Baterai ${selectedMember.safeBattery}%",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1
                                    )
                                }
                                Row {
                                    IconButton(onClick = { onCallMember(selectedMember) }) {
                                        Icon(Icons.Filled.Call, contentDescription = "Telepon", tint = OnlineEmerald, modifier = Modifier.size(20.dp))
                                    }
                                    IconButton(onClick = { onDmMember(selectedMember) }) {
                                        Icon(Icons.Filled.Forum, contentDescription = "DM", tint = TelemetryCyan, modifier = Modifier.size(20.dp))
                                    }
                                    IconButton(onClick = { onNavigateTo(selectedMember.latitude, selectedMember.longitude, selectedMember.displayName) }) {
                                        Icon(Icons.Filled.Directions, contentDescription = "Navigasi ke anggota", tint = SignalAmber, modifier = Modifier.size(20.dp))
                                    }
                                    IconButton(onClick = onClearSelection) {
                                        Icon(Icons.Filled.Close, contentDescription = "Tutup kartu anggota", tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
                                    }
                                }
                            }
                        }
                    } else {
                        Surface(
                            color = CockpitCard,
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .border(1.dp, CockpitBorder, RoundedCornerShape(16.dp))
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier
                                        .weight(1f)
                                        .clickable(onClick = {
                                            focusOn(group.destinationLat, group.destinationLng, 15.5)
                                        })
                                ) {
                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier
                                            .size(36.dp)
                                            .background(SignalAmber.copy(alpha = 0.16f), CircleShape)
                                    ) {
                                        Icon(Icons.Filled.Flag, contentDescription = null, tint = SignalAmber, modifier = Modifier.size(19.dp))
                                    }
                                    Spacer(Modifier.width(10.dp))
                                    Column {
                                        Text(
                                            text = group.destinationName.ifBlank { "Titik Kumpul" },
                                            style = MaterialTheme.typography.titleMedium,
                                            maxLines = 1
                                        )
                                        Text(
                                            text = if (isTrackingActive) "Berbagi lokasi aktif • ketuk untuk lihat tujuan" else "GPS standby • ketuk 'MULAI BAGIKAN' di peta",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (isTrackingActive) OnlineEmerald else MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1
                                        )
                                    }
                                }
                                if (isLeader) {
                                    IconButton(onClick = onEditDestination, modifier = Modifier.testTag("edit_destination_button")) {
                                        Icon(
                                            imageVector = Icons.Filled.EditLocationAlt,
                                            contentDescription = "Ubah titik kumpul",
                                            tint = TelemetryCyan,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                }
                                Button(
                                    onClick = { onNavigateTo(group.destinationLat, group.destinationLng, group.destinationName) },
                                    shape = RoundedCornerShape(12.dp),
                                    colors = ButtonDefaults.buttonColors(containerColor = SignalAmber, contentColor = ObsidianBg),
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                                    modifier = Modifier.testTag("nav_to_destination_button")
                                ) {
                                    Icon(Icons.Filled.Directions, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Rute", fontWeight = FontWeight.Bold)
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
private fun TelemetryTile(
    label: String,
    value: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        color = ObsidianBg.copy(alpha = 0.88f),
        shape = RoundedCornerShape(12.dp),
        shadowElevation = 4.dp,
        modifier = modifier.border(1.dp, CockpitBorder.copy(alpha = 0.85f), RoundedCornerShape(12.dp))
    ) {
        Column(modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp)) {
            Text(text = label, style = MaterialTheme.typography.labelSmall, color = Color(0xFFCBD5E1), maxLines = 1)
            Spacer(Modifier.height(1.dp))
            Text(text = value, style = MaterialTheme.typography.titleMedium, color = accent, fontWeight = FontWeight.Bold, maxLines = 1)
        }
    }
}

@Composable
private fun QuickSosDialog(
    onDismiss: () -> Unit,
    onSend: (AlarmReason, String) -> Unit
) {
    var selectedReason by remember { mutableStateOf(AlarmReason.TERTINGGAL) }
    var note by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.Warning, contentDescription = null, tint = SirenRed)
                Spacer(Modifier.width(8.dp))
                Text("Kirim Alarm Darurat")
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Mengirim peringatan suara keras & koordinat Anda ke semua anggota grup.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                AlarmReason.entries.take(4).forEach { reason ->
                    val selected = selectedReason == reason
                    Surface(
                        color = if (selected) SirenRed.copy(alpha = 0.22f) else CockpitCard,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, if (selected) SirenRed else CockpitBorder, RoundedCornerShape(12.dp))
                            .clickable { selectedReason = reason }
                    ) {
                        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
                            Text(reason.titleId, style = MaterialTheme.typography.titleMedium, color = if (selected) SirenRed else MaterialTheme.colorScheme.onSurface)
                            Text(reason.subtitleId, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
                androidx.compose.material3.OutlinedTextField(
                    value = note,
                    onValueChange = { note = it.take(200) },
                    label = { Text("Catatan singkat (opsional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                colors = ButtonDefaults.buttonColors(containerColor = SirenRed, contentColor = Color.White),
                onClick = { onSend(selectedReason, note) },
                modifier = Modifier.testTag("confirm_send_sos")
            ) {
                Text("KIRIM ALARM")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Batal") }
        }
    )
}

@Composable
private fun DestinationPickerDialog(
    onDismiss: () -> Unit,
    onSelect: (String, Double, Double) -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Ubah Titik Kumpul") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                POPULAR_TOURING_DESTINATIONS.forEach { preset ->
                    OutlinedButton(
                        onClick = { onSelect(preset.name, preset.lat, preset.lng) },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Filled.Flag, contentDescription = null, tint = SignalAmber, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(preset.name, maxLines = 1, modifier = Modifier.weight(1f))
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text("Tutup") } }
    )
}

private fun openGoogleMapsNav(context: Context, lat: Double, lng: Double, label: String) {
    val navUri = Uri.parse("google.navigation:q=$lat,$lng")
    val mapIntent = Intent(Intent.ACTION_VIEW, navUri).apply {
        setPackage("com.google.android.apps.maps")
    }
    try {
        context.startActivity(mapIntent)
    } catch (_: Exception) {
        val fallbackUri = Uri.parse("geo:$lat,$lng?q=$lat,$lng(${Uri.encode(label)})")
        try {
            context.startActivity(Intent(Intent.ACTION_VIEW, fallbackUri))
        } catch (_: Exception) { }
    }
}

private fun openDialer(context: Context, phone: String, onNotify: (String) -> Unit) {
    val clean = phone.trim()
    if (clean.isEmpty()) {
        onNotify("Nomor HP rider ini belum diisi di Profil.")
        return
    }
    val intent = Intent(Intent.ACTION_DIAL, Uri.parse("tel:${Uri.encode(clean)}"))
    try {
        context.startActivity(intent)
    } catch (_: Exception) {
        onNotify("Tidak dapat membuka aplikasi telepon.")
    }
}
