package dev.aether.feature.widgets

import dev.aether.feature.widgets.engine.RemoteViewsDispatcher
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class RemoteViewsAnimPolicyTest {

    @Test
    fun colorOnlyMultiToggleUsesPerPixelCrossfade() {
        val lerpColorOnlyJson = """
            {
              "schemaVersion": 2,
              "id": "m3-4x1-connectivity-trio",
              "layers": [
                {
                  "type": "shape",
                  "shape": "rect",
                  "fillColor": "${'$'}if(si(darkmode)=1, if(nc(wifi)=1, lerpColor(#FF242428, #FFF2F2F2, anim()), lerpColor(#FFF2F2F2, #FF242428, anim())), if(nc(wifi)=1, lerpColor(#FFE6E6EA, #FF1A1A1D, anim()), lerpColor(#FF1A1A1D, #FFE6E6EA, anim())))${'$'}"
                }
              ]
            }
        """.trimIndent()
        assertFalse(
            "Pure lerpColor toggles must route to renderCompositeFrame to prevent sibling-tile flash",
            RemoteViewsDispatcher.requiresVectorAnim(lerpColorOnlyJson)
        )
    }

    @Test
    fun staticStateAndCycleFormulasUsePerPixelCrossfade() {
        val stateAndCycleJson = """
            {
              "schemaVersion": 2,
              "layers": [
                { "type": "shape", "fillColor": "${'$'}if(nc(wifi)=1, #FFF2F2F2, #FF242428)${'$'}" },
                { "type": "text", "visibleWhen": "${'$'}if(st(flag)=1, 1, 0)${'$'}" },
                { "type": "group", "visibleWhen": "${'$'}if(cy(tab)=0, 1, 0)${'$'}" }
              ]
            }
        """.trimIndent()
        assertFalse(RemoteViewsDispatcher.requiresVectorAnim(stateAndCycleJson))
    }

    @Test
    fun spatialAndExplicitAnimTTokensEnableVectorAnim() {
        assertTrue(RemoteViewsDispatcher.requiresVectorAnim("""{"animX": "${'$'}lerp(0, 120, anim())${'$'}"}"""))
        assertTrue(RemoteViewsDispatcher.requiresVectorAnim("""{"animY": "${'$'}lerp(0, 40, anim())${'$'}"}"""))
        assertTrue(RemoteViewsDispatcher.requiresVectorAnim("""{"x": "${'$'}lerp(0, 100, anim())${'$'}"}"""))
        assertTrue(RemoteViewsDispatcher.requiresVectorAnim("""{"text": "{{anim_t}}"}"""))
    }

    @Test
    fun primeAnimLayerPolicyAndDelayClamp() {
        assertTrue(RemoteViewsDispatcher.shouldPrimeAnimLayer(animAlreadyVisible = false))
        assertFalse(RemoteViewsDispatcher.shouldPrimeAnimLayer(animAlreadyVisible = true))
        assertEquals(34L, RemoteViewsDispatcher.computeRemainingPrimeDelayMs(elapsedMs = 0L))
        assertEquals(14L, RemoteViewsDispatcher.computeRemainingPrimeDelayMs(elapsedMs = 20L))
        assertEquals(0L, RemoteViewsDispatcher.computeRemainingPrimeDelayMs(elapsedMs = 50L))
        assertEquals(34L, RemoteViewsDispatcher.computeRemainingPrimeDelayMs(elapsedMs = -5L))
    }

    @Test
    fun widgetCanvasAnimStaysInvisibleNeverGoneInLayoutAndDispatcher() {
        val layoutFile = listOf(
            File("src/main/res/layout/widget_canvas_host.xml"),
            File("feature/widgets/src/main/res/layout/widget_canvas_host.xml")
        ).firstOrNull { it.exists() }
        assertTrue("widget_canvas_host.xml must exist", layoutFile != null)
        val layoutXml = layoutFile!!.readText()
        val animBlock = Regex("""<ImageView[^>]*widget_canvas_anim[^>]*/>""", RegexOption.DOT_MATCHES_ALL)
            .find(layoutXml)?.value
        assertTrue("widget_canvas_anim block must exist", animBlock != null)
        assertTrue(
            "widget_canvas_anim must stay android:visibility=\"invisible\" so it keeps measured bounds",
            animBlock!!.contains("""android:visibility="invisible"""")
        )
        assertFalse(
            "widget_canvas_anim must never use android:visibility=\"gone\"",
            animBlock.contains("""android:visibility="gone"""")
        )

        val dispatcherFile = listOf(
            File("src/main/java/dev/aether/feature/widgets/engine/RemoteViewsDispatcher.kt"),
            File("feature/widgets/src/main/java/dev/aether/feature/widgets/engine/RemoteViewsDispatcher.kt")
        ).firstOrNull { it.exists() }
        assertTrue("RemoteViewsDispatcher.kt must exist", dispatcherFile != null)
        val dispatcherSrc = dispatcherFile!!.readText()
        assertFalse(
            "RemoteViewsDispatcher must never set widget_canvas_anim to View.GONE",
            dispatcherSrc.contains("setViewVisibility(R.id.widget_canvas_anim, View.GONE)")
        )
        for (roiId in listOf("widget_canvas_roi_0", "widget_canvas_roi_1")) {
            val roiBlock = Regex("""<ImageView[^>]*$roiId[^>]*/>""", RegexOption.DOT_MATCHES_ALL)
                .find(layoutXml)?.value
            assertTrue("$roiId block must exist", roiBlock != null)
            assertTrue(
                "$roiId must stay android:visibility=\"invisible\" so it keeps measured state",
                roiBlock!!.contains("""android:visibility="invisible"""")
            )
            assertFalse(
                "$roiId must never use android:visibility=\"gone\"",
                roiBlock.contains("""android:visibility="gone"""")
            )
            assertTrue(
                "$roiId must anchor top|left for MARGIN_LEFT/MARGIN_TOP alignment",
                roiBlock.contains("""android:layout_gravity="top|left"""")
            )
            assertFalse(
                "RemoteViewsDispatcher must never set $roiId to View.GONE",
                dispatcherSrc.contains("setViewVisibility(R.id.$roiId, View.GONE)")
            )
        }
    }

    @Test
    fun optionBCadencePulseCurveAndLayoutVersionContract() {
        assertEquals(7, RemoteViewsDispatcher.CURRENT_LAYOUT_VERSION)
        assertEquals(8, RemoteViewsDispatcher.ANIM_FRAME_PROGRESS.size)
        assertEquals(8, RemoteViewsDispatcher.ANIM_PULSE_SCALES.size)
        assertEquals(30L, RemoteViewsDispatcher.ANIM_FRAME_DELAY_MS)
        assertEquals(1.0f, RemoteViewsDispatcher.ANIM_FRAME_PROGRESS.last(), 0.0001f)
        assertEquals(1.0f, RemoteViewsDispatcher.ANIM_PULSE_SCALES.last(), 0.0001f)
        assertTrue(
            "Frame 0 must ease in gently without snapping straight to 0.92",
            RemoteViewsDispatcher.ANIM_PULSE_SCALES.first() in 0.955f..0.990f
        )
        assertEquals(
            "Peak press-in must hit 0.92",
            0.92f,
            RemoteViewsDispatcher.ANIM_PULSE_SCALES.minOrNull() ?: 1f,
            0.001f
        )
        for (i in 1 until RemoteViewsDispatcher.ANIM_FRAME_PROGRESS.size) {
            assertTrue(
                "ANIM_FRAME_PROGRESS must be strictly increasing at index $i",
                RemoteViewsDispatcher.ANIM_FRAME_PROGRESS[i] > RemoteViewsDispatcher.ANIM_FRAME_PROGRESS[i - 1]
            )
        }
    }
}
