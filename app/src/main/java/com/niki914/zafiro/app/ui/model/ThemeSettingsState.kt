package com.niki914.zafiro.app.ui.model

import com.niki914.uikit.base.ComposeMVIViewModel
import com.niki914.zafiro.repo.XRepo

data class ThemeSettingsUiState(
    val languageTag: String = "",
    val themeDialogVisible: Boolean = false,
    val languageDialogVisible: Boolean = false,
)

sealed interface ThemeSettingsIntent {
    data object Load : ThemeSettingsIntent
    data object OpenThemeDialog : ThemeSettingsIntent
    data object DismissThemeDialog : ThemeSettingsIntent
    data class SelectTheme(val mode: ThemeMode) : ThemeSettingsIntent
    data class SetReduceMotion(val enabled: Boolean) : ThemeSettingsIntent
    data class SetInterfaceHaptics(val enabled: Boolean) : ThemeSettingsIntent
    data object OpenLanguageDialog : ThemeSettingsIntent
    data object DismissLanguageDialog : ThemeSettingsIntent
    data class SelectLanguage(val tag: String) : ThemeSettingsIntent
}

sealed interface ThemeSettingsEffect {
    data class ApplyApplicationLocales(val languageTag: String) : ThemeSettingsEffect
}

class ThemeSettingsViewModel :
    ComposeMVIViewModel<ThemeSettingsIntent, ThemeSettingsUiState, ThemeSettingsEffect>() {

    override fun initUiState(): ThemeSettingsUiState = ThemeSettingsUiState()

    override suspend fun handleIntent(intent: ThemeSettingsIntent) {
        when (intent) {
            ThemeSettingsIntent.Load -> loadLanguage()
            ThemeSettingsIntent.OpenThemeDialog -> updateState { copy(themeDialogVisible = true) }
            ThemeSettingsIntent.DismissThemeDialog -> updateState { copy(themeDialogVisible = false) }
            is ThemeSettingsIntent.SelectTheme -> {
                updateState { copy(themeDialogVisible = false) }
                ThemeController.setMode(intent.mode)
            }
            is ThemeSettingsIntent.SetReduceMotion -> XRepo.setReduceMotion(intent.enabled)
            is ThemeSettingsIntent.SetInterfaceHaptics -> XRepo.setInterfaceHapticsEnabled(intent.enabled)
            ThemeSettingsIntent.OpenLanguageDialog ->
                updateState { copy(languageDialogVisible = true) }

            ThemeSettingsIntent.DismissLanguageDialog ->
                updateState { copy(languageDialogVisible = false) }

            is ThemeSettingsIntent.SelectLanguage -> selectLanguage(intent.tag)
        }
    }

    private suspend fun loadLanguage() {
        val tag = XRepo.languageTag()
        updateState { copy(languageTag = tag) }
    }

    private suspend fun selectLanguage(tag: String) {
        updateState { copy(languageTag = tag, languageDialogVisible = false) }
        XRepo.setLanguageTag(tag)
        sendEffect(ThemeSettingsEffect.ApplyApplicationLocales(tag))
    }
}
