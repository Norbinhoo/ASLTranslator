package com.example.softwareproject


import android.graphics.Bitmap
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import android.graphics.BitmapFactory
import androidx.compose.ui.platform.LocalContext

// Change this URL to match your Python server.
//private const val SERVER_URL = "http://10.0.2.2:5000/predict"
private const val SERVER_URL = "http://10.0.37.181:5000/predict"

private val httpClient = OkHttpClient()

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        setContent {
            MaterialTheme {
                ImageTextScreen()
            }
        }
    }
}

@Composable
fun ImageTextScreen() {
    var photo by remember { mutableStateOf<Bitmap?>(null) }
    var responseText by remember { mutableStateOf("") }
    var errorText by remember { mutableStateOf("") }
    var isLoading by remember { mutableStateOf(false) }

    val scope = rememberCoroutineScope()

    val context = LocalContext.current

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
                    } ?: throw Exception("Could not load the selected image.")

                    photo = bitmap
                    responseText = ""
                    errorText = ""
                } catch (e: Exception) {
                    errorText = e.message ?: "Could not load the selected image."
                }
            }
        }
    }

    // Launches the device's existing camera app.
    val cameraLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicturePreview()
    ) { bitmap ->
        if (bitmap != null) {
            photo = bitmap
            responseText = ""
            errorText = ""
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = "Image to Text",
            style = MaterialTheme.typography.headlineMedium
        )

        Spacer(modifier = Modifier.height(24.dp))

        if (photo != null) {
            Image(
                bitmap = photo!!.asImageBitmap(),
                contentDescription = "Selected or captured photo",
                modifier = Modifier
                    .fillMaxWidth()
                    .height(280.dp)
            )
        } else {
            Text("Take a picture or choose one from your gallery.")
        }

        Spacer(modifier = Modifier.height(16.dp))

        Button(
            onClick = { cameraLauncher.launch(null) },
            enabled = !isLoading,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("Take Picture")
        }

        Spacer(modifier = Modifier.height(12.dp))

        Button(
            onClick = {
                galleryLauncher.launch("image/*")
            },
            enabled = !isLoading,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("Choose from Gallery")
        }

        Spacer(modifier = Modifier.height(12.dp))

        Button(
            onClick = {
                val bitmap = photo ?: return@Button

                isLoading = true
                responseText = ""
                errorText = ""

                scope.launch {
                    try {
                        responseText = withContext(Dispatchers.IO) {
                            uploadImage(bitmap)
                        }
                    } catch (e: Exception) {
                        errorText = e.message
                            ?: "An unexpected error occurred."
                    } finally {
                        isLoading = false
                    }
                }
            },
            enabled = photo != null && !isLoading,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("Send to Server")
        }

        Spacer(modifier = Modifier.height(24.dp))

        if (isLoading) {
            CircularProgressIndicator()
            Spacer(modifier = Modifier.height(8.dp))
            Text("Processing image...")
        }

        if (responseText.isNotBlank()) {
            Text(
                text = "Server Response",
                style = MaterialTheme.typography.titleLarge
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(responseText)
        }

        if (errorText.isNotBlank()) {
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = "Error: $errorText",
                color = MaterialTheme.colorScheme.error
            )
        }
    }
}

private fun uploadImage(bitmap: Bitmap): String {
    // Convert the captured photo into JPEG bytes.
    val output = ByteArrayOutputStream()

    bitmap.compress(
        Bitmap.CompressFormat.JPEG,
        85,
        output
    )

    val imageBytes = output.toByteArray()

    // Create the image part of a multipart HTTP request.
    val imageBody = imageBytes.toRequestBody(
        "image/jpeg".toMediaType()
    )

    val multipartBody = MultipartBody.Builder()
        .setType(MultipartBody.FORM)
        .addFormDataPart(
            "image",
            "capture.jpg",
            imageBody
        )
        .build()

    // Send the image to the Python server.
    val request = Request.Builder()
        .url(SERVER_URL)
        .post(multipartBody)
        .build()


    return httpClient.newCall(request).execute().use { response ->
        val body = response.body?.string().orEmpty()

        if (!response.isSuccessful) {
            throw Exception("HTTP ${response.code}: $body")
        }

        try {
            val jsonObject = JSONObject(body)
            val prediction = jsonObject.getString("prediction")
            val handDetected = jsonObject.getBoolean("hand_detected")

            // Ha szeretnéd a koordinátákat is loggolni az Android Studio Logcat ablakában:
            if (handDetected && jsonObject.has("landmarks")) {
                val landmarks = jsonObject.getJSONArray("landmarks")
                // Itt van a kéz/kezek 21 pontja, ha később ki akarod rajzolni vagy felhasználni
            }

            // Vissadjuk a prediction szöveget, hogy kiírja a képernyőre
            prediction
        } catch (e: Exception) {
            throw Exception("Invalid server response: $e")
        }
    }
}
