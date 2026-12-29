package com.example

import android.Manifest
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.os.BatteryManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.auth.signOut
import com.example.data.KonvoiRepository
import com.example.service.AlarmAlertManager
import com.example.service.ConvoyLocationService
import com.example.service.LocationHelper
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.ConvoyRoomScreen
import com.example.ui.screens.HomeGroupsScreen
import com.example.ui.theme.KonvoiTheme
import com.example.viewmodel.KonvoiViewModel
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        AlarmAlertManager.ensureNotificationChannel(this)
        setContent {
            KonvoiTheme(darkTheme = true) {
                KonvoiAppRoot()
            }
        }
    }
}

@Composable
private fun KonvoiAppRoot() {
    var currentUser by remember { mutableStateOf(Firebase.auth.currentUser) }

    DisposableEffect(Unit) {
        val listener = FirebaseAuth.AuthStateListener { auth ->
            currentUser = auth.currentUser
        }
        Firebase.auth.addAuthStateListener(listener)
        onDispose { Firebase.auth.removeAuthStateListener(listener) }
    }

    val user = currentUser
    if (user == null) {
        AuthScreen(onAuthSuccess = { currentUser = Firebase.auth.currentUser })
    } else {
        key(user.uid) {
            AuthenticatedKonvoiApp(
                currentUserId = user.uid,
                defaultDisplayName = user.displayName ?: user.email?.substringBefore("@") ?: "Rider"
            )
        }
    }
}

@Composable
private fun AuthenticatedKonvoiApp(
    currentUserId: String,
    defaultDisplayName: String
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }
    val snackbarHostState = remember { SnackbarHostState() }

    val viewModel: KonvoiViewModel = viewModel(
        key = currentUserId,
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY]) {
                    "APPLICATION_KEY missing from CreationExtras"
                }
                val db = FirebaseFirestore.getInstance(app.getString(R.string.firestore_database_id))
                KonvoiViewModel(
                    repository = KonvoiRepository(db),
                    currentUserId = currentUserId,
                    defaultDisplayName = defaultDisplayName
                )
            }
        }
    )

    val selectedGroupId by viewModel.selectedGroupId.collectAsStateWithLifecycle()
    val profile by viewModel.profileState.collectAsStateWithLifecycle()
    val groupsState by viewModel.groupsState.collectAsStateWithLifecycle()
    val activeGroupState by viewModel.activeGroupState.collectAsStateWithLifecycle()
    val membersState by viewModel.membersState.collectAsStateWithLifecycle()
    val groupMessagesState by viewModel.groupMessagesState.collectAsStateWithLifecycle()
    val directMessagesState by viewModel.directMessagesState.collectAsStateWithLifecycle()
    val alarmsState by viewModel.alarmsState.collectAsStateWithLifecycle()
    val myLocation by viewModel.myLocation.collectAsStateWithLifecycle()
    val mySpeedKmh by viewModel.mySpeedKmh.collectAsStateWithLifecycle()
    val isTrackingActive by viewModel.isTrackingActive.collectAsStateWithLifecycle()

    var hasLocationPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
        )
    }
    var hasNotificationPermission by remember {
        mutableStateOf(
            Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
                ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
        )
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        hasLocationPermission = results[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            results[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        hasNotificationPermission = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            results[Manifest.permission.POST_NOTIFICATIONS] == true
    }

    fun requestRequiredPermissions() {
        val perms = buildList {
            add(Manifest.permission.ACCESS_FINE_LOCATION)
            add(Manifest.permission.ACCESS_COARSE_LOCATION)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                add(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
        permissionLauncher.launch(perms.toTypedArray())
    }

    fun readBatteryPercent(): Int = try {
        val intent = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val level = intent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = intent?.getIntExtra(BatteryManager.EXTRA_SCALE, -1) ?: -1
        if (level >= 0 && scale > 0) ((level * 100f) / scale).toInt().coerceIn(0, 100) else 100
    } catch (_: Exception) {
        100
    }

    LaunchedEffect(selectedGroupId, hasLocationPermission) {
        if (selectedGroupId != null && hasLocationPermission) {
            val loc = LocationHelper.fetchBestLocation(context)
            if (loc != null) {
                viewModel.updateLocalCoordinates(
                    lat = loc.latitude,
                    lng = loc.longitude,
                    speedKmh = (loc.speed * 3.6).coerceIn(0.0, 350.0),
                    heading = if (loc.hasBearing()) loc.bearing.toDouble() else 0.0,
                    batteryPercent = readBatteryPercent()
                )
            }
        }
    }

    LaunchedEffect(viewModel) {
        viewModel.snackbarMessage.collectLatest { message ->
            snackbarHostState.showSnackbar(message)
        }
    }

    LaunchedEffect(viewModel) {
        viewModel.incomingAlarmEvent.collectLatest { alarm ->
            AlarmAlertManager.triggerEmergencyAlert(
                context = context,
                senderName = alarm.senderName,
                reasonTitle = alarm.safeReason.titleId,
                note = alarm.note
            )
            snackbarHostState.showSnackbar("🚨 ALARM dari ${alarm.senderName}: ${alarm.safeReason.titleId}")
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        if (selectedGroupId == null) {
            HomeGroupsScreen(
                groupsState = groupsState,
                profile = profile,
                defaultDisplayName = defaultDisplayName,
                currentUserId = currentUserId,
                batteryPercent = readBatteryPercent(),
                onOpenGroup = { code -> viewModel.selectGroup(code) },
                onCreateGroup = { name, destName, lat, lng, battery ->
                    viewModel.createGroup(name, destName, lat, lng, battery) { }
                },
                onJoinGroup = { code, battery ->
                    viewModel.joinGroup(code, battery) { }
                },
                onSaveProfile = { name, phone, vehicle ->
                    viewModel.saveProfile(name, phone, vehicle)
                },
                onSignOut = {
                    if (isTrackingActive) {
                        ConvoyLocationService.stop(context)
                        viewModel.setTrackingActive(false)
                    }
                    AlarmAlertManager.stopSiren(context)
                    signOut(credentialManager, scope)
                },
                onNotify = { msg ->
                    scope.launch { snackbarHostState.showSnackbar(msg) }
                }
            )
        } else {
            val activeGroupId = selectedGroupId!!
            ConvoyRoomScreen(
                groupState = activeGroupState,
                membersState = membersState,
                groupMessagesState = groupMessagesState,
                directMessagesState = directMessagesState,
                alarmsState = alarmsState,
                currentUserId = currentUserId,
                myLocation = myLocation,
                mySpeedKmh = mySpeedKmh,
                isTrackingActive = isTrackingActive,
                hasLocationPermission = hasLocationPermission,
                hasNotificationPermission = hasNotificationPermission,
                onBack = {
                    if (isTrackingActive) {
                        ConvoyLocationService.stop(context)
                        viewModel.setTrackingActive(false)
                    }
                    viewModel.selectGroup(null)
                },
                onToggleTracking = {
                    if (isTrackingActive) {
                        ConvoyLocationService.stop(context)
                        viewModel.setTrackingActive(false)
                    } else if (!hasLocationPermission) {
                        requestRequiredPermissions()
                    } else {
                        ConvoyLocationService.start(
                            context = context,
                            groupId = activeGroupId,
                            displayName = viewModel.currentRiderName,
                            phone = viewModel.currentPhone,
                            vehicleLabel = viewModel.currentVehicle
                        )
                        viewModel.setTrackingActive(true)
                    }
                },
                onRequestPermissions = { requestRequiredPermissions() },
                onStopSiren = { AlarmAlertManager.stopSiren(context) },
                onTestSiren = {
                    AlarmAlertManager.triggerEmergencyAlert(
                        context = context,
                        senderName = viewModel.currentRiderName,
                        reasonTitle = "Uji Coba Sirine",
                        note = "Volume alarm & getaran berfungsi normal.",
                        isTest = true
                    )
                },
                onTriggerAlarm = { reason, note -> viewModel.triggerAlarm(reason, note) },
                onResolveAlarm = { alarmId ->
                    AlarmAlertManager.stopSiren(context)
                    viewModel.resolveAlarm(alarmId)
                },
                onSendGroupMessage = { text, kind -> viewModel.sendGroupMessage(text, kind) },
                onSendDirectMessage = { recipient, text -> viewModel.sendDirectMessage(recipient, text) },
                onAssignRole = { uid, role -> viewModel.assignRole(uid, role) },
                onUpdateDestination = { name, lat, lng -> viewModel.updateDestination(name, lat, lng) },
                onLeaveOrComplete = { isLeader ->
                    if (isTrackingActive) {
                        ConvoyLocationService.stop(context)
                        viewModel.setTrackingActive(false)
                    }
                    if (isLeader) viewModel.completeGroup() else viewModel.leaveGroup()
                },
                onNotify = { msg ->
                    scope.launch { snackbarHostState.showSnackbar(msg) }
                }
            )
        }

        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 84.dp)
        )
    }
}
