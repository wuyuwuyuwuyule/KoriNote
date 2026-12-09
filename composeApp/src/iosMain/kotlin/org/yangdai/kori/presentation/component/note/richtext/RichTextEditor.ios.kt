package org.yangdai.kori.presentation.component.note.richtext

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.unit.dp
import org.yangdai.kori.presentation.theme.AppConfig

@Composable
actual fun RichTextEditor(
    modifier: Modifier,
    noteId: String,
    textFieldState: TextFieldState,
    readOnly: Boolean,
    isLoaded: Boolean,
    toolbarConfigJson: String,
    onToolbarConfigChanged: (String) -> Unit,
    controller: RichTextEditorController,
    printTrigger: MutableState<Boolean>,
    focusTrigger: MutableState<Boolean>,
    blurTrigger: MutableState<Boolean>,
    scrollToTopTrigger: MutableState<Boolean>,
    openCustomizerTrigger: MutableState<Boolean>,
    onEditingStateChanged: (Boolean) -> Unit,
    styles: RichTextEditorStyles,
    appConfig: AppConfig
) {
    BasicTextField(
        modifier = modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 8.dp),
        state = textFieldState,
        readOnly = readOnly,
        textStyle = MaterialTheme.typography.bodyLarge.copy(color = MaterialTheme.colorScheme.onSurface),
        cursorBrush = SolidColor(MaterialTheme.colorScheme.primary)
    )
}
