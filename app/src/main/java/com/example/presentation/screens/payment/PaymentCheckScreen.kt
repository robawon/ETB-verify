package com.example.presentation.screens.payment

import android.graphics.Bitmap
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.AccountBalance
import androidx.compose.material.icons.outlined.Cancel
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Clear
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.FileDownload
import androidx.compose.material.icons.outlined.HelpOutline
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.PhoneAndroid
import androidx.compose.material.icons.outlined.PhotoCamera
import androidx.compose.material.icons.outlined.VerifiedUser
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.data.local.PaymentCheckStore
import com.example.domain.export.exportPaymentChecksCsv
import com.example.domain.payment.PaymentCheckRecord
import com.example.domain.payment.PaymentCheckResult
import com.example.domain.payment.PaymentProvider
import com.example.domain.payment.PaymentVerdict
import com.example.domain.payment.ReceiptClaims
import com.example.domain.payment.ReceiptReadResult
import com.example.domain.payment.checkPayment
import com.example.domain.payment.formatAmount
import com.example.domain.payment.parseReceiptText
import com.example.domain.payment.readReceiptBitmap
import com.example.domain.payment.readReceiptImage
import com.example.domain.payment.unofficialWebsiteWarning
import com.example.presentation.localization.LocalAppLanguage
import com.example.ui.theme.ETBTheme
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Tracks where the current transaction ID or link came from so the user can see how it was read.
 */
private enum class DetectionSource {
    NONE,
    QR_CODE,
    RECEIPT_TEXT,
    TYPED
}

/**
 * Simplified Payment Receipt Check screen that verifies only what is present in the screenshot,
 * QR code, or pasted link/transaction number against the official Telebirr or CBE page.
 */
@Composable
fun PaymentCheckScreen(
    onBackClick: () -> Unit
) {
    val context = LocalContext.current
    val isAm = LocalAppLanguage.current.isAmharic()
    val colors = ETBTheme.colors
    val scope = rememberCoroutineScope()
    val store = remember(context) { PaymentCheckStore(context.applicationContext) }

    var selectedImageUri by remember { mutableStateOf<Uri?>(null) }
    var capturedThumbnail by remember { mutableStateOf<Bitmap?>(null) }
    var showCameraScanner by remember { mutableStateOf(false) }
    var pastedInput by remember { mutableStateOf("") }
    var selectedProvider by remember { mutableStateOf<PaymentProvider?>(null) }
    var transactionNumber by remember { mutableStateOf("") }
    var officialReceiptUrl by remember { mutableStateOf<String?>(null) }
    var detectionSource by remember { mutableStateOf(DetectionSource.NONE) }
    var extractedClaims by remember { mutableStateOf<ReceiptClaims?>(null) }
    var unofficialUrls by remember { mutableStateOf<List<String>>(emptyList()) }
    var isReadingImage by remember { mutableStateOf(false) }
    var isChecking by remember { mutableStateOf(false) }
    var readError by remember { mutableStateOf<String?>(null) }
    var checkResult by remember { mutableStateOf<PaymentCheckResult?>(null) }
    var showHistory by remember { mutableStateOf(false) }
    var history by remember { mutableStateOf<List<PaymentCheckRecord>>(emptyList()) }

    LaunchedEffect(store) {
        history = withContext(Dispatchers.IO) {
            store.pruneInvalidVerdicts()
            store.loadRealResults().take(10)
        }
    }

    /**
     * Checks the receipt against the official provider page and refreshes the real-verdict history list.
     */
    fun runProviderCheck(
        provider: PaymentProvider,
        rawTx: String,
        claimsSnapshot: ReceiptClaims?,
        officialUrl: String?,
        hasUnofficial: Boolean
    ) {
        val cleanTx = rawTx.trim()
        if (cleanTx.isEmpty() && officialUrl.isNullOrBlank()) return
        isChecking = true
        readError = null
        scope.launch {
            try {
                val result = withContext(Dispatchers.IO) {
                    checkPayment(
                        provider = provider,
                        transactionNumber = cleanTx,
                        claims = claimsSnapshot,
                        history = store,
                        isAm = isAm,
                        unofficialLinkWarning = hasUnofficial,
                        officialReceiptUrl = officialUrl,
                        context = context.applicationContext
                    )
                }
                checkResult = result
                history = withContext(Dispatchers.IO) { store.loadRealResults().take(10) }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                checkResult = PaymentCheckResult(
                    verdict = PaymentVerdict.UNABLE_TO_CHECK,
                    provider = provider,
                    transactionNumber = cleanTx,
                    providerReceipt = null,
                    mismatches = emptyList(),
                    warnings = if (hasUnofficial) listOf(unofficialWebsiteWarning(isAm)) else emptyList(),
                    message = if (isAm) {
                        "ማረጋገጥ አልተቻለም። የኢንተርኔት ግንኙነትዎን ያረጋግጡና እንደገና ይሞክሩ።"
                    } else {
                        "Could not check right now. Check your connection and try again."
                    }
                )
            } finally {
                isChecking = false
            }
        }
    }

    /**
     * Populates screen fields from on-device OCR/QR reading and triggers an automatic provider check when ready.
     */
    fun applyReadResult(read: ReceiptReadResult) {
        extractedClaims = read.claims
        unofficialUrls = read.unofficialUrls
        officialReceiptUrl = read.officialReceiptUrl

        val nextProvider = read.detectedProvider ?: selectedProvider
        selectedProvider = nextProvider

        val nextTx = read.claims.transactionNumber?.trim().orEmpty()
        transactionNumber = nextTx

        detectionSource = when {
            read.qrValues.isNotEmpty() && (!read.officialReceiptUrl.isNullOrBlank() || nextTx.isNotEmpty()) ->
                DetectionSource.QR_CODE
            nextTx.isNotEmpty() || !read.officialReceiptUrl.isNullOrBlank() ->
                DetectionSource.RECEIPT_TEXT
            else -> DetectionSource.NONE
        }

        if (nextTx.isEmpty() && read.officialReceiptUrl.isNullOrBlank() && read.unofficialUrls.isEmpty()) {
            readError = if (isAm) {
                "የግብይት ቁጥር ወይም QR ኮድ አልተገኘም። እባክዎ ከታች በእጅ ያስገቡ።"
            } else {
                "No transaction number or QR code found. Enter it below."
            }
        }

        if (nextProvider != null && (nextTx.isNotEmpty() || !read.officialReceiptUrl.isNullOrBlank())) {
            runProviderCheck(
                provider = nextProvider,
                rawTx = nextTx,
                claimsSnapshot = read.claims,
                officialUrl = read.officialReceiptUrl,
                hasUnofficial = read.unofficialUrls.isNotEmpty()
            )
        }
    }

    /**
     * Parses a user-pasted receipt link or bare transaction number while clearing stale results.
     */
    fun handlePastedInput(raw: String) {
        pastedInput = raw
        readError = null
        checkResult = null

        val trimmed = raw.trim()
        if (trimmed.isEmpty()) {
            officialReceiptUrl = null
            unofficialUrls = emptyList()
            extractedClaims = null
            capturedThumbnail = null
            detectionSource = DetectionSource.NONE
            return
        }
        capturedThumbnail = null

        val parsed = parseReceiptText(trimmed)
        unofficialUrls = parsed.unofficialUrls
        officialReceiptUrl = parsed.officialReceiptUrl
        extractedClaims = parsed.claims.takeIf { it.amount != null || !it.receiverText.isNullOrBlank() || !it.senderText.isNullOrBlank() || !it.dateText.isNullOrBlank() }

        if (parsed.detectedProvider != null) {
            selectedProvider = parsed.detectedProvider
        }

        val parsedTx = parsed.claims.transactionNumber?.trim().orEmpty()
        if (parsedTx.isNotEmpty()) {
            transactionNumber = parsedTx
            detectionSource = DetectionSource.TYPED
        } else if (trimmed.all { it.isLetterOrDigit() || it == '_' || it == '-' } && trimmed.length <= 64) {
            transactionNumber = trimmed
            officialReceiptUrl = null
            detectionSource = DetectionSource.TYPED
        }
    }

    val imagePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        selectedImageUri = uri
        capturedThumbnail = null
        showCameraScanner = false
        pastedInput = ""
        readError = null
        checkResult = null
        officialReceiptUrl = null
        unofficialUrls = emptyList()
        extractedClaims = null
        transactionNumber = ""
        detectionSource = DetectionSource.NONE
        isReadingImage = true

        scope.launch {
            try {
                val read = readReceiptImage(context.applicationContext, uri)
                applyReadResult(read)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                readError = if (isAm) {
                    "ምስሉን ማንበብ አልተቻለም። ሌላ ፎቶ ይሞክሩ ወይም ቁጥሩን ያስገቡ።"
                } else {
                    "Could not read the image. Try another photo or type the ID."
                }
            } finally {
                isReadingImage = false
            }
        }
    }

    val canCheck = selectedProvider != null &&
        (transactionNumber.isNotBlank() || !officialReceiptUrl.isNullOrBlank()) &&
        !isChecking &&
        !isReadingImage

    Scaffold(
        containerColor = colors.background
    ) { paddingValues ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(colors.background)
                .padding(bottom = paddingValues.calculateBottomPadding()),
            contentAlignment = Alignment.TopCenter
        ) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 600.dp)
                    .navigationBarsPadding()
                    .testTag("payment_check_screen"),
                contentPadding = PaddingValues(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // 1. Top bar (back + title + language toggle).
                item {
                    PaymentTopBar(isAm = isAm, onBackClick = onBackClick)
                }

                // 2. Take photo / scan QR + choose screenshot buttons + paste link/ID field.
                item {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Button(
                                onClick = {
                                    readError = null
                                    showCameraScanner = true
                                },
                                enabled = !isReadingImage,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = MaterialTheme.colorScheme.primary,
                                    contentColor = MaterialTheme.colorScheme.onPrimary
                                ),
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 52.dp)
                                    .testTag("take_receipt_photo_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.PhotoCamera,
                                    contentDescription = null,
                                    modifier = Modifier.size(20.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = if (isAm) "ፎቶ አንሳ" else "Take photo",
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }

                            OutlinedButton(
                                onClick = { imagePicker.launch("image/*") },
                                enabled = !isReadingImage,
                                border = BorderStroke(1.dp, colors.border),
                                colors = ButtonDefaults.outlinedButtonColors(
                                    containerColor = colors.card,
                                    contentColor = colors.textPrimary
                                ),
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 52.dp)
                                    .testTag("pick_receipt_image_button")
                            ) {
                                if (isReadingImage) {
                                    CircularProgressIndicator(
                                        strokeWidth = 2.dp,
                                        color = colors.accentFg,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = if (isAm) "በመነበብ ላይ..." else "Reading...",
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                } else {
                                    Icon(
                                        imageVector = Icons.Outlined.Image,
                                        contentDescription = null,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = if (isAm) "ስክሪንሾት" else "Screenshot",
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }

                        OutlinedTextField(
                            value = pastedInput,
                            onValueChange = ::handlePastedInput,
                            label = {
                                Text(
                                    text = if (isAm) {
                                        "ወይም የደረሰኝ ሊንክ ወይም የግብይት ቁጥር ይለጥፉ"
                                    } else {
                                        "Or paste the receipt link or transaction number"
                                    }
                                )
                            },
                            singleLine = false,
                            maxLines = 3,
                            trailingIcon = {
                                if (pastedInput.isNotEmpty()) {
                                    IconButton(
                                        onClick = { handlePastedInput("") },
                                        modifier = Modifier.testTag("clear_pasted_input_button")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.Clear,
                                            contentDescription = if (isAm) "አጽዳ" else "Clear"
                                        )
                                    }
                                }
                            },
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = colors.accentFg,
                                unfocusedBorderColor = colors.border,
                                focusedLabelColor = colors.accentFg,
                                unfocusedLabelColor = colors.textSecondary,
                                focusedTextColor = colors.textPrimary,
                                unfocusedTextColor = colors.textPrimary
                            ),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("receipt_paste_input")
                        )
                    }
                }

                // 3. Selected screenshot or captured photo preview (never uploaded or stored).
                if (selectedImageUri != null || capturedThumbnail != null) {
                    item {
                        ReceiptImagePreview(
                            uri = selectedImageUri,
                            bitmap = capturedThumbnail,
                            isAm = isAm,
                            onClear = {
                                selectedImageUri = null
                                capturedThumbnail = null
                                checkResult = null
                                readError = null
                                officialReceiptUrl = null
                                unofficialUrls = emptyList()
                                extractedClaims = null
                                transactionNumber = ""
                                detectionSource = DetectionSource.NONE
                            },
                            modifier = Modifier.padding(horizontal = 16.dp)
                        )
                    }
                }

                if (readError != null) {
                    item {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = colors.amberBg,
                            border = BorderStroke(1.dp, colors.amberBorder),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp)
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.WarningAmber,
                                    contentDescription = null,
                                    tint = colors.amberFg,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = readError.orEmpty(),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.amberFg
                                )
                            }
                        }
                    }
                }

                if (unofficialUrls.isNotEmpty()) {
                    item {
                        UnofficialLinkWarningBanner(
                            isAm = isAm,
                            unofficialUrls = unofficialUrls,
                            modifier = Modifier.padding(horizontal = 16.dp)
                        )
                    }
                }

                // 4. Detection source + provider chips + editable transaction number field.
                item {
                    DetailsEditorCard(
                        isAm = isAm,
                        detectionSource = detectionSource,
                        selectedProvider = selectedProvider,
                        transactionNumber = transactionNumber,
                        onSelectProvider = { provider ->
                            if (selectedProvider != provider) {
                                selectedProvider = provider
                                officialReceiptUrl = null
                                checkResult = null
                            }
                        },
                        onTransactionNumberChange = { raw ->
                            val filtered = raw.filter { it.isLetterOrDigit() || it == '_' || it == '-' }.take(64)
                            transactionNumber = filtered
                            officialReceiptUrl = null
                            checkResult = null
                            detectionSource = if (filtered.isNotEmpty()) DetectionSource.TYPED else DetectionSource.NONE
                        },
                        modifier = Modifier.padding(horizontal = 16.dp)
                    )
                }

                // 5. Check receipt button + privacy line.
                item {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Button(
                            onClick = {
                                val provider = selectedProvider ?: return@Button
                                runProviderCheck(
                                    provider = provider,
                                    rawTx = transactionNumber,
                                    claimsSnapshot = extractedClaims,
                                    officialUrl = officialReceiptUrl,
                                    hasUnofficial = unofficialUrls.isNotEmpty()
                                )
                            },
                            enabled = canCheck,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.primary,
                                contentColor = MaterialTheme.colorScheme.onPrimary
                            ),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 52.dp)
                                .testTag("check_with_provider_button")
                        ) {
                            if (isChecking) {
                                CircularProgressIndicator(
                                    strokeWidth = 2.dp,
                                    color = MaterialTheme.colorScheme.onPrimary,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                Text(
                                    text = if (isAm) "በማረጋገጥ ላይ..." else "Checking receipt...",
                                    fontWeight = FontWeight.Bold
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Outlined.VerifiedUser,
                                    contentDescription = null,
                                    modifier = Modifier.size(20.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = if (isAm) "ደረሰኝ አረጋግጥ" else "Check receipt",
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Lock,
                                contentDescription = null,
                                tint = colors.textSecondary,
                                modifier = Modifier.size(14.dp)
                            )
                            Text(
                                text = if (isAm) {
                                    "የሚላከው የግብይት ቁጥሩ ወይም ይፋዊው ሊንክ ብቻ ነው። ምስልዎ ከስልክዎ አይወጣም።"
                                } else {
                                    "Only the transaction number or official link is sent. Your image never leaves your phone."
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.textSecondary,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                }

                // 6. Big RIGHT / WRONG / COULD NOT CHECK verdict card.
                item {
                    AnimatedVisibility(
                        visible = checkResult != null,
                        enter = fadeIn() + expandVertically(),
                        exit = fadeOut() + shrinkVertically()
                    ) {
                        checkResult?.let { result ->
                            VerdictResultCard(
                                result = result,
                                isAm = isAm,
                                modifier = Modifier.padding(horizontal = 16.dp)
                            )
                        }
                    }
                }

                // 7. Previous checks list (real RIGHT / WRONG results only).
                item {
                    PreviousChecksHeader(
                        isAm = isAm,
                        history = history,
                        expanded = showHistory,
                        onToggleExpand = { showHistory = !showHistory },
                        onExport = {
                            scope.launch {
                                val records = withContext(Dispatchers.IO) { store.loadRealResults() }
                                exportPaymentChecksCsv(context, records, isAm)
                            }
                        },
                        onClear = {
                            scope.launch {
                                withContext(Dispatchers.IO) { store.clear() }
                                history = emptyList()
                            }
                        },
                        modifier = Modifier.padding(horizontal = 16.dp)
                    )
                }

                if (showHistory && history.isNotEmpty()) {
                    items(
                        items = history,
                        key = { "${it.provider}_${it.transactionNumber}_${it.timestampMillis}" }
                    ) { record ->
                        PreviousCheckRow(
                            record = record,
                            isAm = isAm,
                            modifier = Modifier.padding(horizontal = 16.dp)
                        )
                    }
                }
            }

            AnimatedVisibility(
                visible = showCameraScanner,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier.fillMaxSize()
            ) {
                ReceiptCameraScannerOverlay(
                    isAm = isAm,
                    onClose = { showCameraScanner = false },
                    onQrDetected = { qrValues ->
                        showCameraScanner = false
                        selectedImageUri = null
                        capturedThumbnail = null
                        pastedInput = ""
                        readError = null
                        checkResult = null
                        officialReceiptUrl = null
                        unofficialUrls = emptyList()
                        extractedClaims = null
                        transactionNumber = ""
                        detectionSource = DetectionSource.NONE
                        val parsed = parseReceiptText(ocrText = "", qrValues = qrValues)
                        applyReadResult(parsed)
                    },
                    onPhotoCaptured = { bitmap ->
                        showCameraScanner = false
                        selectedImageUri = null
                        pastedInput = ""
                        capturedThumbnail = createPreviewThumbnail(bitmap, maxSidePx = 480)
                        readError = null
                        checkResult = null
                        officialReceiptUrl = null
                        unofficialUrls = emptyList()
                        extractedClaims = null
                        transactionNumber = ""
                        detectionSource = DetectionSource.NONE
                        isReadingImage = true
                        scope.launch {
                            try {
                                val read = readReceiptBitmap(bitmap, rotationDegrees = 0)
                                applyReadResult(read)
                            } catch (e: CancellationException) {
                                throw e
                            } catch (_: Exception) {
                                readError = if (isAm) {
                                    "የተነሳውን ፎቶ ማንበብ አልተቻለም። እባክዎ እንደገና ይሞክሩ።"
                                } else {
                                    "Could not read the captured photo. Please try again."
                                }
                            } finally {
                                if (!bitmap.isRecycled) {
                                    bitmap.recycle()
                                }
                                isReadingImage = false
                            }
                        }
                    },
                    onPickScreenshotClick = {
                        showCameraScanner = false
                        imagePicker.launch("image/*")
                    }
                )
            }
        }
    }
}

/**
 * Renders the top navigation bar with back button, screen title, and EN/AM language toggle.
 */
@Composable
private fun PaymentTopBar(
    isAm: Boolean,
    onBackClick: () -> Unit
) {
    val colors = ETBTheme.colors
    val langManager = LocalAppLanguage.current
    Surface(
        color = colors.card,
        border = BorderStroke(1.dp, colors.border),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = onBackClick,
                modifier = Modifier.testTag("receipt_back_button")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = if (isAm) "ተመለስ" else "Back",
                    tint = colors.textPrimary
                )
            }
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = if (isAm) "የክፍያ ደረሰኝ ማረጋገጫ" else "Check payment receipt",
                style = MaterialTheme.typography.titleMedium.copy(
                    fontWeight = FontWeight.Bold,
                    fontSize = 19.sp
                ),
                color = colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = colors.cardSubtle,
                border = BorderStroke(1.dp, colors.border),
                onClick = { langManager.toggleLanguage() },
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("receipt_language_toggle")
            ) {
                Box(
                    modifier = Modifier.padding(horizontal = 12.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = if (isAm) "EN" else "አማርኛ",
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                        color = colors.textPrimary
                    )
                }
            }
        }
    }
}

/**
 * Displays a compact preview of the selected receipt screenshot or captured camera photo with a remove button.
 */
@Composable
private fun ReceiptImagePreview(
    uri: Uri?,
    bitmap: Bitmap?,
    isAm: Boolean,
    onClear: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = ETBTheme.colors
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = colors.card,
        border = BorderStroke(1.dp, colors.border),
        modifier = modifier.fillMaxWidth()
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(180.dp)
                .padding(8.dp)
        ) {
            if (uri != null) {
                AsyncImage(
                    model = uri,
                    contentDescription = if (isAm) "የተመረጠ የደረሰኝ ምስል" else "Selected receipt screenshot",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .fillMaxSize()
                        .clip(RoundedCornerShape(10.dp))
                        .background(colors.cardSubtle)
                )
            } else if (bitmap != null && !bitmap.isRecycled) {
                Image(
                    bitmap = bitmap.asImageBitmap(),
                    contentDescription = if (isAm) "የተነሳ የደረሰኝ ፎቶ" else "Captured receipt photo",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .fillMaxSize()
                        .clip(RoundedCornerShape(10.dp))
                        .background(colors.cardSubtle)
                )
            }
            Surface(
                shape = CircleShape,
                color = colors.card.copy(alpha = 0.92f),
                border = BorderStroke(1.dp, colors.border),
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(6.dp)
            ) {
                IconButton(
                    onClick = onClear,
                    modifier = Modifier.testTag("remove_receipt_image_button")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Clear,
                        contentDescription = if (isAm) "ምስሉን አስወግድ" else "Remove image",
                        tint = colors.textPrimary
                    )
                }
            }
        }
    }
}

/**
 * Scales a captured camera bitmap into a small in-memory preview copy so the full bitmap can be recycled immediately.
 */
private fun createPreviewThumbnail(source: Bitmap, maxSidePx: Int): Bitmap? {
    return try {
        val longest = maxOf(source.width, source.height)
        if (longest <= 0) return null
        val scale = if (longest > maxSidePx) maxSidePx.toFloat() / longest else 1f
        val targetW = (source.width * scale).toInt().coerceAtLeast(1)
        val targetH = (source.height * scale).toInt().coerceAtLeast(1)
        if (scale == 1f) {
            source.copy(source.config ?: Bitmap.Config.ARGB_8888, false)
        } else {
            Bitmap.createScaledBitmap(source, targetW, targetH, true)
        }
    } catch (_: OutOfMemoryError) {
        null
    }
}

/**
 * Shows a red warning banner whenever a QR code or link points to an unofficial website.
 */
@Composable
private fun UnofficialLinkWarningBanner(
    isAm: Boolean,
    unofficialUrls: List<String>,
    modifier: Modifier = Modifier
) {
    val colors = ETBTheme.colors
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = colors.suspectBg,
        border = BorderStroke(1.dp, colors.suspectBorder),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Outlined.WarningAmber,
                    contentDescription = null,
                    tint = colors.suspectFg,
                    modifier = Modifier.size(20.dp)
                )
                Text(
                    text = unofficialWebsiteWarning(isAm),
                    style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold),
                    color = colors.suspectFg
                )
            }
            Text(
                text = unofficialUrls.first(),
                style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                color = colors.suspectFg,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/**
 * Displays where the ID was found, provider selector chips (Telebirr / CBE), and editable ID field.
 */
@Composable
private fun DetailsEditorCard(
    isAm: Boolean,
    detectionSource: DetectionSource,
    selectedProvider: PaymentProvider?,
    transactionNumber: String,
    onSelectProvider: (PaymentProvider) -> Unit,
    onTransactionNumberChange: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = ETBTheme.colors
    val sourceLabel = when (detectionSource) {
        DetectionSource.QR_CODE -> if (isAm) "ከQR ኮድ ተገኝቷል" else "Found from QR code"
        DetectionSource.RECEIPT_TEXT -> if (isAm) "ከደረሰኝ ጽሁፍ ተገኝቷል" else "Found from receipt text"
        DetectionSource.TYPED -> if (isAm) "በእርስዎ የተጻፈ" else "Typed by you"
        DetectionSource.NONE -> if (isAm) "አገልግሎት ሰጪ እና ቁጥር" else "Provider & transaction number"
    }

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = colors.card,
        border = BorderStroke(1.dp, colors.border),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = sourceLabel,
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                color = if (detectionSource == DetectionSource.QR_CODE) colors.genuineFg else colors.textSecondary
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                ProviderChip(
                    label = if (isAm) "ቴሌብር" else "Telebirr",
                    icon = Icons.Outlined.PhoneAndroid,
                    selected = selectedProvider == PaymentProvider.TELEBIRR,
                    onClick = { onSelectProvider(PaymentProvider.TELEBIRR) },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("provider_chip_telebirr")
                )
                ProviderChip(
                    label = if (isAm) "CBE" else "CBE",
                    icon = Icons.Outlined.AccountBalance,
                    selected = selectedProvider == PaymentProvider.CBE,
                    onClick = { onSelectProvider(PaymentProvider.CBE) },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("provider_chip_cbe")
                )
            }

            OutlinedTextField(
                value = transactionNumber,
                onValueChange = onTransactionNumberChange,
                label = {
                    Text(if (isAm) "የግብይት ቁጥር / መለያ" else "Transaction number / Receipt ID")
                },
                singleLine = true,
                textStyle = MaterialTheme.typography.bodyLarge.copy(
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold
                ),
                keyboardOptions = KeyboardOptions(
                    capitalization = KeyboardCapitalization.Characters,
                    keyboardType = KeyboardType.Ascii
                ),
                trailingIcon = {
                    if (transactionNumber.isNotEmpty()) {
                        IconButton(onClick = { onTransactionNumberChange("") }) {
                            Icon(
                                imageVector = Icons.Outlined.Clear,
                                contentDescription = if (isAm) "ቁጥር አጽዳ" else "Clear ID"
                            )
                        }
                    }
                },
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = colors.accentFg,
                    unfocusedBorderColor = colors.border,
                    focusedLabelColor = colors.accentFg,
                    unfocusedLabelColor = colors.textSecondary,
                    focusedTextColor = colors.textPrimary,
                    unfocusedTextColor = colors.textPrimary
                ),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("transaction_number_input")
            )
        }
    }
}

/**
 * Renders a selectable Telebirr or CBE provider chip with a 48dp minimum touch target.
 */
@Composable
private fun ProviderChip(
    label: String,
    icon: ImageVector,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = ETBTheme.colors
    val bg = if (selected) MaterialTheme.colorScheme.primary else colors.cardSubtle
    val fg = if (selected) MaterialTheme.colorScheme.onPrimary else colors.textPrimary
    val border = if (selected) MaterialTheme.colorScheme.primary else colors.border
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = bg,
        border = BorderStroke(1.dp, border),
        onClick = onClick,
        modifier = modifier.heightIn(min = 48.dp)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = if (selected) Icons.Outlined.Check else icon,
                contentDescription = null,
                tint = fg,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                color = fg,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/**
 * Displays the big RIGHT (green), WRONG (red), or COULD NOT CHECK (grey) verdict card with exact details.
 */
@Composable
private fun VerdictResultCard(
    result: PaymentCheckResult,
    isAm: Boolean,
    modifier: Modifier = Modifier
) {
    val colors = ETBTheme.colors
    val (headline, fg, bg, borderColor, icon) = when (result.verdict) {
        PaymentVerdict.VERIFIED -> VerdictVisuals(
            headline = if (isAm) "ትክክል" else "RIGHT",
            foreground = colors.genuineFg,
            background = colors.genuineBg,
            border = colors.genuineBorder,
            icon = Icons.Outlined.CheckCircle
        )
        PaymentVerdict.MISMATCH, PaymentVerdict.NOT_FOUND -> VerdictVisuals(
            headline = if (isAm) "ስህተት" else "WRONG",
            foreground = colors.suspectFg,
            background = colors.suspectBg,
            border = colors.suspectBorder,
            icon = Icons.Outlined.Cancel
        )
        PaymentVerdict.UNABLE_TO_CHECK -> VerdictVisuals(
            headline = if (isAm) "ማረጋገጥ አልተቻለም" else "COULD NOT CHECK",
            foreground = MaterialTheme.colorScheme.onSurfaceVariant,
            background = MaterialTheme.colorScheme.surfaceContainerHigh,
            border = MaterialTheme.colorScheme.outlineVariant,
            icon = Icons.Outlined.HelpOutline
        )
    }

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = bg,
        border = BorderStroke(1.5.dp, borderColor),
        modifier = modifier
            .fillMaxWidth()
            .testTag("payment_result_card")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = headline,
                    tint = fg,
                    modifier = Modifier.size(40.dp)
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = headline,
                        style = MaterialTheme.typography.headlineSmall.copy(
                            fontWeight = FontWeight.ExtraBold,
                            letterSpacing = 0.5.sp
                        ),
                        color = fg
                    )
                    Text(
                        text = result.message,
                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                        color = colors.textPrimary
                    )
                }
            }

            if (result.mismatches.isNotEmpty()) {
                HorizontalDivider(color = borderColor)
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    result.mismatches.forEach { diff ->
                        Text(
                            text = "• $diff",
                            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                            color = colors.suspectFg
                        )
                    }
                }
            }

            result.providerReceipt?.let { receipt ->
                HorizontalDivider(color = borderColor)
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    receipt.amount?.let { amt ->
                        ReceiptDetailRow(
                            label = if (isAm) "መጠን" else "Amount",
                            value = "${formatAmount(amt)} ETB"
                        )
                    }
                    if (receipt.status.isNotBlank()) {
                        ReceiptDetailRow(
                            label = if (isAm) "ሁኔታ" else "Status",
                            value = receipt.status
                        )
                    }
                    receipt.sender?.takeIf { it.isNotBlank() }?.let { sender ->
                        ReceiptDetailRow(
                            label = if (isAm) "ላኪ" else "Sender",
                            value = sender
                        )
                    }
                    receipt.receiver?.takeIf { it.isNotBlank() }?.let { receiver ->
                        ReceiptDetailRow(
                            label = if (isAm) "ተቀባይ" else "Receiver",
                            value = receiver
                        )
                    }
                    receipt.dateText?.takeIf { it.isNotBlank() }?.let { date ->
                        ReceiptDetailRow(
                            label = if (isAm) "ቀን" else "Date",
                            value = date
                        )
                    }
                }
            }

            if (result.warnings.isNotEmpty()) {
                HorizontalDivider(color = borderColor)
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    result.warnings.forEach { warning ->
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.Top
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.WarningAmber,
                                contentDescription = null,
                                tint = colors.amberFg,
                                modifier = Modifier
                                    .padding(top = 1.dp)
                                    .size(16.dp)
                            )
                            Text(
                                text = warning,
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.amberFg
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * Visual styling bundle for the verdict card.
 */
private data class VerdictVisuals(
    val headline: String,
    val foreground: Color,
    val background: Color,
    val border: Color,
    val icon: ImageVector
)

/**
 * Renders one key/value row inside the provider details section of the verdict card.
 */
@Composable
private fun ReceiptDetailRow(label: String, value: String) {
    val colors = ETBTheme.colors
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Top
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = colors.textSecondary
        )
        Spacer(modifier = Modifier.width(12.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
            color = colors.textPrimary,
            textAlign = TextAlign.End
        )
    }
}

/**
 * Renders the collapsible header for the previous checks list with CSV export and clear actions.
 */
@Composable
private fun PreviousChecksHeader(
    isAm: Boolean,
    history: List<PaymentCheckRecord>,
    expanded: Boolean,
    onToggleExpand: () -> Unit,
    onExport: () -> Unit,
    onClear: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = ETBTheme.colors
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = colors.card,
        border = BorderStroke(1.dp, colors.border),
        modifier = modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 52.dp)
                .clickable(onClick = onToggleExpand)
                .padding(start = 14.dp, end = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Outlined.History,
                contentDescription = null,
                tint = colors.accentFg,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = if (isAm) "ያለፉ ፍተሻዎች (${history.size})" else "Previous checks (${history.size})",
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                color = colors.textPrimary,
                modifier = Modifier.weight(1f)
            )
            if (history.isNotEmpty()) {
                IconButton(
                    onClick = onExport,
                    modifier = Modifier.testTag("export_payment_history_button")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.FileDownload,
                        contentDescription = if (isAm) "ታሪክ ወደ CSV ላክ" else "Export history (CSV)",
                        tint = colors.accentFg
                    )
                }
            }
            if (history.isNotEmpty() && expanded) {
                TextButton(
                    onClick = onClear,
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("clear_payment_history_button")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.DeleteOutline,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(if (isAm) "አጥፋ" else "Clear")
                }
            }
            Icon(
                imageVector = if (expanded) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
                contentDescription = null,
                tint = colors.textSecondary,
                modifier = Modifier.padding(horizontal = 8.dp)
            )
        }
    }
}

/**
 * Renders one saved payment check row displaying provider, ID, amount, date, and RIGHT/WRONG badge.
 */
@Composable
private fun PreviousCheckRow(
    record: PaymentCheckRecord,
    isAm: Boolean,
    modifier: Modifier = Modifier
) {
    val colors = ETBTheme.colors
    val badgeColor = when (record.verdict) {
        PaymentVerdict.VERIFIED -> colors.genuineFg
        PaymentVerdict.MISMATCH, PaymentVerdict.NOT_FOUND -> colors.suspectFg
        PaymentVerdict.UNABLE_TO_CHECK -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    val badgeText = when (record.verdict) {
        PaymentVerdict.VERIFIED -> if (isAm) "ትክክል" else "RIGHT"
        PaymentVerdict.MISMATCH, PaymentVerdict.NOT_FOUND -> if (isAm) "ስህተት" else "WRONG"
        PaymentVerdict.UNABLE_TO_CHECK -> if (isAm) "አልተረጋገጠም" else "COULD NOT CHECK"
    }
    val dateLabel = remember(record.timestampMillis) {
        SimpleDateFormat("MMM d, HH:mm", Locale.US).format(Date(record.timestampMillis))
    }
    val providerLabel = when (record.provider) {
        PaymentProvider.TELEBIRR -> if (isAm) "ቴሌብር" else "Telebirr"
        PaymentProvider.CBE -> "CBE"
    }

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = colors.card,
        border = BorderStroke(1.dp, colors.border),
        modifier = modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(10.dp)
                    .clip(CircleShape)
                    .background(badgeColor)
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = record.transactionNumber,
                    style = MaterialTheme.typography.bodyMedium.copy(
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold
                    ),
                    color = colors.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                val subtitle = buildList {
                    add(providerLabel)
                    record.amount?.let { add("$it ETB") }
                    add(dateLabel)
                }.joinToString(" · ")
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.textSecondary
                )
            }
            Text(
                text = badgeText,
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.ExtraBold),
                color = badgeColor
            )
        }
    }
}
