package app.banksync

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NeedsActionTest {
    private fun rec(id: Long, status: Int, payee: String? = "Sample Mart", amount: Double? = -12.5, note: String? = null, error: String? = null) =
        Rec(id, "com.example.bank", "acc-1", amount, payee, note, "2026-10-30T01:00:00Z", status, 0, error, null, false)

    @Test
    fun onlyFailedReviewAndNotUnderstoodRowsAreCovered() {
        val all = listOf(rec(3, Store.SYNCED), rec(2, Store.FAILED), rec(1, Store.UNPARSED), rec(5, Store.PENDING), rec(4, Store.REVIEW), rec(6, Store.PLANNED))
        assertEquals(listOf(1L, 2L, 4L), NeedsAction.rows(all).map { it.id })
    }

    @Test
    fun nothingToCopyIsSaidPlainly() {
        assertEquals("Nothing needs attention.", NeedsAction.text(listOf(rec(1, Store.SYNCED)), full = false))
    }

    @Test
    fun maskedTextHidesDigitsAndThePayee() {
        val r = rec(1, Store.UNPARSED, payee = null, amount = null, note = "You paid RM 45.20 to SAMPLE MART KL on card 1234, ref 998877", error = "No amount found")
        val t = NeedsAction.text(listOf(r), full = false)
        assertFalse(t.contains("45.20"))
        assertFalse(t.contains("1234"))
        assertFalse(t.contains("SAMPLE"))
        assertTrue(t.contains("RM 99.99"))
        assertTrue(t.contains("You paid"))
        assertTrue(t.contains("(masked)"))
    }

    @Test
    fun theSamePayeeGetsTheSamePlaceholderAndANewOneTheNext() {
        val t = NeedsAction.text(
            listOf(
                rec(1, Store.FAILED, payee = "Sample Mart", note = "Paid to Sample Mart"),
                rec(2, Store.FAILED, payee = "Demo Cafe"),
                rec(3, Store.FAILED, payee = "sample mart"),
            ),
            full = false,
        )
        assertEquals(2, Regex("MERCHANT_A").findAll(t).count { true } - 1)
        assertTrue(t.contains("MERCHANT_B"))
        assertFalse(t.contains("Sample Mart"))
        assertFalse(t.contains("Demo Cafe"))
    }

    @Test
    fun fullDetailsKeepsEverything() {
        val r = rec(1, Store.REVIEW, note = "Paid RM 12.50 to Sample Mart", error = "Needs approval")
        val t = NeedsAction.text(listOf(r), full = true)
        assertTrue(t.contains("Sample Mart"))
        assertTrue(t.contains("12.50"))
        assertTrue(t.contains("(full details)"))
        assertTrue(t.contains("Waiting for approval"))
    }

    @Test
    fun linksAndAddressesAreRemoved() {
        assertEquals("see [link] or [link]", NeedsAction.mask("see https://example.test/x?id=1 or me@example.test", full = false))
    }
}
