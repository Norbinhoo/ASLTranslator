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
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.util.concurrent.TimeUnit

object SignRepository {
    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .build()

    suspend fun sendFrame(bitmap: Bitmap): String {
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
                .build()

            val request = Request.Builder()
                .url("${NetworkConstants.BASE_URL}/predict")
                .post(multipart)
                .build()

            client.newCall(request).execute().use { response ->
                val responseBody = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    throw Exception("Szerver hiba [${response.code}]: $responseBody")
                }
                val json = try { JSONObject(responseBody) } catch (_: Exception) { null }
                if (json != null) {
                    when {
                        json.has("prediction") -> json.getString("prediction")
                        json.has("letter") -> json.getString("letter")
                        json.has("class") -> json.getString("class")
                        json.has("result") -> json.getString("result")
                        json.has("label") -> json.getString("label")
                        else -> responseBody
                    }
                } else {
                    responseBody
                }
            }
        }
    }
}