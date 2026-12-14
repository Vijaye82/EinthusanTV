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
    SQLiteOpenHelper(context.applicationContext, "approved_catalogue.db", null, 2) {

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

    fun currentVersion(): String? = readableDatabase.rawQuery(
        "SELECT value FROM catalogue_meta WHERE key='catalogue_version'", null
    ).use { if (it.moveToFirst()) it.getString(0) else null }

    fun currentFingerprint(): String? = readableDatabase.rawQuery(
        "SELECT value FROM catalogue_meta WHERE key='content_sha256'", null
    ).use { if (it.moveToFirst()) it.getString(0) else null }

    fun recordCount(): Long = readableDatabase.rawQuery(
        "SELECT COUNT(*) FROM catalogue_records", null
    ).use { if (it.moveToFirst()) it.getLong(0) else 0L }

    fun professionalCreditCount(): Long = readableDatabase.rawQuery(
        "SELECT COUNT(*) FROM catalogue_professionals", null
    ).use { if (it.moveToFirst()) it.getLong(0) else 0L }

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
        val normalizedRole = role.trim().lowercase()
        if (name.isBlank() || normalizedRole !in setOf("lead", "supporting")) return null
        return ContentValues().apply {
            put("name", name.trim())
            put("name_folded", name.trim().lowercase())
            put("role", if (normalizedRole == "lead") "Lead" else "Supporting")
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
                SELECT DISTINCT m.movie_id, m.language, m.title, m.year, m.poster_url, m.source_url
                FROM catalogue_records m
                INNER JOIN catalogue_professionals p
                    ON p.movie_id = m.movie_id AND p.language = m.language
                WHERE p.language = ? AND p.name_folded = ?
                    AND p.role IN ('Lead', 'Supporting')
                ORDER BY COALESCE(m.year, 0) DESC, m.title COLLATE NOCASE ASC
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
