package app.banksync

import java.time.Instant
import java.time.ZoneOffset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ParserTest {
    // The listener passes "<title> <body>" to the parser.

    @Test
    fun rytMoneyReceived() {
        val p = Parser.parse("Ryt Bank Your money is in! You've received RM42.00 from Sample Person on 1 Jan, 10:30 AM")
        assertNotNull(p)
        assertEquals(42.00, p!!.amount, 0.0)
        assertEquals("Sample Person", p.payee)
        assertEquals("MYR", p.currency)
    }

    @Test
    fun maeTransferOutHasNoVerbButSaysTo() {
        val p = Parser.parse(
            "Maybank2u: Transfer DuitNow Transfer of RM 10.00 to Sample Person. " +
                "Mobile number: ****1234. REF: ABC123"
        )
        assertNotNull(p)
        assertEquals(-10.00, p!!.amount, 0.0)
        assertEquals("Sample Person", p.payee)
        assertEquals("MYR", p.currency)
    }

    @Test
    fun amountToYourAccountIsNotMoneyOut() {
        // "to your account" is the user's own side, and "received" appears first anyway.
        assertEquals(5.00, Parser.parse("You've received RM5.00 to your account")!!.amount, 0.0)
        assertNull(Parser.parse("RM5.00 to your account"))
    }

    @Test
    fun cimbTransferOutToMobileNumberHasNoPayee() {
        val text = "Transaction Alert Successful DuitNow Transfer to Mobile/ID RM 10.00 to ****1234(Mobile Number) " +
            "on 24-Oct 2026, 00:56:45. Call the no at the back of your card for queries."
        val p = Parser.parse(text)
        assertNotNull(p)
        assertEquals(-10.00, p!!.amount, 0.0)
        assertEquals("MYR", p.currency)
        assertNull(p.payee) // only a masked number, and "Mobile/ID RM 10" must not leak in as a name
        assertEquals(Instant.parse("2026-10-23T16:56:45Z"), Parser.timeOf(text, ZoneOffset.ofHours(8)))
    }

    @Test
    fun cimbFundsReceived() {
        val p = Parser.parse(
            "CIMB OCTO MY You've received RM10.00 in your account ending 1234 on 24-OCT-2026, 12:14:16. " +
                "If you need assistance, please call the number on the back of your card."
        )
        assertNotNull(p)
        assertEquals(10.00, p!!.amount, 0.0)
        assertEquals("MYR", p.currency)
        assertNull(p.payee) // the alert doesn't name the sender
    }

    @Test
    fun alertTimeIsReadFromCimbText() {
        val t = Parser.timeOf("received RM10.00 on 24-OCT-2026, 12:14:16.", ZoneOffset.ofHours(8))
        assertEquals(Instant.parse("2026-10-24T04:14:16Z"), t)
    }

    @Test
    fun alertTimeIsReadFromRytTextWithItsOwnOffset() {
        // 12:14 AM in GMT+8 is 16:14 UTC the day before, whatever zone the phone is in.
        val t = Parser.timeOf("sent RM10.00 on 24/10/2026, 12:14 AM (GMT+8) using", ZoneOffset.UTC)
        assertEquals(Instant.parse("2026-10-23T16:14:00Z"), t)
    }

    @Test
    fun noTimeInTheTextMeansNoTime() {
        assertNull(Parser.timeOf("You spent RM5.00 at Sample Shop", ZoneOffset.UTC))
    }

    @Test
    fun delayedAlertUsesItsOwnTimeNotWhenItWasPosted() {
        val zone = ZoneOffset.ofHours(8)
        val alert = Instant.parse("2026-10-24T04:14:16Z").toEpochMilli()
        val posted = alert + 20 * 60_000 // arrived 20 minutes late
        assertEquals(alert, Parser.recordTime("received on 24-OCT-2026, 12:14:16.", posted, zone))
    }

    @Test
    fun twelveHourClockWithoutAmPmIsReadAsTheHalfDayNearPosting() {
        val zone = ZoneOffset.ofHours(8)
        // Posted at 14:14 local; the alert says "02:13:41" with no AM or PM, the other bank says 2:13 PM.
        val posted = Instant.parse("2026-10-25T06:14:00Z").toEpochMilli()
        val other = Parser.recordTime("on 25/10/2026, 2:13 PM (GMT+8) using", posted, zone)
        assertEquals(Instant.parse("2026-10-25T06:13:00Z").toEpochMilli(), other)
        val mine = Parser.recordTime("received on 25-OCT-2026, 02:13:41.", posted, zone)
        assertEquals(Instant.parse("2026-10-25T06:13:41Z").toEpochMilli(), mine)
        assertTrue(kotlin.math.abs(mine - other) < 5 * 60_000)
        // A genuine 2 AM alert posted at 2 AM stays 2 AM.
        val night = Instant.parse("2026-10-24T18:14:00Z").toEpochMilli()
        assertEquals(Instant.parse("2026-10-24T18:13:41Z").toEpochMilli(), Parser.recordTime("on 25-OCT-2026, 02:13:41.", night, zone))
    }

    @Test
    fun implausibleAlertTimeFallsBackToPostedTime() {
        val zone = ZoneOffset.ofHours(8)
        val alert = Instant.parse("2026-10-24T04:14:16Z").toEpochMilli()
        // Alert time later than the post time (e.g. read in the wrong zone), or older than 3 days.
        assertEquals(alert - 3_600_000, Parser.recordTime("received on 24-OCT-2026, 12:14:16.", alert - 3_600_000, zone))
        val late = alert + 4 * 86_400_000L
        assertEquals(late, Parser.recordTime("received on 24-OCT-2026, 12:14:16.", late, zone))
    }

    @Test
    fun tngMoneyReceived() {
        val p = Parser.parse(
            "TNG eWallet You've received money! Sample Person has transferred RM 10.00 to you. " +
                "Tap here to check the transaction details."
        )
        assertNotNull(p)
        assertEquals(10.00, p!!.amount, 0.0)
        assertEquals("Sample Person", p.payee) // not "you"
        assertEquals("MYR", p.currency)
    }

    @Test
    fun toYouIsNeverThePayee() {
        assertNull(Parser.parse("You received RM5.00 to you.")!!.payee)
    }

    @Test
    fun rytTransferSent() {
        val p = Parser.parse(
            "Ryt Bank Nice! Transfer settled! You've sent RM10.00 to Sample Person on 24/10/2026, " +
                "12:14 AM (GMT+8) using your Main Account"
        )
        assertNotNull(p)
        assertEquals(-10.00, p!!.amount, 0.0)
        assertEquals("Sample Person", p.payee)
        assertEquals("MYR", p.currency)
    }

    @Test
    fun maeCardSpend() {
        val p = Parser.parse(
            "Maybank2u: Card Transaction You've just spent RM 110.25 at SAMPLE SHOP with your " +
                "Maybank Shopee Visa Platinum ending 1234. View your receipt now."
        )
        assertNotNull(p)
        assertEquals(-110.25, p!!.amount, 0.0)
        assertEquals("SAMPLE SHOP", p.payee)
        assertEquals("MYR", p.currency)
    }

    @Test
    fun maeForeignCardSpendDropsPhoneNumberFromPayee() {
        val p = Parser.parse(
            "Maybank2u: Card Transaction You've just spent USD 25.00 at GOogle Play 650-2530000 US with your Maybank Shopee Vi"
        )
        assertEquals(-25.00, p!!.amount, 0.0)
        assertEquals("USD", p.currency)
        assertEquals("GOogle Play", p.payee)
    }

    @Test
    fun maeFundsReceived() {
        val p = Parser.parse(
            "Maybank2u: Funds Received You've received RM 10.00 in your account ending ****1234. REF : ABC123"
        )
        assertNotNull(p)
        assertEquals(10.00, p!!.amount, 0.0)
        assertEquals("MYR", p.currency)
        assertNull(p.payee) // this alert doesn't name the sender
    }

    @Test
    fun tngDuitNowTransferOut() {
        val p = Parser.parse(
            "TNG eWallet DuitNow Transfer is successful! You have successfully transferred RM 12.00 to Sample Person."
        )
        assertNotNull(p)
        assertEquals(-12.00, p!!.amount, 0.0)
        assertEquals("Sample Person", p.payee)
        assertEquals("MYR", p.currency)
    }

    @Test
    fun shopeePayMoneyReceived() {
        val p = Parser.parse(
            "ShopeePay ShopeePay money received! Sample Person has transferred RM5.00 to your ShopeePay wallet via DuitNow."
        )
        assertNotNull(p)
        assertEquals(5.00, p!!.amount, 0.0) // "to your ... wallet" is the user's side
        assertEquals("Sample Person", p.payee)
        assertEquals("MYR", p.currency)
    }

    @Test
    fun shopeePayLinkedMerchantPayment() {
        val p = Parser.parse(
            "Successful Payment to Sample Shop A payment of RM12.34 has been paid to your linked merchant, Sample Shop. Tap for details."
        )
        assertNotNull(p)
        assertEquals(-12.34, p!!.amount, 0.0)
        assertEquals("Sample Shop", p.payee)
        assertEquals("MYR", p.currency)
    }

    @Test
    fun shopeePayTransferOutToAMaskedNameHasNoPayee() {
        val p = Parser.parse(
            "Send Money via DuitNow Transfer Successful Your RM5.00 transfer to ***** via DuitNow is successful."
        )
        assertNotNull(p)
        assertEquals(-5.00, p!!.amount, 0.0)
        assertNull(p.payee)
        assertEquals("MYR", p.currency)
    }

    @Test
    fun otherWordingsOfTheSameAlerts() {
        // MAE: "DuitNow of" with no "Transfer", and "just received".
        val maeOut = Parser.parse(
            "Maybank2u: Transfer DuitNow of RM 1,234.00 to Sample Person. Mobile Number: ****1234. REF: ABC123"
        )!!
        assertEquals(-1234.00, maeOut.amount, 0.0)
        assertEquals("Sample Person", maeOut.payee)
        assertEquals("Ref ABC123", Parser.note("Maybank2u: Transfer DuitNow of RM 1,234.00 to Sample Person. REF: ABC123", null, "MYR"))
        assertEquals(3.00, Parser.parse("Maybank2u: Funds Received You've just received RM 3.00 in your account ending ***1234. REF: ABC123")!!.amount, 0.0)
        // CIMB: "Successful DuitNow to Mobile/ID" with no "Transfer".
        val cimbOut = Parser.parse(
            "CIMB OCTO MY Successful DuitNow to Mobile/ID RM 3.00 to ****1234(Mobile Number) on 24-Oct-2026, 18:27:46. " +
                "Call the no at the back of your card for queries."
        )!!
        assertEquals(-3.00, cimbOut.amount, 0.0)
        assertNull(cimbOut.payee)
    }

    @Test
    fun transferAlertsReadTheSameWhateverTheMethod() {
        // "DuitNow Transfer" is only the method; the same alerts say Instant Transfer, IBG and so on.
        for (method in listOf("DuitNow Transfer", "DuitNow", "Instant Transfer", "IBG Transfer", "Interbank GIRO", "Bank Transfer")) {
            for (target in listOf("Mobile/ID", "Account")) {
                val cimb = Parser.parse(
                    "CIMB OCTO MY Successful $method to $target RM 3.00 to ****1234($target Number) on 24-Oct-2026, 18:27:46. " +
                        "Call the no at the back of your card for queries."
                )!!
                assertEquals("$method to $target", -3.00, cimb.amount, 0.0)
                assertNull(method, cimb.payee)
            }
            val mae = Parser.parse("Maybank2u: Transfer $method of RM 10.00 to Sample Person. Mobile number: ****1234. REF: ABC123")!!
            assertEquals(method, -10.00, mae.amount, 0.0)
            assertEquals(method, "Sample Person", mae.payee)
            val tng = Parser.parse("TNG eWallet $method is successful! You have successfully transferred RM 12.00 to Sample Person.")!!
            assertEquals(method, -12.00, tng.amount, 0.0)
            assertEquals(method, "Sample Person", tng.payee)
            val shopeeIn = Parser.parse("ShopeePay ShopeePay money received! Sample Person has transferred RM5.00 to your ShopeePay wallet via $method.")!!
            assertEquals(method, 5.00, shopeeIn.amount, 0.0)
            assertEquals(method, "Sample Person", shopeeIn.payee)
            val shopeeOut = Parser.parse("Send Money via $method Successful Your RM5.00 transfer to ***** via $method is successful.")!!
            assertEquals(method, -5.00, shopeeOut.amount, 0.0)
            assertNull(method, shopeeOut.payee)
        }
    }

    @Test
    fun cimbEveningTimes() {
        val zone = ZoneOffset.ofHours(8)
        // CIMB writes a transfer out in 24-hour time and money in with a 12-hour clock and no PM.
        val posted = Instant.parse("2026-10-24T10:08:30Z").toEpochMilli() // 6:08:30 PM local
        assertEquals(
            Instant.parse("2026-10-24T10:07:55Z").toEpochMilli(),
            Parser.recordTime("CIMB OCTO MY You've received RM3.00 in your account ending 1234 on 24-OCT-2026, 06:07:55.", posted, zone),
        )
        val sent = Instant.parse("2026-10-24T10:28:00Z").toEpochMilli() // 6:28 PM local
        assertEquals(
            Instant.parse("2026-10-24T10:27:46Z").toEpochMilli(),
            Parser.recordTime("Successful DuitNow to Mobile/ID RM 3.00 to ****1234(Mobile Number) on 24-Oct-2026, 18:27:46.", sent, zone),
        )
        // Ryt writes PM and its own offset.
        assertEquals(
            Instant.parse("2026-10-24T10:27:00Z").toEpochMilli(),
            Parser.recordTime("You've received RM3.00 from Sample Person on 24/10/2026, 6:27 PM (GMT+8).", sent, zone),
        )
    }

    @Test
    fun amountWithThousandsSeparator() {
        val p = Parser.parse("You've received RM1,234.50 from Sample Person on 1 Jan")
        assertEquals(1234.50, p!!.amount, 0.0)
    }

    @Test
    fun spentIsNegative() {
        val p = Parser.parse("You spent RM12.30 at Sample Cafe on 1 Jan")
        assertEquals(-12.30, p!!.amount, 0.0)
        assertEquals("Sample Cafe", p.payee)
    }

    @Test
    fun foreignCurrencyIsReported() {
        assertEquals("USD", Parser.parse("You spent USD 10.00 at Sample Store")!!.currency)
    }

    @Test
    fun bareDollarSignHasNoCurrency() {
        assertNull(Parser.parse("You spent $10.00 at Sample Store")!!.currency)
    }

    @Test
    fun topUpWithNoDirectionWordsIsNotUnderstood() {
        // "Top up" has no income/expense wording, so it's held for the user rather than guessed.
        assertNull(Parser.parse("Top up of RM50.00 successful"))
    }

    @Test
    fun amountOfFindsTheFirstAmount() {
        assertEquals(12.30, Parser.amountOf("Something odd RM12.30 happened")!!, 0.0)
        assertNull(Parser.amountOf("Your statement is ready"))
    }

    @Test
    fun noDirectionIsNotGuessed() {
        assertNull(Parser.parse("Sample Bank RM10.00 DuitNow 1 Jan"))
    }

    @Test
    fun noticesAdsAndRemindersAreNotTransactions() {
        listOf(
            "Sample Bank: We noticed that you logged in to Sample Web at 2026-10-25 13:34:30. If this wasn't you, call us.",
            "Sample Bank Enjoy RM10 cashback when you spend RM50 or more. T&C apply.",
            "Sample Bank Get up to 5% back on groceries this weekend!",
            "Sample Bank Your card statement is ready. Minimum payment RM 50.00 is due on 10/11/2026.",
            "Sample Wallet Reminder: your bill of RM 80.00 is due by 1 Nov.",
            "Sample Wallet Fuel Money On Us Sample, we'll chip in RM20 when you buy your car insurance via SampleInsure using code: SAMPLE8",
            "Sample Wallet Get RM5 off your next ride with code RIDE5",
            // Title, then body, as the listener joins them. "paid" is a payment word, but the rest only an ad says.
            "Balance looking a little empty 😁. Keep earning interest paid daily by adding money. The more you add, the more we make grow!",
            // A payment word with no amount at all isn't something to enter either.
            "Sample Bank Your payment was successful. Tap to view the details.",
            "Sample Wallet Interest is paid daily into your savings.",
            // A group split shows the whole bill, and the group's member list has no amount.
            "Sample Bank Group expense added Sample Person added \"Sample Dinner\" of RM144.70 into \"Sample Trip\" Group. See your share now.",
            "Sample Bank your \"Sample Trip\" group members",
            // App update prompts; the version number reads like cents.
            "Sample Wallet App security being upgraded Update to app version 1.9.21 or later by 16 November 2026 for new features. Ignore if you're on the latest version. Update now",
            // Unsuccessful transfers and declined payments: money didn't move.
            "TNG eWallet DuitNow Transfer is unsuccessful RM 50.00 transfer to Sample Person was unsuccessful. Refund has been made to your eWallet.",
            "Sample Bank Transfer failed RM 20.00 to Sample Person was not sent.",
            "Sample Card RM 35.00 payment declined at Sample Shop.",
            // A reward campaign: "cashback" and an amount, but nothing was paid or received.
            "Sample Bank Payday Rewards Are Live This week, complete 2 FPX transactions (RM20 each), approve it in the app, and win RM5 cashback",
            // A limit change announced to every customer: an amount, but nothing moved.
            "Temporary Transaction Limit for Selected Services Following the Sample Council's (SC) announcement, a temporary limit " +
                "of RM10,000 per transaction will apply across all banks and financial institutions in Malaysia, effective 1 January 2027.",
            "Sample Bank Your daily transfer limit is now RM5,000.00.",
        ).forEach { assertTrue(it, Parser.isNotice(it)) }
    }

    @Test
    fun theNameAfterTheAmountBeatsAnEarlierTo() {
        val p = Parser.parse("Tap to view card payment Card payment of RM10.00 to SAMPLE SHOP DP.")!!
        assertEquals(-10.0, p.amount, 0.0)
        assertEquals("SAMPLE SHOP DP", p.payee)
    }

    @Test
    fun approvalPromptsAreNoticesNotPayments() {
        listOf(
            "Tap to confirm card payment Confirm card payment of RM10.00 to SAMPLE SHOP DP?",
            "Sample Bank Approve this transaction of RM25.00 at Sample Shop in the app.",
            "Sample Bank Authorise your online purchase of RM12.50 at Sample Store.",
        ).forEach {
            assertTrue(it, Parser.isNotice(it))
            assertNull(it, Parser.parse(it))
        }
    }

    @Test
    fun unsuccessfulOrDeclinedAlertsAreNotParsed() {
        assertNull(
            Parser.parse(
                "TNG eWallet DuitNow Transfer is unsuccessful RM 50.00 transfer to Sample Person was unsuccessful. " +
                    "Refund has been made to your eWallet."
            )
        )
        assertNull(Parser.parse("Sample Bank Transfer failed RM 20.00 to Sample Person was not sent."))
        assertNull(Parser.parse("Sample Card RM 35.00 payment declined at Sample Shop."))
    }

    @Test
    fun transactionsAreNotNotices() {
        listOf(
            "Ryt Bank Nice! Transfer settled! You've sent RM10.00 to Sample Person on 24/10/2026, 12:14 AM (GMT+8) using your Main Account",
            "Ryt Bank Your money is in! You've received RM42.00 from Sample Person on 1 Jan, 10:30 AM",
            "Maybank2u: Card Transaction You've just spent RM 110.25 at SAMPLE SHOP with your Maybank Shopee Visa Platinum ending 1234.",
            "Sample Bank You received RM5.00 cashback on your card ending 1234.",
            // An amount written in a way parse can't read is still kept for the user to enter.
            "Sample Bank You've paid 13.00 MYR at Sample Shop",
            "Sample Bank You've spent RM 25.00 at Sample Shop. Approval code: 123456",
        ).forEach { assertFalse(it, Parser.isNotice(it)) }
    }

    @Test
    fun noAmountIsIgnored() {
        assertNull(Parser.parse("Ryt Bank Your statement is ready"))
    }

    @Test
    fun noteKeepsOnlyPaymentDetails() {
        val text = "Maybank2u: Card Transaction You've just spent RM 110.25 at SAMPLE SHOP with your " +
            "Maybank Shopee Visa Platinum ending 1234. View your receipt now."
        assertEquals("SAMPLE SHOP", Parser.note(text, "SAMPLE SHOP", "MYR"))
    }

    @Test
    fun noteKeepsTheMerchantsPhoneAndCountry() {
        val text = "Maybank2u: Card Transaction You've just spent RM 20.00 at Sample Bill Payment 03-12345678 MY " +
            "with your Maybank Shopee Visa Platinum ending 1234. View your receipt now."
        val p = Parser.parse(text)!!
        assertEquals("Sample Bill Payment", p.payee)
        assertEquals("Sample Bill Payment 03-12345678 MY", Parser.walletText(text, p.payee, "MYR", true).note)
    }

    @Test
    fun aDotInsideAMerchantNameIsKept() {
        val text = "Maybank2u: Card Transaction You've just spent RM 120.50 at Sample.com Internet HK with your " +
            "Maybank Shopee Visa Platinum ending 1234. View your receipt now."
        val p = Parser.parse(text)!!
        assertEquals(-120.50, p.amount, 0.001)
        assertEquals("Sample.com Internet HK", p.payee)
        assertNull(Parser.walletText(text, p.payee, "MYR", true).note)
        // A dot that ends a sentence still ends the name.
        assertEquals("Sample Person", Parser.parse("Transfer of RM 10.00 to Sample Person. REF: ABC123")!!.payee)
    }

    @Test
    fun noteKeepsAReferenceCodeInAMerchantName() {
        val text = "Sample Bank: You've just spent RM 55.00 at Sample Music P486B2FF25 Stockholm SE with your card ending 1234."
        val p = Parser.parse(text)!!
        assertEquals("Sample Music P486B2FF25 Stockholm SE", p.payee)
        // The payee already holds the whole name, so the note doesn't repeat it.
        assertNull(Parser.walletText(text, p.payee, "MYR", true).note)
    }

    @Test
    fun cashInToGoPlusIsMoneyOutOfTheWallet() {
        val text = "Cash in Successful You have successfuly cashed in RM14.85 into your GO+ account."
        assertTrue(Parser.isCashIn(text))
        val p = Parser.cashIn(text)!!
        assertEquals(-14.85, p.amount, 0.001)
        assertEquals("MYR", p.currency)
        assertNull(p.payee)
        // A cash in to anything else, or an ordinary payment, isn't one.
        assertNull(Parser.cashIn("You've paid RM14.85 at Sample Shop"))
        assertNull(Parser.cashIn("Cash in Successful You have cashed in RM14.85 into your wallet."))
        assertFalse(Parser.isCashIn("Top up GO+ pocket reminder"))
    }

    @Test
    fun everyoneIsTheWalletPayee() {
        val card = "MAE Maybank2u: Card Transaction You've just spent RM 20.00 at SAMPLE CAFE SB TOWN MY with your Maybank Visa P..."
        assertEquals("SAMPLE CAFE SB TOWN MY", Parser.parse(card)!!.payee)
        assertTrue(Parser.paidTo(card, "SAMPLE CAFE SB TOWN MY"))
        assertTrue(Parser.paidTo("You've sent RM10.00 to Sample Person", "Sample Person"))
        val sent = Parser.walletText("Transfer of RM 10.00 to Sample Person. REF: ABC123", "Sample Person", "MYR", true)
        assertEquals("Sample Person", sent.payee)
        assertEquals("Ref ABC123", sent.note)
        // Someone who sent the money stays the payee, as does a payee typed by hand.
        assertFalse(Parser.paidTo("You've received RM42.00 from Sample Person", "Sample Person"))
        assertFalse(Parser.paidTo("Sample Person has transferred RM 10.00 to you.", "Sample Person"))
        assertFalse(Parser.paidTo(card, "Sample Cafe Lunch"))
        assertEquals("Sample Person", Parser.walletText("sent RM10.00 to Sample Person", "Sample Person", "MYR", false).payee)
    }

    @Test
    fun noteAddsTheForeignAmount() {
        val text = "Maybank2u: Card Transaction You've just spent USD 25.00 at Sample Store with your card ending 1234."
        assertEquals("Sample Store · USD 25.00", Parser.note(text, "Sample Store", "MYR"))
        // Same currency, or an account whose currency isn't known: nothing to add.
        assertEquals("Sample Store", Parser.note(text, "Sample Store", "USD"))
        assertEquals("Sample Store", Parser.note(text, "Sample Store", ""))
    }

    @Test
    fun noteReadsReference() {
        val text = "Maybank2u: Funds Received You've received RM 10.00 in your account ending ****1234. REF : ABC123"
        assertEquals("Ref ABC123", Parser.note(text, null, "MYR"))
    }

    @Test
    fun noNoteWithoutDetails() {
        // "refund" isn't a reference, and with nothing else to say there's no note at all.
        assertNull(Parser.note("Sample Bank Hello. Your refund of RM5.00 is done.", null, "MYR"))
        assertNull(Parser.walletText("CIMB OCTO MY You've received RM10.00 in your account ending 1234.", null, "MYR", true).note)
    }

    @Test
    fun senderIsOnlyThePayee() {
        val w = Parser.walletText("Maybank2u: You've received RM42.00 from Sample Person. REF: ABC123", "Sample Person", "MYR", true)
        assertEquals("Sample Person", w.payee)
        assertEquals("Ref ABC123", w.note)
        assertNull(Parser.walletText("You've received RM42.00 from Sample Person on 1 Jan", "Sample Person", "MYR", true).note)
    }
}
