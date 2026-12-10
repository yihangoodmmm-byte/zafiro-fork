package com.niki914.zafiro.repo

import com.niki914.store.StoreDescriptorRegistry
import com.niki914.zafiro.settings.model.RuntimeAgentMemoryMode as AgentMemoryMode
import com.niki914.zafiro.settings.model.RuntimeAgentProfile as AgentProfile
import com.niki914.zafiro.settings.model.RuntimeAgentValidation as AgentValidation

class AgentApi internal constructor(
    private val repo: XRepo,
) {
    suspend fun list(): List<AgentProfile> {
        return AgentSettingsCodec.parseRegistry(repo.readJson(StoreDescriptorRegistry.AGENT_REGISTRY_ID))
    }

    suspend fun get(agentId: String): AgentProfile? {
        val normalizedId = AgentSettingsCodec.normalizeAgentId(agentId) ?: return null
        return list().firstOrNull { it.id == normalizedId }
    }

    suspend fun saveProfile(profile: AgentProfile, overwrite: Boolean = true): AgentValidation? {
        val normalizedId = AgentSettingsCodec.normalizeAgentId(profile.id)
            ?: return AgentValidation("id", "Invalid agent id.")
        val normalizedAlias = AgentSettingsCodec.normalizeAlias(profile.alias)
            ?: return AgentValidation("alias", "Invalid alias.")
        val normalizedName = profile.name.trim()
        if (normalizedName.isBlank()) {
            return AgentValidation("name", "Required field 'name' is missing.")
        }
        if (normalizedId == StoreDescriptorRegistry.MAIN_AGENT_ID && !profile.enabled) {
            return AgentValidation("enabled", "Main agent cannot be disabled.")
        }

        val nowMillis = System.currentTimeMillis()
        val current = list()
        val existing = current.firstOrNull { it.id == normalizedId }
        if (!overwrite && existing != null) {
            return AgentValidation("id", "Already exists in agents.")
        }
        if (current.any { it.id != normalizedId && it.alias == normalizedAlias }) {
            return AgentValidation("alias", "Already exists in agents.")
        }

        val normalized = profile.copy(
            id = normalizedId,
            name = normalizedName,
            alias = normalizedAlias,
            createdAt = profile.createdAt.takeIf { it > 0L } ?: existing?.createdAt ?: nowMillis,
            updatedAt = nowMillis,
        )
        val updated = if (existing == null) {
            current + normalized
        } else {
            current.map { if (it.id == normalizedId) normalized else it }
        }
        repo.writeJson(
            StoreDescriptorRegistry.AGENT_REGISTRY_ID,
            AgentSettingsCodec.encodeRegistry(updated)
        )
        return null
    }

    suspend fun setEnabled(agentId: String, enabled: Boolean): AgentValidation? {
        val normalizedId = AgentSettingsCodec.normalizeAgentId(agentId)
            ?: return AgentValidation("id", "Invalid agent id.")
        if (normalizedId == StoreDescriptorRegistry.MAIN_AGENT_ID && !enabled) {
            return AgentValidation("enabled", "Main agent cannot be disabled.")
        }
        val current = list()
        if (current.none { it.id == normalizedId }) {
            return AgentValidation("id", "Agent does not exist.")
        }
        val nowMillis = System.currentTimeMillis()
        repo.writeJson(
            StoreDescriptorRegistry.AGENT_REGISTRY_ID,
            AgentSettingsCodec.encodeRegistry(
                current.map { profile ->
                    if (profile.id == normalizedId) {
                        profile.copy(enabled = enabled, updatedAt = nowMillis)
                    } else {
                        profile
                    }
                }
            ),
        )
        return null
    }

    suspend fun memoriesFor(agentId: String): List<String> {
        val normalizedId = AgentSettingsCodec.normalizeAgentId(agentId) ?: return emptyList()
        if (normalizedId == StoreDescriptorRegistry.MAIN_AGENT_ID) {
            return repo.memory.list()
        }
        return when (enabledProfile(normalizedId)?.memoryMode) {
            AgentMemoryMode.SharedMain -> repo.memory.list()
            AgentMemoryMode.Disabled,
            null -> emptyList()
        }
    }

    private suspend fun enabledProfile(agentId: String): AgentProfile? {
        return get(agentId)?.takeIf { it.enabled }
    }
}

/**
 * Saved Configuration 多份保存的 LLM 接入配置（active 那份即生效配置）。
 * - 新建保存时置 active；编辑非 active 配置不改变归属
 * - 删除 active 后回落列表第一份；列表清空则回 onboarding 态
 * - prompt 为全局一份的行为层配置，不随配置切换
 */
