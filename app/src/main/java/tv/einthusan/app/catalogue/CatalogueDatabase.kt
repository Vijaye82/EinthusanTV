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
    SQLiteOpenHelper(context.applicationContext, "approved_catalogue.db", null, 1) {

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
            CREATE TABLE catalogue_meta (
                key TEXT PRIMARY KEY NOT NULL,
                value TEXT NOT NULL
            )
        """.trimIndent())
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        // Versioned migrations will be added here; never drop a valid catalogue implicitly.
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

    /** Replaces the index atomically. A parse/count failure rolls back to the old catalogue. */
    fun replaceFromJson(file: File, expectedCount: Int, version: String, fingerprint: String): Int {
        val db = writableDatabase
        var inserted = 0
        db.beginTransaction()
        try {
            db.delete("catalogue_records", null, null)
            JsonReader(InputStreamReader(FileInputStream(file), StandardCharsets.UTF_8)).use { reader ->
                reader.beginObject()
                while (reader.hasNext()) {
                    when (reader.nextName()) {
                        "records" -> {
                            reader.beginArray()
                            while (reader.hasNext()) {
                                val values = readRecord(reader) ?: continue
                                db.insertOrThrow("catalogue_records", null, values)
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

    private fun readRecord(reader: JsonReader): ContentValues? {
        var id = ""
        var language = ""
        var title = ""
        var year: Long? = null
        var poster: String? = null
        var source: String? = null
        reader.beginObject()
        while (reader.hasNext()) {
            when (reader.nextName()) {
                "movie_id" -> id = reader.nextString()
                "language" -> language = reader.nextString()
                "title" -> title = reader.nextString()
                "year" -> year = if (reader.peek() == JsonToken.NULL) { reader.nextNull(); null } else reader.nextLong()
                "poster_url" -> poster = readNullableString(reader)
                "source_url" -> source = readNullableString(reader)
                else -> reader.skipValue()
            }
        }
        reader.endObject()
        if (id.isBlank() || language.isBlank()) return null
        return ContentValues().apply {
            put("movie_id", id)
            put("language", language)
            put("title", title)
            put("title_folded", title.trim().lowercase())
            if (year == null) putNull("year") else put("year", year)
            if (poster == null) putNull("poster_url") else put("poster_url", poster)
            if (source == null) putNull("source_url") else put("source_url", source)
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
