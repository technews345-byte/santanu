# Raahi updates

This changelog separates the current UI/responsiveness update from capabilities already present in the release baseline. A source version, successful test run and published APK are different states; check [Actions](https://github.com/technews345-byte/santanu/actions) and [Releases](https://github.com/technews345-byte/santanu/releases) for build availability.

## 1.0.4 — Consistent category icons

- Use the Budgets tab's clean outline category symbols across category lists, entry forms, activity and analytics.
- Keep the actual progress rings and colors in Budgets; category displays without a budget use a neutral, static circle.
- Keep saved category icons, colors, transactions, budgets and app identity unchanged.
- Ads come from the new AdMob app: a banner at the end of Home, and an interstitial after saving a transaction, at most once every 3 minutes. App-open ads are removed.
- Daily reminders arrive at the set time: the app may now schedule exact alarms, so Android no longer holds the reminder back for battery saving. The notification icon is the new rounded R.
- 25 December 2026:
  - Holiday greetings: a 9 am notification on festivals, holidays and Sundays, including Assamese festivals, and the same on Home. Moving dates are listed for 2027.
  - Untouched default accounts and categories no longer win over the account's own copies when signing in on a new phone or after a reinstall.
  - Signing in with a different Google account restores the defaults instead of leaving none; defaults left without a change time, which blocked every backup, are repaired on open.
  - Entries kept after deleting an account belong to the next sign-in instead of being cleared.
  - Date ranges compare stored dates as text and currency formatters are reused (about 115 ms to 6 ms for the same totals over 5,000 entries, measured in Node). Backups reload the screens only when something changed; list rows, the navigator and the notification schedule are left alone when nothing changed for them.
  - The build no longer leaves its GitHub token on disk while installing packages. Dependencies updated.
- Security review (10 November 2026), see [SECURITY.md](SECURITY.md):
  - Turning the biometric lock off now needs the fingerprint/face/passcode check itself.
  - While the lock is on, Android keeps Raahi out of screenshots and blanks it in the recent-apps preview, which used to show balances past the lock.
  - Signing out with changes not yet backed up says so first. "Link another method" is removed: Google is the only method, and choosing a second Google account there switched accounts.
  - Build-tool dependencies updated: known advisories drop from 12 (4 high) to 4 moderate, none of them in code that ships in the app.
- Fixes:
  - Receipt photos are copied into the app's own storage when an entry is saved. They used to stay in the cache folder, which Android may empty. Up to 10 photos per entry.
  - Changing a budget between "every month" and "this month only" replaces the old budget instead of leaving it in force.
  - Activity with no entries says "No transactions yet" rather than "No matching transactions".
  - Entry form: the "Date" label fits on one line, "Today" keeps the chosen time, and an invalid sum no longer shows "= NaN".
  - The sign-in screen's entrance animation respects Reduce Motion. Icon-only buttons (close, delete, month arrows, photo buttons) have screen-reader names.
  - Removed unused code left from rewarded ads and earlier sign-in methods.

## 1.0.3 — Launcher icon and startup

- Add padding around the Android adaptive icon so the R remains visible inside launcher masks.
- Size and center the supplied splash artwork using the measured screen dimensions, with a gentle loading animation and reduced-motion support.
- Keep the lock screen behind the splash until loading finishes; keep the real lock and its authentication behavior when enabled.
- Allow a database-loading error to leave the splash and show the retry screen. App identity and data remain unchanged.

## 1.0.2 — Raahi rebrand and UI refinement

- Renamed the app and its visible labels to Raahi, using the supplied R logo and splash artwork. Android package, iOS bundle ID, local database and storage keys remain unchanged; app version code increases to 3.
- Oversized the animated background field to cover the screen as its glow moves and removed the expanded-detail frame. System safe areas continue to protect controls.
- Replaced per-touch measurement and tracking with a native-driven spring and light haptic feedback; budget list rings avoid JS-driven frame updates.
- Removed the appearance and support-ad sections from Settings. Notifications now have a single on/off switch; the stored reminder time, language and other preferences remain intact. Native app-open ads are still part of the app.
- Android installation as an update requires the same signing certificate as the installed build. Physical-device rendering, haptics and frame rates still need verification.

## 1.0.1 — 25 October 2026

**Focus:** retain Spendly's rounded iOS-inspired glass design while reducing unnecessary redraws, making dense activity lists calmer, improving navigation/pickers, and giving clearer interaction feedback.

Android app version is **1.0.1**, version code **2**. The update is based on the Spendly release branch at `bbc74133cad3a200e000f5dc8e1ebb2754565735`. The application ID remains `com.santanu.spendly`. No runtime dependency was added.

### Store subscriptions and repeated calculations

- The app shell and affected screens select the store values/actions they need using shallow comparisons instead of subscribing to the entire financial store.
- Unrelated changes such as a preference update no longer need to invalidate every subscribed screen through a whole-store subscription.
- Dashboard category/account lookup maps are reused for recent activity.
- Dashboard summary calculations and period boundaries are memoized around their actual inputs. Budgets and analytics reuse stable period intervals in the updated paths.
- Existing inactive-tab freezing is retained; it is not a new 1.0.1 feature.

These changes target redundant work. They do not establish a measured frame-rate, battery or startup-time improvement.

### Transaction search and activity feedback

- Search/filter work uses a deferred query so typing can update before the result pass finishes.
- Category/account maps support repeated lookup, category search, category-name sorting and row labels.
- Results show a count and an updating state while the deferred search catches up.
- Existing note/category matching, account scope, combined filters and sort choices are retained.
- Sorting works on a copied array; the source transaction order is not mutated by the display sort.

### Cleaner row surfaces and compact actions

- Repeated row surfaces no longer request live blur.
- Row shadows and decorative reflection/touch-following glow work are reduced or omitted.
- Transaction rows use a simpler press treatment.
- The balance hero and navigation retain the stronger glass/depth treatment.
- Dashboard quick-action cards are more compact, with their minimum content height reduced from 100 to 88 logical pixels.

The change simplifies the dense list experience while preserving the app's rounded visual identity.

### Navigation labels and accessibility

- The illustrated glass tab bar displays readable 12-pixel labels.
- Main visible labels are Home, Activity, Budgets, Analytics and Settings.
- Activity retains Transactions as its accessibility name.
- Tab controls expose a selected accessibility state.
- Long-press navigation events are preserved; a prevented tab press does not navigate.
- Updated controls provide additional meaningful labels and state information.

### Scrollable picker sheets

- Picker content is scrollable within a height constrained by the current window and safe-area inset.
- Done is kept outside the scrolling body so the close action remains reachable with long lists.
- The sheet's content padding accounts for the bottom safe area.
- Closing animations are stopped when the sheet reopens, preventing a stale close callback from hiding the reopened sheet.
- Sheet/close controls expose additional accessibility semantics.

### Motion and hidden quick actions

- The updated tab bar, segmented controls, quick actions and glass pressables consult the shared Reduce Motion preference.
- Main stack/tab transition settings adjust to reduced motion.
- Hidden quick actions do not receive touches and are hidden from screen-reader navigation.
- The add control reports its expanded/collapsed state.
- Animation cleanup prevents obsolete animations from continuing in updated components.

Modal presentations and components with independent animation logic still require an app-wide device accessibility audit. This update does not claim complete Reduce Motion coverage everywhere.

### Save feedback

- The transaction form displays Saving… and a spinner during persistence.
- The shared button/pressable can expose busy and disabled semantics.
- The existing rapid-submit guard is retained.
- Native success/error haptics complement the existing confirmation/error behavior.
- Selected categories are highlighted more clearly.

### Android packaging and build workflow

- Version values are synchronized in `app.json`, `package.json` and the lockfile's app metadata.
- The dedicated update branch is `codex/spendly-ui-20261025`.
- GitHub Actions runs type checking and both standard test suites before native generation/build.
- The workflow produces an ARM64 APK, matching source ZIP and checksum.
- A separate `spendly-ui-v1.0.1` prerelease tag is used for these outputs.
- Existing Firebase and signing-secret configuration is reused; missing/invalid signing material follows the existing debug-key fallback with a warning.

The local APK supplied before GitHub access was restored contains a fresh Hermes bundle and retains the published APK's native runtime. Its certificate, app ID, version, alignment, Firebase config and Hermes compatibility were checked; 33 exported assets and 1,243 unchanged native/resource entries were compared. A fresh native GitHub APK is only available after its workflow completes successfully. See [build notes](docs/UI-UPDATE-1.0.1.md).

### Documentation

- Expanded the README with the app overview, existing features, five-tab screen map, visual design, platform differences, cloud setup, signing, build instructions, tests and source layout.
- Added [Features and UI](docs/FEATURES-AND-UI.md) for detailed workflows, design tokens, data behavior and feature-to-source links.
- Added this detailed changelog and retained the 1.0.1 technical/build notes.
- Corrected the previous blanket Expo Go compatibility guidance and documented native-build requirements.
- Clarified that receipt files remain local, investment entries are recorded cash movements, budget totals cover planned categories, and biometric locking is separate from database encryption.

### Validation and remaining checks

| Check | Recorded result |
| --- | --- |
| TypeScript | Passed locally and in the initial GitHub build's validation step |
| Regression tests | 15 passed |
| UI interaction tests | 5 passed |
| Runtime dependency additions | None |
| Local manual-update patch | Applied cleanly to the verified baseline |
| Local APK signature/version/alignment | Verified |
| Full local native Gradle build | Failed during `minifyReleaseWithR8` provider configuration |
| Fresh GitHub native build | Check the workflow run for current status and outputs |
| Physical-device UI/install/performance | Not performed during this update |

The standard tests do not replace Firestore emulator tests, native installation testing, visual review, larger-font/Reduce Motion review, notification delivery testing or real receipt/haptic checks. These are separate validation tasks.

## Capabilities already present before 1.0.1

The baseline already included the offline SQLite ledger, expense/income/investment/transfer records, custom accounts/categories, recurring transactions, monthly budgets, charts and spending comparisons, Smart Tip, receipt OCR, Excel/PDF export, optional Google/Firebase sync, biometric locking, local reminders, light/dark themes and advertising integration. They are documented here as existing features rather than presented as newly added in this update.

The UI pass does not introduce a new database schema, authentication mechanism, sync protocol or financial calculation model. Read [README.md](README.md) for the complete app overview and [SECURITY.md](SECURITY.md) for the existing security configuration and distribution considerations.
