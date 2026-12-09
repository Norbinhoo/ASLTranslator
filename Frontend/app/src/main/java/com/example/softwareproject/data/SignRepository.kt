package com.example.softwareproject.data

import android.graphics.Bitmap
import com.example.softwareproject.utils.NetworkConstants
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONException
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.util.concurrent.TimeUnit

data class RecognitionResponse(
    val prediction: String,
    val confidence: Double,
    val stable: Boolean,
)

object SignRepository {
    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .build()

    suspend fun sendFrame(bitmap: Bitmap, sessionId: String): RecognitionResponse {
        return withContext(Dispatchers.IO) {
            val output = ByteArrayOutputStream()
            val scale = minOf(1.0, 960.0 / maxOf(bitmap.width, bitmap.height))
            val uploadBitmap = if (scale < 1.0) {
                Bitmap.createScaledBitmap(
                    bitmap,
                    (bitmap.width * scale).toInt().coerceAtLeast(1),
                    (bitmap.height * scale).toInt().coerceAtLeast(1),
                    true,
                )
            } else {
                bitmap
            }
            try {
                uploadBitmap.compress(Bitmap.CompressFormat.JPEG, 80, output)
            } finally {
                if (uploadBitmap !== bitmap) uploadBitmap.recycle()
            }
            val imageBytes = output.toByteArray()

            val body = imageBytes.toRequestBody("image/jpeg".toMediaType())
            val multipart = MultipartBody.Builder()
                .setType(MultipartBody.FORM)
                .addFormDataPart("image", "frame.jpg", body)
                .addFormDataPart("session", sessionId)
                .build()

            val request = Request.Builder()
                .url("${NetworkConstants.BASE_URL}/predict")
                .post(multipart)
                .build()

            client.newCall(request).execute().use { response ->
                val responseBody = response.body?.string().orEmpty()
                val json = try {
                    JSONObject(responseBody)
                } catch (exception: JSONException) {
                    throw IOException("A szerver érvénytelen választ küldött.", exception)
                }
                if (!response.isSuccessful) {
                    throw IOException(
                        "Szerver hiba [${response.code}]: " +
                                json.optString("message", responseBody)
                    )
                }
                RecognitionResponse(
                    prediction = json.optString("prediction", ""),
                    confidence = json.optDouble("confidence", 0.0),
                    stable = json.optBoolean("stable", false),
                )
            }
        }
    }
}
