# PriceRaahi

**Shop Smart. Track Prices. Save More.**

An Indian shopping price tracker for Android: a movable ₹ bubble over shopping apps, verified price history, deal checks, target-price alerts and cross-store comparison. It only ever shows **verified** prices. If it has none, it says "Price unavailable" and why.

| Folder | What |
|---|---|
| `android/` | Android app: Kotlin, Jetpack Compose, Material 3, MVVM, Room, WorkManager, Retrofit |
| `backend/` | Price server: FastAPI, PostgreSQL, Redis, scheduled worker, Firebase Cloud Messaging |
| `docs/API.md` | REST API reference |
| `PRIVACY.md` | Privacy policy |
| `../.github/workflows/priceraahi-apk.yml` | CI: build, verify, test on Android 12–16 emulators, test backend, publish APK |

## Where prices come from

PriceRaahi never scrapes stores, bypasses logins, CAPTCHAs or anti-bot protection, or invents prices.

| Store | Automatic price source | Without it |
|---|---|---|
| Amazon India | Amazon Product Advertising API 5.0 (your Associates keys, on the server) | Screen reading / manual |
| Flipkart | Flipkart Affiliate API (your affiliate ID + token, on the server) | Screen reading / manual |
| Myntra, Meesho, AJIO, Tata CLiQ, Nykaa, Croma, Reliance Digital, Vijay Sales | None available: these stores don't offer a public price API | Screen reading / manual |

- **Screen reading:** tap the bubble on a product page. PriceRaahi reads the price shown, keeping selling price and MRP separate and ignoring EMI, coupon, bank and exchange offers. You confirm it before it is saved.
- **Manual:** type the price you see.
- **History** starts from the first verified price. Earlier prices are never filled in.
- **Comparison** searches other stores through their authorised APIs. It only matches the same brand, model and variant (storage, RAM, colour, size).

Adding a store: add it to `android/.../core/Store.kt` and `backend/app/stores.py`, and if it has an authorised API, write a `StoreProvider` in `backend/app/providers/`.

## Install the app

Download the latest `PriceRaahi.apk` from the repository's Releases (tags `priceraahi-v1.1.*`), open it on the phone and allow installing from that source. Then, in the app:

1. **Enable bubble** and allow "Display over other apps".
2. Optional: turn on **PriceRaahi price reader** in Accessibility. The bubble then appears only in shopping apps and can read the product page when you tap it.
3. Optional: **Profile → Price server**, to get automatic Amazon/Flipkart prices, 3-hourly checks and comparison.

## Run the price server

```bash
cd backend
cp .env.example .env            # set SECRET_KEY, ADMIN_TOKEN, and the store API keys you have
docker compose up --build       # API on :8000, worker, PostgreSQL, Redis
```

Any Docker host works (Railway, Render, Fly.io, Cloud Run, a VPS). Put HTTPS in front. The `Dockerfile` runs `alembic upgrade head` on start.

Credentials you need (none are in the code; all come from environment variables):

| Variable | Where to get it |
|---|---|
| `AMAZON_ACCESS_KEY`, `AMAZON_SECRET_KEY`, `AMAZON_PARTNER_TAG` | Amazon Associates India → Product Advertising API. Amazon grants and keeps API access based on account activity; check Associates Central for the current API version and rules. |
| `FLIPKART_AFFILIATE_ID`, `FLIPKART_AFFILIATE_TOKEN` | affiliate.flipkart.com, after approval |
| `FCM_CREDENTIALS_FILE` | Firebase console → service account (optional push) |

Admin monitoring: `GET /admin` or `/admin/health` with header `X-Admin-Token`.

## Build and test

```bash
# Android (JDK 17, Android SDK 35)
cd android && ./gradlew testDebugUnitTest assembleDebug     # APK: app/build/outputs/apk/debug/app-debug.apk
./gradlew connectedDebugAndroidTest                         # with a device or emulator attached

# Backend (Python 3.12)
cd backend && pip install -r requirements-dev.txt && python -m pytest -q
```

CI runs all of this on every push. The APK is published only if every stage passes:
1. Unit tests and the build.
2. APK checks: file present and non-empty, `apksigner` signature, package name `com.priceraahi.app`.
3. Backend tests on PostgreSQL + Redis and on SQLite, plus migrations up, down and up.
4. On Android 12, 13, 14 and 15 emulators (16 is tried, non-blocking): install, launch, then the instrumented tests (dashboard, bubble with overlay permission, position saving, tracking, history, alerts, duplicate prevention).

A signed release APK is built when the `PRICERAAHI_KEYSTORE_*` secrets are set.

## Status

| Area | Status |
|---|---|
| Android app, UI, navigation, local history, analytics, deal checks, alerts, quiet hours | Done, tested on emulators |
| Floating bubble (overlay, drag, saved position, foreground service) | Done, tested on emulators |
| Screen reading via accessibility | Done. Parser unit-tested; live readings depend on each store app's screen layout, which they change without notice. Not yet tested inside the real store apps. |
| Share-to-track, manual URL, short links | Done (short links resolve through the server) |
| Backend API, database, migrations, worker, alert engine, comparison matching | Done, tested on PostgreSQL + Redis |
| Amazon and Flipkart providers | Implemented against the documented APIs and tested with mocked responses. **Not yet run against the live APIs: that needs your credentials.** |
| Push notifications | Server side implemented (FCM, optional). The app currently alerts through its own 3-hourly check; adding the Firebase SDK needs your Firebase project's `google-services.json`. |
| Myntra, Meesho, AJIO, Tata CLiQ, Nykaa, Croma, Reliance Digital, Vijay Sales automatic prices | Not possible without an authorised API from those stores. Screen reading and manual entry work. |
