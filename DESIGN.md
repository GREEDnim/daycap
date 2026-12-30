# Daycap — Design System: Signal Dot

**Chosen direction:** Signal Dot (chosen by the user on 2026-12-29 from three device-proportioned comps).
**Mode:** Operate. **Platform:** Android / Jetpack Compose + shared XML block UI. **Baseline:** Compose BOM `2025.06.01` (`material3 1.3.2`).

## Concept
A technical, monochrome instrument built for a Nothing Phone (2a). Near-black and paper-white surfaces separated by hairlines; typography and a 24-cell dot matrix carry the hierarchy instead of stacked rounded cards. One signal colour (red) is reserved exclusively for over-limit, danger, and broken protection — never decoration. The wordmark, status dot, and time matrix form the one memorable move.

## Colour tokens (`res/values/colors.xml`)

| Token role | Dark | Light | Use |
|---|---|---|---|
| `daycap_background` | `#0A0A0B` | `#F3F3F0` | Screen ground |
| `daycap_surface` | `#121214` | `#FFFFFF` | Raised surface / nav bar |
| `daycap_surface_variant` | `#1C1C1F` | `#E6E6E2` | Controls, secondary fill |
| `daycap_ink` | `#F2F2F0` | `#101012` | Primary text, active dot, primary action fill |
| `daycap_muted` | `#8E8E93` | `#5C5C61` | Secondary text (≥ 6:1 contrast) |
| `daycap_outline` | `#2E2E31` | `#D0D0CC` | Hairline dividers and functional borders |
| `daycap_accent` | `#F2F2F0` | `#101012` | Primary action / selection = high-contrast ink, not a hue |
| `daycap_on_accent` | `#0A0A0B` | `#FFFFFF` | Text on primary action |
| `daycap_accent_soft` | `#202023` | `#E4E4E0` | Selected nav indicator, tonal container |
| `daycap_on_accent_soft` | `#F2F2F0` | `#101012` | Text on tonal container |
| `daycap_coral` | `#FF453A` | `#C42B1C` | Signal: over limit, danger, protection off |
| `daycap_dot_off` | `#2A2A2D` | `#D6D6D1` | Inactive matrix cell |
| `daycap_signal_soft` | `#331514` | `#FBE6E3` | Tinted alert background |

Material roles in `Theme.kt` map `primary`→`daycap_accent`, `error`→`daycap_coral`, `surfaceContainer*` to deliberate luminance steps. No Dynamic Color: a fixed identity is part of the product's character. Both light and dark schemes are first-class.

## Typography (`ui/theme/Type.kt`)
- **Space Grotesk** (variable, OFL) — display, headlines, titles, body, buttons.
- **IBM Plex Mono** (Light 300 / Regular 400 / Medium 500 / SemiBold 600, OFL) — tabular numerals, status labels, section eyebrows, monospace metadata.
- All numbers use `fontFeatureSettings = "tnum"` so live counts don't jitter.
- Full Material type scale defined (no hand-picked `sp` per screen). Large jump between `displayLarge` (56sp hero readout) and body (14–16sp); labels are 10–13sp mono with tracked letter-spacing.

## Shape (`MaterialTheme.shapes`)
Committed to a rectilinear technical language: `extraSmall 2dp`, `small 4dp`, `medium 6dp`, `large 8dp`, `extraLarge 10dp`. Never the old uniform 22dp rounded card. Hairline dividers and proximity group content; containers are used sparingly.

## Signature move — the 24-cell time matrix
Today's hero shows tracked time in large light mono numerals above a 24-cell dot matrix representing the 24-hour day. Filled cells = elapsed; the signal cell marks an over-limit moment; empty cells = remaining. Used in the normal/strict block screen as a compact variant so the vocabulary carries through enforcement. Animate cell fill incrementally (`animate*AsState` / `AnimatedVisibility`) with gentle spring; keep the block screen instant.

## Layout & hierarchy
- **One focal point per screen.** Today leads with the time readout + matrix; protection status is a single hairline alert row (never a nested card with a pill and duplicate label).
- **No eyebrow above every screen title.** Top row = `DAYCAP` wordmark + single status dot/label; title + date follow.
- **Sections are ruled lines**, not boxed cards. Groups use the 4dp spacing scale (4 / 8 / 12 / 16 / 24 / 32 / 48dp) with tight within-group and generous between-group spacing.
- **Bottom navigation** uses a small square active indicator and monochrome icons, not the stock M3 selected pill. 48dp minimum touch targets.
- **No `‹ Back` text glyph**: use `Icons.AutoMirrored.Filled.ArrowBack` / system Back.

## Motion
- State feedback 150–250ms; layout/overlay transitions 300ms; exit faster than entrance. Prefer springs over linear; no bounce on routine actions.
- One authored moment: the dot matrix filling as the day progresses / status dot calming when protection becomes active.
- **Block screen is instant** — no entrance animation delaying enforcement.
- Honor system Reduce Motion (`crossfade`/instant cut; keep colour/icon state changes).

## Content & states
- Plain, concrete copy. No manifesto footers or slogans ("no account · no network · no polling loop", "local only"), no implementation jargon (event-driven, polling loop, overlay internals) in user-facing text. Say what the app does and what the user can do next; keep privacy facts as a simple sentence in Settings → About. Use "daily limit" rather than "cap", "Usage access" / "Display over other apps" as the setting names, and keep strict mode's friction-not-security truth in docs.
- Every interactive element has default / pressed / disabled / selected / error states and 48dp targets.
- Verify light + dark, font scale 1.3, long labels, empty state (no rules), and degraded protection state on the Nothing Phone (2a) via `adb exec-out screencap`.

## Font licences
SIL Open Font License 1.1 — copies in `docs/font-licenses/`.

## Launcher icon & splash
- **Icon — Matrix Lock** (`drawable/ic_launcher_foreground.xml`): solid shackle over a 6×4 = 24-cell body (the same 24 hours as the Today matrix), 2×2 keyhole in signal red; background `#0A0A0B` (`ic_launcher_background`). Geometry kept inside the 66dp safe zone.
- **Monochrome layer** (`drawable/ic_launcher_monochrome.xml`): shackle + body cells only, keyhole cells omitted so the themed icon shows a transparent keyhole.
- **Splash**: always-dark brand moment (`#0A0A0B`). System splash only via `Theme.Daycap.Splash` (`androidx.core:core-splashscreen`) with the animated vector `ic_splash_animated` (shackle → body rows → red keyhole). No in-app splash overlay. Reference comps: `docs/design/`.
