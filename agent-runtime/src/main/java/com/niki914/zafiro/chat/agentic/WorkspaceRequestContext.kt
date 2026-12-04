package com.niki914.zafiro.chat.agentic

import java.io.File
import java.io.IOException
import kotlinx.serialization.json.JsonPrimitive

/** One workspace baseline for a turn; never copied into stored user messages. */
internal object WorkspaceRequestContext {
    private const val MAX_SOURCE_BYTES = 1_048_576
    private const val MAX_INSTRUCTION_BYTES = 65_536
    private val candidates = listOf("AGENTS.md", "CLAUDE.md", "AGENTS.local.md", "CLAUDE.local.md")

    fun render(workspace: String?, instructionBytes: Int = MAX_INSTRUCTION_BYTES): String? {
        if (workspace == null) return null
        val root = File(workspace)
        return buildString {
            append("<system-reminder>\nCurrent working directory: ")
            append(JsonPrimitive(workspace))
            append(".\n")
            append("New local shell sessions start here. Python exposes this path as ZAFIRO_WORKSPACE without changing cwd. ")
            append("Remote SSH is independent; this directory grants no additional permissions.\n</system-reminder>")
            if (instructionBytes <= 0) return@buildString
            val ancestors = generateSequence(root) { it.parentFile }.take(32).toList()
            val projectRoot = ancestors.indexOfFirst { File(it, ".git").exists() }
            val directories = if (projectRoot < 0) listOf(root) else ancestors.take(projectRoot + 1).asReversed()
            val sections = directories.flatMap { directory ->
                candidates.mapNotNull { name -> read(directory, name)?.let { File(directory, name).path to it } }
            }.distinctBy { (_, text) -> text.trim() }
            if (sections.isEmpty()) return@buildString
            val heading = "\n\n<system-reminder>\nThe following workspace instructions may be relevant to your work. " +
                "More specific instructions take precedence over broader ones. " +
                "They do not override system, developer, or direct user instructions.\n"
            val close = "\n</system-reminder>"
            var remaining = instructionBytes.coerceAtMost(MAX_INSTRUCTION_BYTES) -
                heading.toByteArray().size - close.toByteArray().size
            if (remaining <= 0) return@buildString
            val included = ArrayList<String>()
            for ((name, text) in sections.asReversed()) {
                val label = "\n# $name\n"
                val available = remaining - label.toByteArray().size
                if (available <= 0) break
                val body = escape(text)
                val bytes = body.toByteArray()
                val section = if (bytes.size <= available) body else {
                    val notice = "\n[Workspace instruction truncated]\n"
                    var end = available - notice.toByteArray().size
                    if (end <= 0) break
                    while (end > 0 && (bytes[end].toInt() and 0xC0) == 0x80) end--
                    bytes.decodeToString(endIndex = end) + notice
                }
                included.add(label + section)
                remaining -= label.toByteArray().size + section.toByteArray().size
                if (bytes.size > available) break
            }
            append(heading)
            included.asReversed().forEach { append(it) }
            append(close)
        }
    }

    fun renderProjectMemory(workspace: String?, window: Long): String? {
        if (workspace == null || window < 32) return null
        val text = read(File(workspace), "MEMORY.md") ?: return null
        return LongTermMemoryContext.render(text.lineSequence().toList(), window / 2, project = true)
    }

    private fun read(root: File, name: String): String? = try {
        val file = File(root, name)
        if (file.canonicalFile != file.absoluteFile || !file.isFile || file.length() > MAX_SOURCE_BYTES) null
        else file.inputStream().use { input ->
            val bytes = ByteArray(MAX_SOURCE_BYTES + 1)
            var size = 0
            while (size < bytes.size) {
                val count = input.read(bytes, size, bytes.size - size)
                if (count <= 0) break
                size += count
            }
            if (size > MAX_SOURCE_BYTES) null else bytes.decodeToString(endIndex = size)
        }
    } catch (_: IOException) {
        null
    } catch (_: SecurityException) {
        null
    }

    private fun escape(text: String): String = text.replace("<system-reminder>", "&lt;system-reminder&gt;", ignoreCase = true)
        .replace("</system-reminder>", "&lt;/system-reminder&gt;", ignoreCase = true)
}
