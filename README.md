# Daycap

A calm, native Android app that enforces per-app daily limits and quiet-hour
schedules with an immediate full-screen block. Built for personal use on a
Nothing Phone (2a), with no account, no network permission, no polling loop,
and no root or Device Owner requirements.

## Stack

- Kotlin + Jetpack Compose for the app UI
- Native XML Views for the accessibility overlay and strict block screen
- Room over SQLite for structured data (profiles, rules, schedules, usage cache, overlay intervals, passes, limit snapshots)
- DataStore Preferences for small settings and the PBKDF2 PIN hash
- `AccessibilityService` (`typeWindowStateChanged` only) for foreground detection
- `UsageStatsManager` for historical usage, limits, schedules, and streaks
- Gradle + AGP, compile/target SDK 36, minSdk 29

## Status

Milestone 4 — hardening and polish on the physical Nothing Phone (2a) — is
complete. The app has onboarding and permission checklist, Today dashboard
with streak card, Limits list, Insights tab with 7/30-day toggle, daily
screen-time chart, streak dots and app breakdown, per-app detail screen,
searchable app picker, rule/schedule editor, emergency-pass status, strict
mode with PIN-gated changes, and a Settings screen with live diagnostics.

Verified on a **Nothing Phone (2a) (A142), Android 15 / Nothing OS 3.0**
(`V3.0-250527-2137`):

- Onboarding through the real system permission UIs: Usage access,
  Accessibility, Display over other apps, and Battery unrestricted (including
  the direct “Let app always run in background?” prompt).
- Normal accessibility overlay: 1-minute limit block, **Go home**, reopen
  immediately re-blocked, 5-minute emergency pass, expiry re-block, and
  screen-off clears / unlock re-shows the overlay.
- Strict mode: native `BlockActivity`, **Go home** and Back to Home,
  auto-return Home, screen-off → wake → unlock re-blocks, PIN-gated disable
  (cancel, wrong-PIN error, correct PIN), and PIN removal.
- Persistence and lifecycle: package update keeps rules/PIN/permissions and
  service binding; process death auto-reconnects Accessibility and re-blocks;
  reboot keeps rule/PIN/strict mode, auto-rebinds Accessibility, and blocks
  again; timezone/day rollover updates Today, streak, and enforcement, then
  restores cleanly.
- Permissions and edge cases: Accessibility/Usage access/overlay revocation
  warnings and recovery, Restricted settings “App info” flow, degraded strict
  fallback to the accessibility overlay when overlay permission is missing,
  and cached Insights/per-app history while usage access is revoked.
- Metrics after reboot: TOTAL PSS ~113 MB (RSS ~170 MB), no crashes, no
  `INTERNET` permission, Accessibility config `capabilities=0` with only
  `TYPE_WINDOW_STATE_CHANGED`; block latency measured at ~0.6–1.5 s including
  `am start` plus polling overhead.

Milestone 4 hardening fixes found during physical QA:

- `USER_PRESENT` is sent by SystemUI’s app UID on Nothing OS; the screen
  receiver was `RECEIVER_NOT_EXPORTED`, so screen-off left the coordinator
  suppressed. It is now exported (protected system actions only), with a
  300 ms keyguard retry, foreground self-healing, and a last-foreground
  fallback so unlock always re-evaluates.
- UsageStats last-foreground detection ignores Daycap’s own overlay/block
  windows.
- Battery unrestricted opens the direct system exemption prompt when not yet
  granted, falling back to the battery-optimization list.
- Rule save/delete purges future-day limit snapshots so a backwards
  clock/timezone change cannot leave stale caps.

Also verified earlier on an Android 16 (API 36) emulator: rule
create/edit/delete, app-picker exclusions, quiet-hours block with schedule
boundary auto-block/unblock, once-per-day cross-app pass, strict auto-Home,
PIN-gated rule save/delete, Today streak states, Insights 7/30-day charts and
sparse labels, capped and uncapped app detail, service disable/re-enable,
reboot persistence, and usage-access cached fallback. 68 JVM unit tests pass
and Android lint reports 0 issues.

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

Run Android lint:

```bash
./gradlew lintDebug
```

Install on a connected device:

```bash
adb -d install -r app/build/outputs/apk/debug/app-debug.apk
```

## How it works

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
