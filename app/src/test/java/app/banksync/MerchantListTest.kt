package app.banksync

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** All names are made up, in the style banks show them. */
class MerchantListTest {
    private fun out(payee: String) = MerchantList.match(payee, income = false)
    private fun inc(payee: String) = MerchantList.match(payee, income = true)

    @Test
    fun commonMerchantsMapToStandardCategories() {
        assertEquals(StdCategory.FUEL, out("SHELL SAMPLE JAYA"))
        assertEquals(StdCategory.FUEL, out("PETRONAS SAMPLE STN"))
        assertEquals(StdCategory.GROCERIES, out("99 SPEEDMART 1234"))
        assertEquals(StdCategory.RESTAURANT, out("MCDONALDS SAMPLE KL"))
        assertEquals(StdCategory.DRUG_STORE, out("WATSONS SAMPLE MALL"))
        assertEquals(StdCategory.RESTAURANT, out("RESTORAN SAMPLE MAJU"))
        assertEquals(StdCategory.BAR_CAFE, out("STARBUCKS SAMPLE KLCC"))
        assertEquals(StdCategory.STREAMING, out("NETFLIX.COM"))
        assertEquals(StdCategory.PUBLIC_TRANSPORT, out("RAPID KL SAMPLE"))
    }

    @Test
    fun grabFoodBeatsPlainGrab() {
        assertEquals(StdCategory.RESTAURANT, out("GRABFOOD*SAMPLE 1234"))
        assertEquals(StdCategory.GROCERIES, out("GRABMART SAMPLE 55"))
        assertEquals(StdCategory.TAXI, out("GRAB*A-SAMPLE"))
        assertEquals(StdCategory.TAXI, out("GRAB RIDE 8812"))
    }

    @Test
    fun squashedMatchingIgnoresSeparators() {
        assertEquals(StdCategory.RESTAURANT, out("GRAB*FOOD SAMPLE"))
        assertEquals(StdCategory.GROCERIES, out("7-ELEVEN SAMPLE"))
        assertEquals(StdCategory.GROCERIES, out("7ELEVEN 0042"))
        assertEquals(StdCategory.PARKING, out("SAMPLEPARKING01"))
    }

    @Test
    fun apostrophesAreDropped() {
        assertEquals(StdCategory.GROCERIES, out("LOTUS'S SAMPLE"))
        assertEquals(StdCategory.GROCERIES, out("LOTUS S SAMPLE"))
        assertEquals(StdCategory.RESTAURANT, out("MCDONALD'S SAMPLE"))
    }

    @Test
    fun shortKeywordsNeedWholeTokens() {
        assertNull(out("SHELLOUT SAMPLE"))
        assertNull(out("SKFCX SAMPLE"))
        assertEquals(StdCategory.RESTAURANT, out("KFC"))
        assertEquals(StdCategory.RESTAURANT, out("kfc sample"))
    }

    @Test
    fun caseAndPunctuationDoNotMatter() {
        assertEquals(StdCategory.GROCERIES, out("Jaya Grocer - Sample"))
        assertEquals(StdCategory.GROCERIES, out("jaya_grocer*sample"))
        assertEquals(StdCategory.GROCERIES, out("JAYAGROCER"))
    }

    @Test
    fun longestKeywordWins() {
        assertEquals(StdCategory.LONG_DISTANCE, out("AIRASIA SAMPLE"))
        assertEquals(StdCategory.ENERGY_UTILITIES, out("AIR SELANGOR SAMPLE"))
        assertEquals(StdCategory.GROCERIES, out("AEON BIG SAMPLE"))
    }

    @Test
    fun blockerBeatsShorterBrand() {
        assertNull(out("AEON CREDIT SAMPLE"))
    }

    @Test
    fun directionDecidesWhichEntriesApply() {
        assertEquals(StdCategory.WAGE, inc("GAJI SAMPLE ENTERPRISE"))
        assertEquals(StdCategory.WAGE, inc("SALARY SAMPLE"))
        assertNull(out("SALARY SAMPLE"))
        assertEquals(StdCategory.REFUNDS, inc("REFUND SAMPLE"))
        assertNull(out("REFUND SAMPLE"))
        assertEquals(StdCategory.INTERESTS, inc("DIVIDEN SAMPLE"))
        assertNull(inc("SHELL SAMPLE JAYA"))
        assertNull(inc("99 SPEEDMART 1234"))
    }

    @Test
    fun boilerplateMatchesNothing() {
        for (s in listOf(
            "DUITNOW TRANSFER", "PAYMENT FPX ONLINE", "TNG EWALLET", "TOUCH N GO EWALLET", "SHOPEEPAY",
            "DEBIT CARD PURCHASE", "CIMB MAYBANK MAE RYT", "SERVICES PLT", "SAMPLE STORE SHOP MART", "SAMPLE SDN BHD",
            "SAMPLE ENTERPRISE TRADING", "TOLL PLUS RFID",
        )) {
            assertNull(s, out(s))
            assertNull(s, inc(s))
        }
    }

    @Test
    fun personNamesMatchNothing() {
        for (s in listOf("AHMAD BIN ALI", "TAN WEI MING", "SITI NURHALIZA", "MUHAMMAD SAMPLE BINTI ABU", "LIM SAMPLE")) {
            assertNull(s, out(s))
            assertNull(s, inc(s))
        }
    }

    @Test
    fun emptyAndSymbolOnlyPayeesMatchNothing() {
        assertNull(out(""))
        assertNull(out("  *-* "))
    }

    @Test
    fun listIsSizedAndNamesAreUnique() {
        assertTrue(MerchantList.keywordCount in 150..350)
        assertEquals(StdCategory.entries.size, StdCategory.entries.map { it.walletName }.toSet().size)
    }
}
