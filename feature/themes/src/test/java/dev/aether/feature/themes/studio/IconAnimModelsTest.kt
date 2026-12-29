package dev.aether.feature.themes.studio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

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
            assertEquals("Expected 700ms default duration for ${preset.id}", 700, preset.durationMs)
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
        assertTrue(bfXml.contains("<AniFrame value=\"-36\" time=\"370\" easeType=\"CubicEaseInOut\" />"))
        assertTrue(bfXml.contains("<AniFrame value=\"1\" time=\"780\" />")) // 700 + 80
        assertTrue(bfXml.contains("<ControlPoint time=\"860\" frameRate=\"120\" />")) // 700 + 160
        assertFalse(bfXml.contains("amBase"))

        val cw = BuiltInIconAnimPresets.byId("clockwork-step")!!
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
        assertTrue(xml.contains("<AniFrame value=\"1\" time=\"780\" />")) // 700 + 80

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
    fun validateManifestXmlRejectsMalformedAndWrongRoot() {
        assertTrue(MamlIconGenerator.validateManifestXml("").isFailure)
        assertTrue(MamlIconGenerator.validateManifestXml("<Icon width=\"512\"").isFailure)
        assertTrue(MamlIconGenerator.validateManifestXml("<Root width=\"512\" height=\"512\" />").isFailure)
        assertTrue(MamlIconGenerator.validateManifestXml("<Icon width=\"0\" height=\"512\" />").isFailure)
    }
}
