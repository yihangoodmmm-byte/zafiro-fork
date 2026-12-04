package com.niki914.zafiro.repo

import com.niki914.zafiro.api.util.tryOrDefault
import com.niki914.zafiro.api.util.tryOrNull
import com.niki914.zafiro.settings.model.RuntimeLoadedSkill
import com.niki914.zafiro.settings.model.RuntimeSkillMetadata
import com.niki914.zafiro.settings.model.RuntimeSkillValidation
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.ByteArrayOutputStream
import java.nio.file.Files

sealed class SkillImportResult {
    object Success : SkillImportResult()
    object NoSkillFile : SkillImportResult()
    data class Conflict(val targetName: String) : SkillImportResult()
    data class Error(val message: String) : SkillImportResult()
}

class SkillFileRepository(
    private val skillsRoot: File,
    private val copyDirectory: (source: File, target: File) -> Boolean = { source, target ->
        source.copyRecursively(target, overwrite = true)
    },
    private val moveDirectory: (source: File, target: File) -> Boolean = { source, target ->
        source.renameTo(target)
    },
) {
    private val resolver = SkillPathResolver(skillsRoot)
    private val parser = SkillFrontmatterParser()
    private val stateStore = SkillEnabledStateStore(File(skillsRoot, STATUS_FILE_NAME))

    fun listAll(): List<RuntimeSkillMetadata> {
        val resolvedList = tryOrNull { resolver.scanSkillFiles() }.orEmpty()
        return resolvedList.mapNotNull { resolved ->
            tryOrNull { metadataFor(resolved) }
        }
    }

    fun listEnabled(limit: Int = Int.MAX_VALUE): List<RuntimeSkillMetadata> {
        return resolver.scanSkillFiles().asSequence()
            .mapNotNull { resolved -> tryOrNull { metadataFor(resolved) } }
            .filter { it.enabled }
            .take(limit)
            .toList()
    }

    fun load(id: String): RuntimeLoadedSkill? = tryOrNull {
        val resolved = resolver.resolveSkillFile(id) as? SkillPathResolution.Resolved ?: return@tryOrNull null
        if (!resolved.skillFile.isFile) {
            return@tryOrNull null
        }
        if (resolved.skillFile.length() > 1_048_576) throw IOException("Skill exceeds size limit")
        val content = resolved.skillFile.inputStream().use { input ->
            val bytes = input.readBytesBounded(1_048_576)
            bytes.toString(Charsets.UTF_8)
        }
        val metadata = parser.parse(resolved.id, content)
        RuntimeLoadedSkill(
            id = resolved.id,
            name = metadata.name,
            description = metadata.description,
            relativePath = resolved.relativePath,
            absolutePath = resolved.skillFile.canonicalPath,
            absoluteDir = resolved.skillDir.canonicalPath,
            content = content,
            enabled = tryOrDefault(true) { stateStore.isEnabled(resolved.id) },
        )
    }

    fun saveContent(id: String, content: String): RuntimeSkillValidation? {
        val resolved = resolveExisting(id) ?: return validationForMissingOrInvalid(id)
        resolved.skillFile.writeText(content, Charsets.UTF_8)
        return null
    }

    fun setEnabled(id: String, enabled: Boolean): RuntimeSkillValidation? {
        val resolved = resolveExisting(id) ?: return validationForMissingOrInvalid(id)
        stateStore.setEnabled(resolved.id, enabled)
        return null
    }

    fun delete(id: String): RuntimeSkillValidation? {
        val resolved = resolveExisting(id) ?: return validationForMissingOrInvalid(id)
        if (!resolved.skillFile.delete() && resolved.skillFile.exists()) {
            return RuntimeSkillValidation("id", "Failed to delete skill.")
        }
        stateStore.remove(resolved.id)
        cleanEmptySkillDirs(resolved.skillDir)
        return null
    }

    fun importSkill(sourceDir: File, overwrite: Boolean = false): SkillImportResult {
        return try {
            val skillFile = File(sourceDir, SkillPathResolver.SKILL_FILE_NAME)
            if (!skillFile.isFile) return SkillImportResult.NoSkillFile

            val targetName = sourceDir.name
            resolver.validateId(targetName)?.let {
                return SkillImportResult.Error(it.message)
            }
            val resolved = resolver.resolveSkillFile(targetName)
            if (resolved is SkillPathResolution.Invalid) {
                return SkillImportResult.Error(resolved.validation.message)
            }
            val targetDir = File(skillsRoot, targetName)
            val source = sourceDir.canonicalFile
            val target = targetDir.canonicalFile
            if (source == target || isUnderRoot(target, source) || isUnderRoot(source, target)) {
                return SkillImportResult.Error("Source and target directories must not overlap")
            }
            if (!skillsRoot.isDirectory && !skillsRoot.mkdirs() && !skillsRoot.isDirectory) {
                return SkillImportResult.Error("Unable to create skills directory")
            }
            if (targetDir.exists() && !overwrite) {
                return SkillImportResult.Conflict(targetName)
            }

            // The transaction lives outside the discovery root and on the same filesystem.
            val transactionDir = Files.createTempDirectory(
                skillsRoot.canonicalFile.parentFile.toPath(), ".skill-import-",
            ).toFile()
            installSkillDirectory(sourceDir, targetDir, transactionDir)
        } catch (e: Exception) {
            SkillImportResult.Error(e.message ?: "Copy failed")
        }
    }

    private fun installSkillDirectory(
        sourceDir: File,
        targetDir: File,
        transactionDir: File,
    ): SkillImportResult {
        val stagingDir = File(transactionDir, "incoming")
        val backupDir = File(transactionDir, "previous")
        var oldTargetMoved = false
        var installed = false
        var preserveBackup = false
        return try {
            if (!copyDirectory(sourceDir, stagingDir)) {
                throw IOException("Copy failed: unable to read source directory")
            }
            // Read before moving the old install so an incomplete or unreadable copy is rejected.
            File(stagingDir, SkillPathResolver.SKILL_FILE_NAME).readText(Charsets.UTF_8)
            if (targetDir.exists()) {
                if (!moveDirectory(targetDir, backupDir)) {
                    throw IOException("Unable to stage the existing skill")
                }
                oldTargetMoved = true
            }
            if (!moveDirectory(stagingDir, targetDir)) {
                throw IOException("Unable to install the imported skill")
            }
            installed = true
            SkillImportResult.Success
        } catch (e: Exception) {
            if (oldTargetMoved && !installed) {
                val restored = tryOrDefault(false) {
                    !targetDir.exists() && moveDirectory(backupDir, targetDir)
                }
                if (!restored) {
                    preserveBackup = true
                    return SkillImportResult.Error(
                        "${e.message ?: "Copy failed"}; previous skill preserved at ${backupDir.absolutePath}",
                    )
                }
            }
            SkillImportResult.Error(e.message ?: "Copy failed")
        } finally {
            // Cleanup must not discard the only remaining old copy or replace the import result.
            tryOrNull {
                if (preserveBackup) stagingDir.deleteRecursively()
                else transactionDir.deleteRecursively()
            }
        }
    }

    private fun metadataFor(resolved: SkillPathResolution.Resolved): RuntimeSkillMetadata {
        if (resolved.skillFile.length() > 1_048_576) throw IOException("Skill exceeds size limit")
        val content = resolved.skillFile.inputStream().use { input ->
            val bytes = input.readBytesBounded(1_048_576)
            bytes.toString(Charsets.UTF_8)
        }
        val metadata = parser.parse(resolved.id, content)
        return RuntimeSkillMetadata(
            id = resolved.id,
            name = metadata.name,
            description = metadata.description,
            relativePath = resolved.relativePath,
            absolutePath = resolved.skillFile.canonicalPath,
            absoluteDir = resolved.skillDir.canonicalPath,
            enabled = tryOrDefault(true) { stateStore.isEnabled(resolved.id) },
        )
    }

    private fun resolveExisting(id: String): SkillPathResolution.Resolved? {
        val resolved = resolver.resolveSkillFile(id) as? SkillPathResolution.Resolved ?: return null
        return resolved.takeIf { it.skillFile.isFile }
    }

    private fun validationForMissingOrInvalid(id: String): RuntimeSkillValidation {
        val resolution = resolver.resolveSkillFile(id)
        return when (resolution) {
            is SkillPathResolution.Invalid -> resolution.validation
            is SkillPathResolution.Resolved -> RuntimeSkillValidation("id", "Skill not found.")
        }
    }

    private fun cleanEmptySkillDirs(startDir: File) {
        val root = skillsRoot.canonicalFile
        var current: File? = startDir.canonicalFile
        while (current != null && current.path != root.path && isUnderRoot(current, root)) {
            val files = current.listFiles()
            if (files == null || files.isNotEmpty()) {
                return
            }
            if (!current.delete()) {
                return
            }
            current = current.parentFile?.canonicalFile
        }
    }

    private fun isUnderRoot(file: File, root: File): Boolean {
        return file.path.startsWith(root.path + File.separator)
    }

    private fun InputStream.readBytesBounded(limit: Int): ByteArray {
        val output = ByteArrayOutputStream()
        val buffer = ByteArray(8_192)
        while (true) {
            val count = read(buffer, 0, minOf(buffer.size, limit + 1 - output.size()))
            if (count <= 0) break
            output.write(buffer, 0, count)
            if (output.size() > limit) throw IOException("Skill exceeds size limit")
        }
        return output.toByteArray()
    }

    private companion object {
        const val STATUS_FILE_NAME = "status.json"
    }
}
