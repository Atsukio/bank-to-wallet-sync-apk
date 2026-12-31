package app.banksync

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RecheckTest {
    private fun rec(
        id: Long = 1, status: Int = Store.SYNCED, walletId: String? = "w-$id", categoryId: String? = null,
        patch: String? = null, transferTo: String? = null, payee: String = "Sample Pharmacy",
    ) = Rec(id, "com.example.bank", "acc-1", -12.5, payee, null, "2026-12-30T01:00:00Z", status, 0, null, categoryId, false,
        walletId = walletId, patch = patch, transferTo = transferTo)

    private val guess = CategoryPick("cat-health", "Health care", listOf("label-1"), CategorySource.GUESS)

    @Test
    fun onlySentRecordsWithNoCategoryAndNothingQueuedAreOpen() {
        assertTrue(Recheck.open(rec()))
        assertFalse(Recheck.open(rec(categoryId = "cat-food")))
        assertFalse(Recheck.open(rec(status = Store.PENDING)))
        assertFalse(Recheck.open(rec(walletId = null)))
        assertFalse(Recheck.open(rec(transferTo = "acc-2")))
        assertFalse(Recheck.open(rec(patch = SentEdit.deletePatch())))
    }

    @Test
    fun aRecordCategorisedInWalletIsLeftAlone() {
        val found = Recheck.suggest(listOf(rec(1), rec(2)), setOf("w-2")) { guess }
        assertEquals(listOf(2L), found.map { it.rec.id })
    }

    @Test
    fun aRecordNothingIsKnownAboutIsNotSuggested() {
        val found = Recheck.suggest(listOf(rec(1), rec(2, payee = "Qwxyz")), setOf("w-1", "w-2")) { r -> guess.takeIf { r.payee != "Qwxyz" } }
        assertEquals(listOf(1L), found.map { it.rec.id })
    }

    @Test
    fun walletsOwnCategoryDecidesWhetherItIsUncategorised() {
        assertTrue(Recheck.uncategorised(JSONObject("{\"id\":\"w-1\"}")))
        assertTrue(Recheck.uncategorised(JSONObject("{\"category\":{\"id\":\"c-0\",\"name\":\"Unknown expense\"}}")))
        assertTrue(Recheck.uncategorised(JSONObject("{\"category\":{\"id\":\"c-0\",\"name\":\"Tidak diketahui\",\"systemId\":\"others__unknown\"}}")))
        assertFalse(Recheck.uncategorised(JSONObject("{\"category\":{\"id\":\"c-1\",\"name\":\"Groceries\"}}")))
    }

    @Test
    fun anAcceptedGuessIsTheUsersChoiceWithoutTheGuessLabel() {
        val a = Recheck.accepted(guess)
        assertEquals(CategorySource.MANUAL, a.source)
        assertTrue(a.labelIds.isEmpty())
        assertEquals(CategorySource.HISTORY, Recheck.accepted(CategoryPick("c", "C", emptyList(), CategorySource.HISTORY)).source)
    }
}
