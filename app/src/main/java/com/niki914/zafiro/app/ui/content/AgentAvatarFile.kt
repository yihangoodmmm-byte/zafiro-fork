package com.niki914.zafiro.app.ui.content

import java.io.File
import java.io.IOException
import java.io.InputStream

internal fun writeAgentAvatar(
    directory: File,
    openInput: () -> InputStream?,
    isImage: (File) -> Boolean,
): File {
    directory.mkdirs()
    val target = File.createTempFile("agent_avatar_", ".img", directory)
    try {
        val input = openInput() ?: throw IOException("Avatar stream unavailable")
        input.use { source -> target.outputStream().use { source.copyTo(it) } }
        if (target.length() == 0L || !isImage(target)) throw IOException("Invalid avatar image")
        return target
    } catch (failure: Throwable) {
        target.delete()
        throw failure
    }
}
