package com.example.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Navigation
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.example.data.ConvoyAlarm
import com.example.data.ConvoyGroup
import com.example.data.ConvoyMember
import com.example.data.GeoMath
import com.example.data.MemberRole
import com.example.ui.theme.CockpitBorder
import com.example.ui.theme.CockpitCard
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.OfflineSlate
import com.example.ui.theme.OnlineEmerald
import com.example.ui.theme.SignalAmber
import com.example.ui.theme.SirenRed
import com.example.ui.theme.TelemetryCyan
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sin

@Composable
fun ConvoyRadarCanvas(
    group: ConvoyGroup,
    members: List<ConvoyMember>,
    activeAlarms: List<ConvoyAlarm>,
    currentUserId: String,
    myLocation: Pair<Double, Double>,
    selectedMemberUid: String?,
    onSelectMember: (ConvoyMember) -> Unit,
    onSelectDestination: () -> Unit,
    modifier: Modifier = Modifier
) {
    val density = LocalDensity.current
    var zoomScale by remember { mutableFloatStateOf(1f) }

    val transition = rememberInfiniteTransition(label = "radar")
    val sweepAngle by transition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(4200, easing = LinearEasing), RepeatMode.Restart),
        label = "sweep"
    )
    val pulseFactor by transition.animateFloat(
        initialValue = 0.8f,
        targetValue = 1.45f,
        animationSpec = infiniteRepeatable(tween(1100), RepeatMode.Reverse),
        label = "pulse"
    )

    val centerLat = myLocation.first
    val centerLng = myLocation.second
    val alarmingUids = remember(activeAlarms) { activeAlarms.map { it.senderId }.toSet() }

    // Dynamic range calculation so members and destination fit nicely
    val maxDistMeters = remember(members, centerLat, centerLng, group.destinationLat, group.destinationLng) {
        val memberMax = members.maxOfOrNull {
            GeoMath.distanceMeters(centerLat, centerLng, it.latitude, it.longitude)
        } ?: 0.0
        val destDist = GeoMath.distanceMeters(centerLat, centerLng, group.destinationLat, group.destinationLng)
            .coerceAtMost(25_000.0)
        max(500.0, max(memberMax, destDist * 0.65))
    }

    Box(
        modifier = modifier
            .clip(RoundedCornerShape(24.dp))
            .background(
                Brush.radialGradient(
                    colors = listOf(Color(0xFF13222B), ObsidianBg)
                )
            )
            .border(1.dp, CockpitBorder, RoundedCornerShape(24.dp))
            .pointerInput(Unit) {
                detectTransformGestures { _, _, zoom, _ ->
                    zoomScale = (zoomScale * zoom).coerceIn(0.6f, 2.8f)
                }
            }
    ) {
        androidx.compose.foundation.layout.BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val widthPx = with(density) { maxWidth.toPx() }
            val heightPx = with(density) { maxHeight.toPx() }
            val cx = widthPx / 2f
            val cy = heightPx / 2f
            val maxRadiusPx = minOf(cx, cy) * 0.82f
            val effectiveRange = (maxDistMeters / zoomScale).coerceAtLeast(180.0)

            fun project(lat: Double, lng: Double): Offset {
                val dist = GeoMath.distanceMeters(centerLat, centerLng, lat, lng)
                val bearingRad = Math.toRadians(GeoMath.bearingDegrees(centerLat, centerLng, lat, lng))
                val r = ((dist / effectiveRange) * maxRadiusPx).toFloat().coerceAtMost(maxRadiusPx * 0.96f)
                return Offset(
                    x = cx + r * sin(bearingRad).toFloat(),
                    y = cy - r * cos(bearingRad).toFloat()
                )
            }

            val destOffset = project(group.destinationLat, group.destinationLng)

            // Radar grid, compass rings, sweep, and route dashed line
            Canvas(modifier = Modifier.fillMaxSize()) {
                val rings = listOf(0.33f, 0.66f, 1f)
                rings.forEach { frac ->
                    drawCircle(
                        color = TelemetryCyan.copy(alpha = 0.14f),
                        radius = maxRadiusPx * frac,
                        center = Offset(cx, cy),
                        style = Stroke(width = 1.5f)
                    )
                }
                // Crosshairs
                drawLine(
                    color = TelemetryCyan.copy(alpha = 0.10f),
                    start = Offset(cx - maxRadiusPx, cy),
                    end = Offset(cx + maxRadiusPx, cy),
                    strokeWidth = 1f
                )
                drawLine(
                    color = TelemetryCyan.copy(alpha = 0.10f),
                    start = Offset(cx, cy - maxRadiusPx),
                    end = Offset(cx, cy + maxRadiusPx),
                    strokeWidth = 1f
                )

                // Sweeping radar cone line
                val rad = (sweepAngle - 90f) * (PI / 180.0)
                drawLine(
                    brush = Brush.linearGradient(
                        colors = listOf(TelemetryCyan.copy(alpha = 0.0f), TelemetryCyan.copy(alpha = 0.48f)),
                        start = Offset(cx, cy),
                        end = Offset(
                            cx + maxRadiusPx * cos(rad).toFloat(),
                            cy + maxRadiusPx * sin(rad).toFloat()
                        )
                    ),
                    start = Offset(cx, cy),
                    end = Offset(
                        cx + maxRadiusPx * cos(rad).toFloat(),
                        cy + maxRadiusPx * sin(rad).toFloat()
                    ),
                    strokeWidth = 3f
                )

                // Dashed line from me to destination
                drawLine(
                    color = SignalAmber.copy(alpha = 0.65f),
                    start = Offset(cx, cy),
                    end = destOffset,
                    strokeWidth = 3f,
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 10f))
                )

                // Pulsing alarm rings for riders in emergency state
                members.filter { alarmingUids.contains(it.uid) }.forEach { member ->
                    val pos = project(member.latitude, member.longitude)
                    drawCircle(
                        color = SirenRed.copy(alpha = 0.32f),
                        radius = 30f * pulseFactor,
                        center = pos
                    )
                }
            }

            // Compass North badge
            Text(
                text = "U",
                style = MaterialTheme.typography.labelMedium,
                color = TelemetryCyan,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 12.dp)
                    .background(CockpitCard.copy(alpha = 0.85f), RoundedCornerShape(6.dp))
                    .padding(horizontal = 8.dp, vertical = 2.dp)
            )

            // Range scale label
            Text(
                text = "Radius ${GeoMath.formatDistance(effectiveRange)}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(14.dp)
                    .background(CockpitCard.copy(alpha = 0.82f), RoundedCornerShape(8.dp))
                    .padding(horizontal = 8.dp, vertical = 4.dp)
            )

            // Recenter / reset zoom button
            IconButton(
                onClick = { zoomScale = 1f },
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(8.dp)
                    .background(CockpitCard.copy(alpha = 0.9f), CircleShape)
                    .testTag("radar_reset_zoom")
            ) {
                Icon(
                    imageVector = Icons.Filled.MyLocation,
                    contentDescription = "Reset skala radar",
                    tint = TelemetryCyan
                )
            }

            // Destination Pin Marker
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .offset {
                        IntOffset(
                            (destOffset.x - with(density) { 26.dp.toPx() }).roundToInt(),
                            (destOffset.y - with(density) { 28.dp.toPx() }).roundToInt()
                        )
                    }
                    .clickable(onClick = onSelectDestination)
                    .testTag("radar_destination_marker")
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(34.dp)
                        .background(SignalAmber, CircleShape)
                        .border(2.dp, Color.White, CircleShape)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Flag,
                        contentDescription = "Titik kumpul",
                        tint = ObsidianBg,
                        modifier = Modifier.size(18.dp)
                    )
                }
                Text(
                    text = "TUJUAN",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = SignalAmber,
                    modifier = Modifier
                        .padding(top = 2.dp)
                        .background(ObsidianBg.copy(alpha = 0.88f), RoundedCornerShape(4.dp))
                        .padding(horizontal = 4.dp, vertical = 1.dp)
                )
            }

            // Member Markers
            members.forEach { member ->
                val isMe = member.uid == currentUserId
                val isAlarm = alarmingUids.contains(member.uid)
                val isSelected = selectedMemberUid == member.uid
                val markerOffset = if (isMe) Offset(cx, cy) else project(member.latitude, member.longitude)

                val badgeColor = when {
                    isAlarm -> SirenRed
                    member.safeRole == MemberRole.LEADER -> SignalAmber
                    member.safeRole == MemberRole.SWEEPER -> TelemetryCyan
                    member.online -> OnlineEmerald
                    else -> OfflineSlate
                }

                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .offset {
                            IntOffset(
                                (markerOffset.x - with(density) { 28.dp.toPx() }).roundToInt(),
                                (markerOffset.y - with(density) { 24.dp.toPx() }).roundToInt()
                            )
                        }
                        .clickable { onSelectMember(member) }
                        .testTag("radar_member_${member.uid}")
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(if (isSelected) 38.dp else 32.dp)
                            .background(badgeColor, CircleShape)
                            .border(
                                width = if (isSelected || isMe) 2.5.dp else 1.5.dp,
                                color = if (isMe) Color.White else ObsidianBg,
                                shape = CircleShape
                            )
                    ) {
                        if (isAlarm) {
                            Icon(
                                imageVector = Icons.Filled.Warning,
                                contentDescription = "Darurat",
                                tint = Color.White,
                                modifier = Modifier.size(18.dp)
                            )
                        } else if (isMe) {
                            Icon(
                                imageVector = Icons.Filled.Navigation,
                                contentDescription = "Posisi saya",
                                tint = ObsidianBg,
                                modifier = Modifier.size(18.dp)
                            )
                        } else {
                            Text(
                                text = GeoMath.initialsOf(member.displayName),
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = ObsidianBg
                            )
                        }
                    }
                    Surface(
                        color = ObsidianBg.copy(alpha = 0.88f),
                        shape = RoundedCornerShape(6.dp),
                        modifier = Modifier.padding(top = 2.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center,
                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                        ) {
                            Text(
                                text = if (isMe) "Anda" else member.displayName.substringBefore(" "),
                                style = MaterialTheme.typography.labelSmall,
                                color = if (isAlarm) SirenRed else Color.White,
                                fontWeight = if (isMe || isAlarm) FontWeight.Bold else FontWeight.Medium
                            )
                            if (member.safeRole != MemberRole.MEMBER) {
                                Spacer(Modifier.width(3.dp))
                                Text(
                                    text = if (member.safeRole == MemberRole.LEADER) "L" else "S",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = badgeColor,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
