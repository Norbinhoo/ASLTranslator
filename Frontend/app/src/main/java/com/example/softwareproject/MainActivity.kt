package com.example.softwareproject

import android.Manifest
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.Bundle
import android.os.Build
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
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
import kotlinx.coroutines.*
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.io.ByteArrayOutputStream

// Change this URL to match your Python server.
// Automatikusan kiszűri, hogy emulátorban vagy valós telefonon fut-e az app
// Tesztelés idejére fixen az emulátor cím:
private val SERVER_URL: String = "http://10.0.42.167:5000/predict"
private val httpClient = OkHttpClient()

class MainActivity : ComponentActivity() {
    private val requestPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { isGranted ->
        // Itt kezelheted, ha a felhasználó elutasítja vagy megadja az engedélyt
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Engedély kérése indításkor
        requestPermissionLauncher.launch(Manifest.permission.CAMERA)

        setContent {
            MaterialTheme {
                MainScreen()
            }
        }
    }
}

@Composable
fun MainScreen() {
    var photo by remember { mutableStateOf<Bitmap?>(null) }
    var responseText by remember { mutableStateOf("") }
    var errorText by remember { mutableStateOf("") }
    var isLoading by remember { mutableStateOf(false) }

    // Élő stream kapcsoló
    var isStreaming by remember { mutableStateOf(false) }
    var imageCapture: ImageCapture? by remember { mutableStateOf(null) }
    var isCameraBound by remember { mutableStateOf(false) }

    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current


    // Galéria indító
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

    // Élő stream háttérhurok (egyszerre csak egy kérés futhat)
    LaunchedEffect(isStreaming, isCameraBound) {
        while (isStreaming && isCameraBound) {
            val capture = imageCapture
            if (capture != null) {
                // Fénykép készítése aszinkron módon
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
                        val result = withContext(Dispatchers.IO) {
                            uploadBitmap(bitmap)
                        }
                        responseText = result
                        errorText = ""
                    } catch (e: Exception) {
                        errorText = "Hiba: ${e.localizedMessage}"
                    }
                }
            }
            delay(1000) // Várakozás a következő képkockáig
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(20.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = "Jelnyelv Felismerő",
            style = MaterialTheme.typography.headlineMedium
        )

        Spacer(modifier = Modifier.height(16.dp))

        // Módválasztó / Élő kamera vagy Galéria kép
        Button(
            onClick = {
                isStreaming = !isStreaming
                if (isStreaming) photo = null // Ha élőt indítunk, töröljük a statikus fotót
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
            // --- ÉLŐ KAMERA NÉZET ---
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

                            // Próbáljuk meg először a hátlapi kamerát, ha az előlapi nincs az emulátorban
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
            // --- STATIKUS / GALÉRIA KÉP NÉZET ---
            if (photo != null) {
                Image(
                    bitmap = photo!!.asImageBitmap(),
                    contentDescription = "Kiválasztott fotó",
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(250.dp)
                )
            } else {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(250.dp),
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
                            responseText = withContext(Dispatchers.IO) {
                                uploadBitmap(bitmap)
                            }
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

        // Eredmény kijelzés
        if (responseText.isNotBlank()) {
            Card(
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(text = "Szerver válasza:", style = MaterialTheme.typography.titleMedium)
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(text = responseText, style = MaterialTheme.typography.bodyLarge)
                }
            }
        }

        if (errorText.isNotBlank()) {
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = "Hiba: $errorText",
                color = MaterialTheme.colorScheme.error
            )
        }
    }
}

private fun uploadBitmap(bitmap: Bitmap): String {
    val output = ByteArrayOutputStream()
    bitmap.compress(Bitmap.CompressFormat.JPEG, 80, output)
    val imageBytes = output.toByteArray()

    val imageBody = imageBytes.toRequestBody("image/jpeg".toMediaType())
    val multipartBody = MultipartBody.Builder()
        .setType(MultipartBody.FORM)
        .addFormDataPart("image", "frame.jpg", imageBody)
        .build()

    val request = Request.Builder()
        .url(SERVER_URL)
        .post(multipartBody)
        .build()

    httpClient.newCall(request).execute().use { response ->
        val body = response.body?.string().orEmpty()
        if (!response.isSuccessful) {
            throw Exception("HTTP ${response.code}: $body")
        }
        val jsonObject = JSONObject(body)
        return jsonObject.getString("prediction")
    }
}