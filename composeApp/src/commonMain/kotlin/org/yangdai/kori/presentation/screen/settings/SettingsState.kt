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
    val cardPressScale: Float,
    val fabStaggerMillis: Int,
    val springDampingRatio: Float,
    val smoothEmptyTransition: Boolean,
    val snackbarSpringReturn: Boolean
) {
    SILKY_DEPTH(
        value = 0,
        transitionDurationMillis = 310,
        cardPressScale = 0.975f,
        fabStaggerMillis = 28,
        springDampingRatio = 0.76f,
        smoothEmptyTransition = true,
        snackbarSpringReturn = true
    ),
    SNAPPY_DEPTH(
        value = 1,
        transitionDurationMillis = 250,
        cardPressScale = 0.965f,
        fabStaggerMillis = 20,
        springDampingRatio = 0.68f,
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
    ),
    ZOOM_FOCUS(
        value = 3,
        transitionDurationMillis = 270,
        cardPressScale = 0.970f,
        fabStaggerMillis = 25,
        springDampingRatio = 0.74f,
        smoothEmptyTransition = true,
        snackbarSpringReturn = true
    ),
    MINIMAL_ORIGINAL(
        value = 4,
        transitionDurationMillis = 300,
        cardPressScale = 1.0f,
        fabStaggerMillis = 0,
        springDampingRatio = 1.0f,
        smoothEmptyTransition = false,
        snackbarSpringReturn = false
    );

    companion object {
        fun fromInt(value: Int) = entries.firstOrNull { it.value == value } ?: SILKY_DEPTH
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
    val motionStyle: AppMotionStyle = AppMotionStyle.SILKY_DEPTH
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