# Daycap

A calm, native Android app that enforces per-app daily limits and quiet-hour schedules with an immediate full-screen block. Built for personal use on any Android device, with no account, no Accessibility permission, and no root or Device Owner requirements. Network is used only to check GitHub for updates — no analytics, no ads.

**Download:** [Daycap v0.2.1 APK](https://github.com/GREEDnim/daycap/releases/tag/v0.2.1) · [All releases](https://github.com/GREEDnim/daycap/releases)

| Today | Insights |
|---|---|
| ![Today](docs/screenshots/today.png) | ![Insights](docs/screenshots/insights.png) |
| **Onboarding** | **Normal block** |
| ![Onboarding](docs/screenshots/onboarding-welcome.png) | ![Block overlay](docs/screenshots/block-overlay.png) |
| **Strict block screen** | **Settings** |
| ![Strict block screen](docs/screenshots/block-strict.png) | ![Settings](docs/screenshots/settings.png) |

More captures: [`docs/screenshots/`](docs/screenshots) — including [Settings: test & export](docs/screenshots/settings-data.png).

## Features

- **Daily limits** — per-app minute budget, reset at local midnight. Rule cards show minutes **remaining** (and minutes over when exceeded). New rules start counting from now by default, so earlier usage today is ignored until midnight; toggle the switch in the rule editor to count today's full usage instead.
- **Quiet hours** — 15-minute steps, day selector, overnight windows; schedules are never bypassed by a pass.
- **Instant block** — normal mode opens a full-screen block over the app (its own task, excluded from Recents). Leaving via Home/Recents works normally, and reopening the app blocks again every time. Go home and Use 5-minute pass live on the block screen. A foreground service checks the foreground app about once a second only while the screen is on and unlocked, with one ongoing notification.
- **Emergency pass** — one 5-minute extension per day across all apps (daily limits only); the rule card shows a live `PASS m:ss` countdown while it is active.
- **Strict mode** — optional 4–6 digit PIN, native `BlockActivity` hard block, pass hidden and cleared, optional auto-return Home; rule changes require the PIN.
- **Today** — protection state first, then time tracked with the 24-cell day matrix, compact stats, and a concise limits summary that opens the Limits tab.
- **Insights** — 1/7/30-day toggle, daily screen-time chart with tap-for-day details, a fixed 30-day streak grid, and a searchable/filterable app breakdown (one app detail screen per app). System surfaces Daycap cannot block (launcher, System UI, Settings, dialer, installers) are excluded from tracked totals and breakdowns; raw usage is still recorded and enforced.
- **Onboarding wizard** — Welcome → Usage access → Display over other apps → Optional permissions → Start, with live permission status and required steps gating Continue.
- **App picker** — searchable list of every launchable, blockable app (system UI, Settings, dialer, launcher and Daycap itself are excluded).
- **Signal Dot design** — dark/light themes, custom fonts, rectilinear shapes, a 24-cell time matrix signature, a Matrix Lock adaptive icon with monochrome layer, and an animated system splash screen.
- **Private** — the only network use is the optional update check (below); no analytics, no ads, no account, and everything else is stored on-device.
- **Shortcuts & export** — long-press Daycap for **Today** / **Add rule**; Settings can export rules, schedules, snapshots, and 60 days of cached usage as local JSON via the system file picker.
- **Updates** — Settings → Updates checks GitHub Releases for a newer APK; download it on tap, then install it from the same screen (Android still asks you to confirm the install). No silent downloads.

## Permissions

| Permission | Required? | Why | Where |
|---|---|---|---|
| **Usage access** (`PACKAGE_USAGE_STATS`) | Yes | Counts screen time and history, and lets the monitor see which app is in front (about once a second while the screen is on and unlocked). | Settings → Special app access → Usage access → Daycap |
| **Display over other apps** (`SYSTEM_ALERT_WINDOW`) | Yes | Shows the block screen over the app that hit a limit or quiet hours, and lets the service launch the strict block screen and Home. | Settings → Special app access → Display over other apps → Daycap |
| **Notifications** | Optional | Shows the ongoing protection notification while the blocking service runs. | Settings → Apps → Daycap → Notifications |
| **Battery unrestricted** | Optional | Keeps the system from pausing the foreground polling service. | Settings → Battery → Battery optimization → Daycap |
| **Network** (`INTERNET`) | Updates only | Queries the public GitHub Releases API to see whether a newer APK exists. No telemetry. | — |
| **Install unknown apps** (`REQUEST_INSTALL_PACKAGES`) | To apply updates | Launched only when you tap "Install update" in Settings → Updates. | Settings → Apps → Daycap → Install unknown apps |

The in-app setup wizard walks through these on first launch; after that, Settings lists every permission and opens its system settings page when tapped. Daycap does **not** request Accessibility, so UPI/banking apps that reject accessibility services do not flag it.

## Build & install

Requirements: JDK 17+ (JDK 21 used locally) and the Android SDK with platform 36 and build-tools 36. Point `local.properties` at your SDK:

```properties
sdk.dir=/path/to/Android/sdk
```

```bash
# Debug APK
./gradlew assembleDebug

# Install on a connected Android device
adb install -r app/build/outputs/apk/debug/app-debug.apk

# Release APK (unsigned by default; sign before distributing)
./gradlew assembleRelease

# Unit tests and Android lint
./gradlew testDebugUnitTest lintDebug
```

Prebuilt APKs are attached to [GitHub Releases](https://github.com/GREEDnim/daycap/releases). The v0.2.1 APK is a release build signed with the Android debug keystore so it installs over existing debug/sideload builds.

104 JVM unit tests cover rule evaluation, schedules, boundary timers, streaks, fresh-start usage baselines, overlay accounting, foreground-event filtering, active-enforcement detection, usage filtering, formatting, and PIN hashing; lint reports no issues.

## How it works

```text
Foreground monitor service (UsageStats poll ~1s while screen on/unlocked)
  → foreground package (IME / SystemUI / own overlay filtered)
  → SessionTracker updates live usage
  → RuleEngine.evaluate(package, usage, now, activePass)
      Allow        → no block
      BlockLimit / BlockSchedule
                   → normal: launch full-screen BlockActivity
                   → strict: launch BlockActivity (or auto-Home)
  → arm one exact Handler timer for the next boundary:
      remaining allowance, schedule start/end, midnight, or pass expiry
```

- **One foreground service, no Accessibility.** A `specialUse` foreground service polls `UsageStatsManager` once per second only while the screen is interactive and unlocked; it stops on screen off/Doze and pauses entirely when no rule has an active daily limit or enabled quiet-hours schedule. One silent ongoing notification stays while the service is connected. Exact one-shot timers still handle limits, schedules, midnight, and pass expiry. No wake locks.
- **Live usage** — `UsageStatsManager` provides the baseline; locally tracked foreground sessions from the poller make limit enforcement accurate despite UsageStats write lag. Only overlay time that actually overlaps the blocked app's foreground is subtracted from usage; with auto-Home the overlay sits above the launcher, so it no longer erodes the blocked app's counted usage.
- **Normal mode block** — a full-screen `BlockActivity` (inflated once from `view_block_overlay.xml`) is shown over the blocked app. **Go home** returns Home; **Use 5-min pass** grants the pass and relaunches the app. Pressing Home/Recents just hides the block screen (Recents stays usable); reopening the app blocks again. A pass never bypasses quiet hours.
- **Strict mode block** — `BlockActivity` is a native XML full-screen activity in its own excluded task; Back and **Go home** return Home. Enabling strict mode clears active passes; changing rules requires the PIN. Optional **Auto-return Home** calls Home immediately instead of showing the block screen.
- **Persistence** — Room over SQLite (`profiles`, `rules`, `schedules`, `usage_daily`, `overlay_intervals`, `daily_limit_snapshots`, `emergency_passes`) and DataStore Preferences (settings + PBKDF2 PIN hash). The only network use is the update check against GitHub Releases.
- **Design** — Signal Dot system: near-black / off-white surfaces with one signal red reserved for over-limit, danger, and broken protection; Space Grotesk for UI, IBM Plex Mono with tabular figures for data; the 24-cell time matrix is the signature move; rectilinear 2–10dp shapes; navigation bar on compact widths, navigation rail at ≥600dp. Details in [`DESIGN.md`](DESIGN.md), product truth in [`PRODUCT.md`](PRODUCT.md), review notes in [`docs/design-review.md`](docs/design-review.md), and comps in [`docs/design/`](docs/design/).

Daycap is not tamper-proof: the user can force-stop it, revoke permissions, clear app data, or uninstall it. Strict mode adds friction, not security. Notification shade, Quick Settings, Home/Recents, Settings, and uninstall remain reachable.

## Tech stack

- Kotlin 2.5.0 · AGP 8.13.2 · KSP 2.3.16 · Gradle 8.14.9
- Jetpack Compose (BOM 2026.06.01, Material 3 1.4.0) for app UI; native XML Views for the block screen
- Navigation Compose 2.9.6 · `androidx.core:core-splashscreen` 1.2.0
- Room 2.8.5 · DataStore Preferences 1.3.0 · kotlinx-coroutines 1.11.0
- minSdk 29 · target/compile SDK 36
- No third-party runtime services; network is used only for the GitHub update check

## Project layout

```text
app/src/main/
  java/dev/greednim/daycap/
    MainActivity.kt            # edge-to-edge Compose host + system splash
    AppContainer.kt            # hand-rolled dependency container
    data/                      # Room, DataStore, repositories, usage + session tracking
    domain/                    # RuleEngine, schedules, boundary scheduler, streaks (pure Kotlin)
    enforcement/               # foreground polling service, BlockCoordinator, BlockActivity
    platform/                  # InstalledAppsCatalog (launchable apps, non-blockable set)
    ui/                        # Signal Dot theme, components, screens, ViewModel
  res/
    values/ values-night/      # shared palette + theme for Compose, overlay and block screen
    layout/view_block_overlay.xml
    drawable/                  # Matrix Lock icon, launcher foreground/monochrome, splash vector + AVD
    animator/                  # splash animation targets
    font/                      # Space Grotesk (variable), IBM Plex Mono (4 weights)
docs/                          # PLAN.md, design-review.md, design comps, font licenses, screenshots
PRODUCT.md · DESIGN.md         # product context and visual system
```

## Status

**v0.2.1** is the current release (see [GitHub Releases](https://github.com/GREEDnim/daycap/releases)). It replaces the v0.1.0 Accessibility foreground detection with a Usage access polling foreground service (with required Display over other apps) so payment/UPI apps do not flag Daycap, adds cold-start catch-up, pauses polling when no active daily limit or quiet-hours rule exists, and fixes the Home/Recents reopen bypass plus block-screen churn (v0.2.0). Milestone 4 hardening and physical-device QA (Android 15/16), the Signal Dot redesign, Matrix Lock icon, animated splash, stepped onboarding, enforcement/insights fixes, and UI audit batches 1–4 are implemented and verified on device. See [`docs/PLAN.md`](docs/PLAN.md) for the architecture and implementation log, [`docs/design-review.md`](docs/design-review.md) for the design review, and [`docs/qa-enforcement.md`](docs/qa-enforcement.md) for live enforcement checks.

## License

MIT — see [`LICENSE`](LICENSE). Bundled fonts (Space Grotesk, IBM Plex Mono) are under the SIL Open Font License 1.1 — see [`docs/font-licenses/`](docs/font-licenses).
