package com.example.presentation.components

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color as AndroidColor
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import android.util.Log
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.BuildConfig
import com.example.ui.theme.EthioGreen
import com.example.ui.theme.EthioRed
import com.tomtom.sdk.init.TomTomSdk
import com.tomtom.sdk.location.GeoPoint
import com.tomtom.sdk.map.display.MapLocationInfrastructure
import com.tomtom.sdk.map.display.camera.InitialCameraOptions
import com.tomtom.sdk.map.display.compose.TomTomMap
import com.tomtom.sdk.map.display.compose.model.MapDisplayInfrastructure
import com.tomtom.sdk.map.display.compose.model.MarkerData
import com.tomtom.sdk.map.display.compose.nodes.CurrentLocationMarker
import com.tomtom.sdk.map.display.compose.nodes.Marker
import com.tomtom.sdk.map.display.compose.properties.MarkerProperties
import com.tomtom.sdk.map.display.compose.state.rememberMapViewState
import com.tomtom.sdk.map.display.image.ImageFactory
import com.tomtom.sdk.map.display.style.StandardStyles
import com.tomtom.sdk.map.display.style.StyleMode
import kotlinx.coroutines.delay
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.time.Duration.Companion.milliseconds

enum class MapPinSeverity {
    HIGH,
    MEDIUM,
    LOW,
    USER_REPORT
}

enum class MapLayerStyle {
    STANDARD,
    DARK,
    SATELLITE
}

data class MapPinData(
    val id: String,
    val label: String,
    val shortBadge: String,
    val lat: Double,
    val lng: Double,
    val severity: MapPinSeverity,
    val radiusMeters: Double = 380.0
)

/** Shared diagnostic status for TomTom SDK startup. */
object TomTomInitStatus {
    @Volatile
    var lastError: String? = null
}

fun isTomTomApiKeyConfigured(): Boolean {
    val key = BuildConfig.TOMTOM_API_KEY.trim()
    return key.isNotEmpty() &&
        key != "YOUR_TOMTOM_API_KEY" &&
        key != "REPLACE_WITH_TOMTOM_API_KEY" &&
        key != "MY_TOMTOM_API_KEY"
}

/**
 * Interactive Fraud Map backed by TomTom SDK 2.7.2 Compose when a valid TOMTOM_API_KEY is
 * configured. Uses TextureView rendering for reliable Compose layering and emulator display,
 * stable marker-based risk halos (avoiding restricted experimental Circle nodes), explicit key()
 * scoping for dynamic filter updates, and non-destructive camera/layer updates.
 *
 * Falls back to a pan/zoomable geographic coordinate projection when TOMTOM_API_KEY is unset
 * or initialization fails so pins and GPS remain usable.
 */
@Composable
fun TomTomMapView(
    centerLat: Double,
    centerLng: Double,
    pins: List<MapPinData> = emptyList(),
    selectedPinId: String? = null,
    userLocation: Pair<Double, Double>? = null,
    layerStyle: MapLayerStyle = MapLayerStyle.STANDARD,
    cameraRequestId: Int = 0,
    zoomRequestId: Int = 0,
    zoomDelta: Double = 0.0,
    isAmharic: Boolean = false,
    onPinClick: (String) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val keyConfigured = remember { isTomTomApiKeyConfigured() }
    var sdkReady by remember { mutableStateOf(TomTomSdk.isInitialized) }
    var sdkTimedOut by remember { mutableStateOf(false) }

    LaunchedEffect(keyConfigured) {
        if (!keyConfigured) return@LaunchedEffect
        if (TomTomSdk.isInitialized) {
            sdkReady = true
            return@LaunchedEffect
        }
        var elapsed = 0L
        while (!TomTomSdk.isInitialized && TomTomInitStatus.lastError == null && elapsed < 8_000L) {
            delay(200)
            elapsed += 200
        }
        sdkReady = TomTomSdk.isInitialized
        if (!sdkReady) {
            sdkTimedOut = true
            Log.w("TomTomMapView", "TomTom SDK not ready (error=${TomTomInitStatus.lastError})")
        }
    }

    if (keyConfigured && sdkReady) {
        TomTomMapContent(
            centerLat = centerLat,
            centerLng = centerLng,
            pins = pins,
            selectedPinId = selectedPinId,
            userLocation = userLocation,
            layerStyle = layerStyle,
            cameraRequestId = cameraRequestId,
            zoomRequestId = zoomRequestId,
            zoomDelta = zoomDelta,
            onPinClick = onPinClick,
            modifier = modifier
        )
    } else if (keyConfigured && !sdkTimedOut) {
        Box(
            modifier = modifier.background(Color(0xFFE8EEF5)),
            contentAlignment = Alignment.Center
        ) {
            CircularProgressIndicator(color = EthioGreen)
        }
    } else {
        InteractiveCoordinateMapFallback(
            centerLat = centerLat,
            centerLng = centerLng,
            pins = pins,
            selectedPinId = selectedPinId,
            userLocation = userLocation,
            layerStyle = layerStyle,
            cameraRequestId = cameraRequestId,
            zoomRequestId = zoomRequestId,
            zoomDelta = zoomDelta,
            isAmharic = isAmharic,
            keyMissing = !keyConfigured,
            onPinClick = onPinClick,
            modifier = modifier
        )
    }
}

@Composable
private fun TomTomMapContent(
    centerLat: Double,
    centerLng: Double,
    pins: List<MapPinData>,
    selectedPinId: String?,
    userLocation: Pair<Double, Double>?,
    layerStyle: MapLayerStyle,
    cameraRequestId: Int,
    zoomRequestId: Int,
    zoomDelta: Double,
    onPinClick: (String) -> Unit,
    modifier: Modifier
) {
    val context = LocalContext.current
    val hasLocPermission = remember(context, userLocation) { hasLocationPermission(context) }

    val initialCameraOptions = remember {
        InitialCameraOptions.LocationBased(
            position = GeoPoint(latitude = centerLat, longitude = centerLng),
            zoom = 12.2
        )
    }
    val mapDisplayInfrastructure = remember {
        MapDisplayInfrastructure(
            sdkContext = TomTomSdk.sdkContext
        ) {
            locationInfrastructure = MapLocationInfrastructure {
                locationProvider = TomTomSdk.locationProvider
            }
        }
    }
    // renderToTextureView = true avoids SurfaceView blank/clipping glitches in Compose & emulators
    val mapViewState = rememberMapViewState(
        initialCameraOptions = initialCameraOptions,
        renderToTextureView = true
    )
    var isMapReady by remember { mutableStateOf(false) }
    var appliedLayerStyle by remember { mutableStateOf(MapLayerStyle.STANDARD) }
    var isSatelliteLoaded by remember { mutableStateOf(false) }

    LaunchedEffect(isMapReady, cameraRequestId, centerLat, centerLng) {
        if (!isMapReady || cameraRequestId == 0) return@LaunchedEffect
        val targetZoom = if (selectedPinId != null) 14.0 else 13.5
        runCatching {
            mapViewState.cameraState.animateCamera(
                factory = { lookAt(GeoPoint(centerLat, centerLng), targetZoom) },
                animationDuration = 550.milliseconds
            )
        }.onFailure { err ->
            Log.w("TomTomMapView", "Camera animation failed", err)
        }
    }

    LaunchedEffect(isMapReady, zoomRequestId) {
        if (!isMapReady || zoomRequestId == 0 || zoomDelta == 0.0) return@LaunchedEffect
        runCatching {
            mapViewState.cameraState.animateCamera(
                factory = { if (zoomDelta > 0) zoomIn() else zoomOut() },
                animationDuration = 280.milliseconds
            )
        }.onFailure { err ->
            Log.w("TomTomMapView", "Zoom animation failed", err)
        }
    }

    // Only touch styleState when the user actually changes layers to avoid racing initial tile load.
    LaunchedEffect(isMapReady, layerStyle) {
        if (!isMapReady || layerStyle == appliedLayerStyle) return@LaunchedEffect
        runCatching {
            when (layerStyle) {
                MapLayerStyle.STANDARD -> {
                    if (isSatelliteLoaded) {
                        @Suppress("DEPRECATION")
                        mapViewState.styleState.loadStyle(StandardStyles.BROWSING)
                        isSatelliteLoaded = false
                    }
                    mapViewState.styleState.styleMode = StyleMode.MAIN
                }
                MapLayerStyle.DARK -> {
                    if (isSatelliteLoaded) {
                        @Suppress("DEPRECATION")
                        mapViewState.styleState.loadStyle(StandardStyles.BROWSING)
                        isSatelliteLoaded = false
                    }
                    mapViewState.styleState.styleMode = StyleMode.DARK
                }
                MapLayerStyle.SATELLITE -> {
                    @Suppress("DEPRECATION")
                    mapViewState.styleState.loadStyle(StandardStyles.SATELLITE)
                    mapViewState.styleState.styleMode = StyleMode.MAIN
                    isSatelliteLoaded = true
                }
            }
            appliedLayerStyle = layerStyle
        }.onFailure { err ->
            Log.w("TomTomMapView", "Style switch failed for $layerStyle", err)
        }
    }

    val userDotBitmap = remember { createUserLocationDotBitmap() }
    val userDotImage = remember(userDotBitmap) { ImageFactory.fromBitmap(userDotBitmap) }

    TomTomMap(
        state = mapViewState,
        infrastructure = mapDisplayInfrastructure,
        onMapReady = {
            isMapReady = true
            Log.d("TomTomMapView", "TomTomMap ready; plotting ${pins.size} pins")
        },
        modifier = modifier.testTag("tomtom_live_map")
    ) {
        if (hasLocPermission) {
            CurrentLocationMarker()
        }

        // Stable Marker-based risk halos (avoids restricted experimental Circle API)
        pins.forEach { pin ->
            key("halo_${pin.id}") {
                val isSelected = pin.id == selectedPinId
                val haloBitmap = remember(pin.id, pin.severity, isSelected) {
                    createHaloBitmap(pin.severity, isSelected)
                }
                val haloImage = remember(haloBitmap) { ImageFactory.fromBitmap(haloBitmap) }
                Marker(
                    data = MarkerData(geoPoint = GeoPoint(pin.lat, pin.lng)) {
                        tag = "halo_${pin.id}"
                    },
                    properties = MarkerProperties(pinImage = haloImage) {
                        placementAnchor = Offset(0.5f, 0.5f)
                    },
                    onClick = { onPinClick(pin.id) }
                )
            }
        }

        // Color-coded alert & hotspot pin markers keyed strictly by pin.id
        pins.forEach { pin ->
            key("pin_${pin.id}") {
                val isSelected = pin.id == selectedPinId
                val pinBitmap = remember(pin.id, pin.shortBadge, pin.severity, isSelected) {
                    createPinMarkerBitmap(
                        badgeText = pin.shortBadge,
                        severity = pin.severity,
                        isSelected = isSelected
                    )
                }
                val pinImage = remember(pinBitmap) { ImageFactory.fromBitmap(pinBitmap) }
                Marker(
                    data = MarkerData(geoPoint = GeoPoint(pin.lat, pin.lng)) {
                        tag = pin.id
                    },
                    properties = MarkerProperties(pinImage = pinImage) {
                        placementAnchor = Offset(0.5f, 1.0f)
                    },
                    onClick = { onPinClick(pin.id) }
                )
            }
        }

        // Explicit GPS blue-dot marker from FusedLocationProvider
        userLocation?.let { (lat, lng) ->
            key("user_gps_pin") {
                Marker(
                    data = MarkerData(geoPoint = GeoPoint(lat, lng)) {
                        tag = "user_gps_pin"
                    },
                    properties = MarkerProperties(pinImage = userDotImage) {
                        placementAnchor = Offset(0.5f, 0.5f)
                    }
                )
            }
        }
    }
}

@Composable
private fun InteractiveCoordinateMapFallback(
    centerLat: Double,
    centerLng: Double,
    pins: List<MapPinData>,
    selectedPinId: String?,
    userLocation: Pair<Double, Double>?,
    layerStyle: MapLayerStyle,
    cameraRequestId: Int,
    zoomRequestId: Int,
    zoomDelta: Double,
    isAmharic: Boolean,
    keyMissing: Boolean,
    onPinClick: (String) -> Unit,
    modifier: Modifier
) {
    val bgColor = when (layerStyle) {
        MapLayerStyle.STANDARD -> Color(0xFFEDF2F7)
        MapLayerStyle.DARK -> Color(0xFF141E28)
        MapLayerStyle.SATELLITE -> Color(0xFF1F2D24)
    }
    val gridColor = when (layerStyle) {
        MapLayerStyle.STANDARD -> Color(0xFFD5E0EC)
        MapLayerStyle.DARK -> Color(0xFF253445)
        MapLayerStyle.SATELLITE -> Color(0xFF314738)
    }
    val coordTextColor = when (layerStyle) {
        MapLayerStyle.STANDARD -> Color(0xFF475569)
        MapLayerStyle.DARK -> Color(0xFF94A3B8)
        MapLayerStyle.SATELLITE -> Color(0xFFB7C9BD)
    }

    var panOffset by remember { mutableStateOf(Offset.Zero) }
    var zoomScale by remember { mutableFloatStateOf(1f) }
    var anchorLat by remember { mutableStateOf(centerLat) }
    var anchorLng by remember { mutableStateOf(centerLng) }

    LaunchedEffect(cameraRequestId, centerLat, centerLng) {
        anchorLat = centerLat
        anchorLng = centerLng
        panOffset = Offset.Zero
        if (cameraRequestId > 0) zoomScale = maxOf(zoomScale, 1.25f)
    }

    LaunchedEffect(zoomRequestId) {
        if (zoomRequestId == 0 || zoomDelta == 0.0) return@LaunchedEffect
        val factor = if (zoomDelta > 0) 1.35f else 0.74f
        zoomScale = (zoomScale * factor).coerceIn(0.6f, 5.0f)
    }

    val spanDegrees = remember(pins, userLocation, anchorLat, anchorLng) {
        val allLats = pins.map { it.lat } + listOfNotNull(userLocation?.first, anchorLat)
        val allLngs = pins.map { it.lng } + listOfNotNull(userLocation?.second, anchorLng)
        val latSpan = ((allLats.maxOrNull() ?: anchorLat) - (allLats.minOrNull() ?: anchorLat)).coerceAtLeast(0.03)
        val lngSpan = ((allLngs.maxOrNull() ?: anchorLng) - (allLngs.minOrNull() ?: anchorLng)).coerceAtLeast(0.03)
        maxOf(latSpan, lngSpan) * 1.45
    }

    BoxWithConstraints(
        modifier = modifier
            .background(bgColor)
            .clip(RoundedCornerShape(0.dp))
            .pointerInput(Unit) {
                detectTransformGestures { _, pan, zoom, _ ->
                    zoomScale = (zoomScale * zoom).coerceIn(0.6f, 5.0f)
                    panOffset += pan
                }
            }
            .testTag("interactive_coordinate_map")
    ) {
        val density = LocalDensity.current
        val widthPx = with(density) { maxWidth.toPx() }
        val heightPx = with(density) { maxHeight.toPx() }
        val cosLat = cos(Math.toRadians(anchorLat)).coerceAtLeast(0.2)

        fun project(lat: Double, lng: Double): Offset {
            val scale = (minOf(widthPx, heightPx) / spanDegrees).toFloat() * zoomScale
            val x = widthPx / 2f + ((lng - anchorLng) * cosLat * scale).toFloat() + panOffset.x
            val y = heightPx / 2f - ((lat - anchorLat) * scale).toFloat() + panOffset.y
            return Offset(x, y)
        }

        Canvas(modifier = Modifier.fillMaxSize()) {
            val step = 0.01
            val startLat = ((anchorLat - spanDegrees) / step).roundToInt() * step
            val endLat = anchorLat + spanDegrees
            var lat = startLat
            while (lat <= endLat) {
                val y = project(lat, anchorLng).y
                if (y in -20f..(size.height + 20f)) {
                    drawLine(gridColor, Offset(0f, y), Offset(size.width, y), 1.dp.toPx())
                }
                lat += step
            }
            val startLng = ((anchorLng - spanDegrees) / step).roundToInt() * step
            val endLng = anchorLng + spanDegrees
            var lng = startLng
            while (lng <= endLng) {
                val x = project(anchorLat, lng).x
                if (x in -20f..(size.width + 20f)) {
                    drawLine(gridColor, Offset(x, 0f), Offset(x, size.height), 1.dp.toPx())
                }
                lng += step
            }

            pins.forEach { pin ->
                val pt = project(pin.lat, pin.lng)
                val isSelected = pin.id == selectedPinId
                val metersPerPx = (spanDegrees * 111_320.0) / (minOf(widthPx, heightPx).coerceAtLeast(1f) * zoomScale)
                val radiusPx = (pin.radiusMeters / metersPerPx).toFloat().coerceIn(14.dp.toPx(), 64.dp.toPx())
                val haloColor = severityComposeColor(pin.severity).copy(alpha = if (isSelected) 0.28f else 0.16f)
                drawCircle(color = haloColor, radius = radiusPx, center = pt)
                if (isSelected) {
                    drawCircle(
                        color = severityComposeColor(pin.severity).copy(alpha = 0.7f),
                        radius = radiusPx,
                        center = pt,
                        style = androidx.compose.ui.graphics.drawscope.Stroke(width = 2.dp.toPx())
                    )
                }
            }

            userLocation?.let { (uLat, uLng) ->
                val pt = project(uLat, uLng)
                drawCircle(Color(0x331976D2), radius = 22.dp.toPx(), center = pt)
            }
        }

        pins.forEach { pin ->
            key(pin.id) {
                val pt = project(pin.lat, pin.lng)
                if (pt.x in -60f..(widthPx + 60f) && pt.y in -60f..(heightPx + 60f)) {
                    val isSelected = pin.id == selectedPinId
                    val pinColor = severityComposeColor(pin.severity)
                    var chipSize by remember { mutableStateOf(IntSize.Zero) }
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = pinColor,
                        shadowElevation = if (isSelected) 6.dp else 2.dp,
                        border = if (isSelected) androidx.compose.foundation.BorderStroke(2.dp, Color.White) else null,
                        modifier = Modifier
                            .onSizeChanged { chipSize = it }
                            .offset {
                                IntOffset(
                                    x = (pt.x - chipSize.width / 2f).roundToInt(),
                                    y = (pt.y - chipSize.height / 2f).roundToInt()
                                )
                            }
                            .clickable { onPinClick(pin.id) }
                            .testTag("map_pin_${pin.id}")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = when (pin.severity) {
                                    MapPinSeverity.HIGH -> Icons.Default.Warning
                                    else -> Icons.Default.LocationOn
                                },
                                contentDescription = pin.label,
                                tint = Color.White,
                                modifier = Modifier.size(12.dp)
                            )
                            Spacer(modifier = Modifier.width(3.dp))
                            Text(
                                text = pin.shortBadge,
                                color = Color.White,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }

        userLocation?.let { (uLat, uLng) ->
            val pt = project(uLat, uLng)
            if (pt.x in -40f..(widthPx + 40f) && pt.y in -40f..(heightPx + 40f)) {
                Box(
                    modifier = Modifier
                        .offset {
                            IntOffset(
                                x = (pt.x - with(density) { 9.dp.toPx() }).roundToInt(),
                                y = (pt.y - with(density) { 9.dp.toPx() }).roundToInt()
                            )
                        }
                        .size(18.dp)
                        .shadow(4.dp, CircleShape)
                        .clip(CircleShape)
                        .background(Color(0xFF1976D2))
                        .border(2.5.dp, Color.White, CircleShape)
                        .testTag("map_user_gps_dot")
                )
            }
        }

        Surface(
            shape = RoundedCornerShape(10.dp),
            color = Color(0xCC0F172A),
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(10.dp)
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Info,
                    contentDescription = null,
                    tint = Color(0xFF93C5FD),
                    modifier = Modifier.size(13.dp)
                )
                Text(
                    text = if (keyMissing) {
                        if (isAmharic) "ቀጥታ ካርታ ለማሳየት TOMTOM_API_KEY ያስገቡ"
                        else "Set TOMTOM_API_KEY for live streets"
                    } else {
                        if (isAmharic) "ከመስመር ውጭ የካርታ እይታ"
                        else "Offline coordinate map view"
                    },
                    color = Color.White,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }

        Surface(
            shape = RoundedCornerShape(8.dp),
            color = bgColor.copy(alpha = 0.85f),
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(10.dp)
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Default.MyLocation, contentDescription = null, tint = coordTextColor, modifier = Modifier.size(10.dp))
                Spacer(modifier = Modifier.width(3.dp))
                Text(
                    text = "%.3f, %.3f".format(anchorLat, anchorLng),
                    color = coordTextColor,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Medium
                )
            }
        }
    }
}

private fun severityComposeColor(severity: MapPinSeverity): Color = when (severity) {
    MapPinSeverity.HIGH -> EthioRed
    MapPinSeverity.MEDIUM -> Color(0xFFD97706)
    MapPinSeverity.LOW -> EthioGreen
    MapPinSeverity.USER_REPORT -> Color(0xFF1D4ED8)
}

private fun severityStrokeColorInt(severity: MapPinSeverity): Int = when (severity) {
    MapPinSeverity.HIGH -> AndroidColor.parseColor("#BA1A1A")
    MapPinSeverity.MEDIUM -> AndroidColor.parseColor("#D97706")
    MapPinSeverity.LOW -> AndroidColor.parseColor("#006D23")
    MapPinSeverity.USER_REPORT -> AndroidColor.parseColor("#1D4ED8")
}

private fun createHaloBitmap(
    severity: MapPinSeverity,
    isSelected: Boolean
): Bitmap {
    val size = if (isSelected) 160 else 124
    val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    val c = size / 2f
    val radius = c - 6f
    val base = severityStrokeColorInt(severity)

    val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = AndroidColor.argb(
            if (isSelected) 76 else 44,
            AndroidColor.red(base),
            AndroidColor.green(base),
            AndroidColor.blue(base)
        )
        style = Paint.Style.FILL
    }
    val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = AndroidColor.argb(
            if (isSelected) 210 else 125,
            AndroidColor.red(base),
            AndroidColor.green(base),
            AndroidColor.blue(base)
        )
        style = Paint.Style.STROKE
        strokeWidth = if (isSelected) 4f else 2f
    }
    canvas.drawCircle(c, c, radius, fillPaint)
    canvas.drawCircle(c, c, radius, strokePaint)
    return bitmap
}

private fun createPinMarkerBitmap(
    badgeText: String,
    severity: MapPinSeverity,
    isSelected: Boolean
): Bitmap {
    val text = badgeText.take(10)
    val textSize = if (isSelected) 30f else 25f
    val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = AndroidColor.WHITE
        this.textSize = textSize
        typeface = Typeface.DEFAULT_BOLD
        textAlign = Paint.Align.CENTER
    }
    val textW = textPaint.measureText(text)
    val pillW = maxOf(68f, textW + 32f)
    val pillH = if (isSelected) 54f else 46f
    val tailH = 14f
    val pad = 8f

    val width = (pillW + pad * 2).roundToInt()
    val height = (pillH + tailH + pad * 2).roundToInt()
    val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)

    val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = severityStrokeColorInt(severity)
        style = Paint.Style.FILL
    }
    val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = AndroidColor.WHITE
        style = Paint.Style.STROKE
        strokeWidth = if (isSelected) 5f else 3f
    }

    val pillRect = RectF(pad, pad, pad + pillW, pad + pillH)
    val radius = pillH / 2f
    val cx = width / 2f
    val tailPath = Path().apply {
        moveTo(cx - 10f, pillRect.bottom - 2f)
        lineTo(cx, pillRect.bottom + tailH)
        lineTo(cx + 10f, pillRect.bottom - 2f)
        close()
    }

    canvas.drawPath(tailPath, fillPaint)
    canvas.drawRoundRect(pillRect, radius, radius, fillPaint)
    canvas.drawRoundRect(pillRect, radius, radius, borderPaint)

    val textY = pillRect.centerY() - (textPaint.descent() + textPaint.ascent()) / 2f
    canvas.drawText(text, cx, textY, textPaint)
    return bitmap
}

private fun createUserLocationDotBitmap(): Bitmap {
    val size = 64
    val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    val c = size / 2f
    val haloPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = AndroidColor.argb(56, 25, 118, 210) }
    val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = AndroidColor.WHITE }
    val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = AndroidColor.parseColor("#1976D2") }
    canvas.drawCircle(c, c, 28f, haloPaint)
    canvas.drawCircle(c, c, 18f, ringPaint)
    canvas.drawCircle(c, c, 13f, dotPaint)
    return bitmap
}