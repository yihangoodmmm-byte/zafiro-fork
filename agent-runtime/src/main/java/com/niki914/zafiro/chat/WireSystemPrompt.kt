package com.niki914.zafiro.chat

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/** Protocol-normalized system text; field labels are constants, never untrusted JSON keys. */
internal data class WireSystemPrompt(val field: String, val text: String?, val valid: Boolean) {
    companion object {
        fun from(root: JsonObject): WireSystemPrompt {
            val sources = buildList {
                if ("system" in root) add(read("system", root["system"]))
                if ("instructions" in root) add(read("instructions", root["instructions"]))
                for (key in listOf("messages", "input")) {
                    val messages = root[key] as? JsonArray ?: continue
                    val systemMessages = messages.filter {
                        val role = ((it as? JsonObject)?.get("role") as? JsonPrimitive)?.content
                        role == "system" || role == "developer"
                    }
                    if (systemMessages.isEmpty()) continue
                    val parts = systemMessages.map { read(key, (it as JsonObject)["content"]) }
                    add(WireSystemPrompt(
                        field = if (key == "messages") "messages.system/developer" else "input.system/developer",
                        text = parts.mapNotNull { it.text }.joinToString("\n"),
                        valid = parts.all { it.valid },
                    ))
                }
            }
            return when (sources.size) {
                0 -> WireSystemPrompt("absent", null, true)
                1 -> sources.single()
                // Never certify one recognized field while ignoring another instruction source.
                else -> WireSystemPrompt("multiple", null, false)
            }
        }

        private fun read(field: String, value: JsonElement?): WireSystemPrompt {
            if (value is JsonPrimitive && value.isString) return WireSystemPrompt(field, value.content, true)
            if (value is JsonArray) {
                val texts = value.mapNotNull { block ->
                    val obj = block as? JsonObject ?: return@mapNotNull null
                    val type = obj["type"] as? JsonPrimitive
                    val text = obj["text"] as? JsonPrimitive
                    text?.takeIf { it.isString && type?.content == "text" }?.content
                }
                return WireSystemPrompt(field, texts.joinToString("\n"), texts.size == value.size)
            }
            return WireSystemPrompt(field, null, false)
        }
    }
}
