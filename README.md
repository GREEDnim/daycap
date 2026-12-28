# Daycap

A calm, native Android app that enforces per-app daily limits and quiet-hour
schedules with an immediate full-screen block. Built for personal use on a
Nothing Phone (2a), with no account, no network permission, no polling loop,
and no root or Device Owner requirements.

## Stack

- Kotlin + Jetpack Compose for the app UI
- Native XML Views for the accessibility overlay and strict block screen
- Room over SQLite for structured data (planned for the data layer milestone)
- DataStore Preferences for small settings and the PIN hash (planned)
- `AccessibilityService` (`typeWindowStateChanged` only) for foreground detection
- `UsageStatsManager` for historical usage, limits, schedules, and streaks
- Gradle + AGP, compile/target SDK 36, minSdk 29

## Status

Milestone 0 — native project foundation. The Compose host, shared theme
resources, and a placeholder Today screen build and run. Enforcement, storage,
limits, schedules, insights, and the strict block screen land in the following
milestones.

See [`docs/PLAN.md`](docs/PLAN.md) for the full product and architecture plan.

## Build

Requirements: JDK 17+ (JDK 21 is used locally) and the Android SDK with
platform 36 and build-tools 36. Point `local.properties` at your SDK:

```properties
sdk.dir=/path/to/Android/sdk
```

Build the debug APK:

```bash
./gradlew assembleDebug
```

Run unit tests:

```bash
./gradlew testDebugUnitTest
```

Install on a connected device:

```bash
adb -d install -r app/build/outputs/apk/debug/app-debug.apk
```

## How it will work

- **Daily limits** — per-app minute budget, reset at local midnight.
- **Schedules** — 15-minute steps, day selector, overnight windows.
- **Emergency pass** — 5 minutes, once per day, one app, daily limits only.
- **Strict mode** — optional 4–6 digit PIN, native `BlockActivity` hard block,
  pass hidden and cleared, optional auto-return Home.
- **Today & insights** — setup checklist, streak, 7/30-day charts, per-app
  detail.
- **Blocking** — event-driven through `AccessibilityService`, with exact
  one-shot timers for remaining allowance, schedule boundaries, midnight, and
  pass expiry. Normal mode uses a trusted `TYPE_ACCESSIBILITY_OVERLAY` with
  **Go home** and **Use 5-min pass**; strict mode uses a full-screen native
  `BlockActivity`.

Daycap is not tamper-proof: the user can still force-stop it, revoke
Accessibility or Usage Access, clear app data, or uninstall it. Strict mode
adds friction, not security.

## License

MIT — see [`LICENSE`](LICENSE).
