package com.niki914.zafiro.app.ui.model.home

import android.content.SharedPreferences
import org.json.JSONArray
import org.json.JSONObject

data class PersonalPrompt(val name: String, val body: String, val pinned: Boolean = false)

internal class PersonalPromptStore(private val prefs: SharedPreferences) {
    fun load(): List<PersonalPrompt> {
        val raw = JSONArray(prefs.getString("prompts", null) ?: "[]")
        return (0 until raw.length()).map { index ->
            val item = raw.getJSONObject(index)
            PersonalPrompt(item.getString("name"), item.getString("body"), item.optBoolean("pinned"))
        }
    }

    fun save(items: List<PersonalPrompt>) {
        val raw = JSONArray()
        items.forEach { raw.put(JSONObject().put("name", it.name).put("body", it.body).put("pinned", it.pinned)) }
        prefs.edit().putString("prompts", raw.toString()).apply()
    }
}
