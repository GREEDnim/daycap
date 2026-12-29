# Daycap page-wise UI / UX / product audit

Date: 2026-12-29
Method: four read-only subagent audits (paginated + cross-cutting), checked against
`DESIGN.md`, `PRODUCT.md`, `README.md`, `docs/design-review.md`,
`docs/qa-enforcement.md`, `.agents/skills/android-compose-design`,
`.agents/skills/material-design-3`, current screenshots, and source.
No app code was changed for this audit.

## Top findings (fix first)

| Priority | Area | Finding | Recommendation |
|---|---|---|---|
| **P0** | Streaks / data semantics | Once any capped rule has existed, a later day with **no enabled daily limits** (all paused or deleted) is counted as `KEPT` because `overLimit` is false when the limits map is empty (`StreakCalculator.kt` `dayStatuses` / `effectiveLimits`; covered by a current test). Pausing a rule can grow the streak and "Days all limits kept". | Decide the rule: days with no enabled daily cap should be `SKIPPED`/exempt (or explicitly paused), not `KEPT`. Update `StreakCalculator` + tests and show "No active limits" / "Streak paused" on Today/Insights. |
| **P0** | Rule editor | Unsaved drafts are discarded without warning on system Back/gesture; only the top-bar arrow checks. During an in-flight save, system Back can pop the editor, then `onDone()` pops again. | Add `BackHandler` + discard-changes dialog when dirty, block Back while saving/deleting, and make post-save navigation safe against a popped entry (or use a nav result). |
| **P1** | Protection state | Status contradicts itself in edge states: Today's dot says `PROTECTION OFF` whenever strict mode lacks overlay permission, while the alert headline uses `ProtectionStatus.summary` which can read "Protection active". Strict **Auto-return Home** works without overlay permission, but the UI still demands it. Settings' header dot shows `v0.1.0` instead of health, and health sits below Strict mode. | Use one shared protection model (Protected / Limited / Off) for dot, headline, alert, Settings header and permission rows. Exempt overlay when strict Auto-return Home is on. Put version only in About. |
| **P1** | Status dot semantics | Top-right dot means different things on every tab: protection on Today, red `NO LIMITS` on Limits (even with paused rules), range on Insights, version on Settings, `SETUP` on Onboarding. | Extract a shared `DaycapHeader` that uses protection status consistently; range belongs only in the range toggle. Give "all rules paused" a clear state rather than `NO LIMITS`. |
| **P1** | Cold start / loading | Null flows are rendered as real zeros/empties: Today shows `0m` + "No limit yet"/"No limits yet" before data arrives; Limits can flash "No app limits yet" before Room emits (`rulesLoaded` is only used in RuleEditor); Insights can spin forever if refresh fails; App root/RuleEditor spinners have no label or recovery. | Gate empty/zero branches on `rulesLoaded` + non-null usage/insights. Add one shared loading component and compact error + Retry states. |
| **P1** | Today matrix | `TimeMatrix` under "TIME TRACKED TODAY" visualizes **wall-clock day progress**, not tracked time, and is computed once (`remember(today)`) so it freezes while the screen stays open. `signalCell` is never used on Today despite `DESIGN.md`. Totals exclude system surfaces with no caption. | Decide meaning: either relabel it "Day progress" and tick it with the clock, or encode tracked hourly usage with an over-limit signal cell. Add a scope caption for tracked totals. |
| **P1** | Insights / no active limits | Streak dots use the selected 1/7/30-day range while current/best streak scan a fixed 60-day window (`currentStreak` saturates at 60); 1 day shows one lone dot. Skipped dots have ~1.3–1.4:1 contrast. | Keep streak dots on a fixed labelled window (or 30/60), compute current streak beyond 60 or state the cap, give skipped dots a stronger outline/hatch, and avoid a lone-dot 1-day display. |
| **P1** | Chart usability | `UsageBarChart` has no tap/scrub day readout; 30-day labels land on indices 0/7/14/21/28 so today is unlabelled; semantics only says "chart for N days", including no per-day values or over-limit states. | Add a selected-day inspector (date, total, limit, state, culprit) with TalkBack semantics; anchor today at the right edge with collision-aware labels. |
| **P1** | Insights breakdown | Apps under 60s are hidden, including configured/limited apps; empty copy says "No app usage" when sub-minute usage exists; rows never flag over-limit today; non-blockable/sub-minute filters only appear in the caption. README claims a "searchable app breakdown" that does not exist. | Keep configured apps (show `0m`/`<1m`), add an `Over limit today` pill + used-vs-limit, show hidden count/exclusions, and either add breakdown search/filter or fix README. |
| **P1** | Loading/reliability | `refreshRangeUsage` replaces cache after an empty/failed UsageStats query, so a transient error can wipe cached history. `refreshedAtMs` is stored but never shown; refresh triggers are duplicated (`MainActivity.onResume` + each screen) and there is no date-change refresh while open. | Preserve cache on empty/failed queries, expose error/retry, show "Updated HH:mm" + manual refresh, dedupe/single-flight refreshes, and refresh across midnight. |
| **P1** | App detail | Dead end: no `Edit rule` / `Add daily limit` action, no usage-access CTA on its usage-off card, and opening detail resets range to 7 days. Fresh-start days plot counted usage while average/total show raw usage, so bars and numbers contradict. | Add rule edit/add action and shared usage-off CTA; carry selected range into detail; use stacked raw bars (pre-rule muted + counted) or state the contract clearly. |
| **P1** | Block overlay | One tap on **Use 5-min pass** immediately consumes the daily pass for every app. Quiet-hours block never says when quiet hours end. Limited copy is `0 min left today · resets at midnight` style in overlay and "5-min" vs "5-minute" drifts. Pass-used state silently hides the button. | State the cost (`Use today's 5-minute pass`) and require a second-tap inline confirm; show pass-used note; pass the active quiet-hours end time ("Quiet hours end at 07:00"). |
| **P1** | Schedule editor | 96-row 15-minute LazyColumn opens on current value, commits on first tap, puts Cancel in confirm slot, no typed entry/next-day cue; 7 single-letter day boxes have no selected/label semantics, silently refuse last-day deselect, and can shrink below 48dp. | Redesign time picker (hour/minute or wheel + explicit confirm/cancel, next-day marker); add day presets (Every day / Weekdays / Weekends), `Role.Checkbox`, content descriptions, ≥48dp targets. |
| **P1** | Rule editor validation | Schedule/missing-limit errors render under the Daily limit field; duplicate schedule error in ScheduleEditor; fresh-start preview always says `0 of N min used` without saying how much earlier usage is ignored. | Map errors to their section, show `Earlier today: 1h 44m ignored` when fresh start is on, disable/guide Save when invalid, and keep one summary error above Save. |
| **P1** | PIN dialogs | No auto-focus/keyboard; errors aren't attached as supporting text/live region; `PinSetDialog` enables Confirm with empty Current PIN; Remove PIN is a normal primary button and doesn't warn it turns strict off. | Auto-focus first field, errors with `liveRegion = Assertive`/supporting text, gate Confirm correctly, destructive styling + "This also turns off strict mode.", make dialog scrollable with IME. |
| **P1** | Privacy | Manifest has `android:allowBackup="true"` with no backup rules, while Settings About says data stays on the phone. | Set `allowBackup=false` and explicit data extraction rules unless backup is intentional; document the decision. |
| **P1** | Recovery / picker | App picker has no load-failure state ("LOADING APPS" can last forever); picker pill `Limit set` also shows for paused/quiet-hours-only rules. `REASON_BOOTSTRAP_FAILED` is never cleared after recovery, and degraded reasons can persist. | Add picker Loading/Loaded/Failed + Retry; show truthful summary (`1 min/day`, `Quiet hours`, `Paused`); clear transient degraded reasons on successful reconnect/bootstrap. |
| **P1** | Permission checklist | Rows lack a visible "Open" affordance/role/onClick label; Settings doesn't reflect service connection (READY while diagnostics says disconnected); Usage/Accessibility intents open top-level lists, not Daycap's page. | Add chevrons/"Open" cue + button role + state description, show service "Starting / Connected / Not connected", use app-specific intents where possible or print exact paths. |
| **P2** | Terminology | "Rule" and "limit" are conflated: editor says `Edit limit` for quiet-hours-only rules; picker says `Limit set` for paused/quiet-only; Today counts quiet-only enabled rules as "active limits"; Limits says "Tap a rule". | Glossary: **rule** = per-app configuration; **daily limit** and **quiet hours** = its parts. Use consistently in copy. |
| **P2** | Strict/PIN copy | "Set a 4–6 digit PIN to turn on strict mode" implies auto-enable, but PIN save leaves strict off; "Forgot PIN?" shows when no PIN exists. | Copy "Set a PIN, then switch Strict mode on." Show Forgot PIN only when `hasPin`. |
| **P2** | Render / accessibility | Block overlay XML uses system fonts, isn't scrollable on short/landscape screens, repeats icon contentDescription ("Instagram image Instagram"), and has a trailing rule. Custom rows (RuleCard, picker, permission, breakdown) lack merged semantics/Role.Button; decorative `●` Text is read aloud; expanded widths lack nav-bar padding; TimeMatrix reads its labels separately. | Switch overlay to bundled fonts, add scroll safety, icon `contentDescription = null`, merge/clear semantics, `Role.Button`, insets on expanded widths, compact matrix on block screen if desired. |
| **P2** | Rule/Dialogs/Feedback | Save/delete only pop; no snackbar/undo; delete has no undo; save error only inline above Save. RuleCard pill row doesn't wrap and active pass hides "Over limit" while bar/usage stay red. | Add snackbar "Limit saved/deleted" + undo; make actionError a live region/scroll to it; wrap state pills and neutralize over-limit color while pass active. |
| **P2** | App icon / typography | Fallback initial uses last package segment (`com.instagram.android` → "A"); failed icon cached forever. RangeToggle may overflow at ~2× font scale; StatCard values single-line; StreakLegend doesn't wrap. | Pass app label initial to AppIcon, crossfade bitmap over placeholder, don't cache transient failures. Weight range segments, allow values/legend to fit larger font scale. |

## Flow-based observation (not single-screen)

### First run / returning user
- Onboarding only writes persisted progress at `Start using Daycap`; quitting during setup restarts at Welcome. Decide whether first launch is strictly gated (current) or add "Set up later" that hands off to Today's FINISH SETUP checklist. Persist reached step if resumable.
- Settings → permission checklist is the ongoing recovery surface; keep it in place, but health should be visible immediately (P1 above).
- After saving/deleting a rule, the user lands back on the previous screen with no explicit success signal. A snackbar + undo solves trust.

### Daily loop
- Today should answer "Am I protected and how am I doing?" — add a single exception line when something needs attention (e.g. `Over limit · Instagram`, active pass countdown, `Quiet hours until 07:00`), while keeping the detailed rule list in Limits.
- Limits is the management surface: move **Add app** into the header once rules exist (large full-width button after the list is below the fold and louder than the rules), keep it as the empty-state primary, and add inline Pause/Resume (PIN-gated in strict mode).
- Insights' trend chart is pushed ~55–60% down by stats + 60-day streak; bring the chart earlier, especially in 7/30-day modes. 1 DAY currently duplicates Today; consider a dedicated today summary (total, limit status, vs yesterday) instead of multi-day scaffolding.

## What to change first (suggested order)
1. P0 streak/no-limit day semantics + tests (decide expected behavior first).
2. P0 rule editor dirty guard + back/save race.
3. Shared `DaycapHeader`/protection status model; fix strict overlay vs auto-home and Settings health visibility.
4. Cold-start loading gates + error/retry; cache-preserving refresh + freshness stamp.
5. Today matrix meaning/live update, Limits Add app hierarchy/all-paused label, exception line.
6. Insights: fixed streak window/contrast, chart day inspector semantics + 30-day today label, breakdown flags/search or README correction, AppInsights actions/range carry/fresh-start chart consistency.
7. Block overlay: pass confirmation/cost copy, pass-used note, quiet-hours end time; schedule picker/day selector; PIN dialog/a11y.
8. Privacy backup rules + terminology pass + accessibility batch (row semantics, expanded insets, fonts/motion/RTL).
9. Polish: snackbar/undo, app icon initials, typography scaling, token cleanup, move strings to resources if localization is ever wanted.

## What to add (ranked by value vs complexity, within no-network/no-polling/no-FGS constraints)
1. **Insights breakdown search + filters** (`All / Limited / Over limit`) — small effort, makes the existing data usable; README already promises search.
2. **Shared day inspector / scrub readout** on charts and streak dots — date, total, limit, status, offending app.
3. **Inline culprit + action loop** — name the app that broke today's streak on Today/Insights; `Edit limit` / `Add daily limit` from app detail; pass availability visible on rule cards.
4. **Freshness + recovery** — `Updated HH:mm`, manual refresh, stale/saved badges, retry.
5. **Yesterday recap on Today** — screen time, limits kept/broken, which app broke; no new permissions/alarms.
6. **Strict-mode enable confirmation** explaining PIN lock-in and how to turn it off; optional auto-enable after PIN set.
7. **Verification pack in Settings** — "Test block" action that exercises the real overlay/strict screen; exact system-settings paths.
8. **Static app shortcuts** (long-press Daycap → Today, Add limit) — low complexity, daily-use win.
9. **Local export via SAF** (JSON/CSV rules + daily usage, manual action); import later.
10. Later/optional: opt-in daily summary notification (one-shot AlarmManager + `POST_NOTIFICATIONS`), Quick Settings tile (event-driven TileService), home-screen widget (defer; non-polling update complexity).

## Decisions needed before implementation
1. **No-limit days:** should days with all rules paused/deleted be `SKIPPED` (exempt, streak frozen) or explicitly break/reset the streak? Recommend exempt/skip and label "No active limits".
2. **Today matrix:** wall-clock day progress vs actual tracked hourly usage? Current code is wall-clock but visually grouped under "Time tracked today". Choose one and update `DESIGN.md`.
3. **Status dot:** one global protection state across all tabs, or intentional per-page metadata? Recommend global protection + page-specific details elsewhere.
4. **Emergency pass tap:** single-tap (current, frictionless but risky) vs two-tap confirm? Recommend two-tap inline confirm.
5. **Fresh-start charts:** raw bars with raised threshold (baseline + limit) vs stacked pre-rule/counted bars? Recommend stacked bars with clear legend/caption.
6. **Terminology:** "rule" vs "limit" canonical wording; quiet-hours-only rule counted in "active limits"?
7. **Backup:** should Daycap participate in Android backup/transfer? If not, set `allowBackup=false` + data extraction rules.
8. **Onboarding gating:** keep mandatory first-launch wizard, or add "Set up later" + resume?
9. **Streak window:** keep 60-day cap with explicit label, or compute current streak unbounded?
10. **Diagnostics:** keep raw diagnostics visible or move behind a disclosure? Keep a compact human-readable health summary on top.

## Research note
No external deep research on "AI agents for UI/UX" was needed before this audit; the local subagents + design skills + code/screenshot review produced the findings above. If external research is desired later, target specific product questions (screen-time blocker patterns, Android QS tile/notification/backup guidelines, WCAG mobile contrast/semantics) rather than meta-research on AI agent tools.
