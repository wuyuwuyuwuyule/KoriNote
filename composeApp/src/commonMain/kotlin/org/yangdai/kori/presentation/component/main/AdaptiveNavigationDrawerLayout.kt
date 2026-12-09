package org.yangdai.kori.presentation.component.main

import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DrawerState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.PermanentDrawerSheet
import androidx.compose.material3.PermanentNavigationDrawer
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import org.yangdai.kori.presentation.theme.LocalAppConfig

@Composable
fun AdaptiveNavigationDrawerLayout(
    showPermanentDrawer: Boolean,
    drawerState: DrawerState,
    gesturesEnabled: Boolean = true,
    drawerContent: @Composable ColumnScope.() -> Unit,
    content: @Composable () -> Unit
) {
    val isDark = LocalAppConfig.current.darkMode
    val cardColor = if (isDark) {
        MaterialTheme.colorScheme.surfaceContainerLow
    } else {
        MaterialTheme.colorScheme.surfaceContainerLowest
    }

    if (showPermanentDrawer) {
        PermanentNavigationDrawer(
            drawerContent = {
                PermanentDrawerSheet(
                    modifier = Modifier.widthIn(max = 304.dp),
                    windowInsets = WindowInsets.statusBars.only(WindowInsetsSides.Top)
                        .union(WindowInsets.navigationBars.only(WindowInsetsSides.Start))
                        .union(WindowInsets.displayCutout.only(WindowInsetsSides.Start)),
                    drawerContainerColor = cardColor
                ) {
                    drawerContent()
                }
            },
            content = content
        )
    } else {
        ModalNavigationDrawer(
            drawerContent = {
                ModalDrawerSheet(
                    drawerState = drawerState,
                    modifier = Modifier
                        .padding(start = 10.dp, top = 8.dp, bottom = 8.dp)
                        .widthIn(max = 304.dp),
                    drawerShape = RoundedCornerShape(24.dp),
                    drawerContainerColor = cardColor,
                    drawerTonalElevation = 0.dp
                ) {
                    drawerContent()
                }
            },
            drawerState = drawerState,
            gesturesEnabled = gesturesEnabled,
            content = content
        )
    }
}