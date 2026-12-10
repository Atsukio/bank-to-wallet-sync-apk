package app.banksync

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

/** Wallet's answers here are made up in the shapes its API uses. */
class UploadOutcomeTest {
    private fun ok() = JSONObject().put("success", true).put("id", "w-1")
    private fun err(error: String) = JSONObject().put("success", false).put("error", error)

    @Test
    fun plainAnswersMapToTheirOutcomes() {
        assertSame(UploadOutcome.Record.Sent, UploadOutcome.record(ok(), false, emptyList(), ""))
        assertSame(UploadOutcome.Record.Retry, UploadOutcome.record(JSONObject().put("errorType", "server_error"), false, emptyList(), ""))
        assertSame(UploadOutcome.Record.Unpair, UploadOutcome.record(err("transfer target changed"), true, emptyList(), ""))
        val refused = UploadOutcome.record(err("category 'c-transfer' is a system category"), false, emptyList(), "")
        assertEquals("c-transfer", (refused as UploadOutcome.Record.RefuseCategory).categoryId)
        assertEquals("No result returned for this record", (UploadOutcome.record(null, false, emptyList(), "") as UploadOutcome.Record.Failed).message)
    }

    @Test
    fun everyGuessInABatchIsRescuedWhenTheLabelIsGone() {
        // The label is read once before the batch, so the third record is rescued like the first.
        val guessLabel = "l-guess"
        val outcomes = (1..3).map { UploadOutcome.record(err("Label 'l-guess' not found"), false, listOf("l-guess"), guessLabel) }
        assertTrue(outcomes.all { it is UploadOutcome.Record.DropGuessLabel })
    }

    @Test
    fun otherLabelErrorsAndOtherLabelsAreRealFailures() {
        assertTrue(UploadOutcome.record(err("labelIds must be an array"), false, listOf("l-guess"), "l-guess") is UploadOutcome.Record.Failed)
        // A Wallet rule's label gone missing isn't the guess label: nothing to drop on its own.
        assertTrue(UploadOutcome.record(err("Label 'l-rule' not found"), false, listOf("l-rule"), "l-guess") is UploadOutcome.Record.Failed)
        assertTrue(UploadOutcome.record(err("Label 'l-guess' not found"), false, listOf("l-guess"), "") is UploadOutcome.Record.Failed)
    }

    @Test
    fun editsTreatWhatWasWantedAsDone() {
        val labelOff = SentEdit.dropLabels(
            Rec(1, "com.example.bank", "acc-1", -5.0, "Sample Cafe", null, "2026-12-01T01:00:00Z", Store.SYNCED, 0, null, "c-1", false,
                labelIds = listOf("l-guess"), categorySource = CategorySource.GUESS, walletId = "w-1")
        )
        assertSame(UploadOutcome.Edit.Done, UploadOutcome.edit(ok(), false, labelOff))
        assertSame(UploadOutcome.Edit.Done, UploadOutcome.edit(err("Label 'l-guess' not found"), false, labelOff))
        assertTrue(UploadOutcome.edit(err("labelIds must be an array"), false, labelOff) is UploadOutcome.Edit.Refused)
        // A label error on a change that isn't only the label still needs the user.
        assertTrue(UploadOutcome.edit(err("Label 'l-guess' not found"), false, "{\"note\":\"x\",\"labelIds\":{}}") is UploadOutcome.Edit.Refused)
        assertSame(UploadOutcome.Edit.Done, UploadOutcome.edit(err("Record not found"), true, SentEdit.deletePatch()))
        assertSame(UploadOutcome.Edit.Later, UploadOutcome.edit(null, false, labelOff))
    }

    @Test
    fun resultsFollowInputIndexAndUnreadableBodiesGiveNull() {
        val body = """{"results":[{"inputIndex":1,"success":true},{"inputIndex":0,"success":false,"error":"x"}]}"""
        val items = UploadOutcome.results(body, 2)!!
        assertEquals(false, items[0]!!.optBoolean("success"))
        assertEquals(true, items[1]!!.optBoolean("success"))
        assertNull(UploadOutcome.results("<html>", 2))
    }
}
