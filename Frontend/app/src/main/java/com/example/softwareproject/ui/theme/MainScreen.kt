package com.example.softwareproject.ui.theme

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.os.SystemClock
import android.view.Surface
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.*
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import com.example.softwareproject.R
import com.example.softwareproject.data.RecognitionResponse
import com.example.softwareproject.data.SignRepository
import kotlinx.coroutines.*
import java.util.UUID
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong
import java.util.concurrent.atomic.AtomicReference

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainScreen() {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val clipboardManager = LocalClipboardManager.current
    val mainExecutor = remember(context) { ContextCompat.getMainExecutor(context) }
    val coroutineScope = rememberCoroutineScope()

    var latestResponse by remember { mutableStateOf<RecognitionResponse?>(null) }
    var errorText by remember { mutableStateOf("") }
    var isStreaming by remember { mutableStateOf(false) }
    var hasCameraPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED
        )
    }
    var lensFacing by remember { mutableIntStateOf(CameraSelector.LENS_FACING_BACK) }
    var boundCameraProvider by remember { mutableStateOf<ProcessCameraProvider?>(null) }

    val sessionId = remember { UUID.randomUUID().toString() }
    val responseText = latestResponse?.prediction.orEmpty()
    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasCameraPermission = granted
        isStreaming = granted
        errorText = if (granted) "" else "A kamera használatához engedélyezd a kamera-hozzáférést."
    }

    LaunchedEffect(Unit) {
        if (hasCameraPermission) {
            isStreaming = true
        } else {
            cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    val livePulseAlpha by rememberInfiniteTransition(label = "LivePulse").animateFloat(
        initialValue = 0.3f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(
            animation = tween(800, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "LivePulseAlpha"
    )

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .border(
                                    width = 1.dp,
                                    brush = Brush.linearGradient(
                                        listOf(CosmicCyanSecondary, CosmicPurplePrimary)
                                    ),
                                    shape = RoundedCornerShape(12.dp)
                                )
                        ) {
                            Image(
                                painter = painterResource(id = R.drawable.cosmic_hand),
                                contentDescription = "Logo",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                        Column {
                            Text(
                                text = "Jelnyelv Felismerő",
                                style = MaterialTheme.typography.titleLarge.copy(
                                    fontWeight = FontWeight.Bold
                                ),
                                color = Color.White
                            )
                            Text(
                                text = "Élő Kamera AI Analízis",
                                style = MaterialTheme.typography.bodyMedium,
                                color = CosmicTextSecondary
                            )
                        }
                    }
                },
                actions = {
                    // Real-time status pill
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = if (isStreaming) CosmicError.copy(alpha = 0.2f)
                        else CosmicDarkSurfaceVariant,
                        border = androidx.compose.foundation.BorderStroke(
                            width = 1.dp,
                            color = if (isStreaming) CosmicError else CosmicTextSecondary
                        ),
                        modifier = Modifier.padding(end = 12.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(8.dp)
                                    .clip(CircleShape)
                                    .background(if (isStreaming) CosmicError else CosmicTextSecondary)
                            )
                            Text(
                                text = if (isStreaming) "Élő Kamera" else "Szüneteltetve",
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                color = if (isStreaming) CosmicError else CosmicTextSecondary
                            )
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = CosmicDeepSpace
                )
            )
        },
        containerColor = CosmicDeepSpace
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Spacer(modifier = Modifier.height(8.dp))

            // Main Camera Viewport Container
            Card(
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.cardColors(
                    containerColor = CosmicDarkCardBg
                ),
                elevation = CardDefaults.cardElevation(defaultElevation = 8.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(380.dp)
                    .border(
                        width = 1.dp,
                        brush = Brush.linearGradient(
                            listOf(
                                if (isStreaming) CosmicError.copy(alpha = 0.6f) else CosmicPurplePrimary.copy(alpha = 0.4f),
                                CosmicCyanSecondary.copy(alpha = 0.3f)
                            )
                        ),
                        shape = RoundedCornerShape(24.dp)
                    )
            ) {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    if (isStreaming && hasCameraPermission) {
                        // Live Camera View with camera switching support
                        key(lensFacing) {
                            val bindingActive = remember { AtomicBoolean(true) }
                            val analyzerExecutor = remember { Executors.newSingleThreadExecutor() }
                            val frameRequestInProgress = remember { AtomicBoolean(false) }
                            val lastFrameSubmittedAt = remember { AtomicLong(0L) }
                            val imageAnalysisReference = remember {
                                AtomicReference<ImageAnalysis?>(null)
                            }
                            DisposableEffect(bindingActive) {
                                onDispose {
                                    bindingActive.set(false)
                                    imageAnalysisReference.getAndSet(null)?.clearAnalyzer()
                                    boundCameraProvider?.unbindAll()
                                    boundCameraProvider = null
                                    analyzerExecutor.shutdown()
                                }
                            }
                            AndroidView(
                                factory = { ctx ->
                                    val previewView = PreviewView(ctx)
                                    val cameraProviderFuture = ProcessCameraProvider.getInstance(ctx)

                                    cameraProviderFuture.addListener({
                                        if (!bindingActive.get()) return@addListener
                                        var provider: ProcessCameraProvider? = null
                                        try {
                                            provider = cameraProviderFuture.get()
                                            boundCameraProvider = provider
                                            val preview = Preview.Builder().build().also {
                                                it.setSurfaceProvider(previewView.surfaceProvider)
                                            }
                                            val imageAnalysis = ImageAnalysis.Builder()
                                                .setTargetRotation(
                                                    previewView.display?.rotation ?: Surface.ROTATION_0
                                                )
                                                .setBackpressureStrategy(
                                                    ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST
                                                )
                                                .build()
                                            imageAnalysisReference.set(imageAnalysis)
                                            imageAnalysis.setAnalyzer(analyzerExecutor) { image ->
                                                if (
                                                    !bindingActive.get() ||
                                                    !frameRequestInProgress.compareAndSet(false, true)
                                                ) {
                                                    image.close()
                                                    return@setAnalyzer
                                                }

                                                val now = SystemClock.elapsedRealtime()
                                                if (now - lastFrameSubmittedAt.get() < 200L) {
                                                    frameRequestInProgress.set(false)
                                                    image.close()
                                                    return@setAnalyzer
                                                }
                                                lastFrameSubmittedAt.set(now)

                                                val bitmap = try {
                                                    image.toUprightBitmap()
                                                } catch (exception: Exception) {
                                                    coroutineScope.launch {
                                                        if (bindingActive.get()) {
                                                            errorText = "Képkocka-feldolgozási hiba: " +
                                                                (exception.localizedMessage
                                                                    ?: "Ismeretlen hiba")
                                                        }
                                                    }
                                                    null
                                                } finally {
                                                    image.close()
                                                }

                                                if (bitmap == null) {
                                                    frameRequestInProgress.set(false)
                                                    return@setAnalyzer
                                                }

                                                coroutineScope.launch {
                                                    try {
                                                        val result = SignRepository.sendFrame(
                                                            bitmap,
                                                            sessionId
                                                        )
                                                        if (bindingActive.get()) {
                                                            if (
                                                                result.prediction != "Mozdulat gyűjtése..."
                                                            ) {
                                                                latestResponse = result
                                                            }
                                                            errorText = ""
                                                        }
                                                    } catch (exception: CancellationException) {
                                                        throw exception
                                                    } catch (exception: Exception) {
                                                        if (bindingActive.get()) {
                                                            errorText = "Hiba: " +
                                                                (exception.localizedMessage
                                                                    ?: "Ismeretlen hálózati hiba")
                                                        }
                                                    }

                                                }.invokeOnCompletion {
                                                    bitmap.recycle()
                                                    frameRequestInProgress.set(false)
                                                }
                                            }

                                            val cameraSelector = CameraSelector.Builder()
                                                .requireLensFacing(lensFacing)
                                                .build()
                                            provider.unbindAll()
                                            provider.bindToLifecycle(
                                                lifecycleOwner,
                                                cameraSelector,
                                                preview,
                                                imageAnalysis
                                            )
                                            errorText = ""
                                        } catch (exc: Exception) {
                                            imageAnalysisReference.getAndSet(null)?.clearAnalyzer()
                                            provider?.unbindAll()
                                            boundCameraProvider = null
                                            errorText = "Kamera hiba: ${exc.localizedMessage}"
                                        }
                                    }, mainExecutor)

                                    previewView
                                },
                                modifier = Modifier.fillMaxSize()
                            )
                        }

                        // Live Badge Overlay (Top Left)
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = Color.Black.copy(alpha = 0.65f),
                            modifier = Modifier
                                .align(Alignment.TopStart)
                                .padding(16.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(10.dp)
                                        .clip(CircleShape)
                                        .background(CosmicError.copy(alpha = livePulseAlpha))
                                )
                                Text(
                                    text = if (lensFacing == CameraSelector.LENS_FACING_FRONT) "ÉLŐ (ELŐLAPI)" else "ÉLŐ (HÁTULSI)",
                                    style = MaterialTheme.typography.labelMedium.copy(
                                        fontWeight = FontWeight.Bold,
                                        letterSpacing = 1.sp
                                    ),
                                    color = Color.White
                                )
                            }
                        }

                        // Camera Switch Button Overlay (Top Right)
                        Surface(
                            onClick = {
                                lensFacing = if (lensFacing == CameraSelector.LENS_FACING_BACK) {
                                    CameraSelector.LENS_FACING_FRONT
                                } else {
                                    CameraSelector.LENS_FACING_BACK
                                }
                            },
                            shape = CircleShape,
                            color = Color.Black.copy(alpha = 0.65f),
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(16.dp)
                                .size(40.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Default.Cameraswitch,
                                    contentDescription = "Kamera váltás",
                                    tint = Color.White,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                        }
                    } else {
                        // Paused State
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center,
                            modifier = Modifier.padding(24.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.VideocamOff,
                                contentDescription = null,
                                tint = CosmicTextSecondary,
                                modifier = Modifier.size(56.dp)
                            )
                            Spacer(modifier = Modifier.height(16.dp))
                            Text(
                                text = if (hasCameraPermission) {
                                    "Kamera szüneteltetve"
                                } else {
                                    "Kameraengedély szükséges"
                                },
                                style = MaterialTheme.typography.titleMedium.copy(
                                    fontWeight = FontWeight.Bold
                                ),
                                color = Color.White
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = if (hasCameraPermission) {
                                    "Koppints az alábbi gombra a folytatáshoz"
                                } else {
                                    "Engedélyezd a kamera használatát a folytatáshoz"
                                },
                                style = MaterialTheme.typography.bodyMedium,
                                color = CosmicTextSecondary
                            )
                        }
                    }
                }

            }

            Spacer(modifier = Modifier.height(20.dp))

            // Action Buttons (Switch Camera & Start/Pause Stream)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                OutlinedButton(
                    onClick = {
                        lensFacing = if (lensFacing == CameraSelector.LENS_FACING_BACK) {
                            CameraSelector.LENS_FACING_FRONT
                        } else {
                            CameraSelector.LENS_FACING_BACK
                        }
                    },
                    enabled = isStreaming,
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.outlinedButtonColors(
                        contentColor = CosmicCyanSecondary
                    ),
                    border = androidx.compose.foundation.BorderStroke(
                        width = 1.5.dp,
                        color = CosmicCyanSecondary.copy(alpha = 0.6f)
                    ),
                    modifier = Modifier
                        .weight(0.9f)
                        .height(52.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Cameraswitch,
                        contentDescription = null,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Váltás")
                }

                Button(
                    onClick = {
                        if (hasCameraPermission) {
                            isStreaming = !isStreaming
                        } else {
                            cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
                        }
                    },
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (isStreaming) CosmicError else CosmicPurplePrimary
                    ),
                    modifier = Modifier
                        .weight(1.3f)
                        .height(52.dp)
                ) {
                    Icon(
                        imageVector = if (isStreaming) Icons.Default.VideocamOff else Icons.Default.Videocam,
                        contentDescription = null,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = if (isStreaming) "Kamera Leállítása" else "Kamera Indítása",
                        style = MaterialTheme.typography.titleSmall.copy(
                            fontWeight = FontWeight.Bold
                        )
                    )
                }
            }

            Spacer(modifier = Modifier.height(24.dp))

            // Server Prediction Result Section
            AnimatedVisibility(
                visible = responseText.isNotBlank(),
                enter = fadeIn() + expandVertically(),
                exit = fadeOut() + shrinkVertically()
            ) {
                Card(
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = CosmicDarkSurface
                    ),
                    elevation = CardDefaults.cardElevation(defaultElevation = 6.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(
                            width = 1.dp,
                            brush = Brush.linearGradient(
                                listOf(
                                    CosmicCyanSecondary.copy(alpha = 0.6f),
                                    CosmicPurplePrimary.copy(alpha = 0.4f)
                                )
                            ),
                            shape = RoundedCornerShape(20.dp)
                        )
                ) {
                    Column(
                        modifier = Modifier.padding(20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.AutoAwesome,
                                    contentDescription = null,
                                    tint = CosmicGoldTertiary,
                                    modifier = Modifier.size(20.dp)
                                )
                                Text(
                                    text = "Felismerés Eredménye",
                                    style = MaterialTheme.typography.titleMedium.copy(
                                        fontWeight = FontWeight.Bold
                                    ),
                                    color = Color.White
                                )
                            }

                            if (responseText.isNotBlank()) {
                                IconButton(
                                    onClick = {
                                        clipboardManager.setText(AnnotatedString(responseText))
                                        Toast.makeText(context, "Eredmény másolva!", Toast.LENGTH_SHORT).show()
                                    },
                                    modifier = Modifier.size(32.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.ContentCopy,
                                        contentDescription = "Másolás",
                                        tint = CosmicTextSecondary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(14.dp))

                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = CosmicPurpleContainer.copy(alpha = 0.5f),
                            border = androidx.compose.foundation.BorderStroke(
                                width = 1.dp,
                                color = CosmicPurplePrimary.copy(alpha = 0.5f)
                            ),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier.padding(20.dp)
                            ) {
                                Text(
                                    text = when {
                                        latestResponse?.prediction == "Nem található kéz" -> "Állapot:"
                                        latestResponse?.stable == true -> "Felismert jel:"
                                        else -> "Előzetes felismerés:"
                                    },
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = CosmicTextSecondary
                                )
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = responseText,
                                    style = MaterialTheme.typography.headlineLarge.copy(
                                        fontWeight = FontWeight.ExtraBold,
                                        fontSize = 36.sp,
                                        color = CosmicCyanSecondary
                                    ),
                                    textAlign = TextAlign.Center
                                )
                                latestResponse?.takeIf {
                                    it.prediction != "Nem található kéz"
                                }?.let { result ->
                                    Spacer(modifier = Modifier.height(10.dp))
                                    Text(
                                        text = "Bizonyosság: ${(result.confidence * 100).toInt()}%",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = CosmicTextSecondary
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Error Message Section
            AnimatedVisibility(
                visible = errorText.isNotBlank(),
                enter = fadeIn() + expandVertically(),
                exit = fadeOut() + shrinkVertically()
            ) {
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = CosmicError.copy(alpha = 0.15f)
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 12.dp)
                        .border(
                            width = 1.dp,
                            color = CosmicError.copy(alpha = 0.5f),
                            shape = RoundedCornerShape(16.dp)
                        )
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.padding(16.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Warning,
                            contentDescription = null,
                            tint = CosmicError,
                            modifier = Modifier.size(24.dp)
                        )
                        Text(
                            text = errorText,
                            style = MaterialTheme.typography.bodyLarge,
                            color = Color.White,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

        }
    }
}