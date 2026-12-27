package com.gooner.alarm.qr

import android.Manifest
import android.app.Activity
import android.app.KeyguardManager
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.util.Log
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraControl
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.FlashOff
import androidx.compose.material.icons.rounded.FlashOn
import androidx.compose.material.icons.rounded.PhotoLibrary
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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.core.content.getSystemService
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.gooner.alarm.data.QrMode
import com.gooner.alarm.ring.RingController
import com.gooner.alarm.ui.theme.ThemeStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.concurrent.Executors

private sealed interface ScanFeedback {
    data object Accepted : ScanFeedback
    data class Rejected(val message: String) : ScanFeedback
}

@Composable
fun QrScannerScreen(
    onAccepted: (String) -> Unit,
    onClose: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val active by RingController.active.collectAsStateWithLifecycle()
    val currentOnAccepted by rememberUpdatedState(onAccepted)
    val currentOnClose by rememberUpdatedState(onClose)

    // If the ringing alarm ends elsewhere (snooze from the notification, for example),
    // close the scanner instead of leaving it open around a finished alarm.
    var hadActive by remember { mutableStateOf(false) }
    LaunchedEffect(active) {
        if (active != null) {
            hadActive = true
        } else if (hadActive) {
            currentOnClose()
        }
    }

    var cameraGranted by remember { mutableStateOf(hasCameraPermission(context)) }
    var permissionAnswered by remember { mutableStateOf(cameraGranted) }
    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        cameraGranted = granted
        permissionAnswered = true
    }
    LaunchedEffect(Unit) {
        if (!cameraGranted) permissionLauncher.launch(Manifest.permission.CAMERA)
    }

    var cameraUnavailable by remember { mutableStateOf(false) }
    var torchAvailable by remember { mutableStateOf(false) }
    var torchOn by remember { mutableStateOf(false) }
    var feedback by remember { mutableStateOf<ScanFeedback?>(null) }
    var feedbackJob by remember { mutableStateOf<Job?>(null) }
    var scanningEnabled by remember { mutableStateOf(true) }
    var acceptedSent by remember { mutableStateOf(false) }
    var picking by remember { mutableStateOf(false) }

    fun reject(message: String) {
        if (acceptedSent) return
        feedbackJob?.cancel()
        feedback = ScanFeedback.Rejected(message)
        scanningEnabled = false
        feedbackJob = scope.launch {
            delay(2_200L)
            if (feedback is ScanFeedback.Rejected) feedback = null
            scanningEnabled = true
        }
    }

    fun handlePayload(payload: String) {
        if (acceptedSent || !scanningEnabled) return
        val ring = RingController.active.value ?: return
        val accepted = when (ring.qrMode) {
            QrMode.OFF -> true
            QrMode.ANY -> QrDismiss.accepts(QrMode.ANY, ring.qrToken, payload)
            QrMode.GENERATED -> QrDismiss.accepts(QrMode.GENERATED, ring.qrToken, payload)
        }
        if (accepted) {
            acceptedSent = true
            scanningEnabled = false
            feedbackJob?.cancel()
            feedback = ScanFeedback.Accepted
            currentOnAccepted(payload)
        } else {
            reject(
                if (ring.qrMode == QrMode.GENERATED) {
                    "Not this alarm's code. The alarm is still ringing."
                } else {
                    "That code wasn't accepted. The alarm is still ringing."
                }
            )
        }
    }

    val imagePicker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null && !picking) {
            picking = true
            feedbackJob?.cancel()
            feedback = null
            scanningEnabled = false
            scope.launch {
                val payload = withContext(Dispatchers.IO) {
                    decodeBitmapFromUri(context, uri)?.let { QrDecoder.decodeBitmap(it) }
                }
                picking = false
                if (payload == null) {
                    scanningEnabled = true
                    reject("No QR code found in that image.")
                } else {
                    scanningEnabled = true
                    handlePayload(payload)
                }
            }
        }
    }

    // The system photo picker cannot draw over the lock screen, unlike the scanner itself.
    // Ask to dismiss keyguard first and open the picker once that has finished.
    fun openImagePicker() {
        val request = PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
        val keyguard = context.getSystemService<KeyguardManager>()
        val activity = context.findActivity()
        if (keyguard?.isKeyguardLocked == true && activity != null) {
            keyguard.requestDismissKeyguard(activity, object : KeyguardManager.KeyguardDismissCallback() {
                override fun onDismissSucceeded() {
                    imagePicker.launch(request)
                }
            })
        } else {
            imagePicker.launch(request)
        }
    }

    val submission = active
    val hint = when (submission?.qrMode) {
        QrMode.GENERATED -> "Only this alarm's own QR code will stop the ring"
        QrMode.ANY -> "Any standard QR code will stop the ring"
        else -> "Point the camera at a QR code"
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(ThemeStore.palette.value.ringGradient.first())
    ) {
        val cameraActive = cameraGranted && !cameraUnavailable
        if (cameraActive) {
            CameraQrPreview(
                scanningEnabled = scanningEnabled && !picking,
                torchOn = torchOn,
                onQrDetected = { payload -> handlePayload(payload) },
                onCameraUnavailable = { cameraUnavailable = true },
                onTorchAvailable = { torchAvailable = it },
                modifier = Modifier.fillMaxSize()
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            0f to Color.Black.copy(alpha = 0.72f),
                            0.26f to Color.Transparent,
                            0.62f to Color.Transparent,
                            1f to Color.Black.copy(alpha = 0.90f)
                        )
                    )
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(top = 52.dp, bottom = 178.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    ViewfinderFrame(modifier = Modifier.size(250.dp))
                    Spacer(Modifier.height(16.dp))
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = Color.Black.copy(alpha = 0.55f)
                    ) {
                        Text(
                            text = hint,
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.White.copy(alpha = 0.92f),
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                        )
                    }
                }
            }
        } else {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(colors = ThemeStore.palette.value.ringGradient)
                    )
            )
        }

        // ---- Top bar ----
        Row(
            modifier = Modifier
                .align(Alignment.TopStart)
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = onClose,
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.12f))
            ) {
                Icon(Icons.Rounded.Close, contentDescription = "Close scanner", tint = Color.White)
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Scan QR to dismiss",
                    style = MaterialTheme.typography.titleLarge,
                    color = Color.White,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1
                )
                Text(
                    text = submission?.label?.takeIf { it.isNotBlank() } ?: "Alarm is still ringing",
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.White.copy(alpha = 0.70f),
                    maxLines = 1
                )
            }
            if (cameraActive && torchAvailable) {
                IconButton(
                    onClick = { torchOn = !torchOn },
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.12f))
                ) {
                    Icon(
                        imageVector = if (torchOn) Icons.Rounded.FlashOn else Icons.Rounded.FlashOff,
                        contentDescription = if (torchOn) "Turn flashlight off" else "Turn flashlight on",
                        tint = if (torchOn) ThemeStore.palette.value.accent else Color.White
                    )
                }
            }
        }

        // ---- Bottom controls ----
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            AnimatedVisibility(
                visible = feedback != null,
                enter = fadeIn(),
                exit = fadeOut()
            ) {
                FeedbackBanner(feedback)
            }
            if (feedback != null) {
                Spacer(Modifier.height(12.dp))
            }

            if (cameraActive) {
                OutlinedButton(
                    onClick = { openImagePicker() },
                    enabled = !picking,
                    shape = RoundedCornerShape(50),
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.36f)),
                    colors = ButtonDefaults.outlinedButtonColors(
                        containerColor = Color.Black.copy(alpha = 0.36f),
                        contentColor = Color.White
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                ) {
                    if (picking) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                            color = Color.White
                        )
                    } else {
                        Icon(
                            Icons.Rounded.PhotoLibrary,
                            contentDescription = null,
                            modifier = Modifier.size(19.dp)
                        )
                    }
                    Spacer(Modifier.width(9.dp))
                    Text(
                        text = if (picking) "Reading image…" else "Use an image instead",
                        fontWeight = FontWeight.Medium
                    )
                }
            } else {
                CameraUnavailablePanel(
                    permissionAnswered = permissionAnswered,
                    cameraGranted = cameraGranted,
                    picking = picking,
                    onAllowCamera = {
                        if (!permissionAnswered) {
                            permissionLauncher.launch(Manifest.permission.CAMERA)
                        } else {
                            cameraUnavailable = false
                            cameraGranted = hasCameraPermission(context)
                            if (!cameraGranted) {
                                permissionLauncher.launch(Manifest.permission.CAMERA)
                            }
                        }
                    },
                    onPickImage = { openImagePicker() }
                )
            }
        }
    }
}

@Composable
private fun CameraUnavailablePanel(
    permissionAnswered: Boolean,
    cameraGranted: Boolean,
    picking: Boolean,
    onAllowCamera: () -> Unit,
    onPickImage: () -> Unit
) {
    if (!permissionAnswered) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = Color.White.copy(alpha = 0.08f),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier.padding(20.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                CircularProgressIndicator(
                    modifier = Modifier.size(22.dp),
                    strokeWidth = 2.dp,
                    color = ThemeStore.palette.value.accent
                )
                Spacer(Modifier.width(14.dp))
                Text(
                    text = "Waiting for camera permission…",
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color.White.copy(alpha = 0.88f)
                )
            }
        }
        return
    }

    Surface(
        shape = RoundedCornerShape(28.dp),
        color = Color.White.copy(alpha = 0.08f),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            horizontalAlignment = Alignment.Start
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(42.dp)
                        .clip(CircleShape)
                        .background(ThemeStore.palette.value.accent.copy(alpha = 0.18f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        Icons.Rounded.CameraAlt,
                        contentDescription = null,
                        tint = ThemeStore.palette.value.accent,
                        modifier = Modifier.size(22.dp)
                    )
                }
                Spacer(Modifier.width(12.dp))
                Text(
                    text = if (cameraGranted) "Camera couldn't start" else "Camera access is off",
                    style = MaterialTheme.typography.titleMedium,
                    color = Color.White,
                    fontWeight = FontWeight.SemiBold
                )
            }
            Spacer(Modifier.height(10.dp))
            Text(
                text = "You can allow the camera or choose a photo of a QR code instead. The alarm keeps ringing either way.",
                style = MaterialTheme.typography.bodySmall,
                color = Color.White.copy(alpha = 0.72f)
            )
            Spacer(Modifier.height(16.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Button(
                    onClick = onPickImage,
                    enabled = !picking,
                    shape = RoundedCornerShape(50),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color.White,
                        contentColor = Color(0xFF1B1410)
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                ) {
                    if (picking) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                            color = Color(0xFF1B1410)
                        )
                    } else {
                        Icon(
                            Icons.Rounded.PhotoLibrary,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Spacer(Modifier.width(7.dp))
                    Text(
                        text = if (picking) "Reading…" else "Choose image",
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1
                    )
                }
                OutlinedButton(
                    onClick = onAllowCamera,
                    shape = RoundedCornerShape(50),
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.40f)),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                ) {
                    Text(
                        text = if (cameraGranted) "Try again" else "Allow camera",
                        fontWeight = FontWeight.Medium,
                        maxLines = 1
                    )
                }
            }
        }
    }
}

@Composable
private fun FeedbackBanner(feedback: ScanFeedback?) {
    val accepted = feedback is ScanFeedback.Accepted
    val message = when (feedback) {
        is ScanFeedback.Accepted -> "Code accepted — dismissing the alarm…"
        is ScanFeedback.Rejected -> feedback.message
        null -> ""
    }
    Surface(
        shape = RoundedCornerShape(22.dp),
        color = if (accepted) Color(0xFF1E5A3A) else Color(0xFF5B211C),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 13.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = if (accepted) Icons.Rounded.CheckCircle else Icons.Rounded.ErrorOutline,
                contentDescription = null,
                tint = if (accepted) Color(0xFF9BE7BC) else Color(0xFFFFA596),
                modifier = Modifier.size(22.dp)
            )
            Spacer(Modifier.width(10.dp))
            Text(
                text = message,
                style = MaterialTheme.typography.bodyMedium,
                color = Color.White,
                fontWeight = FontWeight.Medium
            )
        }
    }
}

@Composable
private fun ViewfinderFrame(modifier: Modifier = Modifier) {
    val transition = rememberInfiniteTransition(label = "scan_line")
    val line by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2100, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "scan_line_progress"
    )
    Canvas(modifier = modifier) {
        val stroke = 4.dp.toPx()
        val corner = 36.dp.toPx()
        val w = size.width
        val h = size.height

        fun bracket(x: Float, y: Float, dx: Float, dy: Float) {
            drawLine(
                color = Color.White,
                start = Offset(x, y),
                end = Offset(x + dx * corner, y),
                strokeWidth = stroke,
                cap = StrokeCap.Round
            )
            drawLine(
                color = Color.White,
                start = Offset(x, y),
                end = Offset(x, y + dy * corner),
                strokeWidth = stroke,
                cap = StrokeCap.Round
            )
        }

        bracket(0f, 0f, 1f, 1f)
        bracket(w, 0f, -1f, 1f)
        bracket(0f, h, 1f, -1f)
        bracket(w, h, -1f, -1f)

        val inset = 16.dp.toPx()
        val y = inset + (h - inset * 2f) * line
        drawLine(
            brush = Brush.horizontalGradient(
                colors = listOf(Color.Transparent, ThemeStore.palette.value.accent, Color.Transparent),
                startX = inset,
                endX = w - inset
            ),
            start = Offset(inset, y),
            end = Offset(w - inset, y),
            strokeWidth = 2.5.dp.toPx(),
            cap = StrokeCap.Round
        )
    }
}

@Composable
private fun CameraQrPreview(
    scanningEnabled: Boolean,
    torchOn: Boolean,
    onQrDetected: (String) -> Unit,
    onCameraUnavailable: () -> Unit,
    onTorchAvailable: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val previewView = remember {
        PreviewView(context).apply {
            scaleType = PreviewView.ScaleType.FILL_CENTER
            implementationMode = PreviewView.ImplementationMode.COMPATIBLE
        }
    }

    val scanningState = rememberUpdatedState(scanningEnabled)
    val detectedCallback = rememberUpdatedState(onQrDetected)
    val unavailableCallback = rememberUpdatedState(onCameraUnavailable)
    val torchCallback = rememberUpdatedState(onTorchAvailable)
    var cameraControl by remember { mutableStateOf<CameraControl?>(null) }

    DisposableEffect(lifecycleOwner) {
        val mainExecutor = ContextCompat.getMainExecutor(context)
        val analysisExecutor = Executors.newSingleThreadExecutor()
        val providerFuture = ProcessCameraProvider.getInstance(context)
        var boundProvider: ProcessCameraProvider? = null
        var settled = false
        var disposed = false
        val mainHandler = Handler(Looper.getMainLooper())
        // On devices where CameraX cannot finish initialisation (for example an emulator
        // image that advertises a front camera it does not actually expose), the provider
        // future may never complete. Fall back to the image picker after a short wait.
        val startupTimeout = Runnable {
            if (!settled && !disposed) {
                settled = true
                Log.w(TAG, "Camera startup timed out, offering image fallback")
                unavailableCallback.value()
            }
        }
        mainHandler.postDelayed(startupTimeout, CAMERA_STARTUP_TIMEOUT_MS)

        providerFuture.addListener({
            if (disposed || settled) return@addListener
            try {
                val provider = providerFuture.get()
                boundProvider = provider

                val preview = Preview.Builder().build().apply {
                    setSurfaceProvider(previewView.surfaceProvider)
                }
                val analysis = ImageAnalysis.Builder()
                    .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                    .setOutputImageFormat(ImageAnalysis.OUTPUT_IMAGE_FORMAT_YUV_420_888)
                    .build()
                analysis.setAnalyzer(analysisExecutor) { image ->
                    try {
                        if (scanningState.value) {
                            val text = QrDecoder.decode(image)
                            if (text != null) {
                                mainExecutor.execute { detectedCallback.value(text) }
                            }
                        }
                    } finally {
                        image.close()
                    }
                }

                provider.unbindAll()
                val camera = provider.bindToLifecycle(
                    lifecycleOwner,
                    CameraSelector.DEFAULT_BACK_CAMERA,
                    preview,
                    analysis
                )
                settled = true
                mainHandler.removeCallbacks(startupTimeout)
                cameraControl = camera.cameraControl
                torchCallback.value(camera.cameraInfo.hasFlashUnit())
            } catch (e: Exception) {
                Log.w(TAG, "Camera unavailable, offering image fallback", e)
                if (!settled) {
                    settled = true
                    mainHandler.removeCallbacks(startupTimeout)
                    unavailableCallback.value()
                }
            }
        }, mainExecutor)

        onDispose {
            disposed = true
            mainHandler.removeCallbacks(startupTimeout)
            runCatching { boundProvider?.unbindAll() }
            cameraControl = null
            analysisExecutor.shutdown()
        }
    }

    LaunchedEffect(torchOn, cameraControl) {
        runCatching { cameraControl?.enableTorch(torchOn) }
    }

    AndroidView(
        factory = { previewView },
        modifier = modifier
    )
}

private fun hasCameraPermission(context: Context): Boolean =
    ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

private fun decodeBitmapFromUri(context: Context, uri: Uri): Bitmap? = runCatching {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
        ImageDecoder.decodeBitmap(ImageDecoder.createSource(context.contentResolver, uri)) { decoder, info, _ ->
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            val longest = maxOf(info.size.width, info.size.height)
            if (longest > 1600) {
                decoder.setTargetSampleSize((longest + 1599) / 1600)
            }
        }
    } else {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        var sample = 1
        while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= 1600) sample *= 2
        val options = BitmapFactory.Options().apply { inSampleSize = sample }
        context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, options) }
    }
}.getOrNull()

private const val TAG = "QrScanner"
private const val CAMERA_STARTUP_TIMEOUT_MS = 4_500L
