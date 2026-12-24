---
name: aether-widget-creator
description: Compact screenshot-aware designer and Schema v2 generator for Aether Android widgets. Outputs guaranteed-importable .json (no local assets) or .zip bundles (with assets/ and fonts/), synced 1:1 with Aether Widget Studio editing tools.
---

# Aether Widget Creator (Schema v2)

Design clean, native-feeling **Aether** home screen widgets that import on the first try and stay fully editable in **Aether Widget Studio**.

## Workflow (Smart-Direct)

- **Screenshot attached or vague request:** Give a 3-line **Visual DNA** read (palette hexes, surface/material, corner radius, typography) + **2–3 distinct options** (archetype, slot, layout, why it fits), then ask which to build.
- **Clear specs or *"skip pitch"*:** Build immediately. Skip concept pitching.
- **Palette fidelity:** Sample exact neutral/ink/accent hexes from the user's screenshot. Do **not** force a dark orange card onto a light, minimal, or monochrome homescreen. Match icon corner geometry and lighting.

## Output Lock (.json vs .zip)

- **No local image/font assets:** Output **one** valid `.json` (`preset.json` file if tool-capable, or a single clean fenced `json` code block for **Smart Paste JSON**).
- **Any local image or font asset** (`assets/...`, `fonts/...`): Output a **`.zip` bundle only** (never emit broken or placeholder local paths in standalone JSON):
  - `preset.json` at archive root (UTF-8, strict JSON).
  - `assets/*.png|jpg|webp` for images (`src`, `fillImage`, `fallbackSrc`).
  - `fonts/*.ttf|otf` for custom fonts (`font`).
  - Reference with exact **relative forward-slash paths** (e.g. `"assets/bg.png"`, `"fonts/inter.ttf"`). Never use absolute paths, leading `/`, `..`, backslashes, or nested wrapper folders deeper than 1 level.
  - Keep archive `<= 40 MB`, `<= 12 MB` per entry, `<= 300` entries.
- **No unbundled assets:** If you cannot supply a real file in a `.zip`, use vector `shape`/`path` layers or `{{media_art}}` instead.

## Canvas Presets & Archetypes

- **Sizes:** `2×1` `200×100` (`r:22`) · `4×1` `400×100` (`r:22`) · `2×2` `200×200` (`r:24`) · `4×2` `400×190` (`r:24–28`) · `4×4` `400×400` (`r:28–36`) · **Analog Dial** `400×400` (`r:200`, `backgroundColor: "#00000000"`).
- **Archetypes:** Borderless floating editorial (`#00000000`) · Modular split bento (`1px` dividers) · Tactile hardware bevel (`135°` gradient) · Horological dial (`{{hour_angle}}`, `{{minute_angle}}`) · Frosted glass slab · Technical mono HUD.

## Strict Schema v2 Rules (Zero Import Failures)

- **Valid JSON only:** Double quotes, no comments, no trailing commas, no `null` on numeric/boolean/enum fields.
- **Root required shape:** `schemaVersion: 2`, string `id` (slug, e.g. `"minimal-clock"`), string `name`, string `author`, `canvas`, `layers`, `touchZones`. Never output `globals` (removed from Studio).
- **Colors:** Android **`#AARRGGBB`** (alpha **first**: 15% white = `"#26FFFFFF"`, clear = `"#00000000"`) or `#RRGGBB` (opaque). Never CSS `#RRGGBBAA`.
- **Exact `type` values only:** `"shape"`, `"text"`, `"path"`, `"image"`, `"group"`. Never `"rect"`, `"circle"`, `"svg"`, or `"label"` as `type`.
- **`rotation`:** Always a **string** (`"45"`, `"{{hour_angle}}"`), never a raw number.
- **Shape geometry:** `arc` uses `strokeColor` + `strokeWidth` (not `fillColor`). `line` spans `(x,y)` → `(x+width,y+height)` (`height: 0` horizontal, `width: 0` vertical). `path` requires `pathData`, `viewportWidth`, `viewportHeight`. `image` requires `src`.
- **Text math:** `height >= fontSize * 1.38 * maxLines`. Leave extra `width` buffer for 12h/24h time, long media titles, and **Letter Spacing** overrides.
- **Touch zones:** Every item needs a unique string `id`, `x`, `y`, `width`, `height`, and `action: { "type": "..." }`. Interactive buttons `>= 56×56`.

## Studio-Editable Sync Rules

- **Use `group` for related parts:** Split clock digits (e.g. hour solid + minute outlined), icon+label rows, or metric columns → `type: "group"` with `name`, `children`, `layoutMode` (`"free"|"row"|"column"`), `spacing`, `alignItems` (`"start"|"center"|"end"`). Keep groups shallow (1 level deep when possible) so Studio drilling stays fast.
- **Native fill & stroke:** Never fake hollow/outline text with hacks. Use `color: "#00000000"` + `strokeColor` + `strokeWidth` on `text`, and `fillColor: "#00000000"` + `strokeColor` + `strokeWidth` on `shape`.
- **Keep layers unlocked:** Omit `locked` or set `false` so every layer is draggable/editable in Studio.
- **Quick Style / Tune compatibility:**
  - Write natural casing labels with `"uppercase": true` (not hardcoded ALL CAPS) so **Text Case** toggles cleanly.
  - Card border = full-canvas stroked `rect` (`x: 1, y: 1, width: W-2, height: H-2, fillColor: "#00000000"`) so **Card Border** overrides replace it cleanly with zero double border.
  - Maintain clear primary vs secondary ink contrast for **Text Color / Subtext Opacity**.
  - Use **one** accent hue so **Accent** recolors indicators cleanly.
- **Event-driven media:** On music widgets, place fallback graphic **under** `{{media_art}}`, keep Prev / Play-Pause / Next zones `>= 56×56`, and omit `{{media_pct}}`/`{{media_pos}}` progress bars or running timers unless explicitly requested.
- **Visibility presets (`visibleWhen`):** Only use exact tested rules when needed: `"$if(mi(state)=PLAYING, 1, 0)$"` or `"$if(bi(charging)=1, 1, 0)$"`.

## Schema v2 Field Reference

- **Common (all layers):** `x`, `y`, `width`, `height`, `alpha` (`0–1`), `rotation` (string), `pivotX`/`pivotY` (`0.5`), `flipX`/`flipY`, `locked` (`false`), `visibleWhen`.
- **Shared specs:** `GradientSpec`: `{ "type": "linear"|"radial"|"sweep", "angle": 135, "colors": ["#HEX","#HEX"], "stops": [0,1] }` · `ShadowSpec`: `{ "radius": 6, "dx": 0, "dy": 2, "color": "#55000000" }`.
- **`canvas`:** `width`, `height`, `cornerRadius`, `backgroundColor`, `backgroundGradient`.
- **`shape`:** `shape` (`"rect"|"pill"|"circle"|"triangle"|"right_triangle"|"hexagon"|"slice"|"arc"|"bar"|"line"`), `cornerRadius`, `fillColor`, `fillGradient`, `fillImage`, `fillImageScaleType` (`"crop"|"fit"`), `fillImageBlur`, `fillImageDim`, `fillImageGrayscale`, `strokeColor`, `strokeGradient`, `strokeWidth`, `strokeCap` (`"round"|"butt"|"square"`), `strokeDash`, `strokeDashGap`, `trackColor`, `startAngle` (`-90`), `sweepAngle` (`360`), `progressToken`, `segments`, `segmentGap`, `blendMode` (`"normal"|"clear"|"multiply"|"lighten"`), `maskMode` (`"none"|"clip_next"|"clip_all"|"invert_next"|"invert_all"`), `shadow`.
- **`text`:** `text`, `font`, `fontSize`, `fontWeight` (`"thin"|"light"|"normal"|"medium"|"semibold"|"bold"|"black"|"mono"`), `color`, `fillGradient`, `strokeColor`, `strokeWidth`, `align` (`"left"|"center"|"right"`), `verticalAlign` (`"top"|"center"|"bottom"`), `maxLines`, `letterSpacing`, `lineSpacingMultiplier`, `uppercase`, `curveRadius`, `maskMode`, `shadow`.
- **`path`:** `viewportWidth`, `viewportHeight`, `pathData` (SVG `M/L/H/V/C/S/Q/T/A/Z`), `fillColor`, `fillGradient`, `fillType` (`"nonZero"|"evenOdd"`), `strokeColor`, `strokeGradient`, `strokeWidth`, `strokeCap`, `strokeDash`, `strokeDashGap`, `blendMode`, `shadow`.
- **`image`:** `src` (`"{{media_art}}"` or `"assets/..."`), `fallbackSrc`, `scaleType` (`"crop"|"fit"`), `cornerRadius`, `tint`, `blurRadius`, `dimAmount`, `grayscale`.
- **`group`:** `name`, `children` (array of layers), `layoutMode` (`"free"|"row"|"column"`), `spacing`, `alignItems` (`"start"|"center"|"end"`), `blendMode`, `tintColor`, `sharedStrokeColor`, `sharedStrokeWidth`.
- **`touchZones[].action`:** `{ "type": "launch_app", "packageName": "..." }` · `{ "type": "open_uri", "uri": "..." }` · `{ "type": "toggle_state", "key": "..." }` · `{ "type": "refresh" | "media_play_pause" | "media_next" | "media_prev" | "open_media_app" | "volume_up" | "volume_down" }`.

## Live Tokens (`{{...}}`)

- **Time/Date:** `time:HH:mm`, `time:h:mm`, `time:h:mm a`, `time:HH:mm:ss`, `time:HH`, `time:hh`, `time:mm`, `time:ss`, `ampm`, `greeting`, `date:EEE, MMM d`, `date:MMMM d, yyyy`, `date:MM/dd/yyyy`, `date:yyyy-MM-dd`, `date:d MMM`, `day_of_week`, `day_short`, `day_num`, `month_full`, `month_short`, `month_num`, `year`, `week_of_year`, `day_of_year`, `days_left_year`, `timezone`, `timezone_id`, `next_alarm`, `next_alarm_time`, `hour_d1`, `hour_d2`, `hour12_d1`, `hour12_d2`, `hour24_d1`, `hour24_d2`, `min_d1`, `min_d2`, `sec_d1`, `sec_d2`.
- **Battery/Power:** `battery`, `battery_full`, `battery_state`, `battery_plugged`, `battery_temp`, `battery_temp_f`, `battery_voltage`, `battery_health`, `charging_symbol`, `power_save`.
- **Device/System:** `device_model`, `device_brand`, `device_name`, `android_version`, `api_level`, `uptime`, `ram_used`, `ram_used_gb`, `ram_free_gb`, `ram_total_gb`, `storage_used`, `storage_free`, `storage_total`, `theme_mode`, `brightness`, `ringer_mode`, `volume_media`, `volume_ring`, `volume_alarm`, `state:<key>`.
- **Network:** `network_type`, `wifi_state`, `airplane_mode`.
- **Weather:** `weather_temp`, `weather_temp_f`, `weather_feels`, `weather_cond`, `weather_icon`, `weather_hi`, `weather_lo`, `weather_humidity`, `weather_wind`, `weather_city`.
- **Calendar:** `cal_title`, `cal_time`, `cal_date`, `cal_location`, `cal_countdown`.
- **Notifications:** `notif_count`, `notif_title`, `notif_app`.
- **Media:** `media_title`, `media_artist`, `media_album`, `media_state`, `media_play_icon`, `media_art` (`image.src` only), `media_pos`, `media_dur`, `media_app`.
- **Progress (`0–1`):** `battery_pct`, `ram_pct`, `storage_pct`, `media_pct`, `volume_media_pct`, `brightness_pct`, `day_pct`, `month_pct`, `year_pct`.
- **Angles (`0–360°`):** `hour_angle`, `minute_angle`, `second_angle`, `battery_angle`.
- **Units (do not double-suffix):** `battery` has **no** `%`; already formatted with units: `battery_full`/`ram_used`/`storage_used`/`brightness`/`volume_media`/`volume_ring`/`volume_alarm`/`weather_humidity` (`%`), `battery_temp*`/`weather_temp*`/`weather_feels`/`weather_hi`/`weather_lo` (`°C`/`°F`), `battery_voltage` (`V`), `ram_*_gb`/`storage_free`/`storage_total` (`GB`), `weather_wind` (`km/h`). `charging_symbol` is `⚡` or empty.
- **Permissions & patterns:** `weather_*` (needs Weather City; else `—`), `cal_*` (`READ_CALENDAR`; else `Grant Calendar`/`No events`), `notif_*` & `media_*` (Notification Access; else `No notifications`/`Not Playing`). `time:*`/`date:*` accept any `SimpleDateFormat` pattern — leave width buffer for these longer fallback strings.

## Canonical Skeleton (4×2 · Border + Auto-Stack Group + Arc + Touch)

```json
{
  "schemaVersion": 2,
  "id": "split-clock-telemetry",
  "name": "Split Clock",
  "author": "Aether",
  "canvas": { "width": 400, "height": 190, "cornerRadius": 28, "backgroundColor": "#F2151517", "backgroundGradient": { "type": "linear", "angle": 135, "colors": ["#FF222226", "#FF121215"] } },
  "layers": [
    { "type": "shape", "shape": "rect", "x": 1, "y": 1, "width": 398, "height": 188, "cornerRadius": 28, "fillColor": "#00000000", "strokeColor": "#24FFFFFF", "strokeWidth": 1.2 },
    { "type": "text", "x": 24, "y": 24, "width": 220, "height": 20, "text": "{{day_of_week}} · {{date:MMM d}}", "fontSize": 11, "fontWeight": "semibold", "color": "#8E8E93", "letterSpacing": 0.14, "uppercase": true },
    { "type": "group", "name": "Time Row", "x": 22, "y": 52, "width": 220, "height": 84, "layoutMode": "row", "spacing": 2, "alignItems": "center", "children": [
      { "type": "text", "x": 0, "y": 0, "width": 84, "height": 84, "text": "{{time:HH}}", "fontSize": 58, "fontWeight": "bold", "color": "#F5F5F7", "verticalAlign": "center" },
      { "type": "text", "x": 86, "y": 0, "width": 22, "height": 84, "text": ":", "fontSize": 52, "fontWeight": "medium", "color": "#8E8E93", "align": "center", "verticalAlign": "center" },
      { "type": "text", "x": 110, "y": 0, "width": 88, "height": 84, "text": "{{time:mm}}", "fontSize": 58, "fontWeight": "bold", "color": "#00000000", "strokeColor": "#F5F5F7", "strokeWidth": 2.2, "verticalAlign": "center" }
    ] },
    { "type": "shape", "shape": "arc", "x": 284, "y": 50, "width": 88, "height": 88, "strokeColor": "#FF6A2B", "trackColor": "#24FFFFFF", "strokeWidth": 7, "progressToken": "{{battery_pct}}" },
    { "type": "text", "x": 284, "y": 78, "width": 88, "height": 32, "text": "{{battery}}%", "fontSize": 18, "fontWeight": "mono", "color": "#F5F5F7", "align": "center", "verticalAlign": "center" }
  ],
  "touchZones": [
    { "id": "clock_open", "x": 0, "y": 0, "width": 252, "height": 190, "action": { "type": "launch_app", "packageName": "com.android.deskclock" } },
    { "id": "battery_refresh", "x": 252, "y": 0, "width": 148, "height": 190, "action": { "type": "refresh" } }
  ]
}
```

## Pre-Output 6-Point Audit

1. Valid JSON (double quotes, zero comments, zero trailing commas, no `globals`).
2. Root has string `id`/`name`/`author`, `schemaVersion: 2`; every `touchZones[]` has unique string `id` + valid `action.type`.
3. Every layer `type` is in `{shape, text, path, image, group}`; every `rotation` is a string; `path` has `pathData`; `image` has `src`.
4. All hex colors use `#AARRGGBB` (alpha first) or `#RRGGBB`.
5. Every `text` has `height >= fontSize * 1.38 * maxLines` and no unintended overlap; natural casing + `uppercase: true`; `locked` omitted/`false`.
6. If any `assets/` or `fonts/` path appears, delivery is a `.zip` containing `preset.json` at root and every referenced file with exact matching relative paths.
