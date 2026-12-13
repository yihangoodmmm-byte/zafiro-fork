package com.niki914.zafiro.app.ui.content

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.res.stringResource
import com.niki914.uikit.infra.component.settings.SettingsPageSpec
import com.niki914.uikit.infra.component.settings.SettingsRowAction
import com.niki914.uikit.infra.component.settings.SettingsRowSpec
import com.niki914.uikit.infra.component.settings.SettingsSectionLayout
import com.niki914.uikit.infra.component.settings.SettingsSectionSpec
import com.niki914.uikit.infra.component.settings.SettingsSpecPageContent
import com.niki914.uikit.infra.nav.pageViewModel
import com.niki914.zafiro.repo.TokenCountText
import com.niki914.zafiro.app.R
import com.niki914.zafiro.repo.DEFAULT_COMPACTION_THRESHOLD_TOKENS
import com.niki914.zafiro.repo.DEFAULT_LLM_IDLE_TIMEOUT_SECONDS
import com.niki914.zafiro.repo.DEFAULT_LLM_RETRY_MAX_ATTEMPTS
import com.niki914.zafiro.app.ui.model.RuntimeControlDialog
import com.niki914.zafiro.app.ui.model.RuntimeControlIntent
import com.niki914.zafiro.app.ui.model.RuntimeControlViewModel
import com.niki914.zafiro.settings.model.RepetitionSensitivity
import kotlin.math.roundToInt

/**
 * 运行控制页：运行上限（空闲超时 / 重试次数）+ 复读检测（灵敏度）+ 运行偏好（屏幕常亮）。
 */
private const val IDLE_TIMEOUT_ROW_ID = "runtime.idle_timeout"
private const val RETRY_ATTEMPTS_ROW_ID = "runtime.retry_attempts"
private const val REPETITION_SENSITIVITY_ROW_ID = "runtime.repetition_sensitivity"
private const val KEEP_SCREEN_ON_ROW_ID = "runtime.keep_screen_on"
private const val COMPACTION_THRESHOLD_ROW_ID = "runtime.compaction_threshold"

@Composable
fun RuntimeControlSettingsContent(
    viewModel: RuntimeControlViewModel = pageViewModel(),
) {
    val uiState by viewModel.uiStateFlow.collectAsState()
    val sensitivityLabels = repetitionSensitivityLabels()

    LaunchedEffect(Unit) {
        viewModel.sendIntent(RuntimeControlIntent.Load)
    }

    val spec = SettingsPageSpec(
        description = stringResource(
            R.string.batch07_runtime_defaults,
            DEFAULT_LLM_IDLE_TIMEOUT_SECONDS,
            DEFAULT_LLM_RETRY_MAX_ATTEMPTS,
            DEFAULT_COMPACTION_THRESHOLD_TOKENS,
        ),
        sections = listOf(
            SettingsSectionSpec(
                title = stringResource(R.string.ui_settings_runtime_group_network),
                layout = SettingsSectionLayout.GroupedCard,
                rows = listOf(
                    SettingsRowSpec.Slider(
                        id = IDLE_TIMEOUT_ROW_ID,
                        title = stringResource(R.string.ui_settings_general_idle_timeout),
                        summary = stringResource(R.string.ui_settings_general_idle_timeout_summary),
                        value = uiState.idleTimeoutSeconds.toFloat(),
                        valueRange = 0f..120f,
                        steps = 0,
                        valueLabel = idleTimeoutLabel(uiState.idleTimeoutSeconds),
                        startLabel = stringResource(R.string.ui_settings_general_idle_timeout_off),
                        endLabel = "120s",
                    ),
                    SettingsRowSpec.Slider(
                        id = RETRY_ATTEMPTS_ROW_ID,
                        title = stringResource(R.string.ui_settings_general_retry_attempts),
                        summary = stringResource(R.string.ui_settings_general_retry_summary),
                        value = uiState.retryMaxAttempts.toFloat(),
                        valueRange = 0f..5f,
                        steps = 0,
                        valueLabel = "${uiState.retryMaxAttempts}",
                        startLabel = "0",
                        endLabel = "5",
                    ),
                ),
            ),
            SettingsSectionSpec(
                title = stringResource(R.string.ui_settings_runtime_group_stability),
                layout = SettingsSectionLayout.GroupedCard,
                rows = listOf(
                    SettingsRowSpec.Navigation(
                        id = REPETITION_SENSITIVITY_ROW_ID,
                        title = stringResource(R.string.ui_settings_runtime_repetition_detection),
                        currentState = sensitivityLabels.getValue(uiState.repetitionSensitivity),
                    ),
                    SettingsRowSpec.Toggle(
                        id = KEEP_SCREEN_ON_ROW_ID,
                        title = stringResource(R.string.ui_settings_general_keep_screen_on),
                        summary = stringResource(R.string.ui_settings_general_keep_screen_on_summary),
                        checked = uiState.keepScreenOn,
                    ),
                ),
            ),
            SettingsSectionSpec(
                title = stringResource(R.string.ui_settings_runtime_group_compaction),
                layout = SettingsSectionLayout.GroupedCard,
                rows = listOf(
                    SettingsRowSpec.Navigation(
                        id = COMPACTION_THRESHOLD_ROW_ID,
                        title = stringResource(R.string.ui_settings_runtime_compaction_threshold),
                        summary = stringResource(R.string.chat_context_threshold_hint),
                        currentState = compactionThresholdLabel(uiState.compactionThresholdTokens),
                    ),
                ),
            ),
        ),
    )

    SettingsSpecPageContent(
        spec = spec,
        onAction = { action ->
            when (action) {
                is SettingsRowAction.Navigate ->
                    when (action.id) {
                        COMPACTION_THRESHOLD_ROW_ID -> viewModel.sendIntent(RuntimeControlIntent.OpenDialog(RuntimeControlDialog.CompactionThreshold))
                        REPETITION_SENSITIVITY_ROW_ID -> viewModel.sendIntent(
                            RuntimeControlIntent.OpenDialog(
                                RuntimeControlDialog.RepetitionSensitivity
                            )
                        )
                    }

                is SettingsRowAction.ToggleChanged ->
                    when (action.id) {
                        KEEP_SCREEN_ON_ROW_ID -> viewModel.sendIntent(
                            RuntimeControlIntent.ToggleKeepScreenOn(action.checked)
                        )
                    }

                is SettingsRowAction.SliderChanged ->
                    when (action.id) {
                        IDLE_TIMEOUT_ROW_ID -> {
                            val rounded = action.value.roundToInt().coerceIn(0, 120).toLong()
                            viewModel.sendIntent(RuntimeControlIntent.ChangeIdleTimeout(rounded))
                        }

                        RETRY_ATTEMPTS_ROW_ID -> {
                            val attempts = action.value.roundToInt().coerceIn(0, 5)
                            viewModel.sendIntent(RuntimeControlIntent.ChangeRetryMaxAttempts(attempts))
                        }

                    }

                is SettingsRowAction.SliderCommit ->
                    when (action.id) {
                        IDLE_TIMEOUT_ROW_ID -> {
                            val rounded = action.value.roundToInt().coerceIn(0, 120).toLong()
                            viewModel.sendIntent(RuntimeControlIntent.SelectIdleTimeout(rounded))
                        }

                        RETRY_ATTEMPTS_ROW_ID -> {
                            val attempts = action.value.roundToInt().coerceIn(0, 5)
                            viewModel.sendIntent(RuntimeControlIntent.SelectRetryMaxAttempts(attempts))
                        }

                    }

                else -> Unit
            }
        },
    )

    val threshold = TokenCountText.parse(uiState.compactionThresholdInput)
    InputLiquidDialog(
        visible = uiState.activeDialog == RuntimeControlDialog.CompactionThreshold,
        onDismissRequest = { viewModel.sendIntent(RuntimeControlIntent.DismissDialog) },
        title = stringResource(R.string.ui_settings_runtime_compaction_threshold),
        value = uiState.compactionThresholdInput,
        onValueChange = { viewModel.sendIntent(RuntimeControlIntent.ChangeCompactionThreshold(it)) },
        placeholder = "80000",
        hint = stringResource(R.string.chat_context_threshold_hint),
        positiveButtonText = stringResource(R.string.chat_context_save),
        positiveEnabled = threshold == 0L || threshold != null && threshold in 1_024L..2_000_000L,
        onPositiveClick = { threshold?.let { viewModel.sendIntent(RuntimeControlIntent.SelectCompactionThreshold(it.toInt())) } },
    )

    SingleChoiceLiquidDialog(
        visible = uiState.activeDialog == RuntimeControlDialog.RepetitionSensitivity,
        onDismissRequest = { viewModel.sendIntent(RuntimeControlIntent.DismissDialog) },
        title = stringResource(R.string.ui_settings_runtime_repetition_detection),
        hint = stringResource(R.string.ui_settings_runtime_repetition_summary),
        options = RepetitionSensitivity.entries,
        selectedId = uiState.repetitionSensitivity.wireValue,
        optionId = { it.wireValue },
        optionLabel = { sensitivityLabels.getValue(it) },
        onSelect = { option ->
            viewModel.sendIntent(RuntimeControlIntent.SelectRepetitionSensitivity(option))
        },
    )
}

@Composable
private fun idleTimeoutLabel(seconds: Long): String {
    return if (seconds == 0L) {
        stringResource(R.string.ui_settings_general_idle_timeout_off)
    } else {
        "${seconds}s"
    }
}

@Composable
private fun repetitionSensitivityLabels(): Map<RepetitionSensitivity, String> = mapOf(
    RepetitionSensitivity.Off to stringResource(R.string.ui_settings_runtime_sensitivity_off),
    RepetitionSensitivity.Relaxed to stringResource(R.string.ui_settings_runtime_sensitivity_relaxed),
    RepetitionSensitivity.Loose to stringResource(R.string.ui_settings_runtime_sensitivity_loose),
    RepetitionSensitivity.Standard to stringResource(R.string.ui_settings_runtime_sensitivity_standard),
    RepetitionSensitivity.Strict to stringResource(R.string.ui_settings_runtime_sensitivity_strict),
    RepetitionSensitivity.Stricter to stringResource(R.string.ui_settings_runtime_sensitivity_stricter),
    RepetitionSensitivity.Strictest to stringResource(R.string.ui_settings_runtime_sensitivity_strictest),
)

@Composable
private fun compactionThresholdLabel(tokens: Int): String {
    return if (tokens == 0) {
        stringResource(R.string.ui_settings_runtime_compaction_off)
    } else {
        stringResource(R.string.chat_context_token_count, tokens)
    }
}

