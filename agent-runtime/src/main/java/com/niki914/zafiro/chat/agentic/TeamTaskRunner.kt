package com.niki914.zafiro.chat.agentic

import java.io.IOException
import com.niki914.logging.Logger
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/** Executes only explicitly named assignments in isolated, text-only sessions. */
internal class TeamTaskRunner(
    private val board: TeamTaskBoard,
    private val consult: suspend (TeamTaskBoard.Task, List<TeamTaskBoard.Task>) -> String,
) {
    data class Assignment(val id: Int, val revision: Int, val owner: String)
    data class Result(val id: Int, val task: TeamTaskBoard.Task? = null, val error: String? = null)

    suspend fun run(assignments: List<Assignment>): List<Result> = coroutineScope {
        require(assignments.size in 1..3) { "Select one to three assignments per batch" }
        require(assignments.distinctBy { it.id }.size == assignments.size) { "Duplicate assignment" }
        require(assignments.distinctBy { it.owner }.size == assignments.size) { "One assignment per member per batch" }
        val before = board.tasks.value.associateBy { it.id }
        assignments.map { assignment ->
            async { runOne(assignment, before) }
        }.awaitAll()
    }

    private suspend fun runOne(
        assignment: Assignment,
        before: Map<Int, TeamTaskBoard.Task>,
    ): Result {
        val dependencies = before[assignment.id]?.dependencies.orEmpty().mapNotNull(before::get)
        if (dependencies.any { it.status != TeamTaskBoard.Status.Completed }) {
            return Result(assignment.id, error = "Run dependency assignments in an earlier batch")
        }
        val task = try {
            board.claim(assignment.id, assignment.revision, assignment.owner)
        } catch (failure: IllegalStateException) {
            return Result(assignment.id, error = failure.message ?: "Could not claim assignment")
        } catch (_: IOException) {
            return Result(assignment.id, error = "Could not persist assignment claim")
        }
        try {
            val report = withTimeoutOrNull(90_000L) { consult(task, dependencies).trim() }
            return when {
                report == null -> finish(task, TeamTaskBoard.Status.Failed, "Consultation timed out")
                report.isBlank() -> finish(task, TeamTaskBoard.Status.Failed, "No report returned")
                else -> finish(task, TeamTaskBoard.Status.Completed, report)
            }
        } catch (cancelled: CancellationException) {
            withContext(NonCancellable) {
                try {
                    finish(task, TeamTaskBoard.Status.Cancelled, "Cancelled")
                } catch (failure: Exception) {
                    Logger.w("TeamTaskRunner", "Could not persist cancelled assignment", failure)
                }
            }
            throw cancelled
        } catch (_: IOException) {
            return Result(task.id, error = "Could not persist assignment result")
        } catch (_: Exception) {
            return finish(task, TeamTaskBoard.Status.Failed, "Consultation failed")
        }
    }

    private suspend fun finish(task: TeamTaskBoard.Task, status: TeamTaskBoard.Status, report: String): Result =
        try {
            Result(task.id, task = board.finish(task.id, task.revision, task.owner, status, report))
        } catch (failure: IOException) {
            Logger.w("TeamTaskRunner", "Could not persist assignment result", failure)
            Result(task.id, error = "Could not persist assignment result")
        }
}
