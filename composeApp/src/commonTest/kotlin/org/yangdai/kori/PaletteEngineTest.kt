package org.yangdai.kori

import androidx.compose.ui.graphics.toArgb
import org.yangdai.kori.presentation.screen.settings.AppColor
import org.yangdai.kori.presentation.screen.settings.AppPaletteStyle
import org.yangdai.kori.presentation.theme.generateColorScheme
import org.yangdai.kori.presentation.theme.resolveSeedArgb
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

class PaletteEngineTest {

    @Test
    fun allStylesAndPresetsGenerateValidSchemes() {
        for (style in AppPaletteStyle.entries) {
            for (preset in AppColor.gridPresets) {
                val seed = resolveSeedArgb(preset, customSeedColor = 0xFF00BFA5.toInt())
                val light = generateColorScheme(seed, style, isDark = false)
                val dark = generateColorScheme(seed, style, isDark = true)

                assertNotEquals(light.surface, dark.surface, "Surface should differ between light and dark for $style/$preset")
                assertEquals(0xFF, (light.primary.toArgb() ushr 24) and 0xFF)
                assertEquals(0xFF, (dark.primary.toArgb() ushr 24) and 0xFF)
            }
        }
    }

    @Test
    fun candyPopHasPureWhiteLightSurface() {
        val scheme = generateColorScheme(
            seedArgb = AppColor.AMBER.seedArgb,
            style = AppPaletteStyle.CANDY_POP,
            isDark = false
        )
        assertEquals(0xFFFFFFFF.toInt(), scheme.surface.toArgb())
        assertEquals(0xFFFFFFFF.toInt(), scheme.background.toArgb())
    }

    @Test
    fun chromaPreservesMonochromeGreySeed() {
        val scheme = generateColorScheme(
            seedArgb = AppColor.BLACK.seedArgb,
            style = AppPaletteStyle.CHROMA,
            isDark = false
        )
        val primaryArgb = scheme.primary.toArgb()
        val r = (primaryArgb shr 16) and 0xFF
        val g = (primaryArgb shr 8) and 0xFF
        val b = primaryArgb and 0xFF
        assertTrue(kotlin.math.abs(r - g) <= 2 && kotlin.math.abs(g - b) <= 2, "Expected neutral grey primary, got #$r,$g,$b")
    }

    @Test
    fun resolveSeedArgbSupportsDynamicLinkageAndFallback() {
        val wallpaperAccent = 0xFF33AA77.toInt()
        assertEquals(
            wallpaperAccent,
            resolveSeedArgb(AppColor.DYNAMIC, customSeedColor = 0xFF112233.toInt(), dynamicSeedArgb = wallpaperAccent)
        )
        assertEquals(
            AppColor.PURPLE.seedArgb,
            resolveSeedArgb(AppColor.DYNAMIC, customSeedColor = 0xFF112233.toInt(), dynamicSeedArgb = null)
        )
        assertEquals(
            0xFF112233.toInt(),
            resolveSeedArgb(AppColor.CUSTOM, customSeedColor = 0x00112233, dynamicSeedArgb = wallpaperAccent)
        )
    }

    @Test
    fun legacyAppColorIdsRemainCompatible() {
        assertEquals(AppColor.DYNAMIC, AppColor.fromInt(0))
        assertEquals(AppColor.PURPLE, AppColor.fromInt(1))
        assertEquals(AppColor.BLUE, AppColor.fromInt(2))
        assertEquals(AppColor.GREEN, AppColor.fromInt(3))
        assertEquals(AppColor.ORANGE, AppColor.fromInt(4))
        assertEquals(AppColor.RED, AppColor.fromInt(5))
        assertEquals(AppColor.CYAN, AppColor.fromInt(6))
        assertEquals(AppColor.BLACK, AppColor.fromInt(7))
        assertEquals(12, AppColor.gridPresets.size)
        assertEquals(20, AppPaletteStyle.entries.size)
    }
}
