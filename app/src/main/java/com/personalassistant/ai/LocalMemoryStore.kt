package com.personalassistant.ai

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/**
 * Small private conversation memory stored only in this app's private preferences.
 * It keeps a rolling window so the on-device model can maintain continuity.
 */
class LocalMemoryStore(context: Context) {
    data class Message(val role: String, val content: String)

    private val preferences = context.applicationContext.getSharedPreferences(
        "private_conversation_memory",
        Context.MODE_PRIVATE
    )

    @Synchronized
    fun add(role: String, content: String) {
        if (content.isBlank() || (role != "user" && role != "assistant")) return
        val messages = readMessages().toMutableList()
        messages.add(Message(role, content.take(MAX_MESSAGE_CHARS)))
        while (messages.size > MAX_MESSAGES) messages.removeAt(0)

        val array = JSONArray()
        messages.forEach { message ->
            array.put(JSONObject().put("role", message.role).put("content", message.content))
        }
        preferences.edit().putString(KEY_MESSAGES, array.toString()).apply()
    }

    @Synchronized
    fun history(): List<Message> = readMessages()

    @Synchronized
    fun contextForModel(): String {
        val messages = readMessages()
        if (messages.isEmpty()) return ""
        return messages.joinToString("\n") { message ->
            val speaker = if (message.role == "user") "用户" else "助手"
            "$speaker：${message.content}"
        }.takeLast(MAX_CONTEXT_CHARS)
    }

    @Synchronized
    fun clear() {
        preferences.edit().remove(KEY_MESSAGES).apply()
    }

    private fun readMessages(): List<Message> {
        val raw = preferences.getString(KEY_MESSAGES, null) ?: return emptyList()
        return try {
            val array = JSONArray(raw)
            buildList {
                for (index in 0 until array.length()) {
                    val item = array.optJSONObject(index) ?: continue
                    val role = item.optString("role")
                    val content = item.optString("content")
                    if ((role == "user" || role == "assistant") && content.isNotBlank()) {
                        add(Message(role, content))
                    }
                }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    companion object {
        private const val KEY_MESSAGES = "messages"
        private const val MAX_MESSAGES = 24
        private const val MAX_MESSAGE_CHARS = 700
        private const val MAX_CONTEXT_CHARS = 3000
    }
}
