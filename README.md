<p align="center"><img src="assets/raahi-icon.png" width="96" alt="Raahi app mark"></p>

# Raahi (formerly Spendly)

**Track. Plan. Save. Live Better.**

Raahi is a personal expense and budget manager developed by **Santanu Bordoloi**. It brings a local-first financial ledger, monthly budgeting, spending analytics and receipt capture into a rounded, iOS-inspired glass interface.

Records are saved in local SQLite. Optional Google sign-in and Cloud Firestore synchronization can connect a configured build to the user's cloud account. The current user-facing currency is **Indian Rupees (INR / ₹)**.

| Project detail | Value |
| --- | --- |
| Version | 1.0.4; Android version code 5 |
| Android application ID | `com.santanu.spendly` |
| Source platforms | Android, iOS and web, with different native capabilities |
| Application stack | Expo SDK 57, React Native 0.86.3, React 19.2.3, TypeScript and Zustand |
| Local data | SQLite financial records; AsyncStorage preferences |
| Optional cloud | Firebase Authentication and Cloud Firestore |
| License | [MIT](LICENSE) |

The Raahi name and R logo replace Spendly branding. The Android launcher mark is padded to fit rounded masks, and the centered opening screen has a gentle loading animation. Existing app identity and local data keys are retained for compatible updates.

Read the [complete feature and UI guide](docs/FEATURES-AND-UI.md), [detailed latest updates](CHANGELOG.md), [1.0.1 build notes](docs/UI-UPDATE-1.0.1.md) and [security guidance](SECURITY.md).

## Brand and latest updates

Raahi's sculpted white **R** has cyan and violet highlights on a blue-purple background. The centered opening screen displays the name and tagline, with a spring entrance and loading dots; the Android adaptive icon has extra space around the R so it fits rounded launcher masks.

Version **1.0.4** brings the Budgets tab's clean outline category icons to category lists, transaction entry, activity and analytics while preserving saved icons, colors and budget progress. Version **1.0.3** centers the splash, prevents the lock screen showing through during loading, and preserves biometric authentication when enabled. Version **1.0.2** introduced the Raahi name, full-edge blue background, simpler touch feedback, cleaner Activity card corners, and a single Notifications switch. See [CHANGELOG.md](CHANGELOG.md) for the full history.

## What's new and fixed — 25 December 2026

**New**
- **Holiday greetings.** A 9 am notification says what day it is: "It's Magh Bihu", "It's Christmas", "It's Sunday". Assamese festivals and observances are included (Uruka, Magh, Bohag and Kati Bihu, Me-Dam-Me-Phi, Ali-Aye-Ligang, Lachit Divas, Asom Divas and more).
- **The same on Home.** "Happy Magh Bihu" appears under the greeting on the day, in larger text. On other days the line names the next festival within a month.

**Data safety**
- **New phone or reinstall.** Signing in no longer replaces your backed-up Cash and Bank accounts and default categories with blank ones, or brings back defaults you deleted.
- **Changing Google account.** The new account starts with the default accounts and categories. It used to start with none, and its backups then failed.
- **After deleting your account,** entries kept on the phone stay when you sign in again.

**Smoother**
- Totals and date groups are worked out about 20 times faster with a large history (measured on a computer with 5,000 entries).
- A backup no longer reloads every screen, and lists redraw only the rows that changed.

Festival dates that move each year are included for 2027. The Eid dates depend on the moon and can shift by a day.

## What's fixed — 10 November 2026

A full review of security, code and UI in the current 1.0.4 build. Details are in [SECURITY.md](SECURITY.md) and [CHANGELOG.md](CHANGELOG.md).

**Security**
- **App lock can't be switched off freely.** Turning the biometric lock off in Settings now needs your fingerprint, face or passcode.
- **Nothing shows past the lock.** While the lock is on, Raahi is blank in Android's recent-apps preview and can't be screenshotted or screen-recorded. Before, the preview showed your balance.
- **No accidental account switch.** "Link another method" is removed. Google is the only sign-in method, and choosing a second Google account there replaced the data on the phone.
- **Sign-out warning.** If some changes are not backed up yet, the sign-out prompt says how many.
- **Safer build tools.** Known advisories in build-time dependencies dropped from 12 (4 high) to 4 moderate. None are in code that ships in the app.

**Bugs**
- **Receipt photos are kept.** They are copied into the app's own storage when an entry is saved, up to 10 per entry. They used to sit in the cache folder, which Android can empty.
- **Budgets.** Switching a budget between "every month" and "this month only" replaces the old budget instead of leaving it active.
- **Daily reminders arrive on time,** with the new R logo as the notification icon.
- **Activity.** An empty ledger says "No transactions yet" instead of "No matching transactions".
- **Entry form.** The "Date" label fits on one line, "Today" keeps the time you chose, and an invalid sum no longer shows "= NaN".
- **Accessibility.** The sign-in animation respects Reduce Motion, and icon-only buttons (close, delete, month arrows, photo buttons) have screen-reader names.
- **Cleanup.** Removed unused code left from rewarded ads and earlier sign-in methods.

**Still open:** release builds are signed with the public debug key until a valid signing key is added to the repository secrets, and `firestore.rules` must be published in the Firebase Console.

## Main features

### Home and spending overview

- Switch between All Accounts and a selected account.
- View total balance and hide monetary figures with the visibility control.
- Select day, week, month or year for income, expense, investment and net summaries.
- Open Add Expense, Add Income, Budgets or Scan Receipt from compact quick-action cards.
- Compare cumulative monthly spending with last month and inspect today's / this week's totals.
- See remaining planned budget, recent transactions grouped by date, and a dismissible Smart Tip when a category's spending changes sufficiently from last month.

### Transactions and activity history

Record **expenses, income, investments and transfers**. The entry form includes an arithmetic keypad, category, source account, destination account for transfers, date/time, notes, receipt images and repeat settings. Saved transactions can be edited or deleted.

The Activity ledger provides All / Daily / Weekly / Monthly / Yearly intervals, search across notes and category names, combined type/category/account filters, date and amount ordering, and category-name sorting. Swipe to edit/delete; long-press to select multiple entries for deletion or recategorization. Search uses deferred filtering, and saving has an in-progress state and submission guard.

Balances are derived from opening balances and transactions. A transfer moves money between accounts without changing their combined total. Investments are separate from expenses but reduce the source account's balance. Period net is **income − expenses − investments**. Investment entries track recorded cash movements, not live market valuations.

### Budgets and analytics

Set per-category monthly expense caps, either recurring or for a particular month. Browse months and compare planned, spent and remaining figures, including a daily allowance derived from remaining budget. Progress changes to a warning treatment at 85% and an exhausted/over-budget treatment at 100%. Unbudgeted categories are not charged against the planned-budget total.

Analytics has week, month and year views, previous/next navigation, separate expense/income/investment breakdowns, a donut chart, ranked categories with percentages, category histories, and a six-month income-versus-expense chart.

### On-device receipt scanning

Take a receipt photo or select one from the gallery, crop or rotate it, and extract text locally. The parser attempts to find the paid total, date, merchant and a suitable expense category. It opens an editable expense form with the image attached. Review the values before saving.

Native OCR uses ML Kit on Android and Vision on iOS through `expo-text-extractor`. Web OCR is unavailable. Receipt image files remain local; the project does not implement cross-device image-file uploads. OCR interpretation can be inaccurate.

### Accounts, categories and repeats

Create manual ledgers for Cash, Checking, Savings, Credit Card, Wallet or Bank, with an opening balance, color and icon. Customize expense, income and investment categories; archive a category while retaining historical references.

Repeat transactions daily, weekly, monthly or yearly. Due entries are generated during store hydration, with catch-up processing and month-end handling. Account types and repeat settings do not connect to banks, initiate payments or execute investments.

### Reminders, exports and settings

| Feature | Behavior |
| --- | --- |
| Daily reminder | Native local notification controlled by one on/off switch; default 20:30 device-local time; today's reminder is omitted after an entry has been recorded |
| Reminder preferences | Previously stored time and language preferences remain in use; their detailed controls are hidden |
| Save confirmations | In-app save feedback follows the existing saved preference |
| Excel export | `.xlsx` transaction rows: date, type, category, source account, destination account, amount, currency and note |
| PDF report | Formatted summaries and a detailed table capped at the 500 most recent entries; Excel exports the complete row set |
| Appearance | Dark blue theme only |
| Biometric lock | Supported device authentication, with re-locking when the app backgrounds; while it is on, Android keeps the app out of screenshots and the recent-apps preview, and turning it off needs the same check |
| Google account | Optional sign-in, sync status, pending changes, last sync time, retry, export, sign out and account deletion |
| Advertising | A banner at the end of Home, and an interstitial after saving a transaction (at most once every 3 minutes) |

Notifications need permission and depend on OS scheduling. Cloud, ads and native features depend on build configuration, network or hardware as appropriate. See the [feature guide](docs/FEATURES-AND-UI.md) for detailed workflows and limits.

## UI and visual design

Raahi uses a dark blue gradient, rounded glass cards, a floating navigation capsule, pill controls, edge lighting, cyan/violet glows and semantic financial colors. The strongest depth is reserved for important surfaces such as the balance card and navigation. Transaction rows use simpler surfaces with no live row blur or decorative reflection sweep.

| Element | Design |
| --- | --- |
| Five tabs | Home, Activity, Budgets, Analytics and Settings |
| Typography | Native system text on iOS and Inter on Android/web |
| Radius tokens | 12, 16, 22 and 30 logical pixels, plus fully rounded pills |
| Spacing tokens | Shared 4–40 logical-pixel scale |
| Color roles | Distinct income, expense, transfer, investment, warning and danger colors |
| Picker sheets | Height-limited scrolling body and a Done control outside the scrolling content |
| Feedback | Press states, selected categories/tabs, saving spinner and busy/disabled semantics, alerts and native haptics where supported |
| Motion | Shared spring/press behavior and Reduce Motion handling in the updated navigation and controls |

Blur is platform-aware: important surfaces use supported native blur where available, with tinted/opaque treatments elsewhere. The navigation uses a floating glass surface. The appearance is iOS-inspired and implemented with React Native components; it is not an Apple-provided Liquid Glass component set.

The 1.0.1 update reduced unnecessary redraws and deferred search filtering. Later updates add the Raahi branding, full-edge backgrounds, simpler touch feedback and a centered animated splash. Physical-device frame-rate gains have not been measured. The [UI guide](docs/FEATURES-AND-UI.md#visual-system) describes the design in more detail.

## Platform and data considerations

| Capability | Android / iOS native builds | Web |
| --- | --- | --- |
| Ledger, budgets, charts | Implemented | Source available; verify browser storage support |
| SQLite | Native Expo SQLite | WASM, requiring cross-origin isolation and SharedArrayBuffer |
| Receipt OCR | Compatible native module required | Unavailable |
| Daily reminders | Notification permission and OS scheduling required | Unavailable in this implementation |
| Biometric lock | Supported, enrolled device authentication required | No equivalent native biometric flow |
| AdMob | Compatible configured native module required | Disabled |
| Cloud | Firebase and platform OAuth setup required | Firebase, authorized domains and web OAuth setup required |
| Export/share | Platform APIs | Verify in the intended browser; native parity is not claimed |

Biometric locking protects access to the app. Native authentication sessions use SecureStore. The ledger database is **not configured with SQLCipher encryption**, and these protections do not imply end-to-end encryption of cloud data. Firestore rules restrict records by user. Read [SECURITY.md](SECURITY.md) before distributing or changing authentication/sync behavior.

## Get started

The Raahi source is on the app branch in this repository:

```bash
git clone --branch claude/expense-budget-app-vdww3s https://github.com/technews345-byte/santanu.git
cd santanu
npm ci --legacy-peer-deps
```

The workflow uses **Node 24** and **Java 17**. Native Android builds also require the Android SDK and the SDK/NDK versions selected by Expo prebuild.

```bash
npm start
npm run web
npm run android
```

`npm run android` builds the native application through Expo. Use a native build for complete feature verification: this dependency set includes custom native capabilities, particularly OCR and AdMob, so Expo Go is not a complete compatibility target.

For web, the development middleware supplies COOP/COEP headers. A production host must also provide the cross-origin-isolation headers required by the SQLite WASM implementation.

### Optional cloud configuration

`app.config.js` reads `FIREBASE_API_KEY` from the build environment. Firebase project values and Google OAuth client IDs are read from `app.json`. Configure Firebase Authentication, Firestore/rules, platform OAuth clients, Android signing-certificate fingerprints and web authorized domains as appropriate. Supply the iOS OAuth client ID to enable iOS Google sign-in.

Without a complete cloud configuration, users can continue as guests and save records on the device. Keep private signing material and account credentials out of source control. Deployment of `firestore.rules` and emulator-based rules tests are separate setup work.

### Android APK

```bash
npm run typecheck
npm test
npm run test:ui
npx expo prebuild --platform android --no-install
cd android
./gradlew assembleRelease --no-daemon -PreactNativeArchitectures=arm64-v8a
```

The APK normally appears in `android/app/build/outputs/apk/release/`. The supplied workflow targets ARM64; other architectures require an appropriate build.

The [Raahi preview workflow](.github/workflows/raahi-preview-apk.yml) validates the source, builds a 1.0.4 APK, and packages it with matching source and a checksum for the designated preview pull request. It uses the public debug key; it does not publish a production release. The older [Android workflow](.github/workflows/build-apk.yml) targets the historical Spendly 1.0.1 release. Check [Actions](https://github.com/technews345-byte/santanu/actions) and [Releases](https://github.com/technews345-byte/santanu/releases) for actual availability.

| GitHub Actions secret | Purpose |
| --- | --- |
| `FIREBASE_API_KEY` | Firebase connection in the generated app config |
| `ANDROID_KEYSTORE_BASE64` | Encoded private signing keystore |
| `ANDROID_KEYSTORE_PASSWORD` | Keystore password |
| `ANDROID_KEY_ALIAS` | Signing-key alias |
| `ANDROID_KEY_PASSWORD` | Signing-key password |

The existing workflow falls back to the public debug key, with a warning, if private signing is absent or invalid. Check the signing result before distribution. An installed Android app requires a matching signing certificate for an in-place update; preserve the signing key across releases. Protect or export records before making installation changes.

`eas.json` also defines development, preview APK and production build profiles for an appropriately configured Expo/EAS account. These are alternative build configurations, not proof of a successful build.

## Tests

| Command | Coverage |
| --- | --- |
| `npm run typecheck` | TypeScript checks |
| `npm test` | 24 regression tests: calculations, persistence, recurrence, sync races, restoring on a new phone, account changes, session storage, exports, startup/re-locking, the lock switch, receipt photo storage, holidays and notification scheduling |
| `npm run test:ui` | 11 interaction tests: ledger behavior, swipe actions, navigation, reduced motion, sheets, notifications, press feedback and splash startup |
| `npm run test:rules` | Firestore rules suite; requires the appropriate emulator setup |

The preview workflow runs type checking and the regression/UI tests. Native installation, visual layout, larger font sizes, scrolling frame rates, notifications, OCR accuracy and haptics need separate device testing.

## Project layout

| Path | Responsibility |
| --- | --- |
| `App.tsx` | Startup, fonts, hydration, lock lifecycle, notifications and ads |
| `src/screens/` | Main screens and forms |
| `src/components/` | Charts, keypad, sheets, pickers and reusable controls |
| `src/components/glass/` | Glass surfaces, feedback, navigation and backgrounds |
| `src/theme/` | Themes, type, colors, spacing and motion |
| `src/store/` | Financial, authentication/sync and reminder state |
| `src/db/` | SQLite schema/repositories, recurring records and sync metadata |
| `src/sync/` | Merge planning, scheduling, remote adapter and sync engine |
| `src/services/` | Auth, OAuth, OCR, notifications, cloud config and ads |
| `src/utils/` | Finance/date math, receipt parsing, insights and exports |
| `src/security/` | Record-validation boundaries |
| `tests/` | Regression, UI and Firestore rules tests |
| `plugins/` | Expo native configuration plugins |
| `docs/` | Feature/UI guide, update/build notes and project web files |

For a screen-by-screen explanation, interaction details and source references, read [Features and UI](docs/FEATURES-AND-UI.md). For the current update, read [CHANGELOG.md](CHANGELOG.md).
