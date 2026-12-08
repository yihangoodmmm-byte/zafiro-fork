package com.niki914.zafiro.app.ui.content.header

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Menu
import androidx.compose.runtime.Composable
import com.niki914.zafiro.app.ui.PageChromeContribution
import com.niki914.zafiro.app.ui.RegisterPageChrome
import com.niki914.zafiro.app.ui.drawer.LocalDrawerController
import com.niki914.zafiro.app.ui.nav.TopBarActionSpec

@Composable
internal fun HomeTopBarContribution(
    isQuickSwitchVisible: Boolean,
    onDismissQuickSwitch: () -> Unit,
    onOpenHistory: () -> Unit,
    titleContent: @Composable () -> Unit,
) {
    val drawerController = LocalDrawerController.current
    RegisterPageChrome(
        PageChromeContribution(
            titleContent = titleContent,
            leftAction = TopBarActionSpec(
                icon = if (drawerController != null) Icons.Default.Menu else Icons.Default.History,
                onClick = {
                    if (isQuickSwitchVisible) onDismissQuickSwitch()
                    if (drawerController != null) drawerController.open() else onOpenHistory()
                },
                contentDescription = "History Button",
            ),
        ),
    )
}
