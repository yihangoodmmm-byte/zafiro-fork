package com.niki914.store

import android.content.Context
import android.util.AtomicFile
import com.niki914.logging.Logger
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.nio.channels.FileChannel
import java.nio.file.Files
import java.nio.file.LinkOption
import java.nio.file.StandardCopyOption
import java.nio.file.StandardOpenOption

internal object ConfigPersistence {

    private const val LOG_TAG = "niki914_zafiro_ConfigPersistence"

    fun fileFor(context: Context, descriptor: StoreDescriptor): File =
        File(context.filesDir, descriptor.relativePath)

    fun readJson(context: Context, descriptor: StoreDescriptor): String? {
        val file = fileFor(context, descriptor)
        val backup = File(file.path + ".bak")
        if (!Files.notExists(backup.toPath(), LinkOption.NOFOLLOW_LINKS)) {
            // Complete recovery of a legacy Android AtomicFile before using the base file.
            return AtomicFile(file).openRead().bufferedReader(Charsets.UTF_8).use { reader ->
                if (!Files.notExists(backup.toPath(), LinkOption.NOFOLLOW_LINKS)) {
                    throw IOException("Could not recover config ${descriptor.id}")
                }
                reader.readText()
            }
        }
        if (Files.notExists(file.toPath(), LinkOption.NOFOLLOW_LINKS)) return null
        return Files.newBufferedReader(file.toPath(), Charsets.UTF_8).use { it.readText() }
    }

    fun writeJson(context: Context, descriptor: StoreDescriptor, json: String) {
        val target = fileFor(context, descriptor)
        val parent = target.absoluteFile.parentFile ?: throw IOException("Missing config directory")
        if (!parent.isDirectory && !parent.mkdirs() && !parent.isDirectory) {
            throw IOException("Could not create config directory")
        }
        val temporary = File.createTempFile(".zafiro-config-", ".tmp", parent)
        try {
            FileOutputStream(temporary).use { output ->
                output.write(json.toByteArray(Charsets.UTF_8))
                output.flush()
                output.fd.sync()
            }
            Files.move(temporary.toPath(), target.toPath(), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
            syncDirectory(parent)
        } finally {
            temporary.delete()
        }
    }

    private fun syncDirectory(directory: File) {
        try {
            FileChannel.open(directory.toPath(), StandardOpenOption.READ).use { it.force(true) }
        } catch (error: IOException) {
            Logger.w(LOG_TAG, "Config published but directory sync failed: ${error.javaClass.simpleName}")
        } catch (_: UnsupportedOperationException) {
            // Not all filesystems support syncing directories.
        } catch (_: SecurityException) {
            // The rename succeeded even when the parent cannot be opened for syncing.
        }
    }
}
