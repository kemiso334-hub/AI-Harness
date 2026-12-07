package com.androidharness.app.knowledge

/**
 * One retrievable piece of the AI Harness knowledge base.
 *
 * Every chunk keeps the exact file it came from plus the 1-based line range, so
 * an answer can always be traced back to `path:start-end` in the working tree.
 */
data class KnowledgeChunk(
    val id: Long,
    val path: String,
    val lang: String,
    val kind: String,
    val startLine: Int,
    val endLine: Int,
    val content: String,
    val sha256: String,
) {
    val citation: String get() = "$path:${startLine}-${endLine}"
}

/** A chunk plus its retrieval score and a short highlighted excerpt. */
data class KnowledgeHit(
    val chunk: KnowledgeChunk,
    val score: Double,
    val snippet: String,
)

/** Read-only counters shown in the UI and returned by the `knowledge_stats` tool. */
data class KnowledgeStats(
    val installed: Boolean,
    val version: String,
    val files: Int,
    val chunks: Int,
    val characters: Int,
    val indexed: Boolean,
    val queryMode: String,
    val dbBytes: Long,
    val generatedAt: String,
    val sourceCommit: String,
    val byKind: Map<String, Int> = emptyMap(),
    val byLang: Map<String, Int> = emptyMap(),
    val message: String? = null,
)

/** Result of a knowledge search, including how the query was executed. */
data class KnowledgeSearchResult(
    val hits: List<KnowledgeHit>,
    val mode: String,
    val query: String,
    val elapsedMs: Long,
    val note: String? = null,
)
