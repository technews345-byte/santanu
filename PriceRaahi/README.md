# PriceRaahi — Android shopping price tracker

A native Android starter app with a premium dark-glass interface, draggable floating assistant, share-to-track flow, best-effort accessibility URL discovery for selected shopping apps, and local price-history storage.

## Features in this source
- Android app (Kotlin + Jetpack Compose), dark premium glass UI.
- Draggable floating ₹ bubble displayed over other apps (Android overlay permission required).
- Share a product URL from a shopping app into PriceRaahi (Android Sharesheet).
- Optional AccessibilityService URL detection for Amazon, Flipkart, Myntra, Meesho and AJIO. Detection is best-effort: many shopping apps do not expose product URLs through accessibility nodes.
- Local price-point history, lowest/highest recorded values, timestamped records.
- Supports store recognition for Amazon India, Flipkart, Myntra, Meesho, AJIO, Tata CLiQ, Nykaa, Croma and Reliance Digital.
- GitHub Actions workflow builds a debug APK and publishes it as a workflow artifact.

## Important data/API limitation
This project does **not** scrape shopping apps or claim access to their private price feeds. Store recognition is not the same as live price retrieval. Reliable automatic price checks and cross-store comparisons require approved affiliate/product APIs, merchant feeds, or a backend provider with permission to use the data. Historical prices start only when verified price observations are collected; the app never fabricates past prices. Add provider adapters on the backend before enabling automated live-price claims or price alerts.

## Build
Requirements: Android Studio or JDK 17 + Android SDK platform 35 + Gradle 8.9.

```bash
gradle assembleDebug
```
APK output: `app/build/outputs/apk/debug/app-debug.apk`.

In this repository, GitHub Actions builds it automatically: **Actions → PriceRaahi APK** (`.github/workflows/priceraahi-apk.yml`). Download the `PriceRaahi-apk-N` artifact from the run, or press **Run workflow** to publish a GitHub Release with a direct `PriceRaahi.apk` link.

## Install and permissions
1. Install the APK.
2. Open PriceRaahi and allow **Display over other apps** to use the floating bubble.
3. Optionally enable **PriceRaahi** under Android Accessibility settings for best-effort shopping-page detection.
4. Use Share → PriceRaahi from a product page for the most reliable product-link capture.

Accessibility access is powerful. This implementation only inspects text nodes in the explicitly listed shopping apps for URL-shaped text; it does not click, type, purchase, or read passwords/payment forms. Users can disable the service at any time in Android Settings.

## Project layout
- `app/src/main/java/com/priceraahi/app/MainActivity.kt` — app UI and share flow
- `data/` — store recognition and local price history
- `overlay/` — floating bubble and accessibility URL detection
- `../.github/workflows/priceraahi-apk.yml` — cloud APK build
