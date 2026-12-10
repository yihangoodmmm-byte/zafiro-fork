package com.niki914.zafiro.repo

import com.niki914.store.StoreDescriptorRegistry
import com.niki914.zafiro.chat.agentic.ToolExecutionPreflight
import com.niki914.zafiro.chat.agentic.buildin.BuiltinToolRegistry
import com.niki914.zafiro.chat.agentic.python.CustomPyToolHarness
import com.niki914.zafiro.chat.agentic.python.PyRuntime
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import com.niki914.zafiro.settings.model.RuntimeCustomPyTool as CustomPyTool
import com.niki914.zafiro.settings.model.RuntimeToolValidation as ToolValidation
import com.niki914.zafiro.settings.model.RuntimeToolValidationOrigin as ToolValidationOrigin

class CustomPyToolApi internal constructor(
    private val repo: XRepo,
    private val preflight: ToolExecutionPreflight = ToolExecutionPreflight(
        listExecutionRules = { repo.executionRules.list() },
    ),
    private val builtinToolRegistry: BuiltinToolRegistry = BuiltinToolRegistry.default(),
) {
    suspend fun list(): List<CustomPyTool> {
        return ToolSettingsCodec.parseCustomPyTools(repo.readJson(StoreDescriptorRegistry.TOOLS_PY_ID))
    }

    suspend fun get(name: String): CustomPyTool? {
        return list().firstOrNull { it.name == name }
    }

    suspend fun save(tool: CustomPyTool, overwrite: Boolean = true): ToolValidation? {
        validate(tool, overwrite)?.let { return it }
        val normalized = tool.normalized()
        repo.updateJson(StoreDescriptorRegistry.TOOLS_PY_ID) { json ->
            val tools = ToolSettingsCodec.parseCustomPyTools(json)
            val updated = if (tools.any { it.name == normalized.name }) {
                tools.map { if (it.name == normalized.name) normalized else it }
            } else {
                tools + normalized
            }
            ToolSettingsCodec.encodeCustomPyTools(updated)
        }
        return null
    }

    suspend fun delete(name: String) {
        repo.updateJson(StoreDescriptorRegistry.TOOLS_PY_ID) { json ->
            ToolSettingsCodec.encodeCustomPyTools(
                ToolSettingsCodec.parseCustomPyTools(json).filterNot { it.name == name })
        }
    }

    suspend fun setEnabled(name: String, enabled: Boolean) {
        repo.updateJson(StoreDescriptorRegistry.TOOLS_PY_ID) { json ->
            ToolSettingsCodec.encodeCustomPyTools(
                ToolSettingsCodec.parseCustomPyTools(json).map { tool ->
                    if (tool.name == name) tool.copy(enabled = enabled) else tool
                },
            )
        }
    }

    /**
     * 签名反射（纯读，不写盘）：提取 main 的基本类型标注与 docstring。
     * 供上游自由编排顺序与取消——反射与写盘之间没有任何副作用，
     * 因此取消掉这次调用等于这次保存从未发生。
     *
     * 失败时区分来源：脚本结构化报错与"代码没跑完"算代码问题，
     * worker 不可用、客户端超时、返回不是 JSON 算应用内部问题。
     */
    suspend fun introspect(code: String): CustomPyToolIntrospection {
        val executed = try {
            PyRuntime.exec(CustomPyToolHarness.buildIntrospection(code), INTROSPECTION_TIMEOUT_MS)
        } catch (e: CancellationException) {
            throw e
        } catch (t: Throwable) {
            // worker 不可用 / 客户端超时 / Binder 异常：应用侧问题，非用户代码问题
            return CustomPyToolIntrospection(
                error = t.message ?: "Python signature check failed.",
                origin = ToolValidationOrigin.Internal,
            )
        }
        if (executed.timedOut) {
            // worker 侧 join 超时（解释器还活着，是这段代码自己没有返回）：代码侧问题
            return CustomPyToolIntrospection(
                error = "Signature check timed out. The tool code must return promptly.",
                origin = ToolValidationOrigin.Code,
            )
        }
        val output = executed.output
        val json = try {
            Json.parseToJsonElement(output.trim()).jsonObject
        } catch (_: Exception) {
            return CustomPyToolIntrospection(
                error = "Unexpected signature check output: ${output.take(200)}",
                origin = ToolValidationOrigin.Internal,
            )
        }
        json["error"]?.jsonPrimitive?.contentOrNull?.let { type ->
            val line = json["line"]?.jsonPrimitive?.longOrNull
            val message = json["message"]?.jsonPrimitive?.contentOrNull ?: "Invalid tool code."
            // 脚本结构化报错：语法错误、缺 main、注解缺失、顶层代码抛异常 —— 代码侧问题
            return CustomPyToolIntrospection(
                error = if (line != null) "$message (line $line)" else message,
                origin = ToolValidationOrigin.Code,
            )
        }
        return CustomPyToolIntrospection(
            description = json["description"]?.jsonPrimitive?.contentOrNull.orEmpty(),
            schemaJson = json["schema"]?.jsonObject?.toString().orEmpty(),
        )
    }

    suspend fun validate(tool: CustomPyTool, overwrite: Boolean = true): ToolValidation? {
        val normalized = tool.normalized()
        if (!NAME_PATTERN.matches(normalized.name)) {
            return ToolValidation(
                field = "name",
                message = "Name must match py_[a-z][a-z0-9_] (the py_ prefix is added automatically).",
            )
        }
        if (normalized.name.removePrefix(PY_PREFIX) in
            builtinToolRegistry.all().map { it.name }.toSet()
        ) {
            return ToolValidation("name", "Reserved builtin tool name.")
        }
        if (normalized.code.isBlank()) {
            return ToolValidation("code", "Required field 'code' is missing.")
        }
        if (normalized.timeoutMs !in 1_000L..CustomPyTool.MAX_CUSTOM_PY_TOOL_TIMEOUT_MS) {
            return ToolValidation("timeout_ms", "Must be between 1000 and 120000.")
        }
        val decision = preflight.evaluate(normalized.code, toolName = normalized.name)
        if (!decision.allowed) {
            return ToolValidation("code", decision.reason)
        }
        if (!overwrite && list().any { it.name == normalized.name }) {
            return ToolValidation("name", "Already exists in custom_py_tools.")
        }
        return null
    }

    private fun CustomPyTool.normalized(): CustomPyTool {
        return copy(
            name = name.trim(),
            code = code.trim(),
            description = description.trim(),
        )
    }

    companion object {
        private const val PY_PREFIX = "py_"
        private const val INTROSPECTION_TIMEOUT_MS = 30_000L
        private val NAME_PATTERN = Regex("^py_[a-z][a-z0-9_]{0,63}$")
    }
}

/**
 * 签名反射结果：成功时带 description/schemaJson，失败时带 [error] 与 [origin]。
 */
data class CustomPyToolIntrospection(
    val description: String? = null,
    val schemaJson: String? = null,
    val error: String? = null,
    val origin: ToolValidationOrigin = ToolValidationOrigin.Code,
)
