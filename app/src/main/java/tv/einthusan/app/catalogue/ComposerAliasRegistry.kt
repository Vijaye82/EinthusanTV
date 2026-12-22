package tv.einthusan.app.catalogue

/**
 * Curated, language-scoped composer aliases.
 *
 * This is deliberately separate from the raw audit snapshot and SQLite credit rows.
 * Add an alias only when identity is supported by a reliable reference; never infer
 * identity from fuzzy string similarity. Counts are always unions of distinct movie IDs.
 */
internal object ComposerAliasRegistry {
    private data class AliasGroup(
        val language: String,
        val canonical: String,
        val names: Set<String>
    )

    private val groups = listOf(
        AliasGroup(
            language = "bengali",
            canonical = "Debojyoti Mishra",
            names = setOf("Debojyoti Mishra", "Debajyoti Mishra")
        ),
        AliasGroup(
            language = "hindi",
            canonical = "Debojyoti Mishra",
            names = setOf("Debojyoti Mishra", "Debajyoti Mishra")
        ),
        AliasGroup(
            language = "tamil",
            canonical = "A. R. Rahman",
            names = setOf("A. R. Rahman", "A.R. Rahman", "A.R Rahman", "A.R.Rahman")
        ),
        AliasGroup(
            language = "hindi",
            canonical = "A. R. Rahman",
            names = setOf("A. R. Rahman", "A.R. Rahman", "A.R Rahman")
        )
    )

    private fun normalized(value: String): String =
        value.trim().lowercase().replace(Regex("\\s+"), " ")

    private fun group(language: String, name: String): AliasGroup? {
        val lang = language.trim().lowercase()
        val candidate = normalized(name)
        return groups.firstOrNull { it.language == lang && it.names.any { alias -> normalized(alias) == candidate } }
    }

    fun canonicalKey(language: String, name: String): String =
        group(language, name)?.let { normalized(it.canonical) } ?: normalized(name)

    fun displayName(language: String, name: String): String =
        group(language, name)?.canonical ?: name.trim()

    fun aliasesFor(language: String, name: String): Set<String> {
        val match = group(language, name) ?: return setOf(name.trim())
        return match.names
    }
}
