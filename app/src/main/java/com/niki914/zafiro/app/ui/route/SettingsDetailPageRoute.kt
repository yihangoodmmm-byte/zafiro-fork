package com.niki914.zafiro.app.ui.route

import androidx.compose.runtime.Composable
import com.niki914.zafiro.app.ui.content.SettingsDetailPageContent
import com.niki914.zafiro.app.ui.nav.SettingsDetailPage
import com.niki914.zafiro.app.ui.nav.ZafiroPage
import com.niki914.zafiro.app.ui.nav.ZafiroSettingsGroup

@Composable
internal fun SettingsDetailPageRoute(
    page: SettingsDetailPage,
    onPush: (ZafiroPage) -> Unit,
    onBack: () -> Unit,
) {
    if (page.group == ZafiroSettingsGroup.Advanced) {
        SettingsHomePageRoute(onPush = onPush, advanced = true)
        return
    }
    SettingsDetailPageContent(
        group = page.group,
        onPush = onPush,
        onBack = onBack,
    )
}
