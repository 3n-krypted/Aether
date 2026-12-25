package dev.aether.feature.widgets

import dev.aether.feature.widgets.engine.TokenResolver
import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.Locale
import java.util.TimeZone

class TokenResolverClockTest {

    @Test
    fun resolveAccurateNextAlarm_prefersSystemAlarmOverHyperOsPreAlarm() {
        val tz = TimeZone.getTimeZone("Asia/Manila")
        val nowMs = 1798195684000L // Fri Dec 25 18:48:04 +08:00 2026
        val preAlarm1h = 1798228800000L // Sat 04:00:00 (ALARM_ARRIVING)
        val preAlarm15m = 1798231500000L // Sat 04:45:00 (ALARM_ARRIVING_TRANSPARENT)
        val realAlarm = 1798232400000L // Sat 05:00:00 (ALARM_ALERT)

        assertEquals(
            realAlarm,
            TokenResolver.resolveAccurateNextAlarmEpochMs(
                rawTriggerMs = preAlarm1h,
                systemAlarmText = "Sat 05:00",
                nowMs = nowMs,
                timeZone = tz,
                locale = Locale.US
            )
        )
        assertEquals(
            realAlarm,
            TokenResolver.resolveAccurateNextAlarmEpochMs(
                rawTriggerMs = preAlarm15m,
                systemAlarmText = "Sat 5:00 AM",
                nowMs = nowMs,
                timeZone = tz,
                locale = Locale.US
            )
        )
        // Exact match or non-Xiaomi device falls back to rawTriggerMs
        assertEquals(
            realAlarm,
            TokenResolver.resolveAccurateNextAlarmEpochMs(
                rawTriggerMs = realAlarm,
                systemAlarmText = null,
                nowMs = nowMs,
                timeZone = tz,
                locale = Locale.US
            )
        )
        // Unrelated alarm far in future (>3h) keeps rawTriggerMs
        val earlierAlarm = preAlarm1h - 60_000L
        assertEquals(
            earlierAlarm,
            TokenResolver.resolveAccurateNextAlarmEpochMs(
                rawTriggerMs = earlierAlarm,
                systemAlarmText = "Sun 05:00",
                nowMs = nowMs,
                timeZone = tz,
                locale = Locale.US
            )
        )
    }

    @Test
    fun applyClockPreference_stripsOnlyStandaloneAmPmTokens() {
        assertEquals("HH:mm", TokenResolver.applyClockPreference("h:mm a", use12HourClock = false))
        assertEquals("h:mm a", TokenResolver.applyClockPreference("h:mm a", use12HourClock = true))

        assertEquals("HH:mm", TokenResolver.applyClockPreference("h:mma", use12HourClock = false))
        assertEquals("h:mma", TokenResolver.applyClockPreference("h:mma", use12HourClock = true))

        assertEquals("HH:mm", TokenResolver.applyClockPreference("h:mm\u00A0a", use12HourClock = false))

        assertEquals("HH:mm 'at' HH:mm", TokenResolver.applyClockPreference("h:mm 'at' h:mm", use12HourClock = false))
        assertEquals("h:mm 'at' h:mm", TokenResolver.applyClockPreference("HH:mm 'at' HH:mm", use12HourClock = true))

        assertEquals("day", TokenResolver.applyClockPreference("day", use12HourClock = false))
        assertEquals("day", TokenResolver.applyClockPreference("day", use12HourClock = true))

        assertEquals("HH:mm 'o''clock'", TokenResolver.applyClockPreference("h:mm 'o''clock' a", use12HourClock = false))
        assertEquals("h:mm 'o''clock' a", TokenResolver.applyClockPreference("HH:mm 'o''clock' a", use12HourClock = true))

        assertEquals("h:mm a", TokenResolver.applyClockPreference("h:mm a", use12HourClock = null))

        // Additional edge cases
        assertEquals("HH:mm", TokenResolver.applyClockPreference("a h:mm", use12HourClock = false))
        assertEquals("HH:mm", TokenResolver.applyClockPreference("h:mm aa", use12HourClock = false))
        assertEquals("HH:mm 'at' HH:mm", TokenResolver.applyClockPreference("h:mm 'at' h:mm a", use12HourClock = false))
        assertEquals("EEEE, MMMM d", TokenResolver.applyClockPreference("EEEE, MMMM d", use12HourClock = false))
        assertEquals("'am' HH:mm", TokenResolver.applyClockPreference("'am' h:mm a", use12HourClock = false))
    }
}
