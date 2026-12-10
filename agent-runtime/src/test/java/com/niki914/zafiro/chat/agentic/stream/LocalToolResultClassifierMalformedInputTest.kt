// 保护：工具返回数组或对象型状态字段时不抛异常，仍能识别有效失败标记并保留原始结果。
package com.niki914.zafiro.chat.agentic.stream

import com.niki914.zafiro.chat.agentic.buildin.TextToolResult
import org.junit.Assert.assertEquals
import org.junit.Test

class LocalToolResultClassifierMalformedInputTest {
    @Test
    fun objectStderrDoesNotHideExplicitFailureMessage() {
        val parsed = ParsedToolResult.decode(
            """{"ok":false,"stderr":{"details":"nested"},"message":"blocked"}"""
        )

        assertEquals(TextToolResult.Status.Failure, parsed.status)
        assertEquals("blocked", parsed.message)
    }

    @Test
    fun malformedNestedErrorDoesNotHideNonzeroExitCode() {
        val parsed = ParsedToolResult.decode(
            """{"error":{"code":[]},"exit_code":9,"stderr":"command failed"}"""
        )

        assertEquals(TextToolResult.Status.Failure, parsed.status)
        assertEquals("EXIT_CODE_9", parsed.code)
        assertEquals("command failed", parsed.message)
    }

    @Test
    fun objectErrorMessageFallsBackToStructuredCode() {
        val parsed = ParsedToolResult.decode(
            """{"error":{"code":"DENIED","message":{"reason":"nested"}}}"""
        )

        assertEquals(TextToolResult.Status.Failure, parsed.status)
        assertEquals("DENIED", parsed.message)
    }

    @Test
    fun unrecognizedStatusValuesPreserveSuccessfulPayload() {
        val raw = """{"ok":{},"exit_code":[],"data":{"rows":[1,2]}}"""
        val parsed = ParsedToolResult.decode(raw)

        assertEquals(TextToolResult.Status.Success, parsed.status)
        assertEquals(ParsedToolResult.Protocol.JsonStructured, parsed.protocol)
        assertEquals(raw, parsed.payload)
    }
}
