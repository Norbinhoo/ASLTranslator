package com.example.softwareproject.utils

import android.os.Build

object NetworkConstants {
    private val isEmulator: Boolean
        get() = (Build.FINGERPRINT.startsWith("generic")
                || Build.MODEL.contains("google_sdk")
                || Build.MODEL.contains("Emulator")
                || Build.HARDWARE.contains("ranchu"))

    val BASE_URL: String
        get() = if (isEmulator) {
            "http://192.168.1.5:5000"
        } else {
            "http://192.168.1.5:5000"
        }
}