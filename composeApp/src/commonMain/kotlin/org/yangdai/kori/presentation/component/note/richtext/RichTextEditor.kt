package org.yangdai.kori.presentation.component.note.richtext

import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import org.yangdai.kori.presentation.component.note.richtext.RichTextEditorStyles.Companion.toRichTextEditorStyles
import org.yangdai.kori.presentation.theme.AppConfig
import org.yangdai.kori.presentation.theme.LocalAppConfig
import org.yangdai.kori.presentation.util.toHexColor

data class RichTextEditorStyles(
    val backgroundColorInt: Int,
    val backgroundColor: String,
    val surfaceColor: String,
    val surfaceElevatedColor: String,
    val cardColor: String,
    val textColor: String,
    val secondaryTextColor: String,
    val primaryColor: String,
    val primaryForegroundColor: String
) {
    companion object {
        fun ColorScheme.toRichTextEditorStyles() = RichTextEditorStyles(
            backgroundColorInt = this.surface.toArgb(),
            backgroundColor = this.surface.toArgb().toHexColor(),
            surfaceColor = this.surfaceContainerLow.toArgb().toHexColor(),
            surfaceElevatedColor = this.surfaceContainerHigh.toArgb().toHexColor(),
            cardColor = this.surfaceContainerHighest.toArgb().toHexColor(),
            textColor = this.onSurface.toArgb().toHexColor(),
            secondaryTextColor = this.onSurfaceVariant.toArgb().toHexColor(),
            primaryColor = this.primary.toArgb().toHexColor(),
            primaryForegroundColor = this.onPrimary.toArgb().toHexColor()
        )
    }
}

@Composable
expect fun RichTextEditor(
    modifier: Modifier,
    noteId: String,
    textFieldState: TextFieldState,
    readOnly: Boolean,
    isLoaded: Boolean = true,
    toolbarConfigJson: String,
    onToolbarConfigChanged: (String) -> Unit,
    controller: RichTextEditorController = rememberRichTextEditorController(),
    printTrigger: MutableState<Boolean>,
    focusTrigger: MutableState<Boolean> = remember { mutableStateOf(false) },
    blurTrigger: MutableState<Boolean> = remember { mutableStateOf(false) },
    scrollToTopTrigger: MutableState<Boolean> = remember { mutableStateOf(false) },
    openCustomizerTrigger: MutableState<Boolean> = remember { mutableStateOf(false) },
    onEditingStateChanged: (Boolean) -> Unit = {},
    styles: RichTextEditorStyles = MaterialTheme.colorScheme.toRichTextEditorStyles(),
    appConfig: AppConfig = LocalAppConfig.current
)
