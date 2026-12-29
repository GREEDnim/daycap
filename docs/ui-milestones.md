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

## Batch 2 — Insights, charts & app detail (implemented)
- **Streak:** fixed trailing 30-day dot window independent of chart range (`LAST 30 DAYS`), stronger skipped-dot outline/legend, `60+ days` cap formatting for current/best streaks.
- **Charts:** `ChartDay` carries fresh-start baseline + day status; raw bars with offset limit threshold for fresh-start; tap any bar to select (highlight + date/usage/limit/status readout) with per-day TalkBack content descriptions; 30-day labels anchored to the latest day.
- **Insights:** breakdown keeps configured rules, marks `Over limit` apps today, shows used/under meta, hidden sub-minute count, search field and `ALL / LIMITED / OVER LIMIT` filter tabs; `OVER LIMIT` keeps apps over today or any day in range; 1-day "Today" stat label.
- **App detail:** `Edit rule` / `Add daily limit` actions, shared Usage-access card with CTA, range carried from Insights in the route, fresh-start stats/chart contract consistent, updated/refresh row.
- **Freshness/errors:** `Updated HH:mm` + manual `REFRESH` on Insights and app detail, `Couldn't refresh — showing saved data` fallback, first-load error + retry, exact one-shot midnight refresh (no polling), insights error flow in ViewModel.
- **Today matrix:** live minute tick, explicit `DAY PROGRESS` + `% of day elapsed` label, current-hour signal cell when any active rule is over limit, scope caption `Apps Daycap can block`.
- **Settings:** technical diagnostics rows moved behind `SHOW TECHNICAL DETAILS`; blocking service + active block stay visible.

## Batch 3 — Rule authoring, schedule, block screens (implemented, core)
- **Schedule editor:** Every day / Weekdays / Weekends presets; day chips use
  Checkbox role + full day names + selected state and now allow deselecting with
  `Pick at least one day` feedback; 48dp minimum targets; time picker now has a
  selected preview (including `next day` / `NEXT DAY` rows), per-day 48dp rows,
  explicit **Set** / **Cancel** buttons instead of closing on first tap.
- **Rule editor:** schedule validation errors render in the schedule section only;
  all schedule controls disable while saving/deleting; fresh-start switch explains
  how much earlier usage is ignored (`Started fresh at 22:00 · 1h 45m earlier usage
  ignored until midnight` / `earlier usage today won't count (X ignored)`);
  `New rule / Edit rule / Save rule / Delete rule` terminology; save/delete snackbar
  confirmation; destructive PIN styling for deletion.
- **App picker:** rows are single-line density (`App name` + pill), show truthful
  summary (`1 min/day`, `Quiet hours`, `Paused`, `Rule set`), button role/label.
- **Block overlay / BlockActivity:** bundled Space Grotesk + IBM Plex Mono in XML,
  ScrollView wrapper for short/landscape screens, trailing decorative rule removed,
  icon `contentDescription = null`, `Use 5-minute pass` with a 3-second two-tap
  confirmation (`Tap again to use today's pass`), pass-used note on limited blocks,
  quiet-hours end time (`Quiet hours end at 07:00`) via `ScheduleMath.activeEndEpochMs`,
  and `BlockDecision.BlockSchedule.endsAtEpochMs`.
- **PIN dialogs:** auto-focus first field, scrollable dialog content, live-region
  supporting errors, Correct Confirm gating (requires current PIN when changing),
  destructive button for Remove PIN / Delete confirmations.
- **Today:** single exception line under the stats (`Over limit today · Instagram`,
  `Pass active · Instagram · until HH:mm`, `Quiet hours · App · until HH:mm`) and
  `active rules` wording.
- **Settings:** diagnostics disclosure (Batch 2), destructive Remove PIN dialog.

Remaining clean-up candidates (carried to Batch 4): sticky save/delete bar and undo
delete, RuleEditor loading error/retry, compact 24-cell matrix on block screens,
per-field supporting errors in PinSetDialog, and full copy glossary sweep on older
docs strings.

## Batch 4 — Platform polish, additions & accessibility (implemented core)
- **Accessibility & adaptation:** `TimeMatrix` clears child semantics and includes the
  over-limit signal in its description; `RuleCard`, picker, permission, breakdown and
  Today limits summary rows use `Role.Button` + click labels; `StatCard` values remain
  tabular; expanded-width screens get navigation-bar insets. (Font-scale 2.0 extremes
  and RTL nav-motion mirroring remain low-priority polish.)
- **Today:** compact `Yesterday · 11h 28m · no active rules/limits kept/over limit` line
  under the stats; scope caption on tracked time; exception line retained.
- **Settings:** strict-mode enable confirmation dialog; `Test block screen` preview
  (launches the real full-screen block, Back/Go home returns Home); `Data → Export
  data` JSON via Storage Access Framework (`rules`, `schedules`, `snapshots`,
  `usageDaily`); technical diagnostics disclosure retained.
- **Static app shortcuts:** `Today` and `Add rule` (opens the app picker) via
  `res/xml/shortcuts.xml` and a `MainActivity` action handled by `AppViewModel`.
- **Validation:** 92 JVM tests, lint clean; phone QA of Today/Settings/rule editor/block
  overlay screenshots.

Deferred optional extras (not built): daily notification, Quick Settings tile, home
widget, sticky save/delete bar + undo, compact matrix on block screens, per-field
PIN errors, migrating inline Compose copy to resources (localization).
