package com.niki914.zafiro.repo

import com.niki914.store.StoreDescriptorRegistry
import com.niki914.zafiro.settings.MemoryMutationResult

class MemoryApi internal constructor(
    private val repo: XRepo,
) {
    suspend fun list(): List<String> {
        repo.ensureLongTermMemory()
        return MemorySettingsCodec.parseMemories(repo.readJson(StoreDescriptorRegistry.LONG_TERM_MEMORY_ID))
    }

    suspend fun replaceAll(memories: List<String>) {
        repo.ensureLongTermMemory()
        writeMemories(normalizeMemories(memories))
    }

    suspend fun add(value: String) {
        repo.ensureLongTermMemory()
        val normalizedValue = value.trim()
        if (normalizedValue.isBlank()) return
        repo.updateJsonOrFalse(StoreDescriptorRegistry.LONG_TERM_MEMORY_ID) { json ->
            val current = MemorySettingsCodec.parseMemories(json)
            if (normalizedValue in current) return@updateJsonOrFalse null
            MemorySettingsCodec.encodeMemories(
                current + normalizedValue,
                System.currentTimeMillis()
            )
        }
    }

    suspend fun update(index: Int, value: String) {
        repo.ensureLongTermMemory()
        val normalizedValue = value.trim()
        repo.updateJsonOrFalse(StoreDescriptorRegistry.LONG_TERM_MEMORY_ID) { json ->
            val current = MemorySettingsCodec.parseMemories(json)
            if (index !in current.indices) return@updateJsonOrFalse null
            val updated = if (normalizedValue.isBlank()) {
                current.filterIndexed { i, _ -> i != index }
            } else {
                current.mapIndexed { i, item -> if (i == index) normalizedValue else item }
            }
            MemorySettingsCodec.encodeMemories(updated, System.currentTimeMillis())
        }
    }

    suspend fun delete(index: Int) {
        repo.ensureLongTermMemory()
        repo.updateJsonOrFalse(StoreDescriptorRegistry.LONG_TERM_MEMORY_ID) { json ->
            val current = MemorySettingsCodec.parseMemories(json)
            if (index !in current.indices) return@updateJsonOrFalse null
            MemorySettingsCodec.encodeMemories(
                current.filterIndexed { i, _ -> i != index },
                System.currentTimeMillis(),
            )
        }
    }

    suspend fun removeByText(oldText: String): MemoryMutationResult {
        repo.ensureLongTermMemory()
        var result: MemoryMutationResult = MemoryMutationResult.NotFound
        repo.updateJsonOrFalse(StoreDescriptorRegistry.LONG_TERM_MEMORY_ID) { json ->
            val current = MemorySettingsCodec.parseMemories(json)
            val matches = findMatches(current, oldText)
            when {
                matches.isEmpty() -> {
                    result = MemoryMutationResult.NotFound
                    null
                }

                hasMultipleDistinct(matches) -> {
                    result = MemoryMutationResult.Ambiguous
                    null
                }

                else -> {
                    result = MemoryMutationResult.Ok
                    MemorySettingsCodec.encodeMemories(
                        current.filterIndexed { index, _ -> index != matches.first().index },
                        System.currentTimeMillis(),
                    )
                }
            }
        }
        return result
    }

    suspend fun replaceByText(oldText: String, newContent: String): MemoryMutationResult {
        repo.ensureLongTermMemory()
        val normalizedContent = newContent.trim()
        if (normalizedContent.isBlank()) return MemoryMutationResult.NotFound
        var result: MemoryMutationResult = MemoryMutationResult.NotFound
        repo.updateJsonOrFalse(StoreDescriptorRegistry.LONG_TERM_MEMORY_ID) { json ->
            val current = MemorySettingsCodec.parseMemories(json)
            val matches = findMatches(current, oldText)
            when {
                matches.isEmpty() -> {
                    result = MemoryMutationResult.NotFound
                    null
                }

                hasMultipleDistinct(matches) -> {
                    result = MemoryMutationResult.Ambiguous
                    null
                }

                else -> {
                    result = MemoryMutationResult.Ok
                    val matchedIndex = matches.first().index
                    MemorySettingsCodec.encodeMemories(
                        current.mapIndexed { index, item ->
                            if (index == matchedIndex) normalizedContent else item
                        },
                        System.currentTimeMillis(),
                    )
                }
            }
        }
        return result
    }

    private fun findMatches(
        entries: List<String>,
        oldText: String,
    ): List<IndexedEntry> {
        return entries.mapIndexedNotNull { index, entry ->
            if (oldText in entry) IndexedEntry(index, entry) else null
        }
    }

    private fun hasMultipleDistinct(matches: List<IndexedEntry>): Boolean {
        return matches.size > 1 && matches.map { it.content }.distinct().size > 1
    }

    private data class IndexedEntry(val index: Int, val content: String)

    private suspend fun writeMemories(memories: List<String>) {
        repo.writeJson(
            StoreDescriptorRegistry.LONG_TERM_MEMORY_ID,
            MemorySettingsCodec.encodeMemories(memories, System.currentTimeMillis()),
        )
    }

    private fun normalizeMemories(memories: List<String>): List<String> {
        return memories.map(String::trim).filter(String::isNotBlank)
    }
}
