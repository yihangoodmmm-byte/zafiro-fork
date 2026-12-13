package com.niki914.zafiro.app.ui.content

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import com.niki914.uikit.infra.ReportTitleBarCollapsed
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
    selecting: Boolean,
    selectedIds: Set<String>,
    onConversationClick: (String) -> Unit,
    onConversationToggleSelection: (String) -> Unit,
    onConversationLongClick: (ConversationSummary) -> Unit,
    onOpenSearch: () -> Unit,
    modifier: Modifier = Modifier,
    onOpenTrash: (() -> Unit)? = null,
) {
    val sections = remember(conversations, pinnedConversations) {
        groupByTimeline(conversations, pinnedConversations)
    }
    var collapsedBuckets by rememberSaveable { mutableStateOf(emptyList<String>()) }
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
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Row(
                            Modifier.weight(1f).clip(G2CardShape(18.dp))
                                .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                                .clickable(role = Role.Button, onClick = onOpenSearch)
                                .heightIn(min = 48.dp).padding(horizontal = 14.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(Icons.Default.Search, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(
                                stringResource(R.string.ui_history_search_hint),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        if (onOpenTrash != null) {
                            IconButton(onClick = onOpenTrash) {
                                Icon(Icons.Default.Delete, stringResource(R.string.ui_history_trash_title))
                            }
                        }
                    }
                }
            }
            sections.forEach { section ->
                val bucket = section.bucket.name
                val expanded = bucket !in collapsedBuckets
                item(key = "section_$bucket", contentType = "timeline_section") {
                    TimelineSectionHeader(
                        title = stringResource(section.bucket.labelRes()) + " · " + section.conversations.size,
                        leadingIcon = if (section.bucket == TimelineBucket.Pinned) Icons.Default.PushPin else null,
                        isExpanded = expanded,
                        onToggle = {
                            collapsedBuckets = if (expanded) collapsedBuckets + bucket else collapsedBuckets - bucket
                        },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                // 会话逐行惰性组合，长时间桶不会在滚入视口时一次性生成全部内容。
                if (expanded) {
                    items(section.conversations, key = { "chat_${it.rootId}" }, contentType = { "conversation" }) { row ->
                        ConversationHistoryItem(
                            conversation = row,
                            active = activeConversationId != null && activeConversationId in row.versionIds,
                            selecting = selecting,
                            currentTimeMillis = currentTimeMillis,
                            selected = row.rootId in selectedIds,
                            runState = runStates[row.id] ?: ConversationRunState.Idle,
                            onClick = {
                                if (selecting) onConversationToggleSelection(row.rootId) else onConversationClick(row.id)
                            },
                            onLongClick = {
                                if (selecting) onConversationToggleSelection(row.rootId) else onConversationLongClick(row)
                            },
                            modifier = Modifier.animateItem(),
                        )
                    }
                }
            }
        }
    }
}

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
    val titleColor = MaterialTheme.colorScheme.onSurfaceVariant
    val status = stringResource(if (isExpanded) R.string.read_expanded else R.string.read_collapsed)
    Row(
        modifier = modifier
            .clip(G2CardShape(14.dp))
            .semantics { stateDescription = status }
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onToggle,
            )
            .heightIn(min = 48.dp).padding(horizontal = 6.dp, vertical = 8.dp),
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
