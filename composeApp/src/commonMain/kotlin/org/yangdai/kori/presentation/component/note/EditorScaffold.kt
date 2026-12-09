package org.yangdai.kori.presentation.component.note

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.union
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection

@Composable
fun EditorScaffold(
    modifier: Modifier,
    applyImePadding: Boolean = true,
    overlayBottomBar: Boolean = false,
    topBar: @Composable () -> Unit,
    bottomBar: @Composable () -> Unit,
    content: @Composable ColumnScope.() -> Unit
) = Scaffold(
    modifier = if (applyImePadding) modifier.imePadding() else modifier,
    topBar = topBar,
    bottomBar = bottomBar,
    containerColor = MaterialTheme.colorScheme.surface,
    contentWindowInsets = WindowInsets.displayCutout.union(WindowInsets.navigationBars)
        .only(WindowInsetsSides.Horizontal)
) { innerPadding ->
    val layoutDirection = LocalLayoutDirection.current
    val contentModifier = if (overlayBottomBar) {
        // Keep WebView height completely stable during IME / panel transitions;
        // bottomBar overlays at the bottom with native WindowInsets.ime tracking.
        Modifier.fillMaxSize().padding(
            start = innerPadding.calculateStartPadding(layoutDirection),
            top = innerPadding.calculateTopPadding(),
            end = innerPadding.calculateEndPadding(layoutDirection)
        )
    } else {
        Modifier.fillMaxSize().padding(innerPadding)
    }
    Column(contentModifier) {
        content()
    }
}