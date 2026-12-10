package com.niki914.zafiro.repo

import com.niki914.logging.Logger
import com.niki914.store.StoreDescriptorRegistry
import com.niki914.zafiro.settings.model.RuntimeTakeoverTarget
import com.niki914.zafiro.settings.model.TAKEOVER_FIELD_NAME
import com.niki914.zafiro.settings.model.TAKEOVER_FIELD_PATTERNS
import com.niki914.zafiro.settings.model.RuntimeTakeoverRule as TakeoverRule
import com.niki914.zafiro.settings.model.RuntimeTakeoverRuleValidation as TakeoverRuleValidation

class TakeoverRulesApi internal constructor(
    private val repo: XRepo,
) {
    private companion object {
        const val LOG_TAG = "niki914_zafiro_TakeoverRules"
    }

    suspend fun list(): List<TakeoverRule> {
        val startedAtMs = System.currentTimeMillis()
        return RuleSettingsCodec.parseTakeoverRules(
            repo.readJson(StoreDescriptorRegistry.RULES_TAKEOVER_ID)
        ).also { rules ->
            Logger.d(
                LOG_TAG,
                "list count=${rules.size} " +
                        "elapsedMs=${System.currentTimeMillis() - startedAtMs}"
            )
        }
    }

    suspend fun get(id: String): TakeoverRule? {
        return list().firstOrNull { it.id == id }
    }

    suspend fun getDefaultTarget(): RuntimeTakeoverTarget {
        val startedAtMs = System.currentTimeMillis()
        return RuleSettingsCodec.parseTakeoverSettings(
            repo.readJson(StoreDescriptorRegistry.RULES_TAKEOVER_ID)
        ).defaultTarget.also { target ->
            Logger.d(
                LOG_TAG,
                "default target=$target elapsedMs=${System.currentTimeMillis() - startedAtMs}"
            )
        }
    }

    suspend fun setDefaultTarget(target: RuntimeTakeoverTarget) {
        repo.updateJson(StoreDescriptorRegistry.RULES_TAKEOVER_ID) { json ->
            val settings = RuleSettingsCodec.parseTakeoverSettings(json)
            RuleSettingsCodec.encodeTakeoverSettings(settings.copy(defaultTarget = target))
        }
    }

    suspend fun replace(previousId: String?, rule: TakeoverRule) {
        repo.updateJson(StoreDescriptorRegistry.RULES_TAKEOVER_ID) { json ->
            val settings = RuleSettingsCodec.parseTakeoverSettings(json)
            val rules = settings.rules
            val withoutPrevious = if (previousId != null && previousId != rule.id) {
                rules.filterNot { it.id == previousId }
            } else {
                rules
            }
            val updated = if (withoutPrevious.any { it.id == rule.id }) {
                withoutPrevious.map { if (it.id == rule.id) rule else it }
            } else {
                withoutPrevious + rule
            }
            RuleSettingsCodec.encodeTakeoverSettings(settings.copy(rules = updated))
        }
    }

    suspend fun delete(id: String) {
        repo.updateJson(StoreDescriptorRegistry.RULES_TAKEOVER_ID) { json ->
            val settings = RuleSettingsCodec.parseTakeoverSettings(json)
            RuleSettingsCodec.encodeTakeoverSettings(
                settings.copy(rules = settings.rules.filterNot { it.id == id })
            )
        }
    }

    suspend fun setEnabled(id: String, enabled: Boolean) {
        repo.updateJson(StoreDescriptorRegistry.RULES_TAKEOVER_ID) { json ->
            val settings = RuleSettingsCodec.parseTakeoverSettings(json)
            RuleSettingsCodec.encodeTakeoverSettings(
                settings.copy(
                    rules = settings.rules.map { rule ->
                        if (rule.id == id) rule.copy(enabled = enabled) else rule
                    }
                )
            )
        }
    }

    fun validate(rule: TakeoverRule): List<TakeoverRuleValidation> {
        val errors = mutableListOf<TakeoverRuleValidation>()
        if (rule.name.trim().isBlank()) {
            errors += TakeoverRuleValidation(
                field = TAKEOVER_FIELD_NAME,
                message = "Required field 'name' is missing.",
            )
        }
        if (rule.patterns.map(String::trim).filter(String::isNotBlank).isEmpty()) {
            errors += TakeoverRuleValidation(
                field = TAKEOVER_FIELD_PATTERNS,
                message = "At least one takeover pattern is required.",
            )
        }
        return errors
    }
}
