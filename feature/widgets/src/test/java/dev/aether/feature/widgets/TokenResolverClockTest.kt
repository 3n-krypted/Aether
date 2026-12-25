package dev.aether.feature.widgets

import dev.aether.feature.widgets.engine.TokenResolver
import org.junit.Assert.assertEquals
import org.junit.Test

class TokenResolverClockTest {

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
