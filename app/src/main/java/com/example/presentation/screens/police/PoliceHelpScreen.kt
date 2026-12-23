package com.example.presentation.screens.police

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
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
import com.example.core.config.PoliceConfig
import com.example.domain.model.ClassificationResult
import com.example.presentation.components.LocationPermissionStatus
import com.example.presentation.components.TopShieldBar
import com.example.presentation.components.getCurrentLatLng
import com.example.presentation.components.hasLocationPermission
import com.example.presentation.components.isLocationEnabled
import com.example.presentation.components.rememberLocationPermissionRequester
import com.example.presentation.localization.Loc
import com.example.presentation.localization.LocalAppLanguage
import com.example.ui.theme.EthioGreen
import com.example.ui.theme.EthioRed
import com.example.ui.theme.SurfaceContainerLowest
import kotlinx.coroutines.launch
import java.util.Locale

private enum class GpsFetchState {
    IDLE,
    LOADING,
    AVAILABLE,
    GPS_OFF,
    PERMISSION_REQUIRED,
    UNAVAILABLE
}

/**
 * Emergency Police Help screen shown from counterfeit banknote results.
 * Never calls or sends SMS automatically; always keeps Call Police unblocked
 * while high-accuracy location loads.
 */
@Composable
fun PoliceHelpScreen(
    result: ClassificationResult,
    onBackClick: () -> Unit
) {
    val context = LocalContext.current
    val langManager = LocalAppLanguage.current
    val isAm = langManager.isAmharic()
    val scope = rememberCoroutineScope()

    var placeName by remember { mutableStateOf("") }
    var latLng by remember { mutableStateOf<Pair<Double, Double>?>(null) }
    var gpsState by remember { mutableStateOf(GpsFetchState.IDLE) }

    val smsConfigured = remember { PoliceConfig.isSmsConfigured() }
    val formattedTime = remember(result.timestamp) { PoliceConfig.formatTimestamp(result.timestamp) }

    fun fetchHighAccuracyLocation() {
        if (!hasLocationPermission(context)) {
            gpsState = GpsFetchState.PERMISSION_REQUIRED
            return
        }
        if (!isLocationEnabled(context)) {
            gpsState = GpsFetchState.GPS_OFF
            return
        }
        gpsState = GpsFetchState.LOADING
        scope.launch {
            val coords = runCatching {
                getCurrentLatLng(context, highAccuracy = true)
            }.getOrNull()
            if (coords != null) {
                latLng = coords
                gpsState = GpsFetchState.AVAILABLE
            } else {
                gpsState = if (!isLocationEnabled(context)) {
                    GpsFetchState.GPS_OFF
                } else {
                    GpsFetchState.UNAVAILABLE
                }
            }
        }
    }

    val requestLocationPermission = rememberLocationPermissionRequester { status ->
        if (status == LocationPermissionStatus.GRANTED) {
            fetchHighAccuracyLocation()
        } else {
            gpsState = GpsFetchState.PERMISSION_REQUIRED
        }
    }

    LaunchedEffect(Unit) {
        if (hasLocationPermission(context)) {
            fetchHighAccuracyLocation()
        } else {
            gpsState = GpsFetchState.PERMISSION_REQUIRED
        }
    }

    val smsBody = remember(result, placeName, latLng) {
        PoliceConfig.buildPoliceSmsBody(
            denomination = result.denomination,
            serialNumber = result.serialNumber,
            timestampMs = result.timestamp,
            placeName = placeName,
            lat = latLng?.first,
            lng = latLng?.second
        )
    }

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
                .testTag("police_help_screen"),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Mandatory safety warning card
            item {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = Color(0xFFFFEBEE),
                    border = BorderStroke(1.5.dp, EthioRed),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("police_safety_warning_card")
                ) {
                    Row(
                        modifier = Modifier.padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(EthioRed),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.Warning,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(24.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Text(
                            text = Loc.policeSafetyWarning(isAm),
                            color = Color(0xFF7F0000),
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold,
                            lineHeight = 20.sp,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            // Primary action buttons — NEVER blocked while GPS is loading
            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button(
                        onClick = {
                            val dialIntent = Intent(
                                Intent.ACTION_DIAL,
                                Uri.parse("tel:${PoliceConfig.POLICE_CALL_NUMBER}")
                            )
                            try {
                                context.startActivity(dialIntent)
                            } catch (_: ActivityNotFoundException) {
                                Toast.makeText(context, Loc.noDialerApp(isAm), Toast.LENGTH_LONG).show()
                            } catch (_: Exception) {
                                Toast.makeText(context, Loc.noDialerApp(isAm), Toast.LENGTH_LONG).show()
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
                            .testTag("police_call_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Phone,
                            contentDescription = null,
                            tint = Color.White
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .padding(vertical = 4.dp)
                        ) {
                            Text(
                                text = Loc.callPoliceButton(isAm),
                                fontWeight = FontWeight.Bold,
                                fontSize = 15.sp,
                                color = Color.White
                            )
                            Text(
                                text = Loc.callPoliceSub(isAm),
                                fontSize = 11.sp,
                                color = Color(0xFFFFCDD2)
                            )
                        }
                    }

                    Button(
                        onClick = {
                            val smsIntent = Intent(
                                Intent.ACTION_SENDTO,
                                Uri.parse("smsto:${Uri.encode(PoliceConfig.POLICE_SMS_NUMBER)}")
                            ).apply {
                                putExtra("sms_body", smsBody)
                            }
                            try {
                                context.startActivity(smsIntent)
                            } catch (_: ActivityNotFoundException) {
                                Toast.makeText(context, Loc.noSmsApp(isAm), Toast.LENGTH_LONG).show()
                            } catch (_: Exception) {
                                Toast.makeText(context, Loc.noSmsApp(isAm), Toast.LENGTH_LONG).show()
                            }
                        },
                        enabled = smsConfigured,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = Color.White,
                            disabledContainerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                            disabledContentColor = MaterialTheme.colorScheme.onSurfaceVariant
                        ),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 60.dp)
                            .testTag("police_send_sms_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Sms,
                            contentDescription = null
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .padding(vertical = 4.dp)
                        ) {
                            Text(
                                text = Loc.sendSmsButton(isAm),
                                fontWeight = FontWeight.Bold,
                                fontSize = 15.sp
                            )
                            Text(
                                text = Loc.sendSmsSub(isAm),
                                fontSize = 11.sp
                            )
                        }
                    }

                    if (!smsConfigured) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 4.dp)
                                .testTag("police_sms_disabled_notice")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Info,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.outline,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = Loc.smsNotConfigured(isAm),
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            // Location card (always shows optional place name field even when GPS succeeds)
            item {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = SurfaceContainerLowest,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.surfaceContainerHighest),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("police_location_card")
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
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
                                    tint = EthioGreen,
                                    modifier = Modifier.size(20.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = Loc.yourLocation(isAm),
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 15.sp
                                )
                            }

                            TextButton(
                                onClick = {
                                    if (hasLocationPermission(context)) {
                                        fetchHighAccuracyLocation()
                                    } else {
                                        requestLocationPermission()
                                    }
                                },
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("police_refresh_location_button")
                            ) {
                                Icon(
                                    imageVector = if (hasLocationPermission(context)) {
                                        Icons.Default.MyLocation
                                    } else {
                                        Icons.Default.GpsFixed
                                    },
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = if (hasLocationPermission(context)) {
                                        Loc.refreshLocation(isAm)
                                    } else {
                                        Loc.allowLocation(isAm)
                                    },
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }

                        // GPS status readout
                        when (gpsState) {
                            GpsFetchState.LOADING -> {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.testTag("police_gps_loading")
                                ) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(18.dp),
                                        strokeWidth = 2.dp
                                    )
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Text(
                                        text = Loc.gpsLoading(isAm),
                                        fontSize = 13.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            GpsFetchState.AVAILABLE -> {
                                val coords = latLng
                                if (coords != null) {
                                    val coordText = String.format(
                                        Locale.US,
                                        "%.6f, %.6f",
                                        coords.first,
                                        coords.second
                                    )
                                    val mapLink = PoliceConfig.buildMapLink(coords.first, coords.second)
                                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                        DetailRow(
                                            label = Loc.coordinatesLabel(isAm),
                                            value = coordText
                                        )
                                        DetailRow(
                                            label = Loc.mapLinkLabel(isAm),
                                            value = mapLink
                                        )
                                    }
                                }
                            }
                            GpsFetchState.GPS_OFF -> {
                                StatusBanner(
                                    text = Loc.gpsOffMessage(isAm),
                                    containerColor = Color(0xFFFFF8E1),
                                    contentColor = Color(0xFF7A5900)
                                )
                            }
                            GpsFetchState.PERMISSION_REQUIRED -> {
                                StatusBanner(
                                    text = Loc.gpsPermissionNeeded(isAm),
                                    containerColor = Color(0xFFFFF8E1),
                                    contentColor = Color(0xFF7A5900)
                                )
                            }
                            GpsFetchState.UNAVAILABLE -> {
                                StatusBanner(
                                    text = Loc.gpsUnavailable(isAm),
                                    containerColor = Color(0xFFFFF8E1),
                                    contentColor = Color(0xFF7A5900)
                                )
                            }
                            GpsFetchState.IDLE -> Unit
                        }

                        // Always-visible optional place name field
                        OutlinedTextField(
                            value = placeName,
                            onValueChange = { placeName = it },
                            label = { Text(Loc.placeNameLabel(isAm)) },
                            placeholder = { Text(Loc.placeNamePlaceholder(isAm)) },
                            supportingText = { Text(Loc.placeNameHelper(isAm)) },
                            singleLine = false,
                            maxLines = 2,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("police_place_name_input")
                        )
                    }
                }
            }

            // Suspected banknote details card
            item {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = SurfaceContainerLowest,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.surfaceContainerHighest),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("police_note_details_card")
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
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = Loc.suspectedNoteDetails(isAm),
                                fontWeight = FontWeight.Bold,
                                fontSize = 15.sp
                            )
                        }

                        DetailRow(
                            label = Loc.denominationLabel(isAm),
                            value = if (result.denomination > 0) "${result.denomination} ETB" else "Unknown"
                        )
                        DetailRow(
                            label = Loc.serialLabel(isAm),
                            value = result.serialNumber.ifBlank { Loc.notDetected(isAm) }
                        )
                        DetailRow(
                            label = Loc.timeLabel(isAm),
                            value = formattedTime
                        )
                    }
                }
            }

            // SMS body preview
            item {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("police_sms_preview_card")
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = Loc.smsPreviewLabel(isAm),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.outline
                        )
                        Text(
                            text = smsBody,
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            lineHeight = 17.sp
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
        verticalAlignment = Alignment.Top
    ) {
        Text(
            text = label,
            fontSize = 12.sp,
            color = MaterialTheme.colorScheme.outline,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.padding(end = 12.dp)
        )
        Text(
            text = value,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f),
            textAlign = androidx.compose.ui.text.style.TextAlign.End
        )
    }
}

@Composable
private fun StatusBanner(
    text: String,
    containerColor: Color,
    contentColor: Color
) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = containerColor,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Default.LocationOff,
                contentDescription = null,
                tint = contentColor,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = text,
                fontSize = 12.sp,
                color = contentColor,
                lineHeight = 16.sp
            )
        }
    }
}
