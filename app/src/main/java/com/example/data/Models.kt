package com.example.data

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

enum class MemberRole(val labelId: String) {
    LEADER("LEADER"),
    SWEEPER("SWEEPER"),
    MEMBER("ANGGOTA");

    companion object {
        fun safeFrom(raw: String?): MemberRole =
            entries.firstOrNull { it.name == raw } ?: MEMBER
    }
}

enum class GroupStatus {
    ACTIVE,
    COMPLETED;

    companion object {
        fun safeFrom(raw: String?): GroupStatus =
            entries.firstOrNull { it.name == raw } ?: ACTIVE
    }
}

enum class MessageKind {
    TEXT,
    LOCATION,
    ALARM,
    SYSTEM;

    companion object {
        fun safeFrom(raw: String?): MessageKind =
            entries.firstOrNull { it.name == raw } ?: TEXT
    }
}

enum class AlarmReason(val titleId: String, val subtitleId: String) {
    TERTINGGAL("Tertinggal", "Terpisah dari rombongan"),
    MOGOK("Kendaraan Mogok", "Butuh bantuan mekanik / towing"),
    DARURAT("Darurat!", "Kecelakaan atau kondisi medis"),
    ISTIRAHAT("Minta Istirahat", "Perlu menepi / isi bensin"),
    CUSTOM("Peringatan", "Info penting ke seluruh grup");

    companion object {
        fun safeFrom(raw: String?): AlarmReason =
            entries.firstOrNull { it.name == raw } ?: CUSTOM
    }
}

enum class AlarmStatus {
    ACTIVE,
    RESOLVED;

    companion object {
        fun safeFrom(raw: String?): AlarmStatus =
            entries.firstOrNull { it.name == raw } ?: ACTIVE
    }
}

@Keep
@IgnoreExtraProperties
data class UserProfile(
    @DocumentId val id: String = "",
    val displayName: String = "",
    val phone: String = "",
    val vehicleLabel: String = "",
    val avatarInitials: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class ConvoyGroup(
    @DocumentId val id: String = "",
    val name: String = "",
    val code: String = "",
    val leaderId: String = "",
    val leaderName: String = "",
    val destinationName: String = "",
    val destinationLat: Double = -6.2088,
    val destinationLng: Double = 106.8456,
    val status: String = GroupStatus.ACTIVE.name,
    val memberUids: List<String> = emptyList(),
    val memberCount: Long = 1L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class ConvoyMember(
    @DocumentId val id: String = "",
    val uid: String = "",
    val displayName: String = "",
    val role: String = MemberRole.MEMBER.name,
    val phone: String = "",
    val vehicleLabel: String = "",
    val latitude: Double = -6.2088,
    val longitude: Double = 106.8456,
    val speedKmh: Double = 0.0,
    val heading: Double = 0.0,
    val batteryPercent: Long = 100L,
    val online: Boolean = true,
    @ServerTimestamp val lastSeenAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val safeRole: MemberRole get() = MemberRole.safeFrom(role)
    val safeBattery: Int get() = batteryPercent.toInt().coerceIn(0, 100)
}

@Keep
@IgnoreExtraProperties
data class GroupMessage(
    @DocumentId val id: String = "",
    val senderId: String = "",
    val senderName: String = "",
    val text: String = "",
    val kind: String = MessageKind.TEXT.name,
    @ServerTimestamp val createdAt: Timestamp? = null
) {
    val safeKind: MessageKind get() = MessageKind.safeFrom(kind)
}

@Keep
@IgnoreExtraProperties
data class DirectMessage(
    @DocumentId val id: String = "",
    val senderId: String = "",
    val senderName: String = "",
    val recipientId: String = "",
    val recipientName: String = "",
    val participantUids: List<String> = emptyList(),
    val text: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class ConvoyAlarm(
    @DocumentId val id: String = "",
    val senderId: String = "",
    val senderName: String = "",
    val reason: String = AlarmReason.TERTINGGAL.name,
    val note: String = "",
    val latitude: Double = -6.2088,
    val longitude: Double = 106.8456,
    val status: String = AlarmStatus.ACTIVE.name,
    val resolvedByName: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val safeReason: AlarmReason get() = AlarmReason.safeFrom(reason)
    val safeStatus: AlarmStatus get() = AlarmStatus.safeFrom(status)
}

data class DestinationPreset(
    val name: String,
    val lat: Double,
    val lng: Double
)

val POPULAR_TOURING_DESTINATIONS = listOf(
    DestinationPreset("Rest Area Gunung Mas, Puncak", -6.7012, 106.9685),
    DestinationPreset("Kawah Putih, Ciwidey", -7.1662, 107.4021),
    DestinationPreset("Penanjakan Bromo, Pasuruan", -7.9425, 112.9530),
    DestinationPreset("Titik Nol KM, Yogyakarta", -7.8014, 110.3647),
    DestinationPreset("Kintamani Viewpoint, Bali", -8.2820, 115.3665)
)

object GeoMath {
    private const val EARTH_RADIUS_METERS = 6_371_000.0

    fun distanceMeters(lat1: Double, lng1: Double, lat2: Double, lng2: Double): Double {
        val dLat = Math.toRadians(lat2 - lat1)
        val dLng = Math.toRadians(lng2 - lng1)
        val a = sin(dLat / 2).pow(2) +
            cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) *
            sin(dLng / 2).pow(2)
        val c = 2 * atan2(sqrt(a), sqrt(1 - a))
        return EARTH_RADIUS_METERS * c
    }

    fun bearingDegrees(lat1: Double, lng1: Double, lat2: Double, lng2: Double): Double {
        val phi1 = Math.toRadians(lat1)
        val phi2 = Math.toRadians(lat2)
        val dLambda = Math.toRadians(lng2 - lng1)
        val y = sin(dLambda) * cos(phi2)
        val x = cos(phi1) * sin(phi2) - sin(phi1) * cos(phi2) * cos(dLambda)
        return (Math.toDegrees(atan2(y, x)) + 360.0) % 360.0
    }

    fun formatDistance(meters: Double): String = when {
        meters < 1000.0 -> "${meters.toInt()} m"
        meters < 100_000.0 -> String.format(java.util.Locale.US, "%.1f km", meters / 1000.0)
        else -> String.format(java.util.Locale.US, "%.0f km", meters / 1000.0)
    }

    fun initialsOf(name: String): String {
        val parts = name.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
        return when {
            parts.isEmpty() -> "KR"
            parts.size == 1 -> parts[0].take(2).uppercase()
            else -> "${parts[0].first()}${parts[1].first()}".uppercase()
        }
    }
}
