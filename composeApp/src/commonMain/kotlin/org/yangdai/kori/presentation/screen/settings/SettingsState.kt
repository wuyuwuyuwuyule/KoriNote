package org.yangdai.kori.presentation.screen.settings

import androidx.compose.runtime.Immutable
import org.yangdai.kori.data.local.entity.NoteType

enum class AppFontFamily(private val value: Int, val cssKey: String) {
    SYSTEM(0, "system"),
    SERIF(1, "serif"),
    MONOSPACE(2, "monospace"),
    CUSTOM(3, "custom");

    companion object {
        fun fromInt(value: Int) = entries.firstOrNull { it.value == value } ?: SYSTEM
        fun AppFontFamily.toInt() = value
    }
}

enum class SubFolderBarAnimationMode(private val value: Int) {
    FOLLOW_PAGE(0),
    EXPAND_UNDER_BAR(1);

    companion object {
        fun fromInt(value: Int) = entries.firstOrNull { it.value == value } ?: FOLLOW_PAGE
        fun SubFolderBarAnimationMode.toInt() = value
    }
}

enum class AppMotionStyle(
    private val value: Int,
    val transitionDurationMillis: Int,
    val cardPressScale: Float = 0.975f,
    val fabStaggerMillis: Int = 26,
    val springDampingRatio: Float = 0.76f,
    val smoothEmptyTransition: Boolean = true,
    val snackbarSpringReturn: Boolean = true
) {
    MINIMAL_ORIGINAL(
        value = 4,
        transitionDurationMillis = 300,
        cardPressScale = 0.975f,
        fabStaggerMillis = 26,
        springDampingRatio = 0.76f,
        smoothEmptyTransition = true,
        snackbarSpringReturn = true
    ),
    SILKY_DEPTH(
        value = 0,
        transitionDurationMillis = 320,
        cardPressScale = 0.975f,
        fabStaggerMillis = 26,
        springDampingRatio = 0.76f,
        smoothEmptyTransition = true,
        snackbarSpringReturn = true
    ),
    CLASSIC_SLIDE(
        value = 2,
        transitionDurationMillis = 330,
        cardPressScale = 0.975f,
        fabStaggerMillis = 26,
        springDampingRatio = 0.80f,
        smoothEmptyTransition = true,
        snackbarSpringReturn = true
    );

    companion object {
        fun fromInt(value: Int): AppMotionStyle = when (value) {
            0, 1 -> SILKY_DEPTH
            2 -> CLASSIC_SLIDE
            else -> MINIMAL_ORIGINAL
        }

        fun AppMotionStyle.toInt() = value
    }
}

@Immutable
data class StylePaneState(
    val theme: AppTheme = AppTheme.SYSTEM,
    val color: AppColor = AppColor.DYNAMIC,
    val paletteStyle: AppPaletteStyle = AppPaletteStyle.TONAL_SPOT,
    val customSeedColor: Int = DEFAULT_CUSTOM_SEED_COLOR,
    val pinColorMode: PinColorMode = PinColorMode.FIXED_GOLD,
    val subFolderPillColorMode: SubFolderPillColorMode = SubFolderPillColorMode.FIXED,
    val subFolderPillFixedColor: Int = DEFAULT_SUB_FOLDER_PILL_FIXED_COLOR,
    val isAppInAmoledMode: Boolean = false,
    val fontSize: Float = 1f,
    val fontFamily: AppFontFamily = AppFontFamily.SYSTEM,
    val customFontPath: String = "",
    val customFontName: String = "",
    val scrollbarHapticEnabled: Boolean = true,
    val subFolderBarAnimationMode: SubFolderBarAnimationMode = SubFolderBarAnimationMode.FOLLOW_PAGE,
    val motionStyle: AppMotionStyle = AppMotionStyle.MINIMAL_ORIGINAL,
    val motionSpeed: Float = 1.0f,
    val predictiveBackEnabled: Boolean = false
)

@Immutable
data class SecurityPaneState(
    val isScreenProtected: Boolean = false,
    val password: String = "",
    val isCreatingPass: Boolean = false,
    val isBiometricEnabled: Boolean = false,
    val keepScreenOn: Boolean = false
)

@Immutable
data class EditorPaneState(
    val isLineNumberVisible: Boolean = false,
    val isLintingEnabled: Boolean = false,
    val isDefaultReadingView: Boolean = false,
    val editorWeight: Float = 0.5f,
    val isSyntaxHighlightingEnabled: Boolean = false,
    val defaultNoteType: NoteType = NoteType.RICH_TEXT
)

@Immutable
data class TemplatePaneState(
    val dateFormatter: String = "",
    val timeFormatter: String = ""
)

@Immutable
data class CardPaneState(
    val cardSize: CardSize = CardSize.DEFAULT,
    val clipOverflow: Boolean = false
)

enum class CardSize(private val value: Int) {
    DEFAULT(0),
    TITLE_ONLY(1),
    COMPACT(2);

    companion object {
        fun fromInt(value: Int) = entries.firstOrNull { it.value == value } ?: DEFAULT
        fun CardSize.toInt() = value
    }
}

enum class AppTheme(private val value: Int) {
    SYSTEM(0),
    LIGHT(1),
    DARK(2);

    companion object {
        fun fromInt(value: Int) = entries.firstOrNull { it.value == value } ?: SYSTEM
        fun AppTheme.toInt() = value
    }
}

const val DEFAULT_CUSTOM_SEED_COLOR: Int = 0xFFFFB300.toInt()
const val PIN_FIXED_GOLD_ARGB: Int = 0xFFF5A623.toInt()
const val DEFAULT_SUB_FOLDER_PILL_FIXED_COLOR: Int = 0xFFF5A623.toInt()

enum class PinColorMode(private val value: Int) {
    FIXED_GOLD(0),
    PRIMARY(1),
    TERTIARY(2);

    companion object {
        fun fromInt(value: Int) = entries.firstOrNull { it.value == value } ?: FIXED_GOLD
        fun PinColorMode.toInt() = value
    }
}

enum class SubFolderPillColorMode(private val value: Int) {
    FIXED(0),
    PRIMARY(1),
    TERTIARY(2);

    companion object {
        fun fromInt(value: Int) = entries.firstOrNull { it.value == value } ?: FIXED
        fun SubFolderPillColorMode.toInt() = value
    }
}

enum class AppColor(private val value: Int, val seedArgb: Int) {
    DYNAMIC(0, 0xFF6750A4.toInt()),
    PURPLE(1, 0xFF7B1FA2.toInt()),
    BLUE(2, 0xFF1976D2.toInt()),
    GREEN(3, 0xFF2E7D32.toInt()),
    ORANGE(4, 0xFFFB8C00.toInt()),
    RED(5, 0xFFD32F2F.toInt()),
    CYAN(6, 0xFF00897B.toInt()),
    BLACK(7, 0xFF616161.toInt()),
    CUSTOM(8, DEFAULT_CUSTOM_SEED_COLOR),
    PINK(9, 0xFFD81B60.toInt()),
    AMBER(10, 0xFFFFB300.toInt()),
    INDIGO(11, 0xFF3949AB.toInt()),
    BROWN(12, 0xFF795548.toInt());

    companion object {
        val gridPresets: List<AppColor> = listOf(
            CUSTOM,
            AMBER,
            RED,
            PINK,
            ORANGE,
            GREEN,
            CYAN,
            BLUE,
            INDIGO,
            PURPLE,
            BROWN,
            BLACK
        )

        fun fromInt(value: Int) = entries.firstOrNull { it.value == value } ?: DYNAMIC
        fun AppColor.toInt() = value
    }
}

enum class AppPaletteStyle(private val value: Int, val displayName: String) {
    TONAL_SPOT(0, "Material-3"),
    VIBRANT(4, "Vibrant"),
    EXPRESSIVE(5, "Expressive"),
    CONTENT(6, "Content"),
    FIDELITY(1, "Fidelity"),
    NEUTRAL(3, "Neutral"),
    MONOCHROME(2, "Monochrome"),
    RAINBOW(7, "Rainbow"),
    FRUIT_SALAD(8, "Fruit salad"),
    MATERIAL_3_LEGACY(9, "Material-3 legacy"),
    SOFT(10, "Soft"),
    VIVID(11, "Vivid"),
    VIVID_SURFACES(12, "Vivid surfaces"),
    HIGH_CONTRAST(13, "High contrast"),
    ULTRA_CONTRAST(14, "Ultra contrast"),
    JOLLY(15, "Jolly"),
    VIVID_BACKGROUND(16, "Vivid background"),
    ONE_HUE(17, "One hue"),
    CANDY_POP(18, "Candy pop"),
    CHROMA(19, "Chroma");

    companion object {
        fun fromInt(value: Int) = entries.firstOrNull { it.value == value } ?: TONAL_SPOT
        fun AppPaletteStyle.toInt() = value
    }
}