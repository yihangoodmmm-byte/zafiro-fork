package com.niki914.zafiro.chat.agentic

import kotlinx.serialization.Serializable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** One board per team. Completing a dependency makes tasks eligible; it never starts a worker. */
internal class TeamTaskBoard(
    initialTasks: List<Task> = emptyList(),
    private val persist: (List<Task>) -> Unit = {},
) {
    @Serializable
    enum class Status { Pending, Running, Completed, Failed, Cancelled }

    @Serializable
    data class Task(
        val id: Int,
        val revision: Int,
        val owner: String,
        val brief: String,
        val dependencies: Set<Int>,
        val status: Status = Status.Pending,
        val report: String? = null,
        val messages: List<String> = emptyList(),
    )

    private val lock = Mutex()
    private val mutableTasks = MutableStateFlow(initialTasks.map { task ->
        if (task.status == Status.Running) task.copy(
            revision = task.revision + 1, status = Status.Cancelled, report = "Interrupted before session restore",
        ) else task
    })
    val tasks = mutableTasks.asStateFlow()

    init {
        if (mutableTasks.value != initialTasks) persist(mutableTasks.value)
    }

    suspend fun create(owner: String, brief: String, dependencies: Set<Int>): Task = lock.withLock {
        val current = mutableTasks.value
        require(current.size < 24) { "Team task limit reached" }
        require(owner.matches(Regex("[a-z][a-z0-9_-]{0,31}")) && brief.length in 1..8_000) { "Invalid task owner or brief" }
        require(dependencies.all { id -> current.any { it.id == id } }) { "Unknown dependency" }
        val task = Task(current.size + 1, 1, owner, brief, dependencies.toSet())
        persist(current + task)
        mutableTasks.value = current + task
        task
    }

    suspend fun claim(id: Int, revision: Int, owner: String): Task = update(id, revision) { task, current ->
        check(task.owner == owner && task.status == Status.Pending) { "Task cannot be claimed by this member" }
        check(current.none { it.owner == owner && it.status == Status.Running }) { "Member already has a running task" }
        check(task.dependencies.all { dependency -> current.any { it.id == dependency && it.status == Status.Completed } }) {
            "Task dependencies are not complete"
        }
        task.copy(status = Status.Running)
    }

    suspend fun finish(id: Int, revision: Int, owner: String, status: Status, report: String): Task =
        update(id, revision) { task, _ ->
            check(task.owner == owner && task.status == Status.Running) { "Task is not running for this member" }
            require(status == Status.Completed || status == Status.Failed || status == Status.Cancelled)
            task.copy(status = status, report = report.take(8_000))
        }

    suspend fun reopen(id: Int, revision: Int): Task = update(id, revision) { task, _ ->
        check(task.status == Status.Cancelled || task.status == Status.Failed) { "Only interrupted or failed tasks can be reopened" }
        task.copy(status = Status.Pending)
    }

    suspend fun message(id: Int, revision: Int, sender: String, text: String): Task = update(id, revision) { task, current ->
        require(sender == "lead" || current.any { it.owner == sender }) { "Unknown sender" }
        require(text.isNotBlank() && text.length <= 2_000) { "Message must contain 1 to 2000 characters" }
        check(task.status != Status.Running) { "Send messages before running the assignment" }
        check(task.messages.size < 16) { "Task message limit reached" }
        task.copy(messages = task.messages + "$sender: $text")
    }

    private suspend fun update(id: Int, revision: Int, transform: (Task, List<Task>) -> Task): Task = lock.withLock {
        val current = mutableTasks.value
        val task = current.firstOrNull { it.id == id } ?: error("Unknown task")
        check(task.revision == revision) { "Task revision changed" }
        val next = transform(task, current).copy(revision = revision + 1)
        val updated = current.map { if (it.id == id) next else it }
        persist(updated)
        mutableTasks.value = updated
        next
    }
}
