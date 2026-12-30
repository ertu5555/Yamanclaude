package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.example.core.configureAppCheck
import com.example.ui.AuraAppNavigation
import com.example.ui.theme.AuraEvTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // STEP 1: Configure Firebase App Check with launch intent before any UI or ViewModel init
        configureAppCheck(this, intent)

        // STEP 2: Enable edge-to-edge rendering and mount Compose UI
        enableEdgeToEdge()
        setContent {
            AuraEvTheme {
                AuraAppNavigation()
            }
        }
    }
}
