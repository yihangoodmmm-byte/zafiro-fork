// Protects against dropped or rewritten system prompts reaching transport, including retries and malformed bodies.
package com.niki914.zafiro.chat

import com.niki914.okia.hooks.HttpRequestHolder
import com.niki914.okia.hooks.SerializationHolder
import com.niki914.okia.protocol.AnthropicMessagesProtocol
import com.niki914.okia.protocol.ChatProtocol
import com.niki914.okia.protocol.OpenAIChatCompletionProtocol
import com.niki914.okia.protocol.OpenAIResponsesProtocol
import com.niki914.okia.protocol.RequestSnapshot
import com.niki914.okia.transport.HttpRequest
import com.niki914.okia.transport.HttpTimeouts
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Test

class SystemPromptIntegrityHookTest {
    private fun snapshot(prompt: String? = "Configured persona\nKeep the requested tone.") = RequestSnapshot(
        endpoint = "https://example.invalid/v1",
        apiKey = "",
        model = "test-model",
        systemPrompt = prompt,
        temperature = 0.5f,
        maxTokens = 256,
        headers = emptyMap(),
        timeouts = HttpTimeouts(1000L, 1000L, 1000L),
        tools = emptyList(),
    )

    private fun request(body: String?) = HttpRequestHolder(HttpRequest(
        url = "https://example.invalid/v1",
        method = "POST",
        headers = emptyMap(),
        body = body,
        timeouts = HttpTimeouts(1000L, 1000L, 1000L),
    ))

    private suspend fun expect(hook: SystemPromptIntegrityHook, prompt: String?) {
        hook.beforeSerialization(SerializationHolder(snapshot(prompt), emptyList()))
    }

    private suspend fun rejected(hook: SystemPromptIntegrityHook, body: String?): IllegalStateException {
        try {
            hook.beforeRequest(request(body))
        } catch (error: IllegalStateException) {
            return error
        }
        throw AssertionError("Expected the request to be blocked before transport")
    }

    private suspend fun acceptsProtocol(protocol: ChatProtocol) {
        val snapshot = snapshot()
        val hook = SystemPromptIntegrityHook()
        hook.beforeSerialization(SerializationHolder(snapshot, emptyList()))
        val http = protocol.buildRequest(snapshot, emptyList())
        val holder = HttpRequestHolder(http)
        hook.beforeRequest(holder)
        assertSame(http, holder.request)
    }

    @Test
    fun `accepts unchanged chat completions serialization`() = runTest {
        acceptsProtocol(OpenAIChatCompletionProtocol())
    }

    @Test
    fun `accepts unchanged responses serialization`() = runTest {
        acceptsProtocol(OpenAIResponsesProtocol())
    }

    @Test
    fun `accepts unchanged anthropic serialization with cache metadata`() = runTest {
        acceptsProtocol(AnthropicMessagesProtocol())
    }

    @Test
    fun `blocks missing prompt even when persona occurs in user text`() = runTest {
        val hook = SystemPromptIntegrityHook()
        expect(hook, "persona")
        rejected(hook, """{"messages":[{"role":"user","content":"persona"}]}""")
    }

    @Test
    fun `blocks prompt rewritten after context preparation`() = runTest {
        val hook = SystemPromptIntegrityHook()
        val input = SerializationHolder(snapshot("persona"), emptyList())
        hook.beforeSerialization(input)
        input.write(input.snapshot.copy(systemPrompt = "changed"), emptyList(), "context_budget")
        val http = OpenAIResponsesProtocol().buildRequest(input.snapshot, input.history)
        rejected(hook, http.body)
    }

    @Test
    fun `rechecks every retry rather than consuming the expectation`() = runTest {
        val hook = SystemPromptIntegrityHook()
        expect(hook, "persona")
        val holder = request("""{"instructions":"persona"}""")
        hook.beforeRequest(holder)
        hook.beforeRequest(holder)
        rejected(hook, """{"instructions":"changed"}""")
    }

    @Test
    fun `new segment replaces prior prompt expectation`() = runTest {
        val hook = SystemPromptIntegrityHook()
        expect(hook, "first")
        hook.beforeRequest(request("""{"instructions":"first"}"""))
        expect(hook, "second")
        rejected(hook, """{"instructions":"first"}""")
        hook.beforeRequest(request("""{"instructions":"second"}"""))
    }

    @Test
    fun `blocks mixed instruction sources even when one matches`() = runTest {
        val hook = SystemPromptIntegrityHook()
        expect(hook, "persona")
        rejected(hook, """{"instructions":"persona","system":"other"}""")
    }

    @Test
    fun `blocks unprepared requests`() = runTest {
        rejected(SystemPromptIntegrityHook(), """{"instructions":"persona"}""")
    }

    @Test
    fun `distinguishes intentionally absent and explicitly empty prompts`() = runTest {
        val hook = SystemPromptIntegrityHook()
        expect(hook, null)
        hook.beforeRequest(request("{}"))
        rejected(hook, """{"instructions":""}""")
        expect(hook, "")
        hook.beforeRequest(request("""{"instructions":""}"""))
        rejected(hook, "{}")
    }

    @Test
    fun `malformed request cannot leak parser body excerpts`() = runTest {
        val hook = SystemPromptIntegrityHook()
        expect(hook, "persona")
        val marker = "private-request-marker"
        val error = rejected(hook, """{"instructions":"$marker" """)
        assertFalse(error.message.orEmpty().contains(marker))
        assertNull(error.cause)
    }

    @Test
    fun `rejects nonobject and missing bodies even without a configured prompt`() = runTest {
        val hook = SystemPromptIntegrityHook()
        expect(hook, null)
        rejected(hook, "[]")
        rejected(hook, null)
    }
}
