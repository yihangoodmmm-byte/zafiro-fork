package com.niki914.zafiro.app.ui.model.home

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.json.JSONArray
import org.json.JSONObject

/** 版本级消息书签：键是具体会话版本 + 该版本内的回合下标，不跨版本推断。 */
data class TurnBookmark(val conversationId: String, val turn: Long, val title: String, val snippet: String)

object BookmarkRepository {
    private var prefs: android.content.SharedPreferences? = null
    private val _items = MutableStateFlow<List<TurnBookmark>>(emptyList())
    val items: StateFlow<List<TurnBookmark>> = _items

    fun init(context: Context) {
        if (prefs != null) return
        prefs = context.getSharedPreferences("home_turn_bookmarks", Context.MODE_PRIVATE)
        _items.value = read(prefs)
    }

    private fun read(prefs: android.content.SharedPreferences?): List<TurnBookmark> {
        val raw = JSONArray(prefs?.getString("items", null) ?: "[]")
        return (0 until raw.length()).mapNotNull { index ->
            runCatching {
                val item = raw.getJSONObject(index)
                TurnBookmark(item.getString("conversation"), item.getLong("turn"), item.getString("title"), item.getString("snippet"))
            }.getOrNull()
        }
    }

    private fun write(items: List<TurnBookmark>) {
        val raw = JSONArray()
        items.forEach {
            raw.put(JSONObject().put("conversation", it.conversationId).put("turn", it.turn)
                .put("title", it.title).put("snippet", it.snippet))
        }
        prefs?.edit()?.putString("items", raw.toString())?.apply()
    }

    fun toggle(bookmark: TurnBookmark) {
        val current = _items.value
        val next = current.filterNot {
            it.conversationId == bookmark.conversationId && it.turn == bookmark.turn
        }.let { kept -> if (kept.size == current.size) (kept + bookmark).takeLast(50) else kept }
        _items.value = next
        write(next)
    }

    fun remove(bookmark: TurnBookmark) {
        val next = _items.value.filterNot {
            it.conversationId == bookmark.conversationId && it.turn == bookmark.turn
        }
        _items.value = next
        write(next)
    }

    fun contains(conversationId: String?, turn: Long): Boolean =
        conversationId != null && _items.value.any { it.conversationId == conversationId && it.turn == turn }
}
