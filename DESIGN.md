# Daycap — Design System: Signal Dot

**Chosen direction:** Signal Dot (chosen by the user on 2026-12-29 from three device-proportioned comps).
**Mode:** Operate. **Platform:** Android / Jetpack Compose + shared XML block UI. **Baseline:** Compose BOM `2026.06.01` (`material3 1.4.0`).

## Concept
A technical, monochrome instrument built for Android devices. Near-black (dark) and warm paper (light) surfaces grouped into tonal 14dp cards with soft hairlines; a 24-cell dot matrix and mono numerals carry the hierarchy. One signal colour (red) is reserved exclusively for over-limit, danger, and broken protection — never decoration. The wordmark, status dot, and time matrix form the one memorable move.

## Colour tokens (`res/values/colors.xml`)

| Token role | Dark | Light | Use |
|---|---|---|---|
| `daycap_background` | `#08080A` | `#F5F4EF` | Screen ground (near-black / warm paper) |
| `daycap_surface` | `#121216` | `#FFFFFF` | Tonal cards, floating dock |
| `daycap_surface_variant` | `#1B1B21` | `#ECEBE3` | Segmented tracks, pills, icon tiles |
| `daycap_ink` | `#F5F5F2` | `#131315` | Primary text, active ribbon bars, primary fill |
| `daycap_muted` | `#9A9AA5` | `#62626A` | Secondary text |
| `daycap_outline` | `#23232A` | `#E2E1D9` | Card borders, dividers, hairlines |
| `daycap_accent` | `#F5F5F2` | `#131315` | Primary action / selection = high-contrast ink |
| `daycap_on_accent` | `#08080A` | `#FFFFFF` | Text on primary action |
| `daycap_accent_soft` | `#1B1B21` | `#ECEBE3` | Selected rail pill, tonal container |
| `daycap_on_accent_soft` | `#F5F5F2` | `#131315` | Text on tonal container |
| `daycap_coral` | `#FF5B4D` | `#C42B1C` | Signal: over limit, danger, protection off |
| `daycap_dot_off` | `#202027` | `#E4E3DB` | Inactive ribbon / matrix cell |
| `daycap_signal_soft` | `#2A1412` | `#F8E4E0` | Tinted alert / signal pill background |
| `daycap_hero_top` / `_bottom` | `#18181D`→`#111115` | `#FFFFFF`→`#FAF9F5` | Hero panel gradient |

Material roles in `Theme.kt` map `primary`→`daycap_accent`, `error`→`daycap_coral`, `surfaceContainer*` to deliberate luminance steps. No Dynamic Color: a fixed identity is part of the product's character. Both light and dark schemes are first-class.

## Typography (`ui/theme/Type.kt`)
- **Space Grotesk** (variable, OFL) — display, headlines, titles, body, buttons.
- **IBM Plex Mono** (Light 300 / Regular 400 / Medium 500 / SemiBold 600, OFL) — tabular numerals, status labels, section eyebrows, monospace metadata.
- All numbers use `fontFeatureSettings = "tnum"` so live counts don't jitter.
- Full Material type scale defined (no hand-picked `sp` per screen). `displayLarge` 46sp mono hero readout, `displayMedium` 34sp page title, body 13.5–15sp; mono labels 10.5–12.5sp, with ALL-CAPS reserved for eyebrows and pills (sentence-case section titles use Space Grotesk Semibold 13sp).

## Spacing (`ui/theme/Theme.kt` `Space`)
4dp base scale: `xs 4`, `sm 8`, `md 12`, `lg 16`, `xl 24`, `xxl 32`, `xxxl 48`.
- **Screen gutters:** 20dp horizontal, 16dp vertical (Onboarding uses 24dp horizontal).
- **Top-level header stack:** wordmark → 12dp → page title → 4dp → subtitle → 12–16dp → first card.
- **Cards (`DaycapCard` / `StatCard`):** 16dp horizontal × 12dp vertical padding; `HeroCard` 16dp all around.
- **Stack rhythm:** 12dp between cards within a group, 16dp before a new section header, 32dp bottom breathing room.
- **Rows:** 12dp vertical padding, 12dp icon↔text gap, 4dp title↔description gap.
- Micro geometry (line widths, dot sizes, progress 4dp, pill heights) is exempt from the spacing scale.

## Shape (`MaterialTheme.shapes`)
Committed to a refined rectilinear language: `extraSmall 6dp`, `small 10dp` (controls/buttons), `medium 12dp`, `large 14dp` (cards), `extraLarge 16dp`. Status pills are fully rounded; cards use 14dp corners with a 1dp hairline border.

## Signature move — the 24-cell time matrix
Today's hero shows tracked time in large light mono numerals above a 24-cell dot matrix representing the 24-hour day. Filled cells = elapsed; the signal cell marks an over-limit moment; empty cells = remaining. Used in the normal/strict block screen as a compact variant so the vocabulary carries through enforcement. Animate cell fill incrementally (`animate*AsState` / `AnimatedVisibility`) with gentle spring; keep the block screen instant.

## Layout & hierarchy
- **One focal point per screen.** Today leads with tracked time + matrix; protection status is a prominent tonal card (tappable when attention is needed), not a caption in the header.
- **Top row** = `DAYCAP` wordmark + date on top-level screens (status dot on secondary screens).
- **Tonal cards group content** (14dp corners, 1dp hairline, 12–13dp padding); section titles are sentence-case Space Grotesk semibold with an optional mono uppercase action. Dividers are inset and used inside cards.
- **Floating capsule dock** on compact widths — a translucent lift-off pill with the active tab expanded to an ink pill (icon + label) and inactive tabs icon-only; rail keeps tonal pills. Icons are thin geometric strokes in `DaycapIcons` (dots, rules, bars, sliders). 48dp targets.
- **Hour-activity ribbon** — Today's 24 bars vary by actual hourly usage (`UsageStatsRepository.refreshHourlyUsage`), the current hour in signal red. Replaces the flat uniform matrix while keeping the 24-cell DNA.
- **Icon tiles** (`IconTile`) give Settings rows and permission rows a 32/30dp tonal square with thin-stroke icon; alert rows carry a signal-tinted border; hero card uses the two-stop gradient + soft shadow.
- **Appearance** — `Settings → Appearance: System / Light / Dark`, persisted in DataStore; Light is a warm paper palette (not an inverted dark), Dark stays near-black. `UiModeManager.setApplicationNightMode` keeps the XML block screen in sync (API 31+).
- **No `‹ Back` text glyph**: use `Icons.AutoMirrored.Filled.ArrowBack` / system Back.

## App icon & splash
- **Time Slice** — 108dp adaptive icon on `#08080A`: an ink day-dial disc missing its top-right quarter, with a single signal-red dot at the centre. Monochrome layer is the same three-quarter dial silhouette for themed icons.
- **Splash AVD (~0.72s)** — a 24-dot day ring lights up clockwise around the dial (8 groups of 3 dots, 42ms apart) while the dial scales/fades in; a background-dark quarter wedge sweeps 180° and settles into the top-right cut; the red dot pops in at the centre; the dial gives a 3% click pulse while a red signal ring expands and fades. All content sits inside Android's 36dp safe circle (dial r26, ring r32.4) so the mask never clips.
- **Wordmark** — `windowSplashScreenBrandingImage` (values-v31 theme) shows `DAYCAP•` in IBM Plex Mono with the signal dot at the bottom of the system splash. `windowSplashScreenAnimationDuration` 720ms; cold-start splash held ~740ms via `setKeepOnScreenCondition` (also waits for settings); warm/recents starts skip the hold.

## Motion
- Floating dock: fixed equal slots — one shared ink pill glides between tabs (spring damping 0.84, stiffness 420); content colors crossfade (220ms); press scale 0.95 spring; no resizing/shifting labels. Tab switches fade (190ms in / 130ms out); detail pushes fade+slide.
- Data transitions: hour ribbon + sparkline bars spring to height; chart bars grow 420ms; selected-day callout scales/fades + slides between bars; callout detail uses AnimatedContent + SizeTransform; streak dots crossfade; alert strip, Settings diagnostics, ScheduleEditor section, and RuleEditor error strip expand/collapse; segmented controls crossfade their selected pill; feed lists animate item placement.
- State feedback 150–250ms; layout/overlay transitions 300ms; exit faster than entrance. Prefer springs over linear; no bounce on routine actions.
- One authored moment: the dot matrix filling as the day progresses / status dot calming when protection becomes active.
- **Block screen is instant** — no entrance animation delaying enforcement.
- Honor system Reduce Motion (`crossfade`/instant cut; keep colour/icon state changes).

## Content & states
- Plain, concrete copy. No manifesto footers or slogans ("no account · no network · no polling loop", "local only"), no implementation jargon (event-driven, polling loop, overlay internals) in user-facing text. Say what the app does and what the user can do next; keep privacy facts as a simple sentence in Settings → About. Use "daily limit" rather than "cap", "Usage access" / "Display over other apps" as the setting names, and keep strict mode's friction-not-security truth in docs.
- Every interactive element has default / pressed / disabled / selected / error states and 48dp targets.
- Verify light + dark, font scale 1.3, long labels, empty state (no rules), and degraded protection state on a connected device via `adb exec-out screencap`.

## Font licences
SIL Open Font License 1.1 — copies in `docs/font-licenses/`.

## Launcher icon & splash
- **Icon — Matrix Lock** (`drawable/ic_launcher_foreground.xml`): solid shackle over a 6×4 = 24-cell body (the same 24 hours as the Today matrix), 2×2 keyhole in signal red; background `#0A0A0B` (`ic_launcher_background`). Geometry kept inside the 66dp safe zone.
- **Monochrome layer** (`drawable/ic_launcher_monochrome.xml`): shackle + body cells only, keyhole cells omitted so the themed icon shows a transparent keyhole.
- **Splash**: always-dark brand moment (`#0A0A0B`). System splash only via `Theme.Daycap.Splash` (`androidx.core:core-splashscreen`) with the animated vector `ic_splash_animated` (shackle → body rows → red keyhole). No in-app splash overlay. Reference comps: `docs/design/`.
