package com.example.presentation.screens.settings

import android.text.format.Formatter
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.outlined.Logout
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.BuildConfig
import com.example.data.local.AppDatabase
import com.example.data.local.CloudVisionPreferences
import com.example.data.local.PaymentCheckStore
import com.example.domain.export.exportAllHistoryCsv
import com.example.domain.storage.ScanPhotoStorageStats
import com.example.domain.storage.clearAllScanPhotos
import com.example.domain.storage.getScanPhotosStats
import com.example.presentation.components.GlowingAppBackground
import com.example.presentation.components.TopShieldBar
import com.example.presentation.localization.LocalAppLanguage
import com.example.ui.theme.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Account & Settings screen showing Google account info, live cloud sync stats,
 * local photo storage cleanup, theme/language preferences, sign out, and account deletion.
 */
@Composable
fun SettingsScreen(
    displayName: String?,
    email: String?,
    photoUrl: String?,
    syncedScansCount: Int,
    incidentsCount: Int,
    pendingReportsCount: Int = 0,
    isCloudEnabled: Boolean = false,
    isSyncLoading: Boolean,
    syncErrorMessage: String?,
    isBusy: Boolean,
    onRefreshSync: () -> Unit,
    onOpenPolicyCenter: () -> Unit,
    onSignOut: () -> Unit,
    onDeleteAccount: suspend () -> Result<Unit>,
    onBackClick: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val langManager = LocalAppLanguage.current
    val themeManager = LocalAppTheme.current
    val isAm = langManager.isAmharic()
    val colors = ETBTheme.colors

    var photoStats by remember { mutableStateOf(ScanPhotoStorageStats(0, 0L)) }
    var showSignOutDialog by remember { mutableStateOf(false) }
    var showClearPhotosDialog by remember { mutableStateOf(false) }
    var showDeleteAccountDialog by remember { mutableStateOf(false) }
    var isDeleting by remember { mutableStateOf(false) }
    var inlineMessage by remember { mutableStateOf<String?>(null) }
    var inlineError by remember { mutableStateOf<String?>(null) }
    val cloudVisionPrefs = remember(context) { CloudVisionPreferences(context) }
    var cloudVisionEnabled by remember { mutableStateOf(cloudVisionPrefs.isCloudVisionEnabled()) }
    var isExportingHistory by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        photoStats = withContext(Dispatchers.IO) { getScanPhotosStats(context) }
    }

    val safeName = if (isCloudEnabled) {
        displayName?.takeIf { it.isNotBlank() } ?: if (isAm) "የETB Verify ተጠቃሚ" else "ETB Verify User"
    } else {
        if (isAm) "የስልክ ሁነታ" else "Local Mode"
    }
    val safeEmail = if (isCloudEnabled) {
        email?.takeIf { it.isNotBlank() } ?: if (isAm) "በGoogle ተገናኝቷል" else "Connected with Google"
    } else {
        if (isAm) "በስልክ ላይ ይቀመጣል — መግባት አያስፈልግም" else "Saved on this device — no sign-in required"
    }
    val initials = remember(safeName, isCloudEnabled) {
        if (!isCloudEnabled) {
            "EV"
        } else {
            safeName.split(" ")
                .filter { it.isNotBlank() }
                .take(2)
                .joinToString("") { it.first().uppercase() }
                .ifEmpty { "EV" }
        }
    }

    val formattedSize = remember(photoStats.totalBytes, context) {
        Formatter.formatShortFileSize(context, photoStats.totalBytes)
    }

    GlowingAppBackground {
        Scaffold(
            topBar = {
                TopShieldBar(
                    // [AM-REVIEW]
                    title = if (isCloudEnabled) {
                        if (isAm) "መለያና ቅንብሮች" else "Account & Settings"
                    } else {
                        if (isAm) "ቅንብሮች" else "Settings"
                    },
                    subtitle = if (isCloudEnabled) {
                        if (isAm) "ማመሳሰል፣ ገጽታ እና ግላዊነት" else "Sync, preferences & privacy"
                    } else {
                        if (isAm) "ማከማቻ፣ ገጽታ እና ግላዊነት" else "Storage, preferences & privacy"
                    },
                    onBackClick = onBackClick
                )
            },
            containerColor = Color.Transparent
        ) { paddingValues ->
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(paddingValues)
                    .testTag("settings_screen_content"),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                // 1) Profile Hero Card
                item {
                    Surface(
                        shape = RoundedCornerShape(24.dp),
                        color = colors.card,
                        border = BorderStroke(1.dp, colors.border),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(
                                    Brush.linearGradient(
                                        colors = if (colors.isDark) {
                                            listOf(Color(0xFF222B14), Color(0xFF151910))
                                        } else {
                                            listOf(BrandLime.copy(alpha = 0.28f), colors.card)
                                        }
                                    )
                                )
                                .padding(18.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(14.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(60.dp)
                                        .clip(CircleShape)
                                        .background(BrandLime),
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (!photoUrl.isNullOrBlank()) {
                                        AsyncImage(
                                            model = photoUrl,
                                            contentDescription = safeName,
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier.fillMaxSize()
                                        )
                                    } else {
                                        Text(
                                            text = initials,
                                            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.ExtraBold),
                                            color = BrandInk
                                        )
                                    }
                                }

                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = safeName,
                                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                        color = colors.textPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = safeEmail,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = colors.textSecondary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Spacer(modifier = Modifier.height(6.dp))
                                    Surface(
                                        shape = RoundedCornerShape(10.dp),
                                        color = if (syncErrorMessage != null) colors.suspectBg else colors.genuineBg,
                                        border = BorderStroke(
                                            1.dp,
                                            if (syncErrorMessage != null) colors.suspectBorder else colors.genuineBorder
                                        )
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            Icon(
                                                imageVector = when {
                                                    !isCloudEnabled -> Icons.Outlined.PhoneAndroid
                                                    syncErrorMessage != null -> Icons.Outlined.CloudOff
                                                    else -> Icons.Outlined.CloudDone
                                                },
                                                contentDescription = null,
                                                tint = if (isCloudEnabled && syncErrorMessage != null) colors.suspectFg else colors.genuineFg,
                                                modifier = Modifier.size(13.dp)
                                            )
                                            Text(
                                                text = when {
                                                    !isCloudEnabled -> if (isAm) "በስልክ ላይ ማከማቻ" else "On-device storage"
                                                    syncErrorMessage != null -> if (isAm) "የማመሳሰል ስህተት" else "Sync issue"
                                                    isSyncLoading -> if (isAm) "በማመሳሰል ላይ…" else "Syncing…"
                                                    else -> if (isAm) "Google • ቀጥታ ማመሳሰል" else "Google • Live Sync"
                                                },
                                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                                color = if (isCloudEnabled && syncErrorMessage != null) colors.suspectFg else colors.genuineFg
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // Inline status feedback
                if (inlineError != null || inlineMessage != null) {
                    item {
                        val isErr = inlineError != null
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = if (isErr) colors.suspectBg else colors.genuineBg,
                            border = BorderStroke(1.dp, if (isErr) colors.suspectBorder else colors.genuineBorder),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = inlineError ?: inlineMessage.orEmpty(),
                                style = MaterialTheme.typography.bodySmall,
                                color = if (isErr) colors.suspectFg else colors.genuineFg,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                            )
                        }
                    }
                }

                // 2) Cloud Sync & Local Storage
                item {
                    SectionLabel(
                        if (isCloudEnabled) {
                            if (isAm) "ማመሳሰል እና ማከማቻ" else "Cloud Sync & Storage"
                        } else {
                            if (isAm) "ማከማቻ" else "Storage"
                        }
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = colors.card,
                        border = BorderStroke(1.dp, colors.border),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                StatMiniTile(
                                    label = if (isCloudEnabled) {
                                        if (isAm) "ፍተሻዎች" else "Cloud Scans"
                                    } else {
                                        if (isAm) "ፍተሻዎች" else "Saved Scans"
                                    },
                                    value = "$syncedScansCount",
                                    modifier = Modifier.weight(1f)
                                )
                                StatMiniTile(
                                    label = if (isAm) "ሪፖርቶች" else "Reports",
                                    value = "$incidentsCount",
                                    modifier = Modifier.weight(1f)
                                )
                                StatMiniTile(
                                    label = if (isAm) "ፎቶዎች" else "Photos",
                                    value = "${photoStats.fileCount}",
                                    modifier = Modifier.weight(1f)
                                )
                            }

                            if (pendingReportsCount > 0) {
                                Spacer(modifier = Modifier.height(12.dp))
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = colors.amberBg,
                                    border = BorderStroke(1.dp, colors.amberBorder),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("settings_pending_reports_banner")
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.CloudUpload,
                                            contentDescription = null,
                                            tint = colors.amberFg,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Text(
                                            text = if (isAm) {
                                                "$pendingReportsCount ሪፖርት(ዎች) ኢንተርኔት ሲመለስ ለመላክ እየጠበቁ ነው"
                                            } else {
                                                "$pendingReportsCount report(s) queued offline — will auto-retry when connected"
                                            },
                                            style = MaterialTheme.typography.bodySmall,
                                            color = colors.amberFg
                                        )
                                    }
                                }
                            }

                            Spacer(modifier = Modifier.height(14.dp))
                            HorizontalDivider(color = colors.border, thickness = 1.dp)
                            Spacer(modifier = Modifier.height(8.dp))

                            if (isCloudEnabled) {
                                SettingsActionRow(
                                    icon = Icons.Outlined.Sync,
                                    title = if (isAm) "አሁን አመሳስል" else "Sync account now",
                                    subtitle = if (pendingReportsCount > 0) {
                                        if (isAm) {
                                            "የመለያ መረጃዎን ያድሱ እና $pendingReportsCount ሪፖርት(ዎች)ን አሁን ይላኩ"
                                        } else {
                                            "Refresh profile and retry $pendingReportsCount queued report(s) now"
                                        }
                                    } else {
                                        if (isAm) "የመለያ መረጃዎን ከFirestore ጋር ያድሱ" else "Refresh your profile and cloud connection"
                                    },
                                    trailing = {
                                        if (isBusy) {
                                            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = BrandLime)
                                        } else {
                                            Icon(
                                                imageVector = Icons.AutoMirrored.Outlined.KeyboardArrowRight,
                                                contentDescription = null,
                                                tint = colors.textSecondary
                                            )
                                        }
                                    },
                                    onClick = {
                                        inlineError = null
                                        inlineMessage = null
                                        onRefreshSync()
                                    },
                                    testTag = "settings_sync_now_row"
                                )

                                HorizontalDivider(color = colors.border, thickness = 1.dp)
                            }

                            SettingsActionRow(
                                icon = Icons.Outlined.PhotoLibrary,
                                title = if (isAm) "የስልክ ፎቶዎችን አጽዳ" else "Clear local scan photos",
                                subtitle = if (isAm) {
                                    "${photoStats.fileCount} ፎቶዎች ($formattedSize) • በስልክ ላይ ብቻ"
                                } else {
                                    "${photoStats.fileCount} photos ($formattedSize) • On this device only"
                                },
                                trailing = {
                                    Text(
                                        text = if (isAm) "አጽዳ" else "Clear",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = if (photoStats.fileCount > 0) colors.amberFg else colors.textSecondary
                                    )
                                },
                                onClick = {
                                    if (photoStats.fileCount > 0) {
                                        showClearPhotosDialog = true
                                    } else {
                                        inlineMessage = if (isAm) "የሚጸዳ የስልክ ፎቶ የለም።" else "No local scan photos to clear."
                                    }
                                },
                                testTag = "settings_clear_photos_row"
                            )

                            HorizontalDivider(color = colors.border, thickness = 1.dp)

                            SettingsActionRow(
                                icon = Icons.Outlined.FileDownload,
                                title = if (isAm) "ታሪክ ወደ CSV ላክ" else "Export history (CSV)",
                                subtitle = if (isAm) {
                                    "ሁሉንም የብር እና የክፍያ ፍተሻዎች ወደ ፋይል ላክ"
                                } else {
                                    "Share banknote scans & verified payment checks as CSV"
                                },
                                trailing = {
                                    if (isExportingHistory) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(18.dp),
                                            strokeWidth = 2.dp,
                                            color = BrandLime
                                        )
                                    } else {
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Outlined.KeyboardArrowRight,
                                            contentDescription = null,
                                            tint = colors.textSecondary
                                        )
                                    }
                                },
                                onClick = {
                                    if (isExportingHistory) return@SettingsActionRow
                                    isExportingHistory = true
                                    scope.launch {
                                        try {
                                            val scans = withContext(Dispatchers.IO) {
                                                AppDatabase.getInstance(context.applicationContext)
                                                    .scanDao()
                                                    .getAllScans()
                                                    .first()
                                            }
                                            val paymentRecords = withContext(Dispatchers.IO) {
                                                PaymentCheckStore(context.applicationContext).loadRealResults()
                                            }
                                            exportAllHistoryCsv(context, scans, paymentRecords, isAm)
                                        } finally {
                                            isExportingHistory = false
                                        }
                                    }
                                },
                                testTag = "settings_export_history_row"
                            )
                        }
                    }
                }

                // 3) Preferences
                item {
                    SectionLabel(if (isAm) "ምርጫዎች" else "Preferences")
                    Spacer(modifier = Modifier.height(8.dp))
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = colors.card,
                        border = BorderStroke(1.dp, colors.border),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)) {
                            SettingsActionRow(
                                icon = if (themeManager.isDark) Icons.Outlined.DarkMode else Icons.Outlined.LightMode,
                                title = if (isAm) "ጨለማ ገጽታ" else "Dark appearance",
                                subtitle = if (themeManager.isDark) {
                                    if (isAm) "ጨለማ ሁነታ ነቅቷል" else "Dark theme enabled"
                                } else {
                                    if (isAm) "ብርሃን ሁነታ ነቅቷል" else "Light theme enabled"
                                },
                                trailing = {
                                    Switch(
                                        checked = themeManager.isDark,
                                        onCheckedChange = { themeManager.setDarkTheme(it) },
                                        colors = SwitchDefaults.colors(
                                            checkedThumbColor = BrandInk,
                                            checkedTrackColor = BrandLime
                                        ),
                                        modifier = Modifier.testTag("settings_theme_switch")
                                    )
                                },
                                onClick = { themeManager.toggleTheme() },
                                testTag = "settings_theme_row"
                            )

                            HorizontalDivider(color = colors.border, thickness = 1.dp)

                            SettingsActionRow(
                                icon = Icons.Outlined.Translate,
                                title = if (isAm) "ቋንቋ" else "Language",
                                subtitle = if (isAm) "አማርኛ" else "English",
                                trailing = {
                                    Surface(
                                        shape = RoundedCornerShape(10.dp),
                                        color = if (colors.isDark) Color(0xFF252D18) else BrandLime.copy(alpha = 0.3f)
                                    ) {
                                        Text(
                                            text = if (isAm) "EN" else "አማርኛ",
                                            style = MaterialTheme.typography.labelMedium.copy(
                                                fontWeight = FontWeight.SemiBold,
                                                fontFamily = if (isAm) PlusJakartaSans else NotoSansEthiopic
                                            ),
                                            color = if (colors.isDark) BrandLime else BrandInk,
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                        )
                                    }
                                },
                                onClick = { langManager.toggleLanguage() },
                                testTag = "settings_language_row"
                            )

                            HorizontalDivider(color = colors.border, thickness = 1.dp)

                            SettingsActionRow(
                                icon = Icons.Outlined.AutoAwesome,
                                title = if (isAm) "የደመና AI ቅድመ ፍተሻ" else "Cloud AI screening",
                                subtitle = if (isAm) {
                                    "ያልተረጋገጡ ወይም የተጠረጠሩ ብሮችን በደመና AI ለቅድመ እይታ ያረጋግጣል (የመጨረሻ ማረጋገጫ አይደለም)"
                                } else {
                                    "Cross-checks uncertain, mismatched, or suspect notes using Cloud AI over HTTPS. Preliminary visual aid — never final bank proof."
                                },
                                trailing = {
                                    Switch(
                                        checked = cloudVisionEnabled,
                                        onCheckedChange = { enabled ->
                                            cloudVisionEnabled = enabled
                                            cloudVisionPrefs.setCloudVisionEnabled(enabled)
                                        },
                                        colors = SwitchDefaults.colors(
                                            checkedThumbColor = BrandInk,
                                            checkedTrackColor = BrandLime
                                        ),
                                        modifier = Modifier.testTag("settings_cloud_ai_switch")
                                    )
                                },
                                onClick = {
                                    val next = !cloudVisionEnabled
                                    cloudVisionEnabled = next
                                    cloudVisionPrefs.setCloudVisionEnabled(next)
                                },
                                testTag = "settings_cloud_ai_row"
                            )

                            HorizontalDivider(color = colors.border, thickness = 1.dp)

                            SettingsActionRow(
                                icon = Icons.Outlined.Policy,
                                title = if (isAm) "የግላዊነት እና ህግ መመሪያ" else "Privacy & Policy Center",
                                subtitle = if (isAm) "የውሂብ አያያዝ እና ደንቦች" else "How scans & anonymous alerts are handled",
                                trailing = {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Outlined.KeyboardArrowRight,
                                        contentDescription = null,
                                        tint = colors.textSecondary
                                    )
                                },
                                onClick = onOpenPolicyCenter,
                                testTag = "settings_policy_row"
                            )
                        }
                    }
                }

                // 4) Account / Data Actions
                item {
                    SectionLabel(
                        if (isCloudEnabled) {
                            if (isAm) "መለያ" else "Account"
                        } else {
                            if (isAm) "ውሂብ" else "Data"
                        }
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = colors.card,
                        border = BorderStroke(1.dp, colors.border),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)) {
                            if (isCloudEnabled) {
                                SettingsActionRow(
                                    icon = Icons.AutoMirrored.Outlined.Logout,
                                    title = if (isAm) "ከመለያ ውጣ" else "Sign out",
                                    subtitle = if (isAm) "የተመሳሰለ መረጃዎ በደመና ይቀመጣል" else "Your synced data stays safely in the cloud",
                                    trailing = {
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Outlined.KeyboardArrowRight,
                                            contentDescription = null,
                                            tint = colors.textSecondary
                                        )
                                    },
                                    onClick = { showSignOutDialog = true },
                                    testTag = "settings_sign_out_row"
                                )

                                HorizontalDivider(color = colors.border, thickness = 1.dp)
                            }

                            SettingsActionRow(
                                icon = Icons.Outlined.DeleteForever,
                                title = if (isCloudEnabled) {
                                    if (isAm) "መለያ እና ውሂብ ሰርዝ" else "Delete account & data"
                                } else {
                                    if (isAm) "ሁሉንም ውሂብ አጽዳ" else "Clear all saved data"
                                },
                                subtitle = if (isCloudEnabled) {
                                    if (isAm) {
                                        "ሁሉንም የደመና ፍተሻዎች፣ ሪፖርቶች እና መለያዎን እስከመጨረሻው ያጠፋል"
                                    } else {
                                        "Permanently removes cloud scans, reports, alerts & account"
                                    }
                                } else {
                                    if (isAm) {
                                        "ሁሉንም በስልክ ላይ የተቀመጡ ፍተሻዎች፣ ሪፖርቶች እና ፎቶዎች ያጠፋል"
                                    } else {
                                        "Permanently removes saved scans, reports, and local photos"
                                    }
                                },
                                iconTint = colors.suspectFg,
                                titleColor = colors.suspectFg,
                                trailing = {
                                    if (isDeleting) {
                                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = colors.suspectFg)
                                    } else {
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Outlined.KeyboardArrowRight,
                                            contentDescription = null,
                                            tint = colors.suspectFg
                                        )
                                    }
                                },
                                onClick = {
                                    if (!isDeleting) showDeleteAccountDialog = true
                                },
                                testTag = "settings_delete_account_row"
                            )
                        }
                    }
                }

                // 5) Version footer
                item {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = "ETB verify v${BuildConfig.VERSION_NAME}",
                            style = MaterialTheme.typography.labelMedium,
                            color = colors.textSecondary
                        )
                    }
                }
            }
        }
    }

    if (showClearPhotosDialog) {
        AlertDialog(
            onDismissRequest = { showClearPhotosDialog = false },
            containerColor = colors.card,
            titleContentColor = colors.textPrimary,
            textContentColor = colors.textSecondary,
            title = { Text(if (isAm) "የስልክ ፎቶዎችን አጽዳ?" else "Clear local scan photos?", fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    if (isCloudEnabled) {
                        if (isAm) {
                            "${photoStats.fileCount} የስልክ ፎቶዎች ($formattedSize) ይሰረዛሉ። የደመና ፍተሻ መረጃዎ አይነካም።"
                        } else {
                            "This removes ${photoStats.fileCount} saved scan photo(s) ($formattedSize) from this device. Your cloud scan history stays intact."
                        }
                    } else {
                        if (isAm) {
                            "${photoStats.fileCount} የስልክ ፎቶዎች ($formattedSize) ይሰረዛሉ። የፍተሻ ታሪክዎ አይነካም።"
                        } else {
                            "This removes ${photoStats.fileCount} saved scan photo(s) ($formattedSize) from this device. Your saved scan history stays intact."
                        }
                    }
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showClearPhotosDialog = false
                        scope.launch {
                            val deleted = withContext(Dispatchers.IO) { clearAllScanPhotos(context) }
                            photoStats = withContext(Dispatchers.IO) { getScanPhotosStats(context) }
                            inlineError = null
                            inlineMessage = if (isAm) "$deleted ፎቶዎች ተሰርዘዋል።" else "Removed $deleted local photo(s)."
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = BrandLime, contentColor = BrandInk),
                    modifier = Modifier.testTag("confirm_clear_photos_button")
                ) {
                    Text(if (isAm) "አጽዳ" else "Clear photos", fontWeight = FontWeight.SemiBold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearPhotosDialog = false }) {
                    Text(if (isAm) "ይቅር" else "Cancel", color = colors.textSecondary)
                }
            }
        )
    }

    if (showSignOutDialog && isCloudEnabled) {
        AlertDialog(
            onDismissRequest = { showSignOutDialog = false },
            containerColor = colors.card,
            titleContentColor = colors.textPrimary,
            textContentColor = colors.textSecondary,
            title = { Text(if (isAm) "ከመለያ መውጣት" else "Sign out?", fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    if (isAm) {
                        "ከ $safeName መለያ መውጣት ይፈልጋሉ? የደመና መረጃዎ ይቀመጣል።"
                    } else {
                        "Sign out from $safeName? Your synced scans and reports stay saved in the cloud."
                    }
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showSignOutDialog = false
                        onSignOut()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = BrandLime, contentColor = BrandInk),
                    modifier = Modifier.testTag("settings_confirm_sign_out_button")
                ) {
                    Text(if (isAm) "ውጣ" else "Sign out", fontWeight = FontWeight.SemiBold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showSignOutDialog = false }) {
                    Text(if (isAm) "ይቅር" else "Cancel", color = colors.textSecondary)
                }
            }
        )
    }

    if (showDeleteAccountDialog) {
        AlertDialog(
            onDismissRequest = { if (!isDeleting) showDeleteAccountDialog = false },
            containerColor = colors.card,
            titleContentColor = colors.textPrimary,
            textContentColor = colors.textSecondary,
            title = {
                Text(
                    text = if (isCloudEnabled) {
                        if (isAm) "መለያዎን እስከመጨረሻው ይሰርዙ?" else "Delete account permanently?"
                    } else {
                        if (isAm) "ሁሉንም ውሂብ ያጽዱ?" else "Clear all saved data?"
                    },
                    color = colors.suspectFg,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Text(
                    if (isCloudEnabled) {
                        if (isAm) {
                            "ይህ እርምጃ ሊመለስ አይችልም። ሁሉም የደመና ፍተሻዎችዎ፣ የላኳቸው ሪፖርቶች፣ የአካባቢ ፎቶዎች እና የGoogle መለያ ግንኙነትዎ ይሰረዛሉ።"
                        } else {
                            "This action cannot be undone. All of your cloud scans, incident reports, community alerts, local scan photos, and account profile will be permanently deleted."
                        }
                    } else {
                        if (isAm) {
                            "ይህ እርምጃ ሊመለስ አይችልም። ሁሉም በስልክ ላይ የተቀመጡ ፍተሻዎች፣ ሪፖርቶች እና ፎቶዎች ይሰረዛሉ።"
                        } else {
                            "This action cannot be undone. All saved scans, incident reports, and local scan photos on this device will be permanently deleted."
                        }
                    }
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showDeleteAccountDialog = false
                        isDeleting = true
                        inlineError = null
                        inlineMessage = null
                        scope.launch {
                            try {
                                val result = onDeleteAccount()
                                result.onSuccess {
                                    withContext(Dispatchers.IO) { clearAllScanPhotos(context) }
                                    if (!isCloudEnabled) {
                                        inlineMessage = if (isAm) "ሁሉም ውሂብ ተሰርዟል።" else "All saved data cleared."
                                    }
                                }.onFailure { err ->
                                    inlineError = err.message ?: if (isCloudEnabled) {
                                        "Could not delete account. Please sign out, sign back in, and try again."
                                    } else {
                                        "Could not clear saved data."
                                    }
                                }
                            } finally {
                                photoStats = withContext(Dispatchers.IO) { getScanPhotosStats(context) }
                                isDeleting = false
                            }
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = colors.suspectFg, contentColor = BrandWhite),
                    modifier = Modifier.testTag("confirm_delete_account_button")
                ) {
                    Text(
                        if (isCloudEnabled) {
                            if (isAm) "ሰርዝ" else "Delete permanently"
                        } else {
                            if (isAm) "ሁሉንም አጽዳ" else "Clear all"
                        },
                        fontWeight = FontWeight.SemiBold
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteAccountDialog = false }) {
                    Text(if (isAm) "ይቅር" else "Cancel", color = colors.textSecondary)
                }
            }
        )
    }
}

@Composable
private fun SectionLabel(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
        color = ETBTheme.colors.textSecondary,
        modifier = Modifier.padding(horizontal = 4.dp)
    )
}

@Composable
private fun StatMiniTile(
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    val colors = ETBTheme.colors
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = if (colors.isDark) Color(0xFF1F2614) else colors.cardSubtle,
        border = BorderStroke(1.dp, colors.border),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = value,
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold).tabular(),
                color = colors.textPrimary
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = colors.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun SettingsActionRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    trailing: @Composable () -> Unit,
    onClick: () -> Unit,
    testTag: String,
    iconTint: Color = ETBTheme.colors.textPrimary,
    titleColor: Color = ETBTheme.colors.textPrimary
) {
    val colors = ETBTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 12.dp, horizontal = 4.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box(
            modifier = Modifier
                .size(38.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(if (colors.isDark) Color(0xFF212915) else colors.cardSubtle),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = iconTint,
                modifier = Modifier.size(20.dp)
            )
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                color = titleColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = colors.textSecondary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
        trailing()
    }
}
