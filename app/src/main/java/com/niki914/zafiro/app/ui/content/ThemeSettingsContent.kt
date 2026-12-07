package com.niki914.zafiro.app.ui.content

import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.FormatSize
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.core.os.LocaleListCompat
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import com.niki914.uikit.infra.component.SettingsGroupCard
import com.niki914.uikit.infra.component.settings.SettingsPageSpec
import com.niki914.uikit.infra.component.settings.SettingsRowAction
import com.niki914.uikit.infra.component.settings.SettingsRowLeadingIcon
import com.niki914.uikit.infra.component.settings.SettingsRowSpec
import com.niki914.uikit.infra.component.settings.SettingsSectionLayout
import com.niki914.uikit.infra.component.settings.SettingsSectionSpec
import com.niki914.uikit.infra.component.settings.SettingsSpecPageContent
import com.niki914.uikit.infra.nav.pageViewModel
import com.niki914.zafiro.app.R
import com.niki914.zafiro.app.ui.model.ThemeController
import com.niki914.zafiro.app.ui.model.ThemeMode
import com.niki914.zafiro.app.ui.model.ThemeSettingsEffect
import com.niki914.zafiro.app.ui.model.ThemeSettingsIntent
import com.niki914.zafiro.app.ui.model.ThemeSettingsViewModel
import com.niki914.zafiro.app.ui.nav.AgentProfilePage
import com.niki914.zafiro.app.ui.nav.MarkdownScalePage
import com.niki914.zafiro.app.ui.nav.ZafiroPage
import com.niki914.zafiro.repo.XRepo
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/**
 * 外观与语言：深浅色模式（[ThemeController] 驱动）+ 语言（[ThemeSettingsViewModel] 驱动）+ Markdown 缩放。
 *
 * 两项都是选中即落盘；onboarding 首次配置需要吸底按钮时，由调用方传 [contentBottomPadding] 留位。
 */
private const val LANGUAGE_ROW_ID = "theme.language"
private const val MARKDOWN_SCALE_ROW_ID = "theme.markdown_scale"
private const val LIQUID_GLASS_ROW_ID = "theme.liquid_glass"
private const val LIQUID_BLUR_ROW_ID = "theme.liquid_glass_blur"
private const val LIQUID_OPACITY_ROW_ID = "theme.liquid_glass_opacity"
private const val POSTER_ROW_ID = "theme.poster_typography"
private const val MESSAGE_STYLE_ROW_ID = "theme.chat_message_style"
private const val AGENT_PROFILE_ROW_ID = "theme.agent_profile"

private const val LANGUAGE_TAG_ZH_CN = "zh-CN"
private const val LANGUAGE_TAG_ZH_TW = "zh-TW"
private const val LANGUAGE_TAG_EN = "en"
private const val LANGUAGE_TAG_ES = "es"
private const val LANGUAGE_TAG_JA = "ja"
private const val LANGUAGE_TAG_RU = "ru"

data class LanguageOption(
    /** BCP-47 tag；空串 = 跟随系统。 */
    val tag: String,
    /** 选项自身语言的显示名（跟随系统项用 res）。 */
    val label: String,
)

@Composable
private fun languageOptions(): List<LanguageOption> {
    return listOf(
        LanguageOption(
            tag = "",
            label = stringResource(R.string.ui_settings_general_language_follow_system)
        ),
        LanguageOption(tag = LANGUAGE_TAG_ZH_CN, label = "简体中文"),
        LanguageOption(tag = LANGUAGE_TAG_ZH_TW, label = "繁體中文"),
        LanguageOption(tag = LANGUAGE_TAG_EN, label = "English"),
        LanguageOption(tag = LANGUAGE_TAG_ES, label = "Español"),
        LanguageOption(tag = LANGUAGE_TAG_JA, label = "日本語"),
        LanguageOption(tag = LANGUAGE_TAG_RU, label = "Русский"),
    )
}

@Composable
fun ThemeSettingsContent(
    viewModel: ThemeSettingsViewModel = pageViewModel(),
    contentBottomPadding: Dp? = null,
    onPush: (ZafiroPage) -> Unit,
) {
    val uiState by viewModel.uiStateFlow.collectAsState()
    val scope = rememberCoroutineScope()
    val prefs = ThemeController.prefs
    val currentScale by XRepo.markdownScaleSetting.collectAsState()
    val currentScalePercent = (currentScale * 100).roundToInt()
    val liquidGlassEnabled by XRepo.liquidGlassEnabledSetting.collectAsState()
    val liquidGlassBlurDp by XRepo.liquidGlassBlurDpSetting.collectAsState()
    val liquidGlassOpacity by XRepo.liquidGlassOpacitySetting.collectAsState()
    val posterTypography by XRepo.posterTypographyEnabledSetting.collectAsState()
    val chatMessageStyle by XRepo.chatMessageStyleEnabledSetting.collectAsState()

    LaunchedEffect(Unit) {
        viewModel.sendIntent(ThemeSettingsIntent.Load)
    }

    LaunchedEffect(viewModel) {
        viewModel.uiEffect.collect { effect ->
            when (effect) {
                is ThemeSettingsEffect.ApplyApplicationLocales -> {
                    AppCompatDelegate.setApplicationLocales(
                        if (effect.languageTag.isBlank()) {
                            LocaleListCompat.getEmptyLocaleList()
                        } else {
                            LocaleListCompat.forLanguageTags(effect.languageTag)
                        }
                    )
                }
            }
        }
    }

    val modeOptions = listOf(
        ThemeMode.System to R.string.ui_theme_mode_system,
        ThemeMode.Light to R.string.ui_theme_mode_light,
        ThemeMode.Dark to R.string.ui_theme_mode_dark,
    )
    val languageOptionList = languageOptions()

    val spec = SettingsPageSpec(
        sections = listOf(
            SettingsSectionSpec(
                layout = SettingsSectionLayout.GroupedCard,
                rows = listOf(
                    SettingsRowSpec.Navigation(
                        id = LANGUAGE_ROW_ID,
                        title = stringResource(R.string.ui_settings_general_language),
                        currentState = languageOptionList
                            .firstOrNull { it.tag == uiState.languageTag }
                            ?.label,
                        leadingIcon = SettingsRowLeadingIcon.Vector(Icons.Rounded.Translate),
                    ),
                    SettingsRowSpec.Navigation(
                        id = MARKDOWN_SCALE_ROW_ID,
                        title = stringResource(R.string.ui_settings_markdown_scale_title),
                        currentState = if (currentScalePercent == 100) {
                            stringResource(R.string.ui_settings_markdown_scale_default)
                        } else {
                            "$currentScalePercent%"
                        },
                        leadingIcon = SettingsRowLeadingIcon.Vector(Icons.Rounded.FormatSize),
                    ),
                ),
            ),
            SettingsSectionSpec(
                title = stringResource(R.string.ui_settings_appearance_effects),
                layout = SettingsSectionLayout.GroupedCard,
                rows = listOf(
                    SettingsRowSpec.Toggle(
                        id = LIQUID_GLASS_ROW_ID,
                        title = stringResource(R.string.ui_settings_liquid_glass_title),
                        summary = stringResource(R.string.ui_settings_liquid_glass_summary),
                        checked = liquidGlassEnabled,
                    ),
                    SettingsRowSpec.Slider(
                        id = LIQUID_BLUR_ROW_ID,
                        title = stringResource(R.string.ui_settings_liquid_glass_blur_title),
                        value = liquidGlassBlurDp,
                        valueRange = 0f..48f,
                        steps = 11,
                        valueLabel = "${liquidGlassBlurDp.roundToInt()}dp",
                        enabled = liquidGlassEnabled,
                    ),
                    SettingsRowSpec.Slider(
                        id = LIQUID_OPACITY_ROW_ID,
                        title = stringResource(R.string.ui_settings_liquid_glass_opacity_title),
                        value = liquidGlassOpacity,
                        valueRange = 0.2f..0.95f,
                        steps = 14,
                        valueLabel = "${(liquidGlassOpacity * 100).roundToInt()}%",
                        enabled = liquidGlassEnabled,
                    ),
                    SettingsRowSpec.Toggle(
                        id = POSTER_ROW_ID,
                        title = stringResource(R.string.ui_settings_poster_typography_title),
                        summary = stringResource(R.string.ui_settings_poster_typography_summary),
                        checked = posterTypography,
                    ),
                    SettingsRowSpec.Toggle(
                        id = MESSAGE_STYLE_ROW_ID,
                        title = stringResource(R.string.ui_settings_chat_message_style_title),
                        summary = stringResource(R.string.ui_settings_chat_message_style_summary),
                        checked = chatMessageStyle,
                    ),
                    SettingsRowSpec.Navigation(
                        id = AGENT_PROFILE_ROW_ID,
                        title = stringResource(R.string.ui_agent_profile_title),
                        summary = stringResource(R.string.ui_agent_profile_summary),
                        leadingIcon = SettingsRowLeadingIcon.Vector(Icons.Rounded.Person),
                    ),
                ),
            ),
        ),
    )

    SettingsSpecPageContent(
        spec = spec,
        contentBottomPadding = contentBottomPadding,
        contentBeforeSections = {
            SettingsGroupCard(title = stringResource(R.string.ui_settings_general_group_appearance)) {
                SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                    modeOptions.forEachIndexed { index, (mode, labelRes) ->
                        SegmentedButton(
                            selected = prefs.mode == mode,
                            onClick = { scope.launch { ThemeController.setMode(mode) } },
                            shape = SegmentedButtonDefaults.itemShape(index, modeOptions.size),
                        ) { Text(stringResource(labelRes)) }
                    }
                }
            }
        },
        onAction = { action ->
            when (action) {
                is SettingsRowAction.Navigate -> when (action.id) {
                    LANGUAGE_ROW_ID -> viewModel.sendIntent(ThemeSettingsIntent.OpenLanguageDialog)
                    MARKDOWN_SCALE_ROW_ID -> onPush(MarkdownScalePage)
                    AGENT_PROFILE_ROW_ID -> onPush(AgentProfilePage)
                }

                is SettingsRowAction.ToggleChanged -> scope.launch {
                    when (action.id) {
                        LIQUID_GLASS_ROW_ID -> XRepo.setLiquidGlassEnabled(action.checked)
                        POSTER_ROW_ID -> XRepo.setPosterTypographyEnabled(action.checked)
                        MESSAGE_STYLE_ROW_ID -> XRepo.setChatMessageStyleEnabled(action.checked)
                    }
                }

                is SettingsRowAction.SliderCommit -> scope.launch {
                    when (action.id) {
                        LIQUID_BLUR_ROW_ID -> XRepo.setLiquidGlassBlurDp(action.value)
                        LIQUID_OPACITY_ROW_ID -> XRepo.setLiquidGlassOpacity(action.value)
                    }
                }

                else -> Unit
            }
        },
    )

    SingleChoiceLiquidDialog(
        visible = uiState.languageDialogVisible,
        onDismissRequest = { viewModel.sendIntent(ThemeSettingsIntent.DismissLanguageDialog) },
        title = stringResource(R.string.ui_settings_general_language),
        options = languageOptionList,
        selectedId = uiState.languageTag,
        optionId = LanguageOption::tag,
        optionLabel = LanguageOption::label,
        onSelect = { option ->
            viewModel.sendIntent(ThemeSettingsIntent.SelectLanguage(option.tag))
        },
    )
}
