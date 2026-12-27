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
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.material.icons.outlined.DocumentScanner
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.PhoneAndroid
import androidx.compose.material.icons.outlined.PhotoCamera
import androidx.compose.material.icons.outlined.QrCodeScanner
import androidx.compose.material.icons.outlined.Refresh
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
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.data.local.PaymentCheckStore
import com.example.domain.payment.PaymentCheckRecord
import com.example.domain.payment.PaymentCheckResult
import com.example.domain.payment.PaymentProvider
import com.example.domain.payment.PaymentVerdict
import com.example.domain.payment.ReceiptClaims
import com.example.domain.payment.ReceiptReadResult
import com.example.domain.payment.checkPayment
import com.example.domain.payment.formatAmount
import com.example.domain.payment.normalizeAmountString
import com.example.domain.payment.parseReceiptText
import com.example.domain.payment.readReceiptBitmap
import com.example.domain.payment.readReceiptImage
import com.example.domain.payment.unofficialWebsiteWarning
import com.example.presentation.localization.LocalAppLanguage
import com.example.ui.theme.ETBTheme
import com.example.ui.theme.tabular
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private enum class ReceiptInputMode {
    SCREENSHOT,
    LINK_OR_ID
}

/**
 * Color palette tailored specifically to the Digital Receipt Inspector so it feels distinct
 * from the banknote camera scanner while honoring Light and Dark themes.
 */
private data class ReceiptInspectorPalette(
    val canvas: Color,
    val headerTop: Color,
    val headerBottom: Color,
    val headerText: Color,
    val headerMuted: Color,
    val accent: Color,
    val onAccent: Color,
    val ticketBg: Color,
    val ticketBorder: Color,
    val subtleBg: Color,
    val telebirrAccent: Color,
    val cbeAccent: Color
)

/**
 * Builds the light or dark palette for the Payment Receipt Check ledger UI.
 */
@Composable
private fun rememberReceiptPalette(): ReceiptInspectorPalette {
    val isDark = ETBTheme.colors.isDark
    return if (isDark) {
        ReceiptInspectorPalette(
            canvas = Color(0xFF0A1416),
            headerTop = Color(0xFF0F2D2F),
            headerBottom = Color(0xFF0C1E22),
            headerText = Color(0xFFF0FAF9),
            headerMuted = Color(0xFF8FB7B5),
            accent = Color(0xFF2DD4BF),
            onAccent = Color(0xFF06211F),
            ticketBg = Color(0xFF112023),
            ticketBorder = Color(0xFF203C40),
            subtleBg = Color(0xFF0D1A1D),
            telebirrAccent = Color(0xFF38BDF8),
            cbeAccent = Color(0xFFC084FC)
        )
    } else {
        ReceiptInspectorPalette(
            canvas = Color(0xFFF2F7F6),
            headerTop = Color(0xFF0F3D3E),
            headerBottom = Color(0xFF155152),
            headerText = Color(0xFFFFFFFF),
            headerMuted = Color(0xFFB7DFDD),
            accent = Color(0xFF0F766E),
            onAccent = Color(0xFFFFFFFF),
            ticketBg = Color(0xFFFFFFFF),
            ticketBorder = Color(0xFFCFE0DD),
            subtleBg = Color(0xFFE9F2F0),
            telebirrAccent = Color(0xFF0284C7),
            cbeAccent = Color(0xFF7E22CE)
        )
    }
}

/**
 * Redesigned Payment Receipt Check screen styled as a teal-slate digital ledger & perforated
 * receipt stub, completely distinct from the lime banknote scanner.
 */
@Composable
fun PaymentCheckScreen(
    onBackClick: () -> Unit
) {
    val context = LocalContext.current
    val isAm = LocalAppLanguage.current.isAmharic()
    val colors = ETBTheme.colors
    val palette = rememberReceiptPalette()
    val scope = rememberCoroutineScope()
    val store = remember(context) { PaymentCheckStore(context.applicationContext) }

    var inputMode by remember { mutableStateOf(ReceiptInputMode.SCREENSHOT) }
    var selectedImageUri by remember { mutableStateOf<Uri?>(null) }
    var capturedThumbnail by remember { mutableStateOf<Bitmap?>(null) }
    var scannedViaLiveQr by remember { mutableStateOf(false) }
    var showCameraScanner by remember { mutableStateOf(false) }
    var pastedInput by remember { mutableStateOf("") }
    var selectedProvider by remember { mutableStateOf<PaymentProvider?>(null) }
    var transactionNumber by remember { mutableStateOf("") }
    var receiverAccountSuffix by remember { mutableStateOf("") }
    var showAccountSuffixField by remember { mutableStateOf(false) }
    var expectedAmountText by remember { mutableStateOf("") }
    var expectedReceiverText by remember { mutableStateOf("") }
    var showExpectedDetails by remember { mutableStateOf(false) }
    var showHistory by remember { mutableStateOf(false) }
    var extractedClaims by remember { mutableStateOf<ReceiptClaims?>(null) }
    var unofficialUrls by remember { mutableStateOf<List<String>>(emptyList()) }
    var isReadingImage by remember { mutableStateOf(false) }
    var isChecking by remember { mutableStateOf(false) }
    var readError by remember { mutableStateOf<String?>(null) }
    var checkResult by remember { mutableStateOf<PaymentCheckResult?>(null) }
    var history by remember { mutableStateOf<List<PaymentCheckRecord>>(emptyList()) }

    LaunchedEffect(store) {
        history = withContext(Dispatchers.IO) { store.load().take(10) }
    }

    fun runProviderCheck(
        provider: PaymentProvider,
        rawTx: String,
        claimsSnapshot: ReceiptClaims?,
        rawSuffix: String,
        hasUnofficial: Boolean
    ) {
        val cleanTx = rawTx.trim()
        if (cleanTx.isEmpty()) return
        val expectedAmount = expectedAmountText.trim()
            .takeIf { it.isNotEmpty() }
            ?.let(::normalizeAmountString)
        val expectedReceiver = expectedReceiverText.trim().ifEmpty { null }
        val accountSuffix = rawSuffix.filter(Char::isDigit).takeIf { it.isNotEmpty() }

        isChecking = true
        readError = null
        scope.launch {
            try {
                val result = withContext(Dispatchers.IO) {
                    checkPayment(
                        provider = provider,
                        transactionNumber = cleanTx,
                        claims = claimsSnapshot,
                        expectedAmount = expectedAmount,
                        expectedReceiver = expectedReceiver,
                        history = store,
                        isAm = isAm,
                        unofficialLinkWarning = hasUnofficial,
                        receiverAccountSuffix = accountSuffix
                    )
                }
                checkResult = result
                history = withContext(Dispatchers.IO) { store.load().take(10) }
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

    fun applyReadResult(read: ReceiptReadResult, autoCheck: Boolean = true) {
        extractedClaims = read.claims
        unofficialUrls = read.unofficialUrls
        showAccountSuffixField = false

        val nextProvider = read.detectedProvider ?: selectedProvider
        if (read.detectedProvider != null) {
            selectedProvider = read.detectedProvider
        }
        val nextTx = read.claims.transactionNumber?.takeIf { it.isNotBlank() } ?: ""
        val nextSuffix = read.claims.receiverAccountSuffix.orEmpty()
        receiverAccountSuffix = nextSuffix

        if (nextTx.isNotEmpty()) {
            transactionNumber = nextTx
        } else if (read.unofficialUrls.isEmpty()) {
            readError = if (isAm) {
                "የግብይት ቁጥሩ አልተገኘም። እባክዎ ከታች በእጅ ያስገቡ።"
            } else {
                "Transaction number could not be found. Enter it below."
            }
        }

        // Automatically look up the receipt as soon as scanning finishes so the user gets an immediate answer.
        if (autoCheck && nextProvider != null && nextTx.isNotEmpty()) {
            runProviderCheck(
                provider = nextProvider,
                rawTx = nextTx,
                claimsSnapshot = read.claims,
                rawSuffix = nextSuffix,
                hasUnofficial = read.unofficialUrls.isNotEmpty()
            )
        }
    }

    val imagePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        selectedImageUri = uri
        capturedThumbnail = null
        scannedViaLiveQr = false
        showCameraScanner = false
        inputMode = ReceiptInputMode.SCREENSHOT
        readError = null
        checkResult = null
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

    val activeStep = when {
        checkResult != null -> 3
        transactionNumber.isNotBlank() || selectedProvider != null -> 2
        else -> 1
    }
    val canCheck = selectedProvider != null && transactionNumber.isNotBlank() && !isChecking && !isReadingImage

    Scaffold(
        containerColor = palette.canvas,
        bottomBar = {
            VerifyBottomDock(
                isAm = isAm,
                palette = palette,
                canCheck = canCheck,
                isChecking = isChecking,
                onCheckClick = {
                    val provider = selectedProvider ?: return@VerifyBottomDock
                    runProviderCheck(
                        provider = provider,
                        rawTx = transactionNumber,
                        claimsSnapshot = extractedClaims,
                        rawSuffix = receiverAccountSuffix,
                        hasUnofficial = unofficialUrls.isNotEmpty()
                    )
                }
            )
        }
    ) { paddingValues ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(palette.canvas),
            contentAlignment = Alignment.TopCenter
        ) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 600.dp)
                    .padding(bottom = paddingValues.calculateBottomPadding())
                    .testTag("payment_check_screen"),
                contentPadding = PaddingValues(bottom = 20.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                item {
                    ReceiptLedgerHeader(
                        isAm = isAm,
                        palette = palette,
                        activeStep = activeStep,
                        onBackClick = onBackClick
                    )
                }

                item {
                    ModeSegmentedTabs(
                        isAm = isAm,
                        palette = palette,
                        mode = inputMode,
                        onModeChange = { inputMode = it },
                        modifier = Modifier.padding(horizontal = 16.dp)
                    )
                }

                item {
                    Box(modifier = Modifier.padding(horizontal = 16.dp)) {
                        if (inputMode == ReceiptInputMode.SCREENSHOT) {
                            ScreenshotScannerDropzone(
                                isAm = isAm,
                                palette = palette,
                                selectedImageUri = selectedImageUri,
                                capturedThumbnail = capturedThumbnail,
                                scannedViaLiveQr = scannedViaLiveQr,
                                isReadingImage = isReadingImage,
                                readError = readError,
                                onScanWithCamera = {
                                    readError = null
                                    showCameraScanner = true
                                },
                                onPickImage = { imagePicker.launch("image/*") }
                            )
                        } else {
                            LinkAndIdConsole(
                                isAm = isAm,
                                palette = palette,
                                pastedInput = pastedInput,
                                readError = readError,
                                onPastedInputChange = { raw ->
                                    pastedInput = raw
                                    readError = null
                                    checkResult = null
                                    val parsed = parseReceiptText(raw)
                                    unofficialUrls = parsed.unofficialUrls
                                    if (parsed.detectedProvider != null) {
                                        selectedProvider = parsed.detectedProvider
                                    }
                                    if (!parsed.claims.transactionNumber.isNullOrBlank()) {
                                        transactionNumber = parsed.claims.transactionNumber
                                    } else if (raw.trim().all(Char::isLetterOrDigit) && raw.trim().length <= 40) {
                                        transactionNumber = raw.trim().uppercase(Locale.ROOT)
                                    }
                                    if (!parsed.claims.receiverAccountSuffix.isNullOrBlank()) {
                                        receiverAccountSuffix = parsed.claims.receiverAccountSuffix
                                    }
                                    if (parsed.claims.amount != null || !parsed.claims.receiverAccountSuffix.isNullOrBlank()) {
                                        extractedClaims = parsed.claims
                                    }
                                }
                            )
                        }
                    }
                }

                if (unofficialUrls.isNotEmpty()) {
                    item {
                        UnofficialHostBanner(
                            isAm = isAm,
                            unofficialUrls = unofficialUrls,
                            modifier = Modifier.padding(horizontal = 16.dp)
                        )
                    }
                }

                item {
                    ProviderBrandSelector(
                        isAm = isAm,
                        palette = palette,
                        selectedProvider = selectedProvider,
                        onSelect = { selectedProvider = it },
                        modifier = Modifier.padding(horizontal = 16.dp)
                    )
                }

                item {
                    PerforatedReceiptStub(
                        isAm = isAm,
                        palette = palette,
                        selectedProvider = selectedProvider,
                        transactionNumber = transactionNumber,
                        receiverAccountSuffix = receiverAccountSuffix,
                        showAccountSuffixField = showAccountSuffixField,
                        expectedAmountText = expectedAmountText,
                        expectedReceiverText = expectedReceiverText,
                        extractedClaims = extractedClaims,
                        showExpectedDetails = showExpectedDetails,
                        onToggleExpectedDetails = { showExpectedDetails = !showExpectedDetails },
                        onTransactionNumberChange = {
                            transactionNumber = it.filter(Char::isLetterOrDigit).take(40).uppercase(Locale.ROOT)
                            checkResult = null
                        },
                        onReceiverAccountSuffixChange = {
                            receiverAccountSuffix = it.filter(Char::isDigit).take(8)
                            checkResult = null
                        },
                        onExpectedAmountChange = { expectedAmountText = it },
                        onExpectedReceiverChange = { expectedReceiverText = it },
                        modifier = Modifier.padding(horizontal = 16.dp)
                    )
                }

                item {
                    AnimatedVisibility(
                        visible = checkResult != null,
                        enter = fadeIn() + expandVertically(),
                        exit = fadeOut() + shrinkVertically()
                    ) {
                        checkResult?.let { result ->
                            val missingCbeSuffix = result.verdict == PaymentVerdict.UNABLE_TO_CHECK &&
                                result.provider == PaymentProvider.CBE &&
                                (result.message.contains("last 8 digits", ignoreCase = true) ||
                                    result.message.contains("8 አሃዞች"))
                            VerdictStampTicket(
                                result = result,
                                isAm = isAm,
                                palette = palette,
                                showSuffixAction = missingCbeSuffix && !showAccountSuffixField,
                                onEnterSuffixClick = { showAccountSuffixField = true },
                                modifier = Modifier.padding(horizontal = 16.dp)
                            )
                        }
                    }
                }

                item {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 18.dp),
                        verticalAlignment = Alignment.Top,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.VerifiedUser,
                            contentDescription = null,
                            tint = colors.textSecondary,
                            modifier = Modifier
                                .padding(top = 1.dp)
                                .size(16.dp)
                        )
                        Text(
                            text = if (isAm) {
                                "ይህ ደረሰኙን ከአገልግሎት ሰጪው ይፋዊ ገጽ ጋር ያነጻጽራል። ለከፍተኛ ክፍያዎች ገንዘቡ ወደ ራስዎ ሂሳብ ወይም የባንክ መተግበሪያ መግባቱን ሁልጊዜ ያረጋግጡ።"
                            } else {
                                "This checks the receipt against the provider's official receipt page. For large payments, always confirm that the money arrived in your own account or bank app."
                            },
                            style = MaterialTheme.typography.bodySmall.copy(lineHeight = 17.sp),
                            color = colors.textSecondary
                        )
                    }
                }

                item {
                    HistoryLedgerSection(
                        isAm = isAm,
                        palette = palette,
                        history = history,
                        expanded = showHistory,
                        onToggleExpand = { showHistory = !showHistory },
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
                    items(history, key = { "${it.provider}_${it.transactionNumber}_${it.timestampMillis}" }) { record ->
                        HistoryTicketRow(
                            record = record,
                            isAm = isAm,
                            palette = palette,
                            modifier = Modifier.padding(horizontal = 16.dp)
                        )
                    }
                }
            }

            AnimatedVisibility(
                visible = showCameraScanner,
                enter = fadeIn(),
                exit = fadeOut()
            ) {
                ReceiptCameraScannerOverlay(
                    isAm = isAm,
                    onClose = { showCameraScanner = false },
                    onQrDetected = { qrValues ->
                        showCameraScanner = false
                        inputMode = ReceiptInputMode.SCREENSHOT
                        selectedImageUri = null
                        capturedThumbnail = null
                        scannedViaLiveQr = true
                        readError = null
                        checkResult = null
                        val parsed = parseReceiptText(ocrText = "", qrValues = qrValues)
                        applyReadResult(parsed)
                    },
                    onPhotoCaptured = { bitmap ->
                        showCameraScanner = false
                        inputMode = ReceiptInputMode.SCREENSHOT
                        selectedImageUri = null
                        scannedViaLiveQr = false
                        capturedThumbnail = createPreviewThumbnail(bitmap, maxSidePx = 360)
                        readError = null
                        checkResult = null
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
 * Renders the distinctive deep teal-slate header with dot-grid texture, back button, and 3-step indicator.
 */
@Composable
private fun ReceiptLedgerHeader(
    isAm: Boolean,
    palette: ReceiptInspectorPalette,
    activeStep: Int,
    onBackClick: () -> Unit
) {
    val langManager = LocalAppLanguage.current
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(bottomStart = 28.dp, bottomEnd = 28.dp))
            .background(
                Brush.verticalGradient(listOf(palette.headerTop, palette.headerBottom))
            )
    ) {
        // Subtle ledger dot-grid background texture.
        Canvas(modifier = Modifier.matchParentSize()) {
            val step = 22.dp.toPx()
            val dotColor = Color.White.copy(alpha = 0.06f)
            var x = step / 2f
            while (x < size.width) {
                var y = step / 2f
                while (y < size.height) {
                    drawCircle(color = dotColor, radius = 1.4.dp.toPx(), center = Offset(x, y))
                    y += step
                }
                x += step
            }
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(top = 12.dp, start = 16.dp, end = 16.dp, bottom = 18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = CircleShape,
                    color = Color.White.copy(alpha = 0.12f),
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.18f)),
                    modifier = Modifier.size(48.dp)
                ) {
                    IconButton(
                        onClick = onBackClick,
                        modifier = Modifier.testTag("receipt_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = if (isAm) "ተመለስ" else "Back",
                            tint = palette.headerText
                        )
                    }
                }

                Spacer(modifier = Modifier.width(12.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (isAm) "የክፍያ ደረሰኝ ማረጋገጫ" else "Check payment receipt",
                        style = MaterialTheme.typography.titleLarge.copy(
                            fontWeight = FontWeight.Bold,
                            fontSize = 20.sp
                        ),
                        color = palette.headerText,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = if (isAm) "በስልክዎ ላይ OCR/QR • ይፋዊ ፍተሻ" else "On-device OCR/QR • Official lookup",
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.headerMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = Color.White.copy(alpha = 0.12f),
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.18f)),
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
                            color = palette.headerText
                        )
                    }
                }
            }

            // Compact 3-step horizontal workflow indicator.
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                StepPill(
                    step = 1,
                    label = if (isAm) "ግቤት" else "Input",
                    active = activeStep >= 1,
                    palette = palette,
                    modifier = Modifier.weight(1f)
                )
                StepPill(
                    step = 2,
                    label = if (isAm) "ዝርዝር" else "Details",
                    active = activeStep >= 2,
                    palette = palette,
                    modifier = Modifier.weight(1f)
                )
                StepPill(
                    step = 3,
                    label = if (isAm) "ውሳኔ" else "Verdict",
                    active = activeStep >= 3,
                    palette = palette,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

/**
 * Renders one numbered step pill inside the header progress strip.
 */
@Composable
private fun StepPill(
    step: Int,
    label: String,
    active: Boolean,
    palette: ReceiptInspectorPalette,
    modifier: Modifier = Modifier
) {
    val bg = if (active) Color.White.copy(alpha = 0.18f) else Color.White.copy(alpha = 0.06f)
    val textColor = if (active) palette.headerText else palette.headerMuted.copy(alpha = 0.65f)
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(bg)
            .padding(horizontal = 10.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
    ) {
        Box(
            modifier = Modifier
                .size(18.dp)
                .clip(CircleShape)
                .background(if (active) palette.accent else Color.White.copy(alpha = 0.2f)),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = step.toString(),
                style = MaterialTheme.typography.labelSmall.copy(
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 10.sp
                ),
                color = if (active) palette.onAccent else palette.headerText
            )
        }
        Spacer(modifier = Modifier.width(6.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
            color = textColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/**
 * Renders the two-tab mode switcher toggling between Screenshot Upload and Link / ID entry.
 */
@Composable
private fun ModeSegmentedTabs(
    isAm: Boolean,
    palette: ReceiptInspectorPalette,
    mode: ReceiptInputMode,
    onModeChange: (ReceiptInputMode) -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(palette.subtleBg)
            .border(1.dp, palette.ticketBorder, RoundedCornerShape(14.dp))
            .padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        SegmentedOption(
            icon = Icons.Outlined.QrCodeScanner,
            label = if (isAm) "ካሜራ / ፎቶ" else "Camera / Photo",
            selected = mode == ReceiptInputMode.SCREENSHOT,
            palette = palette,
            onClick = { onModeChange(ReceiptInputMode.SCREENSHOT) },
            modifier = Modifier
                .weight(1f)
                .testTag("mode_tab_screenshot")
        )
        SegmentedOption(
            icon = Icons.Outlined.Link,
            label = if (isAm) "ሊንክ / ቁጥር" else "Link or ID",
            selected = mode == ReceiptInputMode.LINK_OR_ID,
            palette = palette,
            onClick = { onModeChange(ReceiptInputMode.LINK_OR_ID) },
            modifier = Modifier
                .weight(1f)
                .testTag("mode_tab_link")
        )
    }
}

/**
 * Renders one tab item inside the receipt input mode switcher.
 */
@Composable
private fun SegmentedOption(
    icon: ImageVector,
    label: String,
    selected: Boolean,
    palette: ReceiptInspectorPalette,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(10.dp),
        color = if (selected) palette.ticketBg else Color.Transparent,
        border = if (selected) BorderStroke(1.dp, palette.ticketBorder) else null,
        modifier = modifier.heightIn(min = 48.dp)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (selected) palette.accent else ETBTheme.colors.textSecondary,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium.copy(
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                ),
                color = if (selected) ETBTheme.colors.textPrimary else ETBTheme.colors.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/**
 * Creates a small in-memory preview Bitmap for the dropzone without saving anything to disk.
 */
private fun createPreviewThumbnail(source: Bitmap, maxSidePx: Int): Bitmap {
    val longest = maxOf(source.width, source.height)
    if (longest <= maxSidePx) return source.copy(source.config ?: Bitmap.Config.ARGB_8888, false)
    val ratio = maxSidePx.toFloat() / longest
    val width = (source.width * ratio).toInt().coerceAtLeast(1)
    val height = (source.height * ratio).toInt().coerceAtLeast(1)
    return Bitmap.createScaledBitmap(source, width, height, true)
}

/**
 * Renders a flatbed-scanner-style dashed dropzone offering both live camera QR/photo scanning
 * and screenshot selection from the device.
 */
@Composable
private fun ScreenshotScannerDropzone(
    isAm: Boolean,
    palette: ReceiptInspectorPalette,
    selectedImageUri: Uri?,
    capturedThumbnail: Bitmap?,
    scannedViaLiveQr: Boolean,
    isReadingImage: Boolean,
    readError: String?,
    onScanWithCamera: () -> Unit,
    onPickImage: () -> Unit
) {
    val colors = ETBTheme.colors
    val hasPreview = selectedImageUri != null || capturedThumbnail != null || scannedViaLiveQr

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 164.dp)
                .clip(RoundedCornerShape(20.dp))
                .background(palette.ticketBg)
        ) {
            // Dashed perimeter with scanner registration corners.
            Canvas(modifier = Modifier.matchParentSize()) {
                val inset = 2.dp.toPx()
                drawRoundRect(
                    color = palette.ticketBorder,
                    topLeft = Offset(inset, inset),
                    size = androidx.compose.ui.geometry.Size(size.width - inset * 2, size.height - inset * 2),
                    cornerRadius = CornerRadius(20.dp.toPx()),
                    style = Stroke(
                        width = 1.4.dp.toPx(),
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 10f))
                    )
                )
                val arm = 18.dp.toPx()
                val pad = 12.dp.toPx()
                val stroke = 2.6.dp.toPx()
                val c = palette.accent
                drawLine(c, Offset(pad, pad + arm), Offset(pad, pad), stroke, StrokeCap.Round)
                drawLine(c, Offset(pad, pad), Offset(pad + arm, pad), stroke, StrokeCap.Round)
                drawLine(c, Offset(size.width - pad - arm, pad), Offset(size.width - pad, pad), stroke, StrokeCap.Round)
                drawLine(c, Offset(size.width - pad, pad), Offset(size.width - pad, pad + arm), stroke, StrokeCap.Round)
                drawLine(c, Offset(pad, size.height - pad - arm), Offset(pad, size.height - pad), stroke, StrokeCap.Round)
                drawLine(c, Offset(pad, size.height - pad), Offset(pad + arm, size.height - pad), stroke, StrokeCap.Round)
                drawLine(c, Offset(size.width - pad - arm, size.height - pad), Offset(size.width - pad, size.height - pad), stroke, StrokeCap.Round)
                drawLine(c, Offset(size.width - pad, size.height - pad), Offset(size.width - pad, size.height - pad - arm), stroke, StrokeCap.Round)
            }

            if (!hasPreview) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 22.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(50.dp)
                            .clip(CircleShape)
                            .background(palette.accent.copy(alpha = 0.14f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.DocumentScanner,
                            contentDescription = null,
                            tint = palette.accent,
                            modifier = Modifier.size(25.dp)
                        )
                    }
                    Text(
                        text = if (isAm) "ደረሰኝ በካሜራ ቃኝ ወይም ምስል ምረጥ" else "Scan receipt or upload screenshot",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = colors.textPrimary,
                        textAlign = TextAlign.Center
                    )
                    Text(
                        text = if (isAm) {
                            "QR ኮድና ጽሁፍ በስልክዎ ላይ ብቻ ይነበባሉ — ምስሉ አይላክም"
                        } else {
                            "Live QR & OCR run privately on your phone — image never leaves"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textSecondary,
                        textAlign = TextAlign.Center
                    )

                    Spacer(modifier = Modifier.height(2.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Button(
                            onClick = onScanWithCamera,
                            enabled = !isReadingImage,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = palette.accent,
                                contentColor = palette.onAccent
                            ),
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("scan_receipt_camera_button")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.PhotoCamera,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = if (isAm) "ካሜራ" else "Use camera",
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        OutlinedButton(
                            onClick = onPickImage,
                            enabled = !isReadingImage,
                            border = BorderStroke(1.dp, palette.ticketBorder),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.textPrimary),
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("pick_receipt_image_button")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Image,
                                contentDescription = null,
                                tint = palette.accent,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = if (isAm) "ስክሪንሾት" else "Screenshot",
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            } else {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(18.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    when {
                        selectedImageUri != null -> {
                            AsyncImage(
                                model = selectedImageUri,
                                contentDescription = if (isAm) "የተመረጠ የደረሰኝ ምስል" else "Selected receipt preview",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(width = 82.dp, height = 114.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .border(1.dp, palette.ticketBorder, RoundedCornerShape(12.dp))
                            )
                        }
                        capturedThumbnail != null -> {
                            Image(
                                bitmap = capturedThumbnail.asImageBitmap(),
                                contentDescription = if (isAm) "በካሜራ የተነሳ የደረሰኝ ምስል" else "Captured receipt preview",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(width = 82.dp, height = 114.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .border(1.dp, palette.ticketBorder, RoundedCornerShape(12.dp))
                            )
                        }
                        else -> {
                            Box(
                                modifier = Modifier
                                    .size(width = 82.dp, height = 104.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(palette.accent.copy(alpha = 0.14f))
                                    .border(1.dp, palette.accent.copy(alpha = 0.4f), RoundedCornerShape(12.dp)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.QrCodeScanner,
                                    contentDescription = if (isAm) "QR ኮድ ተነቧል" else "QR code scanned",
                                    tint = palette.accent,
                                    modifier = Modifier.size(34.dp)
                                )
                            }
                        }
                    }

                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (isReadingImage) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                CircularProgressIndicator(
                                    color = palette.accent,
                                    strokeWidth = 2.dp,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = if (isAm) "በማንበብ ላይ…" else "Reading QR & OCR…",
                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                    color = palette.accent
                                )
                            }
                        } else {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.CheckCircle,
                                    contentDescription = null,
                                    tint = colors.genuineFg,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = if (scannedViaLiveQr) {
                                        if (isAm) "QR በካሜራ ተነቧል" else "QR scanned live"
                                    } else {
                                        if (isAm) "በስልክዎ ላይ ተነቧል" else "Read locally"
                                    },
                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                    color = colors.textPrimary
                                )
                            }
                        }
                        Text(
                            text = if (isAm) {
                                "ከታች ያለውን የግብይት ቁጥር ያረጋግጡና ካስፈለገ ያስተካክሉ።"
                            } else {
                                "Confirm the extracted ID below and fix any OCR typo before checking."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.textSecondary
                        )
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Surface(
                                onClick = onScanWithCamera,
                                enabled = !isReadingImage,
                                shape = RoundedCornerShape(10.dp),
                                color = palette.accent.copy(alpha = 0.14f),
                                border = BorderStroke(1.dp, palette.accent.copy(alpha = 0.35f)),
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("scan_receipt_camera_button")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.PhotoCamera,
                                        contentDescription = null,
                                        tint = palette.accent,
                                        modifier = Modifier.size(15.dp)
                                    )
                                    Text(
                                        text = if (isAm) "ድጋሚ ቃኝ" else "Rescan",
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                        color = colors.textPrimary
                                    )
                                }
                            }
                            Surface(
                                onClick = onPickImage,
                                enabled = !isReadingImage,
                                shape = RoundedCornerShape(10.dp),
                                color = palette.subtleBg,
                                border = BorderStroke(1.dp, palette.ticketBorder),
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("pick_receipt_image_button")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Refresh,
                                        contentDescription = null,
                                        tint = palette.accent,
                                        modifier = Modifier.size(15.dp)
                                    )
                                    Text(
                                        text = if (isAm) "ፎቶ" else "Photo",
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                        color = colors.textPrimary
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        if (!readError.isNullOrBlank()) {
            Text(
                text = readError,
                style = MaterialTheme.typography.bodySmall,
                color = colors.amberFg,
                modifier = Modifier.padding(horizontal = 4.dp)
            )
        }
    }
}

/**
 * Renders the focused monospace paste console for entering a receipt link or bare transaction number.
 */
@Composable
private fun LinkAndIdConsole(
    isAm: Boolean,
    palette: ReceiptInspectorPalette,
    pastedInput: String,
    readError: String?,
    onPastedInputChange: (String) -> Unit
) {
    val colors = ETBTheme.colors
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = palette.ticketBg,
        border = BorderStroke(1.dp, palette.ticketBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = if (isAm) "ሊንክ ወይም የግብይት ቁጥር ይለጥፉ" else "Paste receipt link or transaction ID",
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                color = colors.textPrimary
            )
            OutlinedTextField(
                value = pastedInput,
                onValueChange = onPastedInputChange,
                placeholder = {
                    Text(
                        text = if (isAm) "ለምሳሌ DDQ18SQ4KF ወይም FT..." else "e.g. DDQ18SQ4KF or https://...",
                        fontFamily = FontFamily.Monospace
                    )
                },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Outlined.Link,
                        contentDescription = null,
                        tint = palette.accent
                    )
                },
                trailingIcon = {
                    if (pastedInput.isNotEmpty()) {
                        IconButton(onClick = { onPastedInputChange("") }) {
                            Icon(
                                imageVector = Icons.Outlined.Clear,
                                contentDescription = if (isAm) "አጽዳ" else "Clear"
                            )
                        }
                    }
                },
                singleLine = true,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = palette.accent,
                    unfocusedBorderColor = palette.ticketBorder
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("receipt_paste_input")
            )
            if (!readError.isNullOrBlank()) {
                Text(
                    text = readError,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.amberFg
                )
            }
        }
    }
}

/**
 * Displays a prominent red security warning banner whenever an unofficial URL is detected.
 */
@Composable
private fun UnofficialHostBanner(
    isAm: Boolean,
    unofficialUrls: List<String>,
    modifier: Modifier = Modifier
) {
    val colors = ETBTheme.colors
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = colors.suspectBg,
        border = BorderStroke(1.5.dp, colors.suspectFg.copy(alpha = 0.6f)),
        modifier = modifier
            .fillMaxWidth()
            .testTag("unofficial_host_warning")
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                imageVector = Icons.Outlined.WarningAmber,
                contentDescription = null,
                tint = colors.suspectFg,
                modifier = Modifier.size(22.dp)
            )
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = unofficialWebsiteWarning(isAm),
                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
                    color = colors.suspectFg
                )
                unofficialUrls.forEach { url ->
                    Text(
                        text = url,
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                        color = colors.textSecondary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

/**
 * Renders side-by-side selectable Telebirr and CBE brand cards instead of generic filter chips.
 */
@Composable
private fun ProviderBrandSelector(
    isAm: Boolean,
    palette: ReceiptInspectorPalette,
    selectedProvider: PaymentProvider?,
    onSelect: (PaymentProvider) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = ETBTheme.colors
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = if (isAm) "አገልግሎት ሰጪ" else "Payment provider",
            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
            color = colors.textPrimary
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            ProviderTile(
                title = if (isAm) "ቴሌብር" else "Telebirr",
                subtitle = if (isAm) "ኢትዮ ቴሌኮም" else "ethio telecom",
                icon = Icons.Outlined.PhoneAndroid,
                accent = palette.telebirrAccent,
                selected = selectedProvider == PaymentProvider.TELEBIRR,
                palette = palette,
                onClick = { onSelect(PaymentProvider.TELEBIRR) },
                modifier = Modifier
                    .weight(1f)
                    .testTag("provider_chip_telebirr")
            )
            ProviderTile(
                title = if (isAm) "ሲቢኢ (CBE)" else "CBE",
                subtitle = if (isAm) "ኢትዮጵያ ንግድ ባንክ" else "Commercial Bank",
                icon = Icons.Outlined.AccountBalance,
                accent = palette.cbeAccent,
                selected = selectedProvider == PaymentProvider.CBE,
                palette = palette,
                onClick = { onSelect(PaymentProvider.CBE) },
                modifier = Modifier
                    .weight(1f)
                    .testTag("provider_chip_cbe")
            )
        }
    }
}

/**
 * Renders one selectable provider card with an accent icon badge and active checkmark.
 */
@Composable
private fun ProviderTile(
    title: String,
    subtitle: String,
    icon: ImageVector,
    accent: Color,
    selected: Boolean,
    palette: ReceiptInspectorPalette,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = ETBTheme.colors
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(16.dp),
        color = if (selected) accent.copy(alpha = 0.14f) else palette.ticketBg,
        border = BorderStroke(
            width = if (selected) 1.8.dp else 1.dp,
            color = if (selected) accent else palette.ticketBorder
        ),
        modifier = modifier.heightIn(min = 66.dp)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(accent.copy(alpha = 0.18f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier.size(18.dp)
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    color = colors.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (selected) {
                Box(
                    modifier = Modifier
                        .size(20.dp)
                        .clip(CircleShape)
                        .background(accent),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Check,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(13.dp)
                    )
                }
            }
        }
    }
}

/**
 * Renders the editable transaction ID and optional verification fields inside a perforated receipt stub card.
 */
@Composable
private fun PerforatedReceiptStub(
    isAm: Boolean,
    palette: ReceiptInspectorPalette,
    selectedProvider: PaymentProvider?,
    transactionNumber: String,
    receiverAccountSuffix: String,
    showAccountSuffixField: Boolean,
    expectedAmountText: String,
    expectedReceiverText: String,
    extractedClaims: ReceiptClaims?,
    showExpectedDetails: Boolean,
    onToggleExpectedDetails: () -> Unit,
    onTransactionNumberChange: (String) -> Unit,
    onReceiverAccountSuffixChange: (String) -> Unit,
    onExpectedAmountChange: (String) -> Unit,
    onExpectedReceiverChange: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = ETBTheme.colors
    val needsCbeAccountSuffix = showAccountSuffixField &&
        selectedProvider == PaymentProvider.CBE &&
        transactionNumber.startsWith("FT", ignoreCase = true) &&
        transactionNumber.length in 2..17
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = palette.ticketBg,
        border = BorderStroke(1.dp, palette.ticketBorder),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (isAm) "የግብይት ቁጥር (ሊስተካከል ይችላል)" else "Transaction number",
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                        color = colors.textPrimary
                    )
                    Text(
                        text = if (isAm) "O እና 0 ያረጋግጡ" else "Check O vs 0",
                        style = MaterialTheme.typography.labelSmall,
                        color = palette.accent
                    )
                }

                OutlinedTextField(
                    value = transactionNumber,
                    onValueChange = onTransactionNumberChange,
                    placeholder = {
                        Text(
                            text = if (isAm) "ለምሳሌ DDQ18SQ4KF" else "DDQ18SQ4KF",
                            fontFamily = FontFamily.Monospace
                        )
                    },
                    textStyle = MaterialTheme.typography.titleMedium.copy(
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.sp
                    ),
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = palette.accent,
                        unfocusedBorderColor = palette.ticketBorder
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("transaction_number_input")
                )

                AnimatedVisibility(visible = needsCbeAccountSuffix) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = if (isAm) {
                                "የተቀባይ ሂሳብ የመጨረሻ 8 አሃዞች (ለ CBE FT ቁጥር)"
                            } else {
                                "Receiver account last 8 digits (for CBE FT)"
                            },
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = palette.cbeAccent
                        )
                        OutlinedTextField(
                            value = receiverAccountSuffix,
                            onValueChange = onReceiverAccountSuffixChange,
                            placeholder = {
                                Text(
                                    text = if (isAm) "ለምሳሌ 12345678" else "e.g. 12345678",
                                    fontFamily = FontFamily.Monospace
                                )
                            },
                            textStyle = MaterialTheme.typography.bodyLarge.copy(
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.SemiBold,
                                letterSpacing = 1.sp
                            ),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = palette.cbeAccent,
                                unfocusedBorderColor = palette.cbeAccent.copy(alpha = 0.45f)
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("cbe_account_suffix_input")
                        )
                        Text(
                            text = if (isAm) {
                                "የድሮ CBE FT ደረሰኞችን በ apps.cbe.com.et ለማረጋገጥ ያስፈልጋል።"
                            } else {
                                "Legacy CBE FT receipts need the receiver's last 8 digits to fetch the official PDF slip."
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.textSecondary
                        )
                    }
                }

                if (
                    extractedClaims?.amount != null ||
                    !extractedClaims?.receiverText.isNullOrBlank() ||
                    !extractedClaims?.receiverAccountSuffix.isNullOrBlank()
                ) {
                    val readParts = buildList {
                        extractedClaims.amount?.let {
                            add(
                                if (isAm) "ከምስሉ: ${formatAmount(it)} ብር"
                                else "From image: ${formatAmount(it)} ETB"
                            )
                        }
                        extractedClaims.receiverText?.takeIf { it.isNotBlank() }?.let {
                            add(if (isAm) "ተቀባይ: $it" else "To: $it")
                        }
                        extractedClaims.receiverAccountSuffix?.takeIf { it.length == 8 }?.let { suffix ->
                            add(
                                if (isAm) "ሂሳብ: ••••${suffix.takeLast(4)}"
                                else "Acct: ••••${suffix.takeLast(4)}"
                            )
                        }
                    }
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = palette.subtleBg
                    ) {
                        Text(
                            text = readParts.joinToString(" · "),
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.textSecondary,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 10.dp, vertical = 7.dp)
                        )
                    }
                }
            }

            PerforationDivider(palette = palette)

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .clickable(onClick = onToggleExpectedDetails)
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = if (isAm) "የምጠብቀው መጠን / ተቀባይ (አማራጭ)" else "Expected amount & receiver (optional)",
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = colors.textSecondary
                )
                Icon(
                    imageVector = if (showExpectedDetails) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
                    contentDescription = null,
                    tint = colors.textSecondary
                )
            }

            AnimatedVisibility(visible = showExpectedDetails) {
                Column(
                    modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedTextField(
                        value = expectedAmountText,
                        onValueChange = onExpectedAmountChange,
                        label = { Text(if (isAm) "የምጠብቀው መጠን (ETB)" else "Amount I expect (ETB)") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = palette.accent,
                            unfocusedBorderColor = palette.ticketBorder
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("expected_amount_input")
                    )
                    OutlinedTextField(
                        value = expectedReceiverText,
                        onValueChange = onExpectedReceiverChange,
                        label = {
                            Text(
                                if (isAm) "ተቀባይ ስም ወይም የመጨረሻ 4 አሃዞች"
                                else "Receiver name or last 4 digits I expect"
                            )
                        },
                        singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = palette.accent,
                            unfocusedBorderColor = palette.ticketBorder
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("expected_receiver_input")
                    )
                }
            }
        }
    }
}

/**
 * Draws a horizontal dashed tear-line with semicircular receipt-stub cutouts on both edges.
 */
@Composable
private fun PerforationDivider(palette: ReceiptInspectorPalette) {
    Canvas(
        modifier = Modifier
            .fillMaxWidth()
            .height(20.dp)
    ) {
        val midY = size.height / 2f
        val notchRadius = 9.dp.toPx()
        drawCircle(color = palette.canvas, radius = notchRadius, center = Offset(0f, midY))
        drawCircle(color = palette.canvas, radius = notchRadius, center = Offset(size.width, midY))
        drawLine(
            color = palette.ticketBorder,
            start = Offset(notchRadius + 6.dp.toPx(), midY),
            end = Offset(size.width - notchRadius - 6.dp.toPx(), midY),
            strokeWidth = 1.4.dp.toPx(),
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f))
        )
    }
}

/**
 * Anchored bottom verification bar keeping the primary action reachable with one thumb.
 */
@Composable
private fun VerifyBottomDock(
    isAm: Boolean,
    palette: ReceiptInspectorPalette,
    canCheck: Boolean,
    isChecking: Boolean,
    onCheckClick: () -> Unit
) {
    Surface(
        color = palette.ticketBg,
        shadowElevation = 8.dp,
        border = BorderStroke(1.dp, palette.ticketBorder)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Button(
                onClick = onCheckClick,
                enabled = canCheck,
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = palette.accent,
                    contentColor = palette.onAccent
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 600.dp)
                    .heightIn(min = 52.dp)
                    .testTag("check_with_provider_button")
            ) {
                if (isChecking) {
                    CircularProgressIndicator(
                        color = palette.onAccent,
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = if (isAm) "በማረጋገጥ ላይ…" else "Checking provider…",
                        fontWeight = FontWeight.Bold
                    )
                } else {
                    Text(
                        text = if (isAm) "ከአገልግሎት ሰጪው ጋር አረጋግጥ" else "Check with provider",
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp
                    )
                }
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Icon(
                    imageVector = Icons.Outlined.Lock,
                    contentDescription = null,
                    tint = ETBTheme.colors.textSecondary,
                    modifier = Modifier.size(12.dp)
                )
                Text(
                    text = if (isAm) "የግብይት ቁጥሩ ብቻ ወደ ይፋዊ ገጽ ይላካል" else "Only the transaction number is sent to the official page",
                    style = MaterialTheme.typography.labelSmall,
                    color = ETBTheme.colors.textSecondary
                )
            }
        }
    }
}

/**
 * Displays the high-impact verification verdict card with stamp icon, hero amount, and comparison details.
 */
@Composable
private fun VerdictStampTicket(
    result: PaymentCheckResult,
    isAm: Boolean,
    palette: ReceiptInspectorPalette,
    showSuffixAction: Boolean = false,
    onEnterSuffixClick: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val colors = ETBTheme.colors
    val style = resolveVerdictStyle(
        verdict = result.verdict,
        isAm = isAm,
        genuineFg = colors.genuineFg,
        genuineBg = colors.genuineBg,
        suspectFg = colors.suspectFg,
        suspectBg = colors.suspectBg,
        amberFg = colors.amberFg,
        amberBg = colors.amberBg
    )

    Surface(
        shape = RoundedCornerShape(22.dp),
        color = style.background,
        border = BorderStroke(1.8.dp, style.foreground.copy(alpha = 0.55f)),
        modifier = modifier
            .fillMaxWidth()
            .testTag("payment_result_card")
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(style.foreground.copy(alpha = 0.16f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = style.icon,
                        contentDescription = style.title,
                        tint = style.foreground,
                        modifier = Modifier.size(28.dp)
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = style.title,
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold),
                        color = style.foreground
                    )
                    Text(
                        text = result.message,
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textPrimary
                    )
                }
            }

            result.providerReceipt?.let { receipt ->
                receipt.amount?.let { amt ->
                    Text(
                        text = "${formatAmount(amt)} ETB",
                        style = MaterialTheme.typography.headlineMedium.copy(
                            fontWeight = FontWeight.ExtraBold
                        ).tabular(),
                        color = colors.textPrimary
                    )
                }
                HorizontalDivider(color = style.foreground.copy(alpha = 0.22f))
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    DetailPairRow(
                        label = if (isAm) "ላኪ" else "Sender",
                        value = receipt.sender.orEmpty().ifBlank { "—" }
                    )
                    DetailPairRow(
                        label = if (isAm) "ተቀባይ" else "Receiver",
                        value = receipt.receiver.orEmpty().ifBlank { "—" }
                    )
                    DetailPairRow(
                        label = if (isAm) "ቀን" else "Date",
                        value = receipt.dateText.orEmpty().ifBlank { "—" }
                    )
                    DetailPairRow(
                        label = if (isAm) "ሁኔታ" else "Status",
                        value = receipt.status.ifBlank { if (isAm) "ያልታወቀ" else "Unknown" }
                    )
                }
            }

            if (result.mismatches.isNotEmpty()) {
                HorizontalDivider(color = colors.suspectFg.copy(alpha = 0.25f))
                result.mismatches.forEach { mismatch ->
                    Row(
                        verticalAlignment = Alignment.Top,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Cancel,
                            contentDescription = null,
                            tint = colors.suspectFg,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = mismatch,
                            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                            color = colors.suspectFg
                        )
                    }
                }
            }

            if (result.warnings.isNotEmpty()) {
                HorizontalDivider(color = colors.amberFg.copy(alpha = 0.25f))
                result.warnings.forEach { warning ->
                    Row(
                        verticalAlignment = Alignment.Top,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.WarningAmber,
                            contentDescription = null,
                            tint = colors.amberFg,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = warning,
                            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                            color = colors.amberFg
                        )
                    }
                }
            }

            if (showSuffixAction) {
                OutlinedButton(
                    onClick = onEnterSuffixClick,
                    border = BorderStroke(1.dp, style.foreground.copy(alpha = 0.5f)),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = style.foreground),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("reveal_cbe_suffix_button")
                ) {
                    Text(
                        text = if (isAm) {
                            "የተቀባዩን የመጨረሻ 8 አሃዞች አስገባ"
                        } else {
                            "Enter receiver's last 8 digits"
                        },
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
    }
}

/**
 * Renders one two-column key/value row inside the verdict receipt ticket.
 */
@Composable
private fun DetailPairRow(label: String, value: String) {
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
 * Renders the collapsible header row for the previous receipt checks ledger.
 */
@Composable
private fun HistoryLedgerSection(
    isAm: Boolean,
    palette: ReceiptInspectorPalette,
    history: List<PaymentCheckRecord>,
    expanded: Boolean,
    onToggleExpand: () -> Unit,
    onClear: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = ETBTheme.colors
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = palette.ticketBg,
        border = BorderStroke(1.dp, palette.ticketBorder),
        modifier = modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 50.dp)
                .clickable(onClick = onToggleExpand)
                .padding(start = 14.dp, end = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Outlined.History,
                contentDescription = null,
                tint = palette.accent,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = if (isAm) "ያለፉ ፍተሻዎች (${history.size})" else "Previous checks (${history.size})",
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                color = colors.textPrimary,
                modifier = Modifier.weight(1f)
            )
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
                    Text(if (isAm) "አጥፋ" else "Clear history")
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
 * Renders one compact ledger history item showing verdict dot, provider, monospace ID, and date.
 */
@Composable
private fun HistoryTicketRow(
    record: PaymentCheckRecord,
    isAm: Boolean,
    palette: ReceiptInspectorPalette,
    modifier: Modifier = Modifier
) {
    val colors = ETBTheme.colors
    val badgeColor = when (record.verdict) {
        PaymentVerdict.VERIFIED -> colors.genuineFg
        PaymentVerdict.MISMATCH, PaymentVerdict.NOT_FOUND -> colors.suspectFg
        PaymentVerdict.UNABLE_TO_CHECK -> colors.amberFg
    }
    val dateLabel = remember(record.timestampMillis) {
        SimpleDateFormat("MMM d, HH:mm", Locale.US).format(Date(record.timestampMillis))
    }

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = palette.ticketBg,
        border = BorderStroke(1.dp, palette.ticketBorder),
        modifier = modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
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
                val sub = buildList {
                    add(providerName(record.provider, isAm))
                    record.amount?.let { add("$it ETB") }
                    add(dateLabel)
                }.joinToString(" · ")
                Text(
                    text = sub,
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.textSecondary
                )
            }
            Text(
                text = compactVerdictText(record.verdict, isAm),
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                color = badgeColor
            )
        }
    }
}

/**
 * Styling holder for a verdict card header and border.
 */
private data class ReceiptVerdictStyle(
    val title: String,
    val foreground: Color,
    val background: Color,
    val icon: ImageVector
)

/**
 * Maps a PaymentVerdict to its localized headline, semantic colors, and icon.
 */
private fun resolveVerdictStyle(
    verdict: PaymentVerdict,
    isAm: Boolean,
    genuineFg: Color,
    genuineBg: Color,
    suspectFg: Color,
    suspectBg: Color,
    amberFg: Color,
    amberBg: Color
): ReceiptVerdictStyle {
    return when (verdict) {
        PaymentVerdict.VERIFIED -> ReceiptVerdictStyle(
            title = if (isAm) "ከአገልግሎት ሰጪው መረጃ ጋር ይዛመዳል" else "Matches the provider's record",
            foreground = genuineFg,
            background = genuineBg,
            icon = Icons.Outlined.CheckCircle
        )
        PaymentVerdict.MISMATCH -> ReceiptVerdictStyle(
            title = if (isAm) "ዝርዝሮቹ አይዛመዱም፡ ሀሰተኛ ወይም የተስተካከለ ደረሰኝ ሊሆን ይችላል" else "Details do not match: possible fake or edited receipt",
            foreground = suspectFg,
            background = suspectBg,
            icon = Icons.Outlined.Cancel
        )
        PaymentVerdict.NOT_FOUND -> ReceiptVerdictStyle(
            title = if (isAm) "በአገልግሎት ሰጪው ገጽ ላይ አልተገኘም" else "Not found on the provider's page",
            foreground = suspectFg,
            background = suspectBg,
            icon = Icons.Outlined.ErrorOutline
        )
        PaymentVerdict.UNABLE_TO_CHECK -> ReceiptVerdictStyle(
            title = if (isAm) "ማረጋገጥ አልተቻለም (ውሳኔ የለም)" else "Could not check (no verdict)",
            foreground = amberFg,
            background = amberBg,
            icon = Icons.Outlined.WarningAmber
        )
    }
}

/**
 * Returns a localized provider display label.
 */
private fun providerName(provider: PaymentProvider, isAm: Boolean): String {
    return when (provider) {
        PaymentProvider.TELEBIRR -> if (isAm) "ቴሌብር" else "Telebirr"
        PaymentProvider.CBE -> if (isAm) "ሲቢኢ" else "CBE"
    }
}

/**
 * Returns a concise localized status label for compact history rows.
 */
private fun compactVerdictText(verdict: PaymentVerdict, isAm: Boolean): String {
    return when (verdict) {
        PaymentVerdict.VERIFIED -> if (isAm) "ተረጋግጧል" else "Verified"
        PaymentVerdict.MISMATCH -> if (isAm) "አይዛመድም" else "Mismatch"
        PaymentVerdict.NOT_FOUND -> if (isAm) "አልተገኘም" else "Not found"
        PaymentVerdict.UNABLE_TO_CHECK -> if (isAm) "አልተረጋገጠም" else "Unable"
    }
}
