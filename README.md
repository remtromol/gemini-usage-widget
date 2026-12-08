# Local Gemini Usage Widget

A 100% local, privacy-first Android app for monitoring your consumer Google Gemini **Session** (`Current usage`, 5-hour rolling window) and **Weekly** (`Weekly limit`, 7-day cap) quotas directly on-device. Built with **Kotlin**, **Jetpack Compose (Material 3 Expressive)**, **Jetpack Glance**, and **WorkManager**, featuring on-device Bayesian burn-rate forecasting (ported from [remtromol/ai-usage-kde-widget](https://www.google.com/search?q=https://github.com/remtromol/ai-usage-kde-widget)) and **11 responsive home-screen widgets** with a live **Widget Studio**.

## Features

* **100% On-Device & Private** — Zero external servers, zero analytics, zero third-party SDKs. Requests only `INTERNET` and `ACCESS_NETWORK_STATE`.

* **Material 3 Expressive (M3E) Global Theme Engine** — Harmonizes every ring gauge, progress bar, forecast curve, badge, and surface with your active M3E palette (Dynamic Monet wallpaper colors, Indigo, Berry, Ocean, Terracotta, Sage, or Monochrome Ink), theme mode (System / Light / Dark), **AMOLED Pitch-Black** dark mode, expressive shape scales, default start tab, and global `% left` vs. `% used` toggle.

* **Hybrid Local Fetch Engine** — Runs a lightweight cookie-authenticated `HttpsURLConnection` fast-path on `Dispatchers.IO` (`<1s`, zero Chromium startup), falling back to a subresource-blocked, `MutationObserver`-driven offscreen `WebView` only when JavaScript hydration is required.

* **Upgraded In-App Sign-In Modal** — Uses the host `Activity` context for Android **Passkeys / WebAuthn**, handles stacked OAuth/SSO popup windows (`onCreateWindow` / `onCloseWindow`) and `intent://` / `fido://` redirects without `ERR_UNKNOWN_URL_SCHEME`, supports in-dialog Back navigation, and auto-closes once quotas load. Also supports manual cookie import (`Cookie` header, Cookie-Editor JSON, or Netscape `cookies.txt`).

* **Desk-Ready Forecast Dashboard** — Displays combined **Session** and **Weekly** summaries, burn-rate vs. safe-pace metrics, rolling 24-hour allowance warnings, and a tabbed **Session Graph | Weekly Graph** projection chart. Automatically adapts to a two-column landscape layout with a `NavigationRail` and a **Keep screen awake** (`FLAG_KEEP_SCREEN_ON`) checkbox.

* **Live Widget Studio & 10 Visual Templates** — Customize global defaults or per-widget instances with one-tap presets, 10 templates, 9 color palettes (defaulting to M3E Expressive), border styles, custom titles, header/refresh toggles, typography scale, padding density, opacity, and corner radius.

## Why In-App Login Instead of Your Default Browser?

Opening `gemini.google.com/usage` in Chrome, Firefox, or a Chrome Custom Tab is fine for viewing the page manually, but it cannot power automatic background widget updates on Android:

1. **Android Cookie Sandbox Isolation** — On non-rooted Android devices, external browsers and Chrome Custom Tabs isolate their cookies inside the browser's private data directory. Android provides no API for another app to read those cookies.

2. **`HttpOnly` Session Cookies & No Public OAuth Scope** — Google's authentication cookies (`SID`, `__Secure-1PSID`, `__Secure-1PSIDTS`, etc.) are `HttpOnly` (inaccessible to JavaScript), and consumer Gemini usage quotas do not expose a public OAuth 2.0 scope or redirect flow for third-party apps.

3. **Required for Background `WorkManager` Sync** — To refresh home-screen widgets automatically every 15, 30, or 60 minutes via the HTTP fast-path and offscreen WebView fallback, the session cookies must live inside the app's own local Android `CookieManager`.

4. **Local-Only Security** — Credentials and cookies never leave your device, Passkeys/WebAuthn work natively inside the sign-in modal, and **Settings → Sign Out & Clear Cookies** wipes all stored cookies and history immediately. If you prefer not to sign in via WebView, use **Settings → Import Session Cookies** to paste cookies exported from another browser.

## Home-Screen Widgets

All 11 widgets are horizontally and vertically resizable via Glance `SizeMode.Responsive` and update reactively when you change global defaults in **Settings → Widget Customizer**.

| \# | Widget | Description | 
| ----- | ----- | ----- | 
| 1 | **Adaptive** | Automatically morphs across Mini Pill (`2×1`) → Stacked Dual (`2×2`) → Horizontal Dual (`4×1`) → Forecast (`4×2`) → Full Dual Forecast (`4×3+`). | 
| 2 | **Dual** | Side-by-side Session and Weekly inner tile cards with progress bars and compact reset countdowns. | 
| 3 | **Compact** | Session-focused gauge with a Weekly badge hint across `2×1`, `2×2`, and `4×1`. | 
| 4 | **Forecast** | Run-out ETA, projected remaining at reset, burn rate vs. safe pace, and rolling 24h warning banner. | 
| 5 | **Mini Pill** | Ultra-compact `S`/`W` dual-bar pill that reveals reset timers when widened. | 
| 6 | **Dual Rings** | Anti-aliased circular donut gauges side-by-side (morphs to concentric outer/inner rings at `2×1`). | 
| 7 | **Sparkline Chart** | Historical usage curve plus dashed projection line to reset directly on your home screen. | 
| 8 | **Custom Studio** | Per-instance reconfigurable widget (long-press → Reconfigure) supporting all **10 templates** below. | 
| 9 | **1×1 Micro Badge** | Single-cell concentric Session + Weekly ring badge displaying your bottleneck `%`. | 
| 10 | **7-Day Daily Bars** | Seven vertical daily burn columns (`Mon`–`Sun`) plotted against the dashed daily budget line. | 
| 11 | **Pace-ometer** | Semicircular speedometer needle displaying live safe buffer (`+XX%`) vs. over-pace burn (`-XX%`). | 

### Custom Studio Templates

Inside **Custom Studio** (or **Settings → Open Widget Customizer**), choose from 6 one-tap presets (*Material You*, *Minimal OLED*, *Frosted Glass*, *Warm Amber*, *Desk Hero*, *Wallpaper Strip*) and 10 templates:

* **Progress Bars** · **Circular Rings** · **Burn Sparkline** · **7-Day Bars** · **Pace-ometer**

* **Segmented LED** (10-block battery meters) · **Hero Countdown** (oversized desk readout) · **Ring + Forecast** (split donut & ETA) · **7-Day Heat Strip** (GitHub-style daily intensity squares) · **Wallpaper Strip** (borderless transparent text strip)

## Project Architecture

```
app/src/main/java/com/local/geminiusage/
├── MainActivity.kt                  # Single-activity host observing global M3E AppThemeRepository
├── data/
│   ├── AppThemeRepository.kt        # Global M3E theme mode, color seed, shapes, AMOLED & UI prefs
│   ├── UsageAnalytics.kt            # Bayesian burn-rate & run-out forecast engine
│   ├── UsageModels.kt               # UsageSnapshot, WindowForecast, ScrapeResult models
│   ├── UsageRepository.kt           # Preferences DataStore cache & history ring buffer
│   └── WidgetConfigRepository.kt    # Global + per-appWidgetId JSON config & style presets
├── scraper/
│   ├── HttpFastPathScraper.kt       # Zero-WebView HttpsURLConnection SSR/Wiz scraper
│   ├── OffscreenWebViewScraper.kt   # Subresource-blocked MutationObserver WebView fallback
│   ├── LocalUsageFetcher.kt         # Mutex-serialized fast-path -> WebView orchestrator
│   ├── SessionCookieImporter.kt     # Cookie header / JSON / Netscape cookies.txt parser
│   └── UsageScraper.kt              # Isolated JS extraction & DOM inspector scripts
├── ui/
│   ├── theme/Theme.kt               # M3E tonal ColorSchemes, Shape scales & harmonized status colors
│   └── screens/
│       ├── MainScreen.kt            # Adaptive NavigationBar (portrait) / NavigationRail (landscape)
│       ├── UsageWebViewScreen.kt    # Native Compose Session & Weekly dashboard
│       ├── ForecastScreen.kt        # Combined Session/Weekly forecast + tabbed chart + Keep Awake
│       ├── SignInWebViewDialog.kt   # Activity-backed Passkey, popup & intent:// sign-in modal
│       ├── WidgetStudioScreen.kt    # Live preview widget customizer & preset picker
│       └── SettingsScreen.kt        # M3E app customization, sync interval, battery & session tools
├── widget/                          # 11 Jetpack Glance widgets, Canvas bitmap renderer & ConfigActivity
└── worker/                          # WorkManager periodic & expedited background sync

```

## Building & Installation

### Local Build (Android Studio)

1. Clone or unzip the repository:

   ```
   git clone https://github.com/remtromol/gemini-usage-widget.git
   
   ```

2. Open the `gemini-usage-widget` folder in **Android Studio**.

3. Ensure **Gradle JDK 17+** is selected under **Settings → Build, Execution, Deployment → Build Tools → Gradle** (Gradle `8.10.2` downloads automatically via the wrapper).

4. Select a physical Android device (API 26+) or emulator and click **Run ▶**.

### GitHub Actions CI/CD

Pushing to `main` or `master` runs `.github/workflows/android-build.yml`, compiling and uploading both **Debug** and **Release** APKs as workflow artifacts.

To produce signed Release APKs automatically, add these optional repository secrets under **Settings → Secrets and variables → Actions**:

| Secret | Description | 
| ----- | ----- | 
| `RELEASE_KEYSTORE_BASE64` | Base64-encoded `.jks` / `.keystore` file | 
| `RELEASE_STORE_PASSWORD` | Keystore password | 
| `RELEASE_KEY_ALIAS` | Signing key alias | 
| `RELEASE_KEY_PASSWORD` | Signing key password | 

## Troubleshooting

* **Widgets stop updating in the background**: Open **Settings → Open Battery Settings** inside the app and set battery usage to **Unrestricted** so Android Doze does not defer `WorkManager`.

* **Google changes the `gemini.google.com/usage` page layout**: Tap the bug icon on the **Usage** tab to open the built-in **DOM Inspector**, inspect the rendered lines, and update the section selectors in `scraper/UsageScraper.kt`.

* **Prefer not to sign in through WebView**: Export your `gemini.google.com` cookies from a desktop or mobile browser and paste them under **Settings → Import Session Cookies**.