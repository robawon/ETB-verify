package com.example.presentation.screens.payment

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Matrix
import android.net.Uri
import android.provider.Settings
import android.view.ViewGroup
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.OptIn
import androidx.camera.core.CameraControl
import androidx.camera.core.CameraSelector
import androidx.camera.core.ExperimentalGetImage
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.FlashOff
import androidx.compose.material.icons.outlined.FlashOn
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.PhotoCamera
import androidx.compose.material.icons.outlined.QrCodeScanner
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.domain.payment.createReceiptQrScanner
import com.google.mlkit.vision.common.InputImage
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

private const val MAX_CAPTURE_DIMENSION_PX = 2000
private val ScannerTeal = Color(0xFF2DD4BF)
private val ScannerInk = Color(0xFF061113)
private val ScannerPanel = Color(0xFF0D2024)

/**
 * Full-screen in-app CameraX scanner for Telebirr and CBE receipts.
 * Continuously detects QR codes on-device and offers a shutter button to capture a full receipt
 * into memory for OCR without saving or uploading the image.
 */
@Composable
fun ReceiptCameraScannerOverlay(
    isAm: Boolean,
    onClose: () -> Unit,
    onQrDetected: (List<String>, Bitmap?) -> Unit,
    onPhotoCaptured: (Bitmap) -> Unit,
    onPickScreenshotClick: () -> Unit
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val mainExecutor = remember(context) { ContextCompat.getMainExecutor(context) }

    var hasCameraPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED
        )
    }
    var cameraDenied by remember { mutableStateOf(false) }
    var permanentlyDenied by remember { mutableStateOf(false) }
    var cameraUnavailable by remember { mutableStateOf(false) }
    var isCapturing by remember { mutableStateOf(false) }
    var captureError by remember { mutableStateOf<String?>(null) }
    var hasFlash by remember { mutableStateOf(false) }
    var torchEnabled by remember { mutableStateOf(false) }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasCameraPermission = granted
        if (granted) {
            cameraDenied = false
            permanentlyDenied = false
        } else {
            cameraDenied = true
            val activity = context.findActivity()
            permanentlyDenied = activity != null &&
                !ActivityCompat.shouldShowRequestPermissionRationale(activity, Manifest.permission.CAMERA)
        }
    }

    LaunchedEffect(Unit) {
        if (!hasCameraPermission) {
            permissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    BackHandler(onBack = onClose)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(ScannerInk)
            .testTag("receipt_camera_overlay")
    ) {
        if (hasCameraPermission && !cameraUnavailable) {
            ReceiptLiveCameraContent(
                isAm = isAm,
                isCapturing = isCapturing,
                captureError = captureError,
                hasFlash = hasFlash,
                torchEnabled = torchEnabled,
                onFlashAvailabilityChanged = { hasFlash = it },
                onToggleTorch = { torchEnabled = !torchEnabled },
                onClose = onClose,
                onCameraUnavailable = { cameraUnavailable = true },
                onQrDetected = { values, frameBitmap ->
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    mainExecutor.execute { onQrDetected(values, frameBitmap) }
                },
                onCaptureStarted = {
                    isCapturing = true
                    captureError = null
                },
                onPhotoCaptured = { bitmap ->
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    mainExecutor.execute {
                        isCapturing = false
                        onPhotoCaptured(bitmap)
                    }
                },
                onCaptureFailed = {
                    mainExecutor.execute {
                        isCapturing = false
                        captureError = if (isAm) {
                            "ፎቶ ማንሳት አልተቻለም። እባክዎ እንደገና ይሞክሩ።"
                        } else {
                            "Could not capture photo. Please try again."
                        }
                    }
                },
                onPickScreenshotClick = onPickScreenshotClick
            )
        } else {
            CameraUnavailableFallback(
                isAm = isAm,
                cameraUnavailable = cameraUnavailable,
                cameraDenied = cameraDenied,
                permanentlyDenied = permanentlyDenied,
                onClose = onClose,
                onRetryOrSettings = {
                    if (permanentlyDenied) {
                        openReceiptAppSettings(context)
                    } else {
                        permissionLauncher.launch(Manifest.permission.CAMERA)
                    }
                },
                onPickScreenshotClick = onPickScreenshotClick
            )
        }
    }
}

/**
 * Binds CameraX Preview, live QR ImageAnalysis, and in-memory ImageCapture to the lifecycle.
 */
@Composable
private fun ReceiptLiveCameraContent(
    isAm: Boolean,
    isCapturing: Boolean,
    captureError: String?,
    hasFlash: Boolean,
    torchEnabled: Boolean,
    onFlashAvailabilityChanged: (Boolean) -> Unit,
    onToggleTorch: () -> Unit,
    onClose: () -> Unit,
    onCameraUnavailable: () -> Unit,
    onQrDetected: (List<String>, Bitmap?) -> Unit,
    onCaptureStarted: () -> Unit,
    onPhotoCaptured: (Bitmap) -> Unit,
    onCaptureFailed: () -> Unit,
    onPickScreenshotClick: () -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val analyzerExecutor = remember { Executors.newSingleThreadExecutor() }
    val qrScanner = remember { createReceiptQrScanner() }
    val qrHandled = remember { AtomicBoolean(false) }
    val isDisposed = remember { AtomicBoolean(false) }

    var cameraControl by remember { mutableStateOf<CameraControl?>(null) }
    var imageCapture by remember { mutableStateOf<ImageCapture?>(null) }
    var cameraProviderRef by remember { mutableStateOf<ProcessCameraProvider?>(null) }

    LaunchedEffect(torchEnabled, cameraControl) {
        try {
            cameraControl?.enableTorch(torchEnabled)
        } catch (_: Exception) {
            // Ignore devices that reject torch changes mid-bind.
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            isDisposed.set(true)
            try {
                cameraControl?.enableTorch(false)
            } catch (_: Exception) {
            }
            try {
                cameraProviderRef?.unbindAll()
            } catch (_: Exception) {
            }
            try {
                qrScanner.close()
            } catch (_: Exception) {
            }
            analyzerExecutor.shutdown()
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        AndroidView(
            factory = { ctx ->
                val previewView = PreviewView(ctx).apply {
                    scaleType = PreviewView.ScaleType.FILL_CENTER
                    layoutParams = ViewGroup.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT
                    )
                }
                val cameraProviderFuture = ProcessCameraProvider.getInstance(ctx)
                cameraProviderFuture.addListener({
                    try {
                        val cameraProvider = cameraProviderFuture.get()
                        cameraProviderRef = cameraProvider

                        val preview = Preview.Builder().build().also {
                            it.setSurfaceProvider(previewView.surfaceProvider)
                        }
                        val capture = ImageCapture.Builder()
                            .setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY)
                            .build()
                        val analysis = ImageAnalysis.Builder()
                            .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                            .build()

                        analysis.setAnalyzer(analyzerExecutor) { imageProxy ->
                            analyzeFrameForQr(
                                imageProxy = imageProxy,
                                qrScanner = qrScanner,
                                qrHandled = qrHandled,
                                isDisposed = isDisposed,
                                onQrFound = onQrDetected
                            )
                        }

                        imageCapture = capture
                        cameraProvider.unbindAll()
                        val camera = cameraProvider.bindToLifecycle(
                            lifecycleOwner,
                            CameraSelector.DEFAULT_BACK_CAMERA,
                            preview,
                            capture,
                            analysis
                        )
                        cameraControl = camera.cameraControl
                        onFlashAvailabilityChanged(camera.cameraInfo.hasFlashUnit())
                    } catch (_: Exception) {
                        onCameraUnavailable()
                    }
                }, ContextCompat.getMainExecutor(ctx))
                previewView
            },
            modifier = Modifier.fillMaxSize()
        )

        // Teal-tinted receipt viewfinder cutout with corner registration brackets and scan beam.
        ReceiptViewfinderMask(modifier = Modifier.fillMaxSize())

        // Foreground HUD chrome (top controls + guidance + bottom shutter dock).
        Column(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = CircleShape,
                    color = ScannerInk.copy(alpha = 0.65f),
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.18f)),
                    modifier = Modifier.size(48.dp)
                ) {
                    IconButton(
                        onClick = onClose,
                        modifier = Modifier.testTag("receipt_camera_close_button")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Close,
                            contentDescription = if (isAm) "ዝጋ" else "Close camera",
                            tint = Color.White
                        )
                    }
                }

                Spacer(modifier = Modifier.width(12.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (isAm) "ደረሰኝ ቃኝ" else "Scan receipt",
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontWeight = FontWeight.Bold,
                            fontSize = 18.sp
                        ),
                        color = Color.White
                    )
                    Text(
                        text = if (isAm) {
                            "QR ኮድ በራስ-ሰር ይነበባል"
                        } else {
                            "Auto-detects QR or capture photo"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White.copy(alpha = 0.78f)
                    )
                }

                if (hasFlash) {
                    Surface(
                        shape = CircleShape,
                        color = if (torchEnabled) ScannerTeal.copy(alpha = 0.25f) else ScannerInk.copy(alpha = 0.65f),
                        border = BorderStroke(
                            1.dp,
                            if (torchEnabled) ScannerTeal else Color.White.copy(alpha = 0.18f)
                        ),
                        modifier = Modifier.size(48.dp)
                    ) {
                        IconButton(
                            onClick = onToggleTorch,
                            modifier = Modifier.testTag("receipt_camera_torch_button")
                        ) {
                            Icon(
                                imageVector = if (torchEnabled) Icons.Outlined.FlashOn else Icons.Outlined.FlashOff,
                                contentDescription = if (isAm) "ፍላሽ" else "Toggle flashlight",
                                tint = if (torchEnabled) ScannerTeal else Color.White
                            )
                        }
                    }
                } else {
                    Spacer(modifier = Modifier.size(48.dp))
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = ScannerInk.copy(alpha = 0.72f),
                    border = BorderStroke(1.dp, ScannerTeal.copy(alpha = 0.45f))
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.QrCodeScanner,
                            contentDescription = null,
                            tint = ScannerTeal,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = if (isAm) {
                                "ወደ QR ኮድ ወይም ሙሉ ደረሰኝ ያነጣጥሩ"
                            } else {
                                "Point at QR code or full receipt"
                            },
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = Color.White
                        )
                    }
                }

                if (!captureError.isNullOrBlank()) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = Color(0xFF7F1D1D).copy(alpha = 0.9f)
                    ) {
                        Text(
                            text = captureError,
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.White,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                        )
                    }
                }
            }

            // Bottom shutter dock.
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(Color.Transparent, ScannerInk.copy(alpha = 0.92f))
                        )
                    )
                    .navigationBarsPadding()
                    .padding(horizontal = 24.dp, vertical = 20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 420.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // Quick switch to gallery screenshot picker.
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = ScannerPanel.copy(alpha = 0.9f),
                            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.22f)),
                            modifier = Modifier.size(52.dp)
                        ) {
                            IconButton(
                                onClick = onPickScreenshotClick,
                                enabled = !isCapturing,
                                modifier = Modifier.testTag("receipt_camera_gallery_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Image,
                                    contentDescription = if (isAm) "ስክሪንሾት ምረጥ" else "Choose screenshot",
                                    tint = Color.White
                                )
                            }
                        }
                        Text(
                            text = if (isAm) "ፎቶ" else "Gallery",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White.copy(alpha = 0.8f)
                        )
                    }

                    // Primary circular shutter button to capture receipt in memory.
                    Surface(
                        onClick = {
                            val capture = imageCapture ?: return@Surface
                            if (isCapturing) return@Surface
                            qrHandled.set(true)
                            onCaptureStarted()
                            capture.takePicture(
                                analyzerExecutor,
                                object : ImageCapture.OnImageCapturedCallback() {
                                    override fun onCaptureSuccess(image: ImageProxy) {
                                        try {
                                            val upright = imageProxyToUprightBitmap(
                                                imageProxy = image,
                                                maxDimensionPx = MAX_CAPTURE_DIMENSION_PX
                                            )
                                            onPhotoCaptured(upright)
                                        } catch (_: Exception) {
                                            qrHandled.set(false)
                                            onCaptureFailed()
                                        } finally {
                                            image.close()
                                        }
                                    }

                                    override fun onError(exception: ImageCaptureException) {
                                        qrHandled.set(false)
                                        onCaptureFailed()
                                    }
                                }
                            )
                        },
                        enabled = !isCapturing,
                        shape = CircleShape,
                        color = Color.Transparent,
                        border = BorderStroke(4.dp, ScannerTeal),
                        modifier = Modifier
                            .size(76.dp)
                            .testTag("receipt_camera_capture_button")
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(7.dp)
                                .clip(CircleShape)
                                .background(if (isCapturing) ScannerTeal.copy(alpha = 0.45f) else Color.White),
                            contentAlignment = Alignment.Center
                        ) {
                            if (isCapturing) {
                                CircularProgressIndicator(
                                    color = ScannerInk,
                                    strokeWidth = 2.5.dp,
                                    modifier = Modifier.size(26.dp)
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Outlined.PhotoCamera,
                                    contentDescription = if (isAm) "ፎቶ አንሳ" else "Capture receipt",
                                    tint = ScannerInk,
                                    modifier = Modifier.size(28.dp)
                                )
                            }
                        }
                    }

                    // Spacer mirroring gallery button to keep shutter perfectly centered.
                    Spacer(modifier = Modifier.width(52.dp))
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Lock,
                        contentDescription = null,
                        tint = ScannerTeal,
                        modifier = Modifier.size(13.dp)
                    )
                    Text(
                        text = if (isAm) {
                            "በስልክዎ ላይ ብቻ ይነበባል • ምስሉ አይቀመጥም"
                        } else {
                            "Processed on device • Image is never saved"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White.copy(alpha = 0.72f)
                    )
                }
            }
        }
    }
}

/**
 * Draws the darkened cutout mask with rounded teal registration brackets and a sweeping scan line.
 */
@Composable
private fun ReceiptViewfinderMask(modifier: Modifier = Modifier) {
    val transition = rememberInfiniteTransition(label = "receipt_scan_beam")
    val beamProgress by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2200, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "beam_y"
    )

    Canvas(
        modifier = modifier.graphicsLayer {
            compositingStrategy = CompositingStrategy.Offscreen
        }
    ) {
        val frameWidth = minOf(size.width * 0.80f, 340.dp.toPx())
        val frameHeight = minOf(size.height * 0.44f, 400.dp.toPx())
        val left = (size.width - frameWidth) / 2f
        val top = (size.height - frameHeight) / 2f - 18.dp.toPx()
        val corner = 24.dp.toPx()

        drawRect(color = ScannerInk.copy(alpha = 0.62f))
        drawRoundRect(
            color = Color.Transparent,
            topLeft = Offset(left, top),
            size = Size(frameWidth, frameHeight),
            cornerRadius = CornerRadius(corner),
            blendMode = BlendMode.Clear
        )

        // Subtle sweeping laser beam inside the viewfinder frame.
        val beamY = top + 20.dp.toPx() + (frameHeight - 40.dp.toPx()) * beamProgress
        drawLine(
            brush = Brush.horizontalGradient(
                colors = listOf(Color.Transparent, ScannerTeal.copy(alpha = 0.85f), Color.Transparent),
                startX = left + 16.dp.toPx(),
                endX = left + frameWidth - 16.dp.toPx()
            ),
            start = Offset(left + 16.dp.toPx(), beamY),
            end = Offset(left + frameWidth - 16.dp.toPx(), beamY),
            strokeWidth = 2.5.dp.toPx(),
            cap = StrokeCap.Round
        )

        // Corner registration brackets.
        val arm = 30.dp.toPx()
        val stroke = 4.dp.toPx()
        drawLine(ScannerTeal, Offset(left, top + arm), Offset(left, top), stroke, StrokeCap.Round)
        drawLine(ScannerTeal, Offset(left, top), Offset(left + arm, top), stroke, StrokeCap.Round)
        drawLine(ScannerTeal, Offset(left + frameWidth - arm, top), Offset(left + frameWidth, top), stroke, StrokeCap.Round)
        drawLine(ScannerTeal, Offset(left + frameWidth, top), Offset(left + frameWidth, top + arm), stroke, StrokeCap.Round)
        drawLine(ScannerTeal, Offset(left, top + frameHeight - arm), Offset(left, top + frameHeight), stroke, StrokeCap.Round)
        drawLine(ScannerTeal, Offset(left, top + frameHeight), Offset(left + arm, top + frameHeight), stroke, StrokeCap.Round)
        drawLine(ScannerTeal, Offset(left + frameWidth - arm, top + frameHeight), Offset(left + frameWidth, top + frameHeight), stroke, StrokeCap.Round)
        drawLine(ScannerTeal, Offset(left + frameWidth, top + frameHeight), Offset(left + frameWidth, top + frameHeight - arm), stroke, StrokeCap.Round)
    }
}

/**
 * Shown when camera permission is denied or the device/emulator has no available camera.
 */
@Composable
private fun CameraUnavailableFallback(
    isAm: Boolean,
    cameraUnavailable: Boolean,
    cameraDenied: Boolean,
    permanentlyDenied: Boolean,
    onClose: () -> Unit,
    onRetryOrSettings: () -> Unit,
    onPickScreenshotClick: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.Start
        ) {
            Surface(
                shape = CircleShape,
                color = ScannerPanel,
                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.16f)),
                modifier = Modifier.size(48.dp)
            ) {
                IconButton(
                    onClick = onClose,
                    modifier = Modifier.testTag("receipt_camera_fallback_close")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Close,
                        contentDescription = if (isAm) "ዝጋ" else "Close camera",
                        tint = Color.White
                    )
                }
            }
        }

        Column(
            modifier = Modifier.widthIn(max = 380.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(72.dp)
                    .clip(CircleShape)
                    .background(ScannerTeal.copy(alpha = 0.14f))
                    .border(1.dp, ScannerTeal.copy(alpha = 0.35f), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Outlined.PhotoCamera,
                    contentDescription = null,
                    tint = ScannerTeal,
                    modifier = Modifier.size(34.dp)
                )
            }

            Text(
                text = when {
                    cameraUnavailable -> if (isAm) "ካሜራ አልተገኘም" else "Camera unavailable"
                    cameraDenied -> if (isAm) "የካሜራ ፈቃድ ያስፈልጋል" else "Camera permission needed"
                    else -> if (isAm) "ካሜራን በመክፈት ላይ…" else "Waiting for camera access…"
                },
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                color = Color.White,
                textAlign = TextAlign.Center
            )

            Text(
                text = when {
                    cameraUnavailable -> if (isAm) {
                        "በዚህ መሣሪያ ላይ ካሜራ መክፈት አልተቻለም። በምትኩ የደረሰኝ ስክሪንሾት መምረጥ ይችላሉ።"
                    } else {
                        "Could not open the camera on this device. You can pick a receipt screenshot instead."
                    }
                    else -> if (isAm) {
                        "QR ኮድ ወይም የደረሰኝ ፎቶ ለመቃኘት የካሜራ ፈቃድ ይስጡ። ምስሉ በስልክዎ ላይ ብቻ ይነበባል።"
                    } else {
                        "Allow camera access to scan a receipt QR code or photo. Images are read only on your phone."
                    }
                },
                style = MaterialTheme.typography.bodyMedium,
                color = Color.White.copy(alpha = 0.78f),
                textAlign = TextAlign.Center
            )

            Spacer(modifier = Modifier.height(6.dp))

            if (!cameraUnavailable) {
                Button(
                    onClick = onRetryOrSettings,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = ScannerTeal,
                        contentColor = ScannerInk
                    ),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .testTag("receipt_camera_permission_button")
                ) {
                    Text(
                        text = if (permanentlyDenied) {
                            if (isAm) "ቅንብሮችን ክፈት" else "Open Settings"
                        } else {
                            if (isAm) "ካሜራ ፍቀድ" else "Allow camera"
                        },
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            OutlinedButton(
                onClick = onPickScreenshotClick,
                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.25f)),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("receipt_camera_fallback_gallery_button")
            ) {
                Icon(
                    imageVector = Icons.Outlined.Image,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = if (isAm) "ስክሪንሾት ምረጥ" else "Choose screenshot",
                    fontWeight = FontWeight.SemiBold
                )
            }
        }

        Spacer(modifier = Modifier.height(16.dp))
    }
}

/**
 * Inspects one CameraX frame for QR codes only and notifies once when a non-empty QR value is found.
 */
@OptIn(ExperimentalGetImage::class)
private fun analyzeFrameForQr(
    imageProxy: ImageProxy,
    qrScanner: com.google.mlkit.vision.barcode.BarcodeScanner,
    qrHandled: AtomicBoolean,
    isDisposed: AtomicBoolean,
    onQrFound: (List<String>, Bitmap?) -> Unit
) {
    if (isDisposed.get() || qrHandled.get()) {
        imageProxy.close()
        return
    }
    val mediaImage = imageProxy.image
    if (mediaImage == null) {
        imageProxy.close()
        return
    }
    try {
        val inputImage = InputImage.fromMediaImage(mediaImage, imageProxy.imageInfo.rotationDegrees)
        qrScanner.process(inputImage)
            .addOnSuccessListener { barcodes ->
                if (isDisposed.get()) return@addOnSuccessListener
                val values = barcodes.mapNotNull { it.rawValue?.trim() }.filter { it.isNotEmpty() }
                if (values.isNotEmpty() && qrHandled.compareAndSet(false, true)) {
                    val frameBitmap = runCatching {
                        imageProxyToUprightBitmap(imageProxy, maxDimensionPx = 1600)
                    }.getOrNull()
                    onQrFound(values, frameBitmap)
                }
            }
            .addOnCompleteListener {
                imageProxy.close()
            }
    } catch (_: Exception) {
        imageProxy.close()
    }
}

/**
 * Converts a captured CameraX ImageProxy into an upright in-memory Bitmap capped at maxDimensionPx.
 */
private fun imageProxyToUprightBitmap(imageProxy: ImageProxy, maxDimensionPx: Int): Bitmap {
    val raw = imageProxy.toBitmap()
    val rotation = imageProxy.imageInfo.rotationDegrees.toFloat()
    val longest = maxOf(raw.width, raw.height)
    val scale = if (longest > maxDimensionPx) maxDimensionPx.toFloat() / longest else 1f
    if (rotation == 0f && scale == 1f) return raw

    val matrix = Matrix().apply {
        if (scale != 1f) postScale(scale, scale)
        if (rotation != 0f) postRotate(rotation)
    }
    val transformed = Bitmap.createBitmap(raw, 0, 0, raw.width, raw.height, matrix, true)
    if (transformed !== raw) {
        raw.recycle()
    }
    return transformed
}

/**
 * Unwraps the current Context to locate the host Activity for permission rationale checks.
 */
private fun Context.findActivity(): Activity? {
    var current: Context? = this
    while (current is ContextWrapper) {
        if (current is Activity) return current
        current = current.baseContext
    }
    return null
}

/**
 * Opens Android app settings so the user can re-enable the camera permission if permanently denied.
 */
private fun openReceiptAppSettings(context: Context) {
    val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
        data = Uri.fromParts("package", context.packageName, null)
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    context.startActivity(intent)
}
