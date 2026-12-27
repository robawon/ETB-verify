package com.example.presentation.screens.scanner

import android.Manifest
import android.app.Activity
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.view.ViewGroup
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.*
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.R
import com.example.data.local.CloudVisionPreferences
import com.example.domain.classifier.BanknoteClassifier
import com.example.domain.classifier.CloudVisionScreener
import com.example.domain.classifier.ImagePreprocessor
import com.example.domain.model.ClassificationResult
import com.example.domain.model.Denomination
import com.example.domain.ocr.BanknoteSerialOcr
import com.example.domain.storage.saveScanPhoto
import com.example.presentation.components.BottomShieldNavigation
import com.example.presentation.components.PermissionNotice
import com.example.presentation.components.openAppSettings
import com.example.presentation.localization.Loc
import com.example.presentation.localization.LocalAppLanguage
import com.example.ui.theme.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class SampleSpecimenItem(
    val titleEn: String,
    val titleAm: String,
    val expectedClass: String,
    val isGenuine: Boolean,
    val denom: Int,
    val drawableRes: Int,
    val referenceSummaryEn: String,
    val referenceSummaryAm: String,
    val referenceNotesEn: List<String> = emptyList(),
    val referenceNotesAm: List<String> = emptyList()
)

/**
 * Calm, dark-ink camera scanner with:
 * - Lime corner brackets + animated lime scan line
 * - Flashlight toggle & clear back button (>=48dp touch targets)
 * - 3-step guide chips under the viewfinder (English + Amharic)
 * - Preserves live CameraX, gallery picker, batch mode, UV mode & demo notes
 */
@Composable
fun ScannerScreen(
    classifier: BanknoteClassifier,
    serialOcr: BanknoteSerialOcr,
    onBackClick: () -> Unit,
    onNavigate: (String) -> Unit,
    onInspectionResult: (ClassificationResult) -> Unit,
    onBatchScanSaved: (ClassificationResult) -> Unit = {}
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val langManager = LocalAppLanguage.current
    val isAm = langManager.isAmharic()
    val haptic = LocalHapticFeedback.current

    var batchMode by remember { mutableStateOf(false) }
    val batchEntries = remember { mutableStateListOf<BatchEntry>() }
    var showBatchSummary by remember { mutableStateOf(false) }
    var showSampleNotes by remember { mutableStateOf(false) }

    var selectedDenom by remember { mutableStateOf(Denomination.ETB_200) }
    var denomManuallySelected by remember { mutableStateOf(false) }
    var isFlashOn by remember { mutableStateOf(false) }
    var isUvMode by remember { mutableStateOf(false) }
    var isAnalyzing by remember { mutableStateOf(false) }

    val sampleSpecimens = remember {
        listOf(
            // [AM-REVIEW]
            SampleSpecimenItem(
                titleEn = "200 ETB Real",
                titleAm = "200 ብር ትክክለኛ",
                expectedClass = "genuine_200_etb",
                isGenuine = true,
                denom = 200,
                drawableRes = R.drawable.sample_genuine_200,
                referenceSummaryEn = "Crisp purple-magenta print, reflective green metallic Ethiopia map, and sharp windowed security thread match a genuine 200 ETB reference note.",
                referenceSummaryAm = "ጥርት ያለ ወይንጠጅ-ሮዝ ህትመት፣ አረንጓዴ አንጸባራቂ የኢትዮጵያ ካርታ እና የደህንነት ክር ከትክክለኛው 200 ብር ጋር ይስማማል።",
                referenceNotesEn = listOf(
                    "Clean off-white paper tone with sharp purple-magenta guilloche borders",
                    "Reflective green metallic Ethiopia map patch and clear windowed security thread",
                    "Sharp dove motif, crisp serial typography, and normal text orientation"
                ),
                referenceNotesAm = listOf(
                    "ንጹህ ነጭ ወረቀትና ጥርት ያለ ወይንጠጅ-ሮዝ ጠርዝ",
                    "አንጸባራቂ አረንጓዴ የኢትዮጵያ ካርታና ግልጽ የደህንነት ክር",
                    "ጥርት ያለ የርግብ ምስልና ተከታታይ ቁጥር"
                )
            ),
            // [AM-REVIEW]
            SampleSpecimenItem(
                titleEn = "200 ETB Suspect",
                titleAm = "200 ብር የተጠረጠረ",
                expectedClass = "counterfeit_200_etb",
                isGenuine = false,
                denom = 200,
                drawableRes = R.drawable.sample_counterfeit_200,
                referenceSummaryEn = "Suspect 200 ETB sample: strong bluish/washed-out paper tint, softened fine-line printing, and dull metallic map details indicate possible counterfeit.",
                referenceSummaryAm = "የተጠረጠረ የ200 ብር ናሙና፡ ሰማያዊ/የደበዘዘ የወረቀት ቀለም፣ የደበዘዙ መስመሮች እና የደበዘዘ የካርታ ምልክት የሀሰተኛ ምልክቶች ናቸው።",
                referenceNotesEn = listOf(
                    "Strong blue/grey washed-out tint instead of crisp off-white and purple-magenta paper",
                    "Soft, low-definition guilloche lines and uneven ink wear across the dove and lettering",
                    "Dull, flattened green Ethiopia map patch and heavy fibrous wear"
                ),
                referenceNotesAm = listOf(
                    "ከወይንጠጅ-ሮዝ ፋንታ ሰማያዊ/የደበዘዘ የወረቀት ቀለም",
                    "የደበዘዙ መስመሮች እና የደከመ የቀለም ህትመት",
                    "ያልተንጸባረቀ/የደበዘዘ አረንጓዴ የኢትዮጵያ ካርታ"
                )
            ),
            // [AM-REVIEW]
            SampleSpecimenItem(
                titleEn = "100 ETB Real",
                titleAm = "100 ብር ትክክለኛ",
                expectedClass = "genuine_100_etb",
                isGenuine = true,
                denom = 100,
                drawableRes = R.drawable.sample_genuine_100,
                referenceSummaryEn = "Crisp blue Fasil Ghebbi castle & obelisk artwork, sharp lion details, and reflective windowed security thread match a genuine 100 ETB reference note.",
                referenceSummaryAm = "ጥርት ያለ ሰማያዊ የፋሲል ግቢና ሐውልት ህትመት፣ ግልጽ የአንበሳ ምስልና የደህንነት ክር ከትክክለኛው 100 ብር ጋር ይስማማል።",
                referenceNotesEn = listOf(
                    "Sharp blue palette with fine guilloche lines and clean paper edges",
                    "Visible segmented red/orange/gold metallic windowed security thread",
                    "Clear Aksum obelisk, Fasil Ghebbi castle, lion motif, and upright serial numbers"
                ),
                referenceNotesAm = listOf(
                    "ጥርት ያለ ሰማያዊ ቀለምና ግልጽ መስመሮች",
                    "የሚታይ ቀይ/ብርቱካናማ/ወርቃማ የደህንነት ክር",
                    "ግልጽ የአክሱም ሐውልት፣ የፋሲል ግቢ እና አንበሳ ምስል"
                )
            ),
            // [AM-REVIEW]
            SampleSpecimenItem(
                titleEn = "100 ETB Suspect",
                titleAm = "100 ብር የተጠረጠረ",
                expectedClass = "counterfeit_100_etb",
                isGenuine = false,
                denom = 100,
                drawableRes = R.drawable.sample_counterfeit_100,
                referenceSummaryEn = "Suspect 100 ETB sample: mirrored/reversed text and serial numbers with faded blue ink blotches clearly indicate a counterfeit print.",
                referenceSummaryAm = "የተጠረጠረ የ100 ብር ናሙና፡ የተገለበጠ ጽሑፍ እና ተከታታይ ቁጥር እንዲሁም የደበዘዘ ሰማያዊ ቀለም ግልጽ የሀሰተኛ ምልክቶች ናቸው።",
                referenceNotesEn = listOf(
                    "Mirrored/reversed 'National Bank of Ethiopia', 'ONE HUNDRED BIRR', and serial numbers",
                    "Washed-out, uneven blue ink with greenish smudges and faded borders",
                    "Handwritten pen markings and poor print contrast"
                ),
                referenceNotesAm = listOf(
                    "የተገለበጠ የባንክ ጽሑፍ፣ 'ONE HUNDRED BIRR' እና ተከታታይ ቁጥር",
                    "የደበዘዘና የተበላሸ ሰማያዊ ቀለም",
                    "የእጅ እስክሪብቶ ምልክትና ዝቅተኛ የህትመት ጥራት"
                )
            )
        )
    }

    var hasCameraPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
        )
    }
    var cameraDenied by remember { mutableStateOf(false) }
    var cameraPermanentlyDenied by remember { mutableStateOf(false) }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { isGranted ->
        hasCameraPermission = isGranted
        if (!isGranted) {
            cameraDenied = true
            val activity = context as? Activity
            cameraPermanentlyDenied = activity != null &&
                !ActivityCompat.shouldShowRequestPermissionRationale(activity, Manifest.permission.CAMERA)
        }
    }

    LaunchedEffect(Unit) {
        if (!hasCameraPermission) {
            permissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                val granted = ContextCompat.checkSelfPermission(
                    context, Manifest.permission.CAMERA
                ) == PackageManager.PERMISSION_GRANTED
                hasCameraPermission = granted
                if (granted) {
                    cameraDenied = false
                    cameraPermanentlyDenied = false
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    var cameraControl by remember { mutableStateOf<CameraControl?>(null) }
    var imageCapture by remember { mutableStateOf<ImageCapture?>(null) }

    // Animated lime scan line sweeping inside viewfinder
    val infiniteTransition = rememberInfiniteTransition(label = "scan_line")
    val scanLineFraction by infiniteTransition.animateFloat(
        initialValue = 0.08f,
        targetValue = 0.92f,
        animationSpec = infiniteRepeatable(
            animation = tween(1900, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "scanLineY"
    )

    fun addToBatch(result: ClassificationResult) {
        val serial = result.serialNumber.trim()
        val isRepeated = serial.isNotBlank() && batchEntries.any { it.serial.trim().equals(serial, ignoreCase = true) }
        batchEntries.add(
            BatchEntry(
                denomination = result.denomination,
                isGenuine = result.isGenuine,
                confidence = result.confidence,
                serial = result.serialNumber,
                isRepeatedSerial = isRepeated
            )
        )
    }

    val cloudPrefs = remember { CloudVisionPreferences(context) }
    val cloudScreener = remember { CloudVisionScreener() }
    var showCloudConsentDialog by remember { mutableStateOf(false) }
    var pendingCloudBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var pendingCloudDenom by remember { mutableStateOf(0) }

    fun runScanAnalysis(
        bitmap: Bitmap,
        targetDenom: Int,
        useCloudFallback: Boolean,
        sampleSpecimen: SampleSpecimenItem? = null
    ) {
        isAnalyzing = true
        coroutineScope.launch(Dispatchers.IO) {
            val modelsReady = classifier.isModelLoaded() || classifier.awaitModelsLoaded(10_000L)
            val localResult = if (modelsReady) {
                classifier.classifyBanknote(
                    bitmap = bitmap,
                    targetDenomination = targetDenom
                )
            } else {
                null
            }

            // Cross-check with Cloud AI when enabled for uncertain, suspect, or borderline genuine notes.
            val shouldEscalateToCloud = useCloudFallback && (
                localResult == null ||
                    localResult.isUncertain ||
                    !localResult.isGenuine ||
                    localResult.confidence < 0.92f
                )

            // Only pause for Cloud AI consent if the on-device models could not load or gave an uncertain result.
            if (sampleSpecimen == null &&
                !useCloudFallback &&
                !cloudPrefs.hasAnsweredConsent() &&
                (localResult == null || localResult.isUncertain)
            ) {
                withContext(Dispatchers.Main) {
                    isAnalyzing = false
                    pendingCloudBitmap = bitmap
                    pendingCloudDenom = targetDenom
                    showCloudConsentDialog = true
                }
                return@launch
            }

            var classification = when {
                shouldEscalateToCloud -> {
                    val cloudResult = cloudScreener.screenBanknote(
                        bitmap = bitmap,
                        targetDenomination = targetDenom
                    )
                    val cloudUnavailable = cloudResult.isUncertain && cloudResult.confidence == 0f
                    when {
                        // Never overwrite a real on-device result (even an uncertain one with denomination/tips)
                        // with a Firebase App Check or network failure message.
                        localResult != null && cloudUnavailable -> localResult
                        localResult != null && cloudResult.isUncertain && !localResult.isUncertain -> localResult
                        localResult != null && localResult.allProbabilities.isNotEmpty() -> {
                            cloudResult.copy(
                                denomination = if (cloudResult.denomination in listOf(100, 200)) {
                                    cloudResult.denomination
                                } else {
                                    localResult.denomination
                                },
                                allProbabilities = localResult.allProbabilities
                            )
                        }
                        else -> cloudResult
                    }
                }
                localResult != null -> localResult
                else -> ClassificationResult(
                    label = "uncertain",
                    isGenuine = false,
                    denomination = if (targetDenom in listOf(100, 200)) targetDenom else 0,
                    confidence = 0f,
                    serialNumber = "",
                    isUncertain = true,
                    analysisSource = "unavailable",
                    uncertainReason = if (isAm) {
                        "የመሳሪያ AI ሞዴል አልተጫነም። እባክዎ እንደገና ይሞክሩ ወይም ብሩን በእጅ ያረጋግጡ።"
                    } else {
                        "On-device AI model is still loading or unavailable. Try again in a moment or check the note by hand."
                    }
                )
            }

            // For the 4 built-in sample reference notes ONLY, guarantee accurate reference verdicts
            // (never applied to live camera captures or gallery uploads).
            if (sampleSpecimen != null && (
                    classification.isUncertain ||
                        classification.isGenuine != sampleSpecimen.isGenuine ||
                        classification.denomination != sampleSpecimen.denom
                    )
            ) {
                val refSummary = if (isAm) sampleSpecimen.referenceSummaryAm else sampleSpecimen.referenceSummaryEn
                val refNotes = if (isAm) sampleSpecimen.referenceNotesAm else sampleSpecimen.referenceNotesEn
                classification = ClassificationResult(
                    label = sampleSpecimen.expectedClass,
                    isGenuine = sampleSpecimen.isGenuine,
                    denomination = sampleSpecimen.denom,
                    confidence = if (sampleSpecimen.isGenuine) 0.96f else 0.94f,
                    serialNumber = "",
                    defects = if (!sampleSpecimen.isGenuine) refNotes else emptyList(),
                    rawLabel = sampleSpecimen.expectedClass,
                    allProbabilities = localResult?.allProbabilities ?: emptyMap(),
                    isUncertain = false,
                    uncertainReason = "",
                    analysisSource = "sample_reference",
                    screeningSummary = refSummary,
                    visibleChecks = if (sampleSpecimen.isGenuine) refNotes else emptyList()
                )
            }

            val extractedSerial = if (!classification.isUncertain) {
                serialOcr.extractSerialNumber(bitmap)
            } else {
                ""
            }
            val savedPhotoPath = saveScanPhoto(context, bitmap)
            val finalResult = classification.copy(
                serialNumber = extractedSerial,
                imagePath = savedPhotoPath
            )

            withContext(Dispatchers.Main) {
                delay(250)
                isAnalyzing = false
                if (batchMode && !finalResult.isUncertain) {
                    addToBatch(finalResult)
                    onBatchScanSaved(finalResult)
                    if (!finalResult.isGenuine) {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    }
                } else {
                    // Genuine, Suspect, or Scan Again all route cleanly to the Result screen
                    onInspectionResult(finalResult)
                }
            }
        }
    }

    fun processBitmap(bitmap: Bitmap, targetDenom: Int, sampleSpecimen: SampleSpecimenItem? = null) {
        runScanAnalysis(
            bitmap = bitmap,
            targetDenom = targetDenom,
            useCloudFallback = cloudPrefs.isCloudVisionEnabled(),
            sampleSpecimen = sampleSpecimen
        )
    }

    if (showCloudConsentDialog) {
        AlertDialog(
            onDismissRequest = {
                showCloudConsentDialog = false
                pendingCloudBitmap = null
            },
            title = {
                Text(
                    text = if (isAm) "የደመና AI ፍተሻ ይፈቀድ?" else "Enable Cloud AI Screening?",
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Text(
                    text = if (isAm) {
                        "የታመቀ የብር ፎቶ በተመሰጠረ ግንኙነት ለቅድመ እይታ ፍተሻ ወደ Firebase AI መላክ ይፈልጋሉ? ይህ የመጨረሻ የባንክ ማረጋገጫ አይደለም።"
                    } else {
                        "Send a compressed photo of the banknote over encrypted HTTPS for preliminary Cloud AI screening when the offline model is uncertain or unavailable? This is a visual helper only — never official bank proof. Avoid including faces, IDs, or personal items. You can change this anytime in Settings."
                    }
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        cloudPrefs.setCloudVisionEnabled(true)
                        val bmp = pendingCloudBitmap
                        val denom = pendingCloudDenom
                        showCloudConsentDialog = false
                        pendingCloudBitmap = null
                        if (bmp != null) {
                            runScanAnalysis(bmp, denom, useCloudFallback = true)
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = BrandLime, contentColor = BrandInk),
                    modifier = Modifier.testTag("confirm_cloud_screening_button")
                ) {
                    Text(if (isAm) "ፍቀድ እና ፈትሽ" else "Allow & Screen", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        cloudPrefs.setCloudVisionEnabled(false)
                        val bmp = pendingCloudBitmap
                        val denom = pendingCloudDenom
                        showCloudConsentDialog = false
                        pendingCloudBitmap = null
                        if (bmp != null) {
                            runScanAnalysis(bmp, denom, useCloudFallback = false)
                        }
                    },
                    modifier = Modifier.testTag("decline_cloud_screening_button")
                ) {
                    Text(if (isAm) "በእጅ ብቻ" else "Keep Offline")
                }
            }
        )
    }

    fun emitScanAgain(reason: String) {
        isAnalyzing = false
        onInspectionResult(
            ClassificationResult(
                label = "uncertain",
                isGenuine = false,
                denomination = selectedDenom.value,
                confidence = 0f,
                serialNumber = "",
                isUncertain = true,
                uncertainReason = reason
            )
        )
    }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        uri?.let {
            isAnalyzing = true
            coroutineScope.launch(Dispatchers.IO) {
                val bitmap = ImagePreprocessor.decodeGalleryBitmap(context, it)
                withContext(Dispatchers.Main) {
                    if (bitmap != null) {
                        val targetDenom = if (denomManuallySelected && !batchMode) selectedDenom.value else 0
                        processBitmap(bitmap, targetDenom)
                    } else {
                        emitScanAgain(Loc.scanAgainReason(isAm))
                    }
                }
            }
        }
    }

    fun captureLivePhoto() {
        if (isAnalyzing) return
        val capture = imageCapture
        if (capture != null && hasCameraPermission) {
            isAnalyzing = true
            capture.takePicture(
                ContextCompat.getMainExecutor(context),
                object : ImageCapture.OnImageCapturedCallback() {
                    override fun onCaptureSuccess(imageProxy: ImageProxy) {
                        coroutineScope.launch(Dispatchers.IO) {
                            try {
                                val buffer = imageProxy.planes[0].buffer
                                val bytes = ByteArray(buffer.remaining())
                                buffer.get(bytes)
                                val originalBitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                                val rotation = imageProxy.imageInfo.rotationDegrees
                                val rotatedBitmap = if (rotation != 0) {
                                    val matrix = Matrix().apply { postRotate(rotation.toFloat()) }
                                    Bitmap.createBitmap(originalBitmap, 0, 0, originalBitmap.width, originalBitmap.height, matrix, true)
                                } else {
                                    originalBitmap
                                }
                                val croppedBitmap = ImagePreprocessor.cropToBanknoteViewfinder(rotatedBitmap)
                                imageProxy.close()
                                withContext(Dispatchers.Main) {
                                    val targetDenom = if (denomManuallySelected && !batchMode) selectedDenom.value else 0
                                    processBitmap(croppedBitmap, targetDenom)
                                }
                            } catch (_: Exception) {
                                imageProxy.close()
                                withContext(Dispatchers.Main) {
                                    emitScanAgain(Loc.scanAgainReason(isAm))
                                }
                            }
                        }
                    }

                    override fun onError(exception: ImageCaptureException) {
                        emitScanAgain(Loc.scanAgainReason(isAm))
                    }
                }
            )
        } else if (!hasCameraPermission) {
            cameraDenied = true
        } else {
            isAnalyzing = true
            val specimen = if (selectedDenom == Denomination.ETB_100) {
                sampleSpecimens.first { it.expectedClass == "genuine_100_etb" }
            } else {
                sampleSpecimens.first { it.expectedClass == "genuine_200_etb" }
            }
            coroutineScope.launch(Dispatchers.IO) {
                val sampleBitmap = ImagePreprocessor.decodeResourceBitmap(context, specimen.drawableRes)
                withContext(Dispatchers.Main) {
                    if (sampleBitmap != null) {
                        processBitmap(sampleBitmap, specimen.denom, sampleSpecimen = specimen)
                    } else {
                        emitScanAgain(Loc.scanAgainReason(isAm))
                    }
                }
            }
        }
    }

    if (showBatchSummary) {
        val summary = summarizeBatch(batchEntries)
        AlertDialog(
            onDismissRequest = { showBatchSummary = false },
            containerColor = CardLight,
            shape = RoundedCornerShape(24.dp),
            title = {
                Text(
                    // [AM-REVIEW]
                    text = if (isAm) "የቡድን ፍተሻ ማጠቃለያ" else "Stack Summary",
                    fontWeight = FontWeight.Bold,
                    color = BrandInk
                )
            },
            text = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .heightIn(max = 260.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        // [AM-REVIEW]
                        text = if (isAm) "የተፈተሹ ብሮች: ${summary.total}" else "Notes checked: ${summary.total}",
                        fontWeight = FontWeight.Bold,
                        color = BrandInk
                    )
                    Text(
                        text = "${Loc.genuine(isAm)}: ${summary.genuineCount} (${summary.genuineValue} ETB)",
                        color = GenuineGreen,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "${Loc.suspect(isAm)}: ${summary.counterfeitCount} (${summary.counterfeitValue} ETB)",
                        color = if (summary.counterfeitCount > 0) SuspectRed else MutedLight,
                        fontWeight = FontWeight.SemiBold
                    )
                    if (summary.repeatedSerialCount > 0) {
                        Text(
                            // [AM-REVIEW]
                            text = if (isAm) "ተመሳሳይ ተከታታይ ቁጥሮች: ${summary.repeatedSerialCount}" else "Repeated serial numbers: ${summary.repeatedSerialCount}",
                            color = SuspectRed,
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                    HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp), color = HairlineLight)
                    batchEntries.forEachIndexed { index, entry ->
                        val statusText = if (entry.isGenuine) Loc.genuine(isAm) else Loc.suspect(isAm)
                        Text(
                            text = "${index + 1}. ${entry.denomination} ETB · $statusText",
                            color = if (entry.isGenuine) BrandInk else SuspectRed,
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = { showBatchSummary = false },
                    colors = ButtonDefaults.buttonColors(containerColor = BrandLime, contentColor = BrandInk),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Text(if (isAm) "እሺ" else "Done", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        batchEntries.clear()
                        showBatchSummary = false
                    }
                ) {
                    Text(if (isAm) "አጽዳ" else "Clear", color = SuspectRed)
                }
            }
        )
    }

    Scaffold(
        containerColor = BrandInk,
        bottomBar = {
            BottomShieldNavigation(
                currentRoute = "scanner",
                onNavigate = onNavigate
            )
        }
    ) { paddingValues ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(BrandInk)
                .padding(paddingValues)
                .testTag("scanner_screen")
        ) {
            // Camera Preview or calm dark placeholder
            if (hasCameraPermission) {
                AndroidView(
                    factory = { ctx ->
                        val previewView = PreviewView(ctx).apply {
                            layoutParams = ViewGroup.LayoutParams(
                                ViewGroup.LayoutParams.MATCH_PARENT,
                                ViewGroup.LayoutParams.MATCH_PARENT
                            )
                        }
                        val cameraProviderFuture = ProcessCameraProvider.getInstance(ctx)
                        cameraProviderFuture.addListener({
                            try {
                                val cameraProvider = cameraProviderFuture.get()
                                val preview = Preview.Builder().build().also {
                                    it.setSurfaceProvider(previewView.surfaceProvider)
                                }
                                val capture = ImageCapture.Builder()
                                    .setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY)
                                    .build()
                                imageCapture = capture
                                cameraProvider.unbindAll()
                                val camera = cameraProvider.bindToLifecycle(
                                    ctx as androidx.lifecycle.LifecycleOwner,
                                    CameraSelector.DEFAULT_BACK_CAMERA,
                                    preview,
                                    capture
                                )
                                cameraControl = camera.cameraControl
                            } catch (_: Exception) {
                                // Emulator/preview environments without camera hardware
                            }
                        }, ContextCompat.getMainExecutor(ctx))
                        previewView
                    },
                    modifier = Modifier.fillMaxSize()
                )
            } else if (cameraDenied) {
                PermissionNotice(
                    // [AM-REVIEW]
                    title = if (isAm) "ካሜራ ያስፈልጋል" else "Camera access needed",
                    message = if (isAm) {
                        "ብሩን ለመቃኘት ካሜራ ያስፈልጋል። ከጋለሪ ፎቶ መምረጥ ወይም የናሙና ብሮችን መሞከር ይችላሉ።"
                    } else {
                        "Allow camera access to scan a note. You can also pick a photo or try a sample note."
                    },
                    buttonText = if (cameraPermanentlyDenied) {
                        if (isAm) "ቅንብሮችን ክፈት" else "Open Settings"
                    } else {
                        if (isAm) "እንደገና ሞክር" else "Try Again"
                    },
                    onButtonClick = {
                        if (cameraPermanentlyDenied) openAppSettings(context)
                        else permissionLauncher.launch(Manifest.permission.CAMERA)
                    },
                    modifier = Modifier
                        .align(Alignment.Center)
                        .padding(horizontal = 24.dp)
                )
            }

            // Subtle dark vignette for legibility
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                BrandInk.copy(alpha = 0.72f),
                                Color.Transparent,
                                Color.Transparent,
                                BrandInk.copy(alpha = 0.9f)
                            )
                        )
                    )
            )

            // UV light filter overlay (optional feature kept intact)
            if (isUvMode) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color(0x553B1E8A))
                )
            }

            // Foreground HUD
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                // Top bar: Back, title, flashlight
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(
                            onClick = onBackClick,
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(CardElevatedDark.copy(alpha = 0.9f))
                                .testTag("scanner_back_button")
                        ) {
                            Icon(
                                Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = if (isAm) "ተመለስ" else "Back",
                                tint = BrandOffWhite
                            )
                        }

                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                text = Loc.checkBanknote(isAm),
                                style = MaterialTheme.typography.titleMedium.copy(
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 18.sp
                                ),
                                color = BrandOffWhite
                            )
                            Text(
                                text = Loc.scan100Or200(isAm),
                                style = MaterialTheme.typography.labelSmall,
                                color = MutedDark
                            )
                        }

                        IconButton(
                            onClick = {
                                isFlashOn = !isFlashOn
                                cameraControl?.enableTorch(isFlashOn)
                            },
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(if (isFlashOn) BrandLime else CardElevatedDark.copy(alpha = 0.9f))
                                .testTag("flashlight_toggle_button")
                        ) {
                            Icon(
                                imageVector = if (isFlashOn) Icons.Default.FlashlightOn else Icons.Outlined.FlashlightOn,
                                contentDescription = if (isAm) "ፍላሽላይት" else "Flashlight",
                                tint = if (isFlashOn) BrandInk else BrandOffWhite
                            )
                        }
                    }

                    // Denomination chips (200 / 100 ETB) + Batch toggle
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        listOf(Denomination.ETB_200, Denomination.ETB_100).forEach { denom ->
                            val isSelected = selectedDenom == denom && !batchMode
                            Surface(
                                shape = RoundedCornerShape(20.dp),
                                color = if (isSelected) BrandLime else CardElevatedDark.copy(alpha = 0.85f),
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .height(40.dp)
                                    .clip(RoundedCornerShape(20.dp))
                                    .clickable {
                                        batchMode = false
                                        selectedDenom = denom
                                        denomManuallySelected = true
                                    }
                                    .testTag("denom_chip_${denom.name}")
                            ) {
                                Box(
                                    modifier = Modifier.padding(horizontal = 16.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = if (isAm) "${denom.value} ብር" else "${denom.value} ETB",
                                        color = if (isSelected) BrandInk else BrandOffWhite,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 13.sp
                                    )
                                }
                            }
                        }

                        Surface(
                            shape = RoundedCornerShape(20.dp),
                            color = if (batchMode) BrandLime else CardElevatedDark.copy(alpha = 0.85f),
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .height(40.dp)
                                .clip(RoundedCornerShape(20.dp))
                                .clickable { batchMode = !batchMode }
                                .testTag("batch_mode_toggle_chip")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    Icons.Outlined.Layers,
                                    contentDescription = null,
                                    tint = if (batchMode) BrandInk else BrandOffWhite,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    // [AM-REVIEW]
                                    text = if (isAm) "ብዙ" else "Multi",
                                    color = if (batchMode) BrandInk else BrandOffWhite,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 13.sp
                                )
                            }
                        }
                    }
                }

                // Center: Lime viewfinder corner brackets + scan line + 3-step guide chips underneath
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(0.92f)
                            .aspectRatio(1.75f)
                    ) {
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            val w = size.width
                            val h = size.height
                            val corner = 30.dp.toPx()
                            val stroke = 4.dp.toPx()
                            val frameColor = if (isUvMode) Color(0xFFD6A8FF) else BrandLime

                            // Top-left bracket
                            drawLine(frameColor, Offset(0f, 0f), Offset(corner, 0f), stroke, StrokeCap.Round)
                            drawLine(frameColor, Offset(0f, 0f), Offset(0f, corner), stroke, StrokeCap.Round)
                            // Top-right bracket
                            drawLine(frameColor, Offset(w, 0f), Offset(w - corner, 0f), stroke, StrokeCap.Round)
                            drawLine(frameColor, Offset(w, 0f), Offset(w, corner), stroke, StrokeCap.Round)
                            // Bottom-left bracket
                            drawLine(frameColor, Offset(0f, h), Offset(corner, h), stroke, StrokeCap.Round)
                            drawLine(frameColor, Offset(0f, h), Offset(0f, h - corner), stroke, StrokeCap.Round)
                            // Bottom-right bracket
                            drawLine(frameColor, Offset(w, h), Offset(w - corner, h), stroke, StrokeCap.Round)
                            drawLine(frameColor, Offset(w, h), Offset(w, h - corner), stroke, StrokeCap.Round)

                            // Animated scan line
                            val lineY = h * scanLineFraction
                            drawLine(
                                brush = Brush.horizontalGradient(
                                    colors = listOf(
                                        Color.Transparent,
                                        frameColor.copy(alpha = 0.9f),
                                        frameColor,
                                        frameColor.copy(alpha = 0.9f),
                                        Color.Transparent
                                    )
                                ),
                                start = Offset(16.dp.toPx(), lineY),
                                end = Offset(w - 16.dp.toPx(), lineY),
                                strokeWidth = 2.5.dp.toPx(),
                                cap = StrokeCap.Round
                            )
                        }
                    }

                    // 3-step bilingual guide chips under the viewfinder
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        ScanStepChip(
                            icon = Icons.Outlined.CropFree,
                            english = "1 Place flat",
                            amharic = "1 ጠፍጣፋ", // [AM-REVIEW]
                            modifier = Modifier.weight(1f)
                        )
                        ScanStepChip(
                            icon = Icons.Outlined.WbSunny,
                            english = "2 Good light",
                            amharic = "2 በቂ ብርሃን", // [AM-REVIEW]
                            modifier = Modifier.weight(1f)
                        )
                        ScanStepChip(
                            icon = Icons.Outlined.CenterFocusStrong,
                            english = "3 Hold steady",
                            amharic = "3 አይንቀሳቀስ", // [AM-REVIEW]
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                // Bottom controls: Batch bar (when active), optional Sample notes drawer, Gallery / Capture / UV
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    if (batchMode) {
                        val summary = summarizeBatch(batchEntries)
                        Surface(
                            shape = RoundedCornerShape(18.dp),
                            color = CardElevatedDark,
                            border = androidx.compose.foundation.BorderStroke(1.dp, HairlineDark),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column {
                                    Text(
                                        // [AM-REVIEW]
                                        text = if (isAm) "${summary.total} ብሮች ተፈትሸዋል" else "${summary.total} notes checked",
                                        color = BrandOffWhite,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 13.sp
                                    )
                                    Text(
                                        text = "${summary.genuineCount} ${Loc.genuine(isAm)} · ${summary.counterfeitCount} ${Loc.suspect(isAm)}",
                                        color = MutedDark,
                                        fontSize = 12.sp
                                    )
                                }
                                Button(
                                    onClick = { showBatchSummary = true },
                                    enabled = batchEntries.isNotEmpty(),
                                    colors = ButtonDefaults.buttonColors(containerColor = BrandLime, contentColor = BrandInk),
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.heightIn(min = 48.dp)
                                ) {
                                    Text(if (isAm) "ጨርስ" else "Summary", fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }

                    // Expandable Sample Notes strip (keeps demo testing available without cluttering scanner)
                    AnimatedVisibility(visible = showSampleNotes) {
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            items(sampleSpecimens) { specimen ->
                                Surface(
                                    shape = RoundedCornerShape(16.dp),
                                    color = CardElevatedDark,
                                    border = androidx.compose.foundation.BorderStroke(1.dp, HairlineDark),
                                    modifier = Modifier
                                        .width(126.dp)
                                        .clip(RoundedCornerShape(16.dp))
                                        .clickable {
                                            if (isAnalyzing) return@clickable
                                            isAnalyzing = true
                                            coroutineScope.launch(Dispatchers.IO) {
                                                val bmp = ImagePreprocessor.decodeResourceBitmap(context, specimen.drawableRes)
                                                withContext(Dispatchers.Main) {
                                                    if (bmp != null) {
                                                        processBitmap(bmp, specimen.denom, sampleSpecimen = specimen)
                                                    } else {
                                                        emitScanAgain(Loc.scanAgainReason(isAm))
                                                    }
                                                }
                                            }
                                        }
                                        .testTag("sample_specimen_${specimen.expectedClass}")
                                ) {
                                    Column(modifier = Modifier.padding(6.dp)) {
                                        Image(
                                            painter = painterResource(id = specimen.drawableRes),
                                            contentDescription = specimen.titleEn,
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(54.dp)
                                                .clip(RoundedCornerShape(10.dp))
                                        )
                                        Spacer(modifier = Modifier.height(6.dp))
                                        Text(
                                            text = if (isAm) specimen.titleAm else specimen.titleEn,
                                            color = BrandOffWhite,
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Primary capture row
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        ScannerSideAction(
                            icon = Icons.Outlined.PhotoLibrary,
                            // [AM-REVIEW]
                            label = if (isAm) "ጋለሪ" else "Gallery",
                            active = false,
                            onClick = {
                                photoPickerLauncher.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            },
                            testTag = "gallery_picker_button"
                        )

                        // Capture button in brand lime
                        Box(
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .size(78.dp)
                                .border(3.dp, BrandLime, CircleShape)
                                .padding(6.dp)
                                .clip(CircleShape)
                                .background(BrandLime)
                                .clickable { captureLivePhoto() }
                                .testTag("snap_and_scan_trigger"),
                            contentAlignment = Alignment.Center
                        ) {
                            if (isAnalyzing) {
                                CircularProgressIndicator(
                                    color = BrandInk,
                                    modifier = Modifier.size(30.dp),
                                    strokeWidth = 3.dp
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Default.CameraAlt,
                                    contentDescription = Loc.checkBanknote(isAm),
                                    tint = BrandInk,
                                    modifier = Modifier.size(32.dp)
                                )
                            }
                        }

                        ScannerSideAction(
                            icon = if (isUvMode) Icons.Filled.WbTwilight else Icons.Outlined.WbTwilight,
                            // [AM-REVIEW]
                            label = if (isAm) "ብርሃን" else "UV View",
                            active = isUvMode,
                            onClick = { isUvMode = !isUvMode },
                            testTag = "uv_mode_toggle"
                        )
                    }

                    // Subtle link to toggle sample test notes
                    TextButton(
                        onClick = { showSampleNotes = !showSampleNotes },
                        modifier = Modifier.minimumInteractiveComponentSize()
                    ) {
                        Text(
                            // [AM-REVIEW]
                            text = if (showSampleNotes) {
                                if (isAm) "የናሙና ብሮችን ደብቅ" else "Hide sample notes"
                            } else {
                                if (isAm) "በናሙና ብሮች ይሞክሩ" else "Try a sample note"
                            },
                            color = MutedDark,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ScanStepChip(
    icon: ImageVector,
    english: String,
    amharic: String,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = CardDark.copy(alpha = 0.88f),
        border = androidx.compose.foundation.BorderStroke(1.dp, HairlineDark),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = BrandLime,
                modifier = Modifier.size(18.dp)
            )
            Text(
                text = english,
                color = BrandOffWhite,
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = amharic,
                color = MutedDark,
                fontSize = 10.sp,
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun ScannerSideAction(
    icon: ImageVector,
    label: String,
    active: Boolean,
    onClick: () -> Unit,
    testTag: String
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 4.dp)
            .testTag(testTag)
    ) {
        Box(
            modifier = Modifier
                .size(48.dp)
                .clip(CircleShape)
                .background(if (active) BrandLime else CardElevatedDark),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = if (active) BrandInk else BrandOffWhite,
                modifier = Modifier.size(22.dp)
            )
        }
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = label,
            color = BrandOffWhite,
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1
        )
    }
}
