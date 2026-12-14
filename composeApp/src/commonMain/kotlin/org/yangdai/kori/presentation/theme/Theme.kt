package org.yangdai.kori.presentation.theme

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import org.yangdai.kori.presentation.screen.settings.AppColor
import org.yangdai.kori.presentation.screen.settings.AppFontFamily
import org.yangdai.kori.presentation.screen.settings.AppMotionStyle
import org.yangdai.kori.presentation.screen.settings.AppPaletteStyle
import org.yangdai.kori.presentation.screen.settings.DEFAULT_CUSTOM_SEED_COLOR
import org.yangdai.kori.presentation.screen.settings.DEFAULT_SUB_FOLDER_PILL_FIXED_COLOR
import org.yangdai.kori.presentation.screen.settings.PinColorMode
import org.yangdai.kori.presentation.screen.settings.SubFolderPillColorMode

// 色彩过渡动画时长常量（毫秒）
private const val COLOR_ANIMATION_DURATION = 500

@Immutable
data class AppConfig(
    val darkMode: Boolean = false,
    val amoledMode: Boolean = false,
    val pinColorMode: PinColorMode = PinColorMode.FIXED_GOLD,
    val subFolderPillColorMode: SubFolderPillColorMode = SubFolderPillColorMode.FIXED,
    val subFolderPillFixedColor: Int = DEFAULT_SUB_FOLDER_PILL_FIXED_COLOR,
    val fontScale: Float = 1f,
    val fontFamily: AppFontFamily = AppFontFamily.SYSTEM,
    val customFontPath: String = "",
    val scrollbarHapticEnabled: Boolean = true,
    val motionStyle: AppMotionStyle = AppMotionStyle.MINIMAL_ORIGINAL,
    val motionSpeed: Float = DEFAULT_MOTION_SPEED,
    val predictiveBackEnabled: Boolean = false
)

val LocalAppConfig = staticCompositionLocalOf { AppConfig() }

@Composable
fun rememberPinAccentColor(): Color {
    val mode = LocalAppConfig.current.pinColorMode
    val scheme = MaterialTheme.colorScheme
    return resolvePinAccentColor(mode = mode, colorScheme = scheme)
}

@Composable
fun rememberSubFolderPillPalette(): SubFolderPillPalette {
    val config = LocalAppConfig.current
    val scheme = MaterialTheme.colorScheme
    return remember(
        config.subFolderPillColorMode,
        config.subFolderPillFixedColor,
        config.darkMode,
        scheme.primary,
        scheme.tertiary
    ) {
        resolveSubFolderPillPalette(
            mode = config.subFolderPillColorMode,
            fixedColorArgb = config.subFolderPillFixedColor,
            colorScheme = scheme,
            isDark = config.darkMode
        )
    }
}

/**
 * 使颜色变暗的辅助函数
 */
private fun Color.darken(factor: Float): Color = lerp(this, Color.Black, factor)

/**
 * 对两个颜色方案按进度做线性插值
 */
private fun lerpColorScheme(
    start: ColorScheme,
    stop: ColorScheme,
    fraction: Float
): ColorScheme {
    return ColorScheme(
        primary = lerp(start.primary, stop.primary, fraction),
        onPrimary = lerp(start.onPrimary, stop.onPrimary, fraction),
        primaryContainer = lerp(start.primaryContainer, stop.primaryContainer, fraction),
        onPrimaryContainer = lerp(start.onPrimaryContainer, stop.onPrimaryContainer, fraction),
        inversePrimary = lerp(start.inversePrimary, stop.inversePrimary, fraction),
        secondary = lerp(start.secondary, stop.secondary, fraction),
        onSecondary = lerp(start.onSecondary, stop.onSecondary, fraction),
        secondaryContainer = lerp(start.secondaryContainer, stop.secondaryContainer, fraction),
        onSecondaryContainer = lerp(start.onSecondaryContainer, stop.onSecondaryContainer, fraction),
        tertiary = lerp(start.tertiary, stop.tertiary, fraction),
        onTertiary = lerp(start.onTertiary, stop.onTertiary, fraction),
        tertiaryContainer = lerp(start.tertiaryContainer, stop.tertiaryContainer, fraction),
        onTertiaryContainer = lerp(start.onTertiaryContainer, stop.onTertiaryContainer, fraction),
        background = lerp(start.background, stop.background, fraction),
        onBackground = lerp(start.onBackground, stop.onBackground, fraction),
        surface = lerp(start.surface, stop.surface, fraction),
        onSurface = lerp(start.onSurface, stop.onSurface, fraction),
        surfaceVariant = lerp(start.surfaceVariant, stop.surfaceVariant, fraction),
        onSurfaceVariant = lerp(start.onSurfaceVariant, stop.onSurfaceVariant, fraction),
        surfaceTint = lerp(start.surfaceTint, stop.surfaceTint, fraction),
        inverseSurface = lerp(start.inverseSurface, stop.inverseSurface, fraction),
        inverseOnSurface = lerp(start.inverseOnSurface, stop.inverseOnSurface, fraction),
        error = lerp(start.error, stop.error, fraction),
        onError = lerp(start.onError, stop.onError, fraction),
        errorContainer = lerp(start.errorContainer, stop.errorContainer, fraction),
        onErrorContainer = lerp(start.onErrorContainer, stop.onErrorContainer, fraction),
        outline = lerp(start.outline, stop.outline, fraction),
        outlineVariant = lerp(start.outlineVariant, stop.outlineVariant, fraction),
        scrim = lerp(start.scrim, stop.scrim, fraction),
        surfaceBright = lerp(start.surfaceBright, stop.surfaceBright, fraction),
        surfaceDim = lerp(start.surfaceDim, stop.surfaceDim, fraction),
        surfaceContainer = lerp(start.surfaceContainer, stop.surfaceContainer, fraction),
        surfaceContainerHigh = lerp(start.surfaceContainerHigh, stop.surfaceContainerHigh, fraction),
        surfaceContainerHighest = lerp(start.surfaceContainerHighest, stop.surfaceContainerHighest, fraction),
        surfaceContainerLow = lerp(start.surfaceContainerLow, stop.surfaceContainerLow, fraction),
        surfaceContainerLowest = lerp(start.surfaceContainerLowest, stop.surfaceContainerLowest, fraction),
        primaryFixed = lerp(start.primaryFixed, stop.primaryFixed, fraction),
        primaryFixedDim = lerp(start.primaryFixedDim, stop.primaryFixedDim, fraction),
        onPrimaryFixed = lerp(start.onPrimaryFixed, stop.onPrimaryFixed, fraction),
        onPrimaryFixedVariant = lerp(start.onPrimaryFixedVariant, stop.onPrimaryFixedVariant, fraction),
        secondaryFixed = lerp(start.secondaryFixed, stop.secondaryFixed, fraction),
        secondaryFixedDim = lerp(start.secondaryFixedDim, stop.secondaryFixedDim, fraction),
        onSecondaryFixed = lerp(start.onSecondaryFixed, stop.onSecondaryFixed, fraction),
        onSecondaryFixedVariant = lerp(start.onSecondaryFixedVariant, stop.onSecondaryFixedVariant, fraction),
        tertiaryFixed = lerp(start.tertiaryFixed, stop.tertiaryFixed, fraction),
        tertiaryFixedDim = lerp(start.tertiaryFixedDim, stop.tertiaryFixedDim, fraction),
        onTertiaryFixed = lerp(start.onTertiaryFixed, stop.onTertiaryFixed, fraction),
        onTertiaryFixedVariant = lerp(start.onTertiaryFixedVariant, stop.onTertiaryFixedVariant, fraction)
    )
}

/**
 * 使用单个 Animatable 驱动整套 ColorScheme 过渡：
 * 首帧零动画零协程开销，仅当主题或配色实际切换时才做平滑插值。
 */
@Composable
private fun rememberAnimatedColorScheme(targetColorScheme: ColorScheme): ColorScheme {
    var fromScheme by remember { mutableStateOf(targetColorScheme) }
    var toScheme by remember { mutableStateOf(targetColorScheme) }
    val progress = remember { Animatable(1f) }

    LaunchedEffect(targetColorScheme) {
        if (targetColorScheme == toScheme) return@LaunchedEffect
        fromScheme = lerpColorScheme(fromScheme, toScheme, progress.value)
        toScheme = targetColorScheme
        progress.snapTo(0f)
        progress.animateTo(
            targetValue = 1f,
            animationSpec = tween(durationMillis = COLOR_ANIMATION_DURATION)
        )
    }

    val fraction = progress.value
    return remember(fromScheme, toScheme, fraction) {
        if (fraction >= 1f) toScheme
        else lerpColorScheme(fromScheme, toScheme, fraction)
    }
}

/**
 * 扩展函数：根据缩放因子与字体族调整排版中的所有字体大小和字体。
 */
private fun Typography.withFontAndScale(scale: Float, fontFamily: FontFamily): Typography {
    if (scale == 1f && fontFamily == FontFamily.Default) return this
    return this.copy(
        displayLarge = displayLarge.scaleAndFont(scale, fontFamily),
        displayMedium = displayMedium.scaleAndFont(scale, fontFamily),
        displaySmall = displaySmall.scaleAndFont(scale, fontFamily),
        headlineLarge = headlineLarge.scaleAndFont(scale, fontFamily),
        headlineMedium = headlineMedium.scaleAndFont(scale, fontFamily),
        headlineSmall = headlineSmall.scaleAndFont(scale, fontFamily),
        titleLarge = titleLarge.scaleAndFont(scale, fontFamily),
        titleMedium = titleMedium.scaleAndFont(scale, fontFamily),
        titleSmall = titleSmall.scaleAndFont(scale, fontFamily),
        bodyLarge = bodyLarge.scaleAndFont(scale, fontFamily),
        bodyMedium = bodyMedium.scaleAndFont(scale, fontFamily),
        bodySmall = bodySmall.scaleAndFont(scale, fontFamily),
        labelLarge = labelLarge.scaleAndFont(scale, fontFamily),
        labelMedium = labelMedium.scaleAndFont(scale, fontFamily),
        labelSmall = labelSmall.scaleAndFont(scale, fontFamily)
    )
}

/**
 * 辅助函数，用于缩放单个 TextStyle 并应用字体族
 */
private fun TextStyle.scaleAndFont(factor: Float, fontFamily: FontFamily): TextStyle = this.copy(
    fontSize = if (factor == 1f) this.fontSize else this.fontSize * factor,
    fontFamily = if (fontFamily == FontFamily.Default) this.fontFamily else fontFamily
)

@Composable
expect fun rememberDynamicSeedArgb(): Int?

@Composable
expect fun KoriTheme(
    darkMode: Boolean = isSystemInDarkTheme(),
    amoledMode: Boolean = false,
    color: AppColor = AppColor.DYNAMIC,
    paletteStyle: AppPaletteStyle = AppPaletteStyle.TONAL_SPOT,
    customSeedColor: Int = DEFAULT_CUSTOM_SEED_COLOR,
    pinColorMode: PinColorMode = PinColorMode.FIXED_GOLD,
    subFolderPillColorMode: SubFolderPillColorMode = SubFolderPillColorMode.FIXED,
    subFolderPillFixedColor: Int = DEFAULT_SUB_FOLDER_PILL_FIXED_COLOR,
    fontScale: Float = 1f,
    fontFamily: AppFontFamily = AppFontFamily.SYSTEM,
    customFontPath: String = "",
    scrollbarHapticEnabled: Boolean = true,
    motionStyle: AppMotionStyle = AppMotionStyle.MINIMAL_ORIGINAL,
    motionSpeed: Float = DEFAULT_MOTION_SPEED,
    predictiveBackEnabled: Boolean = false,
    content: @Composable () -> Unit
)

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun ExpressiveTheme(
    darkMode: Boolean,
    amoledMode: Boolean,
    targetColorScheme: ColorScheme,
    pinColorMode: PinColorMode = PinColorMode.FIXED_GOLD,
    subFolderPillColorMode: SubFolderPillColorMode = SubFolderPillColorMode.FIXED,
    subFolderPillFixedColor: Int = DEFAULT_SUB_FOLDER_PILL_FIXED_COLOR,
    fontScale: Float,
    fontFamily: AppFontFamily = AppFontFamily.SYSTEM,
    customFontPath: String = "",
    scrollbarHapticEnabled: Boolean = true,
    motionStyle: AppMotionStyle = AppMotionStyle.MINIMAL_ORIGINAL,
    motionSpeed: Float = DEFAULT_MOTION_SPEED,
    predictiveBackEnabled: Boolean = false,
    content: @Composable () -> Unit
) {
    // 首帧零动画直接渲染目标颜色方案；后续切换主题时通过单 Animatable 平滑过渡
    val colorScheme = rememberAnimatedColorScheme(targetColorScheme)

    // 仅在深色模式下处理AMOLED选项
    val finalColorScheme = if (darkMode) {
        val contentDimmingFactor by animateFloatAsState(
            targetValue = if (amoledMode) 0.1f else 0f,
            animationSpec = tween(durationMillis = COLOR_ANIMATION_DURATION),
            label = "ContentDimming"
        )

        val backgroundDimmingFactor by animateFloatAsState(
            targetValue = if (amoledMode) 1f else 0f,
            animationSpec = tween(durationMillis = COLOR_ANIMATION_DURATION),
            label = "BackgroundDimming"
        )

        // 使用remember缓存转换结果，避免每次重组都创建新对象
        remember(colorScheme, contentDimmingFactor, backgroundDimmingFactor) {
            colorScheme.copy(
                background = colorScheme.background.darken(backgroundDimmingFactor),
                surface = colorScheme.surface.darken(backgroundDimmingFactor),
                surfaceContainer = colorScheme.surfaceContainer.darken(backgroundDimmingFactor),
                // 以下为内容相关颜色
                surfaceVariant = colorScheme.surfaceVariant.darken(contentDimmingFactor),
                surfaceContainerLowest = colorScheme.surfaceContainerLowest.darken(
                    contentDimmingFactor
                ),
                surfaceContainerLow = colorScheme.surfaceContainerLow.darken(contentDimmingFactor),
                surfaceContainerHigh = colorScheme.surfaceContainerHigh.darken(contentDimmingFactor),
                surfaceContainerHighest = colorScheme.surfaceContainerHighest.darken(
                    contentDimmingFactor
                ),
                surfaceDim = colorScheme.surfaceDim.darken(contentDimmingFactor),
                surfaceBright = colorScheme.surfaceBright.darken(contentDimmingFactor),
                scrim = colorScheme.scrim.darken(contentDimmingFactor),
                inverseSurface = colorScheme.inverseSurface.darken(contentDimmingFactor),
                primaryContainer = colorScheme.primaryContainer.darken(contentDimmingFactor),
                secondaryContainer = colorScheme.secondaryContainer.darken(contentDimmingFactor),
                tertiaryContainer = colorScheme.tertiaryContainer.darken(contentDimmingFactor),
                errorContainer = colorScheme.errorContainer.darken(contentDimmingFactor),
            )
        }
    } else colorScheme

    // 获取缩放与字体族后的排版
    val resolvedFontFamily = rememberPlatformFontFamily(fontFamily, customFontPath)
    val koriTypography = remember(fontScale, resolvedFontFamily) {
        Typography.withFontAndScale(fontScale, resolvedFontFamily)
    }

    CompositionLocalProvider(
        LocalAppConfig provides AppConfig(
            darkMode = darkMode,
            amoledMode = amoledMode,
            pinColorMode = pinColorMode,
            subFolderPillColorMode = subFolderPillColorMode,
            subFolderPillFixedColor = subFolderPillFixedColor,
            fontScale = fontScale,
            fontFamily = fontFamily,
            customFontPath = customFontPath,
            scrollbarHapticEnabled = scrollbarHapticEnabled,
            motionStyle = motionStyle,
            motionSpeed = sanitizeMotionSpeed(motionSpeed),
            predictiveBackEnabled = predictiveBackEnabled
        )
    ) {
        MaterialExpressiveTheme(
            colorScheme = finalColorScheme, typography = koriTypography, content = content
        )
    }
}