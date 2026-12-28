package dev.aether.feature.widgets

import dev.aether.feature.widgets.engine.HomeScreenVisibilityPolicy
import dev.aether.feature.widgets.engine.HomeSignalSource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HomeScreenVisibilityPolicyTest {

    @Test
    fun evaluate_disabledPauseInAppsAlwaysAllowsUpdates() {
        val decision = HomeScreenVisibilityPolicy.evaluate(
            wallpaperVisible = false,
            shizukuHomeVisible = false,
            keyguardLocked = true,
            pauseInApps = false
        )
        assertTrue(decision.effectiveHomeVisible)
        assertFalse(decision.isPausedInApp)
        assertEquals(HomeSignalSource.WALLPAPER_AND_SHIZUKU, decision.signalSource)
    }

    @Test
    fun evaluate_keyguardLockedPausesWithoutMarkingInApp() {
        val decision = HomeScreenVisibilityPolicy.evaluate(
            wallpaperVisible = true,
            shizukuHomeVisible = true,
            keyguardLocked = true,
            pauseInApps = true
        )
        assertFalse(decision.effectiveHomeVisible)
        assertFalse(decision.isPausedInApp)
    }

    @Test
    fun evaluate_noSignalsFallsBackToScreenOnBehavior() {
        val decision = HomeScreenVisibilityPolicy.evaluate(
            wallpaperVisible = null,
            shizukuHomeVisible = null,
            keyguardLocked = false,
            pauseInApps = true
        )
        assertTrue(decision.effectiveHomeVisible)
        assertFalse(decision.isPausedInApp)
        assertEquals(HomeSignalSource.NONE, decision.signalSource)
    }

    @Test
    fun evaluate_singleSignalControlsVisibility() {
        val wpHome = HomeScreenVisibilityPolicy.evaluate(true, null, false, true)
        assertTrue(wpHome.effectiveHomeVisible)
        assertFalse(wpHome.isPausedInApp)
        assertEquals(HomeSignalSource.WALLPAPER, wpHome.signalSource)

        val wpApp = HomeScreenVisibilityPolicy.evaluate(false, null, false, true)
        assertFalse(wpApp.effectiveHomeVisible)
        assertTrue(wpApp.isPausedInApp)
        assertEquals(HomeSignalSource.WALLPAPER, wpApp.signalSource)

        val szHome = HomeScreenVisibilityPolicy.evaluate(null, true, false, true)
        assertTrue(szHome.effectiveHomeVisible)
        assertFalse(szHome.isPausedInApp)
        assertEquals(HomeSignalSource.SHIZUKU, szHome.signalSource)

        val szApp = HomeScreenVisibilityPolicy.evaluate(null, false, false, true)
        assertFalse(szApp.effectiveHomeVisible)
        assertTrue(szApp.isPausedInApp)
        assertEquals(HomeSignalSource.SHIZUKU, szApp.signalSource)
    }

    @Test
    fun evaluate_combinedSignalsRequireBothVisible() {
        val bothTrue = HomeScreenVisibilityPolicy.evaluate(true, true, false, true)
        assertTrue(bothTrue.effectiveHomeVisible)
        assertFalse(bothTrue.isPausedInApp)
        assertEquals(HomeSignalSource.WALLPAPER_AND_SHIZUKU, bothTrue.signalSource)

        val wpFalse = HomeScreenVisibilityPolicy.evaluate(false, true, false, true)
        assertFalse(wpFalse.effectiveHomeVisible)
        assertTrue(wpFalse.isPausedInApp)

        val szFalse = HomeScreenVisibilityPolicy.evaluate(true, false, false, true)
        assertFalse(szFalse.effectiveHomeVisible)
        assertTrue(szFalse.isPausedInApp)

        val bothFalse = HomeScreenVisibilityPolicy.evaluate(false, false, false, true)
        assertFalse(bothFalse.effectiveHomeVisible)
        assertTrue(bothFalse.isPausedInApp)
    }
}
