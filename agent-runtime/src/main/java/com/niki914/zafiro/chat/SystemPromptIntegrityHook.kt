package com.niki914.zafiro.chat

import com.niki914.okia.hooks.Hooks
import com.niki914.okia.hooks.HttpRequestHolder
import com.niki914.okia.hooks.SerializationHolder
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject

/** Session-local guard; register before context preparation to detect prompt loss during budgeting too. */
internal class SystemPromptIntegrityHook : Hooks {
    private var expectedPrompt: String? = null
    private var hasExpectation = false

    override suspend fun beforeSerialization(request: SerializationHolder) {
        expectedPrompt = request.snapshot.systemPrompt
        hasExpectation = true
    }

    override suspend fun beforeRequest(request: HttpRequestHolder) {
        check(hasExpectation) { FAILURE }
        // Parser failures must not expose the request body through hook error reporting.
        val root = try {
            Json.parseToJsonElement(request.request.body.orEmpty()) as? JsonObject
        } catch (_: IllegalArgumentException) {
            throw IllegalStateException(FAILURE)
        }
        check(root != null) { FAILURE }
        val wire = WireSystemPrompt.from(root)
        check(wire.valid && wire.text == expectedPrompt) { FAILURE }
    }

    private companion object {
        const val FAILURE = "System prompt integrity check failed; request was not sent."
    }
}
