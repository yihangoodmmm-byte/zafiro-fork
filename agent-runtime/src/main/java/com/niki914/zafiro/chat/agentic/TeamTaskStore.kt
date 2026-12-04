package com.niki914.zafiro.chat.agentic

import android.util.AtomicFile
import com.niki914.xposed.api.util.ContextProvider
import java.io.File
import java.io.IOException
import java.io.FileNotFoundException
import java.security.MessageDigest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.json.Json

object TeamTaskStore {
    private suspend fun sessionDirectory(sessionId: String): File {
        val context = ContextProvider.await().applicationContext
        val key = MessageDigest.getInstance("SHA-256").digest(sessionId.toByteArray())
            .joinToString("") { "%02x".format(it) }
        return File(context.filesDir, "teams/$key")
    }

    suspend fun deleteSession(sessionId: String) = withContext(Dispatchers.IO) {
        val directory = sessionDirectory(sessionId)
        if (directory.exists() && !directory.deleteRecursively()) throw IOException("Cannot delete team state")
    }

    internal suspend fun open(sessionId: String, workspace: String?): TeamTaskBoard = withContext(Dispatchers.IO) {
        val key = MessageDigest.getInstance("SHA-256")
            .digest(workspace.orEmpty().toByteArray())
            .joinToString("") { "%02x".format(it) }
        val directory = sessionDirectory(sessionId)
        check(directory.isDirectory || directory.mkdirs()) { "Cannot create team storage" }
        val file = AtomicFile(File(directory, "$key.json"))
        val initial = try {
            file.openRead().use { input ->
                val bytes = ByteArray(8_388_609)
                var size = 0
                while (size < bytes.size) {
                    val count = input.read(bytes, size, bytes.size - size)
                    if (count <= 0) break
                    size += count
                }
                require(size <= 8_388_608) { "Team state exceeds size limit" }
                Json.decodeFromString<List<TeamTaskBoard.Task>>(bytes.decodeToString(endIndex = size))
            }
        } catch (_: FileNotFoundException) {
            emptyList()
        }
        require(initial.size <= 24 && initial.map { it.id }.distinct().size == initial.size)
        require(initial.withIndex().all { (index, task) ->
            task.id == index + 1 && task.revision > 0 &&
                task.owner.matches(Regex("[a-z][a-z0-9_-]{0,31}")) && task.brief.length in 1..8_000 &&
                task.dependencies.all { it in 1 until task.id } &&
                (task.report?.length ?: 0) <= 8_000 && task.messages.size <= 16 &&
                task.messages.all { it.length <= 2_066 }
        }) { "Invalid saved team state" }
        TeamTaskBoard(initial) { tasks ->
            val stream = file.startWrite()
            try {
                stream.write(Json.encodeToString(tasks).toByteArray())
                file.finishWrite(stream)
            } catch (failure: Exception) {
                file.failWrite(stream)
                throw IOException("Cannot persist team state", failure)
            }
        }
    }
}
