# Product — Daycap

## One-sentence definition
A calm, native Android app that enforces per-app daily limits and quiet-hour schedules with an immediate full-screen block, for personal use on any Android device.

## Audience
One person: the author, on Android 15+ (tested on Android 16). No account, no ads, no analytics, no root, no Device Owner. The user installs via sideload / `adb`.

## User mental state
Opens Daycap to check whether protection is working, see how much of a limit is left, or change a rule. Opens the block screen at the moment of being stopped — a deliberately unwelcome interruption that must be clear, calm, and not manipulative.

## Primary jobs (Operate mode)
1. **Trust that enforcement is active** — instantly see whether Usage access, Display over other apps, notifications, and battery exemption are ready, and recover when one is off.
2. **Set and adjust per-app daily caps and quiet-hour schedules** — with a 5-minute emergency pass in normal mode, PIN-gated strict mode.
3. **Understand screen time** — Today snapshot, 7/30-day history, streaks, per-app breakdown.

## Differentiator
One `specialUse` foreground service polls `UsageStatsManager` about once per second only while the screen is on and unlocked, plus exact one-shot timers for boundaries. No Accessibility permission, no wake locks; the only network use is an on-tap update check against GitHub Releases. One silent ongoing notification.

## Constraints (locked)
- Native Kotlin + Jetpack Compose app UI; XML Views for the full-screen `BlockActivity` (normal and strict).
- Compose BOM `2026.06.01` → `material3 1.4.0` (last versions compatible with AGP 8.x / compileSdk 36; newer AndroidX requires AGP 9.1+). Dependency upgrades are explicit work.
- Both Compose and XML block UI share `res/values/colors.xml` via `ui/theme/Theme.kt` — any palette change must update both.
- Material 3 governs navigation, components, insets, touch targets (48dp), and system Back; brand expresses through color roles, type scale, shape, and motion.
- Dark and light schemes are both first-class; honor system font scale and Remove Animations.
- Screenshots for review come from a connected device or emulator via `adb exec-out screencap`, never a browser.
- Daycap is not tamper-proof; strict mode adds friction, not security. Copy must not claim otherwise.

## Surface mode
**Operate.** Familiarity is a feature. The visual world contributes type, palette, density, and one signature move — never the navigation model or controls. Signature move should live on Today / the block screen and explain time or limits; motion confirms state and never delays a block.

## Key screens
- Today (default landing: protection state, setup, streak, tracked time, compact limits summary)
- Limits (rule list, add app)
- Insights (7/30-day toggle, chart, streak dots, app breakdown)
- Settings (appearance, permissions, strict mode, PIN, diagnostics, updates)
- `BlockActivity` (normal + strict)
- Onboarding, AppPicker, RuleEditor, AppInsights, Rule/Schedule editor

## Design sources in this project
- `DESIGN.md` — visual system and design rules
- `docs/PLAN.md` — architecture and locked product decisions
