package tv.einthusan.app.account

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AccountProfileHtmlParserTest {
    @Test
    fun parsesSuppliedPgAccountFixture() {
        val html = javaClass.getResourceAsStream("/account_profile.html")
            ?.bufferedReader()?.use { it.readText() }
            ?: error("Missing account_profile.html test fixture")

        val profile = AccountProfileHtmlParser.parse(html)

        assertEquals("1 day 4 hrs ago", profile.active)
        assertEquals("14 years ago", profile.registration)
        assertEquals(
            listOf("Status", "Date", "Amount", "Purchaser ID", "Subscription", "Expiry"),
            profile.paymentHeaders
        )
        assertEquals(2, profile.payments.size)

        val latest = profile.payments.first()
        assertEquals("Completed", latest.status)
        assertEquals("Premium Three Years", latest.subscription)
        assertEquals("Dec 31, 2027 14:36", latest.expiry)
        assertTrue(latest.isActive)

        val older = profile.payments.last()
        assertEquals("Premium Lifetime", older.subscription)
        assertEquals("Dec 01, 2022 00:00", older.expiry)
        assertFalse(older.isActive)
    }
}
