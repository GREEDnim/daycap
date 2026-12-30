# Daycap — App Plan

**Status:** Decision-complete  
**Updated:** 2026-12-29
**Platform:** Android only  
**Target device:** Nothing Phone (2a) — Nothing OS (confirm exact Android version on device)  
**Stack:** Kotlin + Jetpack Compose + native Android Views/XML for the block UI  
**Package:** `dev.greednim.daycap`  
**Repo:** public GitHub repo `GREEDnim/daycap` (https://github.com/GREEDnim/daycap)  
**License:** MIT

---

## 1. Product boundary and locked decisions

**Goal:** a personal, Android-only app that enforces per-app daily time limits and quiet-hour schedules with an immediate full-screen block.

**Locked decisions:**

- **Full native Kotlin.** No Expo/React Native/JS runtime. App UI in Jetpack Compose; overlay and strict block screen in lightweight native Views/XML using shared Android theme resources.
- **AccessibilityService allowed** for foreground-app detection and optional global-Home action. It requests only `typeWindowStateChanged` events and **never retrieves window content** (`canRetrieveWindowContent="false"`).
- **UsageStatsManager allowed** for usage access: daily usage, history, streaks, limits, schedules.
- **No root.**
- **No Device Owner provisioning, no device wipe, no app suspension.** Daycap runs as a normal sideloaded app.
- **No polling loop and no foreground service.** Enforcement is event-driven through the AccessibilityService plus exact one-shot timers for limit/schedule/pass boundaries.
- **No ongoing notification required.**
- Not Play Store-focused and not tamper-proof: the user can still force-stop Daycap, disable Accessibility or Usage Access, clear data, or uninstall. Strict mode adds friction, not security.

**Core principle:** `DaycapMonitorService` is the foreground polling loop; `UsageStats` is the historical source of truth; locally tracked foreground sessions make live limit enforcement accurate; `RuleEngine` is pure Kotlin; Compose owns configuration and UI only.

> **Post-v0.1.0 update — polling migration:** foreground detection moved from `DaycapAccessibilityService` (`TYPE_WINDOW_STATE_CHANGED`) to a `specialUse` foreground service (`DaycapMonitorService`) that polls `UsageStatsManager` about once per second only while the screen is interactive and unlocked. Display over other apps is now required (blocking overlay is `TYPE_APPLICATION_OVERLAY`); notifications and battery exemption are optional. The service uses `SYSTEM_ALERT_WINDOW` for background Activity starts (strict `BlockActivity`), `ACTION_SCREEN_OFF/ON` and `USER_PRESENT` receivers, a boot receiver, and the same `BlockCoordinator`/exact timers. This avoids UPI/payment apps flagging Daycap's Accessibility service. Sections below describe the original v0.1.0 design and remain the historical implementation record.

---

## 2. Blocking architecture

### Event flow

```text
AccessibilityService.onAccessibilityEvent(TYPE_WINDOW_STATE_CHANGED)
  → filtered foreground package
  → update session accounting (close old session, open new)
  → RuleEngine.evaluate(package, todayUsage, now, passState)
      allow       → no block; schedule next boundary timer if needed
      BLOCK_LIMIT / BLOCK_SCHEDULE
                  → normal mode: show accessibility overlay
                  → strict mode: BlockActivity (or auto-Home if enabled)
  → schedule exact one-shot timer for next of:
      remaining daily allowance, schedule start/end, midnight rollover, pass expiry
```

No recurring foreground poll. UsageStats is queried on service connect, on foreground changes (for authoritative accounting), and when the app UI asks for data.

### AccessibilityService

- Config: `accessibilityEventTypes="typeWindowStateChanged"`, `accessibilityFeedbackType="feedbackGeneric"`, `canRetrieveWindowContent="false"`, `notificationTimeout="50"`, `accessibilityFlags="flagDefault"`.
- Reads only the event package name and class/window type; filters out:
  - Daycap's own overlay/BlockActivity events (treated as "still blocking" while a block is active).
  - IME/keyboard windows so opening the keyboard is not treated as leaving the blocked app.
  - System UI/notification shade/volume/status surfaces that are not app exits.
  - Non-blockable packages (launcher, Settings, System UI, dialer, Daycap).
- Screen off/lock: close the active session and cancel pending timers. Screen on/unlock: re-evaluate using UsageStats/current foreground if needed.
- Process death or reboot: enabled AccessibilityServices are re-bound by the system; no `BootReceiver` or foreground service needed. On connect, re-bootstrap state from persisted prefs + UsageStats and wait for the next event or recheck the last foreground.
- Service lifecycle callbacks (`onServiceConnected`, `onUnbind`, `onDestroy`) manage overlay removal, timer cancellation, and diagnostics. If the service is disabled, blocking stops and the UI shows a red protection warning.

### Live usage and exact timers

- Historical usage, per-day totals, and 7/30-day history come from `UsageStatsManager.queryEvents` (overlapping window, split at local midnight, timezone-aware).
- Live accounting tracks the current foreground session from Accessibility events, so blocking does not wait for UsageStats write lag:
  - When an app changes, close the previous session interval and update today's live usage.
  - While inside a limited app, schedule **one** exact `Handler` timer for the remaining allowance.
  - Also schedule the next relevant boundary: schedule start/end, midnight, or active pass expiry.
  - On each event/boundary, recompute from cached UsageStats + live session delta; avoid double counting.
- UsageStats write delay only affects reconciliation, not block latency.
- Overlay-visible intervals are recorded and subtracted from per-app usage so time spent staring at a schedule/limit block screen is not charged to the blocked app. BlockActivity puts Daycap in front, so it creates no blocked-app usage.

### Block screens

**Normal mode — Accessibility overlay**

- `TYPE_ACCESSIBILITY_OVERLAY` created from the AccessibilityService window context; full-screen, touch-capturing, pre-inflated XML layout.
- Does not require `SYSTEM_ALERT_WINDOW` for the overlay itself and is not hidden by `HIDE_OVERLAY_WINDOWS` (AOSP `setForceHideNonSystemOverlayWindowIfNeeded` only hides SAW/toast types).
- Extends edge-to-edge (`FLAG_LAYOUT_NO_LIMITS`, cutout coverage; `FLAG_LAYOUT_IN_SCREEN` below API 30).
- Shows app icon/name, reason (daily limit vs quiet hours), usage text, **Go home**, and **Use 5-min pass** when available.
- **Go home** calls `AccessibilityService.performGlobalAction(GLOBAL_ACTION_HOME)` (launcher intent fallback), then removes the overlay.
- **Use pass** records the pass, removes the overlay immediately; the app underneath is already visible.
- Overlay hides on leaving the blocked app, screen off, block condition clearing, or access revoked.

**Strict mode — native `BlockActivity`**

- Launched with `FLAG_ACTIVITY_NEW_TASK` in its own `singleInstance`, `excludeFromRecents` task so finishing returns to the blocked app.
- Same visual content, no pass button; Back and **Go home** call global Home then finish; **Use pass** is unavailable.
- `SYSTEM_ALERT_WINDOW` is requested to satisfy the background-activity-launch exception for starting `BlockActivity` from the service. If launch fails, fall back to the accessibility overlay (or auto-Home) and mark diagnostics degraded.
- Finishes on normal `onStop` (not configuration change) so no stale block screen remains.
- **Optional strict toggle — Auto-return Home:** when enabled, a strict block calls `GLOBAL_ACTION_HOME` immediately instead of showing `BlockActivity`; optional notification if notifications are granted otherwise no extra permission. Off by default.
- Normal mode is overlay-first for a clean flow and pass button; strict mode is the hard screen. No overlay-hostile routing is needed because accessibility overlays are trusted windows.

### Battery, memory, and performance

- No foreground polling loop; no wake locks; no network; no analytics; no ads.
- Accessibility events are pushed by the system; CPU work happens only on app changes and scheduled boundaries.
- One `Handler` timer at a time; cancelled on screen off/leave.
- Overlay view is inflated once and reused; XML layout, no Compose runtime in the overlay.
- Compose app UI uses simple screens/charts; release build with R8/resource shrinking.
- Expected behavior: instant block on app open once Accessibility is enabled; brief limit-crossing delay only if a timer is missed due to process death (re-bootstrap corrects immediately).

### Permissions and device notes

| Requirement | Purpose |
|---|---|
| **AccessibilityService** (Settings → Accessibility) | Foreground-app events + global Home. Event package only; no screen content. Sideloaded Android 13+ may require **Allow restricted settings**. |
| **`PACKAGE_USAGE_STATS`** (Settings → Special app access → Usage access) | Usage history, daily totals, streaks, reconciliation. |
| **`SYSTEM_ALERT_WINDOW`** (Display over other apps) | Background launch of strict `BlockActivity`/fallback; not needed for the accessibility overlay itself. |
| **`<queries>` MAIN/LAUNCHER** | Android 11+ visibility of launchable apps for the picker. |
| Battery unrestricted (optional recommended) | Keeps Nothing OS battery optimization from delaying/re-binding the accessibility service. |
| `POST_NOTIFICATIONS` (optional) | Only for the optional strict auto-Home explanation notification; not requested for core operation. |

Target device is Nothing Phone (2a) on Nothing OS. Confirm actual Android version; if Android 15+ Enhanced Confirmation Mode restricts special access for sideloading, onboarding explains **Allow restricted settings** and documents `adb install` as the least-friction install path.

Known limits: notification shade/Quick Settings, Home/Recents, Settings, force-stop, permission revocation, and uninstall remain reachable. Daycap prevents normal use of the blocked app, not determined tampering.

---

## 3. Feature set

### App limits

- Pick any installed launchable app except non-blockable packages.
- Per-app daily limit in minutes (0 = schedule only).
- Enable/disable a rule without deleting it.
- Block on limit reached; reset at local midnight.

### Schedules

- Per-app optional schedule: start/end in 15-minute steps, days-of-week selector, overnight windows (e.g. `22:00–07:00`).
- During an active window, block regardless of remaining allowance.

### Emergency pass

- Fixed 5 minutes, once per calendar day, one app.
- Bypasses **daily limit only**, never schedules.
- Hidden in strict mode; enabling strict clears an active pass.
- Pass usage counts toward daily usage and streak.
- Expiry while still inside the app re-blocks immediately.

### Strict mode + PIN

- Optional 4–6 digit PIN.
- Changing/disabling/deleting rules and turning off strict mode require PIN.
- Strict mode uses `BlockActivity` hard block, hides pass, clears active pass.
- Optional strict auto-return Home toggle.
- PIN stored as salted hash in native prefs; forgotten PIN means clearing app data/uninstalling.

### Today dashboard

- Setup checklist: Usage Access, Accessibility, Display over other apps, optional battery unrestricted.
- Current streak + best streak.
- Today's total tracked screen time.
- Limited apps with today's usage and progress bars.
- Protection status: active / blocked mode / missing permission / service disabled / degraded diagnostics.

### Insights

- 7-day / 30-day toggle; custom Compose Canvas charts.
- Average daily screen time; days all limits kept.
- App breakdown sorted by total usage.
- Per-app detail: daily usage bars, dashed daily limit line, bars over limit in coral, average usage, days under limit.
- Streak calendar/history dots for 7/30 days.

---

## 4. Enforcement contract

Pure `RuleEngine`:

```text
For foreground package P at time T:
1. If P has no enabled rule → allow.
2. If P is non-blockable → allow.
3. If P is inside an active schedule window → BLOCK_SCHEDULE.
4. If P has a daily limit > 0 and today's usage >= limit:
   - if P has an active emergency pass → allow
   - otherwise → BLOCK_LIMIT
5. Otherwise → allow.
```

Non-blockable packages: Daycap, default launcher, System UI, Settings/permission controller, dialer/emergency surfaces. Everything else can be limited, including preinstalled apps.

Block presentation: normal mode overlay with a block reason; strict mode `BlockActivity` (or auto-Home if enabled); failures fall back to overlay/Home. No Accessibility content inspection, so in-app surfaces (e.g. Reels inside Instagram) cannot be blocked separately.

---

## 5. Architecture

### Storage choice

- **Room over SQLite** for structured data: rules, schedules, daily limit snapshots, usage summaries, overlay intervals, passes, profiles. Room is a typed, compile-time-validated layer over SQLite with prepared queries, coroutines/Flow support, and schema migrations.
- **DataStore Preferences** for tiny scalar settings only: active profile id, strict mode, strict auto-home, onboarding flags, and the salted PIN hash/salt/iterations.
- **No raw usage events in the DB.** `UsageStatsManager` already stores history; Daycap recomputes from it and caches per-day summaries in `usage_daily`.
- **No login, no INTERNET permission** until sync is actually built. Local data is app-private; Android file-based encryption protects it at rest. Data volume is tiny (tens of apps × 365 days), so plain SQLite is fast enough.
- Future login is additive: UUID primary keys, `created_at`/`updated_at`/`deleted_at` on syncable tables, and a seeded local profile. The account/sync layer links a profile later; core tables do not change.

### App packages (single Gradle module)

```text
dev.greednim.daycap
  DaycapApplication.kt
  MainActivity.kt                 Compose host
  domain/
    model/                        Rule, Schedule, Profile, PassState, BlockDecision, Presentation
    RuleEngine.kt                 pure schedule/evaluate logic
    BoundaryScheduler.kt          next relevant timer computation
    StreakCalculator.kt           pure streak/insights math
  data/
    db/                           Room entities, DAOs, database, type converters, migrations
    prefs/                        DataStore settings + PIN hash/salt
    usage/                        UsageStatsRepository, SessionTracker, overlay reconciliation
    repository/                   RuleRepository, UsageRepository, PassRepository, ProfileRepository
  enforcement/
    DaycapAccessibilityService.kt event-driven foreground + timers
    BlockCoordinator.kt           state machine, overlay vs BlockActivity
    OverlayController.kt          TYPE_ACCESSIBILITY_OVERLAY XML view
    BlockActivity.kt              native strict block screen
    PermissionChecker.kt          Accessibility, Usage AppOps, overlay, battery
    Diagnostics.kt                in-app protection status
  platform/
    InstalledAppsCatalog.kt       PackageManager launchable-app queries
  ui/
    theme/                        Compose theme + shared colors/typography
    navigation/                   nav host
    screens/                      Today, Limits, Insights, Settings, Onboarding, rule editor, detail
    components/                   cards, progress bars, usage chart, streak dots, PIN
  sync/                           future interfaces only; no implementation now
```

- Shared theme resources (`colors.xml`, `themes.xml`, `strings.xml`, drawables) are used by both Compose and the XML overlay/`BlockActivity`.
- Compose calls viewmodels/repositories directly; no bridge or JSON boundary between UI and logic.
- Single module keeps builds fast; package boundaries leave room to split into Gradle modules later if needed.

### Key components

- **`DaycapAccessibilityService`** — system-bound; registers event filtering; calls `BlockCoordinator`; owns timers and session accounting; handles screen off/on/unlock; cleans overlay on unbind.
- **`BlockCoordinator`** — guards duplicate overlay/BlockActivity launches; maintains current blocked package and presentation; routes Go home / Use pass; falls back on launch failure; writes overlay intervals.
- **`OverlayController`** — creates accessibility window context `TYPE_ACCESSIBILITY_OVERLAY`; pre-inflates native layout; binds app icon/name, reason, usage, buttons; hides cleanly.
- **`BlockActivity`** — native strict screen; `singleInstance`, excluded from recents; global Home/back handling; finish on stop.
- **`UsageStatsRepository`** — queryEvents with overlap/lookback/clock-skew guard, midnight split, overlay-interval subtraction; UsageStats AppOps verification.
- **`SessionTracker`** — current foreground session start, live today usage, overlay intervals, pass expiry; persisted enough to survive service reconnect and reconciled with UsageStats.
- **`RuleEngine` / `BoundaryScheduler` / `StreakCalculator`** — pure functions for schedule/limit evaluation, next midnight/schedule boundary/pass expiry, and streak/insights math; unit-testable.
- **`PermissionChecker`** — checks enabled accessibility service, Usage Access app-op, overlay app-op, battery exemption; deep links to settings.
- No foreground service, BootReceiver, or polling service.

---

## 6. Data model

### Room tables

| Table | Columns | Notes |
|---|---|---|
| `profiles` | `id TEXT PK` (UUID), `display_name TEXT NULL`, `created_at`, `updated_at`, `deleted_at NULL` | Seeded with one local profile. Future login links an account to this profile without reshaping other tables. |
| `rules` | `id TEXT PK` (UUID), `profile_id` FK → `profiles.id`, `package_name TEXT`, `app_name TEXT`, `enabled INTEGER`, `daily_limit_minutes INTEGER` (0 = no cap), `created_at`, `updated_at`, `deleted_at NULL` | Unique `(profile_id, package_name)`. Deleted rules revive the same row or remain tombstones for sync. |
| `schedules` | `id TEXT PK` (UUID), `rule_id` FK → `rules.id`, `enabled INTEGER`, `start_minute INTEGER`, `end_minute INTEGER`, `days_mask INTEGER`, `created_at`, `updated_at`, `deleted_at NULL` | One-to-many so multiple windows per app are possible later; v1 UI edits one per rule. Bit 0 = Monday … bit 6 = Sunday. |
| `daily_limit_snapshots` | PK `(profile_id, day, package_name)`, `limit_minutes INTEGER`, `enabled INTEGER`, `created_at`, `updated_at` | Locks in the limit config per local day so changing a limit later does not rewrite streak history. |
| `usage_daily` | PK `(profile_id, day, package_name)`, `usage_ms INTEGER`, `overlay_ms INTEGER`, `updated_at` | Cached reconciled usage excluding overlay time; rebuildable from UsageStats + overlay intervals. |
| `overlay_intervals` | `id INTEGER PK AUTOINCREMENT`, `profile_id`, `package_name TEXT`, `started_at`, `ended_at NULL` | Local-only. Active row closed when the overlay is dismissed; pruned after roll-ups (e.g. 60–90 days). |
| `emergency_passes` | `id TEXT PK` (UUID), `profile_id`, `package_name TEXT`, `day TEXT`, `granted_at`, `expires_at` | Unique `(profile_id, day, package_name)` enforces one pass per app per day. |

- `day` is the local calendar day formatted `YYYY-MM-DD`.
- Timestamps are epoch milliseconds (`created_at`/`updated_at`/`granted_at`/`expires_at`) or epoch milliseconds for interval bounds.
- Indexes: `rules(profile_id)`, `schedules(rule_id)`, `usage_daily(profile_id, day)`, `overlay_intervals(profile_id, package_name, started_at)`, `emergency_passes(profile_id, day)`.
- `daily_limit_snapshots` is written when a rule changes today and on first evaluation/midnight rollover; past days without a snapshot fall back to the current rule plus `created_at`.
- `overlay_intervals` records `started_at` when the normal-mode overlay appears and `ended_at` when it is removed; the duration is subtracted from per-app usage. `BlockActivity` puts Daycap in front and needs no subtraction.
- An emergency pass bypasses the daily limit only, is cleared on strict-mode enable, and expiry triggers immediate re-evaluation.

### DataStore Preferences

`active_profile_id`, `strict_mode`, `strict_auto_home`, `pin_hash`, `pin_salt`, `pin_iterations`, `onboarding_complete`, `last_known_day`.

- PIN is stored as a salted **PBKDF2-HMAC-SHA256** hash (e.g. 600,000 iterations, 16-byte random salt); never plaintext. PIN stays device-local and is never synced.
- Strict mode, auto-home, and the active profile id live here because they are single scalar values, not relational data.

### Future sync boundary

- Syncable set later: `profiles`, `rules`, `schedules`, `daily_limit_snapshots`, and non-secret settings.
- Device-local by default: `usage_daily`, `overlay_intervals`, `emergency_passes`, PIN material.
- `sync/` stays an empty placeholder until authentication and sync are built; no `account_id` columns now.

---

## 7. Streak definition

A day is **kept** if, for every enabled rule with a daily limit that existed on that day:

```text
usageMs <= limitMinutes * 60_000
```

- Today counts while still under all limits; exceeding any limit breaks the current streak.
- Days before the first rule was created are skipped.
- Schedules do not affect the streak.
- Emergency-pass usage counts toward the limit, so exceeding the cap on a pass day breaks the day.
- Current streak: consecutive kept days ending today. Best streak: longest run in the last 60 days.
- Per-app detail shows days under that app's limit since its rule was created.

---

## 8. Permission and failure behavior

- Service is active only when Accessibility service is enabled; Usage Access is needed for history/limit accounting.
- Setup checklist in Today/onboarding:
  - Usage Access → `Settings.ACTION_USAGE_ACCESS_SETTINGS`
  - Accessibility → `Settings.ACTION_ACCESSIBILITY_SETTINGS` with guidance to enable Daycap and, if needed, **Allow restricted settings**
  - Display over other apps → `Settings.ACTION_MANAGE_OVERLAY_PERMISSION` for strict BlockActivity/fallback
  - Battery unrestricted (optional) → direct `ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS` prompt when not yet exempt, falling back to battery optimization settings
- Accessibility disabled/revoked: blocking stops immediately; overlay removed; UI shows red warning on next app open.
- Usage Access revoked: UsageStats returns empty rather than throwing; AppOps checked on each access; UI shows degraded protection and no silent counting.
- Overlay permission missing: normal accessibility overlay still works; strict `BlockActivity` launch may fail → fallback to overlay/auto-Home; UI warns that strict hard block is degraded.
- Screen off/lock: cancel timers, close active session, remove overlay; on unlock/on-connect re-evaluate current foreground from UsageStats/events. `USER_PRESENT` requires an exported dynamic receiver on Nothing OS (SystemUI sends it); a keyguard retry, `onForeground` self-heal, and last accessibility-observed foreground fallback cover missed/raced unlock broadcasts.
- Midnight/timezone changes: recompute day boundaries and limit snapshots; schedule next boundary. Rule save/delete removes future-day snapshots so a backwards clock/timezone rollback cannot leave stale caps.
- Reboot/update: AccessibilityService re-bound by system when enabled; re-bootstrap from prefs + UsageStats. No boot receiver required.
- Diagnostics: in-app status (Accessibility enabled, Usage Access, overlay permission, last foreground event, last block decision, degraded reason, timer next boundary, overlay intervals).

---

## 9. Build order

### Milestone 0 — Native project foundation

- Replace the stale Expo scratch with a clean Kotlin Android Gradle project in `/Users/greednim/Developer/projects/daycap`.
- Package `dev.greednim.daycap`; compile/target SDK 36; minSdk 29 (Android 10) unless device test requires otherwise; target device Nothing Phone (2a).
- Keep the existing git history; MIT license, README, `.gitignore`; public GitHub repo `daycap`.
- Compose foundation + shared theme resources; build debug APK via `./gradlew assembleDebug` and install via `adb -d install`.

### Milestone 1 — Enforcement core

- Models + Room entities/DAOs/repositories + `RuleEngine` + `BoundaryScheduler`; pure unit tests.
- `UsageStatsRepository` + `SessionTracker` + overlay interval recording + DataStore settings/PIN.
- `DaycapAccessibilityService` event filtering, screen off/on, timers, service reconnect.
- `OverlayController` (`TYPE_ACCESSIBILITY_OVERLAY` XML view) + `BlockActivity` + `BlockCoordinator` (normal overlay, strict BlockActivity, optional auto-Home, fallback).
- PermissionChecker + settings deep links + diagnostics data.
- Device test on Nothing Phone (2a): 1-minute limit → app open blocks instantly; Go home; reopen; pass; strict BlockActivity; auto-Home; screen off/on; schedule boundary; midnight; service disable/re-enable; reboot.

### Milestone 2 — Rules UI and setup

- Compose navigation shell + theme.
- Onboarding permission checklist with Restricted Settings guidance.
- Today dashboard, limits list, installed-app picker, rule editor, schedule picker.
- Native persistence wiring; emergency pass UI; strict mode + PIN.

### Milestone 3 — Insights, graph, streak

- `UsageStatsRepository`/`StreakCalculator` history aggregation with overlay subtraction.
- Limit snapshots, streak/best streak/averages/per-app stats.
- Compose Canvas charts, per-app detail, 7/30-day toggle, streak dots.

### Milestone 4 — Hardening and polish on Nothing Phone (2a)

- Reboot/package update, timezone/time changes, screen lock, permission revocation, process death reconnect.
- Latency/battery measurement; verify accessibility overlay edge-to-edge/touch/Back behavior and BlockActivity launch with/without overlay permission.
- Restricted settings/ECM onboarding; Nothing OS battery guidance.
- Empty/error/loading states; README with setup, limitations, QA checklist.

---

## 10. Defaults locked unless changed

1. **Stack:** full native Kotlin + Jetpack Compose; XML native block UI; no Expo/RN/JS.
2. **Detection:** AccessibilityService `typeWindowStateChanged` events only; no screen content; no polling loop; no foreground service.
3. **Block UI:** normal mode accessibility overlay with Go home + Use pass; strict mode native `BlockActivity` (fallback overlay/Home; optional strict auto-Home toggle off by default).
4. **Emergency pass:** 5 min, once/day, one app, limits only, hidden/cleared under strict.
5. **Streak:** all enabled limited apps under limit; today counts while under; pass usage counts; overlay time subtracted.
6. **Schedules:** per-app, 15-min steps, day selector, overnight windows supported.
7. **PIN:** 4–6 digits; required before enabling strict; forgotten PIN = clear data/uninstall.
8. **Storage:** Room over SQLite for structured data (rules, schedules, snapshots, usage cache, overlay intervals, passes, profiles); DataStore Preferences for scalar settings and PBKDF2 PIN hash. No raw UsageEvents stored; no login; no INTERNET permission yet.
9. **History:** UsageStats recomputed with overlay-interval subtraction; limit snapshots stored natively.
10. **App picker:** installed launchable apps; exclude Daycap, launcher, System UI, Settings, dialer.
11. **Permissions:** Accessibility + Usage Access core; Display over other apps for strict BlockActivity/fallback; no Device Owner, no root, no wipe, no app suspension.

---

## 11. Current workspace state

- `/Users/greednim/Developer/projects/daycap` is a native Kotlin + Jetpack Compose Android project; the stale Expo scaffold has been removed.
- Toolchain: package `dev.greednim.daycap`, compile/target SDK 36, minSdk 29, Gradle wrapper 8.14.5, AGP 8.12.0, Kotlin 2.1.20, Compose BOM 2025.06.01, Room 2.7.2, DataStore 1.1.7, navigation-compose 2.9.1, lifecycle-viewmodel-compose 2.9.1.
- Milestone 0 complete: native project foundation, shared theme resources, launcher icon, and placeholder Today screen; builds `app/build/outputs/apk/debug/app-debug.apk`.
- Milestone 1 complete: domain models, `TimeMath`/`ScheduleMath`/`RuleEngine`/`BoundaryScheduler`, Room schema v1 (exported schema), entities/DAOs/mappers, DataStore settings + `PinHasher`, `ProfileRepository`, `RuleRepository`, `EmergencyPassRepository`, `UsageStatsRepository` (UsageEvents aggregation, midnight split, overlay subtraction, `usage_daily` cache), `SessionTracker`, `OverlayIntervalRepository`, `PermissionChecker`, `InstalledAppsCatalog`, `BlockContent` + `OverlayController`, `BlockActivity`, `Diagnostics`, `BlockCoordinator`, and `DaycapAccessibilityService`.
- Milestone 2 complete: Compose navigation shell (Today/Limits/Settings plus picker and rule editor routes), onboarding gate and permission checklist, Today dashboard, Limits list, installed-app picker with non-blockable exclusions, rule editor with daily limit presets and schedule editor (15-minute windows, day selector, overnight), emergency-pass status, PIN set/change/remove and PIN-gated strict-mode/save/delete flows, Settings strict toggle/auto-Home/diagnostics/About, and app-level `AppViewModel`.
- Milestone 2 fixes and data additions: `EmergencyPassRepository.grantPass`/`BlockCoordinator` enforce one pass per calendar day; rollover now calls `EmergencyPassDao.deleteBeforeDay` (`day < today`) so today's expired pass row still records usage; `DaycapAccessibilityService.onServiceConnected` can re-bootstrap after an unbind/rebind and `shutdownService` resets `bootstrapped`; `PinHasher` hashing/verification runs off the main thread; `DaycapFormat` formatting + unit tests; `InstalledAppsCatalog.labelForPackage`.
- Milestone 3 complete: `TimeMath.splitAcrossLocalDays` (DST-safe local-day splitting), `StreakCalculator` (kept-day rules, current/best streak, 60-day window, 7/30-day insights report, per-app insight), range DAO queries (`getForRange`, `deleteRange`), `RuleRepository.getSnapshots`, and `UsageStatsRepository` range refresh with a single `UsageEvents` query, overlay subtraction, transactional cache replacement, and cached fallbacks. UI adds the 4-tab shell (Today/Limits/Insights/Settings), Today streak card, Insights screen (7/30 toggle, average daily, days all limits kept, streak card with dots/legend, daily screen-time chart, tappable app breakdown), per-app detail screen (`insight/{packageName}` with Back, rule summary incl. quiet hours/paused/no-cap, average/day, days under limit, daily usage chart with dashed limit line and coral over-limit bars), shared `StatCard`, and `Charts.kt` (`UsageBarChart`, sparse `ChartDayLabels`, `StreakDots`, `StreakLegend`).
- Milestone 3 fixes: Daycap self-usage is excluded from `UsageEvents` aggregation (own package skipped and the previous app's foreground closed when Daycap opens); cache corruption on usage-access revocation fixed by injecting `PermissionChecker::hasUsageAccess` into `UsageStatsRepository`, so `refreshDayUsage`/`refreshRangeUsage` return cached rows without overwriting cache when access is revoked; 30-day chart labels use a custom `ChartDayLabels` layout clamped inside chart width so dates are not clipped; `AppViewModel.refreshInsights` is mutex-serialized with a 5-second debounce and patches Today usage after day refresh.
- Verified locally: `./gradlew testDebugUnitTest assembleDebug lintDebug` passes; 92 unit tests pass (PinHasher 8, BoundaryScheduler 11, RuleEngine 16, ScheduleMath 8, StreakCalculator 18, TimeMath 4, DaycapFormat 13, UsageFilter 3, UsageBaseline 5, OverlayAccounting 6); lint reports 0 issues.
- Emulator QA on Android 16 (API 36) passed: onboarding/permission checklist, Today/Limits/Settings visuals, rule create/edit/delete, app picker exclusions and configured pill, normal overlay limit block with Go home + Use 5-min pass, pass grant/expiry/re-block, once-per-day cross-app pass status, quiet-hours block with pass hidden, schedule auto-block at window start and auto-unblock at window end while the app stayed foreground, strict `BlockActivity` with Back/Go home, strict auto-Home, strict screen off/on persistence, PIN set/change/remove and PIN gates for strict toggle/save/delete, overlay/usage/accessibility revocation warnings and degraded strict fallback, service disable/re-enable recovery, rule/PIN/strict-mode/permission persistence across reboot with service auto-rebind, Today streak card in over-limit and kept states, Insights 7-day and 30-day views (stats, streak dots grid, charts, readable sparse labels, sorted app breakdown with cap meta), Chrome detail (rule card, stats, coral over-limit bar with dashed limit, 30-day view), Pixel Launcher detail (no-rule/uncapped state), and usage-access revocation fallback showing cached history while preserving the cache after re-grant.
- Known emulator limitations: the emulator does not allow setting the system clock (`date` is not permitted). A host/emulator overnight clock jump produced inconsistent OS UsageStats totals for Dec 29 (suspected emulator UsageStats/clock artifact, not confirmed as an app bug); verify real midnight/timezone behavior on the physical device. `uiautomator dump` resets `enabled_accessibility_services` on this emulator image (UiAutomation restores accessibility settings to off), so enforcement QA avoids it or re-enables accessibility afterward.
- Milestone 4 complete: physical QA on a **Nothing Phone (2a) (A142), Android 15 / Nothing OS 3.0** (`V3.0-250527-2137`, build `2505272137`, 1084×2412 @ 420dpi) plus an Android 16 (API 36) emulator. Hardening changes:
  - `DaycapAccessibilityService` registers the screen receiver as `RECEIVER_EXPORTED` because SystemUI’s app process sends `USER_PRESENT` on Nothing OS; adds a 300 ms keyguard-lock retry, `onForeground` self-heal when interactive and unlocked, and `onScreenUnlocked` fallback to the last accessibility-observed foreground package so strict/overlay blocks return after screen-off → wake → unlock.
  - `UsageStatsRepository.lastForegroundPackage` ignores Daycap’s own non-`MainActivity` windows (accessibility overlay/BlockActivity) so unlock inference does not return Daycap.
  - `PermissionChecker.batteryOptimizationSettingsIntent` uses `ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS` with the package URI when not yet exempt and falls back to `ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS`; manifest declares `REQUEST_IGNORE_BATTERY_OPTIMIZATIONS`.
  - `DailyLimitSnapshotDao.deleteAfter` + `RuleRepository.saveRule`/`deleteRule` purge future-day snapshots so backwards clock/timezone changes cannot leave stale caps for a later day.
- Physical QA passed: real permission onboarding (Usage access, Accessibility via “Allow Daycap to have full control…”, Display over other apps, direct Battery unrestricted prompt); normal overlay block at 1 min, Go home, reopen re-block, pass grant/expiry/re-block, screen-off/unlock re-show; strict `BlockActivity`, Go home/Back, auto-return Home, screen-off → wake → unlock re-block, PIN-gated strict disable (cancel, wrong PIN, correct PIN), PIN removal; package update preserves rule/PIN/permissions and service binding; process death reconnect; reboot persistence and Accessibility auto-rebind; timezone rollover to Dec 30 and back to Dec 29 with Today/streak/enforcement updates and settings restored; Accessibility/Usage access/overlay revocation warnings, cached history, Restricted settings App info link, degraded strict overlay fallback when overlay permission is missing, and recovery after re-grant.
- Physical metrics: TOTAL PSS ~112.8 MB / RSS ~169.5 MB after reboot; block latency 0.58–1.52 s including `am start` and `dumpsys` polling; no crashes; no `INTERNET` permission; Accessibility config `capabilities=0`, `TYPE_WINDOW_STATE_CHANGED` only. Phone left clean after QA: app installed, onboarding and permissions complete, test rule, PIN, strict state, and Dec 30 timezone cache/snapshot artifacts removed.
- Final verification after the fixes: `./gradlew testDebugUnitTest assembleDebug lintDebug` passes; 92 unit tests pass; lint reports 0 issues.
- Post-Milestone 4 work (all on `main`): Signal Dot redesign (`c9f0a84`), shared XML night-mode palette (`3b082a7`), expanded-width signal navigation rail (`2ebe24b`), app-picker fix for launcher filters without `CATEGORY_DEFAULT` (`957587f`), Matrix Lock adaptive icon + monochrome layer + animated system splash (`8f8b49f`, `da323b2`), enforcement fixes — remaining/countdown formatting, overlay auto-Home + pinning, pass relaunch, night-mode block screen (`519a4af`), Today reorder + 4-step permission onboarding wizard with Settings replay (`8f4b698`), Insights performance — cache-first history, async icons, static first chart, hide `<1m` rows (`35624e3`, `578815a`), lazy Insights list + instant top-level tab switches with measured 61 ms 99th-percentile first open and ~0.2 s tap-to-content (`f35753d`).
- Repo/docs: README rewritten with screenshots (`3956b3c`, `docs/screenshots/`), repository made public at https://github.com/GREEDnim/daycap, `main` synced with `origin/main`.
- Housekeeping: `UsageFilter` excludes non-blockable surfaces (launcher, System UI, Settings, dialer, installers, Daycap itself) from Today/Insights totals and the app breakdown; raw usage stays in Room and enforcement is unchanged. 3 new unit tests cover the filter.
- Enforcement QA (2026-12-29, Phone 2a): live daily-limit block with auto-Home + pinned overlay, live 1-minute boundary timer (Chrome), 5-minute pass relaunch/countdown and one-pass-per-day, quiet-hours block without pass, strict `BlockActivity` (Back, Go home, Auto-return Home, PIN gates for save/disable/remove). Font scale 1.3, RTL via `ar-EG` app locale, landscape rail, and TalkBack switch labels verified. Full checklist and caveats in `docs/qa-enforcement.md`; README screenshots refreshed.
- Start-counting-from-now: Room v2 (`fresh_start_at`, `fresh_start_usage_ms` on rules; `baseline_usage_ms` on daily snapshots; `MIGRATION_1_2` verified on the Phone 2a with existing data preserved). New rules default to ignoring earlier usage today until midnight; RuleEditor shows a toggle (default on for new rules, editable for existing) with live remaining preview, RuleEngine/BlockCoordinator use counted usage for blocking and boundary timers, and Today/Limits cards, streaks, Insights and app detail use counted usage while keeping raw screen-time totals. Live verified on device: fresh Chrome 1-min rule blocked only after ~60 s of new usage, and toggling it off immediately restored over-limit blocking. 9 new unit tests cover baseline math, rule evaluation, and streaks/insights.
- Overlay accounting fix: after auto-Home the overlay sits above the launcher, so subtracting full overlay intervals from the blocked app's UsageStats time under-counted usage (a fresh 1-min rule showed "1 min left · 0 of 1 min used" in Today after blocking). `OverlayAccounting` now subtracts only the overlap between an overlay interval and the same package's foreground segment; UsageStats day/range refresh passes overlay intervals into event aggregation. Verified on the phone: Instagram's tracked usage recovered the over-subtracted ~22 s, Today now shows `OVER LIMIT`, full bar, `0 MIN LEFT · 1M OVER LIMIT`, streak 0 days (over limit today), and Instagram blocks immediately. 6 new `OverlayAccountingTest` tests.
- Copy pass (2026-12-29): removed `NO ACCOUNT · NO NETWORK · NO POLLING LOOP` footers from Today/Onboarding/Settings; rewrote onboarding and permission/service/block/streak copy in plain language (no event-driven/polling/overlay jargon); standardised "daily limit" over "cap"; renamed picker pill to `Limit set`; removed Settings → `OPEN SETUP GUIDE` replay (Settings permission checklist is the ongoing setup surface); refreshed onboarding screenshots and `DESIGN.md` content guidance.
- Today/Limits separation + ruled stats (2026-12-29): Today no longer repeats the full rule cards from the Limits tab; it shows a compact active/paused count row with Manage/chevron that opens Limits (empty state still offers Choose an app). Stat rows in Today, Insights and app detail now share one continuous full-width rule above both columns instead of per-card split rules; README Today/Insights screenshots refreshed.
- Insights range: added 1 DAY alongside 7 DAYS and 30 DAYS on Insights and per-app detail, with singular header/subtitle copy for today; verified on the Phone 2a (single-bar 1-day chart, 7/30 still work); README screenshot updated.
- UI/UX audit (`docs/ui-audit.md`, `docs/ui-milestones.md`) completed with four subagents. Batch 1 implemented: no-limit days are skipped not kept in streaks; RuleEditor dirty/back guard + safe pop; unified protection status/header replacing tab-specific status dots and version header; strict overlay only required when auto-home is off; permission rows show OPEN + Role.Button and accessibility service connection; loading gates on Today/Limits; AppPicker failure/retry; UsageStats failures preserve cached history; service reconnect clears stale degraded reasons; backup/device-transfer disabled; strict PIN copy/Forgot-PIN visibility fixes. 90 unit tests, lint clean; verified on phone.
- UI audit Batch 2 implemented: fixed 30-day streak dots/contrast + 60+ cap display; interactive chart with tap-for-day details + per-day TalkBack descriptions; 30-day labels anchored to today; raw fresh-start chart bars with offset limit threshold; Insights search + ALL/LIMITED/OVER LIMIT filters, configured-app rows, Over limit today pills, hidden sub-minute note; AppInsights Edit/Add rule actions, usage-access CTA, range carried via route; Updated/REFRESH + error/retry + midnight refresh; Today live day-progress matrix label, scope caption and over-limit signal cell; Settings technical diagnostics disclosure. 91 tests, lint clean; verified on phone.
- UI audit Batch 3 implemented: schedule editor presets, Checkbox day chips with 48dp targets and empty-mask validation, explicit confirm/cancel time picker with next-day cue; RuleEditor schedule error routing, disabled controls while saving, ignored-usage fresh-start note, rule terminology, save/delete snackbar; AppPicker single-line truthful rule summaries; block overlay bundled fonts/ScrollView/icon a11y, two-tap 5-minute pass confirm, pass-used note, quiet-hours end time; PIN dialogs auto-focus, live-region supporting errors, correct confirm gating and destructive Remove PIN; Today exception line and active-rules wording. 92 tests, lint clean; verified on phone.
- UI audit Batch 4 implemented: accessible row semantics (`RuleCard`, Today limits summary, picker/permissions/breakdown rows), `TimeMatrix` clear semantics + signal-cell description, expanded-width navigation-bar insets; Today Yesterday recap line with total + limit status; Settings strict-enable confirmation, Test block screen preview, SAF JSON export (rules, schedules, snapshots, cached usage), diagnostics disclosure; static app shortcuts Today / Add rule with MainActivity action routing; README feature list/milestones updated. Deferred optional extras: notification, QS tile, widget, sticky save bar/undo, block-screen matrix, per-field PIN errors, string-resource extraction. 92 tests, lint clean; verified on phone.
- Git repo is on `main`; public GitHub repo `GREEDnim/daycap` is the remote. Milestone 0/1 commits: `87e50fd`, `04445e1`, `4358fdf`; Milestone 2: `e53d8e2`; Milestone 3: `714d670`; Milestone 4 is committed on `main`.

---

## 12. References

### Reference apps (approaches and UX ideas only; Daycap is implemented independently)

- **EtashTyagi/SelfLock** — Kotlin + Compose, MIT. Closest match: AccessibilityService + UsageStats, daily limits, schedules, full-screen block, lock/password rules, onboarding. https://github.com/EtashTyagi/SelfLock
- **astraedus/nudge** — Kotlin, GPL-3.0. Privacy-first blocker with no internet permission, delay-to-open, redirect screen, per-app budgets. https://github.com/astraedus/nudge
- **b3k7io-dev/BeenBlock** — Kotlin + Compose, no license declared. AccessibilityService-based blocker. https://github.com/b3k7io-dev/BeenBlock
- **eylonshm/expo-app-blocker** — Expo module, MIT. Cross-platform overlay/block concepts. https://github.com/eylonshm/expo-app-blocker
- **LittleBoy9/LessScroll** — Expo + Kotlin, MIT. Feature/UX reference for Reels/Shorts blocking. https://github.com/LittleBoy9/LessScroll

### Platform docs and findings

- Accessibility services (event config, `TYPE_ACCESSIBILITY_OVERLAY`, global actions): https://developer.android.com/reference/android/accessibilityservice/AccessibilityService
- `WindowManager.LayoutParams` (overlay types, trusted windows, `HIDE_OVERLAY_WINDOWS`): https://developer.android.com/reference/android/view/WindowManager.LayoutParams
- Background activity launches and `SYSTEM_ALERT_WINDOW` exception: https://developer.android.com/guide/components/activities/background-starts
- Android 15 behavior changes (restricted settings/ECM, FGS restrictions): https://developer.android.com/about/versions/15/behavior-changes-15 and https://developer.android.com/about/versions/15/behavior-changes-all
- UsageStatsManager reference: https://developer.android.com/reference/android/app/usage/UsageStatsManager
- AOSP `WindowState.setForceHideNonSystemOverlayWindowIfNeeded` / accessibility overlay trust: https://android.googlesource.com/platform/frameworks/base/+/refs/heads/main/services/core/java/com/android/server/wm/WindowState.java
- AOSP BAL controller: https://android.googlesource.com/platform/frameworks/base/+/refs/heads/android16-release/services/core/java/com/android/server/wm/BackgroundActivityStartController.java
- UsageStats write-lag/overlay pitfalls: https://honorfitapp.com/blog/android-app-blocker-without-accessibility-service
- UsageStats empty-query/future-bucket edge case: https://dev.to/andronaft/why-usagestatsmanager-returned-no-foreground-app-on-a-real-android-phone-30mp
- Restricted settings support: https://support.google.com/android/answer/12623953
