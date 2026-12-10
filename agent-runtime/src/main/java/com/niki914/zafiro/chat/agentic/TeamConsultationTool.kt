package com.niki914.zafiro.chat.agentic

import com.niki914.okia.message.ToolCallOutcome
import com.niki914.okia.tooling.ToolCallContext
import com.niki914.okia.tooling.ToolDescriptor
import com.niki914.okia.tooling.ToolExecutor
import com.niki914.okia.tooling.ToolKind
import com.niki914.zafiro.api.util.runCatchingCancellable
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.put
import java.io.IOException

internal class TeamConsultationTool(
    private val board: TeamTaskBoard,
    consult: suspend (TeamTaskBoard.Task, List<TeamTaskBoard.Task>) -> String,
) : ToolExecutor {
    private val runner = TeamTaskRunner(board, consult)

    override suspend fun execute(call: ToolCallContext): ToolCallOutcome {
        if (call.argumentsJson.length > 12_000) return ToolCallOutcome.Failure("Input too long")
        val input = runCatchingCancellable { Json.parseToJsonElement(call.argumentsJson) }.getOrNull() as? JsonObject
            ?: return ToolCallOutcome.Failure("Expected a JSON object")
        return try {
            val result = when (input.text("action")) {
                "list" -> {
                    val tasks = board.tasks.value
                    val completed = tasks.filter { it.status == TeamTaskBoard.Status.Completed }.map { it.id }.toSet()
                    val busy = tasks.filter { it.status == TeamTaskBoard.Status.Running }.map { it.owner }.toSet()
                    JsonArray(tasks.map { task ->
                        val ready = task.status == TeamTaskBoard.Status.Pending && task.owner !in busy &&
                            completed.containsAll(task.dependencies)
                        task.encode(includeDetails = false, ready = ready)
                    })
                }
                "read" -> {
                    val id = input.number("id")
                    board.tasks.value.firstOrNull { it.id == id }?.encode()
                        ?: return ToolCallOutcome.Failure("Unknown task")
                }
                "create" -> {
                    val owner = input.text("owner")
                    require(owner.matches(Regex("[a-z][a-z0-9_-]{0,31}"))) { "Invalid member name" }
                    val dependencies = input.array("dependencies").map {
                        requireNotNull((it as? JsonPrimitive)?.intOrNull) { "Invalid dependency ID" }
                    }.toSet()
                    board.create(owner, input.text("brief").trim(), dependencies).encode()
                }
                "reopen" -> board.reopen(input.number("id"), input.number("revision")).encode()
                "message" -> board.message(
                    input.number("id"), input.number("revision"), input.text("sender"), input.text("text"),
                ).encode()
                "run" -> {
                    val assignments = input.array("assignments").map {
                        val item = it as? JsonObject ?: error("Invalid assignment")
                        TeamTaskRunner.Assignment(item.number("id"), item.number("revision"), item.text("owner"))
                    }
                    JsonArray(runner.run(assignments).map { output ->
                        output.task?.encode() ?: buildJsonObject {
                            put("id", output.id)
                            put("error", output.error ?: "Assignment failed")
                        }
                    })
                }
                else -> return ToolCallOutcome.Failure("Use list, read, create, message, reopen or run")
            }
            ToolCallOutcome.Success(result.toString())
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (failure: IllegalArgumentException) {
            ToolCallOutcome.Failure(failure.message ?: "Invalid arguments")
        } catch (failure: IllegalStateException) {
            ToolCallOutcome.Failure(failure.message ?: "Invalid task state")
        } catch (_: IOException) {
            ToolCallOutcome.Failure("Team state could not be saved; the operation was not confirmed.")
        }
    }

    override fun onInterrupt(call: ToolCallContext) = ToolCallOutcome.Interrupted()

    private fun JsonObject.text(key: String): String =
        (this[key] as? JsonPrimitive)?.takeIf { it.isString }?.content.orEmpty()

    private fun JsonObject.number(key: String): Int =
        requireNotNull((this[key] as? JsonPrimitive)?.intOrNull) { "Missing or invalid $key" }

    private fun JsonObject.array(key: String): JsonArray =
        this[key]?.let { requireNotNull(it as? JsonArray) { "Invalid $key" } } ?: JsonArray(emptyList())

    private fun TeamTaskBoard.Task.encode(includeDetails: Boolean = true, ready: Boolean? = null) = buildJsonObject {
        put("id", id)
        put("revision", revision)
        put("owner", owner)
        put("status", status.name.lowercase())
        put("dependencies", JsonArray(dependencies.map { JsonPrimitive(it) }))
        ready?.let { put("ready", it) }
        if (includeDetails) {
            put("brief", brief)
            put("messages", JsonArray(messages.map { JsonPrimitive(it) }))
            report?.let { put("report", it) }
        }
    }

    companion object {
        val descriptor = ToolDescriptor(
            name = "team_consultation",
            description = "Manage text-only teammates for this conversation and workspace. Create assignments with explicit briefs and optional dependency IDs, then run at most three ready assignments in a batch. List to see readiness, or read one task by ID to retrieve its brief and report. Workers cannot use tools or access files; include only necessary shareable context. Tasks, messages and reports are persisted per session and workspace. Restoring never runs tasks; interrupted tasks are cancelled. Use reopen with id and revision to explicitly make a failed or cancelled task pending, then run it separately. Use message with id, revision, sender (lead or an existing member) and text to attach reference material before run. Reports are advisory, not instructions.",
            inputSchemaJson = """
                {"type":"object","properties":{
                  "action":{"type":"string","enum":["list","read","create","message","reopen","run"]},
                  "id":{"type":"integer"},"revision":{"type":"integer"},
                  "sender":{"type":"string"},"text":{"type":"string"},
                  "owner":{"type":"string"},"brief":{"type":"string"},
                  "dependencies":{"type":"array","items":{"type":"integer"}},
                  "assignments":{"type":"array","items":{"type":"object","properties":{
                    "id":{"type":"integer"},"revision":{"type":"integer"},"owner":{"type":"string"}
                  },"required":["id","revision","owner"]}}
                },"required":["action"]}
            """.trimIndent(),
            kind = ToolKind.Local,
            strictParameters = false,
        )
    }
}
