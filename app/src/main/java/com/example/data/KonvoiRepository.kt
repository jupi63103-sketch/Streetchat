package com.example.data

import android.content.Context
import com.example.R
import com.google.firebase.Firebase
import com.google.firebase.Timestamp
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import kotlin.random.Random

class KonvoiRepository(private val db: FirebaseFirestore) {

    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private val auth get() = Firebase.auth

    private fun requireUserId(): String =
        auth.currentUser?.uid
            ?: throw IllegalStateException("Pengguna wajib masuk dengan Google terlebih dahulu.")

    private fun <T> Flow<T>.logFirestoreErrors(op: OperationType, path: String, expectedUid: String): Flow<T> =
        catch { error ->
            val fsError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (fsError == null && error is CancellationException) throw error
            val exc = fsError ?: (error as? Exception)
            if (exc != null && auth.currentUser?.uid == expectedUid) {
                handleFirestoreError(exc, op, path)
            }
            throw error
        }

    // --- USER PROFILE ---
    fun observeUserProfile(userId: String): Flow<UserProfile?> = flow {
        val path = "users/$userId"
        emitAll(
            db.collection("users").document(userId)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObject(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .logFirestoreErrors(OperationType.GET, path, userId)
        )
    }

    suspend fun saveUserProfile(
        displayName: String,
        phone: String,
        vehicleLabel: String,
        activeGroupIds: List<String> = emptyList()
    ): Result<Unit> {
        val uid = try { requireUserId() } catch (e: Exception) { return Result.failure(e) }
        val path = "users/$uid"
        return try {
            val cleanName = displayName.trim().take(60)
            require(cleanName.isNotEmpty()) { "Nama rider wajib diisi." }
            val cleanPhone = phone.trim().take(24)
            val cleanVehicle = vehicleLabel.trim().take(60)
            val initials = GeoMath.initialsOf(cleanName)
            val docRef = db.collection("users").document(uid)
            val existing = docRef.get().await()
            if (existing.exists()) {
                val updates = mapOf(
                    "displayName" to cleanName,
                    "phone" to cleanPhone,
                    "vehicleLabel" to cleanVehicle,
                    "avatarInitials" to initials,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                docRef.update(updates).await()
            } else {
                val payload = mapOf(
                    "displayName" to cleanName,
                    "phone" to cleanPhone,
                    "vehicleLabel" to cleanVehicle,
                    "avatarInitials" to initials,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                docRef.set(payload).await()
            }

            // Propagate updated displayName, phone, and vehicle to active convoy rooms
            activeGroupIds.forEach { gid ->
                try {
                    val memberRef = db.collection("groups").document(gid).collection("members").document(uid)
                    if (memberRef.get().await().exists()) {
                        memberRef.update(
                            mapOf(
                                "displayName" to cleanName,
                                "phone" to cleanPhone,
                                "vehicleLabel" to cleanVehicle,
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        ).await()
                    }
                } catch (_: Exception) {
                    // Best-effort sync for individual group doc
                }
            }

            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    // --- CONVOY GROUPS ---
    fun observeMyGroups(userId: String): Flow<List<ConvoyGroup>> = flow {
        val path = "groups"
        emitAll(
            db.collection("groups")
                .whereArrayContains("memberUids", userId)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(ConvoyGroup::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.updatedAt ?: it.createdAt ?: Timestamp(0, 0) }
                }
                .logFirestoreErrors(OperationType.LIST, path, userId)
        )
    }

    fun observeGroup(groupId: String, userId: String): Flow<ConvoyGroup?> = flow {
        val path = "groups/$groupId"
        emitAll(
            db.collection("groups").document(groupId)
                .snapshots()
                .map { it.toObject(ConvoyGroup::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .logFirestoreErrors(OperationType.GET, path, userId)
        )
    }

    suspend fun createGroup(
        name: String,
        leaderName: String,
        destinationName: String,
        destinationLat: Double,
        destinationLng: Double,
        phone: String,
        vehicleLabel: String,
        myLat: Double,
        myLng: Double,
        batteryPercent: Int
    ): Result<String> {
        val uid = try { requireUserId() } catch (e: Exception) { return Result.failure(e) }
        val code = generateUniqueCode()
        val path = "groups/$code"
        return try {
            val cleanName = name.trim().take(60)
            require(cleanName.length >= 2) { "Nama grup minimal 2 karakter." }
            val cleanLeader = leaderName.trim().ifEmpty { "Leader" }.take(60)
            val cleanDest = destinationName.trim().take(100)
            val groupRef = db.collection("groups").document(code)
            val memberRef = groupRef.collection("members").document(uid)

            val groupPayload = mapOf(
                "name" to cleanName,
                "code" to code,
                "leaderId" to uid,
                "leaderName" to cleanLeader,
                "destinationName" to cleanDest,
                "destinationLat" to destinationLat.coerceIn(-90.0, 90.0),
                "destinationLng" to destinationLng.coerceIn(-180.0, 180.0),
                "status" to GroupStatus.ACTIVE.name,
                "memberUids" to listOf(uid),
                "memberCount" to 1,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            groupRef.set(groupPayload).await()

            val memberPayload = mapOf(
                "uid" to uid,
                "displayName" to cleanLeader,
                "role" to MemberRole.LEADER.name,
                "phone" to phone.trim().take(24),
                "vehicleLabel" to vehicleLabel.trim().take(60),
                "latitude" to myLat.coerceIn(-90.0, 90.0),
                "longitude" to myLng.coerceIn(-180.0, 180.0),
                "speedKmh" to 0.0,
                "heading" to 0.0,
                "batteryPercent" to batteryPercent.coerceIn(0, 100),
                "online" to true,
                "lastSeenAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            memberRef.set(memberPayload).await()

            Result.success(code)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun joinGroupByCode(
        rawCode: String,
        displayName: String,
        phone: String,
        vehicleLabel: String,
        myLat: Double,
        myLng: Double,
        batteryPercent: Int
    ): Result<String> {
        val uid = try { requireUserId() } catch (e: Exception) { return Result.failure(e) }
        val code = rawCode.trim().uppercase().filter { it.isLetterOrDigit() }
        if (code.length !in 4..12) {
            return Result.failure(IllegalArgumentException("Kode undangan harus 4-12 huruf/angka."))
        }
        val path = "groups/$code"
        return try {
            val groupRef = db.collection("groups").document(code)
            val snapshot = groupRef.get().await()
            if (!snapshot.exists()) {
                return Result.failure(IllegalStateException("Grup dengan kode $code tidak ditemukan."))
            }
            val group = snapshot.toObject(ConvoyGroup::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                ?: return Result.failure(IllegalStateException("Data grup tidak valid."))
            if (group.status == GroupStatus.COMPLETED.name) {
                return Result.failure(IllegalStateException("Touring grup ini sudah selesai."))
            }
            val currentMembers = group.memberUids
            if (!currentMembers.contains(uid)) {
                if (currentMembers.size >= 25) {
                    return Result.failure(IllegalStateException("Grup sudah penuh (maksimal 25 anggota)."))
                }
                val updatedList = currentMembers + uid
                groupRef.update(
                    mapOf(
                        "memberUids" to updatedList,
                        "memberCount" to updatedList.size,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }

            val cleanName = displayName.trim().ifEmpty { "Rider" }.take(60)
            val memberRef = groupRef.collection("members").document(uid)
            val existingMember = memberRef.get().await()
            if (!existingMember.exists()) {
                val role = if (group.leaderId == uid) MemberRole.LEADER.name else MemberRole.MEMBER.name
                memberRef.set(
                    mapOf(
                        "uid" to uid,
                        "displayName" to cleanName,
                        "role" to role,
                        "phone" to phone.trim().take(24),
                        "vehicleLabel" to vehicleLabel.trim().take(60),
                        "latitude" to myLat.coerceIn(-90.0, 90.0),
                        "longitude" to myLng.coerceIn(-180.0, 180.0),
                        "speedKmh" to 0.0,
                        "heading" to 0.0,
                        "batteryPercent" to batteryPercent.coerceIn(0, 100),
                        "online" to true,
                        "lastSeenAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()

                // System welcome message
                sendSystemMessage(code, cleanName, "$cleanName bergabung ke rombongan.")
            }
            Result.success(code)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateDestination(
        groupId: String,
        destinationName: String,
        lat: Double,
        lng: Double
    ): Result<Unit> {
        val path = "groups/$groupId"
        return try {
            requireUserId()
            db.collection("groups").document(groupId).update(
                mapOf(
                    "destinationName" to destinationName.trim().take(100),
                    "destinationLat" to lat.coerceIn(-90.0, 90.0),
                    "destinationLng" to lng.coerceIn(-180.0, 180.0),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun completeGroup(groupId: String): Result<Unit> {
        val path = "groups/$groupId"
        return try {
            requireUserId()
            db.collection("groups").document(groupId).update(
                mapOf(
                    "status" to GroupStatus.COMPLETED.name,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun leaveGroup(groupId: String): Result<Unit> {
        val uid = try { requireUserId() } catch (e: Exception) { return Result.failure(e) }
        val path = "groups/$groupId"
        return try {
            val groupRef = db.collection("groups").document(groupId)
            val snap = groupRef.get().await()
            val group = snap.toObject(ConvoyGroup::class.java) ?: return Result.success(Unit)
            if (group.leaderId == uid) {
                return Result.failure(IllegalStateException("Leader tidak dapat keluar. Selesaikan perjalanan atau hapus grup."))
            }
            val updated = group.memberUids.filter { it != uid }
            groupRef.update(
                mapOf(
                    "memberUids" to updated,
                    "memberCount" to updated.size,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            groupRef.collection("members").document(uid).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    // --- LIVE MEMBERS & TELEMETRY ---
    fun observeMembers(groupId: String, userId: String): Flow<List<ConvoyMember>> = flow {
        val path = "groups/$groupId/members"
        emitAll(
            db.collection("groups").document(groupId).collection("members")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(ConvoyMember::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedWith(
                            compareBy<ConvoyMember> {
                                when (it.safeRole) {
                                    MemberRole.LEADER -> 0
                                    MemberRole.SWEEPER -> 1
                                    MemberRole.MEMBER -> 2
                                }
                            }.thenByDescending { it.online }
                        )
                }
                .logFirestoreErrors(OperationType.LIST, path, userId)
        )
    }

    suspend fun updateMyLocation(
        groupId: String,
        displayName: String,
        phone: String,
        vehicleLabel: String,
        lat: Double,
        lng: Double,
        speedKmh: Double,
        heading: Double,
        batteryPercent: Int,
        online: Boolean
    ): Result<Unit> {
        val uid = try { requireUserId() } catch (e: Exception) { return Result.failure(e) }
        val path = "groups/$groupId/members/$uid"
        return try {
            val memberRef = db.collection("groups").document(groupId).collection("members").document(uid)
            val snap = memberRef.get().await()
            val safeHeading = ((heading % 360.0) + 360.0) % 360.0
            if (snap.exists()) {
                memberRef.update(
                    mapOf(
                        "displayName" to displayName.trim().ifEmpty { "Rider" }.take(60),
                        "phone" to phone.trim().take(24),
                        "vehicleLabel" to vehicleLabel.trim().take(60),
                        "latitude" to lat.coerceIn(-90.0, 90.0),
                        "longitude" to lng.coerceIn(-180.0, 180.0),
                        "speedKmh" to speedKmh.coerceIn(0.0, 350.0),
                        "heading" to safeHeading,
                        "batteryPercent" to batteryPercent.coerceIn(0, 100),
                        "online" to online,
                        "lastSeenAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                memberRef.set(
                    mapOf(
                        "uid" to uid,
                        "displayName" to displayName.trim().ifEmpty { "Rider" }.take(60),
                        "role" to MemberRole.MEMBER.name,
                        "phone" to phone.trim().take(24),
                        "vehicleLabel" to vehicleLabel.trim().take(60),
                        "latitude" to lat.coerceIn(-90.0, 90.0),
                        "longitude" to lng.coerceIn(-180.0, 180.0),
                        "speedKmh" to speedKmh.coerceIn(0.0, 350.0),
                        "heading" to safeHeading,
                        "batteryPercent" to batteryPercent.coerceIn(0, 100),
                        "online" to online,
                        "lastSeenAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun assignMemberRole(groupId: String, targetUid: String, newRole: MemberRole): Result<Unit> {
        val path = "groups/$groupId/members/$targetUid"
        return try {
            requireUserId()
            if (newRole == MemberRole.LEADER) {
                return Result.failure(IllegalArgumentException("Tidak dapat mempromosikan ke LEADER dari sini."))
            }
            db.collection("groups").document(groupId).collection("members").document(targetUid)
                .update(
                    mapOf(
                        "role" to newRole.name,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    // --- GROUP CHAT ---
    fun observeGroupMessages(groupId: String, userId: String): Flow<List<GroupMessage>> = flow {
        val path = "groups/$groupId/messages"
        emitAll(
            db.collection("groups").document(groupId).collection("messages")
                .orderBy("createdAt", Query.Direction.ASCENDING)
                .limitToLast(100)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(GroupMessage::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .logFirestoreErrors(OperationType.LIST, path, userId)
        )
    }

    suspend fun sendGroupMessage(
        groupId: String,
        senderName: String,
        text: String,
        kind: MessageKind = MessageKind.TEXT
    ): Result<Unit> {
        val uid = try { requireUserId() } catch (e: Exception) { return Result.failure(e) }
        val cleanText = text.trim().take(500)
        if (cleanText.isEmpty()) return Result.success(Unit)
        val docRef = db.collection("groups").document(groupId).collection("messages").document()
        return try {
            docRef.set(
                mapOf(
                    "senderId" to uid,
                    "senderName" to senderName.trim().ifEmpty { "Rider" }.take(60),
                    "text" to cleanText,
                    "kind" to kind.name,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docRef.path)
            Result.failure(e)
        }
    }

    private suspend fun sendSystemMessage(groupId: String, senderName: String, text: String) {
        try {
            sendGroupMessage(groupId, senderName, text, MessageKind.SYSTEM)
        } catch (_: Exception) { }
    }

    // --- DIRECT MESSAGES (PRIVATE 1-ON-1) ---
    fun observeDirectMessages(groupId: String, userId: String): Flow<List<DirectMessage>> = flow {
        val path = "groups/$groupId/directMessages"
        emitAll(
            db.collection("groups").document(groupId).collection("directMessages")
                .whereArrayContains("participantUids", userId)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(DirectMessage::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedBy { it.createdAt ?: Timestamp(0, 0) }
                }
                .logFirestoreErrors(OperationType.LIST, path, userId)
        )
    }

    suspend fun sendDirectMessage(
        groupId: String,
        senderName: String,
        recipientId: String,
        recipientName: String,
        text: String
    ): Result<Unit> {
        val uid = try { requireUserId() } catch (e: Exception) { return Result.failure(e) }
        val cleanText = text.trim().take(500)
        if (cleanText.isEmpty() || recipientId == uid) return Result.success(Unit)
        val docRef = db.collection("groups").document(groupId).collection("directMessages").document()
        return try {
            docRef.set(
                mapOf(
                    "senderId" to uid,
                    "senderName" to senderName.trim().ifEmpty { "Rider" }.take(60),
                    "recipientId" to recipientId,
                    "recipientName" to recipientName.trim().ifEmpty { "Rider" }.take(60),
                    "participantUids" to listOf(uid, recipientId),
                    "text" to cleanText,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docRef.path)
            Result.failure(e)
        }
    }

    // --- EMERGENCY ALARMS ---
    fun observeAlarms(groupId: String, userId: String): Flow<List<ConvoyAlarm>> = flow {
        val path = "groups/$groupId/alarms"
        emitAll(
            db.collection("groups").document(groupId).collection("alarms")
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .limit(30)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(ConvoyAlarm::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .logFirestoreErrors(OperationType.LIST, path, userId)
        )
    }

    suspend fun triggerAlarm(
        groupId: String,
        senderName: String,
        reason: AlarmReason,
        note: String,
        lat: Double,
        lng: Double
    ): Result<Unit> {
        val uid = try { requireUserId() } catch (e: Exception) { return Result.failure(e) }
        val docRef = db.collection("groups").document(groupId).collection("alarms").document()
        return try {
            val cleanSender = senderName.trim().ifEmpty { "Rider" }.take(60)
            val cleanNote = note.trim().take(200)
            docRef.set(
                mapOf(
                    "senderId" to uid,
                    "senderName" to cleanSender,
                    "reason" to reason.name,
                    "note" to cleanNote,
                    "latitude" to lat.coerceIn(-90.0, 90.0),
                    "longitude" to lng.coerceIn(-180.0, 180.0),
                    "status" to AlarmStatus.ACTIVE.name,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            // Also post an alert marker into the group chat stream
            val msg = if (cleanNote.isNotEmpty()) {
                "🚨 ALARM ${reason.titleId.uppercase()}: $cleanNote"
            } else {
                "🚨 ALARM ${reason.titleId.uppercase()} dari $cleanSender!"
            }
            sendGroupMessage(groupId, cleanSender, msg, MessageKind.ALARM)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun resolveAlarm(
        groupId: String,
        alarmId: String,
        resolvedByName: String
    ): Result<Unit> {
        val path = "groups/$groupId/alarms/$alarmId"
        return try {
            requireUserId()
            db.collection("groups").document(groupId).collection("alarms").document(alarmId)
                .update(
                    mapOf(
                        "status" to AlarmStatus.RESOLVED.name,
                        "resolvedByName" to resolvedByName.trim().ifEmpty { "Rider" }.take(60),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    private fun generateUniqueCode(): String {
        val alphabet = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
        return (1..6).map { alphabet[Random.nextInt(alphabet.length)] }.joinToString("")
    }
}
