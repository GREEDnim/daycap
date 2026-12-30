# Daycap — App Plan

**Status:** Decision-complete
**Updated:** 2026-12-30
**Platform:** Android only (`minSdk 29`, `targetSdk 36`)
**Stack:** Kotlin + Jetpack Compose + native XML for the full-screen block UI
**Package:** `dev.greednim.daycap`
**Repo:** https://github.com/GREEDnim/daycap
**License:** MIT

---

## 1. What Daycap is

A personal, Android-only app that enforces per-app daily time limits and quiet-hour
schedules with an immediate full-screen block. Sideloaded; no account, no root, no
Device Owner, no Accessibility permission. Network is used only for the on-tap
update check against GitHub Releases — no analytics, no ads.

## 2. Detection & enforcement architecture

Enforcement is driven by **`DaycapMonitorService`**, a `specialUse` foreground
service (with one silent ongoing notification) that polls `UsageStatsManager`
about once per second **only while the screen is on, unlocked, and at least one
rule has an active daily limit or enabled quiet-hours schedule**. When nothing is
active it stops polling entirely.

- **`ForegroundAppPoller`** — polls the current foreground package.
- **`ForegroundEventReducer`** — coalesces rapid foreground events to the latest
  package per poll, preventing block-screen churn on apps that emit many events.
- **`BlockCoordinator`** — the state machine. Serializes foreground, rule/settings,
  timer, screen, and button events behind one mutex; evaluates the pure
  `RuleEngine`; presents a block or auto-returns Home; arms a single exact
  `Handler` timer for the next decision boundary.
- **`BlockActivity`** — the full-screen block for **both** normal and strict mode
  (own task, excluded from Recents). Normal mode adds a **Use 5-min pass** button;
  strict mode hides it. Strict **auto-return Home** skips the activity and sends
  the app Home instead.
- Screen-off/lock cancels timers and clears the block; unlock re-evaluates the
  current foreground. `ACTION_SCREEN_OFF/ON` and `USER_PRESENT` receivers keep
  this reactive (the screen receiver is exported because SystemUI sends
  `USER_PRESENT` on some OEM builds).
- **`DaycapBootReceiver`** re-arms the service after reboot or `MY_PACKAGE_REPLACED`.
- Block-screen time is recorded as overlay intervals and subtracted from per-app
  usage so time spent staring at a block screen is not charged to the blocked app.

No Accessibility service, no wake locks, no polling when idle.

## 3. Block screens

- **Normal mode** — full-screen `BlockActivity` with the app icon/name, a reason
  (daily limit or quiet hours), usage text, **Go home**, and **Use 5-min pass**.
- **Strict mode** — the same `BlockActivity` without the pass button; Back and
  **Go home** return Home. Rule changes and disabling strict mode require the PIN.
- **Auto-return Home** (strict, optional) — sends the app Home immediately instead
  of showing the block screen.

## 4. Feature set

- **Daily limits** — per-app minute budget, resets at local midnight. New rules
  default to counting from now (fresh-start) rather than including earlier usage.
- **Quiet hours** — 15-minute steps, day selector, overnight windows. Never
  bypassed by a pass.
- **Emergency pass** — one 5-minute extension per day across all apps, daily limits
  only, hidden/cleared under strict mode.
- **Strict mode + PIN** — optional 4–6 digit PIN (salted PBKDF2-HMAC-SHA256);
  gates rule changes and strict-mode off.
- **Today** — protection status, tracked time, 24-cell day matrix, streak, compact
  limits summary.
- **Insights** — 1/7/30-day charts, streaks, searchable app breakdown, per-app detail.
- **Updates** — checks GitHub Releases for a newer APK (throttled on launch, manual
  button in Settings); downloads on tap and hands the APK to the system installer.

## 5. Permissions

| Permission | Required? | Purpose |
|---|---|---|
| `PACKAGE_USAGE_STATS` (Usage access) | Yes | Counts screen time/history; lets the monitor see the foreground app. |
| `SYSTEM_ALERT_WINDOW` (Display over other apps) | Yes | Lets the service show the block screen over the blocked app. |
| Notifications | Optional | Ongoing protection notification while the service runs. |
| `REQUEST_IGNORE_BATTERY_OPTIMIZATIONS` | Optional | Keeps the system from pausing the polling service. |
| `INTERNET` | Updates only | Queries the GitHub Releases API for a newer APK. |
| `REQUEST_INSTALL_PACKAGES` | Updates only | Lets the user install a downloaded update from Settings. |

Daycap does **not** request Accessibility, so UPI/banking apps that reject
accessibility services do not flag it.

## 6. Enforcement contract (pure `RuleEngine`)

For foreground package `P` at time `T`:

1. If `P` has no enabled rule → allow.
2. If `P` is non-blockable → allow.
3. If `P` is inside an active schedule window → `BLOCK_SCHEDULE`.
4. If `P` has a daily limit > 0 and today's usage ≥ limit:
   - active emergency pass → allow, otherwise → `BLOCK_LIMIT`.
5. Otherwise → allow.

Non-blockable packages: Daycap, the default launcher, System UI, Settings/permission
controller, dialer/emergency surfaces, and installers. Everything else can be limited.

## 7. Data model

- **Room** for structured data: `profiles`, `rules`, `schedules`,
  `daily_limit_snapshots`, `usage_daily`, `overlay_intervals`, `emergency_passes`.
  `day` is the local calendar day `YYYY-MM-DD`; timestamps are epoch milliseconds.
- **DataStore Preferences** for scalar settings: `active_profile_id`, `strict_mode`,
  `strict_auto_home`, `pin_hash`, `pin_salt`, `pin_iterations`,
  `onboarding_complete`, `last_known_day`, `last_update_check_epoch_ms`.
- **No raw UsageEvents in the DB** — Daycap recomputes from `UsageStatsManager` and
  caches per-day summaries. No login/account; local data is app-private.

## 8. Streak definition

A day is **kept** if, for every enabled rule with a daily limit that existed that
day, `usageMs <= limitMinutes * 60_000`. Schedules do not affect the streak; pass
usage counts; days before the first rule was created are skipped.

## 9. Source layout

```text
dev.greednim.daycap
  DaycapApplication.kt / MainActivity.kt / AppContainer.kt
  domain/            RuleEngine, BoundaryScheduler, TimeMath, ScheduleMath,
                     UsageBaseline, OverlayAccounting, StreakCalculator, models
  data/
    db/              Room entities, DAOs, migrations (schemas exported)
    prefs/           DataStore settings + PinHasher
    usage/           UsageStatsRepository, SessionTracker
    repository/      RuleRepository, EmergencyPassRepository, OverlayIntervalRepository,
                     ProfileRepository
  enforcement/       DaycapMonitorService, ForegroundAppPoller, ForegroundEventReducer,
                     BlockCoordinator, BlockActivity, BlockContent, PermissionChecker,
                     Diagnostics, DaycapBootReceiver
  platform/          InstalledAppsCatalog
  ui/                theme, components, screens, AppViewModel
  update/            UpdateClient, UpdateManager, Version, ReleaseInfo, UpdateState
```

## 10. History

Daycap originally detected the foreground app via an `AccessibilityService`
(v0.1.0). In v0.2.0 it moved to the `specialUse` polling foreground service so
UPI/payment apps would stop flagging the Accessibility service; normal blocks
became a full-screen `BlockActivity` rather than a pinned overlay. The update
check, device-neutral copy, and Settings → Updates flow were added in v0.3.0.

### v0.3.0 (2026-12-31)
- Device-neutral copy (all Nothing OS/Phone wording removed), in-app update checker (Settings → Updates: GitHub Releases check, on-tap download, FileProvider install), Test-block preview removed, design-skill libs dropped.
- Dependencies: Kotlin 2.5.0, AGP 8.13.2, KSP 2.3.16, Compose BOM 2026.06.01 (Material 3 1.4.0), Room 2.8.5, DataStore 1.3.0, Coroutines 1.11.0, Gradle 8.14.9; Compose UI copy extracted to `strings.xml`.
- Signal Dot 2.0 UI: tonal cards, sentence-case section headers, floating capsule dock with sliding pill, thin-stroke icons, hourly activity ribbon (merged into `refreshDayUsage`), Insights split stat card + callout, Settings LazyColumn sections, Appearance (System/Light/Dark via DataStore + `UiModeManager`), warm paper light theme.
- Time Slice adaptive/monochrome icon + 24-dot day-ring splash AVD with quarter-wedge sweep, red dot pop, ripple and DAYCAP wordmark branding image; cold-start splash hold ~740ms.
- Performance: removed duplicate startup refreshes, 30s insights debounce on resume, Canvas-drawn ribbon/sparkline; release trace 2.1% janky frames, 0% on Insights/Settings scroll, cold start ~0.95s.
