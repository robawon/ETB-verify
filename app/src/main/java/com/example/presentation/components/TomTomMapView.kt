package com.example.presentation.components

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color as AndroidColor
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.drawable.BitmapDrawable
import android.view.MotionEvent
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.BuildConfig
import org.osmdroid.config.Configuration
import org.osmdroid.tileprovider.tilesource.TileSourceFactory
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.CustomZoomButtonsController
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.Marker
import org.osmdroid.views.overlay.Polygon
import java.io.File
import kotlin.math.roundToInt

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

/** Shared diagnostic status kept for compatibility with existing callers. */
object TomTomInitStatus {
    @Volatile
    var lastError: String? = null
}

/**
 * Checks whether a valid TOMTOM_API_KEY was supplied in BuildConfig.
 */
fun isTomTomApiKeyConfigured(): Boolean {
    val key = BuildConfig.TOMTOM_API_KEY.trim()
    return key.isNotEmpty() &&
        key != "YOUR_TOMTOM_API_KEY" &&
        key != "REPLACE_WITH_TOMTOM_API_KEY" &&
        key != "MY_TOMTOM_API_KEY"
}

/**
 * Real interactive street map backed by OpenStreetMap (osmdroid) — works immediately with no API
 * key required, supports pinch-to-zoom, panning, dark-mode map tinting, clickable hotspot badges,
 * risk radius halos, and live user GPS marker.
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
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val currentOnPinClick by rememberUpdatedState(onPinClick)

    remember(context) {
        configureOsmdroid(context.applicationContext)
        true
    }

    var mapViewRef by remember { mutableStateOf<MapView?>(null) }
    var isReleased by remember { mutableStateOf(false) }
    var lastLayerStyle by remember { mutableStateOf<MapLayerStyle?>(null) }
    var lastCameraRequestId by remember { mutableStateOf(0) }
    var lastZoomRequestId by remember { mutableStateOf(0) }
    var lastOverlayKey by remember { mutableStateOf<Any?>(null) }

    DisposableEffect(lifecycleOwner, mapViewRef) {
        val map = mapViewRef
        val observer = LifecycleEventObserver { _, event ->
            if (isReleased) return@LifecycleEventObserver
            when (event) {
                Lifecycle.Event.ON_RESUME -> map?.onResume()
                Lifecycle.Event.ON_PAUSE -> map?.onPause()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            // Only remove observer and pause here — never call onDetach() outside AndroidView.onRelease.
            lifecycleOwner.lifecycle.removeObserver(observer)
            if (!isReleased) {
                map?.onPause()
            }
        }
    }

    AndroidView(
        factory = { ctx ->
            isReleased = false
            lastLayerStyle = null
            lastCameraRequestId = 0
            lastZoomRequestId = 0
            lastOverlayKey = null
            MapView(ctx).apply {
                setTileSource(
                    if (layerStyle == MapLayerStyle.SATELLITE) TileSourceFactory.OpenTopo
                    else TileSourceFactory.MAPNIK
                )
                setMultiTouchControls(true)
                zoomController.setVisibility(CustomZoomButtonsController.Visibility.NEVER)
                minZoomLevel = 4.0
                maxZoomLevel = 19.0
                isTilesScaledToDpi = true
                controller.setZoom(13.2)
                controller.setCenter(GeoPoint(centerLat, centerLng))
                overlayManager.tilesOverlay.setColorFilter(
                    if (layerStyle == MapLayerStyle.DARK) createDarkMapColorFilter() else null
                )

                // Let the user pan/pinch the map smoothly inside LazyColumn without vertical scroll hijacking.
                setOnTouchListener { view, event ->
                    when (event.actionMasked) {
                        MotionEvent.ACTION_DOWN,
                        MotionEvent.ACTION_MOVE,
                        MotionEvent.ACTION_POINTER_DOWN -> {
                            view.parent?.requestDisallowInterceptTouchEvent(true)
                        }
                        MotionEvent.ACTION_UP,
                        MotionEvent.ACTION_CANCEL -> {
                            view.parent?.requestDisallowInterceptTouchEvent(false)
                        }
                    }
                    false
                }

                onResume()
                mapViewRef = this
            }
        },
        update = { map ->
            if (isReleased) return@AndroidView

            if (lastLayerStyle != layerStyle) {
                lastLayerStyle = layerStyle
                val targetSource = when (layerStyle) {
                    MapLayerStyle.SATELLITE -> TileSourceFactory.OpenTopo
                    else -> TileSourceFactory.MAPNIK
                }
                if (map.tileProvider.tileSource.name() != targetSource.name()) {
                    map.setTileSource(targetSource)
                }
                map.overlayManager.tilesOverlay.setColorFilter(
                    if (layerStyle == MapLayerStyle.DARK) createDarkMapColorFilter() else null
                )
                map.invalidate()
            }

            if (cameraRequestId != 0 && cameraRequestId != lastCameraRequestId) {
                lastCameraRequestId = cameraRequestId
                map.controller.animateTo(GeoPoint(centerLat, centerLng), 14.5, 450L)
            }

            if (zoomRequestId != 0 && zoomRequestId != lastZoomRequestId && zoomDelta != 0.0) {
                lastZoomRequestId = zoomRequestId
                val targetZoom = (map.zoomLevelDouble + zoomDelta).coerceIn(4.0, 19.0)
                map.controller.animateTo(map.mapCenter, targetZoom, 250L)
            }

            val overlayKey = Triple(pins, selectedPinId, userLocation)
            if (lastOverlayKey != overlayKey) {
                lastOverlayKey = overlayKey
                map.overlays.clear()

                pins.forEach { pin ->
                    val point = GeoPoint(pin.lat, pin.lng)
                    val isSelected = pin.id == selectedPinId
                    val baseColor = severityStrokeColorInt(pin.severity)

                    // Use no-arg Polygon() so osmdroid never touches MapViewRepository InfoWindow cache.
                    val halo = Polygon().apply {
                        points = Polygon.pointsAsCircle(point, pin.radiusMeters.coerceAtLeast(180.0))
                        fillPaint.color = AndroidColor.argb(
                            if (isSelected) 72 else 40,
                            AndroidColor.red(baseColor),
                            AndroidColor.green(baseColor),
                            AndroidColor.blue(baseColor)
                        )
                        outlinePaint.color = AndroidColor.argb(
                            if (isSelected) 220 else 130,
                            AndroidColor.red(baseColor),
                            AndroidColor.green(baseColor),
                            AndroidColor.blue(baseColor)
                        )
                        outlinePaint.strokeWidth = if (isSelected) 4.5f else 2f
                        infoWindow = null
                        setOnClickListener { _, _, _ ->
                            currentOnPinClick(pin.id)
                            true
                        }
                    }
                    map.overlays.add(halo)
                }

                pins.forEach { pin ->
                    val point = GeoPoint(pin.lat, pin.lng)
                    val isSelected = pin.id == selectedPinId
                    val markerBitmap = createPinMarkerBitmap(
                        badgeText = pin.shortBadge,
                        severity = pin.severity,
                        isSelected = isSelected
                    )
                    try {
                        val marker = Marker(map).apply {
                            position = point
                            title = pin.label
                            icon = BitmapDrawable(context.resources, markerBitmap)
                            setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM)
                            infoWindow = null
                            setOnMarkerClickListener { _, _ ->
                                currentOnPinClick(pin.id)
                                true
                            }
                        }
                        map.overlays.add(marker)
                    } catch (_: NullPointerException) {
                        // Ignore if osmdroid detached mid-frame during navigation teardown.
                    }
                }

                userLocation?.let { (uLat, uLng) ->
                    try {
                        val gpsMarker = Marker(map).apply {
                            position = GeoPoint(uLat, uLng)
                            title = if (isAmharic) "የእርስዎ አካባቢ" else "Your location"
                            icon = BitmapDrawable(context.resources, createUserLocationDotBitmap())
                            setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER)
                            infoWindow = null
                        }
                        map.overlays.add(gpsMarker)
                    } catch (_: NullPointerException) {
                        // Ignore if osmdroid detached mid-frame during navigation teardown.
                    }
                }

                map.invalidate()
            }
        },
        onRelease = { map ->
            isReleased = true
            mapViewRef = null
            map.overlays.clear()
            map.onPause()
            map.onDetach()
        },
        modifier = modifier
            .fillMaxSize()
            .testTag("real_osm_map_view")
    )
}

/**
 * Configures osmdroid tile cache directories and a compliant app User-Agent for OpenStreetMap.
 */
private fun configureOsmdroid(appContext: Context) {
    val config = Configuration.getInstance()
    config.userAgentValue = appContext.packageName
    val basePath = File(appContext.cacheDir, "osmdroid")
    val tileCache = File(basePath, "tiles")
    if (!tileCache.exists()) {
        tileCache.mkdirs()
    }
    config.osmdroidBasePath = basePath
    config.osmdroidTileCache = tileCache
}

/**
 * Builds a muted dark-slate color inversion matrix so standard OpenStreetMap tiles match dark theme.
 */
private fun createDarkMapColorFilter(): ColorMatrixColorFilter {
    val invert = floatArrayOf(
        -0.88f, 0f, 0f, 0f, 232f,
        0f, -0.86f, 0f, 0f, 235f,
        0f, 0f, -0.80f, 0f, 240f,
        0f, 0f, 0f, 1f, 0f
    )
    val matrix = ColorMatrix(invert)
    val desaturate = ColorMatrix().apply { setSaturation(0.35f) }
    matrix.postConcat(desaturate)
    return ColorMatrixColorFilter(matrix)
}

/**
 * Maps pin severity levels to cohesive Android integer colors for halos and markers.
 */
private fun severityStrokeColorInt(severity: MapPinSeverity): Int = when (severity) {
    MapPinSeverity.HIGH -> AndroidColor.parseColor("#DC2626")
    MapPinSeverity.MEDIUM -> AndroidColor.parseColor("#D97706")
    MapPinSeverity.LOW -> AndroidColor.parseColor("#16A34A")
    MapPinSeverity.USER_REPORT -> AndroidColor.parseColor("#2563EB")
}

/**
 * Renders a crisp pill-shaped map marker bitmap with a pointer tail and white outline.
 */
private fun createPinMarkerBitmap(
    badgeText: String,
    severity: MapPinSeverity,
    isSelected: Boolean
): Bitmap {
    val text = badgeText.take(22)
    val textSize = if (isSelected) 30f else 25f
    val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = AndroidColor.WHITE
        this.textSize = textSize
        typeface = Typeface.DEFAULT_BOLD
        textAlign = Paint.Align.CENTER
    }
    val textW = textPaint.measureText(text)
    val pillW = maxOf(88f, textW + 40f)
    val pillH = if (isSelected) 58f else 50f
    val tailH = 16f
    val pad = 10f

    val width = (pillW + pad * 2).roundToInt()
    val height = (pillH + tailH + pad * 2).roundToInt()
    val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)

    val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = AndroidColor.argb(95, 0, 0, 0)
        style = Paint.Style.FILL
    }
    val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = severityStrokeColorInt(severity)
        style = Paint.Style.FILL
    }
    val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = AndroidColor.WHITE
        style = Paint.Style.STROKE
        strokeWidth = if (isSelected) 5f else 3.2f
    }

    val pillRect = RectF(pad, pad, pad + pillW, pad + pillH)
    val radius = pillH / 2f
    val cx = width / 2f
    val tailPath = Path().apply {
        moveTo(cx - 11f, pillRect.bottom - 2f)
        lineTo(cx, pillRect.bottom + tailH)
        lineTo(cx + 11f, pillRect.bottom - 2f)
        close()
    }

    canvas.drawRoundRect(
        RectF(pillRect.left, pillRect.top + 3f, pillRect.right, pillRect.bottom + 3f),
        radius,
        radius,
        shadowPaint
    )
    canvas.drawPath(tailPath, fillPaint)
    canvas.drawRoundRect(pillRect, radius, radius, fillPaint)
    canvas.drawRoundRect(pillRect, radius, radius, borderPaint)

    val textY = pillRect.centerY() - (textPaint.descent() + textPaint.ascent()) / 2f
    canvas.drawText(text, cx, textY, textPaint)
    return bitmap
}

/**
 * Renders the user's current GPS position as a crisp blue dot with white halo ring.
 */
private fun createUserLocationDotBitmap(): Bitmap {
    val size = 68
    val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    val c = size / 2f
    val haloPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = AndroidColor.argb(66, 37, 99, 235) }
    val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = AndroidColor.WHITE }
    val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = AndroidColor.parseColor("#2563EB") }
    canvas.drawCircle(c, c, 30f, haloPaint)
    canvas.drawCircle(c, c, 18f, ringPaint)
    canvas.drawCircle(c, c, 13f, dotPaint)
    return bitmap
}