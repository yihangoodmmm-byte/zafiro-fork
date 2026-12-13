package com.niki914.zafiro.app.ui.model

import androidx.annotation.StringRes
import com.niki914.uikit.base.ComposeMVIViewModel
import com.niki914.zafiro.app.R
import com.niki914.zafiro.app.ui.nav.ZafiroSettingsGroup

data class SettingsSectionUiState(
    @StringRes val titleRes: Int,
    val groups: List<ZafiroSettingsGroup>,
)

data class SettingsUiState(
    val sections: List<SettingsSectionUiState>,
    val advancedSections: List<SettingsSectionUiState>,
)

sealed interface SettingsIntent

sealed interface SettingsEffect

class SettingsViewModel : ComposeMVIViewModel<SettingsIntent, SettingsUiState, SettingsEffect>() {
    override fun initUiState(): SettingsUiState = buildSettingsUiState()

    override suspend fun handleIntent(intent: SettingsIntent) = Unit
}

internal fun buildSettingsUiState(): SettingsUiState = SettingsUiState(
    sections = listOf(
        SettingsSectionUiState(
            R.string.batch07_everyday,
            listOf(ZafiroSettingsGroup.ModelConfig, ZafiroSettingsGroup.Theme, ZafiroSettingsGroup.GeneralSettings),
        ),
        SettingsSectionUiState(
            R.string.ui_settings_section_app,
            listOf(ZafiroSettingsGroup.Storage, ZafiroSettingsGroup.Advanced, ZafiroSettingsGroup.About),
        ),
    ),
    advancedSections = listOf(
        SettingsSectionUiState(
            R.string.batch07_agent_behavior,
            listOf(ZafiroSettingsGroup.Memory, ZafiroSettingsGroup.RuntimeControl),
        ),
        SettingsSectionUiState(
            R.string.ui_settings_section_ability,
            listOf(
                ZafiroSettingsGroup.Tools, ZafiroSettingsGroup.Skills, ZafiroSettingsGroup.Actions,
                ZafiroSettingsGroup.Mcp, ZafiroSettingsGroup.McpService,
            ),
        ),
        SettingsSectionUiState(
            R.string.ui_settings_section_rules,
            listOf(ZafiroSettingsGroup.ExecutionRules, ZafiroSettingsGroup.Takeover),
        ),
    ),
)
