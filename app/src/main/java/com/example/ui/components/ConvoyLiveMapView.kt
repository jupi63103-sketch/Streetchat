package com.example.ui.components

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.drawable.BitmapDrawable
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.data.ConvoyAlarm
import com.example.data.ConvoyGroup
import com.example.data.ConvoyMember
import com.example.data.GeoMath
import com.example.data.MemberRole
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.OfflineSlate
import com.example.ui.theme.OnlineEmerald
import com.example.ui.theme.SignalAmber
import com.example.ui.theme.SirenRed
import com.example.ui.theme.TelemetryCyan
import java.io.File
import org.osmdroid.config.Configuration
import org.osmdroid.events.MapEventsReceiver
import org.osmdroid.tileprovider.tilesource.TileSourceFactory
import org.osmdroid.util.BoundingBox
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.CustomZoomButtonsController
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.MapEventsOverlay
import org.osmdroid.views.overlay.Marker
import org.osmdroid.views.overlay.Polyline
import org.osmdroid.views.overlay.TilesOverlay
import kotlin.math.abs

data class MapFocusRequest(
    val latitude: Double,
    val longitude: Double,
    val zoom: Double = 16.5,
    val id: Long
)

@Composable
fun ConvoyLiveMapView(
    group: ConvoyGroup,
    members: List<ConvoyMember>,
    activeAlarms: List<ConvoyAlarm>,
    currentUserId: String,
    myLocation: Pair<Double, Double>,
    selectedMemberUid: String?,
    focusRequest: MapFocusRequest?,
    onSelectMember: (ConvoyMember) -> Unit,
    onClearSelection: () -> Unit,
    onSelectDestination: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    // Bright street map by default so it looks immediately familiar like WhatsApp Live Location.
    var isDarkMap by remember { mutableStateOf(false) }
    var hasAutoFitted by remember(group.code) { mutableStateOf(false) }

    val markerCache = remember { HashMap<String, BitmapDrawable>() }
    val alarmingUids = remember(activeAlarms) { activeAlarms.map { it.senderId }.toSet() }

    val mapView = remember {
        configureOsmdroid(context)
        MapView(context).apply {
            setTileSource(TileSourceFactory.MAPNIK)
            setMultiTouchControls(true)
            zoomController.setVisibility(CustomZoomButtonsController.Visibility.NEVER)
            minZoomLevel = 4.0
            maxZoomLevel = 19.5
            isHorizontalMapRepetitionEnabled = true
            isVerticalMapRepetitionEnabled = false
            controller.setZoom(15.0)
            controller.setCenter(GeoPoint(myLocation.first, myLocation.second))
            onResume()
        }
    }

    DisposableEffect(lifecycleOwner, mapView) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> mapView.onResume()
                Lifecycle.Event.ON_PAUSE -> mapView.onPause()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            mapView.onDetach()
        }
    }

    // Apply light/dark tile color filter
    LaunchedEffect(isDarkMap, mapView) {
        val overlay = mapView.overlayManager.tilesOverlay
        if (isDarkMap) {
            overlay.setColorFilter(nightMapColorFilter())
        } else {
            overlay.setColorFilter(null)
        }
        mapView.invalidate()
    }

    // Focus camera when user taps a member chip from bottom strip or banner
    LaunchedEffect(focusRequest?.id, mapView) {
        focusRequest ?: return@LaunchedEffect
        mapView.controller.animateTo(
            GeoPoint(focusRequest.latitude, focusRequest.longitude),
            focusRequest.zoom,
            550L
        )
    }

    val fitAllAction = remember(members, myLocation, group.destinationLat, group.destinationLng, mapView) {
        {
            val points = buildList {
                members.filter { isValidCoord(it.latitude, it.longitude) }.forEach {
                    add(GeoPoint(it.latitude, it.longitude))
                }
                if (isValidCoord(myLocation.first, myLocation.second)) {
                    add(GeoPoint(myLocation.first, myLocation.second))
                }
            }
            fitPointsSafely(mapView, points)
        }
    }

    val centerOnMeAction = remember(myLocation, mapView) {
        {
            if (isValidCoord(myLocation.first, myLocation.second)) {
                mapView.controller.animateTo(GeoPoint(myLocation.first, myLocation.second), 16.5, 500L)
            }
        }
    }

    Box(modifier = modifier) {
        AndroidView(
            factory = { mapView },
            update = { view ->
                view.overlays.clear()

                // Tap on blank map clears selection
                view.overlays.add(
                    MapEventsOverlay(
                        object : MapEventsReceiver {
                            override fun singleTapConfirmedHelper(p: GeoPoint?): Boolean {
                                onClearSelection()
                                return true
                            }

                            override fun longPressHelper(p: GeoPoint?): Boolean = false
                        }
                    )
                )

                // Dashed route line from current user to meeting point destination
                if (isValidCoord(myLocation.first, myLocation.second) &&
                    isValidCoord(group.destinationLat, group.destinationLng)
                ) {
                    val routeDist = GeoMath.distanceMeters(
                        myLocation.first, myLocation.second,
                        group.destinationLat, group.destinationLng
                    )
                    if (routeDist > 25.0) {
                        val routeLine = Polyline(view).apply {
                            setPoints(
                                listOf(
                                    GeoPoint(myLocation.first, myLocation.second),
                                    GeoPoint(group.destinationLat, group.destinationLng)
                                )
                            )
                            outlinePaint.color = SignalAmber.toArgb()
                            outlinePaint.strokeWidth = 6f * context.resources.displayMetrics.density * 0.45f
                            outlinePaint.pathEffect = DashPathEffect(floatArrayOf(20f, 14f), 0f)
                            outlinePaint.isAntiAlias = true
                        }
                        view.overlays.add(routeLine)
                    }
                }

                // Destination marker (TUJUAN)
                if (isValidCoord(group.destinationLat, group.destinationLng)) {
                    val destMarker = Marker(view).apply {
                        position = GeoPoint(group.destinationLat, group.destinationLng)
                        title = group.destinationName.ifBlank { "Titik Kumpul" }
                        setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM)
                        val key = "dest|$isDarkMap"
                        icon = markerCache.getOrPut(key) {
                            createDestinationMarkerDrawable(context, isDarkMap)
                        }
                        setOnMarkerClickListener { _, _ ->
                            onSelectDestination()
                            true
                        }
                    }
                    view.overlays.add(destMarker)
                }

                // Draw non-selected members first, then selected/me/alarm on top for readability
                val orderedMembers = members
                    .filter { isValidCoord(it.latitude, it.longitude) }
                    .sortedBy { member ->
                        when {
                            alarmingUids.contains(member.uid) -> 4
                            selectedMemberUid == member.uid -> 3
                            member.uid == currentUserId -> 2
                            member.online -> 1
                            else -> 0
                        }
                    }

                orderedMembers.forEach { member ->
                    val isMe = member.uid == currentUserId
                    val isAlarm = alarmingUids.contains(member.uid)
                    val isSelected = selectedMemberUid == member.uid
                    val lat = if (isMe && isValidCoord(myLocation.first, myLocation.second)) myLocation.first else member.latitude
                    val lng = if (isMe && isValidCoord(myLocation.first, myLocation.second)) myLocation.second else member.longitude

                    val badgeColor = when {
                        isAlarm -> SirenRed
                        member.safeRole == MemberRole.LEADER -> SignalAmber
                        member.safeRole == MemberRole.SWEEPER -> TelemetryCyan
                        member.online -> OnlineEmerald
                        else -> OfflineSlate
                    }

                    val shortName = if (isMe) "Anda" else member.displayName.substringBefore(" ").ifBlank { "Rider" }.take(12)
                    val roleTag = when (member.safeRole) {
                        MemberRole.LEADER -> " • L"
                        MemberRole.SWEEPER -> " • S"
                        MemberRole.MEMBER -> ""
                    }
                    val pillText = if (isAlarm) "SOS: $shortName" else "$shortName$roleTag"
                    val initials = GeoMath.initialsOf(member.displayName)
                    val cacheKey = "${member.uid}|$pillText|$initials|${badgeColor.toArgb()}|$isMe|$isAlarm|$isSelected|${member.online}|$isDarkMap"

                    val memberMarker = Marker(view).apply {
                        position = GeoPoint(lat, lng)
                        title = member.displayName
                        setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM)
                        icon = markerCache.getOrPut(cacheKey) {
                            createMemberMarkerDrawable(
                                context = context,
                                label = pillText,
                                initials = initials,
                                badgeColor = badgeColor.toArgb(),
                                isMe = isMe,
                                isAlarm = isAlarm,
                                isSelected = isSelected,
                                isDarkMap = isDarkMap
                            )
                        }
                        setOnMarkerClickListener { _, _ ->
                            if (!isMe) {
                                onSelectMember(member)
                            }
                            view.controller.animateTo(GeoPoint(lat, lng), maxOf(view.zoomLevelDouble, 15.5), 450L)
                            true
                        }
                    }
                    view.overlays.add(memberMarker)
                }

                // Auto-fit once when map opens so all convoy members are immediately visible
                if (!hasAutoFitted && orderedMembers.isNotEmpty()) {
                    hasAutoFitted = true
                    view.post {
                        fitPointsSafely(
                            view,
                            orderedMembers.map { m ->
                                val lat = if (m.uid == currentUserId && isValidCoord(myLocation.first, myLocation.second)) myLocation.first else m.latitude
                                val lng = if (m.uid == currentUserId && isValidCoord(myLocation.first, myLocation.second)) myLocation.second else m.longitude
                                GeoPoint(lat, lng)
                            }
                        )
                    }
                }

                view.invalidate()
            },
            modifier = Modifier.fillMaxSize()
        )

        // Floating right-side map controls (WhatsApp-style circular pills, all 48.dp touch targets)
        val controlBg = if (isDarkMap) ObsidianBg.copy(alpha = 0.88f) else androidx.compose.ui.graphics.Color.White.copy(alpha = 0.94f)
        val controlTint = if (isDarkMap) androidx.compose.ui.graphics.Color.White else androidx.compose.ui.graphics.Color(0xFF1F2937)
        val controlBorder = if (isDarkMap) androidx.compose.ui.graphics.Color(0xFF334155) else androidx.compose.ui.graphics.Color(0xFFD1D5DB)

        Column(
            verticalArrangement = Arrangement.spacedBy(8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .padding(end = 12.dp)
        ) {
            Surface(
                color = controlBg,
                shape = CircleShape,
                shadowElevation = 4.dp,
                modifier = Modifier
                    .border(1.dp, controlBorder, CircleShape)
            ) {
                IconButton(
                    onClick = { isDarkMap = !isDarkMap },
                    modifier = Modifier.testTag("map_toggle_style")
                ) {
                    Icon(
                        imageVector = if (isDarkMap) Icons.Filled.LightMode else Icons.Filled.DarkMode,
                        contentDescription = if (isDarkMap) "Ganti ke peta terang" else "Ganti ke peta malam",
                        tint = if (isDarkMap) SignalAmber else controlTint,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }

            Surface(
                color = controlBg,
                shape = CircleShape,
                shadowElevation = 4.dp,
                modifier = Modifier
                    .border(1.dp, controlBorder, CircleShape)
            ) {
                IconButton(
                    onClick = fitAllAction,
                    modifier = Modifier.testTag("map_fit_all")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Groups,
                        contentDescription = "Lihat semua anggota di peta",
                        tint = controlTint,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }

            Surface(
                color = controlBg,
                shape = CircleShape,
                shadowElevation = 4.dp,
                modifier = Modifier
                    .border(1.dp, controlBorder, CircleShape)
            ) {
                IconButton(
                    onClick = centerOnMeAction,
                    modifier = Modifier.testTag("map_center_me")
                ) {
                    Icon(
                        imageVector = Icons.Filled.MyLocation,
                        contentDescription = "Pusatkan ke lokasi saya",
                        tint = if (isDarkMap) TelemetryCyan else OnlineEmerald,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }
        }

        // OpenStreetMap attribution pill (compact & clean, bottom-left)
        Surface(
            color = controlBg,
            shape = RoundedCornerShape(6.dp),
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(start = 10.dp, bottom = 8.dp)
        ) {
            Text(
                text = "© OpenStreetMap",
                style = MaterialTheme.typography.labelSmall,
                color = controlTint.copy(alpha = 0.72f),
                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
            )
        }
    }
}

private fun configureOsmdroid(context: Context) {
    val config = Configuration.getInstance()
    val osmDir = File(context.cacheDir, "osmdroid").apply { mkdirs() }
    val tileDir = File(osmDir, "tiles").apply { mkdirs() }
    config.osmdroidBasePath = osmDir
    config.osmdroidTileCache = tileDir
    config.userAgentValue = "KonvoiTouringApp/1.1 (${context.packageName})"
}

private fun isValidCoord(lat: Double, lng: Double): Boolean =
    !lat.isNaN() && !lng.isNaN() && abs(lat) <= 90.0 && abs(lng) <= 180.0 && !(lat == 0.0 && lng == 0.0)

private fun fitPointsSafely(mapView: MapView, points: List<GeoPoint>) {
    if (points.isEmpty()) return
    if (points.size == 1) {
        mapView.controller.animateTo(points.first(), 16.0, 500L)
        return
    }
    val box = BoundingBox.fromGeoPointsSafe(points)
    val spanLat = abs(box.latNorth - box.latSouth)
    val spanLng = abs(box.lonEast - box.lonWest)
    if (spanLat < 0.0012 && spanLng < 0.0012) {
        val avgLat = points.map { it.latitude }.average()
        val avgLng = points.map { it.longitude }.average()
        mapView.controller.animateTo(GeoPoint(avgLat, avgLng), 16.2, 500L)
    } else {
        // Add generous padding so pins & name pills aren't clipped by edges
        val padPx = (72f * mapView.context.resources.displayMetrics.density).toInt()
        mapView.zoomToBoundingBox(box, true, padPx, 17.5, 550L)
    }
}

private fun nightMapColorFilter(): ColorMatrixColorFilter {
    // Invert bright OSM tiles into a clean dark-slate night cockpit map while keeping roads readable
    val invert = floatArrayOf(
        -1.0f, 0.0f, 0.0f, 0.0f, 240f,
        0.0f, -1.0f, 0.0f, 0.0f, 245f,
        0.0f, 0.0f, -1.0f, 0.0f, 255f,
        0.0f, 0.0f, 0.0f, 1.0f, 0.0f
    )
    val matrix = ColorMatrix(invert)
    val desaturate = ColorMatrix().apply { setSaturation(0.35f) }
    matrix.postConcat(desaturate)
    return ColorMatrixColorFilter(matrix)
}

private fun createMemberMarkerDrawable(
    context: Context,
    label: String,
    initials: String,
    badgeColor: Int,
    isMe: Boolean,
    isAlarm: Boolean,
    isSelected: Boolean,
    isDarkMap: Boolean
): BitmapDrawable {
    val d = context.resources.displayMetrics.density
    val circleRadius = (if (isSelected || isAlarm) 20f else 17f) * d
    val pointerHeight = 8f * d
    val haloRadius = if (isAlarm) circleRadius + 10f * d else circleRadius + 4f * d
    val pillGap = 4f * d

    val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = when {
            isAlarm -> Color.WHITE
            isDarkMap -> Color.WHITE
            else -> Color.parseColor("#0F172A")
        }
        textSize = 11.5f * d
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        textAlign = Paint.Align.CENTER
    }
    val pillBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = when {
            isAlarm -> Color.parseColor("#FF3B30")
            isDarkMap -> Color.parseColor("#E60D1117")
            else -> Color.parseColor("#F5FFFFFF")
        }
        setShadowLayer(4f * d, 0f, 1.5f * d, Color.parseColor("#55000000"))
    }
    val pillBorderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 1f * d
        color = if (isAlarm) Color.WHITE else badgeColor
    }

    val textWidth = labelPaint.measureText(label)
    val pillWidth = textWidth + 14f * d
    val pillHeight = 20f * d

    val width = maxOf(haloRadius * 2f + 12f * d, pillWidth + 12f * d).toInt()
    val height = (pillHeight + pillGap + haloRadius * 2f + pointerHeight + 6f * d).toInt()

    val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    val cx = width / 2f

    // 1. Name pill above marker
    val pillLeft = cx - pillWidth / 2f
    val pillTop = 2f * d
    val pillRect = RectF(pillLeft, pillTop, pillLeft + pillWidth, pillTop + pillHeight)
    canvas.drawRoundRect(pillRect, pillHeight / 2f, pillHeight / 2f, pillBgPaint)
    canvas.drawRoundRect(pillRect, pillHeight / 2f, pillHeight / 2f, pillBorderPaint)
    val fm = labelPaint.fontMetrics
    val textY = pillRect.centerY() - (fm.ascent + fm.descent) / 2f
    canvas.drawText(label, cx, textY, labelPaint)

    // 2. Pin center directly below pill
    val cy = pillRect.bottom + pillGap + haloRadius

    // Alarm halo or selection ring
    if (isAlarm || isSelected || isMe) {
        val haloPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = if (isAlarm) Color.parseColor("#55FF3B30") else badgeColor
            alpha = if (isAlarm) 105 else 65
        }
        canvas.drawCircle(cx, cy, haloRadius, haloPaint)
    }

    // Shadowed pointer triangle pointing down to exact GPS coordinate
    val tipY = cy + circleRadius + pointerHeight
    val pointerPath = Path().apply {
        moveTo(cx - 7f * d, cy + circleRadius - 3f * d)
        lineTo(cx + 7f * d, cy + circleRadius - 3f * d)
        lineTo(cx, tipY)
        close()
    }
    val pointerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = badgeColor
        setShadowLayer(4f * d, 0f, 2f * d, Color.parseColor("#66000000"))
    }
    canvas.drawPath(pointerPath, pointerPaint)

    // Main circular avatar badge with crisp white WhatsApp-style ring
    val outerWhitePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        setShadowLayer(4f * d, 0f, 2f * d, Color.parseColor("#55000000"))
    }
    canvas.drawCircle(cx, cy, circleRadius + 2.2f * d, outerWhitePaint)

    val circlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = badgeColor }
    canvas.drawCircle(cx, cy, circleRadius, circlePaint)

    // Center symbol: "!" for SOS, chevron dot for "Anda", initials for other riders
    val iconTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = if (badgeColor == Color.parseColor("#FFB300") || badgeColor == Color.parseColor("#00E5FF")) {
            Color.parseColor("#0D1117")
        } else {
            Color.WHITE
        }
        textSize = (if (isAlarm) 16f else 12.5f) * d
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        textAlign = Paint.Align.CENTER
    }
    val symbol = when {
        isAlarm -> "!"
        isMe -> "▲"
        else -> initials.take(2)
    }
    val symFm = iconTextPaint.fontMetrics
    val symY = cy - (symFm.ascent + symFm.descent) / 2f
    canvas.drawText(symbol, cx, symY, iconTextPaint)

    return BitmapDrawable(context.resources, bitmap)
}

private fun createDestinationMarkerDrawable(
    context: Context,
    isDarkMap: Boolean
): BitmapDrawable {
    val d = context.resources.displayMetrics.density
    val width = (82f * d).toInt()
    val height = (68f * d).toInt()
    val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    val cx = width / 2f

    // Pill "TUJUAN"
    val label = "TUJUAN"
    val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = if (isDarkMap) Color.parseColor("#FFB300") else Color.parseColor("#1A1200")
        textSize = 10f * d
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        textAlign = Paint.Align.CENTER
    }
    val pillW = labelPaint.measureText(label) + 12f * d
    val pillH = 18f * d
    val pillRect = RectF(cx - pillW / 2f, 2f * d, cx + pillW / 2f, 2f * d + pillH)
    val pillBg = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = if (isDarkMap) Color.parseColor("#E60D1117") else Color.parseColor("#FFFFB300")
        setShadowLayer(3f * d, 0f, 1.5f * d, Color.parseColor("#55000000"))
    }
    canvas.drawRoundRect(pillRect, pillH / 2f, pillH / 2f, pillBg)
    val fm = labelPaint.fontMetrics
    canvas.drawText(label, cx, pillRect.centerY() - (fm.ascent + fm.descent) / 2f, labelPaint)

    // Amber flag circle + pointer tip
    val radius = 15f * d
    val cy = pillRect.bottom + 4f * d + radius
    val tipY = height - 2f * d
    val pointerPath = Path().apply {
        moveTo(cx - 6f * d, cy + radius - 3f * d)
        lineTo(cx + 6f * d, cy + radius - 3f * d)
        lineTo(cx, tipY)
        close()
    }
    val amberPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#FFB300")
        setShadowLayer(4f * d, 0f, 2f * d, Color.parseColor("#66000000"))
    }
    canvas.drawPath(pointerPath, amberPaint)

    val whiteRing = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }
    canvas.drawCircle(cx, cy, radius + 2f * d, whiteRing)
    canvas.drawCircle(cx, cy, radius, amberPaint)

    // Draw simple flag glyph
    val flagPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#1A1200")
        strokeWidth = 2.2f * d
        style = Paint.Style.FILL_AND_STROKE
    }
    canvas.drawLine(cx - 4.5f * d, cy - 7f * d, cx - 4.5f * d, cy + 7.5f * d, flagPaint)
    val flagPath = Path().apply {
        moveTo(cx - 4f * d, cy - 7f * d)
        lineTo(cx + 6.5f * d, cy - 3.5f * d)
        lineTo(cx - 4f * d, cy + 0.5f * d)
        close()
    }
    canvas.drawPath(flagPath, flagPaint)

    return BitmapDrawable(context.resources, bitmap)
}
