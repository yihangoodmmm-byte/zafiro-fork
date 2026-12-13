package com.niki914.zafiro.app.ui.content

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.core.content.FileProvider
import com.niki914.zafiro.app.R
import java.io.File

internal fun shareVisibleReply(context: Context, text: String) {
    if (text.isBlank()) return
    val send = Intent(Intent.ACTION_SEND).setType("text/plain")
    try {
        if (text.length <= 40_000) {
            send.putExtra(Intent.EXTRA_TEXT, text)
        } else {
            val folder = File(context.cacheDir, "reply-share").apply { mkdirs() }
            folder.listFiles()?.filter { System.currentTimeMillis() - it.lastModified() > 86_400_000 }?.forEach { it.delete() }
            val file = File.createTempFile("reply-", ".txt", folder).apply { writeText(text) }
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
            send.putExtra(Intent.EXTRA_STREAM, uri)
            send.clipData = ClipData.newRawUri(null, uri)
            send.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            Toast.makeText(context, R.string.qw_share_file, Toast.LENGTH_SHORT).show()
        }
        context.startActivity(Intent.createChooser(send, context.getString(R.string.qw_share)))
    } catch (_: Exception) {
        Toast.makeText(context, R.string.qw_share_error, Toast.LENGTH_SHORT).show()
    }
}
