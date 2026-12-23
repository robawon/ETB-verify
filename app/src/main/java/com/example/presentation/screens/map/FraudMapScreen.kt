package com.example.presentation.screens.map

import android.content.Intent
import androidx.compose.animation.core.*
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.domain.model.HotspotZone
import com.example.domain.model.RiskLevel
import com.example.presentation.components.BottomShieldNavigation
import com.example.presentation.components.GlowingAppBackground
import com.example.presentation.components.LimeWaveHeroCard
import com.example.presentation.components.LocationPermissionStatus
import com.example.presentation.components.PermissionNotice
import com.example.presentation.components.TopShieldBar
import com.example.presentation.components.getCurrentLatLng
import com.example.presentation.components.hasLocationPermission
import com.example.presentation.components.openAppSettings
import com.example.presentation.components.rememberLocationPermissionRequester
import com.example.presentation.localization.LocalAppLanguage
import com.example.ui.theme.*
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FraudMapScreen(
    liveHotspots: List<HotspotZone>,
    isLoading: Boolean = false,
    errorMessage: String? = null,
    onNavigateToHome: () -> Unit,
    onNavigateToScan: () -> Unit,
    onNavigateToAlerts: () -> Unit,
    onNavigateToIntel: () -> Unit,
    onReportIncidentClick: () -> Unit
) {
    val langManager = LocalAppLanguage.current
    val isAm = langManager.isAmharic()
    val colors = ETBTheme.colors
    val hotspots = liveHotspots

    var selectedFilter by remember { mutableStateOf("All Notes") }
    var selectedHotspot by remember { mutableStateOf<HotspotZone?>(null) }
    var searchQuery by remember { mutableStateOf("") }

    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var myLocation by remember { mutableStateOf<Pair<Double, Double>?>(null) }
    var locationProblem by remember { mutableStateOf<String?>(null) }
    var locationPermanentlyDenied by remember { mutableStateOf(false) }
    var isLocating by remember { mutableStateOf(false) }

    val filteredHotspots = remember(hotspots, selectedFilter, searchQuery) {
        hotspots.filter { h ->
            val q = searchQuery.trim().lowercase()
            val matchesQuery = q.isEmpty() ||
                h.nameEn.lowercase().contains(q) ||
                h.nameAm.lowercase().contains(q) ||
                h.subCity.lowercase().contains(q) ||
                h.batchDescription.lowercase().contains(q)
            val matchesFilter = when (selectedFilter) {
                "200 ETB" -> h.batchDescription.contains("200")
                "High Risk" -> h.risk == RiskLevel.HIGH
                else -> true
            }
            matchesQuery && matchesFilter
        }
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
            } else {
                locationProblem = if (isAm) {
                    "አካባቢዎን ማግኘት አልተቻለም። GPS መብራቱን ያረጋግጡ።"
                } else {
                    "Couldn't get your location. Make sure GPS is turned on."
                }
            }
        }
    }

    val deniedMessage = if (isAm) {
        "አካባቢ ፈቃድ አልተሰጠም። የተጠረጠረ ብር የተገኘበትን ቦታ ለማሳየት አካባቢዎን ይጠቀማል።"
    } else {
        "Location access was denied. ETB Verify uses it to show alerts near you."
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

    val infiniteTransition = rememberInfiniteTransition(label = "radar_sweep")
    val sweepAngle by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(4000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "sweep"
    )

    GlowingAppBackground {
        Scaffold(
            topBar = {
                TopShieldBar(
                    title = if (isAm) "የአደጋ ካርታ" else "Fraud Map",
                    // [AM-REVIEW]
                    subtitle = if (isAm) "የአካባቢ ማስጠንቀቂያ ቦታዎች" else "Nearby counterfeit warnings"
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
            containerColor = Color.Transparent
        ) { paddingValues ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
                .testTag("fraud_map_content"),
            contentPadding = PaddingValues(bottom = 28.dp)
        ) {
            // Search Bar & Filters
            item {
                Column(modifier = Modifier.padding(16.dp)) {
                    LimeWaveHeroCard(
                        shape = RoundedCornerShape(22.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    // [AM-REVIEW]
                                    text = if (isAm) "የአካባቢ ካርታን ይመልከቱ" else "Explore nearby alerts",
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 16.sp,
                                    color = BrandInk
                                )
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    // [AM-REVIEW]
                                    text = if (isAm) "የተጠረጠረ ብር የታየባቸውን ቦታዎች ይፈልጉ" else "Find reported fake note areas near you",
                                    fontSize = 12.sp,
                                    color = BrandInk.copy(alpha = 0.72f)
                                )
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            Icon(
                                imageVector = Icons.Default.Map,
                                contentDescription = null,
                                tint = BrandInk,
                                modifier = Modifier.size(32.dp)
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = if (errorMessage != null) colors.suspectBg else colors.genuineBg,
                            border = BorderStroke(1.dp, if (errorMessage != null) colors.suspectBorder else colors.genuineBorder)
                        ) {
                            Text(
                                text = when {
                                    errorMessage != null -> if (isAm) "የግንኙነት ችግር" else "Sync Error"
                                    isLoading -> if (isAm) "በማመሳሰል ላይ…" else "Syncing…"
                                    else -> if (isAm) "ቀጥታ ማመሳሰል" else "Live Sync"
                                },
                                color = if (errorMessage != null) colors.suspectFg else colors.genuineFg,
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        placeholder = {
                            Text(
                                // [AM-REVIEW]
                                text = if (isAm) "ቦታ ይፈልጉ (መርካቶ፣ ቦሌ...)" else "Search area (Merkato, Bole...)",
                                color = colors.textSecondary
                            )
                        },
                        leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = colors.textSecondary) },
                        trailingIcon = {
                            if (searchQuery.isNotEmpty()) {
                                IconButton(onClick = { searchQuery = "" }) {
                                    Icon(Icons.Default.Close, contentDescription = "Clear", tint = colors.textSecondary)
                                }
                            }
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(16.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = colors.card,
                            unfocusedContainerColor = colors.card,
                            focusedBorderColor = colors.textPrimary,
                            unfocusedBorderColor = colors.border,
                            focusedTextColor = colors.textPrimary,
                            unfocusedTextColor = colors.textPrimary
                        ),
                        modifier = Modifier.fillMaxWidth().testTag("map_search_field")
                    )

                    Spacer(modifier = Modifier.height(10.dp))

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("All Notes", "200 ETB", "High Risk").forEach { filter ->
                            val isSel = selectedFilter == filter
                            Surface(
                                shape = RoundedCornerShape(20.dp),
                                color = if (isSel) BrandLime else colors.card,
                                border = BorderStroke(1.dp, if (isSel) BrandLime else colors.border),
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .height(40.dp)
                                    .clip(RoundedCornerShape(20.dp))
                                    .clickable { selectedFilter = filter }
                            ) {
                                Box(
                                    modifier = Modifier.padding(horizontal = 14.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = filter,
                                        color = if (isSel) BrandInk else colors.textPrimary,
                                        fontSize = 12.sp,
                                        fontWeight = if (isSel) FontWeight.Bold else FontWeight.Medium
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Interactive Vector GIS Radar Map
            item {
                val mapBg = if (colors.isDark) Color(0xFF141812) else Color(0xFFE8EEF5)
                val gridColor = if (colors.isDark) Color(0xFF232A1F) else Color(0xFFD4DFEB)
                val roadColor = if (colors.isDark) Color(0xFF3E4420) else Color(0xFFF9D67A)
                val radarColor = if (colors.isDark) BrandLime else GenuineGreen

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp)
                        .height(300.dp)
                        .clip(RoundedCornerShape(22.dp))
                        .background(mapBg)
                        .testTag("gis_radar_canvas")
                ) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val cx = size.width / 2
                        val cy = size.height / 2

                        for (i in 0..10) {
                            val y = i * (size.height / 10)
                            drawLine(gridColor, Offset(0f, y), Offset(size.width, y), 1.5.dp.toPx())
                        }
                        for (i in 0..10) {
                            val x = i * (size.width / 10)
                            drawLine(gridColor, Offset(x, 0f), Offset(x, size.height), 1.5.dp.toPx())
                        }

                        drawLine(roadColor, Offset(0f, cy * 0.8f), Offset(size.width, cy * 1.2f), 4.dp.toPx())
                        drawLine(roadColor, Offset(cx * 0.7f, 0f), Offset(cx * 1.1f, size.height), 3.5.dp.toPx())

                        drawCircle(radarColor.copy(alpha = 0.22f), radius = 110.dp.toPx(), center = Offset(cx, cy), style = Stroke(1.dp.toPx()))
                        drawCircle(radarColor.copy(alpha = 0.14f), radius = 60.dp.toPx(), center = Offset(cx, cy), style = Stroke(1.dp.toPx()))

                        val rad = Math.toRadians(sweepAngle.toDouble())
                        val endX = cx + (110.dp.toPx() * Math.cos(rad)).toFloat()
                        val endY = cy + (110.dp.toPx() * Math.sin(rad)).toFloat()
                        drawLine(radarColor.copy(alpha = 0.5f), Offset(cx, cy), Offset(endX, endY), 2.dp.toPx())

                        // Merkato High Risk Halo
                        drawCircle(SuspectRedBright.copy(alpha = 0.25f), radius = 38.dp.toPx(), center = Offset(cx * 0.65f, cy * 0.75f))
                        drawCircle(SuspectRedBright, radius = 5.dp.toPx(), center = Offset(cx * 0.65f, cy * 0.75f))

                        // Bole Medium Risk Halo
                        drawCircle(Color(0xFFF5B749).copy(alpha = 0.28f), radius = 28.dp.toPx(), center = Offset(cx * 1.45f, cy * 1.15f))
                        drawCircle(Color(0xFFF5B749), radius = 5.dp.toPx(), center = Offset(cx * 1.45f, cy * 1.15f))

                        // Piassa Safe Zone Halo
                        drawCircle(GenuineGreenBright.copy(alpha = 0.25f), radius = 24.dp.toPx(), center = Offset(cx * 1.1f, cy * 0.45f))
                        drawCircle(GenuineGreenBright, radius = 5.dp.toPx(), center = Offset(cx * 1.1f, cy * 0.45f))
                    }

                    // Piassa Pin
                    Surface(
                        color = GenuineGreen,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .padding(top = 24.dp, start = 20.dp)
                            .clickable { selectedHotspot = hotspots.find { it.id == "hz_piassa" } }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Default.Check, contentDescription = null, tint = BrandWhite, modifier = Modifier.size(12.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Piassa • Safe", color = BrandWhite, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }
                    }

                    // Merkato Pin
                    Surface(
                        color = SuspectRedBright,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .align(Alignment.CenterStart)
                            .padding(start = 16.dp, bottom = 36.dp)
                            .clickable { selectedHotspot = hotspots.find { it.id == "hz_merkato" } }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Default.Warning, contentDescription = null, tint = BrandWhite, modifier = Modifier.size(12.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Merkato • High", color = BrandWhite, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }
                    }

                    // Bole Pin
                    Surface(
                        color = BrandLime,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(end = 16.dp, bottom = 68.dp)
                            .clickable { selectedHotspot = hotspots.find { it.id == "hz_bole" } }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Default.WarningAmber, contentDescription = null, tint = BrandInk, modifier = Modifier.size(12.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Bole • Medium", color = BrandInk, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }
                    }

                    // Floating Controls on Right Side
                    Column(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FloatingActionButton(
                            onClick = {
                                if (!isLocating) {
                                    if (hasLocationPermission(context)) locateMe() else requestLocation()
                                }
                            },
                            containerColor = BrandLime,
                            contentColor = BrandInk,
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(Icons.Default.MyLocation, contentDescription = "My Location", modifier = Modifier.size(20.dp))
                        }

                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = colors.card,
                            border = BorderStroke(1.dp, colors.border)
                        ) {
                            Column(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp),
                                verticalArrangement = Arrangement.spacedBy(5.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Box(modifier = Modifier.size(9.dp).clip(CircleShape).background(SuspectRedBright))
                                Box(modifier = Modifier.size(9.dp).clip(CircleShape).background(BrandLime))
                                Box(modifier = Modifier.size(9.dp).clip(CircleShape).background(GenuineGreenBright))
                            }
                        }
                    }

                    // Report a Fake button
                    Button(
                        onClick = onReportIncidentClick,
                        colors = ButtonDefaults.buttonColors(containerColor = SuspectRedBright, contentColor = BrandWhite),
                        shape = RoundedCornerShape(24.dp),
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .padding(14.dp)
                            .height(48.dp)
                            .testTag("map_report_incident_fab")
                    ) {
                        Icon(Icons.Default.AddAlert, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            // [AM-REVIEW]
                            text = if (isAm) "ሀሰተኛ ሪፖርት" else "Report a Fake",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }

            // Location status
            if (isLocating || myLocation != null || locationProblem != null) {
                item {
                    Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                        if (isLocating) {
                            Text(
                                // [AM-REVIEW]
                                text = if (isAm) "አካባቢዎን በመፈለግ ላይ…" else "Finding your location…",
                                fontSize = 12.sp,
                                color = colors.textSecondary
                            )
                        }
                        myLocation?.let { (lat, lng) ->
                            Text(
                                text = (if (isAm) "የእርስዎ አካባቢ: " else "Your location: ") +
                                    "%.5f, %.5f".format(lat, lng),
                                color = colors.genuineFg,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        locationProblem?.let { problem ->
                            Spacer(modifier = Modifier.height(6.dp))
                            PermissionNotice(
                                // [AM-REVIEW]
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

            // Nearby Feed Header
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 16.dp, end = 16.dp, top = 18.dp, bottom = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Radar, contentDescription = null, tint = colors.accentFg, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            // [AM-REVIEW]
                            text = if (isAm) "የአካባቢ ማስጠንቀቂያዎች" else "Nearby Reports",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = colors.textPrimary
                        )
                    }
                    Surface(
                        color = colors.genuineBg,
                        border = BorderStroke(1.dp, colors.genuineBorder),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text(
                            text = "${filteredHotspots.size} Active",
                            color = colors.genuineFg,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }
            }

            // Detailed Incident Cards in Feed
            items(filteredHotspots) { hotspot ->
                val isCritical = hotspot.risk == RiskLevel.HIGH
                val isMed = hotspot.risk == RiskLevel.MEDIUM
                val badgeColor = when {
                    isCritical -> colors.suspectFg
                    isMed -> colors.amberFg
                    else -> colors.genuineFg
                }
                val badgeBg = when {
                    isCritical -> colors.suspectBg
                    isMed -> colors.amberBg
                    else -> colors.genuineBg
                }
                val badgeBorder = when {
                    isCritical -> colors.suspectBorder
                    isMed -> colors.amberBorder
                    else -> colors.genuineBorder
                }
                val riskLabel = when {
                    isCritical -> if (isAm) "ከፍተኛ ስጋት" else "High Risk"
                    isMed -> if (isAm) "መጠነኛ ስጋት" else "Medium Risk"
                    else -> if (isAm) "ዝቅተኛ ስጋት" else "Low Risk"
                }

                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = colors.card,
                    border = BorderStroke(1.dp, colors.border),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 6.dp)
                        .clip(RoundedCornerShape(20.dp))
                        .clickable { selectedHotspot = hotspot }
                        .testTag("hotspot_item_${hotspot.id}")
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = badgeBg,
                                border = BorderStroke(1.dp, badgeBorder)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        if (isCritical) Icons.Default.Warning else if (isMed) Icons.Default.Info else Icons.Default.CheckCircle,
                                        contentDescription = null,
                                        tint = badgeColor,
                                        modifier = Modifier.size(13.dp)
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(
                                        text = riskLabel,
                                        color = badgeColor,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }

                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.Schedule, contentDescription = null, tint = colors.textSecondary, modifier = Modifier.size(13.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(hotspot.timeAgo, fontSize = 11.sp, color = colors.textSecondary)
                            }
                        }

                        Spacer(modifier = Modifier.height(10.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.Top
                        ) {
                            Text(
                                text = if (isAm) hotspot.nameAm else hotspot.nameEn,
                                fontWeight = FontWeight.Bold,
                                fontSize = 15.sp,
                                color = colors.textPrimary,
                                modifier = Modifier.weight(1f)
                            )
                            Surface(
                                color = colors.cardSubtle,
                                border = BorderStroke(1.dp, colors.border),
                                shape = RoundedCornerShape(8.dp)
                            ) {
                                Text(
                                    "${hotspot.distanceKm} km",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = colors.textPrimary,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(6.dp))

                        Text(
                            text = hotspot.batchDescription,
                            fontSize = 13.sp,
                            lineHeight = 18.sp,
                            color = colors.textSecondary
                        )

                        Spacer(modifier = Modifier.height(12.dp))

                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            OutlinedButton(
                                onClick = { selectedHotspot = hotspot },
                                border = BorderStroke(1.dp, colors.border),
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.weight(1f).height(48.dp)
                            ) {
                                Icon(Icons.Default.Visibility, contentDescription = null, tint = colors.textPrimary, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    // [AM-REVIEW]
                                    text = if (isAm) "ዝርዝር" else "Details",
                                    color = colors.textPrimary,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }

                            Button(
                                onClick = {
                                    val shareText = "ETB Verify warning: Fake notes reported near ${hotspot.nameEn} (${hotspot.subCity}). ${hotspot.batchDescription}"
                                    val intent = Intent(Intent.ACTION_SEND).apply {
                                        type = "text/plain"
                                        putExtra(Intent.EXTRA_TEXT, shareText)
                                    }
                                    context.startActivity(Intent.createChooser(intent, "Share Warning"))
                                },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = BrandLime,
                                    contentColor = BrandInk
                                ),
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.weight(1f).height(48.dp)
                            ) {
                                Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    // [AM-REVIEW]
                                    text = if (isAm) "አጋራ" else "Share Alert",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }
            }

            // Sample data info banner
            item {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = colors.infoBg,
                    border = BorderStroke(1.dp, colors.infoBorder),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        Icon(Icons.Default.Info, contentDescription = null, tint = colors.infoFg, modifier = Modifier.size(20.dp))
                        Spacer(modifier = Modifier.width(10.dp))
                        Column {
                            Text(
                                // [AM-REVIEW]
                                text = if (isAm) "የማህበረሰብ ሪፖርቶች (የናሙና መረጃ)" else "Community reports (sample data)",
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp,
                                color = colors.infoFg
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                // [AM-REVIEW]
                                text = if (isAm)
                                    "ይህ ካርታ የናሙና ቦታዎችን ያሳያል። ሀሰተኛ ብር ካዩ ከላይ ያለውን ሪፖርት ቁልፍ ይጠቀሙ።"
                                else
                                    "This map shows sample hotspot data for preview. Use Report a Fake above if you spot a suspect note.",
                                fontSize = 12.sp,
                                lineHeight = 17.sp,
                                color = colors.textSecondary
                            )
                        }
                    }
                }
            }
        }
    }
    }

    selectedHotspot?.let { spot ->
        ModalBottomSheet(
            onDismissRequest = { selectedHotspot = null },
            containerColor = colors.card,
            shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 32.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = if (isAm) spot.nameAm else spot.nameEn,
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                    color = colors.textPrimary
                )
                Text(
                    text = "${spot.subCity} · ${spot.distanceKm} km · ${spot.timeAgo} · ${spot.reportsCount} reports",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary
                )
                Text(
                    text = spot.batchDescription,
                    style = MaterialTheme.typography.bodyLarge,
                    color = colors.textPrimary
                )
                Button(
                    onClick = {
                        selectedHotspot = null
                        onNavigateToScan()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = BrandLime, contentColor = BrandInk),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth().height(52.dp)
                ) {
                    Icon(Icons.Default.DocumentScanner, contentDescription = null, modifier = Modifier.size(20.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    // [AM-REVIEW]
                    Text(if (isAm) "ብር ይፈትሹ" else "Check a Banknote", fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}
