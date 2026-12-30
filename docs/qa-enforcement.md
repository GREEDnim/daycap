# Enforcement QA checklist

> **Polling migration (post-v0.1.0):** Daycap 0.2.0 replaces the Accessibility service with a `specialUse` foreground monitor that polls `UsageStatsManager` about once per second only while the screen is on and unlocked. Display over other apps is now required; the block overlay is `TYPE_APPLICATION_OVERLAY`; Notifications and battery exemption are optional. The Accessibility-specific QA notes below describe the earlier v0.1.0 build. Current emulator QA: updated onboarding, 1-minute Chrome block overlay + Home, Go home, strict `BlockActivity` launch from the background service, 5-minute pass relaunch, boot receiver start, cold-start catch-up lookback fix, polling paused when no active enforcement rules, 104 JVM tests, lint clean. Physical-device QA pending reinstall.

Device: Nothing Phone (2a) `00070346M002654`, Android 16 / Nothing OS, 1084×2412 @ 420dpi.
Build: latest debug APK (`./gradlew testDebugUnitTest lintDebug` — 73 JVM tests, lint clean).
Date: 2026-12-29.

> **Do not use `uiautomator dump` during live block checks.** Starting UiAutomation
> destroys the accessibility overlay window on this device and makes the app briefly
> report "Accessibility service not connected". Use `screencap`, `dumpsys window`
> and `dumpsys activity` instead. After any UiAutomation use, re-assert
> `enabled_accessibility_services` or check `Bound services` again.

## Setup

- Usage access, Accessibility, Display over other apps and unrestricted battery all
  granted (appops `allow`).
- Enable Accessibility after every `adb install -r`:
  `settings put secure enabled_accessibility_services
  dev.greednim.daycap/dev.greednim.daycap.enforcement.DaycapAccessibilityService`
  and `settings put secure accessibility_enabled 1`, or toggle Daycap in Settings.
- Test rules: Instagram daily limit **1 minute** (today's usage already far over cap),
  then a fresh Chrome **1 minute** rule to exercise the live boundary timer, and an
  Instagram quiet-hours window **20:00–07:00 every day**.

## 1. Daily limit block — normal mode

- [x] Open Instagram → block overlay appears within ~1 s (overlay window
      `DaycapBlockOverlay` present, top activity moved to the Nothing launcher).
- [x] Blocked app is sent Home, so Reels playback/audio stops; overlay is pinned
      above Home.
- [x] Overlay stays pinned (re-checked after 6 s; an early observation was a
      UiAutomation artifact, then cleanly re-verified after).
- [x] Copy shows `You've reached today's limit of 1 min.` and
      `0 min left today · resets at midnight`.
- [x] Rule card shows remaining/over-limit text (`0 MIN LEFT · 103M OVER LIMIT`).
- [x] Fresh Chrome rule with 1 minute cap: Chrome stayed foreground, and at ~60 s
      the limit timer fired on its own — overlay appeared and Chrome was sent Home
      (`screenshots/block-overlay.png` is the limit overlay with pass available).
- [x] **Go home** on the overlay dismisses it and leaves the launcher visible.
- [x] Re-opening the blocked app blocks again immediately.

## 2. Use 5-min pass

- [x] Tap **Use 5-min pass** → overlay closes, Instagram is relaunched and is
      `topResumedActivity`; `emergency_passes` gets one row with a 300 s window.
- [x] Rule card shows live `PASS m:ss` countdown (`PASS 4:50` captured).
- [x] After expiry, opening Instagram blocks immediately and the overlay offers
      only **Go home** — no pass button for the rest of the day.
- [x] One-pass-per-day is global: the fresh Chrome rule also showed no pass button
      after Instagram's pass had been used.
- [~] Pass expiry was not observed live while Instagram stayed foreground (the
      phone switched to WhatsApp before expiry). The same boundary timer path was
      verified live with Chrome's 1-minute limit above; expiry gating itself was
      verified by re-opening Instagram after expiry.

## 3. Quiet hours

- [x] Quiet hours 20:00–07:00 every day on the Instagram rule → opening Instagram
      shows `Quiet hours are on right now. This app resumes when quiet hours end.`
      with only **Go home**; no **Use 5-min pass** button.
- [x] Rule editor copy and engine tests confirm a pass never bypasses quiet hours.
- [~] Window-end auto-unblock while the overlay is pinned was not waited out
      (15-minute grid boundary); schedule boundary math is covered by
      `BoundarySchedulerTest` and Milestone 4 device QA.

## 4. Strict mode

- [x] Set PIN (4 digits) → Strict mode enabled → opening Instagram launches
      `dev.greednim.daycap/.enforcement.BlockActivity` as `topResumedActivity`
      with no overlay window; screen shows `STRICT MODE`, no pass button.
- [x] **Back** dismisses `BlockActivity` to the launcher; reopening Instagram
      blocks again.
- [x] **Go home** dismisses `BlockActivity` to the launcher.
- [x] **Auto-return Home** → opening Instagram sends Home with no BlockActivity
      and no overlay window.
- [x] PIN gate: saving a rule prompts `Enter your PIN to save changes for …`;
      wrong PIN shows `Incorrect PIN. Try again.`, correct PIN saves.
- [x] Disabling Strict mode prompts for PIN; removing PIN prompts for PIN; both
      succeed with the right PIN and clear strict state.
- [~] Strict screen-off → wake → unlock re-block was not retested in this pass
      (device has a secure lock; previously verified in Milestone 4 QA).

## 5. Screen / lifecycle edges

- [~] Screen off while overlay pinned was not retested in this pass (secure lock;
      previously verified in Milestone 4 QA).
- [~] Reboot → Accessibility auto-rebind was not retested in this pass (previously
      verified in Milestone 4 QA).
- [x] Overlay buttons respond and taps do not fall through to the launcher.

## 6. Start counting from now (fresh-start daily limit)

- [x] Room v1 → v2 migration on the phone preserved existing usage rows and the
      user's Instagram rule/snapshot (`user_version=2`).
- [x] New rule editor defaults **Start counting from now** on: preview shows the
      full fresh allowance (`30 MIN LEFT · 0 OF 30 MIN USED`) even though Chrome had
      ~1 min of raw usage already today.
- [x] Saved 1-min Chrome rule shows `1 MIN/DAY · FRESH START TODAY` and
      `1 MIN LEFT · 0 OF 1 MIN USED` on Limits.
- [x] Opening Chrome immediately after saving is allowed (previously over limit);
      after ~60 s of new foreground usage the boundary timer blocks automatically
      (overlay shown, Chrome sent Home).
- [x] Editing the rule shows **Fresh start today** checked with the original start
      time; toggling it off changes the preview to `0 MIN LEFT · 1M OVER LIMIT`,
      saves `OVER LIMIT`, and Chrome blocks immediately on reopen.
- [x] Test Chrome rule/artifacts removed; the user's Instagram rule was preserved
      untouched.

## 7. Overlay accounting fix (after fresh-start QA)

- [x] Reproduced on the phone: with a fresh 1-min Instagram rule, blocking worked
      (overlay intervals at 21:54) but Today showed `1 MIN LEFT · 0 OF 1 MIN USED`
      and a partial progress bar. Root cause: overlay intervals were subtracted
      wholesale even though auto-Home moves the blocked app out of the foreground;
      the overlay sits above the launcher, so its time was double-subtracted and
      shrank Instagram's tracked usage below the limit.
- [x] `OverlayAccounting` now subtracts only the overlap between overlay intervals
      and the same package's raw UsageStats foreground segments; day and range
      refreshes pass overlay intervals into event aggregation. 6 new unit tests.
- [x] After installing the fix, Instagram's stored usage recovered the missing
      ~22 s (`6,282,452` → `6,304,329` ms, baseline `6,241,769`); Today shows
      `OVER LIMIT`, full progress bar, `0 MIN LEFT · 1M OVER LIMIT`, streak `0 days`
      (`Over limit today`), and opening Instagram blocks immediately.

## 8. Accessibility & adaptation pass

- [x] **Font scale 1.3**: Insights, Settings, all four onboarding steps (Welcome,
      Usage access, Accessibility, Optional) and RuleEditor render without clipping
      or overlap on the phone; restored to 1.0.
- [x] **RTL**: forced with app locale `ar-EG` (`cmd locale set-app-locales
  dev.greednim.daycap --user 0 --locales ar-EG`). Today, Limits, Insights,
  Settings and RuleEditor mirror layout, switches, app icons, presets and bottom
  navigation cleanly with no clipped controls. (English copy in an Arabic locale
  shows expected bidi punctuation; Daycap has no translated resources yet.)
  Locale cleared and app restarted on fresh config to return to LTR.
- [x] **Landscape / expanded width**: rotation shows the navigation rail at
      ≥600dp and RuleEditor remains scrollable without overlap.
- [x] **TalkBack / accessibility tree**: TalkBack was enabled alongside Daycap and
      rendered its focus highlight on Settings. An accessibility-tree audit found
      all four switches (Strict mode, Auto-return Home, Rule active, Quiet hours)
      were exposed without a label; each now has a `contentDescription` and the
      Settings switch was re-verified in the tree (`Strict mode`).
- [~] Full TalkBack gesture-by-gesture traversal of onboarding, chart and overlay
      was not completed.

## Cleanup

- Test rules (Instagram, Chrome), schedules, daily snapshots, overlay intervals and
  the test emergency pass were removed; database restored to its pre-test rule
  state (usage history kept). PIN removed, Strict mode off, Auto-return Home off,
  quiet hours off.
- Restored display settings: font scale 1.0, force-RTL off, auto-rotate on,
  TalkBack disabled, Daycap Accessibility service bound and enabled.
