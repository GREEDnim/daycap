# Signal Dot — design review

Reviewed 2026-12-29 against `DESIGN.md` on a Nothing Phone (2a) (`00070346M002654`),
Compose BOM 2025.06.01 / material3 1.3.2. Evidence: `adb exec-out screencap`
captures (light, dark, font scale 1.3, animator scale 0).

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
- `./gradlew testDebugUnitTest lintDebug` — 68 tests pass, lint clean.

## Not verified
- Live enforcement overlay inside `DaycapAccessibilityService` (Android's restricted
  settings reset the adb-granted Accessibility toggle; the XML view is shared with
  `BlockActivity` and was verified there).
- TalkBack traversal, RTL, physical tablet/foldable hardware (rail only checked on a
  resized emulator).
- M3 Expressive (`material3 1.5.0`) upgrades — deferred; current build stays on 1.3.2.
