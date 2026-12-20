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
        assertEquals("31/12/2027 14:36", latest.expiry)
        assertTrue(latest.isActive)

        val older = profile.payments.last()
        assertEquals("Premium Lifetime", older.subscription)
        assertEquals("01/12/2022 00:00", older.expiry)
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
        assertEquals("04/03/2024 09:05", payment.date)
        assertEquals("31/12/2027 14:36", payment.expiry)
    }
    @Test
    fun parsesActiveAndRegistrationWhenValuesAreInSiblingWrappers() {
        val html = """
            <section id="PGAccount">
              <div class="profile"><div class="header"><div class="details">
                <div class="detail"><span class="label"><label>Active</label></span><span class="value">2 hours ago</span></div>
                <div class="detail"><span class="label"><label>Registration</label></span><span class="value">12 years ago</span></div>
                <div><label>Location</label><p>London</p></div>
                <div><label>IP Addr</label><p>192.0.2.1</p></div>
              </div></div></div>
            </section>
        """.trimIndent()

        val profile = AccountProfileHtmlParser.parse(html)
        assertEquals("2 hours ago", profile.active)
        assertEquals("12 years ago", profile.registration)
        assertEquals("London", profile.location)
        assertEquals("192.0.2.1", profile.ipAddress)
    }

}
