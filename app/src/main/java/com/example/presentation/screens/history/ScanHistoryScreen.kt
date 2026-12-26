package com.example.presentation.screens.history

import android.content.Intent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.data.local.ScanRecordEntity
import com.example.presentation.components.GlowingAppBackground
import com.example.presentation.components.StatusBadge
import com.example.presentation.components.TopShieldBar
import com.example.presentation.localization.Loc
import com.example.presentation.localization.LocalAppLanguage
import com.example.ui.theme.*
import java.io.File
import java.text.SimpleDateFormat
import java.util.*

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ScanHistoryScreen(
    scans: List<ScanRecordEntity>,
    onDeleteScan: (Long) -> Unit,
    onBackClick: () -> Unit
) {
    val context = LocalContext.current
    val langManager = LocalAppLanguage.current
    val isAm = langManager.isAmharic()
    val colors = ETBTheme.colors

    var searchQuery by remember { mutableStateOf("") }
    var selectedFilter by remember { mutableStateOf("All") }
    var selectedScanDetail by remember { mutableStateOf<ScanRecordEntity?>(null) }

    val filteredScans = remember(scans, searchQuery, selectedFilter) {
        scans.filter { scan ->
            val matchesQuery = scan.serialNumber.contains(searchQuery, ignoreCase = true) ||
                scan.locationName.contains(searchQuery, ignoreCase = true) ||
                scan.denomination.toString().contains(searchQuery)
            val matchesFilter = when (selectedFilter) {
                "Genuine" -> scan.isGenuine
                "Suspect" -> !scan.isGenuine
                else -> true
            }
            matchesQuery && matchesFilter
        }
    }

    val dateFormat = remember { SimpleDateFormat("dd MMM, HH:mm", Locale.getDefault()) }

    GlowingAppBackground {
        Scaffold(
            topBar = {
                TopShieldBar(
                    title = Loc.scanHistory(isAm),
                    // [AM-REVIEW]
                    subtitle = if (isAm) "${scans.size} የተቀመጡ ፍተሻዎች" else "${scans.size} saved checks",
                    showBack = true,
                    onBackClick = onBackClick,
                    actions = {
                        IconButton(
                            onClick = {
                                val summary = buildString {
                                    appendLine("ETB Verify — Scan History")
                                    appendLine("Total: ${scans.size}")
                                    appendLine("Genuine: ${scans.count { it.isGenuine }}")
                                    appendLine("Suspect: ${scans.count { !it.isGenuine }}")
                                    scans.take(15).forEach {
                                        appendLine("- ${it.denomination} ETB | ${if (it.isGenuine) "Genuine" else "Suspect"} | ${it.serialNumber.ifBlank { "No serial" }}")
                                    }
                                }
                                val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                    type = "text/plain"
                                    putExtra(Intent.EXTRA_SUBJECT, "ETB Verify Scan History")
                                    putExtra(Intent.EXTRA_TEXT, summary)
                                }
                                context.startActivity(Intent.createChooser(shareIntent, "Share Scan History"))
                            },
                            modifier = Modifier.testTag("export_audit_button")
                        ) {
                            Icon(Icons.Outlined.Share, contentDescription = "Share history", tint = colors.textPrimary)
                        }
                    }
                )
            },
            containerColor = Color.Transparent
        ) { paddingValues ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(paddingValues)
                    .testTag("scan_history_content")
            ) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = {
                        Text(
                            // [AM-REVIEW]
                            text = if (isAm) "በቁጥር ወይም ቦታ ይፈልጉ..." else "Search by serial, note, or place",
                            color = colors.textSecondary
                        )
                    },
                    leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null, tint = colors.textSecondary) },
                    singleLine = true,
                    shape = AppRadius.mediumShape,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = colors.card,
                        unfocusedContainerColor = colors.card,
                        focusedBorderColor = colors.textPrimary,
                        unfocusedBorderColor = colors.border,
                        focusedTextColor = colors.textPrimary,
                        unfocusedTextColor = colors.textPrimary
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = AppSpace.md, vertical = AppSpace.sm)
                        .testTag("history_search_input")
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = AppSpace.md, vertical = AppSpace.xxs),
                    horizontalArrangement = Arrangement.spacedBy(AppSpace.xs)
                ) {
                    val filters = listOf(
                        "All" to (if (isAm) "ሁሉም" else "All"), // [AM-REVIEW]
                        "Genuine" to Loc.genuine(isAm),
                        "Suspect" to Loc.suspect(isAm)
                    )
                    filters.forEach { (key, label) ->
                        val selected = selectedFilter == key
                        Surface(
                            shape = AppRadius.pillShape,
                            color = if (selected) BrandLime else Color.Transparent,
                            border = BorderStroke(1.dp, if (selected) BrandLime else colors.border),
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .height(40.dp)
                                .clip(AppRadius.pillShape)
                                .clickable { selectedFilter = key }
                        ) {
                            Box(
                                modifier = Modifier.padding(horizontal = AppSpace.md),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = label,
                                    color = if (selected) BrandInk else colors.textPrimary,
                                    style = MaterialTheme.typography.labelMedium.copy(
                                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
                                    )
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(AppSpace.sm))
                HorizontalDivider(color = colors.border, thickness = 1.dp)

                if (filteredScans.isEmpty()) {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(AppSpace.xs),
                            modifier = Modifier.padding(AppSpace.xl)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.History,
                                contentDescription = null,
                                tint = colors.textSecondary,
                                modifier = Modifier.size(36.dp)
                            )
                            Text(
                                // [AM-REVIEW]
                                text = if (isAm) "ምንም የተቀመጠ ፍተሻ የለም" else "No matching checks",
                                style = MaterialTheme.typography.titleMedium,
                                color = colors.textPrimary
                            )
                            Text(
                                // [AM-REVIEW]
                                text = if (isAm) "ሌላ ማጣሪያ ይሞክሩ ወይም አዲስ ብር ይፈትሹ።" else "Try another filter or scan a new note.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = colors.textSecondary
                            )
                        }
                    }
                } else {
                    LazyColumn {
                        itemsIndexed(filteredScans, key = { _, scan -> scan.id }) { index, scan ->
                            val thumbRes = if (scan.denomination == 100) R.drawable.etb_100_front else R.drawable.etb_200_front
                            val photoFile = remember(scan.imageUri) {
                                if (scan.imageUri.isNotBlank()) File(scan.imageUri).takeIf { it.exists() } else null
                            }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .minimumInteractiveComponentSize()
                                    .clickable { selectedScanDetail = scan }
                                    .padding(horizontal = AppSpace.md, vertical = AppSpace.sm),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                if (photoFile != null) {
                                    AsyncImage(
                                        model = photoFile,
                                        contentDescription = "${scan.denomination} ETB scan photo",
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier
                                            .size(width = 64.dp, height = 40.dp)
                                            .clip(AppRadius.smallShape)
                                            .border(1.dp, colors.border, AppRadius.smallShape)
                                    )
                                } else {
                                    Image(
                                        painter = painterResource(id = thumbRes),
                                        contentDescription = "${scan.denomination} ETB",
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier
                                            .size(width = 64.dp, height = 40.dp)
                                            .clip(AppRadius.smallShape)
                                            .border(1.dp, colors.border, AppRadius.smallShape)
                                    )
                                }
                                Spacer(modifier = Modifier.width(AppSpace.sm))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = if (isAm) "${scan.denomination} ብር" else "${scan.denomination} ETB",
                                        style = MaterialTheme.typography.titleSmall.tabular(),
                                        color = colors.textPrimary
                                    )
                                    Text(
                                        text = dateFormat.format(Date(scan.timestamp)),
                                        style = MaterialTheme.typography.bodySmall.tabular(),
                                        color = colors.textSecondary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                StatusBadge(isGenuine = scan.isGenuine)
                            }
                            if (index < filteredScans.lastIndex) {
                                HorizontalDivider(
                                    color = colors.border,
                                    thickness = 1.dp,
                                    modifier = Modifier.padding(horizontal = AppSpace.md)
                                )
                            } else {
                                HorizontalDivider(color = colors.border, thickness = 1.dp)
                            }
                        }
                    }
                }
            }
        }
    }

    selectedScanDetail?.let { scan ->
        ModalBottomSheet(
            onDismissRequest = { selectedScanDetail = null },
            containerColor = colors.card,
            shape = RoundedCornerShape(topStart = AppRadius.lg, topEnd = AppRadius.lg)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = AppSpace.md)
                    .padding(bottom = AppSpace.xl),
                verticalArrangement = Arrangement.spacedBy(AppSpace.sm)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (isAm) "${scan.denomination} ብር" else "${scan.denomination} ETB",
                        style = MaterialTheme.typography.titleLarge.tabular(),
                        color = colors.textPrimary
                    )
                    StatusBadge(isGenuine = scan.isGenuine)
                }
                HorizontalDivider(color = colors.border, thickness = 1.dp)
                val detailPhotoFile = remember(scan.imageUri) {
                    if (scan.imageUri.isNotBlank()) File(scan.imageUri).takeIf { it.exists() } else null
                }
                if (detailPhotoFile != null) {
                    AsyncImage(
                        model = detailPhotoFile,
                        contentDescription = if (isAm) "የተነሳው የብር ፎቶ" else "Captured banknote photo",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(180.dp)
                            .clip(AppRadius.mediumShape)
                            .border(1.dp, colors.border, AppRadius.mediumShape)
                    )
                }
                Text(
                    text = "${if (isAm) "ተከታታይ ቁጥር" else "Serial"}: ${scan.serialNumber.ifBlank { if (isAm) "አልተገኘም" else "Not found" }}",
                    style = MaterialTheme.typography.bodyMedium.tabular(),
                    color = colors.textPrimary
                )
                Text(
                    text = "${if (isAm) "ሰዓት" else "Time"}: ${dateFormat.format(Date(scan.timestamp))}",
                    style = MaterialTheme.typography.bodyMedium.tabular(),
                    color = colors.textSecondary
                )
                if (scan.defectsSummary.isNotBlank()) {
                    Text(
                        text = scan.defectsSummary,
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textSecondary
                    )
                }
                Spacer(modifier = Modifier.height(AppSpace.xs))
                OutlinedButton(
                    onClick = {
                        onDeleteScan(scan.id)
                        selectedScanDetail = null
                    },
                    border = BorderStroke(1.dp, colors.suspectBorder),
                    shape = AppRadius.mediumShape,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                ) {
                    Icon(Icons.Outlined.Delete, contentDescription = null, tint = colors.suspectFg)
                    Spacer(modifier = Modifier.width(AppSpace.xs))
                    // [AM-REVIEW]
                    Text(if (isAm) "ሰርዝ" else "Delete check", color = colors.suspectFg, style = MaterialTheme.typography.labelLarge)
                }
            }
        }
    }
}
