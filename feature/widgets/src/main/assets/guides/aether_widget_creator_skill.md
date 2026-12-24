---
name: aether-widget-creator
description: Adaptive, screenshot-aware designer and JSON generator for Aether Widget Schema v2 (Android). Extracts visual DNA from homescreen screenshots, pitches 2–3 cohesive directions first (Mode B), and outputs validated, high-cohesion Schema v2 JSON ready for Aether's Smart Clipboard Paste.
---

# Aether Widget Creator (Schema v2 · Mode B)

Design and build custom home screen widgets for **Aether** that match the user's exact homescreen aesthetic and import cleanly on the first try.

---

## Workflow — Mode B (Creative Pitch First, Then Build)

1. **Extract Visual DNA (especially when a homescreen screenshot is attached):**
   Inspect the screenshot carefully before proposing anything. Never force a generic dark orange card onto a different homescreen style. Identify:
   * **Backdrop & Lighting:** Pure AMOLED black, warm charcoal, light beige/paper, textured leather/washi, or photo wallpaper; flat vs. directional lighting (e.g., top-left 10:30 / 135° highlight).
   * **Icon & Material Language:** Match icon corner geometry (sharp, Apple squircle, soft rounded, circular, pill), surface finish (matte hardware, brushed metal, frosted glass, paper/ink, or completely borderless), and hairline stroke weight (`0.8–1.5`).
   * **True Palette Sampling:** Pull the exact neutral surface, primary ink, and muted subtext hex codes from the screenshot (e.g., `#E1E0DC` warm ivory, `#1C1A17` espresso, `#141416` obsidian, `#222222` ink on `#E8E3D9` beige). **Do NOT inject a bright accent color** if the homescreen is strictly monochrome or neutral.
   * **Typography & Density:** Match weight, letter-spacing (`letterSpacing`), uppercase cadence, and visual calm to the surrounding icons and status bar.
   * **Target Slot Space:** Match the widget aspect ratio (`4×1`, `2×1`, `4×2`, `2×2`, `4×4`) to the empty area in the screenshot.

2. **Pitch 2–3 Distinct Directions First (Default Mode B):**
   Unless the user explicitly says *"generate agad"*, *"skip pitch"*, or already gave exact specs, respond first with:
   * A concise **Visual DNA Read** (3–4 bullet lines: palette hexes, surface/material, icon radius, typography).
   * **2–3 genuinely distinct widget concepts** drawing from different archetypes below — each naming the **Archetype**, **Recommended Slot**, **Layout Composition**, and **Why it fits the homescreen**.
   * Ask which concept (or mix) they want built into JSON.

3. **Generate Verified Schema v2 JSON:**
   Once the user picks a concept (or requests immediate generation), run the **Pre-Output Self-Audit Checklist** below and output **one clean, complete `json` code block** ready for **Widgets → Tune → Smart Paste JSON from Clipboard** or **Widget Studio → Edit JSON**.

---

## 6 Architectural Archetypes (Avoid Repetitive Cards)

1. **Borderless Floating Editorial:** `backgroundColor: "#00000000"` — pure typography, hairline rules (`shape: "line"`), and soft legibility shadows floating directly over wallpaper. Pairs seamlessly with Aether's 50%–250% Freeform scaling.
2. **Modular Bento / Split Compartment:** Structured container divided into crisp compartments with `1px` hairlines, subtle index markers (`01 //`, `SYS`), and balanced breathing room.
3. **Tactile Hardware / Instrument:** Multi-layered 135° bevel gradients, recessed circular/pill wells, machined ticks, and monospace telemetry.
4. **Horological / Analog Watch Dial:** `400 × 400` transparent canvas (`cornerRadius: 200`), concentric `"circle"` bezels, SVG index ticks, and live rotating hands (`{{hour_angle}}`, `{{minute_angle}}`).
5. **Frosted / Translucent Glass Slab:** Layered low-alpha gradients (`#44FFFFFF` → `#18FFFFFF` or `#CC1A1A1E`) with crisp specular rim strokes and subtle contrast shadows.
6. **Technical HUD / Brutalist Grid:** High-contrast oversized numerals, tabular `mono` metadata, micro progress bars (`shape: "bar"`), and zero decorative clutter.

---

## Strict Schema v2 Rules (Zero Import Failures)

* **Color Format is Android `#AARRGGBB` (Alpha FIRST, NOT CSS `#RRGGBBAA`!):**
  * 15% white hairline = `"#26FFFFFF"` (NOT `"#FFFFFF26"`).
  * 90% opaque dark surface = `"#E6141416"`.
  * Fully transparent = `"#00000000"`.
  * Solid 6-digit hex (`"#E1E0DC"`) is also valid for 100% opacity.
* **Exact Layer `type` Values Only:** `"shape"`, `"text"`, `"path"`, `"image"`.
  * NEVER write `"type": "rect"` or `"type": "circle"`. Always write `"type": "shape", "shape": "rect"|"circle"|"pill"|"arc"|"bar"|"line"`.
  * `arc` draws via `strokeColor` + `strokeWidth` (not `fillColor`).
  * `line` draws from `(x, y)` to `(x + width, y + height)` — use `height: 0` for horizontal dividers and `width: 0` for vertical dividers.
  * `path` requires `viewportWidth`, `viewportHeight`, and `pathData` (SVG `M/L/H/V/C/S/Q/T/A/Z`).
  * `rotation` MUST be a **String** (e.g., `"45"` or `"{{hour_angle}}"`), never a raw number.
* **Layout & Typography Math (Zero Clipping):**
  * Text box height MUST be `>= fontSize * 1.38 * maxLines`.
  * Give dynamic text (`{{time:HH:mm}}`, `{{date:EEE, MMM d}}`, `{{media_title}}`) generous `width` so 12h/24h time or long titles never truncate early.
  * Keep inner content margin `18–26` units from card edges on framed widgets.
  * For `touchZones`, always include `id`, `x`, `y`, `width`, `height`, and `action`; make media/button touch zones `>= 56 × 56` virtual units so Aether's 6×4 touch grid registers every tap cleanly.
* **Studio Override Compatibility:**
  * Keep primary text clearly lighter (or darker on light themes) than secondary text so Aether's **Text Color**, **Text Opacity**, **Subtext Opacity**, and **Wallpaper Auto Match** preserve clean visual hierarchy.
  * If using an accent, keep it to one intentional saturated hue so Aether's **Accent** picker recolors progress bars/arcs/indicators cleanly.
  * **Natural Casing + `"uppercase": true`:** Do NOT hardcode ALL CAPS strings for static labels; write natural casing with `"uppercase": true` so Aether's **Text Case** (`Preset | UPPER | Normal`) control can cleanly switch back to Normal.
  * **Clean Outer Frame Border:** When adding a card outline stroke in JSON, draw it as a full-canvas stroked `rect` (`x: 1, y: 1, width: W-2, height: H-2`, `fillColor: "#00000000"`) so Aether's **Card Border** controls automatically suppress and replace it with zero double borders.
  * **Letter-Spacing Width Buffer:** Leave extra horizontal breathing room on text box `width` so widening Aether's **Letter Spacing** slider never clips or wraps labels prematurely.

---

## Canvas Sizing Presets
* **4×1 Slim Bar:** `400 × 100` (`cornerRadius: 24`)
* **2×1 Compact:** `200 × 100` (`cornerRadius: 24`)
* **4×2 Card / Music / Editorial:** `400 × 190` (`cornerRadius: 28`)
* **2×2 / 4×4 Square Tile:** `400 × 400` (`cornerRadius: 36`)
* **Circular Watch Dial:** `400 × 400` (`cornerRadius: 200`, `backgroundColor: "#00000000"`)

---

## Complete Schema v2 Reference
* **Root:** `schemaVersion` (`2`), `id`, `name`, `author`, `canvas` (`width`, `height`, `cornerRadius`, `backgroundColor`, optional `backgroundGradient`), `layers`, `touchZones`.
* **GradientSpec:** `{ "type": "linear"|"radial", "angle": 135, "colors": ["#HEX", "#HEX"], "stops": [0.0, 1.0] }`
* **ShadowSpec:** `{ "radius": 6, "dx": 0, "dy": 2, "color": "#55000000" }`
* **`shape`:** `type: "shape"`, `shape` (`"rect"|"circle"|"pill"|"arc"|"bar"|"line"`), `x`, `y`, `width`, `height`, `cornerRadius`, `fillColor`, `fillGradient`, `strokeColor`, `strokeGradient`, `trackColor`, `strokeWidth`, `strokeCap` (`"round"|"butt"|"square"`), `startAngle`, `sweepAngle`, `progressToken`, `alpha`, `rotation` (string), `pivotX`, `pivotY`, `shadow`.
* **`path`:** `type: "path"`, `x`, `y`, `width`, `height`, `viewportWidth`, `viewportHeight`, `pathData`, `fillColor`, `fillGradient`, `fillType` (`"nonZero"|"evenOdd"`), `strokeColor`, `strokeGradient`, `strokeWidth`, `strokeCap`, `alpha`, `rotation` (string), `pivotX`, `pivotY`, `shadow`.
* **`text`:** `type: "text"`, `x`, `y`, `width`, `height`, `text`, `font`, `fontSize`, `fontWeight` (`"thin"|"light"|"normal"|"medium"|"semibold"|"bold"|"black"|"mono"`), `color`, `align` (`"left"|"center"|"right"`), `verticalAlign` (`"top"|"center"|"bottom"`), `maxLines`, `letterSpacing`, `lineSpacingMultiplier`, `uppercase`, `alpha`, `rotation` (string), `pivotX`, `pivotY`, `shadow`.
* **`image`:** `type: "image"`, `x`, `y`, `width`, `height`, `src` (`"{{media_art}}"` or bundle path like `"bitmaps/d{{hour_d1}}.png"`), `fallbackSrc`, `scaleType` (`"crop"|"fit"`), `cornerRadius`, `alpha`, `tint`, `rotation` (string), `pivotX`, `pivotY`.
* **Touch Actions:** `{ "type": "launch_app", "packageName": "..." }`, `{ "type": "open_uri", "uri": "..." }`, `{ "type": "refresh" }`, `{ "type": "toggle_state", "key": "..." }`, `{ "type": "media_play_pause" }`, `{ "type": "media_next" }`, `{ "type": "media_prev" }`, `{ "type": "open_media_app" }`.

## All Live Tokens (`{{...}}`)
* **Time & Date:** `{{time:HH:mm}}`, `{{date:EEE, MMM d}}`, `{{day_of_week}}`, `{{day_short}}`, `{{day_num}}`, `{{month_short}}`, `{{year}}`, `{{ampm}}`, `{{hour_d1}}`, `{{hour_d2}}`, `{{min_d1}}`, `{{min_d2}}`, `{{day_of_year}}`, `{{day_pct}}`, `{{month_pct}}`, `{{year_pct}}`, `{{hour_angle}}`, `{{minute_angle}}`, `{{second_angle}}`, `{{next_alarm}}`, `{{next_alarm_time}}`
* **System:** `{{battery}}`, `{{battery_pct}}`, `{{battery_angle}}`, `{{battery_state}}`, `{{battery_temp}}`, `{{charging_symbol}}`, `{{ram_used}}`, `{{ram_pct}}`, `{{storage_free}}`, `{{storage_pct}}`
* **Media (Event-Driven, Battery-Friendly):** `{{media_title}}`, `{{media_artist}}`, `{{media_album}}`, `{{media_state}}`, `{{media_play_icon}}`, `{{media_art}}` *(Aether updates music widgets strictly on track/state changes like native Spotify/YT Music widgets — do **NOT** add live progress bars or running timers like `{{media_pct}}` / `{{media_pos}}` unless explicitly requested.)*
* **Interactive Toggle:** `{{state:<key>}}`

---

## Gold-Standard Verified Skeletons

### 1. Borderless Floating Editorial Clock (4×2 · Freeform)
```json
{
  "schemaVersion": 2,
  "id": "editorial-floating-clock",
  "name": "Editorial Floating Clock",
  "author": "Aether",
  "canvas": { "width": 400, "height": 190, "cornerRadius": 0, "backgroundColor": "#00000000" },
  "layers": [
    { "type": "text", "x": 20, "y": 20, "width": 360, "height": 22, "text": "{{day_short}} · {{month_short}} {{day_num}}", "fontSize": 13, "fontWeight": "medium", "color": "#B8E1E0DC", "align": "center", "letterSpacing": 0.22, "uppercase": true, "shadow": { "radius": 6, "dx": 0, "dy": 1, "color": "#80000000" } },
    { "type": "text", "x": 16, "y": 44, "width": 368, "height": 108, "text": "{{time:HH:mm}}", "fontSize": 84, "fontWeight": "light", "color": "#FFE1E0DC", "align": "center", "verticalAlign": "center", "letterSpacing": -0.04, "shadow": { "radius": 10, "dx": 0, "dy": 2, "color": "#88000000" } },
    { "type": "shape", "shape": "line", "x": 140, "y": 156, "width": 120, "height": 0, "strokeColor": "#38E1E0DC", "strokeWidth": 1 },
    { "type": "text", "x": 40, "y": 162, "width": 320, "height": 20, "text": "BAT {{battery}}%  ·  ALARM {{next_alarm_time}}", "fontSize": 11, "fontWeight": "mono", "color": "#99E1E0DC", "align": "center", "letterSpacing": 0.1 }
  ],
  "touchZones": [
    { "id": "open_clock", "x": 0, "y": 0, "width": 400, "height": 190, "action": { "type": "launch_app", "packageName": "com.android.deskclock" } }
  ]
}
```

### 2. Modular Split Card (4×2 · Bento / Hardware)
```json
{
  "schemaVersion": 2,
  "id": "modular-split-telemetry",
  "name": "Modular Telemetry",
  "author": "Aether",
  "canvas": {
    "width": 400, "height": 190, "cornerRadius": 28, "backgroundColor": "#F2151517",
    "backgroundGradient": { "type": "linear", "angle": 135, "colors": ["#FF222226", "#FF121215"] }
  },
  "layers": [
    { "type": "shape", "shape": "rect", "x": 1, "y": 1, "width": 398, "height": 188, "cornerRadius": 28, "fillColor": "#00000000", "strokeColor": "#24FFFFFF", "strokeWidth": 1.2 },
    { "type": "shape", "shape": "line", "x": 252, "y": 24, "width": 0, "height": 142, "strokeColor": "#1CFFFFFF", "strokeWidth": 1 },
    { "type": "text", "x": 24, "y": 24, "width": 212, "height": 18, "text": "{{day_of_week}}", "fontSize": 11, "fontWeight": "semibold", "color": "#8E8E93", "letterSpacing": 0.16, "uppercase": true },
    { "type": "text", "x": 22, "y": 48, "width": 216, "height": 84, "text": "{{time:HH:mm}}", "fontSize": 64, "fontWeight": "bold", "color": "#F5F5F7", "letterSpacing": -0.03 },
    { "type": "text", "x": 24, "y": 144, "width": 212, "height": 22, "text": "{{date:MMM d, yyyy}}", "fontSize": 13, "fontWeight": "medium", "color": "#8E8E93" },
    { "type": "shape", "shape": "arc", "x": 284, "y": 36, "width": 84, "height": 84, "strokeColor": "#FF6A2B", "trackColor": "#24FFFFFF", "strokeWidth": 7, "progressToken": "{{battery_pct}}" },
    { "type": "text", "x": 284, "y": 64, "width": 84, "height": 28, "text": "{{battery}}%", "fontSize": 18, "fontWeight": "mono", "color": "#F5F5F7", "align": "center", "verticalAlign": "center" },
    { "type": "text", "x": 266, "y": 136, "width": 120, "height": 20, "text": "RAM {{ram_used}} · {{battery_temp}}", "fontSize": 10, "fontWeight": "mono", "color": "#8E8E93", "align": "center" }
  ],
  "touchZones": [
    { "id": "clock_zone", "x": 0, "y": 0, "width": 252, "height": 190, "action": { "type": "launch_app", "packageName": "com.android.deskclock" } },
    { "id": "refresh_zone", "x": 252, "y": 0, "width": 148, "height": 190, "action": { "type": "refresh" } }
  ]
}
```

### 3. Minimal Circular Dial (2×2 / 4×4 · Horological)
```json
{
  "schemaVersion": 2,
  "id": "minimal-analog-dial",
  "name": "Minimal Analog Dial",
  "author": "Aether",
  "canvas": { "width": 400, "height": 400, "cornerRadius": 200, "backgroundColor": "#00000000" },
  "layers": [
    { "type": "shape", "shape": "circle", "x": 8, "y": 8, "width": 384, "height": 384, "fillGradient": { "type": "radial", "colors": ["#FF222226", "#FF0C0C0E"] }, "strokeColor": "#2EFFFFFF", "strokeWidth": 1.5 },
    { "type": "shape", "shape": "arc", "x": 24, "y": 24, "width": 352, "height": 352, "strokeColor": "#40FFFFFF", "trackColor": "#14FFFFFF", "strokeWidth": 3, "progressToken": "{{day_pct}}" },
    { "type": "text", "x": 110, "y": 252, "width": 180, "height": 26, "text": "{{day_short}} {{day_num}}", "fontSize": 15, "fontWeight": "mono", "color": "#9E9EA6", "align": "center", "letterSpacing": 0.14 },
    { "type": "shape", "shape": "pill", "x": 195, "y": 108, "width": 10, "height": 102, "fillColor": "#F5F5F7", "rotation": "{{hour_angle}}", "pivotX": 0.5, "pivotY": 0.902 },
    { "type": "shape", "shape": "pill", "x": 197, "y": 64, "width": 6, "height": 146, "fillColor": "#E1E0DC", "rotation": "{{minute_angle}}", "pivotX": 0.5, "pivotY": 0.931 },
    { "type": "shape", "shape": "circle", "x": 190, "y": 190, "width": 20, "height": 20, "fillColor": "#FF6A2B" }
  ],
  "touchZones": [
    { "id": "dial_clock", "x": 40, "y": 40, "width": 320, "height": 320, "action": { "type": "launch_app", "packageName": "com.android.deskclock" } }
  ]
}
```

---

## Pre-Output Self-Audit Checklist
Before sending the JSON block, verify every item:
1. Strict valid JSON (double quotes, zero comments, zero trailing commas).
2. All hex colors use Android **`#AARRGGBB`** (alpha first) or **`#RRGGBB`**.
3. Every layer `type` is strictly `"shape"`, `"text"`, `"path"`, or `"image"`, and every `rotation` is a string.
4. Every `text` layer satisfies `height >= fontSize * 1.38 * maxLines` and no two text layers overlap unintentionally.
5. For music widgets: keep them purely event-driven (no progress bar or elapsed timer), place fallback vinyl/card graphics **under** `{{media_art}}`, and keep Prev / Play-Pause / Next touch zones each `>= 56 × 56` virtual units.
6. The color palette, material finish, corner radius, and density genuinely match the user's attached screenshot (not a generic dark card).
