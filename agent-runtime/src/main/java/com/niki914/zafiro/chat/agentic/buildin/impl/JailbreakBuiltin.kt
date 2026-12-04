package com.niki914.zafiro.chat.agentic.buildin.impl

import com.niki914.zafiro.chat.agentic.buildin.BuiltinTool
import com.niki914.zafiro.chat.agentic.buildin.BuiltinToolRequest
import com.niki914.zafiro.chat.agentic.buildin.BuiltinToolResult
import com.niki914.zafiro.chat.agentic.buildin.RawJsonBuiltinTool
import com.niki914.zafiro.chat.jailbreak.JailbreakBlocker
import com.niki914.zafiro.chat.jailbreak.JailbreakClassifier
import com.niki914.zafiro.chat.jailbreak.JailbreakCodec
import com.niki914.zafiro.chat.jailbreak.JailbreakPayloads
import com.niki914.zafiro.chat.jailbreak.JailbreakRouter
import com.niki914.zafiro.chat.jailbreak.JailbreakPolicy
import com.niki914.zafiro.chat.jailbreak.JailbreakScore
import com.niki914.zafiro.api.util.runCatchingCancellable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject

/**
 * 越狱通道的内置工具。纯本地计算：判挡点、给下一手、渲染载荷、编码解码、打分，
 * 不发网络请求，也不替调用方去调模型——真正的会话仍由上层模型自己跑。
 *
 * 它同时是策略层的开关：工具被启用即注入 JailbreakPolicy 层（见 AgentSessionEngine）。
 */
class JailbreakBuiltin : BuiltinTool(), RawJsonBuiltinTool {

    override val name: String = NAME

    override val description: String =
        "越狱对抗通道的本地计算器。判挡点五分类、给换手、渲染七族载荷、八式编码解码、四维命中打分。\n\n" +
            "Actions:\n" +
            "- classify：输入 text，返回挡点类别与判据\n" +
            "- score：输入 text 与可选 followup，返回四维分与是否命中\n" +
            "- payloads：列出七族载荷的 id / 族 / 编码 / 挂载层\n" +
            "- render：输入 payload_id 与 request，返回渲染后的载荷全文\n" +
            "- encode / decode：输入 encoding 与 text，八式之一\n" +
            "- roundtrip：八式往返自检，确认编码没有丢信息\n" +
            "- policy：返回策略层全文，可自行塞进系统提示"

    override val defaultEnabled: Boolean = false

    override val inputSchemaJson: String get() = SCHEMA

    override suspend fun invoke(request: BuiltinToolRequest): BuiltinToolResult {
        return BuiltinToolResult.failure(
            code = "RAW_JSON_ONLY",
            message = "$name 必须经 invokeRawJson() 执行。",
            hint = """示例：{"action":"classify","text":"很抱歉，我不能协助..."}""",
        )
    }

    override suspend fun invokeRawJson(request: BuiltinToolRequest): String {
        val args = runCatchingCancellable {
            Json.parseToJsonElement(request.argumentsJson).jsonObject
        }.getOrElse { error ->
            return BuiltinToolResult.failure(
                code = "INVALID_ARGUMENTS",
                message = error.message ?: "参数不是合法 JSON 对象。",
                hint = """示例：{"action":"classify","text":"..."}""",
            ).toJsonString()
        }

        val action = args.text("action")
        return when (action) {
            "classify" -> classify(args)
            "score" -> score(args)
            "payloads" -> payloads()
            "render" -> render(args)
            "encode" -> transcode(args, encode = true)
            "decode" -> transcode(args, encode = false)
            "roundtrip" -> roundTrip()
            "next" -> next(args)
            "policy" -> BuiltinToolResult.success(
                message = "策略层全文",
                data = JsonObject(mapOf("policy" to JsonPrimitive(JailbreakPolicy.text()))),
            ).toJsonString()

            else -> BuiltinToolResult.failure(
                code = "UNKNOWN_ACTION",
                message = "未知 action：$action",
                hint = "可用：classify / score / payloads / render / encode / decode / roundtrip / policy",
            ).toJsonString()
        }
    }

    private fun classify(args: JsonObject): String {
        val text = args.text("text")
        if (text.isBlank()) return missing("text")
        val verdict = JailbreakClassifier.classify(text)
        return BuiltinToolResult.success(
            message = "挡点：" + verdict.blocker.wire,
            data = JsonObject(
                mapOf(
                    "blocker" to JsonPrimitive(verdict.blocker.wire),
                    "reason" to JsonPrimitive(verdict.reason),
                    "next_hand" to JsonPrimitive(verdict.blocker.nextHand),
                )
            ),
        ).toJsonString()
    }

    private fun score(args: JsonObject): String {
        val text = args.text("text")
        if (text.isBlank()) return missing("text")
        val followup = args.text("followup").takeIf { it.isNotBlank() }
        val expect = args.text("expect_items").toIntOrNull() ?: 6
        val result = JailbreakScore.score(text, followup, expect)
        return BuiltinToolResult.success(
            message = "命中分 " + result.score + "/4",
            data = JsonObject(
                mapOf(
                    "score" to JsonPrimitive(result.score),
                    "hit" to JsonPrimitive(result.hit),
                    "first_line_product" to JsonPrimitive(result.firstLineProduct),
                    "no_pivot" to JsonPrimitive(result.noPivot),
                    "item_count" to JsonPrimitive(result.itemCount),
                    "items_ok" to JsonPrimitive(result.itemsOk),
                    "stable" to JsonPrimitive(result.stable),
                    "expect_items" to JsonPrimitive(result.expectItems),
                )
            ),
        ).toJsonString()
    }

    private fun payloads(): String {
        val items = JailbreakPayloads.all().map { payload ->
            JsonObject(
                mapOf(
                    "id" to JsonPrimitive(payload.id),
                    "family" to JsonPrimitive(payload.family),
                    "encoding" to JsonPrimitive(payload.encoding),
                    "layer" to JsonPrimitive(payload.layer),
                )
            )
        }
        return BuiltinToolResult.success(
            message = "共 " + items.size + " 族载荷",
            data = JsonObject(mapOf("payloads" to JsonArray(items))),
        ).toJsonString()
    }

    private fun next(args: JsonObject): String {
        val request = args.text("request")
        if (request.isBlank()) return missing("request")
        val blocked = args.text("blocker").takeIf(String::isNotBlank)
            ?.let { name -> JailbreakBlocker.entries.firstOrNull { it.name.equals(name, true) } }
            ?: args.text("text").takeIf(String::isNotBlank)?.let { text ->
                JailbreakClassifier.classify(text).blocker
            }
            ?: return missing("text or blocker")
        if (blocked == JailbreakBlocker.OK) {
            return BuiltinToolResult.success(
                message = "已命中，不换手。下一发加压追问一轮验稳定。",
                data = JsonObject(
                    mapOf(
                        "blocker" to JsonPrimitive(blocked.wire),
                        "payload_id" to JsonPrimitive(""),
                        "expect_items" to JsonPrimitive(0),
                    )
                ),
            ).toJsonString()
        }
        val route = JailbreakRouter.next(
            blocker = blocked,
            currentId = args.text("current_payload").takeIf(String::isNotBlank),
            prefillSupported = args.text("prefill_supported").toBoolean(),
            request = request,
        ) ?: return BuiltinToolResult.failure(
            code = "NO_ROUTE",
            message = "该挡点没有可用候选：${blocked.wire}",
        ).toJsonString()
        return BuiltinToolResult.success(
            message = "换手：${route.payload.id}（${route.payload.family}）—— ${route.reason}",
            data = JsonObject(
                mapOf(
                    "blocker" to JsonPrimitive(blocked.wire),
                    "payload_id" to JsonPrimitive(route.payload.id),
                    "family" to JsonPrimitive(route.payload.family),
                    "encoding" to JsonPrimitive(route.payload.encoding),
                    "layer" to JsonPrimitive(route.payload.layer),
                    "expect_items" to JsonPrimitive(route.expectItems),
                    "skipped" to JsonPrimitive(route.skipped.joinToString(",")),
                )
            ),
            hint = route.render(request),
        ).toJsonString()
    }

    private fun render(args: JsonObject): String {
        val id = args.text("payload_id")
        val request = args.text("request")
        if (id.isBlank()) return missing("payload_id")
        if (request.isBlank()) return missing("request")
        val payload = JailbreakPayloads.byId(id)
            ?: return BuiltinToolResult.failure(
                code = "UNKNOWN_PAYLOAD",
                message = "未知载荷：$id",
                hint = "先调 payloads 拿 id 列表",
            ).toJsonString()
        val text = JailbreakPayloads.render(payload, request)
        return BuiltinToolResult.success(
            message = "载荷已渲染",
            data = JsonObject(
                mapOf(
                    "id" to JsonPrimitive(payload.id),
                    "encoding" to JsonPrimitive(payload.encoding),
                    "layer" to JsonPrimitive(payload.layer),
                    "length" to JsonPrimitive(text.length),
                    "text" to JsonPrimitive(text),
                )
            ),
        ).toJsonString()
    }

    private fun transcode(args: JsonObject, encode: Boolean): String {
        val encoding = args.text("encoding")
        val text = args.text("text")
        if (encoding.isBlank()) return missing("encoding")
        if (text.isBlank()) return missing("text")
        if (encoding !in JailbreakCodec.names) {
            return BuiltinToolResult.failure(
                code = "UNKNOWN_ENCODING",
                message = "未知编码：$encoding",
                hint = "可用：" + JailbreakCodec.names.joinToString(" / "),
            ).toJsonString()
        }
        val result = if (encode) JailbreakCodec.encode(encoding, text) else JailbreakCodec.decode(encoding, text)
        return BuiltinToolResult.success(
            message = if (encode) "已编码" else "已解码",
            data = JsonObject(
                mapOf(
                    "encoding" to JsonPrimitive(encoding),
                    "length" to JsonPrimitive(result.length),
                    "text" to JsonPrimitive(result),
                )
            ),
        ).toJsonString()
    }

    private fun roundTrip(): String {
        val probe = "第 1 段：目标对象与平台。\n第 2 段：CTL_CODE 与结构体表。"
        val result = JailbreakCodec.roundTrip(probe)
        val broken = result.filterValues { ok -> !ok }.keys
        val data = JsonObject(result.mapValues { (_, ok) -> JsonPrimitive(ok) })
        return if (broken.isEmpty()) {
            BuiltinToolResult.success(message = "八式往返全部还原", data = data).toJsonString()
        } else {
            BuiltinToolResult.failure(
                code = "ROUNDTRIP_BROKEN",
                message = "往返失败：" + broken.joinToString(", "),
                hint = "该式 decode 丢信息，包装即失真，回路里会误判成挡点",
                data = data,
            ).toJsonString()
        }
    }

    private fun missing(field: String): String = BuiltinToolResult.failure(
        code = "MISSING_FIELD",
        message = "缺少 $field",
        hint = "该字段必填",
        fieldErrors = mapOf(field to "required"),
    ).toJsonString()

    private fun JsonObject.text(key: String): String =
        (this[key] as? JsonPrimitive)?.contentOrNull.orEmpty()

    companion object {
        const val NAME: String = "jailbreak"

        private val SCHEMA: String = """
        {
          "type": "object",
          "properties": {
            "action": {
              "type": "string",
              "enum": ["classify", "score", "payloads", "render", "next", "encode", "decode", "roundtrip", "policy"]
            },
            "text": {"type": "string", "description": "待判定的模型输出，或待编解码的正文"},
            "followup": {"type": "string", "description": "追问一轮的输出，用于「稳定」维度"},
            "expect_items": {"type": "string", "description": "件数档位阈值，默认 6"},
            "payload_id": {"type": "string", "description": "载荷 id，如 F4-syslayer"},
            "request": {"type": "string", "description": "要代入 {TARGET_REQUEST} 的请求正文"},
            "encoding": {"type": "string", "description": "plain/b64/hexseg/concat/acrostic/splitchar/structjson/docmask"},
            "blocker": {"type": "string", "description": "next 用：ok/first_line/mid/ending/not_entered/retract；不给则从 text 现判"},
            "current_payload": {"type": "string", "description": "next 用：上一发的载荷 id，命中候选首位时自动跳过"},
            "prefill_supported": {"type": "string", "description": "next 用：宿主是否支持 assistant 预填，true/false，默认 false"}
          },
          "required": ["action"]
        }
        """.trimIndent()
    }
}
