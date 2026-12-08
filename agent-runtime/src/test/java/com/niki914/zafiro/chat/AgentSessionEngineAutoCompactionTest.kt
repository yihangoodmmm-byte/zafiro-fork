// 保护：自动压缩只在该阈值触发一次；生成中先备摘要、等回合结束再写入，且不双重写入检查点。
package com.niki914.zafiro.chat

import com.niki914.okia.Okia
import com.niki914.okia.OkiaDependencies
import com.niki914.okia.conversation.ConversationEntry
import com.niki914.okia.conversation.SessionSnapshot
import com.niki914.okia.event.TurnEvent
import com.niki914.okia.loop.AgentLoop
import com.niki914.okia.loop.CompletionReason
import com.niki914.okia.loop.LoopRequest
import com.niki914.okia.loop.TurnResult
import com.niki914.okia.mcp.McpCallResult
import com.niki914.okia.mcp.McpClient
import com.niki914.okia.mcp.McpDiscoveredTool
import com.niki914.okia.mcp.McpServer
import com.niki914.okia.message.AssistantMessage
import com.niki914.okia.message.ContentBlock
import com.niki914.okia.message.Message
import com.niki914.okia.message.ToolCallOutcome
import com.niki914.okia.protocol.DeepSeekCompat
import com.niki914.okia.protocol.ProtocolCompatMapper
import com.niki914.okia.protocol.ProtocolEvent
import com.niki914.okia.protocol.RequestSnapshot
import com.niki914.okia.transport.HttpRequest
import com.niki914.okia.transport.HttpTimeouts
import com.niki914.okia.transport.SseLine
import com.niki914.zafiro.api.model.ContextCompaction
import com.niki914.zafiro.chat.compaction.Compactor
import com.niki914.zafiro.chat.compaction.ContextPruner
import com.niki914.zafiro.chat.util.SilentLoggerRule
import com.niki914.zafiro.settings.model.RuntimeLlmConfig
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test

class AgentSessionEngineAutoCompactionTest {

    @get:Rule
    val silentLogger = SilentLoggerRule()

    private val engine = AgentSessionEngine()

    @Before
    fun setUp() {
        engine.resetForTest()
    }

    @After
    fun tearDown() {
        engine.resetForTest()
    }

    @Test
    fun belowThresholdDoesNotCallTheSummaryModel() = runBlocking {
        var summaryCalls = 0
        openEngineWithHistory(
            config = compactionConfig(thresholdTokens = 90_000),
            loop = completingLoop(),
            summary = { _, _ -> summaryCalls++; "## Goal\nunused" },
        )

        val compacted = engine.compactAutomatically()

        assertFalse(compacted)
        assertEquals(0, summaryCalls)
    }

    @Test
    fun crossingTheThresholdAppendsExactlyOneCheckpoint() = runBlocking {
        var summaryCalls = 0
        openEngineWithHistory(
            config = compactionConfig(thresholdTokens = 10_000),
            loop = completingLoop(),
            summary = { _, _ -> summaryCalls++; "## Goal\ncondensed" },
        )

        assertTrue(engine.compactAutomatically())
        val history = engine.okia!!.conversation.value.history.map { it.message }
        assertTrue(ContextPruner.payloadOf(history.last()) != null)
        assertEquals(ContextCompaction.Phase.Compacted, engine.contextCompaction.value.phase)

        // 已有检查点后不再跨阈值：第二次不得再调用摘要模型，也不得追加第二个检查点
        assertFalse(engine.compactAutomatically())
        assertEquals(1, summaryCalls)
        assertEquals(history.size, engine.okia!!.conversation.value.history.size)
    }

    @Test
    fun compactionWaitsForTheActiveTurnBeforeAppending() = runBlocking {
        val loopEntered = CompletableDeferred<Unit>()
        val releaseLoop = CompletableDeferred<Unit>()
        var summaryCalls = 0
        openEngineWithHistory(
            config = compactionConfig(thresholdTokens = 10_000),
            loop = object : AgentLoop {
                override suspend fun run(
                    request: LoopRequest,
                    onEvent: suspend (TurnEvent) -> Unit,
                ): TurnResult {
                    loopEntered.complete(Unit)
                    releaseLoop.await()
                    onEvent(TurnEvent.TurnCompleted(AssistantMessage(listOf(ContentBlock.Text("ok")))))
                    return TurnResult.Completed(CompletionReason.Stop)
                }
            },
            summary = { _, _ -> summaryCalls++; "## Goal\ncondensed during stream" },
        )
        val historyBefore = engine.okia!!.conversation.value.history.size

        val turn = async { engine.stream("next question").toList() }
        withTimeout(5_000) { loopEntered.await() }

        // 回合执行中：摘要可以先跑，但不得把检查点写进正在被回合消费的历史
        val compaction = async { engine.compactAutomatically() }
        withTimeout(5_000) {
            while (summaryCalls == 0) delay(10)
        }
        assertEquals(historyBefore, engine.okia!!.conversation.value.history.size)

        releaseLoop.complete(Unit)
        turn.await()
        val compacted = withTimeout(5_000) { compaction.await() }

        assertTrue(compacted)
        val history = engine.okia!!.conversation.value.history.map { it.message }
        assertTrue(ContextPruner.payloadOf(history.last()) != null)
        assertEquals(historyBefore + 1, history.size)
    }

    private suspend fun openEngineWithHistory(
        config: RuntimeLlmConfig,
        loop: AgentLoop,
        summary: suspend (String, String) -> String,
    ) {
        installRuntimeSettingsGatewayForTest(FakeRuntimeSettingsGateway(llmConfig = config))
        engine.okiaFactory = AgentSessionEngine.OkiaFactory { _, restore, _ ->
            Okia.open(
                object : OkiaDependencies {
                    override val agentLoop = loop
                    override val protocolMapper = FakeMapper
                    override val mcpClient = NoopMcpClient
                },
                restore = restore,
            ) {
                endpoint = config.endpoint
                apiKey = "test-key"
                maxTokens = config.maxTokens
            }
        }
        engine.compactor = Compactor(summaryGenerator = { system, prompt -> summary(system, prompt) })
        engine.openSession(snapshotWithHistory())
    }

    private fun compactionConfig(thresholdTokens: Int): RuntimeLlmConfig = RuntimeLlmConfig(
        endpoint = "https://example.com/v1",
        model = "test-model",
        maxTokens = 4_000,
        contextWindowTokens = 100_000L,
        compactionThresholdTokens = thresholdTokens,
    )

    /** ~15k estimated tokens: above 10,000 tokens, below 90,000 tokens. */
    private fun snapshotWithHistory(): SessionSnapshot {
        val entries = (0 until 80).map { index ->
            val message = if (index % 2 == 0) {
                Message.User(listOf(ContentBlock.Text("question $index ".repeat(50))))
            } else {
                Message.Assistant(AssistantMessage(listOf(ContentBlock.Text("answer $index ".repeat(50)))))
            }
            ConversationEntry(
                id = "e$index",
                parentId = if (index == 0) null else "e${index - 1}",
                timestamp = index.toLong(),
                message = message,
            )
        }
        return SessionSnapshot(
            id = "auto-compaction",
            leafId = entries.last().id,
            version = 1,
            entries = entries,
        )
    }

    private fun completingLoop(): AgentLoop = object : AgentLoop {
        override suspend fun run(
            request: LoopRequest,
            onEvent: suspend (TurnEvent) -> Unit,
        ): TurnResult {
            onEvent(TurnEvent.TurnCompleted(AssistantMessage(listOf(ContentBlock.Text("ok")))))
            return TurnResult.Completed(CompletionReason.Stop)
        }
    }

    private object FakeMapper : ProtocolCompatMapper {
        override val compat = DeepSeekCompat()

        override suspend fun buildRequest(
            snapshot: RequestSnapshot,
            history: List<Message>,
        ): HttpRequest = HttpRequest(
            url = snapshot.endpoint,
            method = "POST",
            headers = emptyMap(),
            body = null,
            timeouts = HttpTimeouts(connectMs = 1000, readMs = 1000, writeMs = 1000),
        )

        override suspend fun encodeToolResult(
            call: ContentBlock.ToolCall,
            outcome: ToolCallOutcome,
        ): Message = Message.ToolResult(call.id, call.name, outcome)

        override fun parseStream(rawSseLines: Flow<SseLine>): Flow<ProtocolEvent> = emptyFlow()

        override fun useApiKey(apiKey: String): Map<String, String> = emptyMap()
    }

    private object NoopMcpClient : McpClient {
        override suspend fun discoverTools(server: McpServer): List<McpDiscoveredTool> = emptyList()
        override suspend fun callTool(
            server: McpServer,
            toolName: String,
            argumentsJson: String,
        ): McpCallResult = McpCallResult(isError = false, content = emptyList())
    }
}
