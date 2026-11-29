package com.niki914.zafiro.app.ui.drawer

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.niki914.zafiro.app.R
import com.niki914.zafiro.app.conversation.ConversationSummary
import com.niki914.zafiro.app.ui.nav.BrowserWorkbenchPage
import com.niki914.zafiro.app.ui.nav.ConversationHistoryPage
import com.niki914.zafiro.app.ui.nav.ProjectWorkbenchPage
import com.niki914.zafiro.app.ui.nav.SettingsHomePage
import com.niki914.zafiro.app.ui.nav.ZafiroPage

class DrawerController(private val openDrawer: () -> Unit) {
    fun open() = openDrawer()
}

val LocalDrawerController = staticCompositionLocalOf<DrawerController?> { null }

@Composable
internal fun NavigationSidebar(
    selectedPage: ZafiroPage,
    activeConversationId: String?,
    recent: List<ConversationSummary>,
    browserPending: Boolean,
    onNewConversation: () -> Unit,
    onSelectConversation: (String) -> Unit,
    onOpenPage: (ZafiroPage) -> Unit,
    modifier: Modifier = Modifier,
    onDismiss: (() -> Unit)? = null,
) {
    val colors = MaterialTheme.colorScheme
    Surface(modifier.fillMaxHeight(), color = colors.surface) {
        Column(
            Modifier.windowInsetsPadding(WindowInsets.safeDrawing).padding(horizontal = 12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Row(Modifier.fillMaxWidth().heightIn(min = 52.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    stringResource(R.string.ui_drawer_title),
                    Modifier.weight(1f).padding(start = 8.dp),
                    style = MaterialTheme.typography.titleMedium,
                )
                onDismiss?.let { dismiss ->
                    IconButton(onClick = dismiss) {
                        Icon(Icons.Default.Close, stringResource(R.string.ui_drawer_close))
                    }
                }
            }
            Button(onClick = onNewConversation, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.ui_drawer_new_conversation))
            }
            LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                item {
                    Text(
                        text = stringResource(R.string.ui_drawer_recent),
                        modifier = Modifier.padding(start = 10.dp, top = 12.dp, bottom = 4.dp),
                        color = colors.onSurfaceVariant,
                        style = MaterialTheme.typography.labelMedium,
                    )
                }
                if (recent.isEmpty()) item {
                    Text(
                        stringResource(R.string.ui_drawer_recent_empty),
                        Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                        color = colors.onSurfaceVariant,
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
                items(recent, key = { it.id }) { conversation ->
                    SidebarRow(
                        label = conversation.title.ifBlank { stringResource(R.string.ui_drawer_untitled) },
                        selected = conversation.id == activeConversationId,
                        onClick = { onSelectConversation(conversation.id) },
                    )
                }
                item {
                    SidebarRow(
                        stringResource(R.string.ui_drawer_history), Icons.Default.History,
                        selected = selectedPage == ConversationHistoryPage,
                    ) { onOpenPage(ConversationHistoryPage) }
                }
                item {
                    HorizontalDivider(Modifier.padding(vertical = 4.dp), color = colors.outlineVariant)
                    SidebarRow(
                        stringResource(R.string.project_title), Icons.Default.Folder,
                        selected = selectedPage == ProjectWorkbenchPage,
                    ) { onOpenPage(ProjectWorkbenchPage) }
                    SidebarRow(
                        stringResource(if (browserPending) R.string.ui_drawer_browser_pending else R.string.browser_title),
                        Icons.Default.Language, selected = selectedPage == BrowserWorkbenchPage,
                        unread = browserPending,
                    ) { onOpenPage(BrowserWorkbenchPage) }
                }
            }
            HorizontalDivider(color = colors.outlineVariant)
            SidebarRow(
                stringResource(R.string.ui_drawer_settings), Icons.Default.Settings,
                selected = selectedPage == SettingsHomePage,
            ) { onOpenPage(SettingsHomePage) }
        }
    }
}

@Composable
private fun SidebarRow(
    label: String,
    icon: ImageVector? = null,
    selected: Boolean,
    unread: Boolean = false,
    onClick: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Row(
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(if (selected) colors.secondaryContainer else Color.Transparent)
            .selectable(selected = selected, onClick = onClick, role = Role.Tab)
            .padding(horizontal = 10.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        icon?.let { Icon(it, contentDescription = null, modifier = Modifier.size(18.dp)) }
        Text(
            label, Modifier.weight(1f),
            style = if (selected) MaterialTheme.typography.titleSmall else MaterialTheme.typography.bodyMedium,
            color = colors.onSurface, maxLines = 2, overflow = TextOverflow.Ellipsis,
        )
        if (unread) Box(Modifier.size(6.dp).background(colors.primary, RoundedCornerShape(50)))
    }
}
