package com.local.geminiusage.widget

import android.app.Activity
import android.appwidget.AppWidgetManager
import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.updateAll
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.local.geminiusage.data.AppThemeConfig
import com.local.geminiusage.data.AppThemeRepository
import com.local.geminiusage.data.UsageRepository
import com.local.geminiusage.data.UsageSnapshot
import com.local.geminiusage.data.WidgetConfigRepository
import com.local.geminiusage.data.WidgetStyleConfig
import com.local.geminiusage.ui.screens.WidgetStudioScreen
import com.local.geminiusage.ui.theme.GeminiUsageTheme
import kotlinx.coroutines.launch

/**
 * Android AppWidget configuration activity (`android:configure`) allowing users to customize
 * individual placed widget instances upon placement OR anytime via long-press -> Reconfigure.
 */
class WidgetConfigActivity : ComponentActivity() {

    private var appWidgetId: Int = AppWidgetManager.INVALID_APPWIDGET_ID

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        appWidgetId = intent?.extras?.getInt(
            AppWidgetManager.EXTRA_APPWIDGET_ID,
            AppWidgetManager.INVALID_APPWIDGET_ID
        ) ?: AppWidgetManager.INVALID_APPWIDGET_ID

        // Default result to CANCELED in case the user backs out before confirming
        val cancelResult = Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId)
        setResult(Activity.RESULT_CANCELED, cancelResult)

        if (appWidgetId == AppWidgetManager.INVALID_APPWIDGET_ID) {
            finish()
            return
        }

        val configRepo = WidgetConfigRepository(applicationContext)
        val usageRepo = UsageRepository(applicationContext)
        val themeRepo = AppThemeRepository(applicationContext)

        setContent {
            val themeConfig by themeRepo.themeFlow.collectAsStateWithLifecycle(
                initialValue = AppThemeConfig()
            )
            GeminiUsageTheme(themeConfig = themeConfig) {
                val scope = rememberCoroutineScope()
                var initialConfig by remember { mutableStateOf<WidgetStyleConfig?>(null) }
                var snapshot by remember { mutableStateOf(UsageSnapshot()) }

                LaunchedEffect(appWidgetId) {
                    snapshot = runCatching { usageRepo.getSnapshot() }.getOrDefault(UsageSnapshot())
                    initialConfig = runCatching {
                        configRepo.getConfigForWidget(appWidgetId)
                    }.getOrDefault(WidgetStyleConfig())
                }

                val loaded = initialConfig
                if (loaded == null) {
                    Surface(
                        modifier = Modifier.fillMaxSize(),
                        color = MaterialTheme.colorScheme.background
                    ) {
                        Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.Center
                        ) {
                            CircularProgressIndicator()
                        }
                    }
                } else {
                    WidgetStudioScreen(
                        title = "Configure Gemini Widget",
                        subtitle = "Long-press widget later to reconfigure anytime",
                        initialConfig = loaded,
                        snapshot = snapshot,
                        confirmLabel = "Apply",
                        onSave = { updatedConfig ->
                            scope.launch {
                                configRepo.saveConfigForWidget(appWidgetId, updatedConfig)

                                val okIntent = Intent().putExtra(
                                    AppWidgetManager.EXTRA_APPWIDGET_ID,
                                    appWidgetId
                                )
                                setResult(Activity.RESULT_OK, okIntent)

                                runCatching {
                                    val glanceId = GlanceAppWidgetManager(applicationContext)
                                        .getGlanceIdBy(appWidgetId)
                                    CustomQuotaWidget().update(applicationContext, glanceId)
                                }.onFailure {
                                    runCatching { CustomQuotaWidget().updateAll(applicationContext) }
                                }

                                Toast.makeText(
                                    applicationContext,
                                    "Custom widget applied",
                                    Toast.LENGTH_SHORT
                                ).show()
                                finish()
                            }
                        },
                        onCancel = { finish() }
                    )
                }
            }
        }
    }
}
