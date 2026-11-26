package com.personalassistant.ai

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/**
 * Private, file-backed memory. Keeps a bounded conversation archive and explicit
 * user-approved facts. No cloud sync, embeddings, or background data upload.
 */
class LocalMemoryStore(context: Context) {
    data class Message(val role: String, val content: String)

    private val appContext = context.applicationContext
    private val storeFile = File(appContext.filesDir, "private_memory_v2.json")
    private val legacyPreferences = appContext.getSharedPreferences(
        "private_conversation_memory", Context.MODE_PRIVATE
    )

    @Synchronized
    fun add(role: String, content: String) {
        if (content.isBlank() || (role != "user" && role != "assistant")) return
        val root = readRoot()
        val messages = root.optJSONArray("messages") ?: JSONArray()
        messages.put(JSONObject().put("role", role).put("content", content.take(MAX_MESSAGE_CHARS))
            .put("time", System.currentTimeMillis()))
        while (messages.length() > MAX_MESSAGES) messages.remove(0)
        root.put("messages", messages)
        writeRoot(root)
    }

    /** Store a fact only when the user explicitly asks the app to remember it. */
    @Synchronized
    fun remember(fact: String): Boolean {
        val clean = fact.trim().take(MAX_FACT_CHARS)
        if (clean.length < 2) return false
        val root = readRoot()
        val facts = root.optJSONArray("facts") ?: JSONArray()
        for (i in 0 until facts.length()) {
            if (facts.optString(i).equals(clean, ignoreCase = true)) return true
        }
        facts.put(clean)
        while (facts.length() > MAX_FACTS) facts.remove(0)
        root.put("facts", facts)
        writeRoot(root)
        return true
    }

    @Synchronized
    fun forget(query: String): Int {
        val root = readRoot()
        val facts = root.optJSONArray("facts") ?: JSONArray()
        val keptFacts = JSONArray()
        var removed = 0
        for (i in 0 until facts.length()) {
            val fact = facts.optString(i)
            if (query.isBlank() || fact.contains(query, ignoreCase = true)) removed++ else keptFacts.put(fact)
        }
        val messages = root.optJSONArray("messages") ?: JSONArray()
        val keptMessages = JSONArray()
        for (i in 0 until messages.length()) {
            val item = messages.optJSONObject(i) ?: continue
            val content = item.optString("content")
            if (query.isNotBlank() && content.contains(query, ignoreCase = true)) removed++ else keptMessages.put(item)
        }
        root.put("facts", keptFacts)
        root.put("messages", keptMessages)
        writeRoot(root)
        return removed
    }

    @Synchronized
    fun facts(): List<String> {
        val facts = readRoot().optJSONArray("facts") ?: return emptyList()
        return (0 until facts.length()).map { facts.optString(it) }.filter { it.isNotBlank() }
    }

    @Synchronized
    fun history(): List<Message> {
        val messages = readRoot().optJSONArray("messages") ?: return emptyList()
        return buildList {
            for (i in 0 until messages.length()) {
                val item = messages.optJSONObject(i) ?: continue
                val role = item.optString("role")
                val content = item.optString("content")
                if ((role == "user" || role == "assistant") && content.isNotBlank()) {
                    add(Message(role, content))
                }
            }
        }
    }

    /** Recent turns plus keyword-relevant older turns and explicit long-term facts. */
    @Synchronized
    fun contextForModel(query: String = ""): String {
        val all = history()
        val facts = facts()
        val recent = all.takeLast(RECENT_MESSAGES)
        val older = all.dropLast(recent.size)
        val queryTerms = terms(query)
        val relevant = if (queryTerms.isEmpty()) emptyList() else older
            .map { it to terms(it.content).intersect(queryTerms).size }
            .filter { it.second > 0 }
            .sortedByDescending { it.second }
            .take(MAX_RELEVANT_MESSAGES)
            .map { it.first.copy(content = it.first.content.take(800)) }
        val selected = if (query.isBlank()) recent else relevant
        val rankedFacts = if (queryTerms.isEmpty()) facts.takeLast(MAX_RELEVANT_FACTS) else {
            val scored = facts.map { it to terms(it).intersect(queryTerms).size }
                .filter { it.second > 0 }
                .sortedByDescending { it.second }
                .take(MAX_RELEVANT_FACTS)
                .map { it.first }
            if (scored.isEmpty()) facts.takeLast(4) else scored
        }
        val factText = if (rankedFacts.isEmpty()) "" else
            "用户明确要求记住的长期信息：\n" + rankedFacts.joinToString("\n") { "• $it" }
        val historyText = if (selected.isEmpty()) "" else
            "相关历史对话：\n" + selected.joinToString("\n") {
                "${if (it.role == "user") "用户" else "助手"}：${it.content.take(800)}"
            }
        return listOf(factText, historyText).filter { it.isNotBlank() }
            .joinToString("\n\n").takeLast(MAX_CONTEXT_CHARS)
    }

    @Synchronized
    fun clear() {
        storeFile.delete()
        legacyPreferences.edit().clear().apply()
    }

    private fun readRoot(): JSONObject {
        if (!storeFile.exists()) migrateLegacyIfNeeded()
        return try {
            if (storeFile.isFile) JSONObject(storeFile.readText(Charsets.UTF_8)) else JSONObject()
        } catch (_: Exception) {
            JSONObject()
        }
    }

    private fun migrateLegacyIfNeeded() {
        val raw = legacyPreferences.getString("messages", null) ?: return
        try {
            val old = JSONArray(raw)
            val messages = JSONArray()
            for (i in 0 until old.length()) {
                val item = old.optJSONObject(i) ?: continue
                messages.put(JSONObject()
                    .put("role", item.optString("role"))
                    .put("content", item.optString("content"))
                    .put("time", 0L))
            }
            writeRoot(JSONObject().put("messages", messages).put("facts", JSONArray()))
        } catch (_: Exception) { }
    }

    private fun writeRoot(root: JSONObject) {
        storeFile.parentFile?.mkdirs()
        val temp = File(storeFile.parentFile, storeFile.name + ".tmp")
        temp.writeText(root.toString(), Charsets.UTF_8)
        if (!temp.renameTo(storeFile)) {
            temp.copyTo(storeFile, overwrite = true)
            temp.delete()
        }
    }

    private fun terms(text: String): Set<String> =
        Regex("[\\p{IsHan}]+|[\\p{L}\\p{N}]{2,}")
            .findAll(text.lowercase())
            .flatMap { match ->
                val token = match.value
                if (token.all { it.code in 0x4e00..0x9fff }) token.windowed(2, 1).asSequence()
                else sequenceOf(token)
            }
            .filter { it !in STOP_WORDS }
            .toSet()

    companion object {
        private const val MAX_MESSAGES = 500
        private const val MAX_MESSAGE_CHARS = 3000
        private const val MAX_FACTS = 100
        private const val MAX_FACT_CHARS = 500
        private const val RECENT_MESSAGES = 16
        private const val MAX_RELEVANT_MESSAGES = 6
        private const val MAX_RELEVANT_FACTS = 8
        private const val MAX_CONTEXT_CHARS = 4500
        private val STOP_WORDS = setOf("the", "and", "for", "that", "this", "with", "you", "are", "was", "una", "che", "per", "non", "con", "del", "della", "的", "了", "是", "我", "你", "他", "她")
    }
}
