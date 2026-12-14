package org.yangdai.kori.presentation.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import com.materialkolor.hct.Cam16
import com.materialkolor.hct.Hct
import com.materialkolor.palettes.TonalPalette
import com.materialkolor.scheme.DynamicScheme
import com.materialkolor.scheme.SchemeContent
import com.materialkolor.scheme.SchemeExpressive
import com.materialkolor.scheme.SchemeFidelity
import com.materialkolor.scheme.SchemeFruitSalad
import com.materialkolor.scheme.SchemeMonochrome
import com.materialkolor.scheme.SchemeNeutral
import com.materialkolor.scheme.SchemeRainbow
import com.materialkolor.scheme.SchemeTonalSpot
import com.materialkolor.scheme.SchemeVibrant
import org.yangdai.kori.presentation.screen.settings.AppColor
import org.yangdai.kori.presentation.screen.settings.AppPaletteStyle
import org.yangdai.kori.presentation.screen.settings.DEFAULT_SUB_FOLDER_PILL_FIXED_COLOR
import org.yangdai.kori.presentation.screen.settings.PIN_FIXED_GOLD_ARGB
import org.yangdai.kori.presentation.screen.settings.PinColorMode
import org.yangdai.kori.presentation.screen.settings.SubFolderPillColorMode
import kotlin.math.max

/**
 * Resolves the effective ARGB seed color for a given [AppColor] choice.
 * For [AppColor.DYNAMIC], callers on Android 12+ should pass the wallpaper accent seed
 * via [dynamicSeedArgb]; on unsupported platforms it falls back to [AppColor.PURPLE].
 */
fun resolveSeedArgb(
    color: AppColor,
    customSeedColor: Int,
    dynamicSeedArgb: Int? = null
): Int = when (color) {
    AppColor.DYNAMIC -> dynamicSeedArgb ?: AppColor.PURPLE.seedArgb
    AppColor.CUSTOM -> customSeedColor or (0xFF shl 24)
    else -> color.seedArgb
}

/**
 * Resolves the global pinned-indicator accent color.
 * Fixed mode is intentionally locked to the signature gold (#F5A623).
 */
fun resolvePinAccentColor(
    mode: PinColorMode,
    colorScheme: ColorScheme
): Color = when (mode) {
    PinColorMode.FIXED_GOLD -> Color(PIN_FIXED_GOLD_ARGB)
    PinColorMode.PRIMARY -> colorScheme.primary
    PinColorMode.TERTIARY -> colorScheme.tertiary
}

@Immutable
data class SubFolderPillPalette(
    val selectedContainer: Color,
    val selectedBorder: Color,
    val selectedText: Color
)

/**
 * Resolves the selected-state colors for the secondary subfolder pill bar.
 * For arbitrary user-chosen fixed colors, HCT tone adaptation ensures crisp legibility
 * in both light and dark modes while preserving the original amber look for the default gold.
 */
fun resolveSubFolderPillPalette(
    mode: SubFolderPillColorMode,
    fixedColorArgb: Int,
    colorScheme: ColorScheme,
    isDark: Boolean
): SubFolderPillPalette = when (mode) {
    SubFolderPillColorMode.PRIMARY -> SubFolderPillPalette(
        selectedContainer = colorScheme.primary.copy(alpha = if (isDark) 0.22f else 0.14f),
        selectedBorder = colorScheme.primary.copy(alpha = if (isDark) 0.85f else 0.72f),
        selectedText = colorScheme.primary
    )

    SubFolderPillColorMode.TERTIARY -> SubFolderPillPalette(
        selectedContainer = colorScheme.tertiary.copy(alpha = if (isDark) 0.22f else 0.14f),
        selectedBorder = colorScheme.tertiary.copy(alpha = if (isDark) 0.85f else 0.72f),
        selectedText = colorScheme.tertiary
    )

    SubFolderPillColorMode.FIXED -> {
        val opaqueArgb = fixedColorArgb or (0xFF shl 24)
        if (opaqueArgb == DEFAULT_SUB_FOLDER_PILL_FIXED_COLOR) {
            val defaultGold = Color(DEFAULT_SUB_FOLDER_PILL_FIXED_COLOR)
            SubFolderPillPalette(
                selectedContainer = defaultGold.copy(alpha = if (isDark) 0.22f else 0.14f),
                selectedBorder = defaultGold.copy(alpha = if (isDark) 0.85f else 0.75f),
                selectedText = if (isDark) Color(0xFFFFD17A) else Color(0xFF8C5200)
            )
        } else {
            val hct = Hct.fromInt(opaqueArgb)
            val isNearNeutral = hct.chroma < 6.0
            val bgTone = if (isDark) hct.tone.coerceIn(45.0, 75.0) else hct.tone.coerceIn(40.0, 72.0)
            val borderTone = if (isDark) hct.tone.coerceIn(58.0, 82.0) else hct.tone.coerceIn(32.0, 62.0)
            val textTone = if (isDark) 84.0 else 34.0
            val textChroma = if (isNearNeutral) hct.chroma else hct.chroma.coerceAtLeast(32.0)
            SubFolderPillPalette(
                selectedContainer = Color(Hct.from(hct.hue, hct.chroma, bgTone).toInt())
                    .copy(alpha = if (isDark) 0.24f else 0.14f),
                selectedBorder = Color(Hct.from(hct.hue, hct.chroma, borderTone).toInt())
                    .copy(alpha = if (isDark) 0.85f else 0.75f),
                selectedText = Color(Hct.from(hct.hue, textChroma, textTone).toInt())
            )
        }
    }
}

private data class PaletteCacheKey(
    val seedArgb: Int,
    val style: AppPaletteStyle,
    val isDark: Boolean
)

private const val MAX_PALETTE_CACHE_SIZE = 160
private val paletteCache = LinkedHashMap<PaletteCacheKey, ColorScheme>()

/**
 * Generates a full Material 3 [ColorScheme] from a seed ARGB color and [AppPaletteStyle].
 * Supports all 9 official Material Color Utilities schemes plus 11 FlexTones styles
 * (Material-3 legacy, Soft, Vivid, Vivid surfaces, High contrast, Ultra contrast,
 * Jolly, Vivid background, One hue, Candy pop, Chroma).
 */
fun generateColorScheme(
    seedArgb: Int,
    style: AppPaletteStyle,
    isDark: Boolean
): ColorScheme {
    val opaqueSeed = seedArgb or (0xFF shl 24)
    val key = PaletteCacheKey(opaqueSeed, style, isDark)
    paletteCache[key]?.let { return it }

    val generated = when (style) {
        AppPaletteStyle.TONAL_SPOT -> SchemeTonalSpot(
            sourceColorHct = Hct.fromInt(opaqueSeed),
            isDark = isDark,
            contrastLevel = 0.0
        ).toComposeColorScheme()

        AppPaletteStyle.FIDELITY -> SchemeFidelity(
            sourceColorHct = Hct.fromInt(opaqueSeed),
            isDark = isDark,
            contrastLevel = 0.0
        ).toComposeColorScheme()

        AppPaletteStyle.MONOCHROME -> SchemeMonochrome(
            sourceColorHct = Hct.fromInt(opaqueSeed),
            isDark = isDark,
            contrastLevel = 0.0
        ).toComposeColorScheme()

        AppPaletteStyle.NEUTRAL -> SchemeNeutral(
            sourceColorHct = Hct.fromInt(opaqueSeed),
            isDark = isDark,
            contrastLevel = 0.0
        ).toComposeColorScheme()

        AppPaletteStyle.VIBRANT -> SchemeVibrant(
            sourceColorHct = Hct.fromInt(opaqueSeed),
            isDark = isDark,
            contrastLevel = 0.0
        ).toComposeColorScheme()

        AppPaletteStyle.EXPRESSIVE -> SchemeExpressive(
            sourceColorHct = Hct.fromInt(opaqueSeed),
            isDark = isDark,
            contrastLevel = 0.0
        ).toComposeColorScheme()

        AppPaletteStyle.CONTENT -> SchemeContent(
            sourceColorHct = Hct.fromInt(opaqueSeed),
            isDark = isDark,
            contrastLevel = 0.0
        ).toComposeColorScheme()

        AppPaletteStyle.RAINBOW -> SchemeRainbow(
            sourceColorHct = Hct.fromInt(opaqueSeed),
            isDark = isDark,
            contrastLevel = 0.0
        ).toComposeColorScheme()

        AppPaletteStyle.FRUIT_SALAD -> SchemeFruitSalad(
            sourceColorHct = Hct.fromInt(opaqueSeed),
            isDark = isDark,
            contrastLevel = 0.0
        ).toComposeColorScheme()

        AppPaletteStyle.MATERIAL_3_LEGACY -> buildFlexColorScheme(
            seedArgb = opaqueSeed,
            isDark = isDark,
            tones = FlexToneSpec.material3Legacy(isDark)
        )

        AppPaletteStyle.SOFT -> buildFlexColorScheme(
            seedArgb = opaqueSeed,
            isDark = isDark,
            tones = FlexToneSpec.soft(isDark)
        )

        AppPaletteStyle.VIVID -> buildFlexColorScheme(
            seedArgb = opaqueSeed,
            isDark = isDark,
            tones = FlexToneSpec.vivid(isDark)
        )

        AppPaletteStyle.VIVID_SURFACES -> buildFlexColorScheme(
            seedArgb = opaqueSeed,
            isDark = isDark,
            tones = FlexToneSpec.vividSurfaces(isDark)
        )

        AppPaletteStyle.HIGH_CONTRAST -> buildFlexColorScheme(
            seedArgb = opaqueSeed,
            isDark = isDark,
            tones = FlexToneSpec.highContrast(isDark)
        )

        AppPaletteStyle.ULTRA_CONTRAST -> buildFlexColorScheme(
            seedArgb = opaqueSeed,
            isDark = isDark,
            tones = FlexToneSpec.ultraContrast(isDark)
        )

        AppPaletteStyle.JOLLY -> buildFlexColorScheme(
            seedArgb = opaqueSeed,
            isDark = isDark,
            tones = FlexToneSpec.jolly(isDark)
        )

        AppPaletteStyle.VIVID_BACKGROUND -> buildFlexColorScheme(
            seedArgb = opaqueSeed,
            isDark = isDark,
            tones = FlexToneSpec.vividBackground(isDark)
        )

        AppPaletteStyle.ONE_HUE -> buildFlexColorScheme(
            seedArgb = opaqueSeed,
            isDark = isDark,
            tones = FlexToneSpec.oneHue(isDark)
        )

        AppPaletteStyle.CANDY_POP -> buildFlexColorScheme(
            seedArgb = opaqueSeed,
            isDark = isDark,
            tones = FlexToneSpec.candyPop(isDark)
        )

        AppPaletteStyle.CHROMA -> buildFlexColorScheme(
            seedArgb = opaqueSeed,
            isDark = isDark,
            tones = FlexToneSpec.chroma(isDark)
        )
    }

    if (paletteCache.size >= MAX_PALETTE_CACHE_SIZE) {
        val oldestKey = paletteCache.keys.firstOrNull()
        if (oldestKey != null) {
            paletteCache.remove(oldestKey)
        }
    }
    paletteCache[key] = generated
    return generated
}

private fun DynamicScheme.toComposeColorScheme(): ColorScheme = ColorScheme(
    primary = Color(primary),
    onPrimary = Color(onPrimary),
    primaryContainer = Color(primaryContainer),
    onPrimaryContainer = Color(onPrimaryContainer),
    inversePrimary = Color(inversePrimary),
    secondary = Color(secondary),
    onSecondary = Color(onSecondary),
    secondaryContainer = Color(secondaryContainer),
    onSecondaryContainer = Color(onSecondaryContainer),
    tertiary = Color(tertiary),
    onTertiary = Color(onTertiary),
    tertiaryContainer = Color(tertiaryContainer),
    onTertiaryContainer = Color(onTertiaryContainer),
    background = Color(background),
    onBackground = Color(onBackground),
    surface = Color(surface),
    onSurface = Color(onSurface),
    surfaceVariant = Color(surfaceVariant),
    onSurfaceVariant = Color(onSurfaceVariant),
    surfaceTint = Color(surfaceTint),
    inverseSurface = Color(inverseSurface),
    inverseOnSurface = Color(inverseOnSurface),
    error = Color(error),
    onError = Color(onError),
    errorContainer = Color(errorContainer),
    onErrorContainer = Color(onErrorContainer),
    outline = Color(outline),
    outlineVariant = Color(outlineVariant),
    scrim = Color(scrim),
    surfaceBright = Color(surfaceBright),
    surfaceDim = Color(surfaceDim),
    surfaceContainer = Color(surfaceContainer),
    surfaceContainerHigh = Color(surfaceContainerHigh),
    surfaceContainerHighest = Color(surfaceContainerHighest),
    surfaceContainerLow = Color(surfaceContainerLow),
    surfaceContainerLowest = Color(surfaceContainerLowest),
    primaryFixed = Color(primaryFixed),
    primaryFixedDim = Color(primaryFixedDim),
    onPrimaryFixed = Color(onPrimaryFixed),
    onPrimaryFixedVariant = Color(onPrimaryFixedVariant),
    secondaryFixed = Color(secondaryFixed),
    secondaryFixedDim = Color(secondaryFixedDim),
    onSecondaryFixed = Color(onSecondaryFixed),
    onSecondaryFixedVariant = Color(onSecondaryFixedVariant),
    tertiaryFixed = Color(tertiaryFixed),
    tertiaryFixedDim = Color(tertiaryFixedDim),
    onTertiaryFixed = Color(onTertiaryFixed),
    onTertiaryFixedVariant = Color(onTertiaryFixedVariant)
)

private fun isMonochromeArgb(argb: Int): Boolean {
    val r = (argb shr 16) and 0xFF
    val g = (argb shr 8) and 0xFF
    val b = argb and 0xFF
    return r == g && g == b
}

private fun sanitizeDegrees(degrees: Double): Double {
    var result = degrees % 360.0
    if (result < 0.0) result += 360.0
    return result
}

private fun buildFlexColorScheme(
    seedArgb: Int,
    isDark: Boolean,
    tones: FlexToneSpec
): ColorScheme {
    val hue: Double
    val chroma: Double
    if (tones.useCam16) {
        val cam = Cam16.fromInt(seedArgb)
        hue = cam.hue
        chroma = cam.chroma
    } else {
        val hct = Hct.fromInt(seedArgb)
        hue = hct.hue
        chroma = hct.chroma
    }

    val monochromeZero = tones.respectMonochromeSeed && isMonochromeArgb(seedArgb)

    val primaryChroma = if (monochromeZero) 0.0 else max(
        tones.primaryMinChroma ?: 48.0,
        tones.primaryChroma ?: chroma
    )
    val secondaryChroma = if (monochromeZero) 0.0 else max(
        tones.secondaryMinChroma ?: 0.0,
        tones.secondaryChroma ?: chroma
    )
    val tertiaryHue = sanitizeDegrees(hue + (tones.tertiaryHueRotation ?: 60.0))
    val tertiaryChroma = if (monochromeZero) 0.0 else max(
        tones.tertiaryMinChroma ?: 0.0,
        tones.tertiaryChroma ?: chroma
    )
    val neutralChroma = if (monochromeZero) 0.0 else max(
        tones.neutralMinChroma ?: 0.0,
        tones.neutralChroma ?: chroma
    )
    val neutralVariantChroma = if (monochromeZero) 0.0 else max(
        tones.neutralVariantMinChroma ?: 0.0,
        tones.neutralVariantChroma ?: chroma
    )

    val primary = TonalPalette.fromHueAndChroma(hue, primaryChroma)
    val secondary = TonalPalette.fromHueAndChroma(hue, secondaryChroma)
    val tertiary = TonalPalette.fromHueAndChroma(tertiaryHue, tertiaryChroma)
    val error = TonalPalette.fromHueAndChroma(25.0, 84.0)
    val neutral = TonalPalette.fromHueAndChroma(hue, neutralChroma)
    val neutralVariant = TonalPalette.fromHueAndChroma(hue, neutralVariantChroma)

    val surfaceColor = Color(neutral.tone(tones.surfaceTone))
    val onSurfaceColor = Color(neutral.tone(tones.onSurfaceTone))
    val surfaceVariantTone = if (isDark) 30 else 90

    return ColorScheme(
        primary = Color(primary.tone(tones.primaryTone)),
        onPrimary = Color(primary.tone(tones.onPrimaryTone)),
        primaryContainer = Color(primary.tone(tones.primaryContainerTone)),
        onPrimaryContainer = Color(primary.tone(tones.onPrimaryContainerTone)),
        inversePrimary = Color(primary.tone(tones.inversePrimaryTone)),
        secondary = Color(secondary.tone(tones.secondaryTone)),
        onSecondary = Color(secondary.tone(tones.onSecondaryTone)),
        secondaryContainer = Color(secondary.tone(tones.secondaryContainerTone)),
        onSecondaryContainer = Color(secondary.tone(tones.onSecondaryContainerTone)),
        tertiary = Color(tertiary.tone(tones.tertiaryTone)),
        onTertiary = Color(tertiary.tone(tones.onTertiaryTone)),
        tertiaryContainer = Color(tertiary.tone(tones.tertiaryContainerTone)),
        onTertiaryContainer = Color(tertiary.tone(tones.onTertiaryContainerTone)),
        background = surfaceColor,
        onBackground = onSurfaceColor,
        surface = surfaceColor,
        onSurface = onSurfaceColor,
        surfaceVariant = Color(neutralVariant.tone(surfaceVariantTone)),
        onSurfaceVariant = Color(neutralVariant.tone(tones.onSurfaceVariantTone)),
        surfaceTint = Color(primary.tone(tones.surfaceTintTone)),
        inverseSurface = Color(neutral.tone(tones.inverseSurfaceTone)),
        inverseOnSurface = Color(neutral.tone(tones.onInverseSurfaceTone)),
        error = Color(error.tone(tones.errorTone)),
        onError = Color(error.tone(tones.onErrorTone)),
        errorContainer = Color(error.tone(tones.errorContainerTone)),
        onErrorContainer = Color(error.tone(tones.onErrorContainerTone)),
        outline = Color(neutralVariant.tone(tones.outlineTone)),
        outlineVariant = Color(neutralVariant.tone(tones.outlineVariantTone)),
        scrim = Color(neutral.tone(tones.scrimTone)),
        surfaceBright = Color(neutral.tone(tones.surfaceBrightTone)),
        surfaceDim = Color(neutral.tone(tones.surfaceDimTone)),
        surfaceContainer = Color(neutral.tone(tones.surfaceContainerTone)),
        surfaceContainerHigh = Color(neutral.tone(tones.surfaceContainerHighTone)),
        surfaceContainerHighest = Color(neutral.tone(tones.surfaceContainerHighestTone)),
        surfaceContainerLow = Color(neutral.tone(tones.surfaceContainerLowTone)),
        surfaceContainerLowest = Color(neutral.tone(tones.surfaceContainerLowestTone)),
        primaryFixed = Color(primary.tone(tones.primaryFixedTone)),
        primaryFixedDim = Color(primary.tone(tones.primaryFixedDimTone)),
        onPrimaryFixed = Color(primary.tone(tones.onPrimaryFixedTone)),
        onPrimaryFixedVariant = Color(primary.tone(tones.onPrimaryFixedVariantTone)),
        secondaryFixed = Color(secondary.tone(tones.secondaryFixedTone)),
        secondaryFixedDim = Color(secondary.tone(tones.secondaryFixedDimTone)),
        onSecondaryFixed = Color(secondary.tone(tones.onSecondaryFixedTone)),
        onSecondaryFixedVariant = Color(secondary.tone(tones.onSecondaryFixedVariantTone)),
        tertiaryFixed = Color(tertiary.tone(tones.tertiaryFixedTone)),
        tertiaryFixedDim = Color(tertiary.tone(tones.tertiaryFixedDimTone)),
        onTertiaryFixed = Color(tertiary.tone(tones.onTertiaryFixedTone)),
        onTertiaryFixedVariant = Color(tertiary.tone(tones.onTertiaryFixedVariantTone))
    )
}

/**
 * Tone & chroma specification modeled after FlexTones (flex_seed_scheme).
 */
private data class FlexToneSpec(
    val primaryTone: Int,
    val onPrimaryTone: Int,
    val primaryContainerTone: Int,
    val onPrimaryContainerTone: Int,
    val primaryFixedTone: Int = 90,
    val primaryFixedDimTone: Int = 80,
    val onPrimaryFixedTone: Int = 10,
    val onPrimaryFixedVariantTone: Int = 30,
    val secondaryTone: Int,
    val onSecondaryTone: Int,
    val secondaryContainerTone: Int,
    val onSecondaryContainerTone: Int,
    val secondaryFixedTone: Int = 90,
    val secondaryFixedDimTone: Int = 80,
    val onSecondaryFixedTone: Int = 10,
    val onSecondaryFixedVariantTone: Int = 30,
    val tertiaryTone: Int,
    val onTertiaryTone: Int,
    val tertiaryContainerTone: Int,
    val onTertiaryContainerTone: Int,
    val tertiaryFixedTone: Int = 90,
    val tertiaryFixedDimTone: Int = 80,
    val onTertiaryFixedTone: Int = 10,
    val onTertiaryFixedVariantTone: Int = 30,
    val errorTone: Int,
    val onErrorTone: Int,
    val errorContainerTone: Int,
    val onErrorContainerTone: Int,
    val surfaceTone: Int,
    val surfaceDimTone: Int,
    val surfaceBrightTone: Int,
    val surfaceContainerLowestTone: Int,
    val surfaceContainerLowTone: Int,
    val surfaceContainerTone: Int,
    val surfaceContainerHighTone: Int,
    val surfaceContainerHighestTone: Int,
    val onSurfaceTone: Int,
    val onSurfaceVariantTone: Int,
    val inverseSurfaceTone: Int,
    val onInverseSurfaceTone: Int,
    val inversePrimaryTone: Int,
    val surfaceTintTone: Int,
    val outlineTone: Int,
    val outlineVariantTone: Int,
    val scrimTone: Int = 0,
    val primaryChroma: Double? = null,
    val primaryMinChroma: Double? = null,
    val secondaryChroma: Double? = null,
    val secondaryMinChroma: Double? = null,
    val tertiaryChroma: Double? = null,
    val tertiaryMinChroma: Double? = null,
    val tertiaryHueRotation: Double? = null,
    val neutralChroma: Double? = 6.0,
    val neutralMinChroma: Double? = null,
    val neutralVariantChroma: Double? = 8.0,
    val neutralVariantMinChroma: Double? = null,
    val useCam16: Boolean = true,
    val respectMonochromeSeed: Boolean = false
) {
    companion object {
        private fun lightBase() = FlexToneSpec(
            primaryTone = 40,
            onPrimaryTone = 100,
            primaryContainerTone = 90,
            onPrimaryContainerTone = 10,
            secondaryTone = 40,
            onSecondaryTone = 100,
            secondaryContainerTone = 90,
            onSecondaryContainerTone = 10,
            tertiaryTone = 40,
            onTertiaryTone = 100,
            tertiaryContainerTone = 90,
            onTertiaryContainerTone = 10,
            errorTone = 40,
            onErrorTone = 100,
            errorContainerTone = 90,
            onErrorContainerTone = 10,
            surfaceTone = 98,
            surfaceDimTone = 87,
            surfaceBrightTone = 98,
            surfaceContainerLowestTone = 100,
            surfaceContainerLowTone = 96,
            surfaceContainerTone = 94,
            surfaceContainerHighTone = 92,
            surfaceContainerHighestTone = 90,
            onSurfaceTone = 10,
            onSurfaceVariantTone = 30,
            inverseSurfaceTone = 20,
            onInverseSurfaceTone = 95,
            inversePrimaryTone = 80,
            surfaceTintTone = 40,
            outlineTone = 50,
            outlineVariantTone = 80
        )

        private fun darkBase() = FlexToneSpec(
            primaryTone = 80,
            onPrimaryTone = 20,
            primaryContainerTone = 30,
            onPrimaryContainerTone = 90,
            secondaryTone = 80,
            onSecondaryTone = 20,
            secondaryContainerTone = 30,
            onSecondaryContainerTone = 90,
            tertiaryTone = 80,
            onTertiaryTone = 20,
            tertiaryContainerTone = 30,
            onTertiaryContainerTone = 90,
            errorTone = 80,
            onErrorTone = 20,
            errorContainerTone = 30,
            onErrorContainerTone = 90,
            surfaceTone = 6,
            surfaceDimTone = 6,
            surfaceBrightTone = 24,
            surfaceContainerLowestTone = 4,
            surfaceContainerLowTone = 10,
            surfaceContainerTone = 12,
            surfaceContainerHighTone = 17,
            surfaceContainerHighestTone = 22,
            onSurfaceTone = 90,
            onSurfaceVariantTone = 80,
            inverseSurfaceTone = 90,
            onInverseSurfaceTone = 20,
            inversePrimaryTone = 40,
            surfaceTintTone = 80,
            outlineTone = 60,
            outlineVariantTone = 30
        )

        fun material3Legacy(isDark: Boolean): FlexToneSpec = if (!isDark) {
            lightBase().copy(
                surfaceTone = 99,
                primaryChroma = 48.0,
                primaryMinChroma = 48.0,
                secondaryChroma = 16.0,
                tertiaryChroma = 24.0,
                neutralChroma = 4.0
            )
        } else {
            darkBase().copy(
                surfaceTone = 10,
                primaryChroma = 48.0,
                primaryMinChroma = 48.0,
                secondaryChroma = 16.0,
                tertiaryChroma = 24.0,
                neutralChroma = 4.0
            )
        }

        fun soft(isDark: Boolean): FlexToneSpec = (if (!isDark) lightBase() else darkBase()).copy(
            primaryChroma = 30.0,
            primaryMinChroma = 0.0,
            secondaryChroma = 14.0,
            tertiaryChroma = 20.0
        )

        fun vivid(isDark: Boolean): FlexToneSpec = if (!isDark) {
            lightBase().copy(
                primaryTone = 30,
                surfaceTintTone = 30,
                surfaceTone = 98,
                primaryMinChroma = 50.0
            )
        } else {
            darkBase().copy(
                onPrimaryTone = 10,
                primaryContainerTone = 20,
                primaryMinChroma = 50.0
            )
        }

        fun vividSurfaces(isDark: Boolean): FlexToneSpec = if (!isDark) {
            lightBase().copy(
                primaryTone = 30,
                onPrimaryTone = 98,
                onSecondaryTone = 98,
                onTertiaryTone = 98,
                onErrorTone = 98,
                onSurfaceVariantTone = 20,
                inverseSurfaceTone = 30,
                surfaceTintTone = 30,
                primaryMinChroma = 50.0,
                neutralChroma = 5.0,
                neutralVariantChroma = 10.0
            )
        } else {
            darkBase().copy(
                onPrimaryTone = 10,
                onSecondaryTone = 10,
                onTertiaryTone = 10,
                primaryContainerTone = 20,
                onSurfaceVariantTone = 95,
                inverseSurfaceTone = 95,
                primaryMinChroma = 50.0,
                neutralChroma = 5.0,
                neutralVariantChroma = 10.0
            )
        }

        fun vividBackground(isDark: Boolean): FlexToneSpec = if (!isDark) {
            lightBase().copy(
                primaryTone = 30,
                onPrimaryTone = 98,
                onSecondaryTone = 98,
                onTertiaryTone = 98,
                onErrorTone = 98,
                surfaceTone = 100,
                onSurfaceVariantTone = 20,
                inverseSurfaceTone = 30,
                surfaceTintTone = 30,
                primaryMinChroma = 50.0,
                neutralChroma = 5.0,
                neutralVariantChroma = 10.0
            )
        } else {
            darkBase().copy(
                onPrimaryTone = 10,
                onSecondaryTone = 10,
                onTertiaryTone = 10,
                primaryContainerTone = 20,
                surfaceTone = 5,
                onSurfaceVariantTone = 95,
                inverseSurfaceTone = 95,
                primaryMinChroma = 50.0,
                neutralChroma = 5.0,
                neutralVariantChroma = 10.0
            )
        }

        fun highContrast(isDark: Boolean): FlexToneSpec = if (!isDark) {
            lightBase().copy(
                primaryTone = 30,
                tertiaryTone = 30,
                tertiaryContainerTone = 95,
                errorContainerTone = 95,
                surfaceTintTone = 30,
                surfaceTone = 99,
                primaryMinChroma = 65.0,
                secondaryMinChroma = 55.0,
                tertiaryMinChroma = 55.0
            )
        } else {
            darkBase().copy(
                onPrimaryTone = 10,
                onSecondaryTone = 10,
                onTertiaryTone = 10,
                onErrorTone = 10,
                primaryContainerTone = 20,
                secondaryContainerTone = 20,
                tertiaryContainerTone = 20,
                errorContainerTone = 20,
                onErrorContainerTone = 90,
                surfaceTone = 4,
                onSurfaceTone = 96,
                surfaceContainerLowestTone = 0,
                surfaceContainerLowTone = 6,
                primaryMinChroma = 65.0,
                secondaryMinChroma = 55.0,
                tertiaryMinChroma = 55.0
            )
        }

        fun ultraContrast(isDark: Boolean): FlexToneSpec = if (!isDark) {
            lightBase().copy(
                primaryTone = 20,
                onPrimaryContainerTone = 5,
                onSecondaryContainerTone = 5,
                tertiaryTone = 30,
                tertiaryContainerTone = 95,
                onTertiaryContainerTone = 5,
                errorContainerTone = 95,
                onErrorContainerTone = 5,
                surfaceTone = 100,
                surfaceContainerLowTone = 98,
                surfaceContainerTone = 96,
                onSurfaceTone = 0,
                onSurfaceVariantTone = 6,
                onInverseSurfaceTone = 99,
                inversePrimaryTone = 90,
                outlineTone = 40,
                outlineVariantTone = 70,
                surfaceTintTone = 30,
                primaryMinChroma = 60.0,
                secondaryMinChroma = 70.0,
                tertiaryMinChroma = 65.0,
                neutralChroma = 3.0,
                neutralVariantChroma = 6.0
            )
        } else {
            darkBase().copy(
                primaryTone = 90,
                onPrimaryTone = 2,
                onPrimaryContainerTone = 98,
                secondaryTone = 95,
                onSecondaryTone = 2,
                onSecondaryContainerTone = 98,
                tertiaryTone = 95,
                onTertiaryTone = 2,
                onTertiaryContainerTone = 98,
                onErrorTone = 2,
                onErrorContainerTone = 98,
                surfaceTone = 2,
                surfaceContainerLowestTone = 0,
                surfaceContainerLowTone = 6,
                onSurfaceTone = 99,
                onSurfaceVariantTone = 95,
                onInverseSurfaceTone = 10,
                outlineTone = 80,
                outlineVariantTone = 50,
                surfaceTintTone = 95,
                primaryMinChroma = 60.0,
                secondaryMinChroma = 70.0,
                tertiaryMinChroma = 65.0,
                neutralChroma = 3.0,
                neutralVariantChroma = 6.0
            )
        }

        fun jolly(isDark: Boolean): FlexToneSpec = if (!isDark) {
            lightBase().copy(
                primaryTone = 30,
                onPrimaryTone = 99,
                secondaryTone = 50,
                onSecondaryTone = 99,
                secondaryContainerTone = 95,
                onTertiaryTone = 99,
                onErrorTone = 99,
                surfaceTintTone = 30,
                tertiaryChroma = 40.0,
                primaryMinChroma = 55.0,
                secondaryMinChroma = 40.0,
                neutralChroma = 6.0,
                neutralVariantChroma = 10.0
            )
        } else {
            darkBase().copy(
                onPrimaryTone = 10,
                secondaryTone = 90,
                onSecondaryTone = 10,
                secondaryContainerTone = 20,
                onTertiaryTone = 10,
                onErrorTone = 10,
                tertiaryChroma = 40.0,
                primaryMinChroma = 55.0,
                secondaryMinChroma = 40.0,
                neutralChroma = 6.0,
                neutralVariantChroma = 10.0
            )
        }

        fun oneHue(isDark: Boolean): FlexToneSpec = if (!isDark) {
            lightBase().copy(
                secondaryContainerTone = 95,
                tertiaryTone = 30,
                tertiaryContainerTone = 80,
                primaryMinChroma = 55.0,
                secondaryChroma = 26.0,
                tertiaryChroma = 36.0,
                tertiaryHueRotation = 0.0
            )
        } else {
            darkBase().copy(
                tertiaryTone = 90,
                tertiaryContainerTone = 40,
                onTertiaryContainerTone = 95,
                primaryMinChroma = 55.0,
                secondaryChroma = 26.0,
                tertiaryChroma = 36.0,
                tertiaryHueRotation = 0.0
            )
        }

        fun candyPop(isDark: Boolean): FlexToneSpec = if (!isDark) {
            lightBase().copy(
                primaryTone = 40,
                primaryContainerTone = 80,
                onPrimaryContainerTone = 4,
                secondaryTone = 60,
                secondaryContainerTone = 92,
                onSecondaryContainerTone = 10,
                tertiaryTone = 50,
                tertiaryContainerTone = 95,
                onTertiaryContainerTone = 6,
                surfaceTone = 100,
                onSurfaceTone = 6,
                onSurfaceVariantTone = 10,
                onInverseSurfaceTone = 98,
                inversePrimaryTone = 90,
                outlineTone = 30,
                outlineVariantTone = 70,
                surfaceTintTone = 30,
                primaryMinChroma = 60.0,
                secondaryMinChroma = 44.0,
                tertiaryMinChroma = 50.0,
                neutralChroma = 2.0,
                neutralVariantChroma = 4.0
            )
        } else {
            darkBase().copy(
                primaryTone = 80,
                onPrimaryTone = 12,
                primaryContainerTone = 40,
                onPrimaryContainerTone = 97,
                secondaryTone = 70,
                onSecondaryTone = 4,
                secondaryContainerTone = 50,
                onSecondaryContainerTone = 96,
                tertiaryTone = 87,
                onTertiaryTone = 5,
                onTertiaryContainerTone = 92,
                onErrorTone = 6,
                onErrorContainerTone = 95,
                surfaceTone = 6,
                onSurfaceTone = 95,
                onSurfaceVariantTone = 90,
                onInverseSurfaceTone = 10,
                outlineTone = 60,
                outlineVariantTone = 40,
                surfaceTintTone = 95,
                primaryMinChroma = 60.0,
                secondaryMinChroma = 44.0,
                tertiaryMinChroma = 50.0,
                neutralChroma = 2.0,
                neutralVariantChroma = 4.0
            )
        }

        fun chroma(isDark: Boolean): FlexToneSpec = if (!isDark) {
            lightBase().copy(
                primaryTone = 40,
                primaryContainerTone = 80,
                onPrimaryContainerTone = 4,
                secondaryTone = 50,
                secondaryContainerTone = 92,
                onSecondaryContainerTone = 10,
                tertiaryTone = 50,
                tertiaryContainerTone = 95,
                onTertiaryContainerTone = 6,
                surfaceTone = 99,
                onSurfaceTone = 4,
                onSurfaceVariantTone = 10,
                onInverseSurfaceTone = 98,
                inversePrimaryTone = 90,
                outlineTone = 30,
                outlineVariantTone = 70,
                surfaceTintTone = 30,
                primaryMinChroma = 0.0,
                secondaryMinChroma = 0.0,
                tertiaryMinChroma = 0.0,
                neutralChroma = 2.0,
                neutralVariantChroma = 4.0,
                respectMonochromeSeed = true
            )
        } else {
            darkBase().copy(
                primaryTone = 80,
                onPrimaryTone = 12,
                primaryContainerTone = 40,
                onPrimaryContainerTone = 97,
                secondaryTone = 70,
                onSecondaryTone = 4,
                secondaryContainerTone = 50,
                onSecondaryContainerTone = 96,
                tertiaryTone = 87,
                onTertiaryTone = 5,
                onTertiaryContainerTone = 92,
                onErrorTone = 6,
                onErrorContainerTone = 95,
                surfaceTone = 4,
                surfaceContainerLowestTone = 2,
                surfaceContainerLowTone = 6,
                onSurfaceTone = 95,
                onSurfaceVariantTone = 90,
                onInverseSurfaceTone = 10,
                outlineTone = 60,
                outlineVariantTone = 40,
                surfaceTintTone = 95,
                primaryMinChroma = 0.0,
                secondaryMinChroma = 0.0,
                tertiaryMinChroma = 0.0,
                neutralChroma = 3.0,
                neutralVariantChroma = 6.0,
                respectMonochromeSeed = true
            )
        }
    }
}
