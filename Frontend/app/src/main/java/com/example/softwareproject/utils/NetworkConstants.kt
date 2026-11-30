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
            "http://192.168.0.171:5000" // Emulátorhoz (vagy 10.0.2.2)
        } else {
            "http://192.168.0.171:5000" // Valós telefonhoz a Wi-Fi IP-d (jelenleg 10.0.40.43)
        }
}