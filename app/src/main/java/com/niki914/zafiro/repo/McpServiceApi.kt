package com.niki914.zafiro.repo

import com.niki914.store.StoreDescriptorRegistry
import com.niki914.zafiro.settings.model.RuntimeMcpServiceConfig
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

class McpServiceApi internal constructor(
    private val repo: XRepo,
) {
    private var loaded: RuntimeMcpServiceConfig? = null

    // 以默认配置为种子，保证订阅者立刻拿到值：combine 的任一上游迟迟不发射会让整条链静默不工作。
    private val _configFlow = MutableStateFlow(RuntimeMcpServiceConfig())
    val configFlow: StateFlow<RuntimeMcpServiceConfig> = _configFlow.asStateFlow()

    suspend fun get(): RuntimeMcpServiceConfig {
        loaded?.let { return it }
        val parsed =
            McpServiceSettingsCodec.parse(repo.readJson(StoreDescriptorRegistry.TOOLS_MCP_SERVICE_ID))
        loaded = parsed
        _configFlow.value = parsed
        return parsed
    }

    suspend fun update(transform: (RuntimeMcpServiceConfig) -> RuntimeMcpServiceConfig): RuntimeMcpServiceConfig {
        var updated = RuntimeMcpServiceConfig()
        repo.updateJson(StoreDescriptorRegistry.TOOLS_MCP_SERVICE_ID) { json ->
            val current = McpServiceSettingsCodec.parse(json)
            updated = transform(current)
            McpServiceSettingsCodec.encode(updated)
        }
        loaded = updated
        _configFlow.value = updated
        return updated
    }

    suspend fun setEnabled(enabled: Boolean): RuntimeMcpServiceConfig =
        update { it.copy(enabled = enabled) }

    suspend fun setPort(port: Int): RuntimeMcpServiceConfig =
        update { it.copy(port = port) }

    suspend fun setHost(host: String): RuntimeMcpServiceConfig =
        update { it.copy(host = host) }

    suspend fun setBearerToken(token: String): RuntimeMcpServiceConfig =
        update { it.copy(bearerToken = token) }

    suspend fun setExposedTools(tools: Set<String>): RuntimeMcpServiceConfig =
        update { it.copy(exposedTools = tools) }

    suspend fun setKeepScreenOnWhileRunning(value: Boolean): RuntimeMcpServiceConfig =
        update { it.copy(keepScreenOn = value) }

    internal fun resetForTest() {
        loaded = null
        _configFlow.value = RuntimeMcpServiceConfig()
    }
}
