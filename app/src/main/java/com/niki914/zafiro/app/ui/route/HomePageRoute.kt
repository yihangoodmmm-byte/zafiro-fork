package com.niki914.zafiro.app.ui.route

import androidx.compose.runtime.Composable
import com.niki914.zafiro.app.ui.content.HomePageContent
import com.niki914.zafiro.app.ui.nav.ConversationHistoryPage
import com.niki914.zafiro.app.ui.nav.SettingsDetailPage
import com.niki914.zafiro.app.ui.nav.ZafiroSettingsGroup
import com.niki914.zafiro.app.ui.nav.WorkspaceWorkbenchPage
import com.niki914.zafiro.app.ui.nav.ZafiroPage

@Composable
internal fun HomePageRoute(
    isCurrentPage: Boolean = true,
    onPush: (ZafiroPage) -> Unit,
    onPushFromLeft: (ZafiroPage) -> Unit,
    selectedConversationId: String?,
    exactConversationSelection: Boolean,
    onConversationSelectionConsumed: (String) -> Unit,
    onActiveConversationChanged: (String?) -> Unit,
) {
    HomePageContent(
        isCurrentPage = isCurrentPage,
        selectedConversationId = selectedConversationId,
        exactConversationSelection = exactConversationSelection,
        onConversationSelectionConsumed = onConversationSelectionConsumed,
        onActiveConversationChanged = onActiveConversationChanged,
        onOpenHistory = {
            onPushFromLeft(ConversationHistoryPage)
        },
        onOpenProjectSource = { root, path, line -> onPush(WorkspaceWorkbenchPage(root, path, line)) },
        onOpenWorkspaceWorkbench = { onPush(WorkspaceWorkbenchPage(it)) },
        onOpenModelSettings = { onPush(SettingsDetailPage(ZafiroSettingsGroup.ModelConfig)) },
    )
}
