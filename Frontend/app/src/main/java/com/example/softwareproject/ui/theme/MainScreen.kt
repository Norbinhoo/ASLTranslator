package com.example.softwareproject.ui.theme

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.*
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import com.example.softwareproject.data.SignRepository
import kotlinx.coroutines.*

@Composable
fun MainScreen() {
    var photo by remember { mutableStateOf<Bitmap?>(null) }
    var responseText by remember { mutableStateOf("") }
    var errorText by remember { mutableStateOf("") }
    var isLoading by remember { mutableStateOf(false) }

    var isStreaming by remember { mutableStateOf(false) }
    var imageCapture: ImageCapture? by remember { mutableStateOf(null) }
    var isCameraBound by remember { mutableStateOf(false) }

    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    val galleryLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                try {
                    val bitmap = withContext(Dispatchers.IO) {
                        context.contentResolver.openInputStream(uri)?.use {
                            BitmapFactory.decodeStream(it)
                        }
                    } ?: throw Exception("Nem sikerült betölteni a képet.")

                    photo = bitmap
                    responseText = ""
                    errorText = ""
                } catch (e: Exception) {
                    errorText = e.message ?: "Hiba a kép betöltésekor."
                }
            }
        }
    }

    LaunchedEffect(isStreaming, isCameraBound) {
        while (isStreaming && isCameraBound) {
            val capture = imageCapture
            if (capture != null) {
                val deferredBitmap = CompletableDeferred<Bitmap?>()

                capture.takePicture(
                    ContextCompat.getMainExecutor(context),
                    object : ImageCapture.OnImageCapturedCallback() {
                        override fun onCaptureSuccess(image: ImageProxy) {
                            val bmp = image.toBitmap()
                            image.close()
                            deferredBitmap.complete(bmp)
                        }

                        override fun onError(exception: ImageCaptureException) {
                            errorText = "Képfelvevési hiba: ${exception.message}"
                            deferredBitmap.complete(null)
                        }
                    }
                )

                val bitmap = deferredBitmap.await()

                if (bitmap != null) {
                    try {
                        val result = SignRepository.sendFrame(bitmap)
                        responseText = result
                        errorText = ""
                    } catch (e: Exception) {
                        errorText = "Hiba: ${e.localizedMessage}"
                    }
                }
            }
            delay(1000)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(20.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(text = "Jelnyelv Felismerő", style = MaterialTheme.typography.headlineMedium)
        Spacer(modifier = Modifier.height(16.dp))

        Button(
            onClick = {
                isStreaming = !isStreaming
                if (isStreaming) photo = null
            },
            colors = ButtonDefaults.buttonColors(
                containerColor = if (isStreaming) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
            ),
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(if (isStreaming) "Élő Kamera Leállítása" else "Átváltás Élő Kamerára")
        }

        Spacer(modifier = Modifier.height(16.dp))

        if (isStreaming) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(350.dp)
            ) {
                AndroidView(
                    factory = { ctx ->
                        val previewView = PreviewView(ctx)
                        val cameraProviderFuture = ProcessCameraProvider.getInstance(ctx)

                        cameraProviderFuture.addListener({
                            val cameraProvider = cameraProviderFuture.get()
                            val preview = Preview.Builder().build().also {
                                it.setSurfaceProvider(previewView.surfaceProvider)
                            }
                            imageCapture = ImageCapture.Builder().build()

                            val cameraSelector = if (CameraSelector.DEFAULT_BACK_CAMERA != null) {
                                CameraSelector.DEFAULT_BACK_CAMERA
                            } else {
                                CameraSelector.DEFAULT_FRONT_CAMERA
                            }

                            try {
                                cameraProvider.unbindAll()
                                cameraProvider.bindToLifecycle(
                                    lifecycleOwner, cameraSelector, preview, imageCapture
                                )
                                isCameraBound = true
                            } catch (exc: Exception) {
                                isCameraBound = false
                                errorText = "Kamera hiba: ${exc.localizedMessage}"
                            }
                        }, ContextCompat.getMainExecutor(ctx))

                        previewView
                    },
                    modifier = Modifier.fillMaxSize()
                )
            }
        } else {
            if (photo != null) {
                Image(
                    bitmap = photo!!.asImageBitmap(),
                    contentDescription = "Kiválasztott fotó",
                    modifier = Modifier.fillMaxWidth().height(250.dp)
                )
            } else {
                Box(
                    modifier = Modifier.fillMaxWidth().height(250.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text("Válassz ki egy képet a galériából a teszteléshez.")
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            Button(
                onClick = { galleryLauncher.launch("image/*") },
                enabled = !isLoading,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Kép kiválasztása Galériából")
            }

            Spacer(modifier = Modifier.height(8.dp))

            Button(
                onClick = {
                    val bitmap = photo ?: return@Button
                    isLoading = true
                    responseText = ""
                    errorText = ""

                    scope.launch {
                        try {
                            responseText = SignRepository.sendFrame(bitmap)
                        } catch (e: Exception) {
                            errorText = e.message ?: "Váratlan hiba történt."
                        } finally {
                            isLoading = false
                        }
                    }
                },
                enabled = photo != null && !isLoading,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Kép elküldése a Szervernek")
            }
        }

        Spacer(modifier = Modifier.height(24.dp))

        if (isLoading) {
            CircularProgressIndicator()
            Spacer(modifier = Modifier.height(8.dp))
            Text("Feldolgozás...")
        }

        if (responseText.isNotBlank()) {
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(text = "Szerver válasza:", style = MaterialTheme.typography.titleMedium)
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(text = responseText, style = MaterialTheme.typography.bodyLarge)
                }
            }
        }

        if (errorText.isNotBlank()) {
            Spacer(modifier = Modifier.height(8.dp))
            Text(text = "Hiba: $errorText", color = MaterialTheme.colorScheme.error)
        }
    }
}