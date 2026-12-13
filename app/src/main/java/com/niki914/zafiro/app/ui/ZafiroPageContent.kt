package com.niki914.zafiro.app.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import com.niki914.uikit.infra.nav.NavigationEntry
import com.niki914.zafiro.app.ui.content.CustomPyToolDetailContent
import com.niki914.zafiro.app.ui.content.CustomPyToolsSettingsContent
import com.niki914.zafiro.app.ui.model.StartupAssistantUi
import com.niki914.zafiro.app.ui.nav.BuiltinToolGroupDetailPage
import com.niki914.zafiro.app.ui.nav.ConfigurePage
import com.niki914.zafiro.app.ui.nav.ConversationHistoryPage
import com.niki914.zafiro.app.ui.nav.CustomPyToolDetailPage
import com.niki914.zafiro.app.ui.nav.CustomPyToolsPage
import com.niki914.zafiro.app.ui.nav.DonePage
import com.niki914.zafiro.app.ui.nav.ExecutionRuleDetailPage
import com.niki914.zafiro.app.ui.nav.HomePage
import com.niki914.zafiro.app.ui.nav.BrowserWorkbenchPage
import com.niki914.zafiro.app.ui.nav.ProjectWorkbenchPage
import com.niki914.zafiro.app.ui.nav.WorkspaceWorkbenchPage
import com.niki914.zafiro.app.ui.nav.ProjectRunsPage
import com.niki914.zafiro.app.workbench.ProjectWorkbenchModel
import com.niki914.uikit.infra.nav.pageViewModel
import com.niki914.zafiro.app.workbench.ProjectWorkbenchContent
import com.niki914.uikit.infra.nav.parentPageViewModel
import com.niki914.zafiro.app.ui.model.home.HomeChatViewModel
import com.niki914.zafiro.app.ui.model.home.HomeChatIntent
import com.niki914.zafiro.app.ui.content.BrowserWorkbenchContent
import com.niki914.zafiro.app.ui.nav.AgentProfilePage
import com.niki914.zafiro.app.ui.nav.MarkdownScalePage
import com.niki914.zafiro.app.ui.nav.McpServerDetailPage
import com.niki914.zafiro.app.ui.nav.OnboardingPreferencesPage
import com.niki914.zafiro.app.ui.nav.OnboardingThemePage
import com.niki914.zafiro.app.ui.nav.PromptEditPage
import com.niki914.zafiro.app.ui.nav.ProviderPickPage
import com.niki914.zafiro.app.ui.nav.SavedConfigDetailPage
import com.niki914.zafiro.app.ui.nav.SavedConfigPromptEditPage
import com.niki914.zafiro.app.ui.nav.SettingsDetailPage
import com.niki914.zafiro.app.ui.nav.SettingsHomePage
import com.niki914.zafiro.app.ui.nav.SettingsProviderPickPage
import com.niki914.zafiro.app.ui.nav.SkillDetailPage
import com.niki914.zafiro.app.ui.nav.StartupPage
import com.niki914.zafiro.app.ui.nav.TakeoverRuleDetailPage
import com.niki914.zafiro.app.ui.nav.TextActionDetailPage
import com.niki914.zafiro.app.ui.nav.ZafiroPage
import com.niki914.zafiro.app.ui.route.BuiltinToolGroupDetailRoute
import com.niki914.zafiro.app.ui.route.ConfigurePageRoute
import com.niki914.zafiro.app.ui.route.ConversationHistoryPageRoute
import com.niki914.zafiro.app.ui.route.DonePageRoute
import com.niki914.zafiro.app.ui.route.ExecutionRuleDetailRoute
import com.niki914.zafiro.app.ui.route.HomePageRoute
import com.niki914.zafiro.app.ui.route.AgentProfilePageRoute
import com.niki914.zafiro.app.ui.route.MarkdownScalePageRoute
import com.niki914.zafiro.app.ui.route.McpServerDetailRoute
import com.niki914.zafiro.app.ui.route.OnboardingPreferencesRoute
import com.niki914.zafiro.app.ui.route.OnboardingThemeRoute
import com.niki914.zafiro.app.ui.route.PromptEditRoute
import com.niki914.zafiro.app.ui.route.ProviderPickPageRoute
import com.niki914.zafiro.app.ui.route.SavedConfigDetailRoute
import com.niki914.zafiro.app.ui.route.SavedConfigPromptEditRoute
import com.niki914.zafiro.app.ui.route.SettingsDetailPageRoute
import com.niki914.zafiro.app.ui.route.SettingsHomePageRoute
import com.niki914.zafiro.app.ui.route.SettingsProviderPickPageRoute
import com.niki914.zafiro.app.ui.route.SkillDetailRoute
import com.niki914.zafiro.app.ui.route.StartupPageRoute
import com.niki914.zafiro.app.ui.route.TakeoverRuleDetailRoute
import com.niki914.zafiro.app.ui.route.TextActionDetailRoute

@Composable
fun ZafiroPageContent(
    entry: NavigationEntry<ZafiroPage>,
    startupAssistantUi: StartupAssistantUi,
    isTopPage: Boolean = true,
    onPush: (ZafiroPage) -> Unit,
    onPushFromLeft: (ZafiroPage) -> Unit,
    onPop: () -> Unit,
    onPopMultiple: (Int) -> Unit,
    onPopToRight: () -> Unit,
    onResetTo: (ZafiroPage) -> Unit,
    selectedConversationId: String?,
    exactConversationSelection: Boolean,
    onConversationSelected: (String) -> Unit,
    onConversationSelectionConsumed: (String) -> Unit,
    activeConversationId: String?,
    onActiveConversationChanged: (String?) -> Unit,
    onCurrentConversationDeleted: suspend (String) -> Unit,
) {
    when (val page = entry.page) {
        BrowserWorkbenchPage -> BrowserWorkbenchContent()
        ProjectWorkbenchPage, ProjectRunsPage, is WorkspaceWorkbenchPage -> {
            val chat = parentPageViewModel<HomeChatViewModel> { it == HomePage }
            val bindChat: ((String) -> Unit)? = if (chat == null) null else { path ->
                chat.sendIntent(HomeChatIntent.WorkspaceSelected(path))
                onPop()
            }
            val addReference: ((String) -> Unit)? = if (chat == null) null else { reference ->
                chat.sendIntent(HomeChatIntent.AppendProjectReference(reference))
                onPop()
            }
            val workspacePath = (page as? WorkspaceWorkbenchPage)?.path
            val workbench = if (workspacePath == null) {
                parentPageViewModel<ProjectWorkbenchModel> { it == HomePage } ?: pageViewModel<ProjectWorkbenchModel>()
            } else pageViewModel<ProjectWorkbenchModel>()
            val sourceDraft = remember(page, chat) {
                chat?.uiStateFlow?.value?.let { Triple(it.draftEpoch, it.currentConversationId, it.workspacePath) }
            }
            ProjectWorkbenchContent(
                onOpenBrowser = { onPush(BrowserWorkbenchPage) }, onBindChat = bindChat, onAddReference = addReference,
                openRuns = page == ProjectRunsPage, viewModel = workbench, initialWorkspacePath = workspacePath,
                initialSourcePath = (page as? WorkspaceWorkbenchPage)?.sourcePath,
                onAppendRunLog = if (chat != null && sourceDraft != null && workspacePath != null && sourceDraft.third == workspacePath) {
                    { text ->
                        chat.sendIntent(HomeChatIntent.AppendRunLog(text, sourceDraft.first, sourceDraft.second, workspacePath))
                        onPop()
                    }
                } else null,
                initialSourceLine = (page as? WorkspaceWorkbenchPage)?.sourceLine ?: 1,
            )
        }

        StartupPage -> StartupPageRoute(
            startupAssistantUi = startupAssistantUi,
            onPush = onPush,
        )

        OnboardingThemePage -> OnboardingThemeRoute(
            onPush = onPush,
        )

        ProviderPickPage -> ProviderPickPageRoute(
            onPush = onPush,
        )

        SettingsProviderPickPage -> SettingsProviderPickPageRoute(
            onPush = onPush,
        )

        is ConfigurePage -> ConfigurePageRoute(
            page = page,
            onPush = onPush,
        )

        is SavedConfigDetailPage -> SavedConfigDetailRoute(
            page = page,
            onBack = onPop,
            onPopMultiple = onPopMultiple,
            onPush = onPush,
        )

        DonePage -> DonePageRoute(
            onPush = onPush,
            onResetTo = onResetTo,
        )

        OnboardingPreferencesPage -> OnboardingPreferencesRoute(
            onResetTo = onResetTo,
        )

        HomePage -> HomePageRoute(
            isCurrentPage = isTopPage,
            onPush = onPush,
            onPushFromLeft = onPushFromLeft,
            selectedConversationId = selectedConversationId,
            exactConversationSelection = exactConversationSelection,
            onConversationSelectionConsumed = onConversationSelectionConsumed,
            onActiveConversationChanged = onActiveConversationChanged,
        )

        ConversationHistoryPage -> ConversationHistoryPageRoute(
            activeConversationId = activeConversationId,
            onBack = onPopToRight,
            onConversationSelected = { id ->
                onConversationSelected(id)
                onPopToRight()
            },
            onCurrentConversationDeleted = onCurrentConversationDeleted,
        )

        SettingsHomePage -> SettingsHomePageRoute(
            onPush = onPush,
        )

        is SettingsDetailPage -> SettingsDetailPageRoute(
            page = page,
            onPush = onPush,
            onBack = onPop,
        )

        PromptEditPage -> PromptEditRoute(
            onBack = onPop,
        )

        is SavedConfigPromptEditPage -> SavedConfigPromptEditRoute(
            page = page,
            onBack = onPop,
        )

        is McpServerDetailPage -> McpServerDetailRoute(
            page = page,
            onBack = onPop,
        )

        is TextActionDetailPage -> TextActionDetailRoute(
            page = page,
            onBack = onPop,
        )

        is ExecutionRuleDetailPage -> ExecutionRuleDetailRoute(
            page = page,
            onBack = onPop,
        )

        is TakeoverRuleDetailPage -> TakeoverRuleDetailRoute(
            page = page,
            onBack = onPop,
        )

        is SkillDetailPage -> SkillDetailRoute(
            page = page,
            onBack = onPop,
        )

        is CustomPyToolDetailPage -> CustomPyToolDetailContent(
            page = page,
            onBack = onPop,
        )

        is BuiltinToolGroupDetailPage -> BuiltinToolGroupDetailRoute(
            page = page,
            onBack = onPop,
            onPush = onPush,
        )

        CustomPyToolsPage -> CustomPyToolsSettingsContent(
            onOpenToolDetail = { name, index, isCreating ->
                onPush(CustomPyToolDetailPage(name, index, isCreating))
            },
        )

        MarkdownScalePage -> MarkdownScalePageRoute()

        AgentProfilePage -> AgentProfilePageRoute()
    }
}
