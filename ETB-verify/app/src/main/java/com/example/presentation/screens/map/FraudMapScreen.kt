package com.example.presentation.screens.map

import android.content.Intent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.firebase.AlertSeverity
import com.example.data.firebase.CityAlert
import com.example.data.firebase.FirebaseBackendRepository
import com.example.data.local.IncidentReportEntity
import com.example.data.repository.IntelligenceRepository
import com.example.domain.model.HotspotZone
import com.example.domain.model.RiskLevel
import com.example.presentation.components.BottomShieldNavigation
import com.example.presentation.components.DemoBadge
import com.example.presentation.components.LocationPermissionStatus
import com.example.presentation.components.MapLayerStyle
import com.example.presentation.components.MapPinData
import com.example.presentation.components.MapPinSeverity
import com.example.presentation.components.PermissionNotice
import com.example.presentation.components.TomTomMapView
import com.example.presentation.components.TopShieldBar
import com.example.presentation.components.getCurrentLatLng
import com.example.presentation.components.hasLocationPermission
import com.example.presentation.components.openAppSettings
import com.example.presentation.components.rememberLocationPermissionRequester
import com.example.presentation.localization.LocalAppLanguage
import com.example.ui.theme.*
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FraudMapScreen(
    intelRepo: IntelligenceRepository,
    localIncidents: List<IncidentReportEntity> = emptyList(),
    onNavigateToHome: () -> Unit,
    onNavigateToScan: () -> Unit,
    onNavigateToAlerts: () -> Unit,
    onNavigateToIntel: () -> Unit,
    onReportIncidentClick: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val langManager = LocalAppLanguage.current
    val isAm = langManager.isAmharic()

    val demoHotspots = remember { intelRepo.getHotspots() }

    // Live public city alerts from Firestore (gracefully empty when offline or unconfigured)
    val cityAlerts by remember(context) {
        runCatching { FirebaseBackendRepository(context).observeCityAlerts() }
            .getOrNull()
            ?.catch { emit(emptyList()) }
            ?: kotlinx.coroutines.flow.flowOf(emptyList())
    }.collectAsState(initial = emptyList())

    var selectedFilter by remember { mutableStateOf("All Alerts") }
    var searchQuery by remember { mutableStateOf("") }
    var selectedPinId by remember { mutableStateOf<String?>(demoHotspots.firstOrNull()?.id) }
    var evidenceHotspot by remember { mutableStateOf<HotspotZone?>(null) }
    var evidenceIncident by remember { mutableStateOf<IncidentReportEntity?>(null) }
    var layerStyle by remember { mutableStateOf(MapLayerStyle.STANDARD) }
    var isMapExpanded by remember { mutableStateOf(false) }
    var zoomRequestId by remember { mutableIntStateOf(0) }
    var zoomDelta by remember { mutableDoubleStateOf(0.0) }

    // Camera target state
    var myLocation by remember { mutableStateOf<Pair<Double, Double>?>(null) }
    var cameraCenter by remember { mutableStateOf(9.0200 to 38.7550) }
    var cameraRequestId by remember { mutableIntStateOf(0) }
    var locationProblem by remember { mutableStateOf<String?>(null) }
    var locationPermanentlyDenied by remember { mutableStateOf(false) }
    var isLocating by remember { mutableStateOf(false) }

    fun focusCamera(lat: Double, lng: Double) {
        cameraCenter = lat to lng
        cameraRequestId++
    }

    fun locateMe() {
        scope.launch {
            isLocating = true
            val result = withTimeoutOrNull(10_000) { getCurrentLatLng(context) }
            isLocating = false
            if (result != null) {
                myLocation = result
                locationProblem = null
                locationPermanentlyDenied = false
                focusCamera(result.first, result.second)
            } else {
                locationProblem = if (isAm) {
                    "አካባቢዎን ማግኘት አልተቻለም። አካባቢ (GPS) መብራቱን ያረጋግጡ።"
                } else {
                    "Couldn't get your location. Make sure location (GPS) is turned on."
                }
            }
        }
    }

    val deniedMessage = if (isAm) {
        "አካባቢ ፈቃድ አልተሰጠም። ኢቲቢ ቬሪፋይ የተጠረጠረ ብር የተገኘበትን ቦታ ለማሳየት አካባቢዎን ይጠቀማል።"
    } else {
        "Location access was denied. ETB verify uses your location to center the fraud map around you."
    }

    val requestLocation = rememberLocationPermissionRequester { status ->
        when (status) {
            LocationPermissionStatus.GRANTED -> locateMe()
            LocationPermissionStatus.DENIED -> {
                locationPermanentlyDenied = false
                locationProblem = deniedMessage
            }
            LocationPermissionStatus.PERMANENTLY_DENIED -> {
                locationPermanentlyDenied = true
                locationProblem = deniedMessage
            }
        }
    }

    // Automatically plot user GPS if permission was already granted
    LaunchedEffect(Unit) {
        if (hasLocationPermission(context)) {
            withTimeoutOrNull(6_000) { getCurrentLatLng(context) }?.let { loc ->
                myLocation = loc
            }
        }
    }

    val nowMs = remember { System.currentTimeMillis() }
    val dayAgoMs = nowMs - 86_400_000L

    val filteredHotspots = remember(demoHotspots, selectedFilter, searchQuery) {
        demoHotspots.filter { h ->
            val matchesQuery = searchQuery.isBlank() ||
                h.nameEn.contains(searchQuery, ignoreCase = true) ||
                h.nameAm.contains(searchQuery, ignoreCase = true) ||
                h.subCity.contains(searchQuery, ignoreCase = true) ||
                h.batchDescription.contains(searchQuery, ignoreCase = true)
            val matchesFilter = when (selectedFilter) {
                "200 ETB Only" -> h.batchDescription.contains("200", ignoreCase = true)
                "Last 24 Hours" -> h.timeAgo.contains("min", ignoreCase = true) ||
                    h.timeAgo.contains("hour", ignoreCase = true) ||
                    h.timeAgo.contains("24h", ignoreCase = true)
                "My Reports" -> false
                else -> true
            }
            matchesQuery && matchesFilter
        }
    }

    val filteredIncidents = remember(localIncidents, selectedFilter, searchQuery) {
        localIncidents.filter { inc ->
            val matchesQuery = searchQuery.isBlank() ||
                inc.subCity.contains(searchQuery, ignoreCase = true) ||
                inc.serialNumber.contains(searchQuery, ignoreCase = true) ||
                inc.notes.contains(searchQuery, ignoreCase = true)
            val matchesFilter = when (selectedFilter) {
                "200 ETB Only" -> inc.denomination == 200
                "Last 24 Hours" -> inc.timestamp >= dayAgoMs
                "My Reports" -> true
                else -> true
            }
            matchesQuery && matchesFilter
        }
    }

    // Build real pins list from filtered incidents + community hotspots
    val mapPins = remember(filteredHotspots, filteredIncidents, isAm) {
        val incidentPins = filteredIncidents.map { inc ->
            val pinId = "inc_${inc.id}"
            MapPinData(
                id = pinId,
                label = "${inc.denomination} ETB • ${inc.subCity.ifBlank { "My Report" }}",
                shortBadge = "${inc.denomination}B",
                lat = inc.latitude,
                lng = inc.longitude,
                severity = MapPinSeverity.USER_REPORT,
                radiusMeters = 280.0
            )
        }
        val hotspotPins = filteredHotspots.map { h ->
            val sev = when (h.risk) {
                RiskLevel.HIGH -> MapPinSeverity.HIGH
                RiskLevel.MEDIUM -> MapPinSeverity.MEDIUM
                RiskLevel.LOW -> MapPinSeverity.LOW
            }
            val badge = if (h.reportsCount > 0) "${h.reportsCount}x" else "OK"
            MapPinData(
                id = h.id,
                label = if (isAm) h.nameAm else h.nameEn,
                shortBadge = badge,
                lat = h.lat,
                lng = h.lng,
                severity = sev,
                radiusMeters = when (h.risk) {
                    RiskLevel.HIGH -> 500.0
                    RiskLevel.MEDIUM -> 380.0
                    RiskLevel.LOW -> 280.0
                }
            )
        }
        incidentPins + hotspotPins
    }

    fun shareAlertMessage(title: String, detail: String) {
        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(
                Intent.EXTRA_SUBJECT,
                if (isAm) "የ ETB verify የማጭበርበር ማስጠንቀቂያ" else "ETB verify Counterfeit Alert"
            )
            putExtra(
                Intent.EXTRA_TEXT,
                if (isAm) {
                    "ማስጠንቀቂያ — $title\n$detail\nበ ETB verify ይመርምሩ።"
                } else {
                    "Alert — $title\n$detail\nVerify suspicious notes with ETB verify."
                }
            )
        }
        context.startActivity(
            Intent.createChooser(
                shareIntent,
                if (isAm) "ማስጠንቀቂያ አጋራ" else "Share Alert"
            )
        )
    }

    Scaffold(
        topBar = {
            TopShieldBar(
                title = if (isAm) "የማጭበርበር ካርታ" else "Fraud Map",
                subtitle = if (isAm) "የአካባቢ ማስጠንቀቂያዎች እና GPS" else "Interactive Alerts & GPS Map"
            )
        },
        bottomBar = {
            BottomShieldNavigation(
                currentRoute = "fraud_map",
                onNavigate = { route ->
                    when (route) {
                        "home" -> onNavigateToHome()
                        "scanner" -> onNavigateToScan()
                        "alerts" -> onNavigateToAlerts()
                        "intelligence" -> onNavigateToIntel()
                    }
                }
            )
        },
        containerColor = MaterialTheme.colorScheme.surface
    ) { paddingValues ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
                .testTag("fraud_map_content")
        ) {
            // Compact Search Bar & Filter Chips (always accessible above the map)
            Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (isAm) "የአደጋ ካርታ" else "Community Alert Map",
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp
                    )
                    if (cityAlerts.isNotEmpty() || localIncidents.isNotEmpty()) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = Color(0xFFE8F5E9)
                        ) {
                            Text(
                                text = if (isAm) "ቀጥታ + ናሙና" else "Live + Demo",
                                color = EthioGreen,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                    } else {
                        DemoBadge()
                    }
                }

                Spacer(modifier = Modifier.height(6.dp))

                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = {
                        Text(
                            if (isAm) "ቦታ ወይም ተከታታይ ቁጥር ይፈልጉ..."
                            else "Search area, sub-city, or serial..."
                        )
                    },
                    singleLine = true,
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = EthioGreen) },
                    trailingIcon = {
                        if (searchQuery.isNotEmpty()) {
                            IconButton(onClick = { searchQuery = "" }) {
                                Icon(
                                    Icons.Default.Close,
                                    contentDescription = if (isAm) "አጽዳ" else "Clear search"
                                )
                            }
                        }
                    },
                    shape = RoundedCornerShape(14.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = SurfaceContainerLowest,
                        unfocusedContainerColor = SurfaceContainerLowest,
                        focusedBorderColor = EthioGreen
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("map_search_field")
                )

                Spacer(modifier = Modifier.height(6.dp))

                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf("All Alerts", "200 ETB Only", "Last 24 Hours", "My Reports").forEach { filter ->
                        val isSel = selectedFilter == filter
                        val label = when {
                            !isAm -> filter
                            filter == "All Alerts" -> "ሁሉም"
                            filter == "200 ETB Only" -> "200 ብር ብቻ"
                            filter == "Last 24 Hours" -> "ያለፉት 24 ሰዓት"
                            else -> "የእኔ ሪፖርቶች"
                        }
                        FilterChip(
                            selected = isSel,
                            onClick = { selectedFilter = filter },
                            label = {
                                Text(
                                    text = label,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = EthioGreen,
                                selectedLabelColor = Color.White
                            ),
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("map_filter_${filter.lowercase().replace(' ', '_')}")
                        )
                    }
                }
            }

            // Dedicated non-scrolling interactive map pane (pan/pinch/zoom never fights list scroll)
            Box(
                modifier = (if (isMapExpanded) Modifier.weight(1f) else Modifier.height(290.dp))
                    .fillMaxWidth()
                    .testTag("interactive_fraud_map")
            ) {
                TomTomMapView(
                    centerLat = cameraCenter.first,
                    centerLng = cameraCenter.second,
                    pins = mapPins,
                    selectedPinId = selectedPinId,
                    userLocation = myLocation,
                    layerStyle = layerStyle,
                    cameraRequestId = cameraRequestId,
                    zoomRequestId = zoomRequestId,
                    zoomDelta = zoomDelta,
                    isAmharic = isAm,
                    onPinClick = { pinId ->
                        selectedPinId = pinId
                        mapPins.firstOrNull { it.id == pinId }?.let { pin ->
                            focusCamera(pin.lat, pin.lng)
                        }
                    },
                    modifier = Modifier.fillMaxSize()
                )

                // Floating Controls on Right Side (Expand, Layers, Zoom +/-, My Location)
                Column(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    SmallFloatingActionButton(
                        onClick = { isMapExpanded = !isMapExpanded },
                        containerColor = SurfaceContainerLowest,
                        contentColor = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("map_expand_button")
                    ) {
                        Icon(
                            imageVector = if (isMapExpanded) Icons.Default.FullscreenExit else Icons.Default.Fullscreen,
                            contentDescription = if (isMapExpanded) "Collapse map" else "Expand map",
                            modifier = Modifier.size(20.dp)
                        )
                    }

                    SmallFloatingActionButton(
                        onClick = {
                            layerStyle = when (layerStyle) {
                                MapLayerStyle.STANDARD -> MapLayerStyle.DARK
                                MapLayerStyle.DARK -> MapLayerStyle.SATELLITE
                                MapLayerStyle.SATELLITE -> MapLayerStyle.STANDARD
                            }
                        },
                        containerColor = SurfaceContainerLowest,
                        contentColor = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("map_layers_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Layers,
                            contentDescription = if (isAm) "የካርታ ቅርጽ ቀይር" else "Switch map layer (${layerStyle.name.lowercase()})",
                            modifier = Modifier.size(20.dp)
                        )
                    }

                    SmallFloatingActionButton(
                        onClick = {
                            if (!isLocating) {
                                if (hasLocationPermission(context)) locateMe() else requestLocation()
                            }
                        },
                        containerColor = if (myLocation != null) Color(0xFFE3F2FD) else SurfaceContainerLowest,
                        contentColor = if (myLocation != null) Color(0xFF1976D2) else MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("map_my_location_button")
                    ) {
                        if (isLocating) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp,
                                color = Color(0xFF1976D2)
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Default.MyLocation,
                                contentDescription = if (isAm) "የእኔ አካባቢ" else "My Location",
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }

                    SmallFloatingActionButton(
                        onClick = {
                            zoomDelta = 1.0
                            zoomRequestId++
                        },
                        containerColor = SurfaceContainerLowest,
                        contentColor = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("map_zoom_in_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Add,
                            contentDescription = if (isAm) "አቅርብ" else "Zoom in",
                            modifier = Modifier.size(20.dp)
                        )
                    }

                    SmallFloatingActionButton(
                        onClick = {
                            zoomDelta = -1.0
                            zoomRequestId++
                        },
                        containerColor = SurfaceContainerLowest,
                        contentColor = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("map_zoom_out_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Remove,
                            contentDescription = if (isAm) "አርቅ" else "Zoom out",
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }

                // Active Layer Pill + Severity Legend at bottom-right
                Row(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(end = 10.dp, bottom = 36.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = SurfaceContainerLowest.copy(alpha = 0.94f),
                        shadowElevation = 2.dp
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 5.dp),
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(modifier = Modifier.size(7.dp).clip(CircleShape).background(EthioRed))
                            Box(modifier = Modifier.size(7.dp).clip(CircleShape).background(Color(0xFFD97706)))
                            Box(modifier = Modifier.size(7.dp).clip(CircleShape).background(EthioGreen))
                            Box(modifier = Modifier.size(7.dp).clip(CircleShape).background(Color(0xFF1D4ED8)))
                        }
                    }
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = SurfaceContainerLowest.copy(alpha = 0.92f),
                        shadowElevation = 2.dp
                    ) {
                        Text(
                            text = when (layerStyle) {
                                MapLayerStyle.STANDARD -> if (isAm) "መደበኛ" else "Standard"
                                MapLayerStyle.DARK -> if (isAm) "ጨለማ" else "Dark"
                                MapLayerStyle.SATELLITE -> if (isAm) "ሳተላይት" else "Satellite"
                            },
                            fontSize = 10.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                }

                // Floating Action Button: REPORT INCIDENT
                Button(
                    onClick = onReportIncidentClick,
                    colors = ButtonDefaults.buttonColors(containerColor = EthioRed),
                    shape = RoundedCornerShape(22.dp),
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(14.dp)
                        .heightIn(min = 48.dp)
                        .testTag("map_report_incident_fab")
                ) {
                    Icon(Icons.Default.AddAlert, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = if (isAm) "ሪፖርት አድርግ" else "REPORT INCIDENT",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                    )
                }
            }

            if (!isMapExpanded) {
                LazyColumn(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .testTag("fraud_map_feed_list")
                ) {

            // Location status / permission notice
            if (isLocating || myLocation != null || locationProblem != null) {
                item {
                    Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                        if (isLocating) {
                            Text(
                                text = if (isAm) "አካባቢዎን በማግኘት ላይ…" else "Finding your location…",
                                fontSize = 12.sp
                            )
                        }
                        myLocation?.let { (lat, lng) ->
                            Text(
                                text = (if (isAm) "የእርስዎ GPS አካባቢ: " else "Your GPS location: ") +
                                    "%.5f, %.5f".format(lat, lng),
                                color = Color(0xFF1976D2),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        locationProblem?.let { problem ->
                            Spacer(modifier = Modifier.height(6.dp))
                            PermissionNotice(
                                title = if (isAm) "አካባቢ ያስፈልጋል" else "Location access needed",
                                message = problem,
                                buttonText = if (locationPermanentlyDenied) {
                                    if (isAm) "ቅንብሮችን ክፈት" else "Open Settings"
                                } else {
                                    if (isAm) "ድጋሚ ሞክር" else "Try again"
                                },
                                onButtonClick = {
                                    when {
                                        locationPermanentlyDenied -> openAppSettings(context)
                                        hasLocationPermission(context) -> locateMe()
                                        else -> requestLocation()
                                    }
                                },
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                }
            }

            // Live Firestore City Alerts section (shown only when real backend alerts exist)
            if (cityAlerts.isNotEmpty()) {
                item {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (isAm) "ቀጥታ የከተማ ማስጠንቀቂያዎች" else "Live City Alerts",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                        )
                        Surface(color = Color(0xFFFFEBEE), shape = RoundedCornerShape(10.dp)) {
                            Text(
                                text = "${cityAlerts.size} Live",
                                color = EthioRed,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                    }
                }
                items(cityAlerts, key = { "live_${it.id}" }) { alert ->
                    LiveCityAlertCard(alert = alert, onShare = { shareAlertMessage(alert.title, alert.message) })
                }
            }

            // Nearby Incident Feed Header
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.LocationOn, contentDescription = null, tint = EthioGreen, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (isAm) "የካርታ ፒኖች እና ሪፖርቶች" else "Pinned Reports & Hotspots",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                        )
                    }
                    Surface(
                        color = Color(0xFFE8F5E9),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text(
                            "${mapPins.size} ${if (isAm) "ፒኖች" else "Pinned"}",
                            color = EthioGreen,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }
            }

            // User-submitted real local incident pins
            items(filteredIncidents, key = { "inc_${it.id}" }) { inc ->
                val pinId = "inc_${inc.id}"
                val isSelected = selectedPinId == pinId
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = SurfaceContainerLowest,
                    border = BorderStroke(
                        width = if (isSelected) 2.dp else 1.dp,
                        color = if (isSelected) Color(0xFF1D4ED8) else MaterialTheme.colorScheme.surfaceContainerHighest
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 6.dp)
                        .clickable {
                            selectedPinId = pinId
                            focusCamera(inc.latitude, inc.longitude)
                        }
                        .testTag("incident_item_${inc.id}")
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Surface(color = Color(0xFFEFF6FF), shape = RoundedCornerShape(8.dp)) {
                                Text(
                                    text = "${if (isAm) "የእርስዎ ሪፖርት" else "YOUR REPORT"} • ${inc.denomination} ETB",
                                    color = Color(0xFF1D4ED8),
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                            Text(
                                text = inc.riskLevel,
                                color = MaterialTheme.colorScheme.outline,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = inc.subCity.ifBlank { if (isAm) "የተመዘገበ ቦታ" else "Recorded Location" },
                            fontWeight = FontWeight.Bold,
                            fontSize = 14.sp
                        )
                        if (inc.serialNumber.isNotBlank()) {
                            Text(
                                text = "SN: ${inc.serialNumber}",
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Spacer(modifier = Modifier.height(10.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                onClick = { evidenceIncident = inc },
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                            ) {
                                Icon(Icons.Default.Visibility, contentDescription = null, modifier = Modifier.size(15.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(if (isAm) "ዝርዝር" else "Details", fontSize = 12.sp)
                            }
                            Button(
                                onClick = {
                                    shareAlertMessage(
                                        title = "${inc.denomination} ETB • ${inc.subCity}",
                                        detail = "Serial: ${inc.serialNumber.ifBlank { "N/A" }} • ${inc.notes}"
                                    )
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = EthioGreen),
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                            ) {
                                Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(15.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(if (isAm) "አጋራ" else "Share Alert", fontSize = 12.sp)
                            }
                        }
                    }
                }
            }

            // Community Hotspot Cards (Demo Data clearly labeled)
            items(filteredHotspots, key = { it.id }) { hotspot ->
                val isCritical = hotspot.risk == RiskLevel.HIGH
                val isSelected = selectedPinId == hotspot.id
                val badgeColor = when (hotspot.risk) {
                    RiskLevel.HIGH -> EthioRed
                    RiskLevel.MEDIUM -> Color(0xFF92400E)
                    RiskLevel.LOW -> EthioGreen
                }
                val badgeBg = when (hotspot.risk) {
                    RiskLevel.HIGH -> Color(0xFFFFEBEE)
                    RiskLevel.MEDIUM -> Color(0xFFFEF3C7)
                    RiskLevel.LOW -> Color(0xFFE8F5E9)
                }

                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = SurfaceContainerLowest,
                    border = BorderStroke(
                        width = if (isSelected) 2.dp else 1.dp,
                        color = if (isSelected) badgeColor else MaterialTheme.colorScheme.surfaceContainerHighest
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 6.dp)
                        .clickable {
                            selectedPinId = hotspot.id
                            focusCamera(hotspot.lat, hotspot.lng)
                        }
                        .testTag("hotspot_item_${hotspot.id}")
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = badgeBg
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = when (hotspot.risk) {
                                            RiskLevel.HIGH -> Icons.Default.Cancel
                                            RiskLevel.MEDIUM -> Icons.Default.WarningAmber
                                            RiskLevel.LOW -> Icons.Default.CheckCircle
                                        },
                                        contentDescription = null,
                                        tint = badgeColor,
                                        modifier = Modifier.size(11.dp)
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(
                                        text = when (hotspot.risk) {
                                            RiskLevel.HIGH -> if (isAm) "ከፍተኛ አደጋ • 200 ብር" else "HIGH RISK • ${hotspot.reportsCount} REPORTS"
                                            RiskLevel.MEDIUM -> if (isAm) "መካከለኛ አደጋ" else "MEDIUM RISK • ${hotspot.reportsCount} REPORTS"
                                            RiskLevel.LOW -> if (isAm) "ዝቅተኛ አደጋ" else if (hotspot.reportsCount == 0) "VERIFIED CLEAN ZONE" else "LOW RISK • ${hotspot.reportsCount} REPORTS"
                                        },
                                        color = badgeColor,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }

                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.Schedule, contentDescription = null, tint = MaterialTheme.colorScheme.outline, modifier = Modifier.size(12.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(hotspot.timeAgo, fontSize = 11.sp, color = MaterialTheme.colorScheme.outline)
                            }
                        }

                        Spacer(modifier = Modifier.height(8.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.Top
                        ) {
                            Text(
                                text = if (isAm) hotspot.nameAm else hotspot.nameEn,
                                fontWeight = FontWeight.Bold,
                                fontSize = 14.sp,
                                modifier = Modifier.weight(1f)
                            )
                            Surface(
                                color = SurfaceContainerLow,
                                shape = RoundedCornerShape(8.dp)
                            ) {
                                Text(
                                    "${hotspot.distanceKm} km",
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = EthioGreen,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(4.dp))

                        Text(
                            text = hotspot.batchDescription,
                            fontSize = 12.sp,
                            lineHeight = 16.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        Spacer(modifier = Modifier.height(10.dp))

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                onClick = { evidenceHotspot = hotspot },
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                            ) {
                                Icon(Icons.Default.Visibility, contentDescription = null, modifier = Modifier.size(15.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(if (isAm) "ዝርዝር እይ" else "View Evidence", fontSize = 11.sp)
                            }

                            Button(
                                onClick = {
                                    shareAlertMessage(
                                        title = if (isAm) hotspot.nameAm else hotspot.nameEn,
                                        detail = hotspot.batchDescription
                                    )
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = if (isCritical) EthioRed else EthioGreen),
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                            ) {
                                Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(15.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(if (isAm) "ነጋዴዎችን አስጠንቅቅ" else "Warn Merchants", fontSize = 11.sp)
                            }
                        }
                    }
                }
            }

            if (mapPins.isEmpty()) {
                item {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(32.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = if (isAm) "ከዚህ ማጣሪያ ጋር የሚዛመዱ ፒኖች የሉም።"
                            else "No alert pins match this filter.",
                            color = MaterialTheme.colorScheme.outline,
                            fontSize = 13.sp
                        )
                    }
                }
            }

            // Honest Demo Data Note
            item {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = Color(0xFFEFF5FF),
                    border = BorderStroke(1.dp, Color(0xFFCFE1FF)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        Icon(Icons.Default.Security, contentDescription = null, tint = Color(0xFF1976D2), modifier = Modifier.size(20.dp))
                        Spacer(modifier = Modifier.width(10.dp))
                        Column {
                            Text(
                                text = if (isAm) "የማህበረሰብ ሪፖርቶች (የናሙና መረጃ)" else "Community hotspots (demo data)",
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.sp,
                                color = Color(0xFF0D47A1)
                            )
                            Text(
                                text = if (isAm)
                                    "የተጨመሩ የግል ሪፖርቶች እና ቀጥታ የከተማ ማስጠንቀቂያዎች በካርታው ላይ አብረው ይታያሉ።"
                                else
                                    "Sample Addis Ababa hotspots are shown for reference alongside your saved GPS reports and any live city alerts.",
                                fontSize = 11.sp,
                                lineHeight = 15.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
                }
            }
        }
    }

    // Hotspot Evidence Modal Sheet
    evidenceHotspot?.let { hotspot ->
        ModalBottomSheet(
            onDismissRequest = { evidenceHotspot = null },
            shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 12.dp)
            ) {
                Text(
                    text = if (isAm) hotspot.nameAm else hotspot.nameEn,
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 17.sp
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "${hotspot.subCity} • ${hotspot.distanceKm} km • %.4f, %.4f".format(hotspot.lat, hotspot.lng),
                    color = MaterialTheme.colorScheme.outline,
                    fontSize = 12.sp
                )
                Spacer(modifier = Modifier.height(12.dp))
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = SurfaceContainerLow,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = if (isAm) "የሪፖርት ማጠቃለያ" else "Report Summary",
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp
                        )
                        Text(hotspot.batchDescription, fontSize = 12.sp)
                        Text(
                            text = "${if (isAm) "የሪፖርት ብዛት" else "Reports"}: ${hotspot.reportsCount} • ${hotspot.timeAgo}",
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Spacer(modifier = Modifier.height(14.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            selectedPinId = hotspot.id
                            focusCamera(hotspot.lat, hotspot.lng)
                            evidenceHotspot = null
                        },
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                    ) {
                        Text(if (isAm) "ካርታ ላይ አሳይ" else "Focus on Map")
                    }
                    Button(
                        onClick = {
                            evidenceHotspot = null
                            onReportIncidentClick()
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = EthioRed),
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                    ) {
                        Text(if (isAm) "ሪፖርት አድርግ" else "Report Similar", color = Color.White)
                    }
                }
                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }

    // Local Incident Details Modal Sheet
    evidenceIncident?.let { inc ->
        ModalBottomSheet(
            onDismissRequest = { evidenceIncident = null },
            shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 12.dp)
            ) {
                Text(
                    text = "${inc.denomination} ETB • ${inc.subCity.ifBlank { "My Report" }}",
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 17.sp
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "%.5f, %.5f • %s".format(inc.latitude, inc.longitude, inc.riskLevel),
                    color = MaterialTheme.colorScheme.outline,
                    fontSize = 12.sp
                )
                Spacer(modifier = Modifier.height(12.dp))
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = SurfaceContainerLow,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("Serial: ${inc.serialNumber.ifBlank { "N/A" }}", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                        if (inc.notes.isNotBlank()) {
                            Text(inc.notes, fontSize = 12.sp)
                        }
                    }
                }
                Spacer(modifier = Modifier.height(14.dp))
                Button(
                    onClick = {
                        selectedPinId = "inc_${inc.id}"
                        focusCamera(inc.latitude, inc.longitude)
                        evidenceIncident = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = EthioGreen),
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                ) {
                    Text(if (isAm) "ካርታ ላይ አሳይ" else "Focus on Map", color = Color.White)
                }
                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }
}

@Composable
private fun LiveCityAlertCard(
    alert: CityAlert,
    onShare: () -> Unit
) {
    val accent = when (alert.alertSeverity) {
        AlertSeverity.CRITICAL -> EthioRed
        AlertSeverity.WARNING -> Color(0xFFD97706)
        AlertSeverity.INFO -> Color(0xFF1976D2)
    }
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = SurfaceContainerLowest,
        border = BorderStroke(1.dp, accent.copy(alpha = 0.4f)),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp)
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(Icons.Default.Campaign, contentDescription = null, tint = accent, modifier = Modifier.size(22.dp))
            Spacer(modifier = Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(alert.title, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                Text(alert.message, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            IconButton(onClick = onShare) {
                Icon(Icons.Default.Share, contentDescription = "Share alert", tint = accent)
            }
        }
    }
}
