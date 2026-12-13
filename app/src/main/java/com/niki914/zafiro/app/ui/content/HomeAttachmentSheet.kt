package com.niki914.zafiro.app.ui.content

import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.niki914.uikit.infra.component.OptionRow
import com.niki914.uikit.infra.component.OptionSheet
import com.niki914.zafiro.app.R

@Composable
internal fun HomeAttachmentSheet(
    visible: Boolean,
    onDismissRequest: () -> Unit,
    onPhotosClick: () -> Unit,
    onCameraClick: () -> Unit,
    onFileClick: () -> Unit,
    enabled: Boolean,
) {
    OptionSheet(
        visible = visible,
        onDismissRequest = onDismissRequest,
        title = stringResource(R.string.message_attach_title),
        bodyModifier = Modifier.verticalScroll(rememberScrollState()),
        header = {
            Text(stringResource(R.string.message_attach_hint), Modifier.padding(horizontal = 24.dp, vertical = 6.dp),
                style = MaterialTheme.typography.bodySmall)
        },
    ) { dismissThen ->
        OptionRow(
            title = stringResource(R.string.ui_home_attach_photos),
            enabled = enabled,
            leadingContent = { Icon(Icons.Default.Image, contentDescription = null) },
            onClick = {
                dismissThen { onPhotosClick() }
            },
        )
        OptionRow(
            title = stringResource(R.string.ui_home_attach_camera),
            enabled = enabled,
            leadingContent = { Icon(Icons.Default.PhotoCamera, contentDescription = null) },
            onClick = {
                dismissThen { onCameraClick() }
            },
        )
        OptionRow(
            title = stringResource(R.string.ui_home_attach_file),
            enabled = enabled,
            leadingContent = { Icon(Icons.Default.Description, contentDescription = null) },
            onClick = {
                dismissThen { onFileClick() }
            },
        )
    }
}
