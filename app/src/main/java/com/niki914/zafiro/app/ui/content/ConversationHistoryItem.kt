package com.niki914.zafiro.app.ui.content

import android.text.format.DateUtils
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.CallSplit
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.outlined.RadioButtonUnchecked
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.niki914.uikit.infra.component.SettingsItemSurface
import com.niki914.uikit.infra.shape.G2CardShape
import com.niki914.zafiro.app.R
import com.niki914.zafiro.app.conversation.ConversationFormatter
import com.niki914.zafiro.app.conversation.ConversationOriginKind
import com.niki914.zafiro.app.conversation.ConversationSummary
import com.niki914.zafiro.app.ui.model.conversation.ConversationRunState
import com.niki914.zafiro.app.ui.model.conversation.conversationLibrary
import com.niki914.zafiro.repo.PinnedConversation
import java.util.Calendar

@Composable
internal fun ConversationHistoryItem(
    conversation: ConversationSummary,
    active: Boolean,
    selecting: Boolean,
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
    val originIcon = parsedTitle.originKind?.let(::originKindToIcon)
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

    val colors = MaterialTheme.colorScheme
    val status = when (runState) {
        ConversationRunState.WaitingApproval -> stringResource(R.string.library_approval)
        ConversationRunState.Running -> stringResource(R.string.ui_tool_status_running)
        ConversationRunState.UnreadCompleted -> stringResource(R.string.ui_history_search_unread)
        ConversationRunState.Idle -> null
    }
    val versionLabel = if (conversation.versionIds.size > 1) {
        stringResource(R.string.library_versions, conversation.versionIds.size)
    } else null
    val activeLabel = if (active) stringResource(R.string.library_current) else null
    val subtitle = listOfNotNull(activeLabel, status, versionLabel, relativeTime.takeIf { it.isNotBlank() })
        .joinToString(" · ")
    val cardShape = remember { G2CardShape(20.dp) }
    val selectionLabel = stringResource(if (selected) R.string.library_selected else R.string.library_not_selected)
    Row(
        modifier = modifier.fillMaxWidth().clip(cardShape)
            .background(when {
                selected -> colors.primaryContainer.copy(alpha = 0.6f)
                active -> colors.surfaceContainerHigh
                else -> colors.surface
            }),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SettingsItemSurface(
            onClick = onClick,
            onLongClick = onLongClick,
            shape = cardShape,
            highlightPulseKey = transitionPulseKey,
            highlightPulseDurationMillis = 500,
            minHeight = 60.dp,
            contentPadding = PaddingValues(start = 12.dp, end = 4.dp, top = 10.dp, bottom = 10.dp),
            modifier = Modifier.weight(1f).semantics {
                if (selecting) stateDescription = selectionLabel
            },
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (selecting) {
                    Icon(
                        if (selected) Icons.Default.CheckCircle else Icons.Outlined.RadioButtonUnchecked,
                        contentDescription = null,
                        tint = if (selected) colors.primary else colors.onSurfaceVariant,
                        modifier = Modifier.size(22.dp),
                    )
                }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        if (runState == ConversationRunState.Running) {
                            CircularProgressIndicator(Modifier.size(14.dp), strokeWidth = 1.5.dp)
                        }
                        if (originIcon != null) Icon(originIcon, null, Modifier.size(15.dp), tint = colors.onSurfaceVariant)
                        Text(
                            text = displayTitle,
                            style = MaterialTheme.typography.bodyLarge,
                            fontWeight = if (active || status != null) FontWeight.SemiBold else FontWeight.Medium,
                            color = colors.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    if (conversation.lastMessagePreview.isNotBlank()) {
                        Text(
                            text = conversation.lastMessagePreview,
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    if (subtitle.isNotBlank()) {
                        Text(
                            text = subtitle,
                            style = MaterialTheme.typography.labelSmall,
                            color = if (active || status != null) colors.primary else colors.onSurfaceVariant,
                        )
                    }
                }
            }
        }
        if (!selecting) {
            IconButton(onClick = onLongClick, modifier = Modifier.size(48.dp)) {
                Icon(
                    Icons.Default.MoreHoriz,
                    stringResource(R.string.library_options, displayTitle),
                    tint = colors.onSurfaceVariant,
                )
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
    val library = conversationLibrary(conversations, pinnedConversations)
    val timeSections = library.recent
        .groupBy { bucketOf(it.updatedAt, now) }
        .let { byBucket ->
            TimelineBucket.entries.mapNotNull { bucket ->
                byBucket[bucket]?.let { TimelineSection(bucket, it) }
            }
        }
    return buildList {
        if (library.pinned.isNotEmpty()) add(TimelineSection(TimelineBucket.Pinned, library.pinned))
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
