package dev.aether.feature.widgets

import dev.aether.feature.widgets.engine.RemoteViewsDispatcher
import dev.aether.feature.widgets.model.WidgetSlot
import dev.aether.feature.widgets.model.WidgetStyleOverride
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class WidgetPreviewPolicyTest {

    @Test
    fun eligibility_allowsFirstPublishAndRejectsEmptyOrUnchangedHash() {
        val first = RemoteViewsDispatcher.evaluatePreviewPublishEligibility(
            nowEpochMs = 1_000_000L,
            lastPublishedEpochMs = 0L,
            lastPublishedHash = null,
            candidateHash = "abc123"
        )
        assertTrue(first.shouldPublish)
        assertEquals("eligible", first.reason)

        val empty = RemoteViewsDispatcher.evaluatePreviewPublishEligibility(
            nowEpochMs = 1_000_000L,
            lastPublishedEpochMs = 0L,
            lastPublishedHash = null,
            candidateHash = "   "
        )
        assertFalse(empty.shouldPublish)
        assertEquals("empty_hash", empty.reason)

        val unchanged = RemoteViewsDispatcher.evaluatePreviewPublishEligibility(
            nowEpochMs = 1_000_000L + RemoteViewsDispatcher.PREVIEW_COOLDOWN_MS * 2L,
            lastPublishedEpochMs = 1_000_000L,
            lastPublishedHash = "abc123",
            candidateHash = "abc123"
        )
        assertFalse(unchanged.shouldPublish)
        assertEquals("hash_unchanged", unchanged.reason)
    }

    @Test
    fun eligibility_enforcesThirtyFiveMinuteCooldownAndAllowsAfterExpiry() {
        val cooldown = RemoteViewsDispatcher.PREVIEW_COOLDOWN_MS
        assertTrue("Cooldown must stay >= 35 minutes for ~2/hr OS rate limit", cooldown >= 35L * 60L * 1000L)

        val publishedAt = 10_000_000L
        val blocked = RemoteViewsDispatcher.evaluatePreviewPublishEligibility(
            nowEpochMs = publishedAt + cooldown - 1L,
            lastPublishedEpochMs = publishedAt,
            lastPublishedHash = "hash-old",
            candidateHash = "hash-new"
        )
        assertFalse(blocked.shouldPublish)
        assertEquals("cooldown_active", blocked.reason)

        val exactBoundary = RemoteViewsDispatcher.evaluatePreviewPublishEligibility(
            nowEpochMs = publishedAt + cooldown,
            lastPublishedEpochMs = publishedAt,
            lastPublishedHash = "hash-old",
            candidateHash = "hash-new"
        )
        assertTrue(exactBoundary.shouldPublish)
        assertEquals("eligible", exactBoundary.reason)
    }

    @Test
    fun eligibility_handlesBackwardClockJumpWithoutPermanentLock() {
        val decision = RemoteViewsDispatcher.evaluatePreviewPublishEligibility(
            nowEpochMs = 5_000_000L,
            lastPublishedEpochMs = 9_000_000L,
            lastPublishedHash = "hash-old",
            candidateHash = "hash-new"
        )
        assertTrue(decision.shouldPublish)
        assertEquals("eligible", decision.reason)
    }

    @Test
    fun computePreviewDimensions_preservesSlotAspectRatioAndBinderCapForAllFiveSlots() {
        assertEquals(5, WidgetSlot.entries.size)
        for (slot in WidgetSlot.entries) {
            val (w, h) = RemoteViewsDispatcher.computePreviewDimensions(slot)
            assertTrue("$slot width must be >= 64", w >= 64)
            assertTrue("$slot height must be >= 64", h >= 64)
            assertTrue("$slot width must be <= 960", w <= 960)
            assertTrue("$slot height must be <= 960", h <= 960)
            val bytes = w.toLong() * h.toLong() * 4L
            assertTrue(
                "$slot bitmap bytes ($bytes) must fit under ${RemoteViewsDispatcher.MAX_PREVIEW_BITMAP_BYTES}",
                bytes <= RemoteViewsDispatcher.MAX_PREVIEW_BITMAP_BYTES
            )
            val expectedRatio = slot.defaultWidthDp.toDouble() / slot.defaultHeightDp.toDouble()
            val actualRatio = w.toDouble() / h.toDouble()
            assertTrue(
                "$slot aspect ratio drift too high: expected=$expectedRatio actual=$actualRatio",
                abs(actualRatio - expectedRatio) / expectedRatio <= 0.015
            )
        }
    }

    @Test
    fun computePreviewHash_isDeterministicAndSensitiveToVisualInputs() {
        val base = RemoteViewsDispatcher.computePreviewHash(
            slot = WidgetSlot.SLOT_4X2,
            bundleId = "bundle-1",
            presetJson = "{\"layers\":[]}\r\n",
            styleOverride = WidgetStyleOverride(),
            nightModeMask = 0x20,
            widthPx = 580,
            heightPx = 273
        )
        val sameNormalized = RemoteViewsDispatcher.computePreviewHash(
            slot = WidgetSlot.SLOT_4X2,
            bundleId = "bundle-1",
            presetJson = "{\"layers\":[]}\n",
            styleOverride = WidgetStyleOverride(),
            nightModeMask = 0x20,
            widthPx = 580,
            heightPx = 273
        )
        val diffSlot = RemoteViewsDispatcher.computePreviewHash(
            slot = WidgetSlot.SLOT_2X2,
            bundleId = "bundle-1",
            presetJson = "{\"layers\":[]}\n",
            styleOverride = WidgetStyleOverride(),
            nightModeMask = 0x20,
            widthPx = 398,
            heightPx = 398
        )
        val diffNight = RemoteViewsDispatcher.computePreviewHash(
            slot = WidgetSlot.SLOT_4X2,
            bundleId = "bundle-1",
            presetJson = "{\"layers\":[]}\n",
            styleOverride = WidgetStyleOverride(),
            nightModeMask = 0x10,
            widthPx = 580,
            heightPx = 273
        )
        val diffStyle = RemoteViewsDispatcher.computePreviewHash(
            slot = WidgetSlot.SLOT_4X2,
            bundleId = "bundle-1",
            presetJson = "{\"layers\":[]}\n",
            styleOverride = WidgetStyleOverride(backgroundOpacity = 0.7f),
            nightModeMask = 0x20,
            widthPx = 580,
            heightPx = 273
        )

        assertEquals(base, sameNormalized)
        assertEquals(64, base.length)
        assertNotEquals(base, diffSlot)
        assertNotEquals(base, diffNight)
        assertNotEquals(base, diffStyle)
    }
}
