// githooks:ignore-file file-token-limit
package com.niki914.zafiro.app.ui

import android.app.Activity
import android.os.SystemClock
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.Alignment
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModelProvider
import com.niki914.uikit.base.BaseTheme
import com.niki914.uikit.base.theme.AppearancePrefs
import com.niki914.uikit.base.theme.rememberSystemReducedMotion
import com.niki914.uikit.infra.LiquidMenuItem
import com.niki914.uikit.infra.LiquidPopover
import com.niki914.uikit.infra.LiquidScreen
import com.niki914.uikit.infra.LiquidScreenSwipeContent
import com.niki914.uikit.infra.LiquidScreenTitle
import com.niki914.uikit.infra.PopoverAlignment
import com.niki914.uikit.infra.TitleDirection
import com.niki914.uikit.infra.nav.LocalNavigationController
import com.niki914.uikit.infra.nav.LocalNavigationEntry
import com.niki914.uikit.infra.nav.LocalPageTitle
import com.niki914.uikit.infra.nav.rememberNavigationController
import com.niki914.uikit.infra.rememberLiquidScreenState
import com.niki914.zafiro.app.R
import com.niki914.zafiro.app.crash.CrashRecorder
import com.niki914.zafiro.app.crash.CrashReport
import com.niki914.zafiro.app.crash.CrashReportDialog
import com.niki914.zafiro.app.ui.chat.composable.bubble.AgentProfile
import com.niki914.zafiro.app.ui.chat.composable.bubble.LocalAgentProfile
import com.niki914.zafiro.app.ui.chat.composable.bubble.LocalChatMessageStyle
import com.niki914.zafiro.app.ui.chat.composable.text.LocalMarkdownScale
import com.niki914.zafiro.app.ui.model.AppLaunchDecision
import com.niki914.zafiro.app.ui.model.MANUAL_BROWSER_OWNER
import com.niki914.zafiro.app.ui.model.StartupAssistantUi
import com.niki914.zafiro.app.ui.model.ThemeController
import com.niki914.zafiro.app.ui.model.home.HomeChatViewModel
import com.niki914.zafiro.app.ui.drawer.DrawerController
import com.niki914.zafiro.app.ui.drawer.LocalDrawerController
import com.niki914.zafiro.app.ui.drawer.NavigationSidebar
import com.niki914.zafiro.app.conversation.ConversationRepo
import com.niki914.zafiro.platform.browser.BrowserService
import com.niki914.zafiro.app.ui.nav.ProjectWorkbenchPage
import com.niki914.zafiro.app.ui.nav.ProjectRunsPage
import com.niki914.zafiro.app.ui.model.home.HomeStartRequests
import com.niki914.zafiro.app.ui.nav.ConversationHistoryPage
import com.niki914.zafiro.app.ui.nav.HomePage
import com.niki914.zafiro.app.ui.nav.BrowserWorkbenchPage
import com.niki914.zafiro.app.ui.nav.SettingsHomePage
import com.niki914.zafiro.app.ui.nav.NoTitle
import com.niki914.zafiro.app.ui.nav.PageTitleSpec
import com.niki914.zafiro.app.ui.nav.ResTitle
import com.niki914.zafiro.app.ui.nav.TextTitle
import com.niki914.zafiro.app.ui.nav.TitleBarMode
import com.niki914.zafiro.app.ui.nav.TopBarActionSpec
import com.niki914.zafiro.app.ui.nav.ZafiroPage
import com.niki914.zafiro.business.application.ApplicationService
import com.niki914.zafiro.repo.XRepo
import com.niki914.zafiro.app.ui.model.conversation.conversationLibrary
import com.niki914.zafiro.app.ui.model.home.HomeTurnJump
import com.niki914.zafiro.app.ui.model.home.BookmarkRepository
import com.niki914.zafiro.service.findService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
fun ZafiroApp(
    startupAssistantUi: StartupAssistantUi,
    launchDecision: AppLaunchDecision,
) {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val wide = maxWidth >= 840.dp * LocalDensity.current.fontScale.coerceAtLeast(1f)
        ZafiroNavigationShell(startupAssistantUi, launchDecision, wide)
    }
}

@Composable
private fun ZafiroNavigationShell(
    startupAssistantUi: StartupAssistantUi,
    launchDecision: AppLaunchDecision,
    wide: Boolean,
) {
    val context = LocalContext.current
    val focusManager = LocalFocusManager.current
    val activity = context as? Activity
    val systemDarkTheme = isSystemInDarkTheme()
    val themePrefs = ThemeController.prefs
    val reduceMotion by XRepo.reduceMotionSetting.collectAsState()
    val interfaceHaptics by XRepo.interfaceHapticsSetting.collectAsState()
    val systemReducedMotion = rememberSystemReducedMotion()
    val reduced = reduceMotion || systemReducedMotion
    val markdownScale by XRepo.markdownScaleSetting.collectAsState()
    val liquidGlassEnabled by XRepo.liquidGlassEnabledSetting.collectAsState()
    val liquidGlassBlurDp by XRepo.liquidGlassBlurDpSetting.collectAsState()
    val liquidGlassOpacity by XRepo.liquidGlassOpacitySetting.collectAsState()
    val posterTypography by XRepo.posterTypographyEnabledSetting.collectAsState()
    val chatMessageStyle by XRepo.chatMessageStyleEnabledSetting.collectAsState()
    val agentDisplayName by XRepo.agentDisplayNameSetting.collectAsState()
    val agentAvatarEmoji by XRepo.agentAvatarEmojiSetting.collectAsState()
    val agentAvatarPath by XRepo.agentAvatarPathSetting.collectAsState()
    val appearancePrefs = AppearancePrefs(
        liquidGlassEnabled = liquidGlassEnabled,
        liquidGlassBlur = liquidGlassBlurDp.dp,
        liquidGlassOpacity = liquidGlassOpacity,
        posterTypography = posterTypography,
    )
    val agentProfile = AgentProfile(
        displayName = agentDisplayName,
        avatarEmoji = agentAvatarEmoji,
        avatarPath = agentAvatarPath,
    )
    val isDarkTheme = themePrefs.resolveDarkTheme(systemDarkTheme)
    val rootBackToHomeWindowMillis = 2_000L
    val rootBackToHomeHint = stringResource(R.string.ui_root_back_to_home_hint)
    val pageChromeHost = rememberPageChromeHost()
    var chromeMenuExpanded by remember { mutableStateOf(false) }
    var rightButtonBounds by remember { mutableStateOf<Rect?>(null) }
    var lastRootBackPressedAt by remember { mutableStateOf(0L) }
    var isPageTransitioning by remember { mutableStateOf(false) }
    var pendingCrashReport by remember { mutableStateOf<CrashReport?>(null) }
    LaunchedEffect(Unit) {
        withContext(Dispatchers.IO) {
            CrashRecorder.peekPendingCrash(context)
        }?.let { report ->
            pendingCrashReport = report
        }
    }
    var selectedConversationId by rememberSaveable { mutableStateOf<String?>(null) }
    var exactConversationSelection by rememberSaveable { mutableStateOf(false) }
    var activeConversationId by rememberSaveable { mutableStateOf<String?>(null) }
    val initialPage = launchDecision.initialPage
    val controller = rememberNavigationController<ZafiroPage>(initialPage = initialPage)
    val navigator = controller.navigator
    val saveableStateHolder = rememberSaveableStateHolder()

    LaunchedEffect(controller.stack) {
        val activeIds = controller.stack.map { it.id }.toSet()
        pageChromeHost.syncWithStack(activeIds)
    }

    val currentEntry = controller.currentEntry
    val currentPage = currentEntry.page
    val currentChrome = pageChromeHost.stateFor(currentEntry.id)
    var isDrawerOpen by rememberSaveable { mutableStateOf(false) }
    val hasHome = controller.stack.any { it.page == HomePage }
    val showSidebar = wide && hasHome
    val sidebarWidth = 260.dp
    LaunchedEffect(showSidebar) { if (showSidebar) isDrawerOpen = false }
    val drawerController = remember(focusManager) {
        DrawerController {
            focusManager.clearFocus(force = true)
            chromeMenuExpanded = false
            isDrawerOpen = true
        }
    }
    val appContext = LocalContext.current.applicationContext
    remember(appContext) { BookmarkRepository.init(appContext) }
    val bookmarks by BookmarkRepository.items.collectAsState()
    val recentFlow = remember { ConversationRepo.observeConversations() }
    val recent by recentFlow.collectAsState(initial = emptyList())
    val pins by XRepo.pinnedConversationUpdates.collectAsState()
    val library = remember(recent, pins) { conversationLibrary(recent, pins) }
    val browserTabs = remember { findService<BrowserService>()?.tabs }
    val tabs = browserTabs?.collectAsState()?.value.orEmpty()
    val automatedTabs = tabs.filterNot { it.ownerId == MANUAL_BROWSER_OWNER }.map { it.id }
    var seenBrowserTabs by rememberSaveable { mutableStateOf(arrayListOf<String>()) }
    LaunchedEffect(currentPage, automatedTabs) {
        seenBrowserTabs = ArrayList(if (currentPage == BrowserWorkbenchPage) automatedTabs
            else seenBrowserTabs.filter { it in automatedTabs })
    }
    val browserPending = currentPage != BrowserWorkbenchPage && automatedTabs.any { it !in seenBrowserTabs }
    val isChromeMenuOpen = chromeMenuExpanded && currentChrome.menuItems.isNotEmpty()
    val rightButtonAlpha by animateFloatAsState(
        targetValue = if (isChromeMenuOpen) 0f else 1f,
        animationSpec = tween(durationMillis = if (reduced) 0 else 180, easing = FastOutSlowInEasing),
        label = "rightButtonAlpha",
    )
    val isSidebarRoot = currentPage == HomePage || currentPage == ProjectWorkbenchPage ||
        currentPage == BrowserWorkbenchPage || currentPage == SettingsHomePage
    val currentLeftAction = when {
        hasHome && isSidebarRoot && !showSidebar -> TopBarActionSpec(
            icon = Icons.Default.Menu,
            contentDescription = stringResource(
                if (browserPending) R.string.ui_drawer_open_browser_pending else R.string.ui_drawer_open,
            ),
            onClick = drawerController::open,
        )
        currentPage == HomePage && showSidebar -> null
        else -> currentChrome.leftAction ?: currentPage.leftAction
    }
    val latestCurrentChrome by rememberUpdatedState(currentChrome)
    fun closeChromeMenu() {
        chromeMenuExpanded = false
    }

    fun openChromeMenu() {
        if (currentChrome.menuItems.isNotEmpty()) {
            focusManager.clearFocus(force = true)
            chromeMenuExpanded = true
        }
    }

    val currentRightAction = resolveRightAction(
        baseAction = currentPage.rightAction,
        chrome = currentChrome,
        onOpenChromeMenu = ::openChromeMenu,
    )
    val showLeftButton = currentChrome.actionsVisible &&
            currentLeftAction != null && (currentLeftAction.onClick != null || controller.canGoBack)
    val showRightButton = currentChrome.actionsVisible && currentRightAction != null
    val currentTitle = resolveScreenTitle(currentChrome, currentPage, currentEntry.id)
    val isTitleCollapsible = currentPage.titleMode == TitleBarMode.Collapsible
    val screenState = rememberLiquidScreenState(
        title = currentTitle,
        isTitleCollapsible = isTitleCollapsible,
        showLeftButton = showLeftButton,
        showRightButton = showRightButton,
        showBlurLayer = currentPage.showBlurLayer,
    )

    fun push(page: ZafiroPage) {
        closeChromeMenu()
        navigator.push(page)
    }

    fun pushFromLeft(page: ZafiroPage) {
        closeChromeMenu()
        navigator.push(page, direction = TitleDirection.Back)
    }

    fun resetTo(page: ZafiroPage) {
        closeChromeMenu()
        navigator.resetTo(page)
    }

    fun openChat(id: String? = null, create: Boolean = false, exact: Boolean = false): Boolean {
        if (!controller.revealPage(HomePage)) return false
        closeChromeMenu()
        isDrawerOpen = false
        if (create) {
            selectedConversationId = null
            HomeStartRequests.requestNewConversation()
        } else if (id != null) {
            exactConversationSelection = exact
            selectedConversationId = id
        }
        return true
    }

    LaunchedEffect(controller) {
        findService<ApplicationService>()?.conversationSwitchRequests?.collect { id ->
            if (!openChat(id, exact = true)) {
                exactConversationSelection = true
                selectedConversationId = id
            }
        }
    }

    fun openSidebarPage(page: ZafiroPage) {
        isDrawerOpen = false
        closeChromeMenu()
        if (controller.revealPage(page)) return
        if (!controller.revealPage(HomePage)) return
        navigator.push(
            page,
            direction = if (page == ConversationHistoryPage) TitleDirection.Back else TitleDirection.Forward,
        )
    }

    fun popToRight() {
        navigator.pop(direction = TitleDirection.Forward)
    }

    fun popOrMoveTaskToBack() {
        if (controller.canGoBack && currentPage.backEnabled) {
            navigator.pop()
            return
        }
        val now = SystemClock.elapsedRealtime()
        if (now - lastRootBackPressedAt <= rootBackToHomeWindowMillis) {
            activity?.moveTaskToBack(true)
        } else {
            lastRootBackPressedAt = now
            Toast.makeText(context.applicationContext, rootBackToHomeHint, Toast.LENGTH_SHORT)
                .show()
        }
    }

    fun requestBack() {
        if (chromeMenuExpanded) {
            closeChromeMenu()
            return
        }
        if (isDrawerOpen && !showSidebar) {
            isDrawerOpen = false
            return
        }
        val backHandler = latestCurrentChrome.backHandler
        if (backHandler != null && backHandler.shouldConsumeBack()) {
            backHandler.onConsumeBack()
        } else {
            popOrMoveTaskToBack()
        }
    }

    suspend fun deleteActiveConversation(id: String) {
        val homeEntry = controller.stack.lastOrNull { entry -> entry.page == HomePage }
            ?: error("Home entry is required before deleting the active conversation.")
        val homeViewModel = ViewModelProvider(homeEntry)[
            HomeChatViewModel::class.java.name,
            HomeChatViewModel::class.java,
        ]
        val groupIds = ConversationRepo.branchGroupIds(id)
        homeViewModel.deleteConversationNow(id)
        if (activeConversationId == id || activeConversationId?.let { it in groupIds } == true) {
            activeConversationId = null
        }
    }

    BackHandler(enabled = true) {
        requestBack()
    }

    val onLeftClick = bindAction(currentLeftAction, fallback = ::requestBack)
    val onRightClick = bindAction(currentRightAction)

    // 上次已做过标题动画的条目：标题滑动只表达「换了页面」这一空间语义。
    // 同一条目内的标题刷新（会话标题出现、选中数量变化、切换配置）是活内容变了，
    // 不是位移，走 update 瞬切；否则它们会沿用上一次的导航方向反复左右滑。
    var lastAnimatedEntryId by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(
        currentEntry.id,
        controller.lastDirection,
        currentTitle,
        currentLeftAction,
        currentRightAction,
        currentChrome.menuItems,
        currentChrome.backHandler,
        currentChrome.actionsVisible,
    ) {
        if (currentChrome.menuItems.isEmpty()) {
            closeChromeMenu()
        }

        val isPageChange = lastAnimatedEntryId != currentEntry.id
        lastAnimatedEntryId = currentEntry.id
        val titleDirection =
            if (isPageChange) controller.lastDirection else TitleDirection.None

        when (titleDirection) {
            TitleDirection.Forward -> screenState.navigateForward(
                title = currentTitle,
                isTitleCollapsible = isTitleCollapsible,
                showLeftButton = showLeftButton,
                showRightButton = showRightButton,
                showBlurLayer = currentPage.showBlurLayer,
                onLeftClick = onLeftClick,
                onRightClick = onRightClick,
            )

            TitleDirection.Back -> screenState.navigateBack(
                title = currentTitle,
                isTitleCollapsible = isTitleCollapsible,
                showLeftButton = showLeftButton,
                showRightButton = showRightButton,
                showBlurLayer = currentPage.showBlurLayer,
                onLeftClick = onLeftClick,
                onRightClick = onRightClick,
            )

            TitleDirection.None -> screenState.update(
                title = currentTitle,
                isTitleCollapsible = isTitleCollapsible,
                showLeftButton = showLeftButton,
                showRightButton = showRightButton,
                showBlurLayer = currentPage.showBlurLayer,
                onLeftClick = onLeftClick,
                onRightClick = onRightClick,
            )
        }
    }


    Box(modifier = Modifier.fillMaxSize()) {
        BaseTheme(
            darkTheme = isDarkTheme,
            appearance = appearancePrefs,
            reduceMotion = reduceMotion,
            interfaceHaptics = interfaceHaptics,
            systemReducedMotion = systemReducedMotion,
        ) {
            CompositionLocalProvider(
                LocalMarkdownScale provides markdownScale,
                LocalDrawerController provides drawerController,
                LocalAgentProfile provides agentProfile,
                LocalChatMessageStyle provides chatMessageStyle,
            ) {
                Box(Modifier.fillMaxSize().padding(start = if (showSidebar) sidebarWidth else 0.dp)) {
                    LiquidScreen(
                        state = screenState,
                        // 折叠信号载体归属当前导航条目，由 LiquidScreen 经 nestedScroll 自动写入；
                        // 条目存活期保留，导航切页同帧隔离，返回时首帧恢复离开前状态。
                        titleBarScroll = currentEntry.titleBarScroll,
                        actionsEnabled = reduced || !isPageTransitioning,
                        isOccluded = isChromeMenuOpen || currentChrome.isTitleOccluded,
                        rightButtonAlpha = rightButtonAlpha,
                        showLeftButton = showLeftButton,
                        showRightButton = showRightButton,
                        onLeftClick = onLeftClick,
                        onRightClick = onRightClick,
                        onRightButtonBoundsChanged = { rightButtonBounds = it },
                        leftButton = currentLeftAction?.let { action ->
                            {
                                AnimatedContent(
                                    targetState = action.icon,
                                    transitionSpec = {
                                        val iconAnimationSpec = tween<Float>(
                                            durationMillis = if (reduced) 0 else 280,
                                            easing = FastOutSlowInEasing,
                                        )
                                        (scaleIn(
                                            initialScale = 1.18f,
                                            animationSpec = iconAnimationSpec,
                                        ) + fadeIn(animationSpec = iconAnimationSpec)).togetherWith(
                                            scaleOut(
                                                targetScale = 0.78f,
                                                animationSpec = iconAnimationSpec,
                                            ) + fadeOut(animationSpec = iconAnimationSpec)
                                        )
                                    },
                                    label = "leftActionIcon",
                                ) { imageVector ->
                                    Box {
                                        ActionBarVectorIcon(
                                            imageVector = imageVector,
                                            contentDescription = action.contentDescriptionRes?.let { stringResource(it) }
                                                ?: action.contentDescription,
                                            tint = MaterialTheme.colorScheme.onBackground,
                                        )
                                        if (isSidebarRoot && !showSidebar && browserPending && imageVector == Icons.Default.Menu) {
                                            Box(Modifier.align(Alignment.TopEnd).size(6.dp)
                                                .background(MaterialTheme.colorScheme.primary, CircleShape))
                                        }
                                    }
                                }
                            }
                        },
                        rightButton = currentRightAction?.let { action ->
                            {
                                AnimatedContent(
                                    targetState = action.icon,
                                    transitionSpec = {
                                        val iconAnimationSpec = tween<Float>(
                                            durationMillis = if (reduced) 0 else 280,
                                            easing = FastOutSlowInEasing,
                                        )
                                        (scaleIn(
                                            initialScale = 1.18f,
                                            animationSpec = iconAnimationSpec,
                                        ) + fadeIn(animationSpec = iconAnimationSpec)).togetherWith(
                                            scaleOut(
                                                targetScale = 0.78f,
                                                animationSpec = iconAnimationSpec,
                                            ) + fadeOut(animationSpec = iconAnimationSpec)
                                        )
                                    },
                                    label = "rightActionIcon",
                                ) { imageVector ->
                                    ActionBarVectorIcon(
                                        imageVector = imageVector,
                                        contentDescription = action.contentDescriptionRes?.let { stringResource(it) }
                                                ?: action.contentDescription,
                                        tint = MaterialTheme.colorScheme.onBackground,
                                    )
                                }
                            }
                        },
                    ) {
                        Box(modifier = Modifier.fillMaxSize()) {
                            LiquidScreenSwipeContent(
                                targetState = currentEntry,
                                direction = controller.lastDirection,
                                modifier = Modifier.fillMaxSize(),
                                onTransitionActiveChanged = { active ->
                                    isPageTransitioning = active
                                },
                            ) { entry ->
                                val pageChromeRegistrar = remember(entry.id, pageChromeHost) {
                                    pageChromeHost.registrarFor(entry.id)
                                }
                                CompositionLocalProvider(
                                    LocalNavigationController provides controller,
                                    LocalNavigationEntry provides entry,
                                    LocalPageChrome provides pageChromeRegistrar,
                                    LocalPageTitle provides resolveTitle(entry.page.titleSpec),
                                ) {
                                    saveableStateHolder.SaveableStateProvider(entry.id) {
                                        ZafiroPageContent(
                                            entry = entry,
                                            startupAssistantUi = startupAssistantUi,
                                            isTopPage = (currentEntry.id == entry.id),
                                            onPush = ::push,
                                            onPushFromLeft = ::pushFromLeft,
                                            onPop = { navigator.pop() },
                                            onPopMultiple = { navigator.popMultiple(it) },
                                            onPopToRight = ::popToRight,
                                            onResetTo = ::resetTo,
                                            selectedConversationId = selectedConversationId,
                                            exactConversationSelection = exactConversationSelection,
                                            onConversationSelected = { id ->
                                                exactConversationSelection = false
                                                selectedConversationId = id
                                            },
                                            onConversationSelectionConsumed = { id ->
                                                if (selectedConversationId == id) {
                                                    selectedConversationId = null
                                                }
                                            },
                                            activeConversationId = activeConversationId,
                                            onActiveConversationChanged = { id ->
                                                activeConversationId = id
                                            },
                                            onCurrentConversationDeleted = { id ->
                                                deleteActiveConversation(id)
                                            },
                                        )
                                    }
                                }
                            }

                            LiquidPopover(
                                expanded = isChromeMenuOpen,
                                onDismissRequest = ::closeChromeMenu,
                                anchorBounds = rightButtonBounds,
                                alignment = PopoverAlignment.BottomEnd,
                            ) {
                                currentChrome.menuItems.forEach { item ->
                                    LiquidMenuItem(
                                        title = item.title,
                                        onClick = {
                                            closeChromeMenu()
                                            item.onClick()
                                        },
                                    )
                                }
                            }

                            pendingCrashReport?.let { report ->
                                CrashReportDialog(
                                    report = report,
                                    onDismiss = { pendingCrashReport = null },
                                )
                            }

                        }
                    }
                    currentChrome.overlay?.invoke()
                }
                if (hasHome && (showSidebar || isDrawerOpen)) {
                    if (!showSidebar) {
                        BackHandler { isDrawerOpen = false }
                        Box(
                            Modifier.fillMaxSize()
                                .background(MaterialTheme.colorScheme.scrim.copy(alpha = 0.42f))
                                .clickable { isDrawerOpen = false },
                        )
                    }
                    NavigationSidebar(
                        selectedPage = if (currentPage == ProjectRunsPage) ProjectWorkbenchPage else currentPage,
                        activeConversationId = activeConversationId,
                        pinned = library.pinned.take(5),
                        recent = library.recent.take(15),
                        browserPending = browserPending,
                        bookmarks = bookmarks,
                        onOpenBookmark = { bookmark ->
                            HomeTurnJump.request(bookmark.conversationId, bookmark.turn.toInt())
                            openChat(id = bookmark.conversationId)
                        },
                        onNewConversation = { openChat(create = true) },
                        onSelectConversation = { openChat(id = it) },
                        onOpenPage = ::openSidebarPage,
                        modifier = Modifier.align(Alignment.CenterStart).widthIn(max = sidebarWidth).fillMaxWidth(),
                        onDismiss = if (showSidebar) null else { { isDrawerOpen = false } },
                    )
                }
            }
        }
    }
}

@Composable
private fun resolveScreenTitle(
    chrome: PageChromeContribution,
    page: ZafiroPage,
    entryId: String,
): LiquidScreenTitle {
    val key = chrome.titleKey ?: entryId
    chrome.titleContent?.let { return LiquidScreenTitle.Content(content = it, key = key) }
    return LiquidScreenTitle.Text(
        value = resolveTitle(chrome.titleSpec ?: page.titleSpec),
        key = key
    )
}

@Composable
private fun resolveTitle(titleSpec: PageTitleSpec): String {
    return when (titleSpec) {
        NoTitle -> ""
        is ResTitle -> stringResource(titleSpec.resId)
        is TextTitle -> titleSpec.value
    }
}

private fun bindAction(
    action: TopBarActionSpec?,
    fallback: (() -> Unit)? = null,
): (() -> Unit)? {
    return action?.onClick ?: fallback
}

private fun resolveRightAction(
    baseAction: TopBarActionSpec?,
    chrome: PageChromeContribution,
    onOpenChromeMenu: () -> Unit,
): TopBarActionSpec? {
    return when {
        chrome.rightAction != null -> chrome.rightAction
        chrome.menuItems.isNotEmpty() -> baseAction?.copy(onClick = onOpenChromeMenu)
            ?: TopBarActionSpec(
                icon = Icons.Default.MoreHoriz,
                onClick = onOpenChromeMenu,
                contentDescription = "More Button",
            )

        else -> baseAction
    }
}

@Composable
private fun ActionBarVectorIcon(
    imageVector: ImageVector,
    contentDescription: String?,
    tint: Color,
    size: Dp = 20.dp,
) {
    Image(
        painter = rememberVectorPainter(imageVector),
        contentDescription = contentDescription,
        modifier = Modifier.size(size),
        colorFilter = ColorFilter.tint(tint),
    )
}
