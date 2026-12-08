package com.local.geminiusage

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.local.geminiusage.data.AppThemeConfig
import com.local.geminiusage.data.AppThemeRepository
import com.local.geminiusage.ui.screens.MainScreen
import com.local.geminiusage.ui.theme.GeminiUsageTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val themeRepo = remember { AppThemeRepository(applicationContext) }
            val themeConfig by themeRepo.themeFlow.collectAsStateWithLifecycle(
                initialValue = AppThemeConfig()
            )
            GeminiUsageTheme(themeConfig = themeConfig) {
                MainScreen(
                    themeConfig = themeConfig,
                    themeRepository = themeRepo
                )
            }
        }
    }
}
