package com.local.geminiusage

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.local.geminiusage.ui.screens.MainScreen
import com.local.geminiusage.ui.theme.GeminiUsageTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            GeminiUsageTheme {
                MainScreen()
            }
        }
    }
}
