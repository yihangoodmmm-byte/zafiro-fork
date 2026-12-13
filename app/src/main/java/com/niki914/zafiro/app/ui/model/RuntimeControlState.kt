package com.niki914.zafiro.app.ui.model

import com.niki914.zafiro.api.AgentManager
import com.niki914.zafiro.service.findService
import com.niki914.logging.Logger
import com.niki914.uikit.base.ComposeMVIViewModel
import com.niki914.zafiro.api.util.runCatchingCancellable
import com.niki914.zafiro.repo.DEFAULT_COMPACTION_THRESHOLD_TOKENS
import com.niki914.zafiro.repo.DEFAULT_LLM_IDLE_TIMEOUT_SECONDS
import com.niki914.zafiro.repo.DEFAULT_LLM_RETRY_MAX_ATTEMPTS
import com.niki914.zafiro.repo.XRepo
import com.niki914.zafiro.settings.model.RepetitionSensitivity

sealed interface RuntimeControlDialog {
    data object IdleTimeout : RuntimeControlDialog
    data object RetryAttempts : RuntimeControlDialog
    data object RepetitionSensitivity : RuntimeControlDialog
    data object CompactionThreshold : RuntimeControlDialog
}

data class RuntimeControlUiState(
    val idleTimeoutSeconds: Long = DEFAULT_LLM_IDLE_TIMEOUT_SECONDS,
    val retryMaxAttempts: Int = DEFAULT_LLM_RETRY_MAX_ATTEMPTS,
    val keepScreenOn: Boolean = true,
    val repetitionSensitivity: RepetitionSensitivity = RepetitionSensitivity.DEFAULT,
    val compactionThresholdTokens: Int = DEFAULT_COMPACTION_THRESHOLD_TOKENS,
    val compactionThresholdInput: String = DEFAULT_COMPACTION_THRESHOLD_TOKENS.toString(),
    val activeDialog: RuntimeControlDialog? = null,
    val isLoading: Boolean = false,
)

sealed interface RuntimeControlIntent {
    data object Load : RuntimeControlIntent
    data class OpenDialog(val dialog: RuntimeControlDialog) : RuntimeControlIntent
    data object DismissDialog : RuntimeControlIntent
    data class SelectIdleTimeout(val seconds: Long) : RuntimeControlIntent
    data class ChangeIdleTimeout(val seconds: Long) : RuntimeControlIntent
    data class SelectRetryMaxAttempts(val attempts: Int) : RuntimeControlIntent
    data class ChangeRetryMaxAttempts(val attempts: Int) : RuntimeControlIntent
    data class ToggleKeepScreenOn(val enabled: Boolean) : RuntimeControlIntent
    data class SelectRepetitionSensitivity(val sensitivity: RepetitionSensitivity) :
        RuntimeControlIntent
    data class SelectCompactionThreshold(val tokens: Int) : RuntimeControlIntent
    data class ChangeCompactionThreshold(val value: String) : RuntimeControlIntent
}

class RuntimeControlViewModel :
    ComposeMVIViewModel<RuntimeControlIntent, RuntimeControlUiState, Nothing>() {

    override fun initUiState(): RuntimeControlUiState = RuntimeControlUiState()

    override suspend fun handleIntent(intent: RuntimeControlIntent) {
        when (intent) {
            RuntimeControlIntent.Load -> loadSettings()
            is RuntimeControlIntent.OpenDialog -> updateState { copy(activeDialog = intent.dialog, compactionThresholdInput = compactionThresholdTokens.toString()) }
            RuntimeControlIntent.DismissDialog -> updateState { copy(activeDialog = null) }
            is RuntimeControlIntent.ChangeIdleTimeout ->
                updateState { copy(idleTimeoutSeconds = intent.seconds) }
            is RuntimeControlIntent.SelectIdleTimeout -> selectIdleTimeout(intent.seconds)
            is RuntimeControlIntent.ChangeRetryMaxAttempts ->
                updateState { copy(retryMaxAttempts = intent.attempts) }
            is RuntimeControlIntent.SelectRetryMaxAttempts ->
                selectRetryMaxAttempts(intent.attempts)

            is RuntimeControlIntent.ToggleKeepScreenOn -> toggleKeepScreenOn(intent.enabled)
            is RuntimeControlIntent.SelectRepetitionSensitivity ->
                selectRepetitionSensitivity(intent.sensitivity)
            is RuntimeControlIntent.ChangeCompactionThreshold ->
                updateState { copy(compactionThresholdInput = intent.value.take(16)) }
            is RuntimeControlIntent.SelectCompactionThreshold ->
                selectCompactionThreshold(intent.tokens)
        }
    }

    private suspend fun loadSettings() {
        updateState { copy(isLoading = true) }
        runCatchingCancellable {
            val idleTimeoutSeconds = XRepo.llmIdleTimeoutSeconds()
            val retryMaxAttempts = XRepo.llmRetryMaxAttempts()
            val keepScreenOn = XRepo.keepScreenOn()
            val repetitionSensitivity = XRepo.repetitionSensitivity()
            val compactionThresholdTokens = XRepo.contextCompactionThresholdTokens()
            updateState {
                copy(
                    idleTimeoutSeconds = idleTimeoutSeconds,
                    retryMaxAttempts = retryMaxAttempts,
                    keepScreenOn = keepScreenOn,
                    repetitionSensitivity = repetitionSensitivity,
                    compactionThresholdTokens = compactionThresholdTokens,
                    compactionThresholdInput = compactionThresholdTokens.toString(),
                    isLoading = false,
                )
            }
        }.onFailure {
            Logger.w(TAG, "load failed ${it.message}")
            updateState { copy(isLoading = false) }
        }
    }

    private suspend fun selectIdleTimeout(seconds: Long) {
        updateState { copy(idleTimeoutSeconds = seconds, activeDialog = null) }
        XRepo.setLlmIdleTimeoutSeconds(seconds)
    }

    private suspend fun selectRetryMaxAttempts(attempts: Int) {
        updateState { copy(retryMaxAttempts = attempts, activeDialog = null) }
        XRepo.setLlmRetryMaxAttempts(attempts)
    }

    private suspend fun toggleKeepScreenOn(enabled: Boolean) {
        updateState { copy(keepScreenOn = enabled) }
        XRepo.setKeepScreenOn(enabled)
    }

    private suspend fun selectRepetitionSensitivity(sensitivity: RepetitionSensitivity) {
        updateState { copy(repetitionSensitivity = sensitivity, activeDialog = null) }
        XRepo.setRepetitionSensitivity(sensitivity)
    }

    private suspend fun selectCompactionThreshold(tokens: Int) {
        if (tokens != 0 && tokens !in 1_024..2_000_000) return
        XRepo.setContextCompactionThresholdTokens(tokens)
        findService<AgentManager>()?.main?.setCompactionThreshold(tokens)
        updateState { copy(compactionThresholdTokens = tokens, compactionThresholdInput = tokens.toString(), activeDialog = null) }
    }

    private companion object {
        private const val TAG = "niki914_zafiro_RuntimeControlViewModel"
    }
}
