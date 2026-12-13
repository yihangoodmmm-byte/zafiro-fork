package com.niki914.zafiro.app.ui.model.home

import android.content.Context
import android.content.SharedPreferences
import org.json.JSONObject

/**
 * 按会话保存输入框草稿。键为具体会话 id（分支版本各自独立），未落库的新会话用 [NEW_KEY]。
 * 只存文本；图片与附件仍随 Agent 的草稿实例存活，不在这里持久化。
 */
internal class DraftRepository(private val prefs: SharedPreferences) {

    fun load(conversationId: String?): String =
        entries().optString(conversationId ?: NEW_KEY, "")

    fun save(conversationId: String?, text: String) {
        val map = entries()
        val key = conversationId ?: NEW_KEY
        if (text.isEmpty()) map.remove(key) else map.put(key, text.take(20_000))
        prefs.edit().putString(KEY, map.toString()).apply()
    }

    fun clear(conversationId: String?) = save(conversationId, "")

    private fun entries(): JSONObject = runCatching {
        JSONObject(prefs.getString(KEY, null) ?: "{}")
    }.getOrElse { JSONObject() }

    companion object {
        const val NEW_KEY = "new"
        private const val KEY = "drafts"

        fun open(context: Context): DraftRepository =
            DraftRepository(context.getSharedPreferences("home_conversation_drafts", Context.MODE_PRIVATE))
    }
}
