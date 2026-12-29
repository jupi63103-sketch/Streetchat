package com.example.viewmodel

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.AlarmReason
import com.example.data.AlarmStatus
import com.example.data.ConvoyAlarm
import com.example.data.ConvoyGroup
import com.example.data.ConvoyMember
import com.example.data.DirectMessage
import com.example.data.GroupMessage
import com.example.data.KonvoiRepository
import com.example.data.MemberRole
import com.example.data.MessageKind
import com.example.data.UiState
import com.example.data.UserProfile
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@OptIn(ExperimentalCoroutinesApi::class)
class KonvoiViewModel(
    private val repository: KonvoiRepository,
    val currentUserId: String,
    private val defaultDisplayName: String
) : ViewModel() {

    private val _selectedGroupId = MutableStateFlow<String?>(null)
    val selectedGroupId: StateFlow<String?> = _selectedGroupId.asStateFlow()

    private val _myLocation = MutableStateFlow(Pair(-6.2088, 106.8456))
    val myLocation: StateFlow<Pair<Double, Double>> = _myLocation.asStateFlow()

    private val _mySpeedKmh = MutableStateFlow(0.0)
    val mySpeedKmh: StateFlow<Double> = _mySpeedKmh.asStateFlow()

    private val _isTrackingActive = MutableStateFlow(false)
    val isTrackingActive: StateFlow<Boolean> = _isTrackingActive.asStateFlow()

    private val _snackbarMessage = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val snackbarMessage: SharedFlow<String> = _snackbarMessage.asSharedFlow()

    private val _incomingAlarmEvent = MutableSharedFlow<ConvoyAlarm>(extraBufferCapacity = 4)
    val incomingAlarmEvent: SharedFlow<ConvoyAlarm> = _incomingAlarmEvent.asSharedFlow()

    private val seenAlarmIds = mutableSetOf<String>()
    private var alarmBaselineCaptured = false

    val profileState: StateFlow<UserProfile?> = repository.observeUserProfile(currentUserId)
        .catch { error ->
            unwrapOrRethrow(error, "observeUserProfile")
            emit(null)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), null)

    val groupsState: StateFlow<UiState<List<ConvoyGroup>>> = repository.observeMyGroups(currentUserId)
        .toUiState("groups")

    val activeGroupState: StateFlow<UiState<ConvoyGroup?>> = _selectedGroupId
        .flatMapLatest { gid ->
            if (gid.isNullOrBlank()) flowOf(null)
            else repository.observeGroup(gid, currentUserId)
        }
        .toUiState("activeGroup")

    val membersState: StateFlow<UiState<List<ConvoyMember>>> = _selectedGroupId
        .flatMapLatest { gid ->
            if (gid.isNullOrBlank()) flowOf(emptyList())
            else repository.observeMembers(gid, currentUserId)
        }
        .toUiState("members")

    val groupMessagesState: StateFlow<UiState<List<GroupMessage>>> = _selectedGroupId
        .flatMapLatest { gid ->
            if (gid.isNullOrBlank()) flowOf(emptyList())
            else repository.observeGroupMessages(gid, currentUserId)
        }
        .toUiState("groupMessages")

    val directMessagesState: StateFlow<UiState<List<DirectMessage>>> = _selectedGroupId
        .flatMapLatest { gid ->
            if (gid.isNullOrBlank()) flowOf(emptyList())
            else repository.observeDirectMessages(gid, currentUserId)
        }
        .toUiState("directMessages")

    val alarmsState: StateFlow<UiState<List<ConvoyAlarm>>> = _selectedGroupId
        .flatMapLatest { gid ->
            if (gid.isNullOrBlank()) flowOf(emptyList())
            else repository.observeAlarms(gid, currentUserId).map { list ->
                handleAlarmNotifications(list)
                list
            }
        }
        .toUiState("alarms")

    val currentRiderName: String
        get() = profileState.value?.displayName?.takeIf { it.isNotBlank() }
            ?: defaultDisplayName.takeIf { it.isNotBlank() }
            ?: "Rider"

    val currentPhone: String
        get() = profileState.value?.phone.orEmpty()

    val currentVehicle: String
        get() = profileState.value?.vehicleLabel.orEmpty()

    private fun handleAlarmNotifications(alarms: List<ConvoyAlarm>) {
        if (!alarmBaselineCaptured) {
            alarmBaselineCaptured = true
            seenAlarmIds.addAll(alarms.map { it.id })
            return
        }
        val freshActive = alarms.firstOrNull {
            it.id.isNotBlank() &&
                !seenAlarmIds.contains(it.id) &&
                it.safeStatus == AlarmStatus.ACTIVE &&
                it.senderId != currentUserId
        }
        seenAlarmIds.addAll(alarms.map { it.id })
        if (freshActive != null) {
            _incomingAlarmEvent.tryEmit(freshActive)
        }
    }

    fun selectGroup(groupId: String?) {
        if (_selectedGroupId.value != groupId) {
            seenAlarmIds.clear()
            alarmBaselineCaptured = false
            _selectedGroupId.value = groupId
        }
    }

    fun setTrackingActive(active: Boolean) {
        _isTrackingActive.value = active
    }

    fun updateLocalCoordinates(lat: Double, lng: Double, speedKmh: Double, heading: Double, batteryPercent: Int) {
        _myLocation.value = lat to lng
        _mySpeedKmh.value = speedKmh
        val gid = _selectedGroupId.value ?: return
        viewModelScope.launch {
            repository.updateMyLocation(
                groupId = gid,
                displayName = currentRiderName,
                phone = currentPhone,
                vehicleLabel = currentVehicle,
                lat = lat,
                lng = lng,
                speedKmh = speedKmh,
                heading = heading,
                batteryPercent = batteryPercent,
                online = true
            )
        }
    }

    fun saveProfile(displayName: String, phone: String, vehicleLabel: String) {
        val groupIds = (groupsState.value as? UiState.Success)?.data
            ?.filter { it.status == "ACTIVE" }
            ?.map { it.code }
            .orEmpty()
        viewModelScope.launch {
            val result = repository.saveUserProfile(displayName, phone, vehicleLabel, groupIds)
            result.onSuccess {
                _snackbarMessage.tryEmit("Profil rider & nomor kontak tersimpan ke semua grup aktif.")
            }.onFailure {
                _snackbarMessage.tryEmit(it.message ?: "Gagal menyimpan profil.")
            }
        }
    }

    fun createGroup(
        name: String,
        destinationName: String,
        destLat: Double,
        destLng: Double,
        batteryPercent: Int,
        onCreated: (String) -> Unit
    ) {
        val (lat, lng) = _myLocation.value
        viewModelScope.launch {
            val result = repository.createGroup(
                name = name,
                leaderName = currentRiderName,
                destinationName = destinationName,
                destinationLat = destLat,
                destinationLng = destLng,
                phone = currentPhone,
                vehicleLabel = currentVehicle,
                myLat = lat,
                myLng = lng,
                batteryPercent = batteryPercent
            )
            result.onSuccess { code ->
                selectGroup(code)
                _snackbarMessage.tryEmit("Grup $code berhasil dibuat.")
                onCreated(code)
            }.onFailure {
                _snackbarMessage.tryEmit(it.message ?: "Gagal membuat grup.")
            }
        }
    }

    fun joinGroup(rawCode: String, batteryPercent: Int, onJoined: (String) -> Unit) {
        val (lat, lng) = _myLocation.value
        viewModelScope.launch {
            val result = repository.joinGroupByCode(
                rawCode = rawCode,
                displayName = currentRiderName,
                phone = currentPhone,
                vehicleLabel = currentVehicle,
                myLat = lat,
                myLng = lng,
                batteryPercent = batteryPercent
            )
            result.onSuccess { code ->
                selectGroup(code)
                _snackbarMessage.tryEmit("Berhasil bergabung ke grup $code.")
                onJoined(code)
            }.onFailure {
                _snackbarMessage.tryEmit(it.message ?: "Gagal bergabung ke grup.")
            }
        }
    }

    fun updateDestination(name: String, lat: Double, lng: Double) {
        val gid = _selectedGroupId.value ?: return
        viewModelScope.launch {
            repository.updateDestination(gid, name, lat, lng)
                .onSuccess { _snackbarMessage.tryEmit("Titik kumpul diperbarui.") }
                .onFailure { _snackbarMessage.tryEmit(it.message ?: "Gagal memperbarui tujuan.") }
        }
    }

    fun assignRole(targetUid: String, role: MemberRole) {
        val gid = _selectedGroupId.value ?: return
        viewModelScope.launch {
            repository.assignMemberRole(gid, targetUid, role)
                .onSuccess { _snackbarMessage.tryEmit("Peran anggota diperbarui ke ${role.labelId}.") }
                .onFailure { _snackbarMessage.tryEmit(it.message ?: "Gagal mengubah peran.") }
        }
    }

    fun completeGroup() {
        val gid = _selectedGroupId.value ?: return
        viewModelScope.launch {
            repository.completeGroup(gid)
                .onSuccess {
                    _snackbarMessage.tryEmit("Touring selesai dan grup dikunci.")
                    selectGroup(null)
                }
                .onFailure { _snackbarMessage.tryEmit(it.message ?: "Gagal menyelesaikan grup.") }
        }
    }

    fun leaveGroup() {
        val gid = _selectedGroupId.value ?: return
        viewModelScope.launch {
            repository.leaveGroup(gid)
                .onSuccess {
                    _snackbarMessage.tryEmit("Anda telah keluar dari grup.")
                    selectGroup(null)
                }
                .onFailure { _snackbarMessage.tryEmit(it.message ?: "Gagal keluar dari grup.") }
        }
    }

    fun sendGroupMessage(text: String, kind: MessageKind = MessageKind.TEXT) {
        val gid = _selectedGroupId.value ?: return
        viewModelScope.launch {
            repository.sendGroupMessage(gid, currentRiderName, text, kind)
                .onFailure { _snackbarMessage.tryEmit(it.message ?: "Gagal mengirim pesan.") }
        }
    }

    fun sendDirectMessage(recipient: ConvoyMember, text: String) {
        val gid = _selectedGroupId.value ?: return
        viewModelScope.launch {
            repository.sendDirectMessage(
                groupId = gid,
                senderName = currentRiderName,
                recipientId = recipient.uid,
                recipientName = recipient.displayName,
                text = text
            ).onFailure { _snackbarMessage.tryEmit(it.message ?: "Gagal mengirim pesan pribadi.") }
        }
    }

    fun triggerAlarm(reason: AlarmReason, note: String) {
        val gid = _selectedGroupId.value ?: return
        val (lat, lng) = _myLocation.value
        viewModelScope.launch {
            repository.triggerAlarm(gid, currentRiderName, reason, note, lat, lng)
                .onSuccess { _snackbarMessage.tryEmit("Alarm darurat dikirim ke seluruh anggota!") }
                .onFailure { _snackbarMessage.tryEmit(it.message ?: "Gagal mengirim alarm.") }
        }
    }

    fun resolveAlarm(alarmId: String) {
        val gid = _selectedGroupId.value ?: return
        viewModelScope.launch {
            repository.resolveAlarm(gid, alarmId, currentRiderName)
                .onSuccess { _snackbarMessage.tryEmit("Alarm ditandai selesai.") }
                .onFailure { _snackbarMessage.tryEmit(it.message ?: "Gagal menyelesaikan alarm.") }
        }
    }

    private fun <T> Flow<T>.toUiState(tag: String): StateFlow<UiState<T>> =
        map<T, UiState<T>> { UiState.Success(it) }
            .catch { error ->
                val root = unwrapOrRethrow(error, tag)
                emit(UiState.Error(root.message ?: "Gagal memuat data $tag"))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
                initialValue = UiState.Loading
            )

    private fun unwrapOrRethrow(error: Throwable, tag: String): Throwable {
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) throw error
        val root = firestoreError ?: error
        Log.w(TAG, "Stream error in $tag", root)
        return root
    }

    private companion object {
        const val TAG = "KonvoiVM"
        const val STOP_TIMEOUT_MS = 5000L
    }
}
