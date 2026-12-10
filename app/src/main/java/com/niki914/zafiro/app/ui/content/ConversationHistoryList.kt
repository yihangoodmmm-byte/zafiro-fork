package com.niki914.zafiro.app.ui.content

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.niki914.uikit.infra.ReportTitleBarCollapsed
import com.niki914.uikit.infra.component.OptionRow
import com.niki914.uikit.infra.component.SettingsItemSurface
import com.niki914.uikit.infra.liquidScreenBottomPadding
import com.niki914.uikit.infra.liquidScreenTopPadding
import com.niki914.uikit.infra.scrollbar.LiquidScrollableContainer
import com.niki914.uikit.infra.scrollbar.rememberLazyListStateAdapter
import com.niki914.uikit.infra.scrollbar.rememberLiquidOverscrollController
import com.niki914.uikit.infra.shape.G2CardShape
import com.niki914.zafiro.app.R
import com.niki914.zafiro.app.conversation.ConversationSummary
import com.niki914.zafiro.app.ui.model.conversation.ConversationRunState
import com.niki914.zafiro.repo.PinnedConversation
import kotlinx.coroutines.delay

@Composable
internal fun ConversationHistoryListContent(
    conversations: List<ConversationSummary>,
    pinnedConversations: List<PinnedConversation>,
    runStates: Map<String, ConversationRunState>,
    activeConversationId: String?,
    deleteErrorMessage: String?,
    selecting: Boolean,
    selectedIds: Set<String>,
    onConversationClick: (String) -> Unit,
    onConversationToggleSelection: (String) -> Unit,
    onConversationLongClick: (ConversationSummary) -> Unit,
    onOpenSearch: () -> Unit,
    modifier: Modifier = Modifier,
    onOpenTrash: (() -> Unit)? = null,
) {
    val deleteErrorPrefix = deleteErrorMessage?.let {
        stringResource(R.string.ui_conversation_history_delete_error, it)
    }
    val sections = remember(conversations, pinnedConversations) {
        groupByTimeline(conversations, pinnedConversations)
    }
    val pinnedIds = remember(pinnedConversations) {
        pinnedConversations.map { it.id }.toSet()
    }
    var collapsedBuckets by rememberSaveable { mutableStateOf(emptySet<TimelineBucket>()) }
    var initialPulseConsumed by rememberSaveable { mutableStateOf(false) }
    val initialPulsedId = remember {
        if (!initialPulseConsumed) {
            initialPulseConsumed = true
            activeConversationId
        } else {
            null
        }
    }

    val listState = rememberLazyListState()
    val overscrollController = rememberLiquidOverscrollController()
    val scrollbarState = rememberLazyListStateAdapter(listState, overscrollController)

    // 折叠信号取自列表自身的整数位置与刚体平移量：壳层累加量是手势增量之和，与真实位置有亚像素
    // 差，而本页阈值为 0.dp，半像素正残差就会让背景板永久不透明；当列表项较少发生向上超滚时，
    // 内容推入顶栏区，顶栏也需变实体遮挡，复原后随位移归零恢复透明。
    ReportTitleBarCollapsed {
        listState.firstVisibleItemIndex > 0 ||
            listState.firstVisibleItemScrollOffset > 0 ||
            overscrollController.overscrollOffset.value < 0f
    }

    // 时间基准定时刷新：每 15 秒更新一次当前时间戳，驱动相对时间自然步进
    var currentTimeMillis by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(15_000L)
            currentTimeMillis = System.currentTimeMillis()
        }
    }

    LiquidScrollableContainer(
        state = scrollbarState,
        overscrollController = overscrollController,
        topClearance = liquidScreenTopPadding(24.dp),
        bottomClearance = liquidScreenBottomPadding(),
        modifier = modifier.fillMaxSize(),
    ) {
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = 16.dp,
                top = liquidScreenTopPadding(24.dp),
                end = 16.dp,
                bottom = liquidScreenBottomPadding(),
            ),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            if (!selecting) {
                item(key = "conversation_search") {
                    OptionRow(
                        title = stringResource(R.string.ui_history_search_title),
                        leadingContent = { Icon(Icons.Default.Search, contentDescription = null) },
                        onClick = onOpenSearch,
                    )
                }
                if (onOpenTrash != null) {
                    item(key = "conversation_trash") {
                        OptionRow(
                            title = stringResource(R.string.ui_history_trash_title),
                            leadingContent = { Icon(Icons.Default.Delete, contentDescription = null) },
                            onClick = onOpenTrash,
                        )
                    }
                }
            }
            sections.forEach { section ->
            val expanded = section.bucket !in collapsedBuckets
            // 一个 section = 一个 item：header 与它的行同住一个 item，折叠时靠 item
            // 自身的高度动画把下方 section 平滑拉上来（布局推挤，不是各行各自补间，故不会互相穿透）。
            item(key = "section_${section.bucket}", contentType = "timeline_section") {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    TimelineSectionHeader(
                        title = stringResource(section.bucket.labelRes()),
                        leadingIcon = if (section.bucket == TimelineBucket.Pinned) {
                            Icons.Default.PushPin
                        } else {
                            null
                        },
                        isExpanded = expanded,
                        onToggle = {
                            collapsedBuckets = if (section.bucket in collapsedBuckets) {
                                collapsedBuckets - section.bucket
                            } else {
                                collapsedBuckets + section.bucket
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    AnimatedVisibility(
                        visible = expanded,
                        enter = expandVertically(),
                        exit = shrinkVertically(),
                    ) {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            section.conversations.forEach { conversation ->
                                key(conversation.id) {
                                    ConversationHistoryItem(
                                        conversation = conversation,
                                        isPinned = conversation.id in pinnedIds,
                                        inPinnedSection = section.bucket == TimelineBucket.Pinned,
                                        initialPulsed = conversation.id == initialPulsedId,
                                        currentTimeMillis = currentTimeMillis,
                                        selected = conversation.id in selectedIds,
                                        runState = runStates[conversation.id]
                                            ?: ConversationRunState.Idle,
                                        onClick = {
                                            if (selecting) {
                                                onConversationToggleSelection(conversation.id)
                                            } else {
                                                onConversationClick(conversation.id)
                                            }
                                        },
                                        onLongClick = {
                                            if (selecting) {
                                                onConversationToggleSelection(conversation.id)
                                            } else {
                                                onConversationLongClick(conversation)
                                            }
                                        },
                                        modifier = Modifier.fillMaxWidth(),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        if (deleteErrorPrefix != null) {
            item {
                ConversationHistoryInlineErrorText(error = deleteErrorPrefix)
            }
        }
    }
}
}

/**
 * 紧凑型会话行：
 * - 常态无卡片容器底色，文字直接呈现在背景上；
 * - 从主页面进入对话列表时，同一个会话短暂高亮（highlightPulseKey 触发 500ms 脉冲渐变）；
 * - 按下/长按时采用设置页同款 SettingsItemSurface 平滑渐变卡片圆角背景（G2CardShape(20.dp)）；
 * - 移除右侧 chevron，标题单行加宽；
 * - 标题右侧展示派生图标（Regenerate / Fork / Rewind）+ 相对更新时间，图标与时间浑然一体（同色、居右）；
 * - 置顶段里的行：独占容器底色 + 右上角只留时间（隐去图钉与派生前缀图标）；
 *   同一会话在时间桶里仍走普通样式，另用一个图钉标识它是置顶项。
 * - 预览单行截断，填满可用宽度，字体适度调小；
 * - 自动剥除重复的派生前缀。
 */
/** 时间线 section header（轻量文本行）：labelLarge 淡色标题 + 右 chevron，整行可点 toggle。 */
@Composable
private fun TimelineSectionHeader(
    title: String,
    isExpanded: Boolean,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier,
    leadingIcon: ImageVector? = null,
) {
    val chevronRotation by animateFloatAsState(
        targetValue = if (isExpanded) 90f else 0f,
        animationSpec = spring(dampingRatio = 0.8f, stiffness = Spring.StiffnessMedium),
        label = "timelineChevron",
    )
    val titleColor = MaterialTheme.colorScheme.primary
    Row(
        modifier = modifier
            .clip(G2CardShape(14.dp))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onToggle,
            )
            .padding(horizontal = 4.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (leadingIcon != null) {
            Icon(
                imageVector = leadingIcon,
                contentDescription = null,
                tint = titleColor,
                modifier = Modifier
                    .padding(end = 6.dp)
                    .size(16.dp),
            )
        }
        Text(
            text = title,
            style = MaterialTheme.typography.labelLarge,
            color = titleColor,
            modifier = Modifier.weight(1f),
        )
        Icon(
            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
            contentDescription = null,
            tint = titleColor.copy(alpha = 0.6f),
            modifier = Modifier
                .size(18.dp)
                .graphicsLayer { rotationZ = chevronRotation },
        )
    }
}

@Composable
private fun ConversationHistoryInlineErrorText(
    error: String,
) {
    Text(
        text = error,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.error,
        textAlign = TextAlign.Start,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp),
    )
}
