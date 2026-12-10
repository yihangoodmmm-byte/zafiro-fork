package com.niki914.zafiro.chat.agentic

import com.niki914.logging.Logger
import com.niki914.okia.message.ContentBlock
import com.niki914.okia.message.ToolCallOutcome
import com.niki914.okia.tooling.ToolCallContext
import com.niki914.okia.tooling.ToolExecutor
import com.niki914.zafiro.api.AgentControl
import com.niki914.zafiro.api.util.runCatchingCancellable
import com.niki914.zafiro.chat.LocalTool
import com.niki914.zafiro.chat.ResolvedTools
import com.niki914.zafiro.chat.agentic.buildin.BuiltinToolExecutor
import com.niki914.zafiro.chat.agentic.buildin.BuiltinToolResult
import com.niki914.zafiro.chat.agentic.buildin.StepCheck
import com.niki914.zafiro.chat.agentic.buildin.TextToolResult
import com.niki914.zafiro.chat.agentic.buildin.TextToolResultCodec
import com.niki914.zafiro.chat.agentic.python.CustomPyToolExecutor
import com.niki914.zafiro.chat.agentic.stream.ParsedToolResult
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.longOrNull

/**
 * OKIA ToolExecutor 适配：把 Zafiro 本地工具（builtin + py）的执行接到
 * OKIA 工具循环。取消与线程中断向上传播，工具结果映射为 ToolCallOutcome：
 * - 结果 JSON（BuiltinToolResult / CustomPyToolExecutor 输出）按 "ok" 字段拆解
 *   Success / Failure；文本协议结果（TextResultBuiltinTool）经
 *   TextToolResultCodec 拆解
 * - onInterrupt：本地工具未被框架调用（okia §8.18 Q1），实现为 Interrupted
 * - py_meta_tools write 成功且 enabled 时：注册进 inline 表并回调 host
 *   （D20 回合内注册：RealAgentLoop 每段现取 registry.snapshot()，同回合
 *   下一轮模型请求即可见新工具）
 * Design source: okia ToolExecutor 契约。
 */
class LocalToolExecutor(
    private val builtinToolExecutor: BuiltinToolExecutor = BuiltinToolExecutor(),
    private val customPyToolExecutor: CustomPyToolExecutor = CustomPyToolExecutor(),
    private val currentTools: () -> ResolvedTools?,
    private val inlineCustomPyTools: MutableMap<String, LocalTool.Py> = mutableMapOf(),
    private val onCustomPyToolWritten: suspend (LocalTool.Py) -> Unit = {},
    private val tenantId: String = "",
    private val agentControlProvider: (() -> AgentControl?)? = null,
    private val workspacePathProvider: () -> String? = { null },
) : ToolExecutor {

    private companion object {
        const val LOG_TAG = "niki914_zafiro_LocalToolExecutor"
        const val PY_META_TOOLS_NAME = "py_meta_tools"
        val CUSTOM_PY_TOOL_NAME_PATTERN = Regex("""^[a-z][a-z0-9_]{0,63}$""")
    }

    private val callLedger = ToolCallLedger(tenantId.ifBlank { "executor-local" })

    override suspend fun execute(call: ToolCallContext): ToolCallOutcome {
        return when (val result = callLedger.execute(call.id, call.name, call.argumentsJson) { executeOnce(call) }) {
            is ToolCallLedger.Result.Output -> decodeOutcome(result.raw)
            is ToolCallLedger.Result.Refused -> ToolCallOutcome.Failure(
                message = result.message,
                content = BuiltinToolResult.failure(result.code, result.message).toJsonString(),
            )
        }
    }

    private suspend fun executeOnce(call: ToolCallContext): String {
        val control = agentControlProvider?.invoke()
        val workspacePath = workspacePathProvider()
        val context = if (tenantId.isNotBlank() || control != null || workspacePath != null) {
            AgentTenantContext(tenantId = tenantId, agentControl = control, workspacePath = workspacePath)
        } else {
            null
        }
        val raw = if (context != null) {
            withContext(context) {
                executeLocal(name = call.name, argumentsJson = call.argumentsJson)
            }
        } else {
            executeLocal(name = call.name, argumentsJson = call.argumentsJson)
        }
        if (call.name == PY_META_TOOLS_NAME) {
            registerInlinePyIfWritten(call, raw)
        }
        return raw
    }

    // TODO: 如果工具执行过程中已有部分流式输出，中断时应保留并拼接部分输出（如 "$partial\n\n[Tool execution was interrupted by user.]"）
    override fun onInterrupt(call: ToolCallContext): ToolCallOutcome =
        ToolCallOutcome.Interrupted(content = "Tool execution was interrupted by user.")

    // ── 本地执行（builtin / py 路由）──────────────────────────────────

    private suspend fun executeLocal(name: String, argumentsJson: String): String {
        val startedAtMs = System.currentTimeMillis()
        Logger.i(
            LOG_TAG,
            "local tool start name=$name argsLength=${argumentsJson.length}"
        )
        val tools = currentTools()
        val builtinTool = tools
            ?.builtinTools
            .orEmpty()
            .filterIsInstance<LocalTool.Builtin>()
            .firstOrNull { it.name == name }
        if (builtinTool != null) {
            return builtinToolExecutor.execute(
                tool = builtinTool.tool,
                argumentsJson = argumentsJson,
            ).also { result ->
                Logger.i(
                    LOG_TAG,
                    "local tool done name=$name kind=builtin resultLength=${result.length} " +
                            "elapsedMs=${System.currentTimeMillis() - startedAtMs}"
                )
            }
        }

        val customPyTool = tools
            ?.customPyTools
            .orEmpty()
            .filterIsInstance<LocalTool.Py>()
            .firstOrNull { it.name == name }
            ?: inlineCustomPyTools[name]
        if (customPyTool != null) {
            return customPyToolExecutor.execute(customPyTool, argumentsJson)
                .let { StepCheck.withoutReceipt(name, it) }.also { result ->
                Logger.i(
                    LOG_TAG,
                    "local tool done name=$name kind=py resultLength=${result.length} " +
                            "elapsedMs=${System.currentTimeMillis() - startedAtMs}"
                )
            }
        }

        Logger.w(
            LOG_TAG,
            "local tool not executable name=$name " +
                    "elapsedMs=${System.currentTimeMillis() - startedAtMs}"
        )
        return BuiltinToolResult.failure(
            code = "LOCAL_TOOL_NOT_EXECUTABLE",
            message = "Local tool '$name' is not executable in current runtime.",
            hint = "Check builtin_tool_flags or py_meta_tools configuration.",
        ).toJsonString()
    }

    // ── 结果 → ToolCallOutcome 拆解 ────────────────────────────────────────

    private fun decodeOutcome(raw: String): ToolCallOutcome {
        val json = parseObject(raw)
        if (json != null) {
            // JSON 结构化错误判定复用统一解码器（error.code / ok=false / 非零
            // exit_code，覆盖 Hermes 风格 terminal 结果）；无错误标记 = 成功
            val parsed = ParsedToolResult.decodeJson(raw, json)
            return if (parsed.status == TextToolResult.Status.Failure) {
                ToolCallOutcome.Failure(
                    message = parsed.message ?: parsed.code ?: "Tool failed.",
                    content = raw,
                )
            } else {
                // 检查工具结果是否包含图片引用（如 view_image）
                val images = extractImagesFromResult(json)
                ToolCallOutcome.Success(content = raw, images = images)
            }
        }
        // 非 JSON：文本协议工具结果（#!tool-result 头）
        val text = TextToolResultCodec.decode(raw)
        if (text != null) {
            return when (text.status) {
                TextToolResult.Status.Success -> ToolCallOutcome.Success(content = raw)
                TextToolResult.Status.Failure -> ToolCallOutcome.Failure(
                    message = text.message ?: text.code ?: "Tool failed.",
                    content = raw,
                )
            }
        }
        // 未知格式保留原文，由模型读取。
        return ToolCallOutcome.Success(content = raw)
    }

    private fun parseObject(raw: String): JsonObject? =
        runCatchingCancellable { Json.parseToJsonElement(raw) as? JsonObject }.getOrNull()

    // ── 图片引用提取 ──────────────────────────────────────────────────────────

    /** 从 image 或 data.image 字段中提取图片引用。 */
    private fun extractImagesFromResult(json: JsonObject): List<ContentBlock.Image> {
        // 支持 {"image": {"path": ..., "mime_type": ...}} 格式
        val imageObj = json["image"] as? JsonObject
            ?: (json["data"] as? JsonObject)?.get("image") as? JsonObject
            ?: return emptyList()
        val path = (imageObj["path"] as? JsonPrimitive)?.contentOrNull
            ?: return emptyList()
        val mimeType =
            (imageObj["mime_type"] as? JsonPrimitive)?.contentOrNull
                ?: "image/jpeg"
        return listOf(ContentBlock.Image(path, mimeType))
    }

    // ── py_meta_tools write 回合内注册（D20）────────────────────────────────

    private suspend fun registerInlinePyIfWritten(call: ToolCallContext, raw: String) {
        val result = parseObject(raw) ?: return
        if ((result["ok"] as? JsonPrimitive)?.booleanOrNull != true) return
        val data = result["data"] as? JsonObject ?: return
        val args = parseObject(call.argumentsJson) ?: return
        if ((args["action"] as? JsonPrimitive)?.contentOrNull != "write") return
        val name = (data["name"] as? JsonPrimitive)?.contentOrNull?.trim().orEmpty()
        if (!name.matches(CUSTOM_PY_TOOL_NAME_PATTERN)) return
        val code = (args["code"] as? JsonPrimitive)?.contentOrNull.orEmpty()
        if (code.isBlank()) return
        val enabled = (data["enabled"] as? JsonPrimitive)?.booleanOrNull ?: true
        if (!enabled) {
            inlineCustomPyTools.remove(name)
            return
        }
        val tool = LocalTool.Py(
            name = name,
            description = (data["description"] as? JsonPrimitive)?.contentOrNull.orEmpty(),
            code = code,
            inputSchemaJson = (data["schema_json"] as? JsonPrimitive)?.contentOrNull,
            timeoutMs = (data["timeout_ms"] as? JsonPrimitive)?.longOrNull ?: 30_000L,
        )
        if (currentTools()?.builtinTools.orEmpty().any { it.name == name }) {
            Logger.w(LOG_TAG, "custom tool conflicts with builtin name=$name")
            return
        }
        // host 注册回调（LLMController → OkiaConfig.toolRegistry）
        runCatchingCancellable {
            onCustomPyToolWritten(tool)
            inlineCustomPyTools[name] = tool
        }.onFailure { throwable ->
            Logger.w(
                LOG_TAG,
                "onCustomPyToolWritten failed name=$name error=${throwable.message}"
            )
        }
    }
}