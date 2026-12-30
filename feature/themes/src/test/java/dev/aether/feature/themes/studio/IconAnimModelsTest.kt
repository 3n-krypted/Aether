package dev.aether.feature.themes.studio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class IconAnimModelsTest {

    @Test
    fun builtInPresetsMatchEngineContract() {
        assertEquals("horizon-rise", BuiltInIconAnimPresets.DEFAULT_PRESET_ID)
        assertEquals(12, BuiltInIconAnimPresets.ALL.size)
        val ids = BuiltInIconAnimPresets.ALL.map { it.id }.toSet()
        assertEquals(
            setOf(
                "horizon-rise",
                "buoyant-float",
                "flip-up",
                "deep-bloom",
                "slide-swipe",
                "clockwork-step",
                "camera-zoom",
                "spin-360",
                "swing-drop",
                "corner-sweep",
                "toss-spin",
                "unfold-3d"
            ),
            ids
        )
        for (preset in BuiltInIconAnimPresets.ALL) {
            assertFalse(preset.id.contains("filldark", ignoreCase = true))
            assertFalse(preset.name.startsWith("FD ", ignoreCase = true))
            assertFalse("Expected locked base for ${preset.id}", preset.baseRecoil)
            assertEquals("Expected 650ms default duration for ${preset.id}", 650, preset.durationMs)
            val endMs = MamlIconGenerator.estimatedEndMs(preset)
            assertTrue(
                "Expected ${preset.id} motion end ($endMs) <= ${BuiltInIconAnimPresets.SAFE_FIT_END_MS}ms",
                endMs <= BuiltInIconAnimPresets.SAFE_FIT_END_MS
            )
            assertTrue(
                "Expected ${preset.id} settle end (${endMs + BuiltInIconAnimPresets.SETTLE_BUFFER_MS}) <= ${BuiltInIconAnimPresets.HYPEROS_CLOSE_WINDOW_MS}ms",
                endMs + BuiltInIconAnimPresets.SETTLE_BUFFER_MS <= BuiltInIconAnimPresets.HYPEROS_CLOSE_WINDOW_MS
            )
        }
    }

    @Test
    fun allBuiltInPresetsProduceValidMamlXmlInBothModes() {
        for (preset in BuiltInIconAnimPresets.ALL) {
            for (layered in listOf(true, false)) {
                val xml = MamlIconGenerator.generateManifest(preset, layered = layered, canvasSize = 512)
                val parsedSize = MamlIconGenerator.validateManifestXml(xml)
                assertTrue("Expected valid XML for ${preset.id} (layered=$layered): ${parsedSize.exceptionOrNull()}", parsedSize.isSuccess)
                assertEquals(512, parsedSize.getOrThrow())

                assertFalse("Unexpected BackEaseOut(p) in ${preset.id}", xml.contains("BackEaseOut("))
                assertFalse("Unexpected amBase var in default ${preset.id}", xml.contains("amBase"))
                assertTrue(xml.contains("extra=\"icon_am_style2\""))
                assertTrue(xml.contains("visibility=\"#icon_am_style{2\""))
                assertTrue(xml.contains("visibility=\"#icon_am_style==2\""))
                assertTrue(xml.contains("action=\"back_home_start\""))
                assertTrue(xml.contains("action=\"back_home_finish\""))
                assertTrue(xml.contains("action=\"pause\""))
                assertTrue(xml.contains("src=\"quietImage.png\""))
                if (layered) {
                    assertTrue(xml.contains("xfermode=\"dst_in\""))
                    assertTrue(xml.contains("src=\"2.png\""))
                } else {
                    assertFalse(xml.contains("src=\"2.png\""))
                }
            }
        }
    }

    @Test
    fun multiKeyframeTracksSmoothEasingAndSettleBuffer() {
        val bf = BuiltInIconAnimPresets.byId("buoyant-float")!!
        val bfXml = MamlIconGenerator.generateManifest(bf, layered = true, canvasSize = 512)
        assertTrue(bfXml.contains("<AniFrame value=\"320\" time=\"0\" easeType=\"QuartEaseOut\" />"))
        assertTrue(bfXml.contains("<AniFrame value=\"-36\" time=\"344\" easeType=\"CubicEaseInOut\" />"))
        assertTrue(bfXml.contains("<AniFrame value=\"0\" time=\"650\" />"))
        assertTrue(bfXml.contains("<AniFrame value=\"1\" time=\"690\" />")) // 650 + 40
        assertTrue(bfXml.contains("<ControlPoint time=\"730\" frameRate=\"120\" />")) // 650 + 80
        assertFalse(bfXml.contains("amBase"))

        val cw = BuiltInIconAnimPresets.byId("clockwork-step")!!.copy(durationMs = 700)
        val cwXml = MamlIconGenerator.generateManifest(cw, layered = true, canvasSize = 512)
        assertTrue(cwXml.contains("<AniFrame value=\"-45\" time=\"296\" />"))
        assertTrue(cwXml.contains("<AniFrame value=\"-45\" time=\"363\" easeType=\"BackEaseOut\" />"))
        assertFalse(cwXml.contains("amBase"))
    }

    @Test
    fun officialBackEaseOutOptInRecoilAndQuickTweaksWork() {
        val bloom = BuiltInIconAnimPresets.byId("deep-bloom")!!
        val xml = MamlIconGenerator.generateManifest(bloom, layered = true, canvasSize = 512)
        assertTrue(xml.contains("easeType=\"BackEaseOut\""))
        assertFalse(xml.contains("BackEaseOut("))
        assertFalse(xml.contains("amBaseScale"))
        assertTrue(xml.contains("<AniFrame value=\"0.35\" time=\"0\" />"))
        assertTrue(xml.contains("<AniFrame value=\"0.35\" time=\"15\" easeType=\"BackEaseOut\" />"))
        assertTrue(xml.contains("<AniFrame value=\"1\" time=\"691\" />")) // 651 + 40

        val legacy = bloom.copy(easing = "BackEaseOut(1.35)", baseRecoil = true, tracks = emptyList())
        val legacyXml = MamlIconGenerator.generateManifest(legacy, layered = true, canvasSize = 512)
        assertTrue(legacyXml.contains("easeType=\"BackEaseOut\""))
        assertFalse(legacyXml.contains("BackEaseOut("))
        assertTrue(legacyXml.contains("scale=\"#amBaseScale\""))

        val eased = bloom.withPrimaryEasing("QuintEaseOut")
        assertEquals("QuintEaseOut", eased.easing)
        assertEquals("QuintEaseOut", eased.tracks.first { it.prop == "scale" }.easing)

        val rise = BuiltInIconAnimPresets.byId("horizon-rise")!!
        val left = rise.withDirection(IconAnimDirection.LEFT)
        assertEquals(IconAnimDirection.LEFT, left.directionEnum)
        assertTrue(left.tracks.any { it.prop == "x" && it.from > 0f })
        assertFalse(left.tracks.any { it.prop == "y" })
    }

    @Test
    fun presetJsonRoundTripPreservesKeyframesAndFields() {
        val custom = IconAnimPreset(
            id = "float-custom",
            name = "Float Custom",
            motion = IconAnimMotion.FADE_RISE.wireKey,
            durationMs = 1060,
            delayMs = 0,
            easing = "QuartEaseOut",
            intensity = 1.0f,
            direction = IconAnimDirection.UP.wireKey,
            baseRecoil = true,
            scaleFactor = 0.82f,
            rotationDeg = 0f,
            offsetPx = 320f,
            tracks = listOf(
                IconAnimTrack(
                    prop = "y",
                    from = 320f,
                    to = 0f,
                    delayMs = 0,
                    durationMs = 1060,
                    easing = "QuartEaseOut",
                    frames = listOf(
                        IconAnimKeyframe(0, 320f, "QuartEaseOut"),
                        IconAnimKeyframe(560, -36f, "CubicEaseOut"),
                        IconAnimKeyframe(1060, 0f, "")
                    )
                )
            ),
            isBuiltIn = false
        )
        val encoded = IconAnimPresetStore.encodePresetsJson(listOf(custom))
        val decoded = IconAnimPresetStore.decodePresetsJson(encoded)
        assertEquals(1, decoded.size)
        assertEquals(custom, decoded.first())
    }

    @Test
    fun startDelayShiftsTracksPreservingStaggerAndFlatHolds() {
        val rise = BuiltInIconAnimPresets.byId("horizon-rise")!!.copy(durationMs = 700)
        val riseDelayed = rise.copy(delayMs = 200)
        val riseXml = MamlIconGenerator.generateManifest(riseDelayed, layered = true, canvasSize = 512)
        assertTrue(riseXml.contains("<AniFrame value=\"380\" time=\"0\" />"))
        assertTrue(riseXml.contains("<AniFrame value=\"380\" time=\"200\" easeType=\"QuartEaseOut\" />"))
        assertTrue(riseXml.contains("<AniFrame value=\"0\" time=\"885\" />"))
        assertTrue(riseXml.contains("<AniFrame value=\"0\" time=\"200\" easeType=\"QuartEaseOut\" />"))
        assertTrue(riseXml.contains("<AniFrame value=\"1\" time=\"925\" />")) // 885 + 40
        assertTrue(riseXml.contains("<ControlPoint time=\"965\" frameRate=\"120\" />")) // 885 + 80

        val riseZero = rise.copy(delayMs = 0)
        val riseZeroXml = MamlIconGenerator.generateManifest(riseZero, layered = true, canvasSize = 512)
        assertTrue(riseZeroXml.contains("<AniFrame value=\"380\" time=\"0\" easeType=\"QuartEaseOut\" />"))
        assertTrue(riseZeroXml.contains("<AniFrame value=\"0\" time=\"685\" />"))
        assertTrue(riseZeroXml.contains("<AniFrame value=\"1\" time=\"725\" />"))

        // Multi-keyframe preset with leading flat hold (clockwork-step: 0->13 hold) avoids double hold.
        val cw = BuiltInIconAnimPresets.byId("clockwork-step")!!.copy(durationMs = 700)
        val cwDelayed = cw.copy(delayMs = 100)
        val cwXml = MamlIconGenerator.generateManifest(cwDelayed, layered = true, canvasSize = 512)
        assertTrue(cwXml.contains("<AniFrame value=\"-180\" time=\"0\" />"))
        assertTrue(cwXml.contains("<AniFrame value=\"-180\" time=\"100\" easeType=\"QuartEaseOut\" />"))
        assertTrue(cwXml.contains("<AniFrame value=\"-45\" time=\"383\" />"))
        assertTrue(cwXml.contains("<AniFrame value=\"-45\" time=\"450\" easeType=\"BackEaseOut\" />"))
        assertTrue(cwXml.contains("<AniFrame value=\"0\" time=\"787\" />"))
        assertTrue(cwXml.contains("<AniFrame value=\"1\" time=\"827\" />"))

        val cwZero = cw.copy(delayMs = 0)
        val cwZeroXml = MamlIconGenerator.generateManifest(cwZero, layered = true, canvasSize = 512)
        assertTrue(cwZeroXml.contains("<AniFrame value=\"-180\" time=\"0\" easeType=\"QuartEaseOut\" />"))
        assertTrue(cwZeroXml.contains("<AniFrame value=\"0\" time=\"687\" />"))

        // Multi-keyframe preset starting at 0ms (buoyant-float) prepends hold frame cleanly.
        val bf = BuiltInIconAnimPresets.byId("buoyant-float")!!.copy(durationMs = 700)
        val bfDelayed = bf.copy(delayMs = 120)
        val bfXml = MamlIconGenerator.generateManifest(bfDelayed, layered = true, canvasSize = 512)
        assertTrue(bfXml.contains("<AniFrame value=\"320\" time=\"0\" />"))
        assertTrue(bfXml.contains("<AniFrame value=\"320\" time=\"120\" easeType=\"QuartEaseOut\" />"))
        assertTrue(bfXml.contains("<AniFrame value=\"-36\" time=\"490\" easeType=\"CubicEaseInOut\" />"))
        assertTrue(bfXml.contains("<AniFrame value=\"0\" time=\"820\" />"))

        // Staggered preset (toss-spin: y/scale=19, x=229, rotZ=280) preserves internal offsets.
        val toss = BuiltInIconAnimPresets.byId("toss-spin")!!.copy(durationMs = 700)
        val tossTracks = MamlIconGenerator.resolveTracks(toss.copy(delayMs = 200))
        assertEquals(200, tossTracks.first { it.prop == "y" }.delayMs)
        assertEquals(410, tossTracks.first { it.prop == "x" }.delayMs)
        assertEquals(461, tossTracks.first { it.prop == "rotationZ" }.delayMs)
    }

    @Test
    fun fitToHyperOsWindowClampsOverflowWithoutStretchingShortPresets() {
        val shortPreset = BuiltInIconAnimPresets.byId("horizon-rise")!!.copy(durationMs = 400, delayMs = 15)
        assertEquals(shortPreset, MamlIconGenerator.fitToHyperOsWindow(shortPreset))

        for (preset in BuiltInIconAnimPresets.ALL) {
            for (delay in listOf(150, 300, 500)) {
                val fitted = MamlIconGenerator.fitToHyperOsWindow(preset.copy(delayMs = delay, durationMs = 1200))
                val endMs = MamlIconGenerator.estimatedEndMs(fitted)
                assertTrue(
                    "Expected ${preset.id} (delay=$delay) fitted end ($endMs) <= ${BuiltInIconAnimPresets.SAFE_FIT_END_MS}ms",
                    endMs <= BuiltInIconAnimPresets.SAFE_FIT_END_MS
                )
            }
        }
    }

    @Test
    fun fitDelayToHyperOsWindowPushesDelayBackThenCapsDuration() {
        val rise = BuiltInIconAnimPresets.byId("horizon-rise")!!
        // delay=300, dur=550 -> motion end 838ms (overflow 158ms) -> pushes delay down to 140ms, keeps dur=550ms
        val pushed = MamlIconGenerator.fitDelayToHyperOsWindow(rise.copy(delayMs = 300, durationMs = 550))
        assertEquals(550, pushed.durationMs)
        assertEquals(140, pushed.delayMs)
        assertTrue(MamlIconGenerator.estimatedEndMs(pushed) <= BuiltInIconAnimPresets.SAFE_FIT_END_MS)

        // delay=140, dur=750 -> pushes delay all the way to 0ms, then caps duration to fit <= 680ms
        val capped = MamlIconGenerator.fitDelayToHyperOsWindow(rise.copy(delayMs = 140, durationMs = 750))
        assertEquals(0, capped.delayMs)
        assertEquals(690, capped.durationMs)
        assertTrue(MamlIconGenerator.estimatedEndMs(capped) <= BuiltInIconAnimPresets.SAFE_FIT_END_MS)

        // Short preset stays untouched
        val shortPreset = rise.copy(delayMs = 15, durationMs = 400)
        assertEquals(shortPreset, MamlIconGenerator.fitDelayToHyperOsWindow(shortPreset))
    }

    @Test
    fun editorStatePersistsAndRestoresAutosavedPresetIgnoringLegacyAutoFit() {
        val tmp = File.createTempFile("icon_anim_editor_state_test", ".json")
        try {
            val savedPreset = BuiltInIconAnimPresets.byId("toss-spin")!!.copy(delayMs = 125, durationMs = 500)
            val state = IconAnimEditorState(lastPreset = savedPreset)
            IconAnimPresetStore.saveEditorState(tmp, state)
            assertEquals(savedPreset, IconAnimPresetStore.loadEditorState(tmp).lastPreset)

            // Backward compat: older JSON files containing autoFitHyperOs still decode cleanly.
            val legacyJson = tmp.readText(Charsets.UTF_8).replaceFirst(
                "{",
                "{\n    \"autoFitHyperOs\": false,"
            )
            tmp.writeText(legacyJson, Charsets.UTF_8)
            assertEquals(savedPreset, IconAnimPresetStore.loadEditorState(tmp).lastPreset)
        } finally {
            tmp.delete()
        }
    }

    @Test
    fun validateManifestXmlRejectsMalformedAndWrongRoot() {
        assertTrue(MamlIconGenerator.validateManifestXml("").isFailure)
        assertTrue(MamlIconGenerator.validateManifestXml("<Icon width=\"512\"").isFailure)
        assertTrue(MamlIconGenerator.validateManifestXml("<Root width=\"512\" height=\"512\" />").isFailure)
        assertTrue(MamlIconGenerator.validateManifestXml("<Icon width=\"0\" height=\"512\" />").isFailure)
    }

    @Test
    fun atomicPresetStoreWritesLeaveNoTempOrBackupFiles() {
        val dir = java.nio.file.Files.createTempDirectory("aether_preset_store_").toFile()
        val presetsFile = File(dir, "icon_anim_presets.json")
        val stateFile = File(dir, "icon_anim_editor_state.json")
        try {
            val custom = BuiltInIconAnimPresets.DEFAULT.copy(
                id = "custom-rise",
                name = "Custom Rise",
                isBuiltIn = false
            )
            val saved = IconAnimPresetStore.saveCustomPreset(presetsFile, custom)
            assertTrue(saved.any { it.id == "custom-rise" })
            val afterDelete = IconAnimPresetStore.deleteCustomPreset(presetsFile, "custom-rise")
            assertFalse(afterDelete.any { it.id == "custom-rise" })
            IconAnimPresetStore.saveEditorState(stateFile, IconAnimEditorState(lastPreset = custom))
            assertFalse(File(dir, "icon_anim_presets.json.tmp").exists())
            assertFalse(File(dir, "icon_anim_presets.json.bak").exists())
            assertFalse(File(dir, "icon_anim_editor_state.json.tmp").exists())
            assertFalse(File(dir, "icon_anim_editor_state.json.bak").exists())
        } finally {
            dir.deleteRecursively()
        }
    }
}
