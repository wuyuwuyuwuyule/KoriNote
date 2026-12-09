package org.yangdai.kori.presentation.theme

import androidx.compose.runtime.Composable
import androidx.compose.ui.text.font.FontFamily
import org.yangdai.kori.presentation.screen.settings.AppFontFamily

data class LocalFontActions(
    val pickFont: () -> Unit,
    val clearFont: (relativePath: String) -> Unit,
    val supported: Boolean
)

@Composable
expect fun rememberPlatformFontFamily(
    appFontFamily: AppFontFamily,
    customFontPath: String
): FontFamily

@Composable
expect fun rememberLocalFontActions(
    onFontImported: (relativePath: String, displayName: String) -> Unit,
    onFontCleared: () -> Unit
): LocalFontActions
