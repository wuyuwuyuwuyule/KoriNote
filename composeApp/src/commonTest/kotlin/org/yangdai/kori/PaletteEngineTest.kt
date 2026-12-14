package org.yangdai.kori

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import org.yangdai.kori.presentation.screen.settings.AppColor
import org.yangdai.kori.presentation.screen.settings.AppPaletteStyle
import org.yangdai.kori.presentation.screen.settings.DEFAULT_SUB_FOLDER_PILL_FIXED_COLOR
import org.yangdai.kori.presentation.screen.settings.PIN_FIXED_GOLD_ARGB
import org.yangdai.kori.presentation.screen.settings.PinColorMode
import org.yangdai.kori.presentation.screen.settings.PinColorMode.Companion.toInt
import org.yangdai.kori.presentation.screen.settings.SubFolderPillColorMode
import org.yangdai.kori.presentation.screen.settings.SubFolderPillColorMode.Companion.toInt
import org.yangdai.kori.presentation.theme.generateColorScheme
import org.yangdai.kori.presentation.theme.resolvePinAccentColor
import org.yangdai.kori.presentation.theme.resolveSeedArgb
import org.yangdai.kori.presentation.theme.resolveSubFolderPillPalette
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

    @Test
    fun pinColorModesResolveExpectedAccents() {
        val scheme = generateColorScheme(
            seedArgb = AppColor.BLUE.seedArgb,
            style = AppPaletteStyle.CANDY_POP,
            isDark = false
        )
        assertEquals(Color(PIN_FIXED_GOLD_ARGB), resolvePinAccentColor(PinColorMode.FIXED_GOLD, scheme))
        assertEquals(scheme.primary, resolvePinAccentColor(PinColorMode.PRIMARY, scheme))
        assertEquals(scheme.tertiary, resolvePinAccentColor(PinColorMode.TERTIARY, scheme))

        for (mode in PinColorMode.entries) {
            assertEquals(mode, PinColorMode.fromInt(mode.toInt()))
        }
        assertEquals(PinColorMode.FIXED_GOLD, PinColorMode.fromInt(999))
    }

    @Test
    fun subFolderPillModesAndCustomFixedColorsResolveCleanly() {
        val lightScheme = generateColorScheme(AppColor.INDIGO.seedArgb, AppPaletteStyle.VIBRANT, isDark = false)
        val darkScheme = generateColorScheme(AppColor.INDIGO.seedArgb, AppPaletteStyle.VIBRANT, isDark = true)

        assertEquals(
            lightScheme.primary,
            resolveSubFolderPillPalette(SubFolderPillColorMode.PRIMARY, 0, lightScheme, isDark = false).selectedText
        )
        assertEquals(
            darkScheme.tertiary,
            resolveSubFolderPillPalette(SubFolderPillColorMode.TERTIARY, 0, darkScheme, isDark = true).selectedText
        )

        // Default fixed gold keeps original amber text tones
        val defaultLight = resolveSubFolderPillPalette(
            SubFolderPillColorMode.FIXED,
            DEFAULT_SUB_FOLDER_PILL_FIXED_COLOR,
            lightScheme,
            isDark = false
        )
        val defaultDark = resolveSubFolderPillPalette(
            SubFolderPillColorMode.FIXED,
            DEFAULT_SUB_FOLDER_PILL_FIXED_COLOR,
            darkScheme,
            isDark = true
        )
        assertEquals(0xFF8C5200.toInt(), defaultLight.selectedText.toArgb())
        assertEquals(0xFFFFD17A.toInt(), defaultDark.selectedText.toArgb())

        // Arbitrary fixed colors (including extremes) produce distinct, opaque readable text in light vs dark
        val testColors = listOf(0xFF1976D2.toInt(), 0xFFD81B60.toInt(), 0xFFFFFFFF.toInt(), 0xFF000000.toInt())
        for (argb in testColors) {
            val lightPill = resolveSubFolderPillPalette(SubFolderPillColorMode.FIXED, argb, lightScheme, isDark = false)
            val darkPill = resolveSubFolderPillPalette(SubFolderPillColorMode.FIXED, argb, darkScheme, isDark = true)
            assertNotEquals(lightPill.selectedText, darkPill.selectedText)
            assertEquals(0xFF, (lightPill.selectedText.toArgb() ushr 24) and 0xFF)
            assertEquals(0xFF, (darkPill.selectedText.toArgb() ushr 24) and 0xFF)
        }

        for (mode in SubFolderPillColorMode.entries) {
            assertEquals(mode, SubFolderPillColorMode.fromInt(mode.toInt()))
        }
        assertEquals(SubFolderPillColorMode.FIXED, SubFolderPillColorMode.fromInt(-1))
    }
}
