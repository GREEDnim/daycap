# Daycap UI/UX audit — implementation milestones

Derived from [`docs/ui-audit.md`](ui-audit.md) (2026-12-29). Work is grouped so
each batch is shippable on its own. No network, polling loop, foreground service,
root or Device Owner.

## Batch 1 — Trust, data integrity & recovery (implemented)
- **Streak semantics:** days with no enabled daily limits are `SKIPPED`/exempt, not
  `KEPT`; `StreakSummary.todayStatus`/`todayExempt`; Today and Insights show
  "No active limit today" / "No active limit" instead of over-limit/kept; tests.
- **Rule editor safety:** dirty tracking with system Back + top-bar Back discard
  dialog; Back blocked while saving/deleting; completion pops only when the editor
  is still the top entry (no double-pop).
- **Unified protection model:** shared `ProtectionStatus` (Off / Limited / Protected,
  header label, summary) combining permissions, runtime, strict mode and strict
  auto-home; overlay is required for strict only when auto-home is off; shared
  `DaycapHeader` on Today, Limits, Insights and Settings; Settings shows protection
  health in the header instead of the version string.
- **Permission checklist:** rows have `Role.Button`, `onClickLabel`, visible `OPEN`
  affordance; Accessibility row reflects service connection (`Ready` /
  `Not connected`) instead of contradicting diagnostics.
- **Loading & recovery:** Today and Limits gate empty/zero states on `rulesLoaded`
  and non-null usage; App picker has failed/retry state; UsageStats query failures
  preserve the cached day/range instead of deleting history; service reconnect
  clears stale degraded reasons; bootstrap failure reason is cleared on success.
- **Privacy:** `allowBackup=false`, `fullBackupContent=false` and
  `data_extraction_rules.xml` exclude all app data from backup/device transfer.
- **Small copy fixes:** strict PIN guidance ("Set a 4–6 digit PIN, then turn on
  strict mode"), Forgot PIN only when a PIN exists, "Saved rules" diagnostics label.

## Batch 2 — Insights, charts & app detail
- Fixed streak display window (or explicit label), stronger skipped-dot contrast,
  1-day presentation not a lone dot, 30-day labels anchored to today.
- Chart day inspector (tap/scrub + TalkBack per-day semantics) shared by Insights
  and AppInsights.
- Insights breakdown: keep configured apps, `Over limit today` pill, used-vs-limit,
  hidden sub-minute count/exclusion note; add search/filter (`All / Limited / Over`).
- AppInsights: `Edit limit` / `Add daily limit` actions, usage-access CTA, carry
  selected range into detail; fresh-start stacked bars / consistent totals.
- Freshness: `Updated HH:mm`, manual refresh, stale/saved badge, refresh-on-date-change,
  dedupe refresh triggers; error+retry when snapshot cannot load.
- Matrix: decide/label day progress vs tracked hourly usage; live tick + signal cell.
- Settings/PIN/limitations copy: rule vs daily limit glossary, diagnostics disclosure.

## Batch 3 — Rule authoring, schedule, block screens
- Schedule editor redesign: explicit confirm/cancel time picker (hour/minute or wheel,
  next-day marker), day presets + Checkbox semantics + ≥48dp targets, error routing to
  the owning section.
- RuleEditor: fresh-start preview shows ignored earlier usage; sticky save bar;
  save/delete snackbar + undo; disable all inputs while saving; loading error/retry.
- App picker: truthful row summary (`1 min/day`, `Quiet hours`, `Paused`) and trimmed
  package-noise density.
- Block overlay/strict: two-tap pass confirmation + cost copy, pass-used note,
  quiet-hours end time, bundled fonts + scroll safety + icon a11y dedupe, 5-minute
  wording, optional compact matrix.
- PIN dialogs: auto-focus, supporting-text errors + live region, correct Confirm
  gating, destructive Remove PIN with strict-off warning, IME-scrollable dialogs.
- Today exception line (over-limit app / pass countdown / quiet-hours until HH:mm).

## Batch 4 — Platform polish, additions & accessibility sweep
- Accessibility: merged row semantics/Role.Button for custom clickables, chart
  summaries, TimeMatrix semantics, expanded-width nav bar insets, RTL motion mirror,
  font-scale ≥1.3/2.0 resilience (range toggle, stat values, legend).
- Today "Yesterday" recap; optional absolute/tracked scope caption.
- Settings verification pack ("Test block"), precise app-specific permission intents
  / paths; strict-mode enable confirmation; migrate Compose strings to resources if
  localization is ever wanted.
- Static app shortcuts; local export via SAF; then optional one-shot daily summary
  notification, Quick Settings tile, widget (defer).
- Token cleanup (20dp gutter token, divider alpha, DESIGN type sizes), light/dark
  contrast verification script.
