# Local Gemini Usage Widget (Android)

A minimal, 100% local Android app (Kotlin + Jetpack Compose + Jetpack Glance) that monitors your consumer Gemini **Session** (`Current usage`) and **Weekly** (`Weekly limit`) quotas at `https://gemini.google.com/usage` directly on-device, computes on-device burn-rate and Bayesian run-out forecasts (ported from `remtromol/ai-usage-kde-widget`), and provides **5 responsive home-screen widget variants**.

- **Zero external servers**, zero analytics, zero third-party SDKs.
- **Permissions**: `INTERNET` and `ACCESS_NETWORK_STATE` only.
- **SDK**: `minSdk = 26`, `targetSdk = 35`, `compileSdk = 35`.

## Widget Variants (All Responsive to Resize)

1. **Gemini Quota · Adaptive** — Morphs automatically across Mini Pill (2×1) → Stacked Dual (2×2) → Wide Dual (4×1) → Forecast Dashboard (4×2) → Full Dual Forecast (4×3+).
2. **Gemini Quota · Dual** — Session + Weekly remaining percentages, progress bars, and reset timers across all sizes.
3. **Gemini Quota · Compact** — Session-focused gauge adapting between 2×1, 2×2, and 4×1 horizontal layouts.
4. **Gemini Quota · Forecast** — Run-out ETA, projected remaining at reset, burn rate / daily budget, and rolling 24h warning.
5. **Gemini Quota · Mini Pill** — Ultra-compact `S`/`W` dual-bar pill that adds reset hints when stretched wide.

## Building & GitHub Actions CI

- **Android Studio**: Unzip and open `gemini-usage-widget/` with JDK 17 (Gradle `8.10.2` downloads automatically).
- **GitHub Actions**: Pushing to `main`/`master` runs `.github/workflows/android-build.yml` and uploads Debug and Release APKs.
