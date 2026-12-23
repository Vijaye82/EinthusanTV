package tv.einthusan.app.catalogue

import android.content.Context
import android.content.ContentValues
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import android.util.JsonReader
import android.util.JsonToken
import java.io.File
import java.io.FileInputStream
import java.io.InputStreamReader
import java.nio.charset.StandardCharsets

/**
 * Disk-backed catalogue index. JSON is streamed record-by-record; the full catalogue
 * is never materialised as a String, JSONObject, or in-memory collection.
 */
internal class CatalogueDatabase(context: Context) :
    SQLiteOpenHelper(context.applicationContext, "approved_catalogue.db", null, 5) {

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL("""
            CREATE TABLE catalogue_records (
                movie_id TEXT NOT NULL,
                language TEXT NOT NULL,
                title TEXT NOT NULL,
                title_folded TEXT NOT NULL,
                year INTEGER,
                poster_url TEXT,
                source_url TEXT,
                synopsis TEXT,
                quality_label TEXT,
                must_watch INTEGER NOT NULL DEFAULT 0,
                is_dubbed INTEGER NOT NULL DEFAULT 0,
                has_subtitles INTEGER NOT NULL DEFAULT 0,
                release_date TEXT,
                rating_count INTEGER NOT NULL DEFAULT 0,
                comment_count INTEGER NOT NULL DEFAULT 0,
                genre_ratings_json TEXT,
                trailer_url TEXT,
                wiki_url TEXT,
                PRIMARY KEY(movie_id, language)
            )
        """.trimIndent())
        db.execSQL("CREATE INDEX catalogue_movie_language_idx ON catalogue_records(movie_id, language)")
        db.execSQL("CREATE INDEX catalogue_title_idx ON catalogue_records(language, title_folded)")
        db.execSQL("""
            CREATE TABLE catalogue_professionals (
                movie_id TEXT NOT NULL,
                language TEXT NOT NULL,
                name TEXT NOT NULL,
                name_folded TEXT NOT NULL,
                role TEXT NOT NULL,
                image_url TEXT,
                PRIMARY KEY(movie_id, language, name_folded, role)
            )
        """.trimIndent())
        db.execSQL("CREATE INDEX catalogue_professional_lookup_idx ON catalogue_professionals(language, name_folded, role)")
        db.execSQL("""
            CREATE TABLE catalogue_meta (
                key TEXT PRIMARY KEY NOT NULL,
                value TEXT NOT NULL
            )
        """.trimIndent())
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        // Additive migration: preserve the existing listing index and populate credits
        // on the next verified snapshot refresh.
        if (oldVersion < 2) createProfessionalTable(db)
        if (oldVersion < 3) {
            db.execSQL("ALTER TABLE catalogue_records ADD COLUMN synopsis TEXT")
            db.execSQL("ALTER TABLE catalogue_records ADD COLUMN quality_label TEXT")
            db.execSQL("ALTER TABLE catalogue_records ADD COLUMN is_dubbed INTEGER NOT NULL DEFAULT 0")
            db.execSQL("ALTER TABLE catalogue_records ADD COLUMN has_subtitles INTEGER NOT NULL DEFAULT 0")
            db.execSQL("ALTER TABLE catalogue_records ADD COLUMN release_date TEXT")
            db.execSQL("ALTER TABLE catalogue_records ADD COLUMN rating_count INTEGER NOT NULL DEFAULT 0")
            db.execSQL("ALTER TABLE catalogue_records ADD COLUMN comment_count INTEGER NOT NULL DEFAULT 0")
            db.execSQL("ALTER TABLE catalogue_records ADD COLUMN genre_ratings_json TEXT")
            db.execSQL("ALTER TABLE catalogue_records ADD COLUMN trailer_url TEXT")
            db.execSQL("ALTER TABLE catalogue_records ADD COLUMN wiki_url TEXT")
            // Force one verified re-import so existing v2 rows receive the new audit fields.
            db.delete("catalogue_meta", null, null)
        }
        if (oldVersion < 4) {
            // Re-import the accepted snapshot once so the expanded professional-role
            // index includes Director and Composer credits as well as Cast roles.
            db.delete("catalogue_meta", null, null)
        }
        if (oldVersion < 5) {
            db.execSQL("ALTER TABLE catalogue_records ADD COLUMN must_watch INTEGER NOT NULL DEFAULT 0")
            db.delete("catalogue_meta", null, null)
        }
    }

    private fun createProfessionalTable(db: SQLiteDatabase) {
        db.execSQL("""
            CREATE TABLE IF NOT EXISTS catalogue_professionals (
                movie_id TEXT NOT NULL,
                language TEXT NOT NULL,
                name TEXT NOT NULL,
                name_folded TEXT NOT NULL,
                role TEXT NOT NULL,
                image_url TEXT,
                PRIMARY KEY(movie_id, language, name_folded, role)
            )
        """.trimIndent())
        db.execSQL("CREATE INDEX IF NOT EXISTS catalogue_professional_lookup_idx ON catalogue_professionals(language, name_folded, role)")
    }

    /**
     * Older Fire OS SQLite builds can briefly reject a read while another helper
     * connection is committing the catalogue refresh transaction. Retry only lock
     * contention; propagate every other database error unchanged.
     */
    private inline fun <T> withDatabaseLockRetry(operation: String, block: () -> T): T {
        var lastError: android.database.sqlite.SQLiteDatabaseLockedException? = null
        val delays = longArrayOf(40L, 100L, 220L, 400L, 700L)
        for (attempt in 0..delays.size) {
            try {
                return block()
            } catch (error: android.database.sqlite.SQLiteDatabaseLockedException) {
                lastError = error
                if (attempt == delays.size) break
                try {
                    Thread.sleep(delays[attempt])
                } catch (interrupted: InterruptedException) {
                    Thread.currentThread().interrupt()
                    throw error
                }
            }
        }
        throw IllegalStateException("SQLite remained locked during $operation after bounded retries", lastError)
    }

    fun currentVersion(): String? = withDatabaseLockRetry("read catalogue version") {
        readableDatabase.rawQuery(
            "SELECT value FROM catalogue_meta WHERE key='catalogue_version'", null
        ).use { if (it.moveToFirst()) it.getString(0) else null }
    }

    fun currentFingerprint(): String? = withDatabaseLockRetry("read catalogue fingerprint") {
        readableDatabase.rawQuery(
            "SELECT value FROM catalogue_meta WHERE key='content_sha256'", null
        ).use { if (it.moveToFirst()) it.getString(0) else null }
    }

    fun recordCount(): Long = withDatabaseLockRetry("count catalogue records") {
        readableDatabase.rawQuery(
            "SELECT COUNT(*) FROM catalogue_records", null
        ).use { if (it.moveToFirst()) it.getLong(0) else 0L }
    }

    fun professionalCreditCount(): Long = withDatabaseLockRetry("count professional credits") {
        readableDatabase.rawQuery(
            "SELECT COUNT(*) FROM catalogue_professionals", null
        ).use { if (it.moveToFirst()) it.getLong(0) else 0L }
    }

    /** Replaces the index atomically. A parse/count failure rolls back to the old catalogue. */
    fun replaceFromJson(file: File, expectedCount: Int, version: String, fingerprint: String): Int {
        val db = writableDatabase
        var inserted = 0
        db.beginTransaction()
        try {
            db.delete("catalogue_professionals", null, null)
            db.delete("catalogue_records", null, null)
            JsonReader(InputStreamReader(FileInputStream(file), StandardCharsets.UTF_8)).use { reader ->
                reader.beginObject()
                while (reader.hasNext()) {
                    when (reader.nextName()) {
                        "records" -> {
                            reader.beginArray()
                            while (reader.hasNext()) {
                                val parsed = readRecord(reader) ?: continue
                                db.insertOrThrow("catalogue_records", null, parsed.movie)
                                parsed.professionals.forEach { credit ->
                                    db.insertWithOnConflict(
                                        "catalogue_professionals", null, credit,
                                        SQLiteDatabase.CONFLICT_IGNORE
                                    )
                                }
                                inserted++
                            }
                            reader.endArray()
                        }
                        else -> reader.skipValue()
                    }
                }
                reader.endObject()
            }
            require(inserted == expectedCount) {
                "Catalogue record count mismatch: expected $expectedCount, parsed $inserted"
            }
            putMeta(db, "catalogue_version", version)
            putMeta(db, "content_sha256", fingerprint)
            putMeta(db, "record_count", inserted.toString())
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
        return inserted
    }

    private data class ParsedRecord(
        val movie: ContentValues,
        val professionals: List<ContentValues>
    )

    private fun readRecord(reader: JsonReader): ParsedRecord? {
        var id = ""
        var language = ""
        var title = ""
        var year: Long? = null
        var poster: String? = null
        var source: String? = null
        var synopsis: String? = null
        var qualityLabel: String? = null
        var mustWatch = false
        var dubbed = false
        var hasSubtitles = false
        var releaseDate: String? = null
        var ratingCount = 0L
        var commentCount = 0L
        var genreRatings = org.json.JSONObject()
        var trailerUrl: String? = null
        var wikiUrl: String? = null
        val professionals = mutableListOf<ContentValues>()
        reader.beginObject()
        while (reader.hasNext()) {
            when (reader.nextName()) {
                "movie_id" -> id = reader.nextString()
                "language" -> language = reader.nextString()
                "title" -> title = reader.nextString()
                "year" -> year = if (reader.peek() == JsonToken.NULL) { reader.nextNull(); null } else reader.nextLong()
                "poster_url" -> poster = readNullableString(reader)
                "source_url" -> source = readNullableString(reader)
                "synopsis" -> synopsis = readNullableString(reader)
                "quality_indicators" -> {
                    if (reader.peek() == JsonToken.NULL) reader.nextNull() else {
                        val labels = mutableListOf<String>()
                        reader.beginArray()
                        while (reader.hasNext()) labels += reader.nextString()
                        reader.endArray()
                        qualityLabel = labels.map { label ->
                            when (label.trim().lowercase()) {
                                "ultrahd", "uhd" -> "UHD"
                                "true4k", "4k" -> "4K"
                                else -> label.trim().uppercase()
                            }
                        }.distinct().joinToString(",").takeIf { it.isNotBlank() }
                    }
                }
                "must_watch" -> mustWatch = if (reader.peek() == JsonToken.NULL) { reader.nextNull(); false } else reader.nextBoolean()
                "dubbed" -> dubbed = if (reader.peek() == JsonToken.NULL) { reader.nextNull(); false } else reader.nextBoolean()
                "subtitle_available" -> hasSubtitles = if (reader.peek() == JsonToken.NULL) { reader.nextNull(); false } else reader.nextBoolean()
                "release_date" -> releaseDate = readNullableString(reader)
                "rating_count" -> ratingCount = if (reader.peek() == JsonToken.NULL) { reader.nextNull(); 0L } else reader.nextLong()
                "comment_count" -> commentCount = if (reader.peek() == JsonToken.NULL) { reader.nextNull(); 0L } else reader.nextLong()
                "genre_ratings" -> {
                    if (reader.peek() == JsonToken.NULL) reader.nextNull() else {
                        genreRatings = org.json.JSONObject()
                        reader.beginObject()
                        while (reader.hasNext()) {
                            val key = reader.nextName()
                            if (reader.peek() == JsonToken.NULL) reader.nextNull()
                            else if (reader.peek() == JsonToken.NUMBER) genreRatings.put(key, reader.nextDouble())
                            else reader.skipValue()
                        }
                        reader.endObject()
                    }
                }
                "trailer_url" -> trailerUrl = readNullableString(reader)
                "wiki_url" -> wikiUrl = readNullableString(reader)
                "professionals" -> {
                    if (reader.peek() == JsonToken.NULL) {
                        reader.nextNull()
                    } else {
                        reader.beginArray()
                        while (reader.hasNext()) {
                            readProfessional(reader)?.let { professionals += it }
                        }
                        reader.endArray()
                    }
                }
                else -> reader.skipValue()
            }
        }
        reader.endObject()
        if (id.isBlank() || language.isBlank()) return null
        val movie = ContentValues().apply {
            put("movie_id", id)
            put("language", language)
            put("title", title)
            put("title_folded", title.trim().lowercase())
            if (year == null) putNull("year") else put("year", year)
            if (poster == null) putNull("poster_url") else put("poster_url", poster)
            if (source == null) putNull("source_url") else put("source_url", source)
            if (synopsis == null) putNull("synopsis") else put("synopsis", synopsis)
            if (qualityLabel == null) putNull("quality_label") else put("quality_label", qualityLabel)
            put("must_watch", if (mustWatch) 1 else 0)
            put("is_dubbed", if (dubbed) 1 else 0)
            put("has_subtitles", if (hasSubtitles) 1 else 0)
            if (releaseDate == null) putNull("release_date") else put("release_date", releaseDate)
            put("rating_count", ratingCount)
            put("comment_count", commentCount)
            put("genre_ratings_json", genreRatings.toString())
            if (trailerUrl == null) putNull("trailer_url") else put("trailer_url", trailerUrl)
            if (wikiUrl == null) putNull("wiki_url") else put("wiki_url", wikiUrl)
        }
        return ParsedRecord(movie, professionals.map { credit ->
            ContentValues(credit).apply {
                put("movie_id", id)
                put("language", language.lowercase())
            }
        })
    }

    private fun readProfessional(reader: JsonReader): ContentValues? {
        var name = ""
        var role = ""
        var imageUrl: String? = null
        reader.beginObject()
        while (reader.hasNext()) {
            when (reader.nextName()) {
                "name" -> name = readNullableString(reader).orEmpty()
                "role" -> role = readNullableString(reader).orEmpty()
                "image_url" -> imageUrl = readNullableString(reader)
                else -> reader.skipValue()
            }
        }
        reader.endObject()
        val normalizedRole = role.trim().replace(Regex("\\s+"), " ")
        if (name.isBlank() || normalizedRole.isBlank()) return null
        return ContentValues().apply {
            put("name", name.trim())
            put("name_folded", name.trim().lowercase())
            put("role", normalizedRole)
            if (imageUrl == null) putNull("image_url") else put("image_url", imageUrl)
        }
    }

    private fun readNullableString(reader: JsonReader): String? =
        if (reader.peek() == JsonToken.NULL) { reader.nextNull(); null } else reader.nextString()

    private fun putMeta(db: SQLiteDatabase, key: String, value: String) {
        db.insertWithOnConflict(
            "catalogue_meta", null,
            ContentValues().apply { put("key", key); put("value", value) },
            SQLiteDatabase.CONFLICT_REPLACE
        )
    }

    /**
     * Returns the approved audit records for one language. Rating discovery uses the
     * audited category scores rather than the live website search ordering.
     * The caller performs threshold filtering and paging after this bounded language read.
     */
    fun findAllByLanguage(language: String): List<ContentValues> {
        val foldedLanguage = language.trim().lowercase()
        if (foldedLanguage.isBlank()) return emptyList()
        return readableDatabase.query(
            "catalogue_records", null, "language=?",
            arrayOf(foldedLanguage), null, null, "title_folded ASC"
        ).use { cursor ->
            buildList {
                while (cursor.moveToNext()) add(ContentValues().apply {
                    cursor.columnNames.forEach { name ->
                        val index = cursor.getColumnIndex(name)
                        if (index >= 0 && !cursor.isNull(index)) put(name, cursor.getString(index))
                    }
                })
            }
        }
    }

    /** Number of locally indexed records carrying the audited Most Watched flag. */
    fun mostWatchedRecordCount(): Long = readableDatabase.rawQuery(
        "SELECT COUNT(*) FROM catalogue_records WHERE must_watch=1", null
    ).use { cursor -> if (cursor.moveToFirst()) cursor.getLong(0) else 0L }

    /** All audit records explicitly marked Most Watched, optionally scoped to one language. */
    fun findMostWatched(language: String? = null): List<ContentValues> {
        val foldedLanguage = language?.trim()?.lowercase()?.takeIf { it.isNotBlank() }
        val selection = if (foldedLanguage == null) "must_watch=1" else "must_watch=1 AND LOWER(TRIM(language))=?"
        val args = if (foldedLanguage == null) null else arrayOf(foldedLanguage)
        return withDatabaseLockRetry("read Most Watched audit records") {
            readableDatabase.query("catalogue_records", null, selection, args, null, null, "title_folded ASC").use { cursor ->
                buildList {
                    while (cursor.moveToNext()) add(ContentValues().apply {
                        cursor.columnNames.forEach { name -> val index = cursor.getColumnIndex(name); if (index >= 0 && !cursor.isNull(index)) put(name, cursor.getString(index)) }
                    })
                }
            }
        }
    }

    /** Latest audited records, ordered by release date, with a bounded result size. */
    fun findRecentlyAdded(limit: Int = 18, language: String? = null): List<ContentValues> {
        val safeLimit = limit.coerceIn(1, 100)
        val foldedLanguage = language?.trim()?.lowercase()?.takeIf { it.isNotBlank() }
        val selection = if (foldedLanguage == null) null else "language=?"
        val args = if (foldedLanguage == null) null else arrayOf(foldedLanguage)
        return withDatabaseLockRetry("read recently added audit records") {
            readableDatabase.query(
                "catalogue_records", null, selection, args, null, null,
                "CASE WHEN release_date IS NOT NULL AND TRIM(release_date) != '' THEN release_date ELSE '' END DESC, year DESC, title_folded ASC",
                safeLimit.toString()
            ).use { cursor ->
                buildList {
                    while (cursor.moveToNext()) add(ContentValues().apply {
                        cursor.columnNames.forEach { name ->
                            val index = cursor.getColumnIndex(name)
                            if (index >= 0 && !cursor.isNull(index)) put(name, cursor.getString(index))
                        }
                    })
                }
            }
        }
    }

    /**
     * Resolves a bounded live result page against the audit index in batched,
     * language-scoped queries. Keys are "language|movieId"; missing rows are omitted.
     */
    fun findByMovieIds(identities: List<Pair<String, String>>): Map<String, ContentValues> {
        val grouped = identities.mapNotNull { (movieId, language) ->
            val id = movieId.trim()
            val lang = language.trim().lowercase()
            if (id.isBlank() || lang.isBlank()) null else lang to id
        }.distinct().groupBy({ it.first }, { it.second })
        if (grouped.isEmpty()) return emptyMap()

        return withDatabaseLockRetry("bulk audit lookup") {
            val result = linkedMapOf<String, ContentValues>()
            val db = readableDatabase
            // Stay comfortably below SQLite's historical 999 bind-parameter limit.
            grouped.forEach { (language, ids) ->
                ids.distinct().chunked(800).forEach { batch ->
                    val placeholders = batch.joinToString(",") { "?" }
                    db.rawQuery(
                        "SELECT * FROM catalogue_records WHERE language = ? AND movie_id IN ($placeholders)",
                        (listOf(language) + batch).toTypedArray()
                    ).use { cursor ->
                        while (cursor.moveToNext()) {
                            val movieId = cursor.getString(cursor.getColumnIndexOrThrow("movie_id"))
                            val row = ContentValues().apply {
                                cursor.columnNames.forEach { column ->
                                    val index = cursor.getColumnIndex(column)
                                    if (index >= 0 && !cursor.isNull(index)) put(column, cursor.getString(index))
                                }
                            }
                            result["$language|$movieId"] = row
                        }
                    }
                }
            }
            result
        }
    }

    /**
     * Resolve a trailer from a confidently identical original-language catalogue record.
     * wiki_url is the cross-language film identity; title-only matches are deliberately excluded.
     */
    fun findOriginalLanguageTrailerByWikiUrl(wikiUrl: String): String? {
        val identity = wikiUrl.trim()
        if (identity.isBlank()) return null
        return readableDatabase.query(
            "catalogue_records",
            arrayOf("trailer_url"),
            "wiki_url=? AND is_dubbed=0 AND trailer_url IS NOT NULL AND TRIM(trailer_url)<>''",
            arrayOf(identity),
            null, null,
            "language ASC",
            "1"
        ).use { cursor ->
            if (cursor.moveToFirst()) cursor.getString(0)?.trim()?.takeIf { it.isNotBlank() } else null
        }
    }

    fun findByMovieId(movieId: String, language: String): ContentValues? =
        readableDatabase.query(
            "catalogue_records", null, "movie_id=? AND language=?",
            arrayOf(movieId, language.lowercase()), null, null, null, "1"
        ).use { cursor ->
            if (!cursor.moveToFirst()) null else ContentValues().apply {
                cursor.columnNames.forEach { name ->
                    val index = cursor.getColumnIndex(name)
                    if (index >= 0 && !cursor.isNull(index)) put(name, cursor.getString(index))
                }
            }
        }

    /**
     * Finds a person's Lead/Supporting film credits from the local audit index.
     * The indexed lookup returns a small, newest-first page without scanning JSON in memory.
     */
    fun findMoviesByProfessional(name: String, language: String, limit: Int = 1): List<ContentValues> {
        val foldedName = name.trim().lowercase()
        val foldedLanguage = language.trim().lowercase()
        if (foldedName.isEmpty() || foldedLanguage.isEmpty()) return emptyList()
        return readableDatabase.rawQuery(
            """
                SELECT DISTINCT
                    m.movie_id, m.language, m.title, m.year, m.poster_url, m.source_url,
                    m.quality_label, m.is_dubbed, m.has_subtitles
                FROM catalogue_records m
                INNER JOIN catalogue_professionals p
                    ON p.movie_id = m.movie_id AND p.language = m.language
                WHERE p.language = ? AND p.name_folded = ?
                    AND p.role IN ('Lead', 'Supporting')
                ORDER BY CASE
                    WHEN m.release_date IS NOT NULL AND TRIM(m.release_date) <> '' THEN m.release_date
                    ELSE printf('%04d-12-31', COALESCE(m.year, 0))
                END DESC, COALESCE(m.year, 0) DESC, m.title COLLATE NOCASE ASC
                LIMIT ?
            """.trimIndent(),
            arrayOf(foldedLanguage, foldedName, limit.coerceIn(1, 20).toString())
        ).use { cursor ->
            buildList {
                while (cursor.moveToNext()) add(ContentValues().apply {
                    for (index in cursor.columnNames.indices) {
                        if (!cursor.isNull(index)) put(cursor.getColumnName(index), cursor.getString(index))
                    }
                })
            }
        }
    }

    /**
     * Finds an exact professional credit in the local audit index. Role matching is
     * case-insensitive and accepts only the requested credit category.
     */
    fun findMoviesByProfessionalRole(
        name: String,
        language: String,
        roles: List<String>,
        limit: Int = 1
    ): List<ContentValues> {
        val foldedName = name.trim().lowercase()
        val foldedLanguage = language.trim().lowercase()
        val normalizedRoles = roles.map { it.trim().lowercase() }.filter { it.isNotBlank() }.distinct()
        if (foldedName.isEmpty() || foldedLanguage.isEmpty() || normalizedRoles.isEmpty()) return emptyList()
        val placeholders = normalizedRoles.joinToString(",") { "?" }
        val args = listOf(foldedLanguage, foldedName) + normalizedRoles
        return readableDatabase.rawQuery(
            """
                SELECT DISTINCT
                    m.movie_id, m.language, m.title, m.year, m.poster_url, m.source_url,
                    m.quality_label, m.is_dubbed, m.has_subtitles
                FROM catalogue_records m
                INNER JOIN catalogue_professionals p
                    ON p.movie_id = m.movie_id AND p.language = m.language
                WHERE p.language = ? AND p.name_folded = ?
                    AND LOWER(TRIM(p.role)) IN ($placeholders)
                ORDER BY COALESCE(m.year, 0) DESC, m.title COLLATE NOCASE ASC
                LIMIT ?
            """.trimIndent(),
            (args + limit.coerceIn(1, 20).toString()).toTypedArray()
        ).use { cursor ->
            buildList {
                while (cursor.moveToNext()) add(ContentValues().apply {
                    for (index in cursor.columnNames.indices) {
                        if (!cursor.isNull(index)) put(cursor.getColumnName(index), cursor.getString(index))
                    }
                })
            }
        }
    }

    /**
     * Languages with at least minimumMovieCount distinct title-bearing films for at
     * least one composer identity. Raw audit names remain untouched; verified aliases
     * are grouped only in this read/query layer.
     */
    fun findComposerLanguages(minimumMovieCount: Int = 8): List<String> {
        val minimum = minimumMovieCount.coerceAtLeast(1)
        val groups = linkedMapOf<Pair<String, String>, MutableSet<String>>()
        readableDatabase.rawQuery(
            """
                SELECT LOWER(TRIM(m.language)) AS language, TRIM(p.name) AS name, m.movie_id
                FROM catalogue_records m
                INNER JOIN catalogue_professionals p
                    ON p.movie_id = m.movie_id
                    AND LOWER(TRIM(p.language)) = LOWER(TRIM(m.language))
                WHERE LOWER(TRIM(p.role)) IN ('composer', 'music director')
                    AND TRIM(p.name) <> '' AND TRIM(m.title) <> ''
                GROUP BY LOWER(TRIM(m.language)), TRIM(p.name), m.movie_id
            """.trimIndent(), null
        ).use { cursor ->
            while (cursor.moveToNext()) {
                val language = cursor.getString(0).orEmpty()
                val name = cursor.getString(1).orEmpty()
                val movieId = cursor.getString(2).orEmpty()
                val identity = ComposerAliasRegistry.canonicalKey(language, name)
                groups.getOrPut(language to identity) { linkedSetOf() }.add(movieId)
            }
        }
        return groups.entries.asSequence()
            .filter { it.value.size >= minimum }
            .map { it.key.first }
            .distinct()
            .sorted()
            .toList()
    }

    /** Composer identities meeting the threshold, with verified aliases counted once. */
    fun findComposerNames(language: String, minimumMovieCount: Int = 8): List<String> {
        val foldedLanguage = language.trim().lowercase()
        if (foldedLanguage.isBlank()) return emptyList()
        val minimum = minimumMovieCount.coerceAtLeast(1)
        val groups = linkedMapOf<String, Pair<String, MutableSet<String>>>()
        readableDatabase.rawQuery(
            """
                SELECT TRIM(p.name) AS name, m.movie_id
                FROM catalogue_professionals p
                INNER JOIN catalogue_records m
                    ON m.movie_id = p.movie_id
                    AND LOWER(TRIM(m.language)) = LOWER(TRIM(p.language))
                WHERE LOWER(TRIM(p.language)) = ?
                    AND LOWER(TRIM(p.role)) IN ('composer', 'music director')
                    AND TRIM(p.name) <> '' AND TRIM(m.title) <> ''
                GROUP BY TRIM(p.name), m.movie_id
            """.trimIndent(),
            arrayOf(foldedLanguage)
        ).use { cursor ->
            while (cursor.moveToNext()) {
                val name = cursor.getString(0).orEmpty()
                val movieId = cursor.getString(1).orEmpty()
                val key = ComposerAliasRegistry.canonicalKey(foldedLanguage, name)
                val entry = groups.getOrPut(key) { ComposerAliasRegistry.displayName(foldedLanguage, name) to linkedSetOf() }
                entry.second.add(movieId)
            }
        }
        return groups.values.filter { it.second.size >= minimum }
            .map { it.first }
            .sortedBy { it.lowercase() }
    }

    /**
     * Temporary read-only Test Shelf diagnostics. Counts are derived from the same
     * title-valid Composer/Music Director credits used by the shelf eligibility query.
     */
    fun composerDiagnosticSummary(minimumMovieCount: Int = 8): List<String> {
        val minimum = minimumMovieCount.coerceAtLeast(1)
        return withDatabaseLockRetry("read composer diagnostic summary") {
            readableDatabase.rawQuery(
                """
                    WITH joined_rows AS (
                        SELECT LOWER(TRIM(m.language)) AS language, p.name, p.name_folded,
                            LOWER(TRIM(p.name)) AS sqlite_name_folded,
                            LOWER(TRIM(p.role)) AS role,
                            m.movie_id, m.title
                        FROM catalogue_professionals p
                        INNER JOIN catalogue_records m
                            ON m.movie_id = p.movie_id
                            AND LOWER(TRIM(m.language)) = LOWER(TRIM(p.language))
                    ),
                    role_rows AS (
                        SELECT * FROM joined_rows
                        WHERE role IN ('composer', 'music director')
                    ),
                    valid_rows AS (
                        SELECT * FROM role_rows
                        WHERE TRIM(name) <> '' AND TRIM(title) <> ''
                    ),
                    folded_stats AS (
                        SELECT language, name_folded AS person_key,
                            COUNT(DISTINCT movie_id) AS film_count,
                            SUM(CASE WHEN role = 'music director' THEN 1 ELSE 0 END) AS music_director_credits,
                            SUM(CASE WHEN role = 'composer' THEN 1 ELSE 0 END) AS composer_credits
                        FROM valid_rows
                        GROUP BY language, name_folded
                    ),
                    sqlite_stats AS (
                        SELECT language, sqlite_name_folded AS person_key,
                            COUNT(DISTINCT movie_id) AS film_count
                        FROM valid_rows
                        GROUP BY language, sqlite_name_folded
                    ),
                    folded_totals AS (
                        SELECT language, SUM(music_director_credits) AS music_director_credits,
                            SUM(composer_credits) AS composer_credits,
                            COUNT(*) AS folded_name_groups,
                            SUM(CASE WHEN film_count >= ? THEN 1 ELSE 0 END) AS folded_eligible
                        FROM folded_stats GROUP BY language
                    ),
                    sqlite_totals AS (
                        SELECT language, COUNT(*) AS sqlite_name_groups,
                            SUM(CASE WHEN film_count >= ? THEN 1 ELSE 0 END) AS sqlite_eligible
                        FROM sqlite_stats GROUP BY language
                    ),
                    stage_totals AS (
                        SELECT language, COUNT(*) AS joined_rows,
                            SUM(CASE WHEN role IN ('composer', 'music director') THEN 1 ELSE 0 END) AS role_rows,
                            SUM(CASE WHEN role IN ('composer', 'music director')
                                AND TRIM(name) <> '' AND TRIM(title) <> '' THEN 1 ELSE 0 END) AS valid_rows,
                            SUM(CASE WHEN role IN ('composer', 'music director')
                                AND TRIM(name) <> '' AND name_folded <> LOWER(TRIM(name)) THEN 1 ELSE 0 END) AS folded_mismatch_rows
                        FROM joined_rows GROUP BY language
                    )
                    SELECT s.language, s.joined_rows, s.role_rows, s.valid_rows,
                        COALESCE(f.music_director_credits, 0), COALESCE(f.composer_credits, 0),
                        COALESCE(f.folded_name_groups, 0), COALESCE(q.sqlite_name_groups, 0),
                        COALESCE(f.folded_eligible, 0), COALESCE(q.sqlite_eligible, 0),
                        s.folded_mismatch_rows
                    FROM stage_totals s
                    LEFT JOIN folded_totals f ON f.language = s.language
                    LEFT JOIN sqlite_totals q ON q.language = s.language
                    ORDER BY s.language COLLATE NOCASE ASC
                """.trimIndent(),
                arrayOf(minimum.toString(), minimum.toString())
            ).use { cursor ->
                buildList {
                    while (cursor.moveToNext()) {
                        add(
                            "language=${cursor.getString(0)} joinedRows=${cursor.getLong(1)} " +
                                "roleRows=${cursor.getLong(2)} validRows=${cursor.getLong(3)} " +
                                "musicDirectorCredits=${cursor.getLong(4)} composerCredits=${cursor.getLong(5)} " +
                                "foldedNameGroups=${cursor.getLong(6)} sqliteNameGroups=${cursor.getLong(7)} " +
                                "foldedEligible=${cursor.getLong(8)} sqliteEligible=${cursor.getLong(9)} " +
                                "foldedMismatchRows=${cursor.getLong(10)}"
                        )
                    }
                }
            }
        }
    }
    /** Audited films credited to a composer identity, including only verified aliases. */
    fun findMoviesByComposer(name: String, language: String): List<ContentValues> {
        val foldedLanguage = language.trim().lowercase()
        if (name.isBlank() || foldedLanguage.isBlank()) return emptyList()
        val aliasNames = ComposerAliasRegistry.aliasesFor(foldedLanguage, name)
            .map { it.trim().lowercase() }
            .distinct()
        if (aliasNames.isEmpty()) return emptyList()
        val placeholders = aliasNames.joinToString(",") { "?" }
        val args = listOf(foldedLanguage, foldedLanguage) + aliasNames
        return readableDatabase.rawQuery(
            """
                SELECT DISTINCT
                    m.movie_id, m.language, m.title, m.year, m.poster_url, m.source_url,
                    m.quality_label, m.is_dubbed, m.has_subtitles
                FROM catalogue_records m
                INNER JOIN catalogue_professionals p
                    ON p.movie_id = m.movie_id
                    AND LOWER(TRIM(p.language)) = LOWER(TRIM(m.language))
                WHERE LOWER(TRIM(m.language)) = ? AND LOWER(TRIM(p.language)) = ?
                    AND LOWER(TRIM(p.name)) IN ($placeholders)
                    AND LOWER(TRIM(p.role)) IN ('composer', 'music director')
                GROUP BY m.movie_id, m.language
                ORDER BY m.movie_id ASC
            """.trimIndent(),
            args.toTypedArray()
        ).use { cursor ->
            buildList {
                while (cursor.moveToNext()) add(ContentValues().apply {
                    for (index in cursor.columnNames.indices) {
                        if (!cursor.isNull(index)) put(cursor.getColumnName(index), cursor.getString(index))
                    }
                })
            }
        }
    }

    /**
     * Resolves the newest audit-backed preview for many browse people in one indexed
     * SQLite query. This avoids serial per-person database round trips on TV hardware.
     * The returned name_folded field lets callers preserve the official website order.
     */
    fun findLatestMoviesByProfessionals(
        names: List<String>,
        language: String,
        roles: List<String>
    ): List<ContentValues> {
        val foldedNames = names.map { it.trim().lowercase() }.filter { it.isNotBlank() }.distinct()
        val foldedLanguage = language.trim().lowercase()
        val normalizedRoles = roles.map { it.trim().lowercase() }.filter { it.isNotBlank() }.distinct()
        if (foldedNames.isEmpty() || foldedLanguage.isEmpty() || normalizedRoles.isEmpty()) return emptyList()
        val namePlaceholders = foldedNames.joinToString(",") { "?" }
        val rolePlaceholders = normalizedRoles.joinToString(",") { "?" }
        val args = listOf(foldedLanguage) + foldedNames + normalizedRoles + normalizedRoles
        return readableDatabase.rawQuery(
            """
                SELECT p.name_folded, m.movie_id, m.language, m.title, m.year, m.poster_url,
                    m.source_url, m.quality_label, m.is_dubbed, m.has_subtitles
                FROM catalogue_professionals p
                INNER JOIN catalogue_records m
                    ON m.movie_id = p.movie_id AND m.language = p.language
                WHERE p.language = ?
                    AND p.name_folded IN ($namePlaceholders)
                    AND LOWER(TRIM(p.role)) IN ($rolePlaceholders)
                    AND m.movie_id = (
                        SELECT p2.movie_id
                        FROM catalogue_professionals p2
                        INNER JOIN catalogue_records m2
                            ON m2.movie_id = p2.movie_id AND m2.language = p2.language
                        WHERE p2.language = p.language
                            AND p2.name_folded = p.name_folded
                            AND LOWER(TRIM(p2.role)) IN ($rolePlaceholders)
                        ORDER BY COALESCE(m2.year, 0) DESC, m2.title COLLATE NOCASE ASC
                        LIMIT 1
                    )
                GROUP BY p.name_folded
                ORDER BY p.name_folded COLLATE NOCASE ASC
            """.trimIndent(),
            args.toTypedArray()
        ).use { cursor ->
            buildList {
                while (cursor.moveToNext()) add(ContentValues().apply {
                    for (index in cursor.columnNames.indices) {
                        if (!cursor.isNull(index)) put(cursor.getColumnName(index), cursor.getString(index))
                    }
                })
            }
        }
    }

    /** Local title matches used only as an immediate preview while live search loads. */
    fun searchPreviewTitles(query: String, language: String, limit: Int = 20): List<ContentValues> {
        val term = query.trim().lowercase()
        val foldedLanguage = language.trim().lowercase()
        if (term.length < 2 || foldedLanguage.isBlank()) return emptyList()
        return readableDatabase.query(
            "catalogue_records",
            arrayOf("movie_id", "language", "title", "year", "poster_url", "source_url",
                "quality_label", "is_dubbed", "has_subtitles"),
            "language=? AND title_folded LIKE ?",
            arrayOf(foldedLanguage, "%$term%"),
            null, null, "title_folded ASC", limit.coerceIn(1, 40).toString()
        ).use { cursor ->
            buildList {
                while (cursor.moveToNext()) add(ContentValues().apply {
                    cursor.columnNames.forEach { column ->
                        val index = cursor.getColumnIndex(column)
                        if (index >= 0 && !cursor.isNull(index)) put(column, cursor.getString(index))
                    }
                })
            }
        }
    }

    /** Prefix search uses the language/title index and returns only the requested page. */
    fun searchTitles(query: String, language: String, limit: Int = 50): List<ContentValues> {
        val prefix = query.trim().lowercase()
        if (prefix.isEmpty()) return emptyList()
        return readableDatabase.query(
            "catalogue_records", arrayOf("movie_id", "language", "title", "year", "poster_url", "source_url"),
            "language=? AND title_folded LIKE ?",
            arrayOf(language.lowercase(), "$prefix%"),
            null, null, "title_folded ASC", limit.coerceIn(1, 100).toString()
        ).use { cursor ->
            buildList {
                while (cursor.moveToNext()) add(ContentValues().apply {
                    cursor.columnNames.forEach { name ->
                        val index = cursor.getColumnIndex(name)
                        if (index >= 0 && !cursor.isNull(index)) put(name, cursor.getString(index))
                    }
                })
            }
        }
    }
}
