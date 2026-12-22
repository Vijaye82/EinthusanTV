package tv.einthusan.app.catalogue

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class ComposerAliasRegistryTest {
    @Test
    fun bengaliAndHindiDebojyotiAliasesResolveOnlyInTheirCuratedLanguages() {
        assertEquals(
            ComposerAliasRegistry.canonicalKey("bengali", "Debajyoti Mishra"),
            ComposerAliasRegistry.canonicalKey("bengali", "Debojyoti Mishra")
        )
        assertEquals(
            setOf("Debojyoti Mishra", "Debajyoti Mishra"),
            ComposerAliasRegistry.aliasesFor("hindi", "Debojyoti Mishra")
        )
        assertNotEquals(
            ComposerAliasRegistry.canonicalKey("tamil", "Debajyoti Mishra"),
            ComposerAliasRegistry.canonicalKey("tamil", "Debojyoti Mishra")
        )
    }

    @Test
    fun rahmanPunctuationVariantsShareOneTamilIdentity() {
        val canonical = ComposerAliasRegistry.canonicalKey("tamil", "A. R. Rahman")
        listOf("A.R. Rahman", "A.R Rahman", "A.R.Rahman").forEach { variant ->
            assertEquals(canonical, ComposerAliasRegistry.canonicalKey("tamil", variant))
        }
        assertEquals(
            setOf("A. R. Rahman", "A.R. Rahman", "A.R Rahman", "A.R.Rahman"),
            ComposerAliasRegistry.aliasesFor("tamil", "A.R. Rahman")
        )
    }

    @Test
    fun unrelatedOrUnverifiedNamesAreNotFuzzyMerged() {
        assertEquals("anand", ComposerAliasRegistry.canonicalKey("hindi", "Anand"))
        assertEquals("ravi", ComposerAliasRegistry.canonicalKey("tamil", "Ravi"))
        assertEquals(1, ComposerAliasRegistry.aliasesFor("tamil", "Ilaiyaraaja").size)
    }
}
