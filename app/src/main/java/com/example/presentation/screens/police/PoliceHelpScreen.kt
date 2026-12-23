package com.example.presentation.screens.police

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Message
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.core.config.PoliceHelpConfig
import com.example.domain.model.ClassificationResult
import com.example.presentation.components.LocationPermissionStatus
import com.example.presentation.components.TopShieldBar
import com.example.presentation.components.getCurrentLatLng
import com.example.presentation.components.hasLocationPermission
import com.example.presentation.components.isDeviceLocationEnabled
import com.example.presentation.components.rememberLocationPermissionRequester
import com.example.presentation.localization.Loc
import com.example.presentation.localization.LocalAppLanguage
import com.example.ui.theme.*
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private enum class GpsUiState {
    CHECKING,
    READY,
    PERMISSION_NEEDED,
    GPS_OFF_OR_UNAVAILABLE
}

/**
 * Offline, login-free Police Help screen shown only from a counterfeit verdict.
 * Never dials or sends SMS automatically; both buttons open the system app for user confirmation.
 */
@Composable
fun PoliceHelpScreen(
    result: ClassificationResult,
    onBackClick: () -> Unit
) {
    val context = LocalContext.current
    val isAm = LocalAppLanguage.current.isAmharic()
    val coroutineScope = rememberCoroutineScope()

    var coords by remember { mutableStateOf<Pair<Double, Double>?>(null) }
    var gpsState by remember { mutableStateOf(GpsUiState.CHECKING) }
    var manualPlace by remember {
        mutableStateOf(
            result.locationName.takeIf {
                it.isNotBlank() && !it.equals("Location not recorded", ignoreCase = true)
            }.orEmpty()
        )
    }

    fun fetchLocation() {
        coroutineScope.launch {
            gpsState = GpsUiState.CHECKING
            if (!hasLocationPermission(context)) {
                gpsState = GpsUiState.PERMISSION_NEEDED
                return@launch
            }
            if (!isDeviceLocationEnabled(context)) {
                coords = null
                gpsState = GpsUiState.GPS_OFF_OR_UNAVAILABLE
                return@launch
            }
            val found = getCurrentLatLng(context)
            coords = found
            gpsState = if (found != null) GpsUiState.READY else GpsUiState.GPS_OFF_OR_UNAVAILABLE
        }
    }

    val requestLocationPermission = rememberLocationPermissionRequester { status ->
        if (status == LocationPermissionStatus.GRANTED) {
            fetchLocation()
        } else {
            coords = null
            gpsState = GpsUiState.GPS_OFF_OR_UNAVAILABLE
        }
    }

    LaunchedEffect(Unit) {
        if (hasLocationPermission(context)) {
            fetchLocation()
        } else {
            gpsState = GpsUiState.PERMISSION_NEEDED
        }
    }

    val formattedTime = remember(result.timestamp) {
        SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).format(Date(result.timestamp))
    }

    val serialDisplay = result.serialNumber.trim().ifEmpty {
        if (isAm) "አልተገኘም" else "Not detected"
    }

    val denominationDisplay = if (result.denomination > 0) "${result.denomination} ETB" else "ETB"

    val mapLink = coords?.let { (lat, lng) ->
        String.format(Locale.US, "https://maps.google.com/?q=%.6f,%.6f", lat, lng)
    }

    val smsBody = remember(denominationDisplay, serialDisplay, formattedTime, mapLink, manualPlace) {
        buildPoliceSmsBody(
            denomination = denominationDisplay,
            serial = serialDisplay,
            time = formattedTime,
            mapLink = mapLink,
            manualPlace = manualPlace.trim()
        )
    }

    val smsConfigured = PoliceHelpConfig.isSmsConfigured

    Scaffold(
        topBar = {
            TopShieldBar(
                title = Loc.policeHelpTitle(isAm),
                subtitle = Loc.policeHelpSubtitle(isAm),
                showBack = true,
                onBackClick = onBackClick
            )
        },
        containerColor = MaterialTheme.colorScheme.surface
    ) { paddingValues ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
                .navigationBarsPadding()
                .testTag("police_help_screen"),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Mandatory Safety Warning Card
            item {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = BadgeCounterfeitBg,
                    border = BorderStroke(1.5.dp, EthioRed),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("police_safety_warning_card")
                ) {
                    Row(
                        modifier = Modifier.padding(16.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        Icon(
                            imageVector = Icons.Default.Warning,
                            contentDescription = if (isAm) "የደህንነት ማስጠንቀቂያ" else "Safety warning",
                            tint = EthioRed,
                            modifier = Modifier.size(28.dp)
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column {
                            Text(
                                text = if (isAm) "የደህንነት ማስጠንቀቂያ" else "STAY SAFE FIRST",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = EthioRed
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = Loc.policeSafetyWarning(isAm),
                                fontSize = 15.sp,
                                lineHeight = 22.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = BadgeCounterfeitText
                            )
                        }
                    }
                }
            }

            // Suspected Note Details Card
            item {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = SurfaceContainerLowest,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.surfaceContainerHighest),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Default.Description,
                                contentDescription = null,
                                tint = EthioRed,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = Loc.policeNoteSummaryTitle(isAm),
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        HorizontalDivider(color = MaterialTheme.colorScheme.surfaceContainerHighest)
                        DetailRow(
                            label = if (isAm) "ዋጋ" else "Denomination",
                            value = denominationDisplay
                        )
                        DetailRow(
                            label = if (isAm) "መለያ ቁጥር" else "Serial Number",
                            value = serialDisplay
                        )
                        DetailRow(
                            label = if (isAm) "ሰዓት" else "Time",
                            value = formattedTime
                        )
                    }
                }
            }

            // Location Card (uses existing LocationHelper + manual fallback when GPS is off)
            item {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = SurfaceContainerLowest,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.surfaceContainerHighest),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Default.LocationOn,
                                    contentDescription = null,
                                    tint = if (coords != null) EthioGreen else EthioGold,
                                    modifier = Modifier.size(20.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = Loc.policeLocationTitle(isAm),
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 13.sp
                                )
                            }
                            if (gpsState == GpsUiState.CHECKING) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    strokeWidth = 2.dp
                                )
                            }
                        }

                        when (gpsState) {
                            GpsUiState.CHECKING -> {
                                Text(
                                    text = if (isAm) "የGPS ቦታዎ በመፈለግ ላይ..." else "Getting your GPS location...",
                                    fontSize = 12.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            GpsUiState.READY -> {
                                val currentCoords = coords
                                if (currentCoords != null) {
                                    Surface(
                                        color = BadgeAuthenticBg,
                                        shape = RoundedCornerShape(10.dp),
                                        border = BorderStroke(1.dp, BadgeAuthenticBorder)
                                    ) {
                                        Column(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(12.dp)
                                        ) {
                                            Text(
                                                text = if (isAm) "የGPS ቦታ ተገኝቷል" else "GPS location attached",
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = BadgeAuthenticText
                                            )
                                            Spacer(modifier = Modifier.height(2.dp))
                                            Text(
                                                text = String.format(
                                                    Locale.US,
                                                    "%.6f, %.6f",
                                                    currentCoords.first,
                                                    currentCoords.second
                                                ),
                                                fontSize = 13.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                color = MaterialTheme.colorScheme.onSurface
                                            )
                                        }
                                    }
                                }
                            }
                            GpsUiState.PERMISSION_NEEDED -> {
                                Text(
                                    text = if (isAm) {
                                        "የGPS ቦታዎን ለመጨመር ፈቃድ ይስጡ ወይም ቦታዎን ከታች ይጻፉ።"
                                    } else {
                                        "Allow location to attach GPS coordinates, or type your place below."
                                    },
                                    fontSize = 12.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                OutlinedButton(
                                    onClick = { requestLocationPermission() },
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 48.dp)
                                        .testTag("police_allow_location_button")
                                ) {
                                    Icon(Icons.Default.MyLocation, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(Loc.policeUseLocation(isAm), fontWeight = FontWeight.Bold)
                                }
                            }
                            GpsUiState.GPS_OFF_OR_UNAVAILABLE -> {
                                Surface(
                                    color = BadgeSuspiciousBg,
                                    shape = RoundedCornerShape(10.dp),
                                    border = BorderStroke(1.dp, BadgeSuspiciousBorder)
                                ) {
                                    Text(
                                        text = Loc.policeGpsOffHint(isAm),
                                        fontSize = 12.sp,
                                        color = BadgeSuspiciousText,
                                        modifier = Modifier.padding(10.dp)
                                    )
                                }
                            }
                        }

                        OutlinedTextField(
                            value = manualPlace,
                            onValueChange = { manualPlace = it },
                            label = { Text(Loc.policeManualLocationLabel(isAm), fontSize = 12.sp) },
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("police_manual_location_input")
                        )

                        if (gpsState == GpsUiState.GPS_OFF_OR_UNAVAILABLE || gpsState == GpsUiState.READY) {
                            TextButton(
                                onClick = { fetchLocation() },
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .align(Alignment.End)
                                    .testTag("police_retry_gps_button")
                            ) {
                                Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(Loc.policeRetryGps(isAm), fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                }
            }

            // Action Buttons: Call Police (991) & Send SMS (separate config value)
            item {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Button(
                        onClick = {
                            val dialIntent = Intent(
                                Intent.ACTION_DIAL,
                                Uri.parse("tel:${PoliceHelpConfig.POLICE_VOICE_NUMBER}")
                            )
                            runCatching { context.startActivity(dialIntent) }
                                .onFailure {
                                    Toast.makeText(
                                        context,
                                        if (isAm) "የስልክ መደወያ መተግበሪያ አልተገኘም" else "No phone dialer app found",
                                        Toast.LENGTH_LONG
                                    ).show()
                                }
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = EthioRed,
                            contentColor = Color.White
                        ),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 60.dp)
                            .testTag("police_help_call_button")
                    ) {
                        Icon(Icons.Default.Phone, contentDescription = null, tint = Color.White)
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = Loc.policeCallButton(isAm),
                                fontWeight = FontWeight.Bold,
                                fontSize = 15.sp,
                                color = Color.White
                            )
                            Text(
                                text = Loc.policeCallSub(isAm),
                                fontSize = 11.sp,
                                color = Color(0xFFFFCDD2)
                            )
                        }
                    }

                    Button(
                        onClick = {
                            if (!smsConfigured) return@Button
                            val smsNumber = PoliceHelpConfig.POLICE_SMS_NUMBER.trim()
                            val smsIntent = Intent(
                                Intent.ACTION_SENDTO,
                                Uri.parse("smsto:${Uri.encode(smsNumber)}")
                            ).apply {
                                putExtra("sms_body", smsBody)
                            }
                            runCatching { context.startActivity(smsIntent) }
                                .onFailure {
                                    Toast.makeText(
                                        context,
                                        if (isAm) "የSMS መተግበሪያ አልተገኘም" else "No SMS app found",
                                        Toast.LENGTH_LONG
                                    ).show()
                                }
                        },
                        enabled = smsConfigured,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = EthioGreenContainer,
                            contentColor = Color.White,
                            disabledContainerColor = SurfaceContainerHigh,
                            disabledContentColor = MaterialTheme.colorScheme.onSurfaceVariant
                        ),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 60.dp)
                            .testTag("police_help_sms_button")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.Message, contentDescription = null)
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = Loc.policeSmsButton(isAm),
                                fontWeight = FontWeight.Bold,
                                fontSize = 15.sp
                            )
                            Text(
                                text = if (smsConfigured) {
                                    Loc.policeSmsSubReady(isAm)
                                } else {
                                    Loc.policeSmsDisabledNote(isAm)
                                },
                                fontSize = 11.sp
                            )
                        }
                    }
                }
            }

            // SMS Message Preview Card
            item {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = SurfaceContainerLow,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.surfaceContainerHighest),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = Loc.policeSmsPreviewTitle(isAm),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = smsBody,
                            fontSize = 12.sp,
                            lineHeight = 18.sp,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.testTag("police_sms_preview_text")
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DetailRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            fontSize = 12.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = value,
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}

private fun buildPoliceSmsBody(
    denomination: String,
    serial: String,
    time: String,
    mapLink: String?,
    manualPlace: String
): String {
    val lines = mutableListOf(
        "ETB Verify - Possible Counterfeit Report",
        "Denomination: $denomination",
        "Serial: $serial",
        "Time: $time"
    )
    if (manualPlace.isNotBlank()) {
        lines.add("Place: $manualPlace")
    }
    if (!mapLink.isNullOrBlank()) {
        lines.add("Map: $mapLink")
    } else if (manualPlace.isBlank()) {
        lines.add("Location: Not provided")
    }
    return lines.joinToString("\n")
}
