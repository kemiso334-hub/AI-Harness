package com.androidharness.app.knowledge

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteException
import android.util.Log
import java.io.File
import java.io.FileOutputStream
import java.util.zip.ZipInputStream

/**
 * On-device store for the AI Harness knowledge base (ALL+).
 *
 * The APK ships a compressed `assets/knowledge/index.zip` holding `chunks.db`
 * (the chunk table, no full-text index) and `manifest.json`. On first use the
 * zip is unpacked into `filesDir/knowledge` and an FTS index is built locally:
 * that keeps the APK small, lets the Update Manager swap the whole index
 * without a new APK, and never loads the source tree into memory.
 *
 * Query modes, best first: FTS5 (bm25 ranking) -> FTS4 -> LIKE scan. The mode
 * is detected at runtime because the framework SQLite build differs by device.
 */
class KnowledgeStore private constructor(
    private val appContext: Context,
    private val dir: File,
) {
    private val lock = Any()
    private var db: SQLiteDatabase? = null
    private var mode: String = "none"
    private var indexed = false
    private var installError: String? = null

    val dbFile: File get() = File(dir, "chunks.db")
    val manifestFile: File get() = File(dir, "manifest.json")
    val isInstalled: Boolean get() = dbFile.isFile && manifestFile.isFile

    // ---------------------------------------------------------------- install

    /** Unpack the bundled index when it is missing. Safe to call repeatedly. */
    fun ensureInstalled() {
        synchronized(lock) {
            if (isInstalled || installError != null) return
            try {
                dir.mkdirs()
                val tmp = File(dir, "chunks.db.tmp")
                appContext.assets.open(ASSET_ZIP).use { input ->
                    ZipInputStream(input).use { zip ->
                        while (true) {
                            val entry = zip.nextEntry ?: break
                            val target = when (entry.name) {
                                "chunks.db" -> tmp
                                "manifest.json" -> File(dir, "manifest.json.tmp")
                                else -> { zip.closeEntry(); continue }
                            }
                            FileOutputStream(target).use { out -> zip.copyTo(out) }
                            zip.closeEntry()
                        }
                    }
                }
                if (!tmp.isFile) throw IllegalStateException("index.zip is missing chunks.db")
                if (!File(dir, "manifest.json.tmp").isFile) {
                    throw IllegalStateException("index.zip is missing manifest.json")
                }
                File(dir, "manifest.json.tmp").renameTo(manifestFile)
                tmp.renameTo(dbFile)
                installError = null
            } catch (t: Throwable) {
                installError = t.message ?: t.javaClass.simpleName
                Log.w(TAG, "knowledge install failed: ${installError}", t)
            }
        }
    }

    private fun open(): SQLiteDatabase? {
        synchronized(lock) {
            db?.let { return it }
            ensureInstalled()
            if (!isInstalled) return null
            return try {
                SQLiteDatabase.openOrCreateDatabase(dbFile, null).also { db = it }
            } catch (t: Throwable) {
                installError = t.message ?: t.javaClass.simpleName
                Log.w(TAG, "knowledge open failed", t)
                null
            }
        }
    }

    // ------------------------------------------------------------------ index

    private fun detectMode(): String {
        val probe = try {
            SQLiteDatabase.create(null)
        } catch (t: Throwable) {
            return "like"
        }
        return try {
            probe.execSQL("CREATE VIRTUAL TABLE IF NOT EXISTS probe_fts5 USING fts5(x)")
            probe.execSQL("DROP TABLE probe_fts5")
            "fts5"
        } catch (t: Throwable) {
            try {
                probe.execSQL("CREATE VIRTUAL TABLE IF NOT EXISTS probe_fts4 USING fts4(x)")
                probe.execSQL("DROP TABLE probe_fts4")
                "fts4"
            } catch (t2: Throwable) {
                "like"
            }
        } finally {
            try { probe.close() } catch (_: Throwable) { }
        }
    }

    /** Build the full-text index once. Returns the active query mode. */
    fun ensureIndex(force: Boolean = false): String {
        val database = open() ?: return "unavailable"
        synchronized(lock) {
            mode = detectMode()
            if (!force && indexed) return mode
            val done = meta(database, "fts_built") == "1"
            if (done && !force) {
                indexed = true
                return mode
            }
            try {
                database.execSQL("DROP TABLE IF EXISTS chunks_fts")
                when (mode) {
                    "fts5" -> database.execSQL(
                        "CREATE VIRTUAL TABLE chunks_fts USING fts5(" +
                            "content, content='chunks', content_rowid='id', tokenize='unicode61')",
                    )
                    "fts4" -> database.execSQL(
                        "CREATE VIRTUAL TABLE chunks_fts USING fts4(content, content='chunks')",
                    )
                    else -> { indexed = false; return mode }
                }
                database.execSQL("INSERT INTO chunks_fts(rowid, content) SELECT id, content FROM chunks")
                setMeta(database, "fts_built", "1")
                setMeta(database, "fts_mode", mode)
                indexed = true
            } catch (t: Throwable) {
                Log.w(TAG, "knowledge index build failed", t)
                indexed = false
            }
            return mode
        }
    }

    private fun meta(database: SQLiteDatabase, key: String): String? {
        return try {
            database.rawQuery("SELECT value FROM meta WHERE key=?", arrayOf(key)).use { c ->
                if (c.moveToFirst()) c.getString(0) else null
            }
        } catch (t: Throwable) {
            null
        }
    }

    private fun setMeta(database: SQLiteDatabase, key: String, value: String) {
        try {
            database.execSQL(
                "CREATE TABLE IF NOT EXISTS index_state(key TEXT PRIMARY KEY, value TEXT)",
            )
            database.execSQL(
                "INSERT OR REPLACE INTO index_state(key,value) VALUES(?,?)",
                arrayOf<Any>(key, value),
            )
        } catch (t: Throwable) {
            Log.w(TAG, "setMeta failed for $key", t)
        }
    }

    private fun state(key: String): String? {
        val database = open() ?: return null
        return try {
            database.rawQuery("SELECT value FROM index_state WHERE key=?", arrayOf(key)).use { c ->
                if (c.moveToFirst()) c.getString(0) else null
            }
        } catch (t: Throwable) {
            null
        }
    }

    // ----------------------------------------------------------------- search

    /**
     * Full-text search with a LIKE fallback. `kind` may be "source", "docs",
     * "config", "test" or null for everything; `pathPrefix` restricts to a
     * subtree such as "app/src/main/java/com/androidharness/app/agent".
     */
    fun search(rawQuery: String, limit: Int = 6, kind: String? = null, pathPrefix: String? = null): KnowledgeSearchResult {
        val started = System.currentTimeMillis()
        val query = rawQuery.trim()
        if (query.isEmpty()) return KnowledgeSearchResult(emptyList(), "none", query, 0, "empty query")
        val database = open()
            ?: return KnowledgeSearchResult(emptyList(), "unavailable", query, 0, installError ?: "index not installed")
        val activeMode = if (indexed) mode else ensureIndex()
        val rows = when (activeMode) {
            "fts5", "fts4" -> ftsSearch(database, query, limit, kind, pathPrefix, activeMode)
            else -> likeSearch(database, query, limit, kind, pathPrefix)
        }
        val hits = rows.map { (chunk, score) ->
            KnowledgeHit(chunk, score, snippet(chunk.content, query))
        }
        val note = if (activeMode == "like") {
            "FTS unavailable on this device; results come from a LIKE scan and are ranked by term density."
        } else {
            null
        }
        return KnowledgeSearchResult(hits, activeMode, query, System.currentTimeMillis() - started, note)
    }

    private fun ftsSearch(
        database: SQLiteDatabase,
        query: String,
        limit: Int,
        kind: String?,
        pathPrefix: String?,
        activeMode: String,
    ): List<Pair<KnowledgeChunk, Double>> {
        val match = ftsExpression(query, activeMode) ?: return emptyList()
        val where = buildString {
            append("chunks_fts MATCH ?")
            if (kind != null) append(" AND c.kind = ?")
            if (!pathPrefix.isNullOrBlank()) append(" AND c.path LIKE ?")
        }
        val args = buildList {
            add(match)
            if (kind != null) add(kind)
            if (!pathPrefix.isNullOrBlank()) add("$pathPrefix%")
        }
        val order = if (activeMode == "fts5") "bm25(chunks_fts)" else "c.path"
        val sql = "SELECT c.id,c.path,c.lang,c.kind,c.start_line,c.end_line,c.content,c.sha256," +
            (if (activeMode == "fts5") "bm25(chunks_fts) AS score" else "0 AS score") +
            " FROM chunks_fts JOIN chunks c ON c.id = chunks_fts.rowid" +
            " WHERE $where ORDER BY $order LIMIT " + limit.coerceIn(1, 50)
        return try {
            database.rawQuery(sql, args.toTypedArray()).use { c -> readChunks(c, invert = activeMode == "fts5") }
        } catch (t: Throwable) {
            Log.w(TAG, "fts query failed, falling back to LIKE", t)
            likeSearch(database, query, limit, kind, pathPrefix)
        }
    }

    private fun likeSearch(
        database: SQLiteDatabase,
        query: String,
        limit: Int,
        kind: String?,
        pathPrefix: String?,
    ): List<Pair<KnowledgeChunk, Double>> {
        val terms = terms(query).take(8)
        if (terms.isEmpty()) return emptyList()
        val where = buildString {
            append("(")
            terms.forEachIndexed { i, t -> if (i > 0) append(" OR "); append("content LIKE ?") }
            append(")")
            if (kind != null) append(" AND kind = ?")
            if (!pathPrefix.isNullOrBlank()) append(" AND path LIKE ?")
        }
        val args = buildList {
            terms.forEach { add("%" + it + "%") }
            if (kind != null) add(kind)
            if (!pathPrefix.isNullOrBlank()) add("$pathPrefix%")
        }
        val sql = "SELECT id,path,lang,kind,start_line,end_line,content,sha256 FROM chunks WHERE $where LIMIT 400"
        val rows = try {
            database.rawQuery(sql, args.toTypedArray()).use { c -> readChunksNoScore(c) }
        } catch (t: Throwable) {
            Log.w(TAG, "like query failed", t)
            emptyList()
        }
        return rows
            .map { (chunk, _) -> chunk to density(chunk.content, terms) }
            .filter { it.second > 0.0 }
            .sortedByDescending { it.second }
            .take(limit)
    }

    private fun readChunksNoScore(c: android.database.Cursor): List<Pair<KnowledgeChunk, Double>> {
        val out = ArrayList<Pair<KnowledgeChunk, Double>>(c.count.coerceAtMost(400))
        while (c.moveToNext()) {
            out += readChunk(c, 0.0) to 0.0
        }
        return out
    }

    private fun readChunks(c: android.database.Cursor, invert: Boolean): List<Pair<KnowledgeChunk, Double>> {
        val out = ArrayList<Pair<KnowledgeChunk, Double>>(c.count.coerceAtMost(50))
        while (c.moveToNext()) {
            val score = c.getDouble(8)
            out += readChunk(c, if (invert) -score else score) to (if (invert) -score else score)
        }
        return out
    }

    private fun readChunk(c: android.database.Cursor, score: Double): KnowledgeChunk = KnowledgeChunk(
        id = c.getLong(0),
        path = c.getString(1),
        lang = c.getString(2),
        kind = c.getString(3),
        startLine = c.getInt(4),
        endLine = c.getInt(5),
        content = c.getString(6),
        sha256 = c.getString(7),
    )

    // ------------------------------------------------------------------ stats

    fun stats(): KnowledgeStats {
        ensureInstalled()
        val database = open()
            ?: return KnowledgeStats(
                installed = false, version = "", files = 0, chunks = 0, characters = 0,
                indexed = false, queryMode = "unavailable", dbBytes = 0, generatedAt = "",
                sourceCommit = "", message = installError ?: "knowledge index not installed",
            )
        val manifest = readManifest()
        val counts = mutableMapOf<String, Int>()
        var files = 0
        var chunks = 0
        var characters = 0
        try {
            database.rawQuery("SELECT COUNT(*) FROM chunks", null).use { if (it.moveToFirst()) chunks = it.getInt(0) }
            database.rawQuery("SELECT COUNT(DISTINCT path) FROM chunks", null).use { if (it.moveToFirst()) files = it.getInt(0) }
            database.rawQuery("SELECT SUM(LENGTH(content)) FROM chunks", null).use {
                if (it.moveToFirst() && !it.isNull(0)) characters = it.getInt(0)
            }
            database.rawQuery("SELECT kind, COUNT(*) FROM chunks GROUP BY kind", null).use {
                while (it.moveToNext()) counts[it.getString(0)] = it.getInt(1)
            }
        } catch (t: Throwable) {
            Log.w(TAG, "stats query failed", t)
        }
        val activeMode = if (indexed) mode else ensureIndex()
        return KnowledgeStats(
            installed = true,
            version = manifest?.get("version") as? String ?: "",
            files = files,
            chunks = chunks,
            characters = characters,
            indexed = indexed,
            queryMode = activeMode,
            dbBytes = dbFile.length(),
            generatedAt = manifest?.get("generated_at") as? String ?: "",
            sourceCommit = manifest?.get("commit") as? String ?: "",
            byKind = counts,
            byLang = emptyMap(),
        )
    }

    fun readManifest(): Map<String, Any>? {
        if (!manifestFile.isFile) return null
        return try {
            val text = manifestFile.readText()
            val obj = kotlinx.serialization.json.Json.parseToJsonElement(text)
                as kotlinx.serialization.json.JsonObject
            obj.mapValues { it.value }.let { map ->
                map.mapValues { (_, v) ->
                    when (v) {
                        is kotlinx.serialization.json.JsonPrimitive -> v.content
                        else -> v.toString()
                    }
                }
            }
        } catch (t: Throwable) {
            Log.w(TAG, "manifest parse failed", t)
            null
        }
    }

    fun paths(limit: Int = 200, prefix: String? = null): List<String> {
        val database = open() ?: return emptyList()
        val sql = if (prefix.isNullOrBlank()) {
            "SELECT DISTINCT path FROM chunks ORDER BY path LIMIT $limit"
        } else {
            "SELECT DISTINCT path FROM chunks WHERE path LIKE ? ORDER BY path LIMIT $limit"
        }
        return try {
            database.rawQuery(sql, if (prefix.isNullOrBlank()) null else arrayOf("$prefix%")).use { c ->
                buildList { while (c.moveToNext()) add(c.getString(0)) }
            }
        } catch (t: Throwable) {
            emptyList()
        }
    }

    /** Replace the active index with a freshly downloaded zip (update manager). */
    fun installFrom(zipFile: File, expectedSha256: String?): Boolean {
        synchronized(lock) {
            close()
            val backup = File(dir, "backup-" + System.currentTimeMillis())
            dir.mkdirs()
            backup.mkdirs()
            if (dbFile.isFile) dbFile.copyTo(File(backup, "chunks.db"), overwrite = true)
            if (manifestFile.isFile) manifestFile.copyTo(File(backup, "manifest.json"), overwrite = true)
            val ok = try {
                ZipInputStream(zipFile.inputStream()).use { zip ->
                    var sawDb = false
                    while (true) {
                        val entry = zip.nextEntry ?: break
                        when (entry.name) {
                            "chunks.db" -> {
                                FileOutputStream(dbFile).use { zip.copyTo(it) }
                                sawDb = true
                            }
                            "manifest.json" -> FileOutputStream(manifestFile).use { zip.copyTo(it) }
                        }
                        zip.closeEntry()
                    }
                    sawDb
                }
            } catch (t: Throwable) {
                Log.w(TAG, "installFrom failed", t)
                false
            }
            if (ok && expectedSha256 != null) {
                val actual = sha256(dbFile)
                if (!actual.equals(expectedSha256, ignoreCase = true)) {
                    Log.w(TAG, "sha mismatch: expected $expectedSha256 got $actual")
                    restore(backup)
                    return false
                }
            }
            if (!ok) restore(backup)
            indexed = false
            mode = "none"
            installError = null
            return ok
        }
    }

    fun rollback(): Boolean {
        synchronized(lock) {
            val backups = dir.listFiles { f -> f.isDirectory && f.name.startsWith("backup-") }
                ?.sortedByDescending { it.name } ?: return false
            val latest = backups.firstOrNull() ?: return false
            close()
            File(latest, "chunks.db").copyTo(dbFile, overwrite = true)
            File(latest, "manifest.json").copyTo(manifestFile, overwrite = true)
            indexed = false
            mode = "none"
            return true
        }
    }

    private fun restore(backup: File) {
        try {
            File(backup, "chunks.db").copyTo(dbFile, overwrite = true)
            File(backup, "manifest.json").copyTo(manifestFile, overwrite = true)
        } catch (t: Throwable) {
            Log.w(TAG, "restore failed", t)
        }
    }

    private fun close() {
        synchronized(lock) {
            try { db?.close() } catch (_: Throwable) { }
            db = null
        }
    }

    private fun sha256(file: File): String {
        val md = java.security.MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buf = ByteArray(1 shl 16)
            while (true) {
                val n = input.read(buf)
                if (n <= 0) break
                md.update(buf, 0, n)
            }
        }
        return md.digest().joinToString("") { "%02x".format(it) }
    }

    companion object {
        private const val TAG = "KnowledgeStore"
        const val ASSET_ZIP = "knowledge/index.zip"
        const val VERSION = "ALL+1"

        @Volatile
        private var shared: KnowledgeStore? = null

        fun get(context: Context): KnowledgeStore {
            shared?.let { return it }
            return synchronized(this) {
                shared ?: KnowledgeStore(context.applicationContext, File(context.filesDir, "knowledge"))
                    .also { shared = it }
            }
        }

        internal fun terms(query: String): List<String> =
            query.replace(Regex("[\"'*:^(){}\\[\\]]"), " ")
                .split(Regex("\\s+"))
                .map { it.trim() }
                .filter { it.length >= 2 }
                .distinct()

        private fun ftsExpression(query: String, mode: String): String? {
            val ts = terms(query).take(12)
            if (ts.isEmpty()) return null
            return ts.joinToString(" OR ") { t ->
                if (mode == "fts5") "\"" + t + "\"*" else t + "*"
            }
        }

        private fun density(content: String, terms: List<String>): Double {
            val lower = content.lowercase()
            var hits = 0
            terms.forEach { t ->
                var idx = lower.indexOf(t)
                while (idx >= 0 && hits < 40) {
                    hits++
                    idx = lower.indexOf(t, idx + t.length)
                }
            }
            return hits.toDouble() / (content.length.coerceAtLeast(1) / 1000.0)
        }

        private fun snippet(content: String, query: String, radius: Int = 180): String {
            val lower = content.lowercase()
            val first = terms(query).mapNotNull { lower.indexOf(it).takeIf { i -> i >= 0 } }.minOrNull()
                ?: 0
            val from = (first - radius).coerceAtLeast(0)
            val to = (first + radius).coerceAtMost(content.length)
            val body = content.substring(from, to).replace(Regex("\\s+"), " ").trim()
            return (if (from > 0) "…" else "") + body + (if (to < content.length) "…" else "")
        }
    }
}
