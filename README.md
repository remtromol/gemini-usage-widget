# Local Gemini Usage Widget (Android)

A minimal, 100% local Android app (Kotlin + Jetpack Compose + Jetpack Glance) that monitors your consumer Gemini **Session** (`Current usage`) and **Weekly** (`Weekly limit`) quotas at `https://gemini.google.com/usage` directly on-device, computes on-device burn-rate and Bayesian run-out forecasts (ported from `remtromol/ai-usage-kde-widget`), and provides **11 responsive home-screen widget variants** (including a per-widget reconfigurable **Custom Studio** widget).

- **Zero external servers**, zero analytics, zero third-party SDKs.
- **Native Dashboard & Auto-Closing Passkey Login**: Clean Compose dashboard with zero idle `WebView` overhead; dedicated sign-in modal supports Android **Passkeys / WebAuthn** and auto-closes the instant quotas render (plus optional raw/JSON cookie import in Settings).
- **Hybrid Local Fetch Engine**: Lightweight cookie-authenticated `HttpsURLConnection` fast-path on `Dispatchers.IO`, falling back to a subresource-blocked, event-driven `MutationObserver` `WebView` only when JS hydration is needed, paired with expedited `WorkManager` widget refreshes.
- **Permissions**: `INTERNET` and `ACCESS_NETWORK_STATE` only.
- **SDK**: `minSdk = 26`, `targetSdk = 35`, `compileSdk = 35`.

## Widget Variants (All Responsive to Resize)

1. **Gemini Quota · Adaptive** — Morphs automatically across Mini Pill (2×1) → Stacked Dual (2×2) → Horizontal Side-by-Side Dual (4×1) → Forecast Dashboard (4×2) → Full Dual Forecast (4×3+).
2. **Gemini Quota · Dual** — Side-by-side Session + Weekly inner tile cards, progress bars, and compact reset timers.
3. **Gemini Quota · Compact** — Session-focused gauge with a Weekly badge hint adapting between 2×1, 2×2, and 4×1 horizontal layouts.
4. **Gemini Quota · Forecast** — Run-out ETA, projected remaining at reset, burn rate / daily budget, and rolling 24h warning.
5. **Gemini Quota · Mini Pill** — Ultra-compact `S`/`W` dual-bar pill that adds reset hints when stretched wide.
6. **Gemini Quota · Dual Rings** — Anti-aliased circular donut ring gauges side-by-side for Session & Weekly (morphing into concentric outer/inner rings at 2×1).
7. **Gemini Quota · Sparkline Chart** — Live historical usage curve + dashed reset projection line directly on your home screen.
8. **Gemini Quota · Custom Studio** — Per-instance customizable & reconfigurable widget: choose Bars/Rings/Sparkline/7-Day Bars/Pace-ometer, `% left` vs `% used`, theme (Material You, OLED Black, Translucent Glass, High Contrast), color palette, opacity, corner radius, and tap behavior.
9. **Gemini Quota · 1×1 Micro Badge** — Single-icon `1×1` launcher cell concentric Session + Weekly ring badge showing your bottleneck `%` inside.
10. **Gemini Quota · 7-Day Daily Bars** — 7 vertical daily usage bars (`Mon`–`Sun`) plotted against your dashed `14.3%/day` safe daily budget line.
11. **Gemini Quota · Pace-ometer** — Semicircular speedometer needle showing your live safe buffer (`+XX%`) vs over-pace burn (`-XX%`).

## Building & GitHub Actions CI

- **Android Studio**: Unzip and open `gemini-usage-widget/` with JDK 17 (Gradle `8.10.2` downloads automatically).
- **GitHub Actions**: Pushing to `main`/`master` runs `.github/workflows/android-build.yml` and uploads Debug and Release APKs.
