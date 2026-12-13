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
    CARD_EXPAND(
        value = 3,
        transitionDurationMillis = 340,
        cardPressScale = 0.97f,
        fabStaggerMillis = 26,
        springDampingRatio = 0.78f,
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
            3 -> CARD_EXPAND
            4 -> MINIMAL_ORIGINAL
            else -> MINIMAL_ORIGINAL
        }

        fun AppMotionStyle.toInt() = value
    }
}

@Immutable
data class StylePaneState(
    val theme: AppTheme = AppTheme.SYSTEM,
    val color: AppColor = AppColor.DYNAMIC,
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

enum class AppColor(private val value: Int) {
    DYNAMIC(0),
    PURPLE(1),
    BLUE(2),
    GREEN(3),
    ORANGE(4),
    RED(5),
    CYAN(6),
    BLACK(7);

    companion object {
        fun fromInt(value: Int) = entries.firstOrNull { it.value == value } ?: DYNAMIC
        fun AppColor.toInt() = value
    }
}