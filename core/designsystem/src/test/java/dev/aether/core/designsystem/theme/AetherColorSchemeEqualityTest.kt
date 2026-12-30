package dev.aether.core.designsystem.theme

import androidx.compose.ui.graphics.Color
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AetherColorSchemeEqualityTest {

    @Test
    fun identicalSchemesMatchByValue() {
        val a = AetherMaterialMonoDarkScheme.copy()
        val b = AetherMaterialMonoDarkScheme.copy()
        assertTrue(areAetherColorSchemesEqual(a, b))
    }

    @Test
    fun differentSurfaceOrPrimaryColorsDoNotMatch() {
        val base = AetherMaterialMonoLightScheme
        assertFalse(areAetherColorSchemesEqual(base, base.copy(primary = Color(0xFF336699))))
        assertFalse(areAetherColorSchemesEqual(base, base.copy(surface = Color(0xFFFFFFFF))))
        assertFalse(areAetherColorSchemesEqual(base, AetherMaterialMonoDarkScheme))
    }

    @Test
    fun appearanceEnumParsingFallsBackSafely() {
        assertEquals(AetherThemeMode.DARK, AetherThemeMode.fromKey("dark"))
        assertEquals(AetherThemeMode.LIGHT, AetherThemeMode.fromKey("LIGHT"))
        assertEquals(AetherThemeMode.SYSTEM, AetherThemeMode.fromKey("unknown"))
        assertEquals(AetherColorSource.MATERIAL_MONO, AetherColorSource.fromKey("mono"))
        assertEquals(AetherColorSource.DYNAMIC, AetherColorSource.fromKey(null))
    }
}
