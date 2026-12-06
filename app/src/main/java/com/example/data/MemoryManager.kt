package com.example.data

import com.example.core.MemoryCategory
import kotlinx.coroutines.flow.Flow
import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.ln

class MemoryManager(
    private val memoryDao: MemoryDao,
    private val chatDao: ChatDao
) {
    val allMemories: Flow<List<MemoryEntity>> = memoryDao.observeAllMemories()
    val memoryCount: Flow<Int> = memoryDao.observeMemoryCount()
    val conversations: Flow<List<ConversationEntity>> = chatDao.observeConversations()

    fun observeMessages(conversationId: Long): Flow<List<MessageEntity>> =
        chatDao.observeMessages(conversationId)

    suspend fun getMessagesOnce(conversationId: Long): List<MessageEntity> =
        chatDao.getMessagesOnce(conversationId)

    suspend fun createConversation(title: String, personality: String): Long =
        chatDao.insertConversation(
            ConversationEntity(
                title = title.take(60),
                personalitySnapshot = personality
            )
        )

    suspend fun appendMessage(
        conversationId: Long,
        role: String,
        content: String,
        providerUsed: String = "",
        imageUri: String? = null
    ): Long {
        val id = chatDao.insertMessage(
            MessageEntity(
                conversationId = conversationId,
                role = role,
                content = content,
                providerUsed = providerUsed,
                imageUri = imageUri
            )
        )
        chatDao.touchConversation(conversationId)
        return id
    }

    suspend fun updateMessage(id: Long, content: String, providerUsed: String) {
        chatDao.updateMessageContent(id, content, providerUsed)
    }

    suspend fun updateConversationTitle(conversationId: Long, title: String) {
        chatDao.updateConversationTitle(conversationId, title.take(60))
    }

    suspend fun updateConversationSummary(conversationId: Long, summary: String) {
        chatDao.updateConversationSummary(conversationId, summary)
    }

    suspend fun deleteConversation(id: Long) = chatDao.deleteConversation(id)
    suspend fun deleteMessage(id: Long) = chatDao.deleteMessage(id)
    suspend fun clearAllChats() = chatDao.deleteAllConversations()

    suspend fun addMemory(
        category: MemoryCategory,
        title: String,
        content: String,
        importance: Int = 3,
        keywords: String = ""
    ): Long {
        val mergedKeywords = (extractKeywords("$title $content") + keywords.split(",", " ").map { it.trim().lowercase() }.filter { it.isNotEmpty() })
            .distinct()
            .joinToString(",")
        return memoryDao.insertMemory(
            MemoryEntity(
                category = category.name,
                title = title.trim(),
                content = content.trim(),
                keywords = mergedKeywords,
                importance = importance.coerceIn(1, 5)
            )
        )
    }

    suspend fun getMemoriesByCategory(category: MemoryCategory): List<MemoryEntity> =
        memoryDao.getAllMemoriesOnce().filter { it.category == category.name }

    suspend fun updateMemory(memory: MemoryEntity) {
        val keywords = extractKeywords("${memory.title} ${memory.content}").joinToString(",")
        memoryDao.updateMemory(
            memory.copy(
                keywords = keywords,
                updatedAt = System.currentTimeMillis()
            )
        )
    }

    suspend fun deleteMemory(id: Long) = memoryDao.deleteMemoryById(id)
    suspend fun clearAllMemories() = memoryDao.deleteAllMemories()

    /**
     * Local semantic keyword + TF-IDF + importance retrieval across all stored memories.
     * Always includes high-priority INSTRUCTION and PERSONAL memories plus top query matches.
     */
    suspend fun retrieveRelevantMemories(query: String, limit: Int = 8): List<MemoryEntity> {
        val all = memoryDao.getAllMemoriesOnce()
        if (all.isEmpty()) return emptyList()

        val queryTokens = extractKeywords(query)
        val docCount = all.size.coerceAtLeast(1)
        val docFreq = mutableMapOf<String, Int>()
        val docTokenMaps = all.associate { mem ->
            val tokens = extractKeywords("${mem.title} ${mem.content} ${mem.keywords}")
            tokens.distinct().forEach { t -> docFreq[t] = (docFreq[t] ?: 0) + 1 }
            mem.id to tokens
        }

        val scored = all.map { mem ->
            val docTokens = docTokenMaps[mem.id].orEmpty()
            var score = mem.importance * 0.35
            if (mem.category == MemoryCategory.INSTRUCTION.name) score += 2.2
            if (mem.category == MemoryCategory.PERSONAL.name) score += 1.0

            if (queryTokens.isNotEmpty() && docTokens.isNotEmpty()) {
                for (qt in queryTokens) {
                    val tf = docTokens.count { it == qt || it.contains(qt) || qt.contains(it) }
                    if (tf > 0) {
                        val df = docFreq[qt] ?: 1
                        val idf = ln((docCount + 1.0) / (df + 1.0)) + 1.0
                        score += tf * idf * 1.4
                    }
                }
            }
            mem to score
        }

        return scored
            .sortedByDescending { it.second }
            .take(limit)
            .map { it.first }
    }

    suspend fun buildMemoryContextPrompt(query: String): String {
        val memories = retrieveRelevantMemories(query, limit = 8)
        if (memories.isEmpty()) return ""
        return buildString {
            appendLine("USER PERMANENT MEMORY CONTEXT (use naturally when relevant):")
            memories.forEach { mem ->
                appendLine("- [${mem.category}] ${mem.title}: ${mem.content}")
            }
        }
    }

    /**
     * Extracts quick personal facts or explicit "remember that..." user instructions locally
     * so YASMIN learns continuously even before explicit summarization.
     */
    suspend fun autoCaptureExplicitMemory(userPrompt: String) {
        val lower = userPrompt.lowercase()
        val trigger = listOf(
            "remember that", "yaad rakhna", "yad rakhna", "mera naam", "my name is",
            "always reply", "hamesha", "don't forget"
        ).firstOrNull { lower.contains(it) } ?: return

        val category = when {
            lower.contains("always") || lower.contains("hamesha") -> MemoryCategory.INSTRUCTION
            lower.contains("my name") || lower.contains("mera naam") -> MemoryCategory.PERSONAL
            else -> MemoryCategory.LONG_TERM
        }

        val cleanTitle = when (category) {
            MemoryCategory.INSTRUCTION -> "User Preference"
            MemoryCategory.PERSONAL -> "Personal Fact"
            else -> "Remembered Note ($trigger)"
        }
        addMemory(category = category, title = cleanTitle, content = userPrompt.trim(), importance = 4)
    }

    suspend fun exportMemoriesAsJson(): String {
        val all = memoryDao.getAllMemoriesOnce()
        val root = JSONObject()
        root.put("assistant", "YASMIN AI")
        root.put("exportedAt", System.currentTimeMillis())
        root.put("count", all.size)
        val arr = JSONArray()
        all.forEach { mem ->
            arr.put(
                JSONObject().apply {
                    put("id", mem.id)
                    put("category", mem.category)
                    put("title", mem.title)
                    put("content", mem.content)
                    put("importance", mem.importance)
                    put("createdAt", mem.createdAt)
                    put("updatedAt", mem.updatedAt)
                }
            )
        }
        root.put("memories", arr)
        return root.toString(2)
    }

    private fun extractKeywords(text: String): List<String> {
        val stopWords = setOf(
            "the", "and", "for", "that", "this", "with", "you", "are", "was", "have",
            "from", "hai", "hain", "aur", "mein", "kar", "karo", "kya", "nahi", "please"
        )
        return text.lowercase()
            .replace(Regex("[^\\p{L}\\p{N}\\s]"), " ")
            .split(Regex("\\s+"))
            .filter { it.length >= 3 && it !in stopWords }
    }
}
