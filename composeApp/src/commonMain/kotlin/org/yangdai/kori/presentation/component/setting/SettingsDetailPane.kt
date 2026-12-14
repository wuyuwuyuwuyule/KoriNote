package org.yangdai.kori.presentation.component.setting

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import org.yangdai.kori.presentation.component.setting.detail.AboutPane
import org.yangdai.kori.presentation.component.setting.detail.CardPane
import org.yangdai.kori.presentation.component.setting.detail.DataPane
import org.yangdai.kori.presentation.component.setting.detail.EditorPane
import org.yangdai.kori.presentation.component.setting.detail.SecurityPane
import org.yangdai.kori.presentation.component.setting.detail.StylePane
import org.yangdai.kori.presentation.component.setting.detail.ThemePalettePane
import org.yangdai.kori.presentation.screen.main.MainViewModel

const val SETTINGS_DETAIL_THEME_PALETTE = 8

@Composable
fun SettingsDetailPane(
    selectedItem: Int?,
    isExpanded: Boolean,
    viewModel: MainViewModel,
    onNavigateDetail: (Int) -> Unit = {}
) = Box(
    modifier = Modifier.fillMaxSize()
        .padding(top = 52.dp, end = if (isExpanded) 24.dp else 0.dp),
    contentAlignment = Alignment.TopCenter
) {
    Box(Modifier.widthIn(max = 600.dp).fillMaxSize()) {
        when (selectedItem) {
            0 -> StylePane(
                mainViewModel = viewModel,
                onOpenThemePalette = { onNavigateDetail(SETTINGS_DETAIL_THEME_PALETTE) }
            )
            1 -> EditorPane(viewModel)
            2 -> CardPane(viewModel)
            4 -> DataPane(viewModel)
            5 -> SecurityPane(viewModel)
            7 -> AboutPane()
            SETTINGS_DETAIL_THEME_PALETTE -> ThemePalettePane(viewModel)
            else -> {}
        }
    }
}
