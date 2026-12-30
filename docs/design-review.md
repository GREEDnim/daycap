# Signal Dot — design review

Reviewed 2026-12-29 against `DESIGN.md` on a connected Android device (`00070346M002654`).
Evidence: `adb exec-out screencap` captures (light, dark, font scale 1.3, animator scale 0).

## Pass 1 — screens re-composed
- Today, Limits, Insights, Settings, AppPicker, RuleEditor, Onboarding, AppInsights,
  Block overlay XML.
- Shared components: ruled `StatCard`, mono `StatusPill`, `StatusDot`, `TimeMatrix`,
  wired `DaycapTopBar` back icon (no text glyph).

## Pass 2 — motion
- Nav transitions (fade + 1/14 slide, 200/220 ms; pop exit 140/160 ms).
- `TimeMatrix` spring fill; `RuleCard` progress spring; chart bar growth (420 ms
  `FastOutSlowInEasing`); `StatusPill` / `StatusDot` colour transitions (180–220 ms).
- Insights range switch uses `animateContentSize` + chart growth (a `Crossfade` /
  `AnimatedContent` wrapper collapsed child measurement inside the scroll column —
  removed).
- Reduce Motion honoured: Compose animation scale + explicit check in `TimeMatrix`.
  Verified with `animator_duration_scale 0` (screenshot `19-reduced-motion-30d.png`).

## Pass 3 — review findings (fixed during pass)
| Severity | Finding | Fix |
|---|---|---|
| HIGH | Range switch overlapped all sections (AnimatedContent in scroll column) | Removed wrapper; `animateContentSize` + chart growth |
| MEDIUM | Preset chips 40dp, day selector 44dp (below 48dp) | Both 48dp |
| MEDIUM | Pills overlapped text at font scale 1.3 | Status tag stacked above title in checklist rows |
| MEDIUM | Block screen stayed light in night mode (no `values-night` palette) | Added `values-night/colors.xml` + `values-night/themes.xml` aliases for the shared XML surfaces |
| LOW | `"‹"` glyph back button | `Icons.AutoMirrored.Filled.ArrowBack` 48dp |
| LOW | Section headers boxed with full border | Bottom hairline only |
| LOW | Hard-coded 20dp/22dp radii and coral colour in call sites | `MaterialTheme.shapes` + `DaycapTheme.extended` |
| LOW | Chart/card text had no semantics summary | `contentDescription` on matrix and chart |

## Verified on device
- Light + dark Today, Insights (7 & 30 days), Limits (empty and over-limit rule),
  Settings, AppPicker, RuleEditor (New limit and Edit limit), AppInsights.
- Font scale 1.3 on Today (`20-font13-today-final.png`), no clipping/overlap.
- Reduced motion (`animator_duration_scale 0`) renders 30-day Insights cleanly.
- Strict `BlockActivity` captured in night (`26-block-strict-night.png`) and day
  (`27-block-strict-day.png`) by launching it directly from a temporary
  exported-manifest build, then restoring the manifest.
- Expanded-width navigation: signal rail appears at ≥ 600dp (`28-tablet-today.png`,
  emulator at 1600×2560 / 320 dpi); compact phone keeps the bottom bar
  (`29-phone-final-today.png`).
- `./gradlew testDebugUnitTest lintDebug` — 92 tests pass, lint clean.

## Pass 4 — performance, filtering and verification
- Top-level tab switches are instant cuts (`EnterTransition.None` / `ExitTransition.None`);
  detail screens keep fade + slide.
- Insights is a `LazyColumn`, so only visible app rows compose and decode icons.
  The usage chart draws full bars on first composition and only animates when
  switching 7 ↔ 30 days.
- Measured on the Phone (2a): `insightsReport` 5 ms; first Insights open 99th
  percentile 250 ms → 61 ms; Settings slow frame 150 ms → 30 ms; tap → Insights
  content fully drawn ~0.2 s (60 fps screen recording). Same run fixed the `0m`
  rows: apps under 1 min are hidden, sub-minute averages show `<1m`.
- `UsageFilter` removes non-blockable surfaces (launcher, System UI, Settings,
  dialer, installers, Daycap) from Today/Insights totals and breakdown; raw
  usage remains in Room for enforcement and history.
- Live enforcement verified on the Phone (2a): daily-limit block with auto-Home and
  pinned overlay, live 1-minute boundary timer, 5-minute pass relaunch/countdown and
  one-pass-per-day, quiet-hours block without pass, strict `BlockActivity` (Go home,
  Back, Auto-return Home, PIN gates). Full results and caveats are in
  [`docs/qa-enforcement.md`](qa-enforcement.md).
- Accessibility/adaptation: font scale 1.3 on Insights, Settings, all four onboarding
  steps and RuleEditor (no clipping); RTL via per-app locale `ar-EG` on Today, Limits,
  Insights, Settings and RuleEditor; landscape shows the navigation rail. TalkBack
  focus highlight rendered; accessibility-tree audit found four unlabeled switches
  and each now carries a `contentDescription` (Strict mode, Auto-return Home,
  Rule active, Quiet hours).

## Copy pass
- Removed the manifesto footers (`NO ACCOUNT · NO NETWORK · NO POLLING LOOP` / `LOCAL ONLY`) from Today, Onboarding and Settings.
- Onboarding rewritten in plain language: no event-driven/polling jargon; steps now
  explain measuring screen time, seeing which app is open, and the two optional
  permissions; header status reads `SETUP`.
- Standardised “daily limit” (not “cap”), “Limit set” in the picker, plainer
  permission and service-status descriptions, and clearer block/streak explanations.
- Settings no longer sends you back through onboarding: the `OPEN SETUP GUIDE` replay
  was removed; the Permissions list itself is the ongoing setup surface with a short
  “Tap a permission to open its settings page” cue.
- `DESIGN.md` content guidance updated accordingly; onboarding screenshots refreshed.

## Insights 1 / 7 / 30 days
- The range toggle on Insights and per-app detail now offers **1 DAY**, **7 DAYS**,
  and **30 DAYS**; 1 day reports today with singular header/subtitle copy and a
  single-bar chart. README Insights screenshot refreshed.

## Today / Limits split + continuous rules
- Today is now a status dashboard: protection, time tracked + matrix, stats, and a
  compact Limits summary row (`N active limits` / `No active limits`, paused count,
  Manage label + chevron) that opens the Limits tab; the full editable `RuleCard`
  list lives only in Limits.
- Stat rows (Today, Insights, AppInsights) draw one continuous full-width rule above
  the pair of columns instead of each `StatCard` drawing its own split rule.
- Chart grid lines remain plot-area-only by design.

## Not verified
- Full TalkBack gesture traversal of onboarding, chart and overlay (focus rendering
  and labels audited; gesture-by-gesture pass pending).
- Physical tablet/foldable hardware (rail checked on a resized emulator and phone
  landscape).
- M3 Expressive (`material3 1.5.0`) upgrades — deferred; `1.5.0` requires AGP 9.1+ / compileSdk 37, so the build stays on `material3 1.4.0` for now.
