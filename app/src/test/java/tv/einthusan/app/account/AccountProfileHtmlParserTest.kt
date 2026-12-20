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

    @Test
    fun formatsMachineReadablePurchaseAndExpiryDatesWhenTitlesAreMissing() {
        val html = """
            <section id="PGAccount">
              <div class="profile"><div class="header"><div class="details">
                <div><label>Active</label><p>Recently</p></div>
                <div><label>Registration</label><p>Long ago</p></div>
              </div></div></div>
              <div class="payments"><ul class="table">
                <li class="th"><p>Status</p><p>Date</p><p>Amount</p><p>Purchaser ID</p><p>Subscription</p><p>Expiry</p></li>
                <li class="active"><p>Completed</p>
                  <p><time datetime="2024-03-04T09:05:00Z">recently</time></p>
                  <p>$ 14 USD</p><p>member</p><p>Premium Three Years</p>
                  <p><time datetime="2027-12-31T14:36:00Z">in future</time></p>
                </li>
              </ul></div>
            </section>
        """.trimIndent()

        val payment = AccountProfileHtmlParser.parse(html).payments.single()
        assertEquals("Mar 04, 2024 09:05", payment.date)
        assertEquals("Dec 31, 2027 14:36", payment.expiry)
    }
}
