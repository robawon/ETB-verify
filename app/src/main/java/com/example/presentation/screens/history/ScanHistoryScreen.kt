package com.example.presentation.screens.history

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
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
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.R
import com.example.data.local.ScanRecordEntity
import com.example.domain.export.exportScanHistoryCsv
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
    onNavigateToScan: () -> Unit = {},
    onCheckSerial: (String) -> Unit = {},
    onReportScan: (ScanRecordEntity) -> Unit = {},
    onBackClick: () -> Unit
) {
    val context = LocalContext.current
    val langManager = LocalAppLanguage.current
    val isAm = langManager.isAmharic()
    val colors = ETBTheme.colors

    var searchQuery by remember { mutableStateOf("") }
    var statusFilter by remember { mutableStateOf(HistoryStatusFilter.ALL) }
    var denomFilter by remember { mutableStateOf(HistoryDenomFilter.ALL) }
    var selectedScanDetail by remember { mutableStateOf<ScanRecordEntity?>(null) }

    val totalSummary = remember(scans) { computeScanHistorySummary(scans) }
    val filteredScans = remember(scans, searchQuery, statusFilter, denomFilter) {
        filterHistoryScans(scans, searchQuery, statusFilter, denomFilter)
    }
    val groupedScans = remember(filteredScans) { groupScansByDate(filteredScans) }

    val dateFormat = remember { SimpleDateFormat("dd MMM, HH:mm", Locale.getDefault()) }

    GlowingAppBackground {
        Scaffold(
            topBar = {
                TopShieldBar(
                    title = Loc.scanHistory(isAm),
                    subtitle = if (isAm) "${scans.size} የተቀመጡ ፍተሻዎች" else "${scans.size} saved check${if (scans.size == 1) "" else "s"}",
                    showBack = true,
                    onBackClick = onBackClick,
                    actions = {
                        IconButton(
                            onClick = { exportScanHistoryCsv(context, scans, isAm) },
                            modifier = Modifier.testTag("export_audit_button")
                        ) {
                            Icon(
                                Icons.Outlined.FileDownload,
                                contentDescription = if (isAm) "ታሪክ ላክ" else "Export history",
                                tint = colors.textPrimary
                            )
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
                    .testTag("scan_history_content"),
                contentPadding = PaddingValues(
                    top = AppSpace.sm,
                    bottom = AppSpace.xl
                ),
                verticalArrangement = Arrangement.spacedBy(AppSpace.sm)
            ) {
                // 1) Overview Donut + Denomination Split + 7-Day Activity Diagram
                item(key = "overview_diagram") {
                    HistoryOverviewDiagramCard(
                        summary = totalSummary,
                        isAm = isAm,
                        modifier = Modifier.padding(horizontal = AppSpace.md)
                    )
                }

                // 2) Search bar (supports serial number, defects, note value, location)
                item(key = "search_bar") {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        placeholder = {
                            Text(
                                text = if (isAm) "በመጠን፣ ቦታ ወይም ተከታታይ ቁጥር..." else "Search note, place, or serial",
                                color = colors.textSecondary
                            )
                        },
                        leadingIcon = {
                            Icon(
                                Icons.Outlined.Search,
                                contentDescription = null,
                                tint = colors.textSecondary
                            )
                        },
                        trailingIcon = {
                            if (searchQuery.isNotEmpty()) {
                                IconButton(
                                    onClick = { searchQuery = "" },
                                    modifier = Modifier.testTag("history_clear_search_button")
                                ) {
                                    Icon(
                                        Icons.Outlined.Close,
                                        contentDescription = if (isAm) "ፍለጋ አጽዳ" else "Clear search",
                                        tint = colors.textSecondary
                                    )
                                }
                            }
                        },
                        singleLine = true,
                        shape = AppRadius.mediumShape,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = colors.card,
                            unfocusedContainerColor = colors.card,
                            focusedBorderColor = if (colors.isDark) BrandLime else colors.textPrimary,
                            unfocusedBorderColor = colors.border,
                            focusedTextColor = colors.textPrimary,
                            unfocusedTextColor = colors.textPrimary
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = AppSpace.md)
                            .testTag("history_search_input")
                    )
                }

                // 3) Status + Denomination Filter Chips
                item(key = "filter_chips") {
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = AppSpace.md),
                        horizontalArrangement = Arrangement.spacedBy(AppSpace.xs),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        item {
                            HistoryFilterChip(
                                label = if (isAm) "ሁሉም" else "All",
                                selected = statusFilter == HistoryStatusFilter.ALL,
                                onClick = { statusFilter = HistoryStatusFilter.ALL },
                                testTag = "history_filter_all"
                            )
                        }
                        item {
                            HistoryFilterChip(
                                label = Loc.genuine(isAm),
                                selected = statusFilter == HistoryStatusFilter.GENUINE,
                                onClick = { statusFilter = HistoryStatusFilter.GENUINE },
                                testTag = "history_filter_genuine"
                            )
                        }
                        item {
                            HistoryFilterChip(
                                label = Loc.suspect(isAm),
                                selected = statusFilter == HistoryStatusFilter.SUSPECT,
                                onClick = { statusFilter = HistoryStatusFilter.SUSPECT },
                                testTag = "history_filter_suspect"
                            )
                        }
                        item {
                            Box(
                                modifier = Modifier
                                    .padding(horizontal = 4.dp)
                                    .size(width = 1.dp, height = 22.dp)
                                    .background(colors.border)
                            )
                        }
                        item {
                            HistoryFilterChip(
                                label = "100 ETB",
                                selected = denomFilter == HistoryDenomFilter.ETB_100,
                                onClick = {
                                    denomFilter = if (denomFilter == HistoryDenomFilter.ETB_100) {
                                        HistoryDenomFilter.ALL
                                    } else {
                                        HistoryDenomFilter.ETB_100
                                    }
                                },
                                testTag = "history_filter_100"
                            )
                        }
                        item {
                            HistoryFilterChip(
                                label = "200 ETB",
                                selected = denomFilter == HistoryDenomFilter.ETB_200,
                                onClick = {
                                    denomFilter = if (denomFilter == HistoryDenomFilter.ETB_200) {
                                        HistoryDenomFilter.ALL
                                    } else {
                                        HistoryDenomFilter.ETB_200
                                    }
                                },
                                testTag = "history_filter_200"
                            )
                        }
                    }
                }

                // 4) Empty state OR Date-grouped Scan List
                if (filteredScans.isEmpty()) {
                    item(key = "empty_state") {
                        ScanHistoryEmptyStateCard(
                            hasAnyScans = scans.isNotEmpty(),
                            isAm = isAm,
                            onScanNote = onNavigateToScan,
                            onResetFilters = {
                                searchQuery = ""
                                statusFilter = HistoryStatusFilter.ALL
                                denomFilter = HistoryDenomFilter.ALL
                            },
                            modifier = Modifier.padding(horizontal = AppSpace.md, vertical = AppSpace.xs)
                        )
                    }
                } else {
                    groupedScans.forEach { (group, groupItems) ->
                        item(key = "header_${group.name}") {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = AppSpace.md)
                                    .padding(top = AppSpace.xs),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = when (group) {
                                        HistoryDateGroup.TODAY -> if (isAm) "ዛሬ" else "Today"
                                        HistoryDateGroup.YESTERDAY -> if (isAm) "ትናንት" else "Yesterday"
                                        HistoryDateGroup.EARLIER -> if (isAm) "ቀደም ሲል" else "Earlier"
                                    },
                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                    color = colors.textPrimary
                                )
                                Text(
                                    text = if (isAm) "${groupItems.size} ፍተሻ" else "${groupItems.size} item${if (groupItems.size == 1) "" else "s"}",
                                    style = MaterialTheme.typography.labelSmall.tabular(),
                                    color = colors.textSecondary
                                )
                            }
                        }

                        itemsIndexed(
                            items = groupItems,
                            key = { _, scan -> "scan_${scan.id}" }
                        ) { _, scan ->
                            HistoryScanRowCard(
                                scan = scan,
                                isAm = isAm,
                                dateFormat = dateFormat,
                                onClick = { selectedScanDetail = scan },
                                modifier = Modifier.padding(horizontal = AppSpace.md)
                            )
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
            shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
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
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold).tabular(),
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

                // Compact detail metrics row
                Surface(
                    shape = AppRadius.mediumShape,
                    color = colors.cardSubtle,
                    border = BorderStroke(1.dp, colors.border),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(AppSpace.sm),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        DetailInfoRow(
                            label = if (isAm) "ሰዓት" else "Time",
                            value = dateFormat.format(Date(scan.timestamp))
                        )
                        DetailInfoRow(
                            label = if (isAm) "እርግጠኝነት" else "Confidence",
                            value = "${(scan.confidence * 100).toInt()}%"
                        )
                        if (scan.serialNumber.isNotBlank()) {
                            DetailInfoRow(
                                label = if (isAm) "ተከታታይ ቁጥር" else "Serial",
                                value = scan.serialNumber
                            )
                        }
                        if (scan.locationName.isNotBlank()) {
                            DetailInfoRow(
                                label = if (isAm) "ቦታ" else "Location",
                                value = scan.locationName
                            )
                        }
                    }
                }

                if (scan.defectsSummary.isNotBlank()) {
                    Text(
                        text = scan.defectsSummary,
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textSecondary
                    )
                }

                Spacer(modifier = Modifier.height(AppSpace.xxs))

                if (scan.serialNumber.isNotBlank()) {
                    OutlinedButton(
                        onClick = {
                            val serial = scan.serialNumber
                            selectedScanDetail = null
                            onCheckSerial(serial)
                        },
                        border = BorderStroke(1.dp, colors.border),
                        shape = AppRadius.mediumShape,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("history_detail_check_serial_button")
                    ) {
                        Icon(
                            Icons.Outlined.ManageSearch,
                            contentDescription = null,
                            tint = colors.textPrimary,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(AppSpace.xs))
                        Text(
                            text = if (isAm) "ተከታታይ ቁጥር አረጋግጥ" else "Check serial number",
                            color = colors.textPrimary,
                            style = MaterialTheme.typography.labelLarge
                        )
                    }
                }

                if (!scan.isGenuine) {
                    Button(
                        onClick = {
                            selectedScanDetail = null
                            onReportScan(scan)
                        },
                        shape = AppRadius.mediumShape,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = BrandLime,
                            contentColor = BrandInk
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("history_detail_report_button")
                    ) {
                        Icon(
                            Icons.Outlined.ReportProblem,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(AppSpace.xs))
                        Text(
                            text = if (isAm) "ይህን ብር ሪፖርት አድርግ" else "Report this note",
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold)
                        )
                    }
                }

                OutlinedButton(
                    onClick = {
                        onDeleteScan(scan.id)
                        selectedScanDetail = null
                    },
                    border = BorderStroke(1.dp, colors.suspectBorder),
                    shape = AppRadius.mediumShape,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("history_detail_delete_button")
                ) {
                    Icon(
                        Icons.Outlined.Delete,
                        contentDescription = null,
                        tint = colors.suspectFg,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(AppSpace.xs))
                    Text(
                        text = if (isAm) "ሰርዝ" else "Delete check",
                        color = colors.suspectFg,
                        style = MaterialTheme.typography.labelLarge
                    )
                }
            }
        }
    }
}

@Composable
private fun HistoryFilterChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    testTag: String
) {
    val colors = ETBTheme.colors
    Surface(
        shape = AppRadius.pillShape,
        color = if (selected) BrandLime else Color.Transparent,
        border = BorderStroke(1.dp, if (selected) BrandLime else colors.border),
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .height(40.dp)
            .clip(AppRadius.pillShape)
            .clickable(onClick = onClick)
            .testTag(testTag)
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
                ),
                maxLines = 1
            )
        }
    }
}

@Composable
private fun HistoryScanRowCard(
    scan: ScanRecordEntity,
    isAm: Boolean,
    dateFormat: SimpleDateFormat,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = ETBTheme.colors
    val thumbRes = if (scan.denomination == 100) R.drawable.etb_100_front else R.drawable.etb_200_front
    val photoFile = remember(scan.imageUri) {
        if (scan.imageUri.isNotBlank()) File(scan.imageUri).takeIf { it.exists() } else null
    }

    val subtitleParts = buildList {
        add(dateFormat.format(Date(scan.timestamp)))
        if (scan.serialNumber.isNotBlank()) add(scan.serialNumber)
        else if (scan.locationName.isNotBlank()) add(scan.locationName)
    }

    Surface(
        shape = AppRadius.largeShape,
        color = colors.card,
        border = BorderStroke(1.dp, colors.border),
        modifier = modifier
            .fillMaxWidth()
            .clip(AppRadius.largeShape)
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = AppSpace.sm, vertical = AppSpace.sm),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (photoFile != null) {
                AsyncImage(
                    model = photoFile,
                    contentDescription = "${scan.denomination} ETB scan photo",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(width = 64.dp, height = 42.dp)
                        .clip(AppRadius.smallShape)
                        .border(1.dp, colors.border, AppRadius.smallShape)
                )
            } else {
                Image(
                    painter = painterResource(id = thumbRes),
                    contentDescription = "${scan.denomination} ETB",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(width = 64.dp, height = 42.dp)
                        .clip(AppRadius.smallShape)
                        .border(1.dp, colors.border, AppRadius.smallShape)
                )
            }

            Spacer(modifier = Modifier.width(AppSpace.sm))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = if (isAm) "${scan.denomination} ብር" else "${scan.denomination} ETB",
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold).tabular(),
                    color = colors.textPrimary
                )
                Text(
                    text = subtitleParts.joinToString(" · "),
                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp).tabular(),
                    color = colors.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Spacer(modifier = Modifier.width(AppSpace.xs))
            StatusBadge(isGenuine = scan.isGenuine)
        }
    }
}

@Composable
private fun DetailInfoRow(
    label: String,
    value: String
) {
    val colors = ETBTheme.colors
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = colors.textSecondary
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold).tabular(),
            color = colors.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
