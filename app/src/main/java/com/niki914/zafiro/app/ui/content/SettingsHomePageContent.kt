package com.niki914.zafiro.app.ui.content

import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.niki914.uikit.base.BaseTheme
import com.niki914.uikit.infra.ProvideLiquidScreenContentForPreview
import com.niki914.uikit.infra.component.settings.SettingsPageSpec
import com.niki914.uikit.infra.component.settings.SettingsRowAction
import com.niki914.uikit.infra.component.settings.SettingsRowSpec
import com.niki914.uikit.infra.component.settings.SettingsSectionLayout
import com.niki914.uikit.infra.component.settings.SettingsSectionSpec
import com.niki914.uikit.infra.component.settings.SettingsSpecPageContent
import com.niki914.uikit.infra.nav.pageViewModel
import com.niki914.zafiro.app.ui.model.SettingsSectionUiState
import com.niki914.zafiro.app.ui.model.SettingsViewModel
import com.niki914.zafiro.app.ui.model.buildSettingsUiState
import com.niki914.zafiro.app.ui.nav.ZafiroSettingsGroup

@Composable
fun SettingsHomePageContent(
    advanced: Boolean = false,
    onOpenGroup: (ZafiroSettingsGroup) -> Unit,
) {
    val viewModel = pageViewModel<SettingsViewModel>()
    val uiState by viewModel.uiStateFlow.collectAsState()

    SettingsHomePageContentBody(
        sections = if (advanced) uiState.advancedSections else uiState.sections,
        onOpenGroup = onOpenGroup,
    )
}

@Composable
private fun SettingsHomePageContentBody(
    sections: List<SettingsSectionUiState>,
    onOpenGroup: (ZafiroSettingsGroup) -> Unit,
) {
    val groupsById = remember(sections) { sections.flatMap { it.groups }.associateBy { it.name } }

    SettingsSpecPageContent(
        spec = settingsHomePageSpec(sections),
        onAction = { action ->
            when (action) {
                is SettingsRowAction.Navigate -> groupsById[action.id]?.let(onOpenGroup)
                else -> Unit
            }
        },
    )
}

@Composable
private fun settingsHomePageSpec(
    sections: List<SettingsSectionUiState>,
): SettingsPageSpec {
    return SettingsPageSpec(
        sections = sections.map { section ->
            SettingsSectionSpec(
                title = stringResource(section.titleRes),
                layout = SettingsSectionLayout.GroupedCard,
                rows = section.groups.map { group ->
                    SettingsRowSpec.Navigation(
                        id = group.name,
                        title = stringResource(group.titleRes),
                        summary = group.summaryRes?.let { stringResource(it) },
                    )
                },
            )
        },
    )
}

@Preview(name = "Settings Home", showBackground = true, widthDp = 420, heightDp = 900)
@Composable
private fun SettingsHomePageContentPreview() {
    BaseTheme(darkTheme = false) {
        Surface {
            ProvideLiquidScreenContentForPreview(topPadding = 0.dp) {
                SettingsHomePageContentBody(
                    sections = buildSettingsUiState().sections,
                    onOpenGroup = {},
                )
            }
        }
    }
}
