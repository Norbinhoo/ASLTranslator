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
            "http://10.0.40.43:5000" // Emulátorhoz fixen ez kell
        } else {
            "http://10.0.42.167:5000" // Valós telefonhoz a Wi-Fi IP-d
        }
}