package com.niki914.zafiro.app.ui.content

import android.text.format.DateUtils
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.CallSplit
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.niki914.uikit.infra.component.SettingsItemSurface
import com.niki914.uikit.infra.shape.G2CardShape
import com.niki914.zafiro.app.R
import com.niki914.zafiro.app.conversation.ConversationFormatter
import com.niki914.zafiro.app.conversation.ConversationOriginKind
import com.niki914.zafiro.app.conversation.ConversationSummary
import com.niki914.zafiro.app.ui.model.conversation.ConversationRunState
import com.niki914.zafiro.repo.PinnedConversation
import java.util.Calendar

@Composable
internal fun ConversationHistoryItem(
    conversation: ConversationSummary,
    isPinned: Boolean,
    inPinnedSection: Boolean,
    initialPulsed: Boolean,
    currentTimeMillis: Long,
    selected: Boolean,
    runState: ConversationRunState,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val untitledConversation = stringResource(R.string.ui_conversation_history_untitled)
    val parsedTitle = remember(conversation.title) {
        ConversationFormatter.parseDisplayTitle(conversation.title)
    }
    val displayTitle = parsedTitle.cleanTitle.ifBlank { untitledConversation }
    // 置顶段独占样式：高亮底色 + 隐去派生前缀图标，右上角只留时间；
    // 时间桶里的同一会话照旧普通样式，另用图钉标识它是置顶项。
    // 派生前缀图标只服务 Fork / Rewind：重新生成由分支翻页器表达，不是图标。
    val originKind = parsedTitle.originKind
        ?.takeIf { it != ConversationOriginKind.Regenerate }
    val originIcon =
        if (inPinnedSection) null else originKind?.let { originKindToIcon(it) }
    val showPinBadge = isPinned && !inPinnedSection
    val relativeTime = formatRelativeTime(conversation.updatedAt, currentTimeMillis)

    var previousRunState by remember { mutableStateOf(runState) }
    var transitionPulseKey by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(runState) {
        val justTransitioned = previousRunState != runState &&
                (runState == ConversationRunState.UnreadCompleted || runState == ConversationRunState.WaitingApproval)
        if (justTransitioned) {
            transitionPulseKey = "transition_${conversation.id}_${System.currentTimeMillis()}"
        }
        previousRunState = runState
    }

    val pulseKey = remember(initialPulsed, transitionPulseKey) {
        transitionPulseKey ?: if (initialPulsed) "initial_${conversation.id}" else null
    }

    val cardShape = remember { G2CardShape(20.dp) }
    // 选中态 = 描边 + 0.98 微缩，与 bukit 的 item 多选同构；置顶段的底色不动，靠描边区分选中。
    val selectionProgress by animateFloatAsState(
        targetValue = if (selected) 1f else 0f,
        animationSpec = tween(durationMillis = 250),
        label = "conversationItemSelection",
    )
    val selectionScale by animateFloatAsState(
        targetValue = if (selected) 0.98f else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessLow,
        ),
        label = "conversationItemSelectionScale",
        visibilityThreshold = 0.0001f,
    )
    val pinnedBackground = if (inPinnedSection) {
        Modifier.background(MaterialTheme.colorScheme.secondaryContainer, cardShape)
    } else {
        Modifier
    }
    val selectionBorder = if (selectionProgress > 0f) {
        Modifier.border(
            width = 2.dp * selectionProgress,
            color = MaterialTheme.colorScheme.primary,
            shape = cardShape,
        )
    } else {
        Modifier
    }

    // 描边与底色都画在行外层：SettingsItemSurface 内部自带按压底色，边框放在它外层才不会被盖。
    Box(
        modifier = modifier
            .fillMaxWidth()
            .graphicsLayer {
                scaleX = selectionScale
                scaleY = selectionScale
            }
            .clip(cardShape)
            .then(pinnedBackground)
            .then(selectionBorder),
    ) {
        SettingsItemSurface(
            onClick = onClick,
            onLongClick = onLongClick,
            shape = cardShape,
            highlightPulseKey = pulseKey,
            highlightPulseDurationMillis = 500,
            minHeight = 0.dp,
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = displayTitle,
                        style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    val timeColor = MaterialTheme.colorScheme.tertiary
                    val showRunIndicator = runState != ConversationRunState.Idle
                    if (showRunIndicator || originIcon != null || showPinBadge || relativeTime.isNotBlank()) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(start = 8.dp),
                        ) {
                            if (runState == ConversationRunState.Running) {
                                CircularProgressIndicator(
                                    modifier = Modifier
                                        .padding(end = 4.dp)
                                        .size(11.dp),
                                    strokeWidth = 1.2.dp,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                            } else if (runState == ConversationRunState.WaitingApproval || runState == ConversationRunState.UnreadCompleted) {
                                Icon(
                                    imageVector = Icons.Rounded.Notifications,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier
                                        .padding(end = 4.dp)
                                        .size(13.dp),
                                )
                            }
                            if (originIcon != null) {
                                Icon(
                                    imageVector = originIcon,
                                    contentDescription = null,
                                    tint = timeColor,
                                    modifier = Modifier
                                        .padding(end = 4.dp)
                                        .size(13.dp),
                                )
                            }
                            // 时间桶里的置顶标识：与派生前缀图标、时间同色同大小
                            if (showPinBadge) {
                                Icon(
                                    imageVector = Icons.Default.PushPin,
                                    contentDescription = null,
                                    tint = timeColor,
                                    modifier = Modifier
                                        .padding(end = 4.dp)
                                        .size(13.dp),
                                )
                            }
                            if (relativeTime.isNotBlank()) {
                                Text(
                                    text = relativeTime,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = timeColor,
                                    maxLines = 1,
                                )
                            }
                        }
                    }
                }

                if (conversation.lastMessagePreview.isNotBlank()) {
                    Text(
                        text = conversation.lastMessagePreview,
                        style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.5.sp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }
    }
}

private fun originKindToIcon(kind: ConversationOriginKind): ImageVector = when (kind) {
    // 重新生成与 Fork 共用同一图标（前缀里剥出的 Regenerate 也走这里）
    ConversationOriginKind.Regenerate,
    ConversationOriginKind.Fork,
    -> Icons.AutoMirrored.Filled.CallSplit

    ConversationOriginKind.Rewind -> Icons.AutoMirrored.Filled.Undo
}

/** 相对时间格式化（刚刚 / X分钟前 / X小时前 / 昨天 / 日期）。 */
@Composable
private fun formatRelativeTime(
    updatedAt: Long,
    nowMillis: Long,
): String {
    if (updatedAt <= 0L) return ""
    val diff = (nowMillis - updatedAt).coerceAtLeast(0L)
    val now = Calendar.getInstance().apply { timeInMillis = nowMillis }
    val time = Calendar.getInstance().apply { timeInMillis = updatedAt }

    return when {
        diff < 60_000L -> stringResource(R.string.ui_time_just_now)
        diff < 3_600_000L -> stringResource(
            R.string.ui_time_minutes_ago,
            (diff / 60_000L).coerceAtLeast(1)
        )

        sameDay(time, now) -> stringResource(
            R.string.ui_time_hours_ago,
            (diff / 3_600_000L).coerceAtLeast(1)
        )

        isYesterday(time, now) -> stringResource(R.string.ui_time_yesterday)
        time.get(Calendar.YEAR) == now.get(Calendar.YEAR) -> {
            DateUtils.formatDateTime(
                LocalContext.current,
                updatedAt,
                DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_NO_YEAR,
            )
        }

        else -> {
            DateUtils.formatDateTime(
                LocalContext.current,
                updatedAt,
                DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_SHOW_YEAR,
            )
        }
    }
}

private fun isYesterday(time: Calendar, now: Calendar): Boolean {
    val yesterday = (now.clone() as Calendar).apply {
        add(Calendar.DAY_OF_YEAR, -1)
    }
    return sameDay(time, yesterday)
}

// ── 时间线分桶 ────────────────────────────────────────────────────────────

enum class TimelineBucket { Pinned, Today, ThisWeek, ThisMonth, Older }

internal fun TimelineBucket.labelRes(): Int = when (this) {
    TimelineBucket.Pinned -> R.string.ui_conversation_history_pinned_section
    TimelineBucket.Today -> R.string.ui_conversation_history_today
    TimelineBucket.ThisWeek -> R.string.ui_conversation_history_this_week
    TimelineBucket.ThisMonth -> R.string.ui_conversation_history_this_month
    TimelineBucket.Older -> R.string.ui_conversation_history_older
}

internal data class TimelineSection(
    val bucket: TimelineBucket,
    val conversations: List<ConversationSummary>,
)

internal fun groupByTimeline(
    conversations: List<ConversationSummary>,
    pinnedConversations: List<PinnedConversation>,
): List<TimelineSection> {
    if (conversations.isEmpty()) return emptyList()
    val now = Calendar.getInstance()
    // 置顶段：按 max(置顶时刻, 最后交互时刻) 倒序 —— 越晚置顶、或置顶后又有新消息的越靠前。
    val pinnedAtById = pinnedConversations.associate { it.id to it.pinnedAt }
    val pinned = conversations
        .mapNotNull { conversation ->
            pinnedAtById[conversation.id]?.let { pinnedAt ->
                conversation to maxOf(pinnedAt, conversation.updatedAt)
            }
        }
        .sortedByDescending { it.second }
        .map { it.first }
    val timeSections = conversations
        .groupBy { bucketOf(it.updatedAt, now) }
        .let { byBucket ->
            TimelineBucket.entries.mapNotNull { bucket ->
                byBucket[bucket]?.let { TimelineSection(bucket, it) }
            }
        }
    return buildList {
        add(TimelineSection(TimelineBucket.Pinned, pinned))
        addAll(timeSections)
    }
}

private fun bucketOf(updatedAt: Long, now: Calendar): TimelineBucket {
    if (updatedAt <= 0L) return TimelineBucket.Older
    val time = Calendar.getInstance().apply { timeInMillis = updatedAt }
    return when {
        sameDay(time, now) -> TimelineBucket.Today
        withinThisWeek(time, now) -> TimelineBucket.ThisWeek
        sameMonth(time, now) -> TimelineBucket.ThisMonth
        else -> TimelineBucket.Older
    }
}

private fun sameDay(a: Calendar, b: Calendar): Boolean =
    a.get(Calendar.YEAR) == b.get(Calendar.YEAR) &&
            a.get(Calendar.DAY_OF_YEAR) == b.get(Calendar.DAY_OF_YEAR)

private fun sameMonth(a: Calendar, b: Calendar): Boolean =
    a.get(Calendar.YEAR) == b.get(Calendar.YEAR) &&
            a.get(Calendar.MONTH) == b.get(Calendar.MONTH)

private fun withinThisWeek(time: Calendar, now: Calendar): Boolean {
    val weekStart = (now.clone() as Calendar).apply {
        set(Calendar.HOUR_OF_DAY, 0)
        set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
        add(Calendar.DAY_OF_YEAR, -((get(Calendar.DAY_OF_WEEK) + 5) % 7))
    }
    return time.timeInMillis >= weekStart.timeInMillis
}
