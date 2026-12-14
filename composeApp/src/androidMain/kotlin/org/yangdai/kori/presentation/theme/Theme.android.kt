package org.yangdai.kori.presentation.theme

import android.app.Activity
import android.os.Build
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import org.yangdai.kori.presentation.screen.settings.AppColor
import org.yangdai.kori.presentation.screen.settings.AppFontFamily
import org.yangdai.kori.presentation.screen.settings.AppMotionStyle
import org.yangdai.kori.presentation.screen.settings.AppPaletteStyle
import org.yangdai.kori.presentation.screen.settings.PinColorMode
import org.yangdai.kori.presentation.screen.settings.SubFolderPillColorMode

@Composable
actual fun rememberDynamicSeedArgb(): Int? {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return null
    val context = LocalContext.current
    val configuration = LocalConfiguration.current
    return remember(context, configuration) {
        runCatching { context.getColor(android.R.color.system_accent1_500) }.getOrNull()
    }
}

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
    val context = LocalContext.current
    val dynamicSeedArgb = rememberDynamicSeedArgb()
    val targetColorScheme = if (
        color == AppColor.DYNAMIC &&
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
        paletteStyle == AppPaletteStyle.TONAL_SPOT
    ) {
        if (darkMode) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
    } else {
        val seedArgb = resolveSeedArgb(
            color = color,
            customSeedColor = customSeedColor,
            dynamicSeedArgb = dynamicSeedArgb
        )
        remember(seedArgb, paletteStyle, darkMode) {
            generateColorScheme(seedArgb = seedArgb, style = paletteStyle, isDark = darkMode)
        }
    }

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as Activity).window
            val insetsController = WindowCompat.getInsetsController(window, view)
            insetsController.isAppearanceLightStatusBars = !darkMode
            insetsController.isAppearanceLightNavigationBars = !darkMode
        }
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
