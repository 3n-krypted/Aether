---
name: aether-widget-creator
description: Design and generate guaranteed-importable Schema v2 Aether Android widgets (.json, .aether, .zip packs) synced 1:1 with Aether Widget Studio and MTZ/HyperOS theme sets. Use when creating, editing, converting, or pairing Aether widgets with screenshots, wallpapers, icon packs, or .mtz themes.
---

# Aether Widget Creator (Schema v2)

Design clean, native-feeling **Aether** home screen widgets that import on the first try and stay fully editable in **Aether Widget Studio**.

## Workflow (Smart-Direct)

- **Screenshot attached or vague request:** Give a 3-line **Visual DNA** read (palette hexes, surface/material, corner radius, typography) + **2–3 distinct options** (archetype, slot, layout, why it fits), then ask which to build.
- **Clear specs or *"skip pitch"*:** Build immediately and skip concept pitching.
- **Palette fidelity:** Sample exact neutral, ink, and accent hexes from the user's screenshot or MTZ assets. Avoid forcing dark orange cards or artificial tints onto light, minimal, or monochrome setups. Match icon corner geometry and lighting.

## MTZ / Theme Set Pairing & `aether_widgets/`

When pairing Aether widgets with an `.mtz` theme set:
- Reuse the theme's exact palette (surface, primary ink, secondary ink, single accent), corner radius geometry, stroke weight, and bundled `.ttf`/`.otf` font.
- Place widget deliverables inside the MTZ's canonical **`aether_widgets/`** folder (the only directory Aether scans during MTZ import/restore) without modifying MIUI/HyperOS theme modules. Inside `aether_widgets/`, Aether accepts `.aether` bundles, `.zip` packs, folders with `preset.json`, or standalone `.json` files, skipping duplicates by normalized `preset.json` SHA-256 hash.
- Next to an `.mtz` output, match slug naming (e.g. `<theme_slug>.mtz` + `<theme_slug>_clock.aether` or `.zip`/`.json`).

## Output Format Lock

- **No local image/font assets:** Output one valid `.json` (or `.aether` JSON text) — `preset.json` if tool-capable, or a single fenced `json` block ready for **Smart Paste JSON**.
- **Any local image or font asset** (`assets/...`, `fonts/...`): Output a **`.zip` bundle** (or `.aether` ZIP) so Aether never hits broken local paths:
  - `preset.json` at archive root (UTF-8, strict JSON).
  - `assets/*.png|jpg|webp` for images (`src`, `fillImage`, `fallbackSrc`); engine downscales images above `1024 px`.
  - `fonts/*.ttf|otf` for custom fonts (`font`, max `12 MB` per font).
  - Use exact **relative forward-slash paths** (e.g. `"assets/bg.png"`, `"fonts/inter.ttf"`). Avoid absolute paths, leading `/`, `..`, backslashes, or wrapper folders deeper than 1 level.
  - **Single widget ZIP limits:** `<= 40 MB` total, `<= 12 MB` per entry, `<= 300` entries.
  - **Multi-widget `.zip` pack limits:** `<= 120 MB` total, `<= 40 MB` per entry, `<= 1,200` entries, max nesting depth `3`.
- **No unbundled assets:** If you cannot supply real files in a `.zip`, use vector `shape`/`path` layers or `{{media_art}}`.

## Canvas Presets & Archetypes

- **Registered Android slots ONLY (`width × height`, suggested `cornerRadius`):** `2×1` `160×84` or `200×100` (`r:22–28`) · `4×1` `340×84`, `400×100`, or `460×100` (POCO/HyperOS `4.58:1` slot parity, `r:26–28` or `50` full pill) · `2×2` `200×200` (`r:24–28`) · `4×2` `400×190` (`r:24–28`) · `4×4` `400×400` (`r:28–36`) · **Analog Dial (`4×4`)** `400×400` (`r:200`, `backgroundColor: "#00000000"`). **Never** use `4×3`, `4×5`, or `4×6` (`400×300`/`400×500`/`400×600`) — Aether has no matching `AppWidgetProvider`, so they letterbox into cramped portrait/horizontal cards inside `4×4` and drift touch zones on launcher. Match every HTML preview frame to its real pinned slot aspect ratio.
- **Blank transparent canvas:** Use `backgroundColor: "#00000000"` (no border fill) when floating directly on wallpaper.
- **Full-bleed Layer-0 cards/pills & Adaptive Card Fill (`v1.0.19`):** Set `canvas.backgroundColor: "#00000000"` whenever Layer 0 is already an opaque background rect so scaled widgets never show a light anti-aliased edge halo. `WidgetStyleApplier.resolveExpandedCardBounds()` auto-expands eligible full-bleed `shape: "rect"` Layer 0 cards to fill launcher slot bounds while keeping inner layers centered at `1:1` scale (`0 px` height parity across `2×1`×2 vs `2×2`). Expressive non-rect silhouettes (`shape: "circle"`, `PathLayer` scallops/clovers), image-filled cards, rotated backdrops, and transparent floating widgets stay strictly `1:1` unstretched.
- **Archetypes:** Borderless floating editorial (`#00000000`) · Modular split bento (`1px` dividers) · Tactile hardware bevel (`135°` gradient) · Horological dial (`{{hour_angle}}`, `{{minute_angle}}`) · Frosted glass slab · Technical mono HUD.

## Strict Schema v2 Rules

These are parser-sensitive; violating them causes import failures or broken rendering:
- **Strict JSON:** Double quotes only, zero comments, zero trailing commas, no `null` on numeric/boolean/enum fields.
- **Root object:** `schemaVersion: 2`, string `id` (slug, e.g. `"minimal-clock"`), string `name`, string `author`, `canvas`, `layers`, `touchZones`. Optional: `clockFormat` (`"12h"|"24h"`), `defaultTapAction`. Omit `globals` (legacy compatibility field, not exposed in Studio).
- **Colors:** Android **`#AARRGGBB`** (alpha **first**: 15% white = `"#26FFFFFF"`, clear = `"#00000000"`) or opaque `#RRGGBB`. Never CSS `#RRGGBBAA`.
- **Exact `type` values:** `"shape"`, `"text"`, `"path"`, `"image"`, `"group"`. Never `"rect"`, `"circle"`, `"svg"`, or `"label"` as `type`.
- **`rotation`:** Always a **string** (`"45"`, `"{{hour_angle}}"`), never a raw number.
- **Shape geometry:** `arc` uses `strokeColor` + `strokeWidth` (not `fillColor`); `segments` is `0` (continuous) or clamped to `4..60`. `line` spans `(x,y)` → `(x+width,y+height)` (`height: 0` horizontal, `width: 0` vertical). `path` requires `pathData`, `viewportWidth`, `viewportHeight` (note `path` has no `progressToken` — use `"shape": "bar"` / `"arc"` for progress bars/rings). `image` requires `src`.
- **Text sizing:** `height >= fontSize * 1.38 * maxLines` to prevent vertical clipping. Leave extra `width` buffer for 12h/24h time, longer fallback strings (`"Not Playing"`, `"No notifications"`), and **Letter Spacing** overrides.
- **Touch zones:** Every item requires unique string `id`, `x`, `y`, `width`, `height`, and `action: { "type": "..." }`. Keep interactive buttons `>= 56×56` for comfortable thumb tapping. `TouchZone` does not support `visibleWhen`, so `cycle_state` widgets must keep shared interactive buttons in a fixed dock rather than swapping controls between pages.

## Studio-Editable Sync Rules

- **Group related parts:** Wrap split clock digits (e.g. solid hour + outlined minute), icon+label rows, or metric columns in `type: "group"` with `name`, `children`, `layoutMode` (`"free"|"row"|"column"`), `spacing`, `alignItems` (`"start"|"center"|"end"`). Keep groups shallow (1 level deep when possible) for fast Studio editing.
- **Native fill & stroke:** Use `color: "#00000000"` + `strokeColor` + `strokeWidth` on `text`, and `fillColor: "#00000000"` + `strokeColor` + `strokeWidth` on `shape` instead of duplicating hollow layers.
- **Keep layers unlocked:** Omit `locked` or set `false` so every layer remains draggable and editable in Studio.
- **Quick Style compatibility:**
  - Write natural casing labels with `"uppercase": true` (instead of hardcoded ALL CAPS) so **Text Case** toggles cleanly.
  - **Card border:** Material You / M3 widgets use flat tonal surface fills with **ZERO outer border stroke**. Reserve full-canvas stroked `rect` (`x: 1, y: 1, width: W-2, height: H-2, fillColor: "#00000000"`) strictly for dark-glass / hardware archetypes so **Card Border** overrides replace it cleanly without double borders.
  - Keep clear primary vs secondary ink contrast for **Text Color / Subtext Opacity**, and use **one** accent hue so **Accent** recolors indicators predictably.
- **Remove Color & Masking (Studio UI):** All 5 layer types (`shape`, `path`, `text`, `image`, `group`) expose **`removeColor`** (`"none"|"black"|"white"`, luminance knockout for dark/light matte assets) in Widget Studio. Prefer `removeColor` and `maskMode` (`"none"|"clip_next"|"clip_all"|"invert_next"|"invert_all"`) over blend modes — the Photoshop blend mode picker was removed from Studio UI in v1.0.12 (the engine still accepts `blendMode` for legacy preset compatibility).
- **Event-driven media:** Widgets update on system broadcasts/1-min ticks (no per-second background loop). On music widgets, place fallback graphics **under** `{{media_art}}`, keep Prev / Play-Pause / Next zones `>= 56×56`, and omit `{{media_pct}}`/`{{media_pos}}` progress bars or running timers unless explicitly requested.
- **Visibility rules (`visibleWhen`):** Prefer exact tested formulas when needed: `"$if(mi(state)=PLAYING, 1, 0)$"` or `"$if(bi(charging)=1, 1, 0)$"`. Always double-quote strings with spaces or Unicode emojis: `"$if(wi(cond)=\"Partly Cloudy\", 1, 0)$"` or `"$if(\"{{weather_hr1_icon}}\"=\"☀\", 1, 0)$"`.

## Schema v2 Field Reference

- **Common (all 5 layer types):** `x`, `y`, `width`, `height`, `alpha` (`0–1`), `rotation` (string), `pivotX`/`pivotY` (`0.5`), `flipX`/`flipY`, `locked` (`false`), `removeColor` (`"none"|"black"|"white"`), `visibleWhen`, optional `onTap` (`TouchAction`, auto-compiled into a `TouchZone` with `GroupLayer` offset resolution), optional `animX`/`animY` (string formula offsets for tap transitions).
- **Legacy engine-only `blendMode` (not in Studio UI):** Default `"normal"`. Kept only for backward compatibility with older presets (supports Android API 29+ `BlendMode` IDs such as `"clear"`, `"multiply"`, `"screen"`, `"overlay"`, etc.); avoid relying on it for new Studio-editable designs.
- **Shared specs:** `GradientSpec`: `{ "type": "linear"|"radial"|"sweep", "angle": 135, "colors": ["#HEX","#HEX"], "stops": [0,1] }` · `ShadowSpec`: `{ "radius": 6, "dx": 0, "dy": 2, "color": "#55000000" }`.
- **Root (`WidgetPreset`):** `schemaVersion` (`2`), `id`, `name`, `author`, `canvas`, `layers`, `touchZones`, `clockFormat` (`"12h"|"24h"|null`), `defaultTapAction` (`TouchAction|null`).
- **`canvas`:** `width`, `height`, `cornerRadius`, `backgroundColor`, `backgroundGradient`.
- **`shape`:** `shape` (`"rect"|"pill"|"circle"|"triangle"|"right_triangle"|"hexagon"|"slice"|"arc"|"bar"|"line"`), `cornerRadius`, `fillColor`, `fillGradient`, `fillImage`, `fillImageScaleType` (`"crop"|"fit"`), `fillImageBlur` (`0–32`), `fillImageDim` (`0–1`), `fillImageGrayscale`, `strokeColor`, `strokeGradient`, `strokeWidth`, `strokeCap` (`"round"|"butt"|"square"`), `strokeDash`, `strokeDashGap`, `trackColor`, `startAngle` (`-90`), `sweepAngle` (`360`), `progressToken`, `segments` (`0` or `4..60`), `segmentGap` (`4`), `maskMode` (`"none"|"clip_next"|"clip_all"|"invert_next"|"invert_all"`), `shadow`.
- **`text`:** `text`, `font`, `fontSize`, `fontWeight` (`"thin"|"light"|"normal"|"medium"|"semibold"|"bold"|"black"|"mono"`), `color`, `fillGradient`, `strokeColor`, `strokeWidth`, `align` (`"left"|"center"|"right"`), `verticalAlign` (`"top"|"center"|"bottom"`), `maxLines`, `letterSpacing`, `lineSpacingMultiplier`, `uppercase`, `curveRadius`, `maskMode`, `shadow`.
- **`path`:** `viewportWidth`, `viewportHeight`, `pathData` (SVG `M/L/H/V/C/S/Q/T/A/Z`), `fillColor`, `fillGradient`, `fillType` (`"nonZero"|"evenOdd"`), `strokeColor`, `strokeGradient`, `strokeWidth` (compensated by `layer/viewport` scale at render time; e.g., use `3.0` on a 24×24 icon rendered at 36×36 px for a ~2 px visual stroke), `strokeCap`, `strokeDash`, `strokeDashGap`, `maskMode`, `shadow`.
- **`image`:** `src` (`"{{media_art}}"` or `"assets/..."`), `fallbackSrc`, `scaleType` (`"crop"|"fit"`), `cornerRadius`, `tint`, `blurRadius` (`0–32`), `dimAmount` (`0–1`), `grayscale`.
- **`group`:** `name`, `children` (array of layers), `layoutMode` (`"free"|"row"|"column"`), `spacing`, `alignItems` (`"start"|"center"|"end"`), `tintColor`, `sharedStrokeColor`, `sharedStrokeWidth`.
- **`layer.onTap`, `touchZones[].action`, and `defaultTapAction`:** `{ "type": "launch_app", "packageName": "..." }` · `{ "type": "open_uri", "uri": "..." }` · `{ "type": "toggle_state", "key": "..." }` · `{ "type": "cycle_state", "key": "...", "count": 3 }` · `{ "type": "toggle_wifi" | "toggle_bluetooth" | "toggle_data" | "toggle_flashlight" | "toggle_airplane" | "toggle_dnd" | "toggle_dark_mode" | "toggle_power_save" | "toggle_auto_rotate" | "toggle_location" | "toggle_nfc" | "toggle_auto_brightness" | "toggle_ringer" | "refresh_weather" | "refresh" | "media_play_pause" | "media_next" | "media_prev" | "open_media_app" | "volume_up" | "volume_down" }`. Prefer multi-fallback URIs (`aether://clock`, `aether://timer`, `aether://calendar`, `aether://media`, `aether://music`, `aether://aether`, `aether://wifi`, `aether://bluetooth`, `aether://data`, `aether://weather`, `aether://calculator`, `aether://recorder`, `aether://notes`, `aether://tasks`, `aether://gemini`, `aether://search`, `aether://gmail`, `aether://drive`, `aether://files`, `aether://translate`, `aether://photos`, `aether://books`, `aether://wellbeing`, `aether://fit`, `aether://maps`, `aether://home`, `aether://wallet`, `aether://contacts`, `aether://compass`, `aether://battery`, `aether://sound`, `aether://modes`, `aether://vpn`, `aether://camera`) over hardcoded package names. Curated Shizuku toggles run silently in 1 tap when Shizuku is connected and fall back to Android Settings Panels otherwise (no arbitrary shell commands allowed). `toggle_flashlight` toggles the rear LED torch natively; `toggle_ringer` cycles `Normal → Vibrate → Silent`; `cycle_state` cycles `0..count-1` for multi-tab/multi-page widgets.

## Live Tokens (`{{...}}`)

- **Time/Date:** `time:HH:mm`, `time:h:mm`, `time:h:mm a`, `time:HH:mm:ss`, `time:HH`, `time:hh`, `time:mm`, `time:ss`, `ampm`, `greeting`, `date:EEE, MMM d`, `date:MMMM d, yyyy`, `date:MM/dd/yyyy`, `date:yyyy-MM-dd`, `date:d MMM`, `day_of_week`, `day_short`, `day_num`, `month_full`, `month_short`, `month_num`, `year`, `week_of_year`, `day_of_year`, `days_left_year`, `timezone`, `timezone_id`, `next_alarm`, `next_alarm_time`, `hour_d1`, `hour_d2`, `hour12_d1`, `hour12_d2`, `hour24_d1`, `hour24_d2`, `min_d1`, `min_d2`, `sec_d1`, `sec_d2`.
- **Battery/Power:** `battery`, `battery_full`, `battery_state`, `battery_plugged`, `battery_temp`, `battery_temp_f`, `battery_voltage`, `battery_health`, `charging_symbol`, `power_save`.
- **Device/System:** `device_model`, `device_brand`, `device_name`, `android_version`, `api_level`, `uptime`, `cpu_used`, `cpu_pct`, `refresh_rate`, `ram_used`, `ram_used_gb`, `ram_free_gb`, `ram_total_gb`, `storage_used`, `storage_free`, `storage_total`, `theme_mode`, `dark_mode_enabled`, `power_save_enabled`, `brightness`, `auto_brightness_state`, `auto_brightness_enabled`, `ringer_mode`, `volume_media`, `volume_ring`, `volume_alarm`, `state:<key>`, `cycle:<key>`.
- **Network & Shizuku cached reads (zero idle polling):** `network_type`, `wifi_state` (`Connected`/`Off`), `wifi_toggle_state` (`On`/`Off`), `wifi_enabled` (`1`/`0`), `wifi_ssid`, `wifi_rssi`, `bluetooth_state` (`On`/`Off`), `bluetooth_enabled` (`1`/`0`), `bt_device_name`, `bt_device_battery`, `data_state` (`On`/`Off`), `data_enabled` (`1`/`0`), `flashlight_state` (`On`/`Off`), `flashlight_enabled` (`1`/`0`), `airplane_mode`, `airplane_enabled`, `dnd_state`, `dnd_enabled`, `autorotate_state`, `autorotate_enabled`, `location_state`, `location_enabled`, `nfc_state`, `nfc_enabled`.
- **Dynamic formulas (`fillColor`, `strokeColor`, `color`, `visibleWhen`, `text`, `rotation`, `progressToken`, `animX`, `animY`):**
  - **Evaluation order & limits:** `{{...}}` tokens substitute **before** `$...$` formulas (costing `0` recursion depth). **`FormulaEvaluator.kt` enforces max recursion depth `= 6`** (returns `""` when `depth > 6`; plain `( ... )` grouping does not add depth, nested `fn(...)` calls add `+1`) — flatten nested conditionals into multi-branch `if(c1, v1, c2, v2, ..., else)` to stay at `depth <= 4`. **`visibleWhen` 24h quirk:** `resolveVisibility()` does not pass `use12HourClock`, so `hour_d1`/`hour_d2` inside `visibleWhen` always resolve in 24h mode (use `hour12_d1`/`hour12_d2` or `hour24_d1`/`hour24_d2` when mixing).
  - **Operators:** `||` (`|`), `&&` (`&`), `=` / `==`, `!=` / `<>`, `<`, `<=`, `>`, `>=`, `+`, `-`, `*`, `/`, `%` (Java/IEEE sign on negatives), unary `-`/`+`/`!`, `( )`.
  - **All 25 functions (case-insensitive):** `if(c1, v1, ..., else)`, `lv(key, [val])`, `gv(key)` *(legacy/avoid)*, `mu(sin|cos|floor|ceil|round|abs|sqrt|pow|min|max|rnd, a, [b])`, `tc(up|low|cap|len|ell|cut|split, text, [a], [b])`, `ce(hex, alpha|sat|lum|invert, [pct])`, `cm(a, r, g, b)`, `df(pattern)`, `tf(val, [h|hh|m|s])`, `anim()`, `lerp(a, b, [t])`, `lerpColor(fromHex, toHex, [t])`, `nc(wifi|wifi_connected|network_type|ssid|rssi|bt|bt_name|bt_battery|data|airplane|flashlight|dnd|dark|powersave|autorotate|location|nfc|autobrightness)`, `st(<key>)` (boolean `toggle_state`), `cy(<key>)` (integer `cycle_state`), `wi(temp|flike|cond|icon|city|hum|wind|hi|lo)`, `wf(max|min|cond|icon|day, [idx])`, `aq()`, `ai(sunrise|sunset)`, `ni(count|title|app)`, `ci(title|time|date|loc|countdown, [idx])`, `bi(level|status|temp|charging|plugged|voltage|health)`, `si(darkmode|brightness|ringer|vol_ring|vol_alarm|refresh_rate|powersave|uptime|alarm|alarmt)`, `rm(mused|mfree|mtot|fsfree|fstot|fsused|cused)`.
- **Tap micro-animations (`animX`, `animY`, `anim()`, `{{anim_t}}`, `lerp(a, b, t)`, `lerpColor(fromHex, toHex, t)`):** Optional string formula offsets/colors evaluated during 6-frame (~260ms) ease-out tap transitions (`anim()` goes `0→1`, rests at `1`). For **multi-toggle cards**, prefer pure state formulas (`"fillColor": "$if(nc(wifi)=1, #FFF2F2F2, #FF242428)$"`) — the engine's per-pixel zero-dim crossfade glides ONLY the tapped tile without flashing untouched sibling tiles. Reserve `anim()` / `lerp()` / `animX` / `animY` for spatial motion (e.g., sliding switch thumb `"animX": "$if(nc(data)=1, lerp(0, 138, anim()), lerp(138, 0, anim()))$"`) or single-key transitions. Presets without spatial motion tokens automatically get opaque zero-dim engine crossfade on tap.
- **Weather / Forecast / AQI:** `weather_temp`, `weather_temp_f`, `weather_feels`, `weather_cond`, `weather_icon`, `weather_hi`, `weather_lo`, `weather_humidity`, `weather_wind`, `weather_city`, `weather_sunrise`, `weather_sunset`, `weather_aqi`, `weather_hr1_time`, `weather_hr1_temp`, `weather_hr1_icon`, `weather_hr2_time`, `weather_hr2_temp`, `weather_hr2_icon`, `weather_hr3_time`, `weather_hr3_temp`, `weather_hr3_icon`, `weather_d1_day`, `weather_d1_hi`, `weather_d1_lo`, `weather_d1_icon`, `weather_d2_day`, `weather_d2_hi`, `weather_d2_lo`, `weather_d2_icon`, `weather_d3_day`, `weather_d3_hi`, `weather_d3_lo`, `weather_d3_icon`.
- **Calendar (next 3 events):** `cal_title`, `cal_time`, `cal_date`, `cal_location`, `cal_countdown`, `cal2_title`, `cal2_time`, `cal2_date`, `cal2_location`, `cal2_countdown`, `cal3_title`, `cal3_time`, `cal3_date`, `cal3_location`, `cal3_countdown`. Live 6×7 monthly grids are also possible mathematically using `{{date:u}}` (ISO `1=Mon..7=Sun`, `minSdk 29`), `{{day_num}}`, `{{month_num}}`, and `{{year}}`.
- **Notifications:** `notif_count`, `notif_title`, `notif_app`.
- **Media:** `media_title`, `media_artist`, `media_album`, `media_state`, `media_play_icon`, `media_art` (`image.src` only), `media_pos`, `media_dur`, `media_app`.
- **Progress (`0–1`):** `battery_pct`, `ram_pct`, `storage_pct`, `media_pct`, `volume_media_pct`, `brightness_pct`, `day_pct`, `month_pct`, `year_pct`.
- **Angles (`0–360°`):** `hour_angle`, `minute_angle`, `second_angle`, `battery_angle`.
- **Formatting notes (avoid double-suffixing):** `battery` has **no** `%`; already formatted with units: `battery_full`/`ram_used`/`storage_used`/`cpu_used`/`brightness`/`volume_media`/`volume_ring`/`volume_alarm`/`weather_humidity`/`bt_device_battery` (`%`), `weather_temp*`/`weather_feels`/`weather_hi`/`weather_lo`/`weather_hr*_temp`/`weather_d*_hi`/`weather_d*_lo` (`°` only, **no** `C`/`F`), `battery_temp*` (`°C`/`°F`), `battery_voltage` (`V`), `ram_*_gb`/`storage_free`/`storage_total` (`GB`), `weather_wind` (`km/h`), `refresh_rate` (`Hz`), `wifi_rssi` (`dBm`). `charging_symbol` is `⚡` or empty. `day_of_week`/`day_short`/`month_short`/`month_full` resolve uppercase automatically (use `date:EEEE`, `date:EEE`, `date:MMMM`, `date:MMM` for Title Case).
- **Fallbacks & permissions:** `weather_city` defaults to `"Local"` (other unset `weather_*` → `"—"`). `cal_*` needs `READ_CALENDAR` (else `"Grant Calendar"` / `"No events"`). `notif_*` and `media_*` need Notification Access (else `"No notifications"` / `"Not Playing"`). `time:*`/`date:*` accept any `SimpleDateFormat` pattern.

## Canonical Skeleton (4×2 · Border + Group + Arc + Touch)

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
2. Root has string `id`/`name`/`author`, `schemaVersion: 2`; canvas aspect ratio matches one of the 5 real slots (`2×1`, `4×1`, `2×2`, `4×2`, `4×4`); every `touchZones[]` has unique string `id` + valid `action.type`.
3. Every layer `type` is in `{shape, text, path, image, group}`; every `rotation` is a string; `removeColor` is in `{none, black, white}`; avoid relying on removed Studio `blendMode` UI; `path` has `pathData`; `image` has `src`.
4. All hex colors use `#AARRGGBB` (alpha first) or `#RRGGBB`.
5. Every `text` has `height >= fontSize * 1.38 * maxLines` with no unintended overlap; natural casing + `uppercase: true`; `locked` omitted/`false`.
6. If any `assets/` or `fonts/` path appears, delivery is a `.zip` (or `.aether` ZIP) with `preset.json` at root and every referenced file under matching relative paths; if paired with an `.mtz`, place widget artifacts inside `aether_widgets/`.
