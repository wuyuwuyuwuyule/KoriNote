package org.yangdai.kori.presentation.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.text.font.FontFamily
import org.yangdai.kori.presentation.screen.settings.AppFontFamily

@Composable
actual fun rememberPlatformFontFamily(
    appFontFamily: AppFontFamily,
    customFontPath: String
): FontFamily = remember(appFontFamily) {
    when (appFontFamily) {
        AppFontFamily.SERIF -> FontFamily.Serif
        AppFontFamily.MONOSPACE -> FontFamily.Monospace
        else -> FontFamily.Default
    }
}

@Composable
actual fun rememberLocalFontActions(
    onFontImported: (relativePath: String, displayName: String) -> Unit,
    onFontCleared: () -> Unit
): LocalFontActions = remember {
    LocalFontActions(pickFont = {}, clearFont = {}, supported = false)
}
