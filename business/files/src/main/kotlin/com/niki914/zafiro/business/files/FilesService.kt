package com.niki914.zafiro.business.files

import android.net.Uri
import android.provider.OpenableColumns
import android.os.Environment
import com.niki914.zafiro.api.model.FileRef
import com.niki914.zafiro.api.model.WorkspaceDirectory
import com.niki914.zafiro.api.util.runCatchingCancellable
import com.niki914.zafiro.business.application.ApplicationService
import com.niki914.zafiro.business.permission.Permission
import com.niki914.zafiro.business.permission.PermissionManager
import com.niki914.zafiro.business.permission.PermissionState
import com.niki914.zafiro.service.requireService
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.ensureActive
import java.io.File
import java.io.IOException
import java.nio.file.AccessDeniedException
import java.nio.file.Files
import java.nio.file.NoSuchFileException
import java.nio.file.attribute.BasicFileAttributes

/** Outcome of importing a document or binding a local directory. */
sealed interface FileAttachResult {

    data class Ok(val file: FileRef) : FileAttachResult

    /** 解析不出真实路径（云盘 / SD 卡 / 其它 provider）。 */
    data object Unresolvable : FileAttachResult

    /** 要全局文件访问权，用户没给（或跳页失败 / 拿不到结果）。 */
    data object NoPermission : FileAttachResult

    /** 权限拿到了，路径仍然读不到（文件被删 / 目录进不去）。 */
    data object Unreadable : FileAttachResult
}

enum class WorkspaceAccess { Available, Unavailable, PermissionRequired }

interface FilesService {
    fun resolve(uri: String): FileRef?

    /** Import one document with the system picker's URI grant, not broad storage access. */
    suspend fun attach(uri: String): FileAttachResult

    suspend fun bindWorkspace(input: String): FileAttachResult = FileAttachResult.Unresolvable

    suspend fun workspaceAccess(path: String): WorkspaceAccess = withContext(Dispatchers.IO) {
        if (WorkspaceDirectory.resolve(path) == path) WorkspaceAccess.Available else WorkspaceAccess.Unavailable
    }
}

/**
 * 零构造参数（见 `AppServices`）。协作者自己经注册表取。
 *
 * 只有主进程可用：它经注册表取 [PermissionManager]，而后者只装在主进程组合根
 * （`PermissionManagerImpl` 的类注释说明了原因）。附件入口本身也只存在于 Compose 对话页。
 */
class FilesServiceImpl : FilesService {

    private val permissions: PermissionManager = requireService()
    private val appService: ApplicationService = requireService()

    override fun resolve(uri: String): FileRef? {
        val parsedUri = Uri.parse(uri)
        val resolver = runCatchingCancellable { appService.getApplication().contentResolver }.getOrNull()
        return DocumentPathResolver.resolve(parsedUri, resolver)?.let(::FileRef)
    }

    override suspend fun attach(uri: String): FileAttachResult = withContext(Dispatchers.IO) {
        val app = appService.getApplication()
        val source = Uri.parse(uri)
        if (source.scheme != "content") return@withContext FileAttachResult.Unresolvable
        val resolver = app.contentResolver
        try {
            val displayName = runCatchingCancellable {
                resolver.query(source, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                    ?.use { if (it.moveToFirst()) it.getString(0) else null }
            }.getOrNull()
            val name = displayName.orEmpty().map { c ->
                if (c == '/' || c == '\\' || Character.isISOControl(c)) '_' else c
            }.joinToString("").trim().takeLast(80)
                .takeUnless { it.isBlank() || it == "." || it == ".." }
                ?: "attachment"
            val root = File(app.filesDir, "message_attachments").apply { mkdirs() }
            val folder = Files.createTempDirectory(root.toPath(), "import-").toFile()
            val target = File(folder, name)
            var complete = false
            try {
                val stream = resolver.openInputStream(source) ?: return@withContext FileAttachResult.Unreadable
                stream.use { input ->
                    target.outputStream().buffered().use { output ->
                        val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
                        while (true) {
                            ensureActive()
                            val count = input.read(buffer)
                            if (count < 0) break
                            output.write(buffer, 0, count)
                        }
                    }
                }
                complete = true
                FileAttachResult.Ok(FileRef(target.path))
            } finally {
                if (!complete) {
                    target.delete()
                    folder.delete()
                }
            }
        } catch (_: SecurityException) {
            FileAttachResult.NoPermission
        } catch (_: IOException) {
            FileAttachResult.Unreadable
        }
    }

    override suspend fun workspaceAccess(path: String): WorkspaceAccess = withContext(Dispatchers.IO) {
        try {
            val directory = File(path)
            val attrs = Files.readAttributes(directory.toPath(), BasicFileAttributes::class.java)
            when {
                !attrs.isDirectory || directory.canonicalPath != path -> WorkspaceAccess.Unavailable
                !directory.canWrite() || !directory.canExecute() -> WorkspaceAccess.PermissionRequired
                else -> {
                    Files.newDirectoryStream(directory.toPath()).use { it.iterator().hasNext() }
                    WorkspaceAccess.Available
                }
            }
        } catch (_: AccessDeniedException) {
            WorkspaceAccess.PermissionRequired
        } catch (_: SecurityException) {
            WorkspaceAccess.PermissionRequired
        } catch (_: NoSuchFileException) {
            if (isSharedPath(path) && permissions.status(Permission.STORAGE) != PermissionState.GRANTED &&
                File(path).parentFile?.canRead() == false
            ) WorkspaceAccess.PermissionRequired else WorkspaceAccess.Unavailable
        } catch (_: IOException) {
            WorkspaceAccess.Unavailable
        } catch (_: java.nio.file.DirectoryIteratorException) {
            WorkspaceAccess.Unavailable
        }
    }

    private fun isSharedPath(path: String): Boolean =
        path == "/sdcard" || path.startsWith("/sdcard/") || path.startsWith("/storage/")

    override suspend fun bindWorkspace(input: String): FileAttachResult {
        val selection = input.trim()
        val fromPicker = selection.startsWith("content://")
        val path = if (fromPicker) {
            DocumentPathResolver.resolveWorkspaceTree(Uri.parse(selection))
        } else {
            WorkspaceDirectory.absolutePath(input)
        } ?: return FileAttachResult.Unresolvable
        val primaryRoot = Environment.getExternalStorageDirectory().absolutePath.trimEnd('/')
        if ((!fromPicker && path.split('/').any { it == ".." }) ||
            (fromPicker && path != primaryRoot && !path.startsWith("$primaryRoot/"))
        ) return FileAttachResult.Unresolvable

        suspend fun probe() = withContext(Dispatchers.IO) { writableWorkspace(path, primaryRoot.takeIf { fromPicker }) }
        probe()?.let { return FileAttachResult.Ok(FileRef(it)) }
        val shared = fromPicker || isSharedPath(path)
        if (!shared || permissions.status(Permission.STORAGE) == PermissionState.GRANTED) {
            return FileAttachResult.Unreadable
        }
        if (!ensureStorageAccess()) return FileAttachResult.NoPermission
        return probe()?.let { FileAttachResult.Ok(FileRef(it)) } ?: FileAttachResult.Unreadable
    }

    private fun writableWorkspace(path: String, requiredRoot: String?): String? {
        return try {
            val canonical = File(path).canonicalFile
            if (!canonical.isDirectory || WorkspaceDirectory.absolutePath(canonical.path) != canonical.path) return null
            if (requiredRoot != null) {
                val root = File(requiredRoot).canonicalPath
                if (canonical.path != root && !canonical.path.startsWith("$root/")) return null
            }
            val probe = File.createTempFile(".zafiro-write-probe-", null, canonical)
            val written = try {
                probe.outputStream().use { it.write(ByteArray(8)) }
                probe.length() == 8L
            } finally {
                // Only remove this invocation's own probe, never files by prefix.
                probe.delete()
            }
            canonical.path.takeIf { written && !probe.exists() }
        } catch (_: IOException) {
            null
        } catch (_: SecurityException) {
            null
        }
    }

    /**
     * 已有权限直接放行；否则跑默认链（root / Shizuku 静默，或弹框 / 跳设置页等用户回来）。
     * 「存储」在各 API 上是 all-files 还是运行时权限由权限层判断，这里只管语义。
     * 抛异常与 `UNKNOWN` 都按「没拿到」收尾 —— 上层只有「加卡片 / toast 拒绝」两个动作，
     * 不需要区分「用户拒绝」与「拿不到结果」。
     */
    private suspend fun ensureStorageAccess(): Boolean {
        if (permissions.status(Permission.STORAGE) == PermissionState.GRANTED) return true
        val result = try {
            permissions.request(Permission.STORAGE)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            return false
        }
        return result.finalState == PermissionState.GRANTED
    }
}
