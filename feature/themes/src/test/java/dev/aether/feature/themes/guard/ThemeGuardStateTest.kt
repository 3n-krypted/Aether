package dev.aether.feature.themes.guard

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

class ThemeGuardStateTest {

    @Test
    fun snapshotDerivedFlagsMatchEnabledAndConnectionState() {
        val off = ThemeGuardSnapshot()
        assertFalse(off.isActive)
        assertFalse(off.isPausedBySystem)
        assertFalse(off.isBootStartBlocked)
        assertFalse(off.isTimedOut)

        val paused = ThemeGuardSnapshot(isEnabledInSettings = true, isServiceConnected = false)
        assertFalse(paused.isActive)
        assertTrue(paused.isPausedBySystem)

        val active = ThemeGuardSnapshot(isEnabledInSettings = true, isServiceConnected = true)
        assertTrue(active.isActive)
        assertFalse(active.isPausedBySystem)
    }

    @Test
    fun bootBlockedTransitionDisconnectsAndRecordsTimestampAndReason() {
        val initial = ThemeGuardSnapshot(isEnabledInSettings = true, isServiceConnected = true, blockedCount = 3)
        val blocked = ThemeGuardState.applyStartRestrictedTransition(
            current = initial,
            timestampMs = 1_700_000_000_000L,
            reason = "  boot ForegroundServiceStartNotAllowedException: denied  "
        )

        assertTrue(blocked.isEnabledInSettings)
        assertFalse(blocked.isServiceConnected)
        assertFalse(blocked.isActive)
        assertTrue(blocked.isPausedBySystem)
        assertTrue(blocked.isBootStartBlocked)
        assertEquals(1_700_000_000_000L, blocked.lastStartRestrictedAtMs)
        assertEquals("boot ForegroundServiceStartNotAllowedException: denied", blocked.lastStartRestrictedReason)
        assertEquals(3, blocked.blockedCount)
    }

    @Test
    fun blankStartRestrictedAndTimeoutReasonsFallBackToDefaults() {
        val restricted = ThemeGuardState.applyStartRestrictedTransition(
            current = ThemeGuardSnapshot(),
            timestampMs = 42L,
            reason = "   "
        )
        assertEquals("Foreground service start restricted by OS", restricted.lastStartRestrictedReason)

        val timedOut = ThemeGuardState.applyTimeoutTransition(
            current = ThemeGuardSnapshot(),
            timestampMs = 99L,
            reason = ""
        )
        assertEquals("Foreground service timeout reached", timedOut.lastTimeoutReason)
    }

    @Test
    fun timeoutTransitionDisconnectsWithoutWipingBootFlagOrBlockedStats() {
        val initial = ThemeGuardSnapshot(
            isEnabledInSettings = true,
            isServiceConnected = true,
            blockedCount = 5,
            lastBlockedAtMs = 1_699_000_000_000L
        )
        val timedOut = ThemeGuardState.applyTimeoutTransition(
            current = initial,
            timestampMs = 1_700_000_123_456L,
            reason = "FGS timeout (startId=7, fgsType=1073741824)"
        )

        assertFalse(timedOut.isServiceConnected)
        assertTrue(timedOut.isPausedBySystem)
        assertTrue(timedOut.isTimedOut)
        assertEquals(1_700_000_123_456L, timedOut.lastTimeoutAtMs)
        assertEquals("FGS timeout (startId=7, fgsType=1073741824)", timedOut.lastTimeoutReason)
        assertEquals(5, timedOut.blockedCount)
        assertEquals(1_699_000_000_000L, timedOut.lastBlockedAtMs)
    }

    @Test
    fun disconnectPreservesDiagnosticFlagsAndReconnectClearsActiveFailures() {
        val restrictedAndTimedOut = ThemeGuardState.applyTimeoutTransition(
            current = ThemeGuardState.applyStartRestrictedTransition(
                current = ThemeGuardSnapshot(isEnabledInSettings = true, blockedCount = 2),
                timestampMs = 1000L,
                reason = "boot SecurityException"
            ),
            timestampMs = 2000L,
            reason = "FGS timeout (startId=2)"
        )

        val disconnectedAgain = ThemeGuardState.applyConnectedTransition(restrictedAndTimedOut, connected = false)
        assertTrue(disconnectedAgain.isBootStartBlocked)
        assertTrue(disconnectedAgain.isTimedOut)
        assertEquals("boot SecurityException", disconnectedAgain.lastStartRestrictedReason)
        assertEquals("FGS timeout (startId=2)", disconnectedAgain.lastTimeoutReason)

        val recovered = ThemeGuardState.applyConnectedTransition(disconnectedAgain, connected = true)
        assertTrue(recovered.isServiceConnected)
        assertTrue(recovered.isActive)
        assertFalse(recovered.isBootStartBlocked)
        assertNull(recovered.lastStartRestrictedReason)
        assertEquals(1000L, recovered.lastStartRestrictedAtMs)
        assertFalse(recovered.isTimedOut)
        assertNull(recovered.lastTimeoutReason)
        assertEquals(2000L, recovered.lastTimeoutAtMs)
        assertEquals(2, recovered.blockedCount)
    }

    @Test
    fun blockedAndResetTransitionsUpdateOnlyStats() {
        val hit1 = ThemeGuardState.applyBlockedTransition(ThemeGuardSnapshot(isTimedOut = true), 111L)
        assertEquals(1, hit1.blockedCount)
        assertEquals(111L, hit1.lastBlockedAtMs)
        assertTrue(hit1.isTimedOut)

        val hit2 = ThemeGuardState.applyBlockedTransition(hit1, 222L)
        assertEquals(2, hit2.blockedCount)
        assertEquals(222L, hit2.lastBlockedAtMs)

        val reset = ThemeGuardState.applyResetStatsTransition(hit2)
        assertEquals(0, reset.blockedCount)
        assertEquals(0L, reset.lastBlockedAtMs)
        assertTrue(reset.isTimedOut)
    }

    @Test
    fun formatBlockedSummaryHandlesZeroNoTimestampSameDayAndOlderDates() {
        assertEquals("0", ThemeGuardState.formatBlockedSummary(ThemeGuardSnapshot(blockedCount = 0)))
        assertEquals(
            "4",
            ThemeGuardState.formatBlockedSummary(ThemeGuardSnapshot(blockedCount = 4, lastBlockedAtMs = 0L))
        )

        val nowMs = System.currentTimeMillis()
        val expectedSameDay = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(nowMs))
        assertEquals(
            "2 · $expectedSameDay",
            ThemeGuardState.formatBlockedSummary(ThemeGuardSnapshot(blockedCount = 2, lastBlockedAtMs = nowMs))
        )

        val olderCal = Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, -3) }
        val expectedOlder = SimpleDateFormat("MMM d, HH:mm", Locale.getDefault()).format(olderCal.time)
        assertEquals(
            "7 · $expectedOlder",
            ThemeGuardState.formatBlockedSummary(
                ThemeGuardSnapshot(blockedCount = 7, lastBlockedAtMs = olderCal.timeInMillis)
            )
        )
    }
}
