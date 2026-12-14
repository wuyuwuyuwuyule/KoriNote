package org.yangdai.kori.presentation.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import org.yangdai.kori.presentation.screen.settings.AppColor
import org.yangdai.kori.presentation.screen.settings.AppFontFamily
import org.yangdai.kori.presentation.screen.settings.AppMotionStyle
import org.yangdai.kori.presentation.screen.settings.AppPaletteStyle
import org.yangdai.kori.presentation.screen.settings.PinColorMode
import org.yangdai.kori.presentation.screen.settings.SubFolderPillColorMode

@Composable
actual fun rememberDynamicSeedArgb(): Int? = null

@Composable
actual fun KoriTheme(
    darkMode: Boolean,
    amoledMode: Boolean,
    color: AppColor,
    paletteStyle: AppPaletteStyle,
    customSeedColor: Int,
    pinColorMode: PinColorMode,
    subFolderPillColorMode: SubFolderPillColorMode,
    subFolderPillFixedColor: Int,
    fontScale: Float,
    fontFamily: AppFontFamily,
    customFontPath: String,
    scrollbarHapticEnabled: Boolean,
    motionStyle: AppMotionStyle,
    motionSpeed: Float,
    predictiveBackEnabled: Boolean,
    content: @Composable (() -> Unit)
) {
    val seedArgb = resolveSeedArgb(color = color, customSeedColor = customSeedColor)
    val targetColorScheme = remember(seedArgb, paletteStyle, darkMode) {
        generateColorScheme(seedArgb = seedArgb, style = paletteStyle, isDark = darkMode)
    }

    ExpressiveTheme(
        darkMode = darkMode,
        amoledMode = amoledMode,
        targetColorScheme = targetColorScheme,
        pinColorMode = pinColorMode,
        subFolderPillColorMode = subFolderPillColorMode,
        subFolderPillFixedColor = subFolderPillFixedColor,
        fontScale = fontScale,
        fontFamily = fontFamily,
        customFontPath = customFontPath,
        scrollbarHapticEnabled = scrollbarHapticEnabled,
        motionStyle = motionStyle,
        motionSpeed = motionSpeed,
        predictiveBackEnabled = predictiveBackEnabled,
        content = content
    )
}
