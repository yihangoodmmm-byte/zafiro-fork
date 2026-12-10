package com.niki914.zafiro.repo

import com.niki914.store.StoreDescriptorRegistry
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.UUID

class LlmConfigsApi internal constructor(
    private val repo: XRepo,
) {
    private val _revision = MutableStateFlow(0L)
    val revision: StateFlow<Long> = _revision.asStateFlow()

    private fun bumpRevision() {
        _revision.value += 1L
    }

    internal fun resetForTest() {
        _revision.value = 0L
    }

    suspend fun document(): LlmConfigsDocument {
        return LlmConfigsSettingsCodec.parse(repo.readJson(StoreDescriptorRegistry.LLM_CONFIGS_ID))
    }

    suspend fun list(): List<SavedLlmConfig> = document().configs

    suspend fun active(): SavedLlmConfig? = document().activeConfig()

    /** 全局 system prompt；空串 = 未设置。 */
    suspend fun prompt(): String = document().prompt

    suspend fun savePrompt(prompt: String) {
        val normalizedPrompt = prompt.trim()
        repo.updateJson(StoreDescriptorRegistry.LLM_CONFIGS_ID) { json ->
            val doc = LlmConfigsSettingsCodec.parse(json)
            if (doc.prompt == normalizedPrompt) return@updateJson json
            LlmConfigsSettingsCodec.encode(doc.copy(prompt = normalizedPrompt))
        }
        bumpRevision()
    }

    suspend fun setActive(id: String) {
        val updated = repo.updateJsonOrFalse(StoreDescriptorRegistry.LLM_CONFIGS_ID) { json ->
            val doc = LlmConfigsSettingsCodec.parse(json)
            if (doc.configs.none { it.id == id.trim() }) return@updateJsonOrFalse null
            if (doc.activeId == id.trim()) return@updateJsonOrFalse null
            LlmConfigsSettingsCodec.encode(doc.copy(activeId = id.trim()))
        }
        if (updated) {
            bumpRevision()
        }
    }

    /** @return null = 成功；非 null = 用户可读的失败原因 */
    suspend fun upsert(config: SavedLlmConfig): String? {
        val nowMillis = System.currentTimeMillis()
        val normalizedId = config.id.trim().ifBlank { newConfigId() }
        repo.updateJson(StoreDescriptorRegistry.LLM_CONFIGS_ID) { json ->
            val doc = LlmConfigsSettingsCodec.parse(json)
            val existing = doc.configs.firstOrNull { it.id == normalizedId }
            // 编辑保存保留原 createdAt：列表按 createdAt 排序，不因编辑而重排
            val createdAt = existing?.createdAt?.takeIf { it > 0L }
                ?: config.createdAt.takeIf { it > 0L }
                ?: nowMillis
            val normalizedConfig = config.copy(
                id = normalizedId,
                name = config.name.trim().ifBlank { config.provider },
                endpoint = config.endpoint.trim(),
                model = config.model.trim(),
                protocol = config.protocol.trim().lowercase(),
                prompt = config.prompt.trim(),
                proxy = config.proxy.trim(),
                createdAt = createdAt,
                updatedAt = nowMillis,
                isRole = existing?.isRole ?: config.isRole,
                providerGroupId = existing?.providerGroupId ?: config.providerGroupId,
            )
            val exists = existing != null
            val updatedConfigs = if (exists) {
                doc.configs.map { if (it.id == normalizedId) normalizedConfig else it }
            } else {
                doc.configs + normalizedConfig
            }
            // 仅新建时自动生效；编辑保存不改变 active 归属（若已失效由读取方兑底）
            val nextActiveId = when {
                !exists -> normalizedId
                doc.configs.none { it.id == doc.activeId } -> normalizedId
                else -> doc.activeId
            }
            LlmConfigsSettingsCodec.encode(
                doc.copy(
                    configs = updatedConfigs,
                    activeId = nextActiveId
                )
            )
        }
        bumpRevision()
        return null
    }

    internal suspend fun saveProviderModels(config: SavedLlmConfig, models: List<String>) {
        require(models.isNotEmpty())
        val now = System.currentTimeMillis()
        repo.updateJson(StoreDescriptorRegistry.LLM_CONFIGS_ID) { json ->
            val doc = LlmConfigsSettingsCodec.parse(json)
            val existing = doc.configs.firstOrNull { it.id == config.id }
            val groupId = existing?.providerGroupId?.takeIf(String::isNotBlank) ?: config.id
            val members = doc.configs.filter {
                it.id == config.id || (!it.isRole && it.providerGroupId == groupId && existing?.isRole != true)
            }
            val byModel = members.associateBy { it.model }
            val existingIds = members.map { it.id }.toSet()
            val retained = (models + members.map { it.model }.filter(String::isNotBlank)).distinct()
                .mapIndexed { index, model ->
                    val old = byModel[model]
                    val template = if (old == null || old.id == config.id) config else old
                    template.copy(
                        id = old?.id ?: if (existing == null && index == 0) config.id else newConfigId(),
                        name = config.name.trim().ifBlank { config.provider },
                        provider = config.provider,
                        endpoint = config.endpoint.trim(),
                        apiKey = config.apiKey,
                        protocol = config.protocol.trim().lowercase(),
                        proxy = config.proxy.trim(),
                        model = model,
                        isRole = existing?.isRole == true,
                        providerGroupId = if (existing?.isRole == true) "" else groupId,
                        createdAt = old?.createdAt?.takeIf { it > 0L } ?: now,
                        updatedAt = now,
                    )
                }
            val retainedById = retained.associateBy { it.id }
            val configs = doc.configs.map { row ->
                retainedById[row.id] ?: row
            } + retained.filterNot { it.id in existingIds }
            val activeId = doc.activeId?.takeIf { id -> configs.any { it.id == id } } ?: retained.first().id
            LlmConfigsSettingsCodec.encode(doc.copy(configs = configs, activeId = activeId))
        }
        bumpRevision()
    }

    internal suspend fun createRole(sourceId: String, name: String): Boolean {
        val roleName = name.trim()
        if (roleName.isEmpty() || roleName.length > 80) return false
        val created = repo.updateJsonOrFalse(StoreDescriptorRegistry.LLM_CONFIGS_ID) { json ->
            val doc = LlmConfigsSettingsCodec.parse(json)
            val source = doc.configs.firstOrNull { it.id == sourceId } ?: return@updateJsonOrFalse null
            if (doc.configs.any { it.name.equals(roleName, ignoreCase = true) }) return@updateJsonOrFalse null
            val now = System.currentTimeMillis()
            val role = source.copy(id = newConfigId(), name = roleName, isRole = true, providerGroupId = "", createdAt = now, updatedAt = now)
            LlmConfigsSettingsCodec.encode(doc.copy(configs = doc.configs + role))
        }
        if (created) bumpRevision()
        return created
    }

    suspend fun delete(id: String) {
        val deleted = repo.updateJsonOrFalse(
            StoreDescriptorRegistry.LLM_CONFIGS_ID,
        ) { json ->
            val doc = LlmConfigsSettingsCodec.parse(json)
            val targetId = id.trim()
            val remaining = doc.configs.filterNot { it.id == targetId }
            if (remaining.size == doc.configs.size) return@updateJsonOrFalse null
            val nextActiveId = when {
                remaining.isEmpty() -> null
                doc.activeId != targetId -> doc.activeId
                else -> remaining.first().id
            }
            LlmConfigsSettingsCodec.encode(doc.copy(configs = remaining, activeId = nextActiveId))
        }
        if (!deleted) return
        bumpRevision()
        // 删除后若无任何配置：回 onboarding 态（下次冷启动重新引导）
        if (list().isEmpty()) {
            repo.setOnboardingCompleted(false)
        }
    }

    private companion object {
        fun newConfigId(): String {
            return "cfg-" + UUID.randomUUID().toString().replace("-", "").take(12)
        }
    }
}
