# Aether Android Rules (AGENTS.md)

Aether is the Android companion app (`wallpapers`, `widgets`, `themes`) synced alongside sibling repo `B:\Aether\Aether-Engine-Repo`.

## Sibling Repo & Skill Sync Contract
- **Schema v2 parity:** Any widget token, formula, or schema change in `:feature:widgets` must stay aligned with `B:\Aether\Aether-Engine-Repo\scripts\pack_widgets.py`, `convert_widgets_json.py`, and `docs/AETHER_WIDGETS.md`.
- **1:1 Skill Asset Mirror:** Whenever editing `C:\Users\mrkyd\.gemini\config\skills\aether-widget-creator\SKILL.md`, copy the exact byte-identical file to `feature/widgets/src/main/assets/guides/aether_widget_creator_skill.md`.

## HyperOS / POCO Launcher `RemoteViews` Invariants
- **Sync Bitmap Transition + Dual-Buffer Upgrade:** POCO Launcher decodes `setImageViewUri()` asynchronously and blanks single `ImageView` layers during rapid bursts. In `RemoteViewsDispatcher.animateWidgetTransition()`, stream interactive transition frames as compact synchronous Binder `Bitmap` calls (`MAX_ANIM_SYNC_BYTES = 660_000`), keep `widget_canvas_back` anchored while upgrading `widget_canvas_image` to the settled `1220px` WebP URI, then clear `widget_canvas_back = null` once settled (never leave an extra buffer active under frosted glass).
- **Partial Updates:** Preserve `lastTouchSignatures` caching in `RemoteViewsDispatcher.renderWidget()` and use `partiallyUpdateAppWidget()` when touch zones are unchanged to avoid full-layout re-inflation blinks.
- **Zero-Dim Transition Compositing:** In `WidgetCanvasRenderer.renderCompositeFrame()`, keep the outgoing `from` bitmap opaque (`alpha = 255`) underneath `to` (or prefer pure-vector `lerpColor()` / `animX` / `animY` formulas) so `SRC_OVER` midpoint alpha never drops below `1.0`.
- **Anti-Fringe Surface Clipping:** Preserve `firstLayerIsOpaqueBackdrop` so `drawCanvasSurface()` is skipped when Layer 0 already fills an opaque backdrop.
- **Pin-Drop Race Guard:** Never broadcast global `RemoteViewsDispatcher.invalidate(appWidgetIds)` inside `BaseSlotWidgetProvider.onUpdate()`. Keep `hasRenderedBundle()` + duplicate-bind skip in `WidgetRepository.bindInstance()`.

## Product & UX Standards
- **Zero Idle Polling:** Widgets update strictly on system broadcasts, user taps, and minute/calendar ticks—no per-second background loops or battery-draining wake locks.
- **Connectivity vs Media Feedback:** System toggles (`toggle_wifi`, `toggle_bluetooth`, `toggle_data`) run silently on Shizuku success (Toast only on `Unavailable`/`Failed`) and disable bounce scale (`pulseScale = false`). Media actions retain subtle `pulseScale = true` feedback.
- **Folder & Squircle Geometry (`:feature:themes`):** Keep the Xiaomi 2x2 folder alignment and matched squircle formula (`superellipse p=2.25`); do not re-introduce mismatched auto-squircle toggles.
- **Widget Slot Parity & Pin-First Gate (`:feature:widgets`):** Only target the 5 registered `AppWidgetProvider` slots (`SLOT_2X1`, `SLOT_4X1`, `SLOT_2X2`, `SLOT_4X2`, `SLOT_4X4` — never ship `1×1`, `4×3`, `4×5`, or `4×6` canvases under a `4×4`/`2×2` badge). Match preview aspect ratio to the real pinned slot; never rationalize `fitCenter` letterboxing on device. Before generating any widget pack, pin **1 sample per target slot** on POCO Launcher and visually verify zero letterboxing and accurate touch alignment.

## Build, Device Verification & Secrets
- **Build & Unit Tests:** Resolve JDK via Android Studio JBR (`C:\Program Files\Android\Android Studio\jbr` or `%USERPROFILE%\.jdks\jbr-21.0.11`) and verify with:
  ```powershell
  .\gradlew.bat :feature:widgets:testDebugUnitTest :app:compileDebugKotlin :app:assembleRelease --no-daemon
  ```
  Release APK builds to `C:\Users\mrkyd\AppData\Local\AetherBuild\app\outputs\apk\release\app-release.apk`.
- **Phone Verification:** Install and inspect on device (`adb install -r ...`, `.\SCREENSHOT.bat`, `.\SCRCPY_RECORD.bat`) before releasing. Only bump/tag OTA releases (`v1.0.xx`) when explicitly asked by the user.
- **Secrets:** Never open, print, or commit `keystore.properties`, `aether-release.keystore`, tokens, or `.env`.
