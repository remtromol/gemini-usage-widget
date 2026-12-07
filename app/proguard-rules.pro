# Keep WorkManager CoroutineWorker constructors
-keep class com.local.geminiusage.worker.** { *; }

# Keep Jetpack Glance widgets, receivers, and ActionCallback classes
-keep class com.local.geminiusage.widget.** { *; }

# Keep WebView JavascriptInterface bridge methods for R8/ProGuard release builds
-keepclassmembers class * {
    @android.webkit.JavascriptInterface <methods>;
}
