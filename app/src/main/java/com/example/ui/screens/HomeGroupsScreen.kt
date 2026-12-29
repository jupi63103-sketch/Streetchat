package com.example.ui.screens

import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.GroupAdd
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.ConvoyGroup
import com.example.data.GeoMath
import com.example.data.GroupStatus
import com.example.data.POPULAR_TOURING_DESTINATIONS
import com.example.data.UiState
import com.example.data.UserProfile
import com.example.ui.theme.CockpitBorder
import com.example.ui.theme.CockpitCard
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.OnlineEmerald
import com.example.ui.theme.SignalAmber
import com.example.ui.theme.TelemetryCyan

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeGroupsScreen(
    groupsState: UiState<List<ConvoyGroup>>,
    profile: UserProfile?,
    defaultDisplayName: String,
    currentUserId: String,
    batteryPercent: Int,
    onOpenGroup: (String) -> Unit,
    onCreateGroup: (name: String, destName: String, destLat: Double, destLng: Double, battery: Int) -> Unit,
    onJoinGroup: (code: String, battery: Int) -> Unit,
    onSaveProfile: (displayName: String, phone: String, vehicle: String) -> Unit,
    onSignOut: () -> Unit,
    onNotify: (String) -> Unit
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current

    var showCreateDialog by remember { mutableStateOf(false) }
    var showJoinDialog by remember { mutableStateOf(false) }
    var showProfileDialog by remember { mutableStateOf(false) }

    val riderName = profile?.displayName?.takeIf { it.isNotBlank() } ?: defaultDisplayName.ifBlank { "Rider" }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
                title = {
                    Column {
                        Text(
                            text = "KONVOI",
                            style = MaterialTheme.typography.headlineSmall,
                            color = SignalAmber,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Halo, $riderName",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                actions = {
                    IconButton(
                        onClick = { showProfileDialog = true },
                        modifier = Modifier.testTag("open_profile_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Person,
                            contentDescription = "Profil rider",
                            tint = TelemetryCyan
                        )
                    }
                    IconButton(
                        onClick = onSignOut,
                        modifier = Modifier.testTag("sign_out_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.Logout,
                            contentDescription = "Keluar akun",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .widthIn(max = 680.dp)
                .padding(horizontal = 20.dp)
        ) {
            // Action hero strip
            Row(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 10.dp)
            ) {
                Button(
                    onClick = { showCreateDialog = true },
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = SignalAmber,
                        contentColor = ObsidianBg
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .height(54.dp)
                        .testTag("create_group_button")
                ) {
                    Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Buat Grup", fontWeight = FontWeight.Bold)
                }

                OutlinedButton(
                    onClick = { showJoinDialog = true },
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(54.dp)
                        .testTag("join_group_button")
                ) {
                    Icon(Icons.Filled.GroupAdd, contentDescription = null, tint = TelemetryCyan, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Gabung Kode", color = TelemetryCyan, fontWeight = FontWeight.Bold)
                }
            }

            Spacer(Modifier.height(10.dp))

            Text(
                text = "RUANG KONVOI ANDA",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(bottom = 10.dp)
            )

            when (groupsState) {
                UiState.Loading -> {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = SignalAmber)
                    }
                }
                is UiState.Error -> {
                    Surface(
                        color = MaterialTheme.colorScheme.errorContainer,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = groupsState.message,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.padding(16.dp)
                        )
                    }
                }
                is UiState.Success -> {
                    val groups = groupsState.data
                    if (groups.isEmpty()) {
                        Surface(
                            color = CockpitCard,
                            shape = RoundedCornerShape(22.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .border(1.dp, CockpitBorder, RoundedCornerShape(22.dp))
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier.padding(28.dp)
                            ) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .size(64.dp)
                                        .background(SignalAmber.copy(alpha = 0.14f), CircleShape)
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.DirectionsCar,
                                        contentDescription = null,
                                        tint = SignalAmber,
                                        modifier = Modifier.size(32.dp)
                                    )
                                }
                                Spacer(Modifier.height(16.dp))
                                Text(
                                    text = "Belum ada grup konvoi",
                                    style = MaterialTheme.typography.titleLarge,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    text = "Buat ruang touring baru untuk mendapatkan kode undangan unik, atau gabung dengan kode dari leader Anda.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    } else {
                        LazyColumn(
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                            contentPadding = PaddingValues(bottom = 28.dp),
                            modifier = Modifier.fillMaxSize()
                        ) {
                            items(groups, key = { it.id }) { group ->
                                ConvoyGroupCard(
                                    group = group,
                                    isLeader = group.leaderId == currentUserId,
                                    onClick = { onOpenGroup(group.code) },
                                    onCopyCode = {
                                        clipboard.setText(AnnotatedString(group.code))
                                        onNotify("Kode ${group.code} disalin.")
                                    },
                                    onShare = {
                                        val shareText = "Gabung konvoi \"${group.name}\" di aplikasi Konvoi!\n" +
                                            "Kode undangan: ${group.code}\n" +
                                            "Titik kumpul: ${group.destinationName}"
                                        val intent = Intent(Intent.ACTION_SEND).apply {
                                            type = "text/plain"
                                            putExtra(Intent.EXTRA_TEXT, shareText)
                                        }
                                        context.startActivity(Intent.createChooser(intent, "Bagikan Undangan Konvoi"))
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showCreateDialog) {
        CreateGroupDialog(
            onDismiss = { showCreateDialog = false },
            onCreate = { name, destName, lat, lng ->
                showCreateDialog = false
                onCreateGroup(name, destName, lat, lng, batteryPercent)
            }
        )
    }

    if (showJoinDialog) {
        JoinGroupDialog(
            onDismiss = { showJoinDialog = false },
            onJoin = { code ->
                showJoinDialog = false
                onJoinGroup(code, batteryPercent)
            }
        )
    }

    if (showProfileDialog) {
        ProfileEditorDialog(
            initialName = riderName,
            initialPhone = profile?.phone.orEmpty(),
            initialVehicle = profile?.vehicleLabel.orEmpty(),
            onDismiss = { showProfileDialog = false },
            onSave = { name, phone, vehicle ->
                showProfileDialog = false
                onSaveProfile(name, phone, vehicle)
            }
        )
    }
}

@Composable
private fun ConvoyGroupCard(
    group: ConvoyGroup,
    isLeader: Boolean,
    onClick: () -> Unit,
    onCopyCode: () -> Unit,
    onShare: () -> Unit
) {
    val active = group.status == GroupStatus.ACTIVE.name
    Surface(
        color = CockpitCard,
        shape = RoundedCornerShape(20.dp),
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, if (active) CockpitBorder else MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(20.dp))
            .clickable(onClick = onClick)
            .testTag("group_card_${group.code}")
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(10.dp)
                            .background(if (active) OnlineEmerald else MaterialTheme.colorScheme.onSurfaceVariant, CircleShape)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = if (active) "AKTIF" else "SELESAI",
                        style = MaterialTheme.typography.labelMedium,
                        color = if (active) OnlineEmerald else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (isLeader) {
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "LEADER",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = ObsidianBg,
                            modifier = Modifier
                                .background(SignalAmber, RoundedCornerShape(6.dp))
                                .padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.Group, contentDescription = null, tint = TelemetryCyan, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(
                        text = "${group.memberCount}",
                        style = MaterialTheme.typography.labelMedium,
                        color = TelemetryCyan
                    )
                }
            }

            Spacer(Modifier.height(10.dp))

            Text(
                text = group.name,
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface
            )

            Spacer(Modifier.height(6.dp))

            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.Flag, contentDescription = null, tint = SignalAmber, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text(
                    text = group.destinationName.ifBlank { "Titik kumpul belum ditentukan" },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Spacer(Modifier.height(14.dp))

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Surface(
                    color = ObsidianBg,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.border(1.dp, TelemetryCyan.copy(alpha = 0.4f), RoundedCornerShape(10.dp))
                ) {
                    Text(
                        text = group.code,
                        style = MaterialTheme.typography.labelMedium,
                        color = TelemetryCyan,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                    )
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onCopyCode, modifier = Modifier.testTag("copy_code_${group.code}")) {
                        Icon(Icons.Filled.ContentCopy, contentDescription = "Salin kode", tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(20.dp))
                    }
                    IconButton(onClick = onShare, modifier = Modifier.testTag("share_code_${group.code}")) {
                        Icon(Icons.Filled.Share, contentDescription = "Bagikan undangan", tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(20.dp))
                    }
                    IconButton(onClick = onClick) {
                        Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = "Buka grup", tint = SignalAmber)
                    }
                }
            }
        }
    }
}

@Composable
private fun CreateGroupDialog(
    onDismiss: () -> Unit,
    onCreate: (name: String, destName: String, lat: Double, lng: Double) -> Unit
) {
    var groupName by remember { mutableStateOf("") }
    var selectedPresetIdx by remember { mutableIntStateOf(0) }
    val preset = POPULAR_TOURING_DESTINATIONS[selectedPresetIdx]
    var customDest by remember { mutableStateOf(preset.name) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Buat Grup Konvoi") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = groupName,
                    onValueChange = { groupName = it.take(60) },
                    label = { Text("Nama Grup Touring") },
                    placeholder = { Text("Contoh: Sunmori Puncak") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("create_group_name_input")
                )
                Text(
                    text = "Pilih titik kumpul populer:",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                POPULAR_TOURING_DESTINATIONS.take(3).forEachIndexed { index, item ->
                    FilterChip(
                        selected = selectedPresetIdx == index,
                        onClick = {
                            selectedPresetIdx = index
                            customDest = item.name
                        },
                        label = { Text(item.name, maxLines = 1) },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                OutlinedTextField(
                    value = customDest,
                    onValueChange = { customDest = it.take(100) },
                    label = { Text("Nama Titik Kumpul") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onCreate(groupName, customDest, preset.lat, preset.lng) },
                enabled = groupName.trim().length >= 2,
                modifier = Modifier.testTag("confirm_create_group_button")
            ) {
                Text("Buat")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Batal") }
        }
    )
}

@Composable
private fun JoinGroupDialog(
    onDismiss: () -> Unit,
    onJoin: (code: String) -> Unit
) {
    var code by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Gabung Grup Konvoi") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Masukkan kode unik 6 karakter yang dibagikan oleh Leader rombongan.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = code,
                    onValueChange = { code = it.uppercase().filter { ch -> ch.isLetterOrDigit() }.take(12) },
                    label = { Text("Kode Undangan") },
                    placeholder = { Text("Contoh: KVN99X") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("join_group_code_input")
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onJoin(code) },
                enabled = code.length >= 4,
                modifier = Modifier.testTag("confirm_join_group_button")
            ) {
                Text("Gabung")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Batal") }
        }
    )
}

@Composable
private fun ProfileEditorDialog(
    initialName: String,
    initialPhone: String,
    initialVehicle: String,
    onDismiss: () -> Unit,
    onSave: (name: String, phone: String, vehicle: String) -> Unit
) {
    var name by remember { mutableStateOf(initialName) }
    var phone by remember { mutableStateOf(initialPhone) }
    var vehicle by remember { mutableStateOf(initialVehicle) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Profil Rider") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it.take(60) },
                    label = { Text("Nama Panggilan") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = phone,
                    onValueChange = { phone = it.take(24) },
                    label = { Text("No. HP (untuk panggilan darurat)") },
                    placeholder = { Text("+62812...") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = vehicle,
                    onValueChange = { vehicle = it.take(60) },
                    label = { Text("Kendaraan / Plat") },
                    placeholder = { Text("CB500X • B 1234 XY") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Text(
                    text = "Inisial peta: ${GeoMath.initialsOf(name)}",
                    style = MaterialTheme.typography.labelMedium,
                    color = TelemetryCyan
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(name, phone, vehicle) },
                enabled = name.trim().isNotEmpty()
            ) {
                Text("Simpan")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Batal") }
        }
    )
}
