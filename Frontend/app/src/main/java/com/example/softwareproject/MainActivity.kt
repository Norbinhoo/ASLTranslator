package com.example.softwareproject

import android.Manifest
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import com.example.softwareproject.ui.components.SplashScreen
import com.example.softwareproject.ui.theme.CosmicDeepSpace
import com.example.softwareproject.ui.theme.MainScreen
import com.example.softwareproject.ui.theme.SoftwareProjectTheme

class MainActivity : ComponentActivity() {
    private val requestPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { }

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)

        requestPermissionLauncher.launch(Manifest.permission.CAMERA)

        setContent {
            SoftwareProjectTheme {
                var showSplash by remember { mutableStateOf(value = true) }

                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = CosmicDeepSpace
                ) {
                    Crossfade(
                        targetState = showSplash,
                        animationSpec = tween(durationMillis = 600),
                        label = "SplashToMainTransition"
                    ) { isSplashing ->
                        if (isSplashing) {
                            SplashScreen {
                                showSplash = false
                            }
                        } else {
                            MainScreen()
                        }
                    }
                }
            }
        }
    }
}