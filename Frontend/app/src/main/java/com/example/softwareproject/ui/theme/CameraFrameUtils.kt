package com.example.softwareproject.ui.theme

import android.graphics.Bitmap
import android.graphics.Matrix
import androidx.camera.core.ImageProxy

internal fun ImageProxy.toUprightBitmap(): Bitmap {
    val bitmap = toBitmap()
    val rotationDegrees = imageInfo.rotationDegrees
    if (rotationDegrees == 0) return bitmap

    return try {
        Bitmap.createBitmap(
            bitmap,
            0,
            0,
            bitmap.width,
            bitmap.height,
            Matrix().apply { postRotate(rotationDegrees.toFloat()) },
            true
        ).also { rotated ->
            if (rotated !== bitmap) bitmap.recycle()
        }
    } catch (exception: Exception) {
        bitmap.recycle()
        throw exception
    }
}
