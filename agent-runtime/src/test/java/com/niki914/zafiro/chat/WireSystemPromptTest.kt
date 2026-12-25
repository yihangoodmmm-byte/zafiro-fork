package com.niki914.zafiro.chat

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test

// Protects protocol-normalized comparison from confusing wrappers, malformed blocks or absent prompts with sent text.
class WireSystemPromptTest {
    private fun read(body: String): WireSystemPrompt =
        WireSystemPrompt.from(Json.parseToJsonElement(body) as JsonObject)

    @Test
    fun `chat messages exclude ordinary user content from system text`() {
        val result = read("""{"messages":[{"role":"system","content":"rules"},{"role":"user","content":"question"}]}""")
        assertEquals("rules", result.text)
        assertEquals("messages.system/developer", result.field)
    }

    @Test
    fun `responses instructions are not confused with conversation input`() {
        val result = read("""{"instructions":"rules","input":[{"role":"user","content":"question"}]}""")
        assertEquals("rules", result.text)
        assertEquals("instructions", result.field)
    }

    @Test
    fun `anthropic cache metadata does not change normalized system text`() {
        val result = read("""{"system":[{"type":"text","text":"rules","cache_control":{"type":"ephemeral"}}]}""")
        assertEquals("rules", result.text)
        assertEquals(true, result.valid)
    }

    @Test
    fun `malformed block cannot silently pass as a fully extracted prompt`() {
        val result = read("""{"system":[{"type":"text","text":"rules"},{"type":"image","source":"ignored"}]}""")
        assertFalse(result.valid)
    }

    @Test
    fun `missing prompt differs from explicitly empty instructions`() {
        assertNull(read("""{"input":[]}""").text)
        assertEquals("", read("""{"instructions":""}""").text)
    }

    @Test
    fun `mixed instruction fields cannot certify only the first source`() {
        val result = read("""{"instructions":"rules","messages":[{"role":"developer","content":"other"}]}""")
        assertFalse(result.valid)
        assertEquals("multiple", result.field)
    }
}
