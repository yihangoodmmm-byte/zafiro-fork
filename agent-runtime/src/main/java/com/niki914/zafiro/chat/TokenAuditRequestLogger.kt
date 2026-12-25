package com.niki914.zafiro.chat

import com.niki914.logging.Logger
import com.niki914.okia.loop.RequestLogger
import com.niki914.okia.message.Usage
import com.niki914.okia.transport.HttpRequest
import java.security.MessageDigest
import java.util.UUID
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.longOrNull

/** 仅输出摘要与数值；进程随机盐防止跨进程关联或离线字典比对。 */
internal class TokenAuditRequestLogger(private val purpose: String) : RequestLogger {
    private val session = UUID.randomUUID().toString()
    private var sequence = 0L
    private var previousMessages = emptyList<String>()
    private var previousSentAtMs: Long? = null
    private var expectedSystemFingerprint: String? = null
    private var expectedSystemAvailable = false

    /** Compare normalized text across protocol shapes without retaining prompt text. */
    fun expectSystemPrompt(prompt: String?) {
        runCatching {
            expectedSystemFingerprint = prompt?.let(::fingerprint)
            expectedSystemAvailable = true
        }.onFailure {
            expectedSystemFingerprint = null
            expectedSystemAvailable = false
            log("expected prompt unavailable")
        }
    }

    override fun started(segment: Int, attempt: Int) {
        sequence++
        log("start segment=$segment attempt=$attempt")
    }

    override fun prepared(segment: Int, attempt: Int, request: HttpRequest) {
        // 诊断失败不能影响发送；不把异常内容写入日志（可能带正文）。
        runCatching {
            val body = request.body.orEmpty()
            val root = Json.parseToJsonElement(body) as? JsonObject ?: error("Expected request object")
            val messages = (root["messages"] ?: root["input"]) as? JsonArray
            val fingerprints = messages.orEmpty().map { fingerprint(it.toString()) }
            val shared = previousMessages.zip(fingerprints).takeWhile { it.first == it.second }.size
            val system = WireSystemPrompt.from(root)
            val systemFingerprint = system.text?.let(::fingerprint)
            val matchesExpected = expectedSystemAvailable && system.valid && systemFingerprint == expectedSystemFingerprint
            val parameters = JsonObject(root.filterKeys {
                it !in setOf("system", "instructions", "tools", "messages", "input")
            })
            val now = System.currentTimeMillis()
            log("wire segment=$segment attempt=$attempt bytes=${body.toByteArray(Charsets.UTF_8).size} " +
                "body=${fingerprint(body)} endpoint=${fingerprint(request.url)} " +
                "systemField=${system.field} systemValid=${system.valid} systemChars=${system.text?.length ?: 0} " +
                "system=${systemFingerprint ?: "absent"} expectedSystem=${expectedSystemFingerprint ?: "absent"} " +
                "expectedAvailable=$expectedSystemAvailable systemMatchesExpected=$matchesExpected model=${fingerprint((root["model"] ?: JsonNull).toString())} " +
                "tools=${fingerprint((root["tools"] ?: JsonNull).toString())} " +
                "parameters=${fingerprint(parameters.toString())} messages=${fingerprints.size} " +
                "previousMessages=${previousMessages.size} sharedMessages=$shared " +
                "baseline=${previousSentAtMs != null} idleMs=${previousSentAtMs?.let { now - it } ?: 0}")
            if (!matchesExpected) log("promptMismatch segment=$segment attempt=$attempt field=${system.field}")
            previousMessages = fingerprints
            previousSentAtMs = now
        }.onFailure { log("wire unavailable") }
    }

    override fun responseData(data: String) {
        if (!data.contains("\"usage\"")) return
        runCatching {
            val root = Json.parseToJsonElement(data) as? JsonObject ?: return
            val usage = root["usage"] ?: (root["message"] as? JsonObject)?.get("usage") ?:
                (root["response"] as? JsonObject)?.get("usage") ?: return
            val values = mutableListOf<String>()
            fun collect(element: JsonElement, path: String) {
                if (element !is JsonObject) return
                for ((key, value) in element) {
                    if (key !in USAGE_FIELDS) continue
                    val name = if (path.isEmpty()) key else "$path.$key"
                    if (value is JsonObject) collect(value, name)
                    else (value as? JsonPrimitive)?.longOrNull?.let { values += "$name=$it" }
                }
            }
            collect(usage, "")
            if (values.isNotEmpty()) log("rawUsage ${values.joinToString(" ")}")
        }
    }

    override fun usage(segment: Int, attempt: Int, usage: Usage?) {
        if (usage == null) {
            log("usage segment=$segment attempt=$attempt available=false")
            return
        }
        log("usage segment=$segment attempt=$attempt available=true " +
            "nonCached=${usage.inputTokens} read=${usage.cacheReadTokens} write=${usage.cacheWriteTokens} " +
            "output=${usage.outputTokens} reasoning=${usage.reasoningTokens}")
    }

    override fun completed(segment: Int, attempt: Int, elapsedMs: Long, stopReason: String?, failed: Boolean) {
        log("done segment=$segment attempt=$attempt elapsedMs=$elapsedMs failed=$failed")
    }

    private fun fingerprint(value: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
        digest.update(processSalt)
        return digest.digest(value.toByteArray(Charsets.UTF_8)).joinToString("") { "%02x".format(it) }
    }

    private fun log(details: String) {
        Logger.i(LOG_TAG, "tokenAudit session=$session purpose=$purpose request=$sequence $details")
    }

    private companion object {
        const val LOG_TAG = "niki914_zafiro_TokenAuditRequestLogger"
        val processSalt = UUID.randomUUID().toString().toByteArray(Charsets.UTF_8)
        val USAGE_FIELDS = setOf(
            "prompt_tokens", "completion_tokens", "total_tokens", "input_tokens", "output_tokens",
            "prompt_cache_hit_tokens", "prompt_cache_miss_tokens", "cache_read_input_tokens",
            "cache_creation_input_tokens", "prompt_tokens_details", "completion_tokens_details",
            "input_tokens_details", "output_tokens_details", "cached_tokens", "reasoning_tokens",
            "cache_creation", "ephemeral_5m_input_tokens", "ephemeral_1h_input_tokens",
        )
    }
}
