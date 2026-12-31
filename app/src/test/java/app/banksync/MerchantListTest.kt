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
    fun brandBeatsHintWhateverTheLengths() {
        assertEquals(StdCategory.GROCERIES, out("MYDIN BAKERY SAMPLE"))
        assertEquals(StdCategory.GROCERIES, out("MYDIN RESTAURANT SAMPLE"))
        assertEquals(StdCategory.FUEL, out("SHELL RESTAURANT SAMPLE"))
        assertNull(out("AEON CREDIT BAKERY SAMPLE"))
        assertEquals(StdCategory.RESTAURANT, out("SAMPLE PIZZA CAFE"))
    }

    @Test
    fun hintsInMalayAndEnglishGuessTheBusiness() {
        assertEquals(StdCategory.RESTAURANT, out("KEDAI MAKAN SAMPLE"))
        assertEquals(StdCategory.RESTAURANT, out("NASI LEMAK SAMPLE"))
        assertEquals(StdCategory.RESTAURANT, out("SAMPLE SEAFOOD"))
        assertEquals(StdCategory.RESTAURANT, out("SAMPLE STEAMBOAT"))
        assertEquals(StdCategory.RESTAURANT, out("SAMPLE PAN MEE"))
        assertEquals(StdCategory.BAR_CAFE, out("SAMPLE BAKERY"))
        assertEquals(StdCategory.BAR_CAFE, out("KOPI SAMPLE"))
        assertEquals(StdCategory.BAR_CAFE, out("SAMPLE BOBA"))
        assertEquals(StdCategory.GROCERIES, out("KEDAI RUNCIT SAMPLE"))
        assertEquals(StdCategory.GROCERIES, out("SAMPLE SAYUR"))
        assertEquals(StdCategory.GROCERIES, out("BORONG SAMPLE"))
        assertEquals(StdCategory.VEHICLE_MAINTENANCE, out("BENGKEL SAMPLE AUTO"))
        assertEquals(StdCategory.VEHICLE_MAINTENANCE, out("SAMPLE TAYAR"))
        assertEquals(StdCategory.VEHICLE_MAINTENANCE, out("SAMPLE CAR WASH"))
        assertEquals(StdCategory.VEHICLE_MAINTENANCE, out("SAMPLE AUTO PARTS"))
        assertEquals(StdCategory.HOME_GARDEN, out("DOBI SAMPLE"))
        assertEquals(StdCategory.HOME_GARDEN, out("SAMPLE FURNITURE"))
        assertEquals(StdCategory.HEALTH_CARE, out("SAMPLE OPTICAL"))
        assertEquals(StdCategory.HEALTH_CARE, out("SAMPLE DENTAL"))
        assertEquals(StdCategory.STATIONERY, out("SAMPLE PRINTING"))
        assertEquals(StdCategory.CLOTHES, out("SAMPLE BOUTIQUE"))
        assertEquals(StdCategory.JEWELS, out("EMAS SAMPLE"))
        assertEquals(StdCategory.KIDS, out("SAMPLE TOYS"))
        assertEquals(StdCategory.GIFTS_JOY, out("SAMPLE FLORIST"))
        assertEquals(StdCategory.EDUCATION, out("SAMPLE ACADEMY"))
        assertEquals(StdCategory.HOLIDAY, out("SAMPLE TOURS"))
        assertEquals(StdCategory.WELLNESS_BEAUTY, out("SAMPLE SPA"))
        assertEquals(StdCategory.ACTIVE_SPORT, out("SAMPLE FITNESS"))
        assertEquals(StdCategory.DRUG_STORE, out("SAMPLE PHARMACY"))
    }

    @Test
    fun longerHintWinsWithinTheHintTier() {
        assertEquals(StdCategory.PETS, out("SAMPLE VETERINARY CLINIC"))
        assertEquals(StdCategory.WELLNESS_BEAUTY, out("SAMPLE AESTHETIC CLINIC"))
        assertEquals(StdCategory.HEALTH_CARE, out("SAMPLE KLINIK"))
    }

    @Test
    fun stemsMatchWordStartsOnly() {
        assertEquals(StdCategory.JEWELS, out("SAMPLE JEWELLERS"))
        assertEquals(StdCategory.JEWELS, out("SAMPLE JEWELRY"))
        assertEquals(StdCategory.PETS, out("SAMPLE VETERINARIAN"))
        assertEquals(StdCategory.HEALTH_CARE, out("SAMPLE PHYSIOTHERAPY"))
        assertEquals(StdCategory.HEALTH_CARE, out("SAMPLE OPTICIAN"))
        assertEquals(StdCategory.STATIONERY, out("SAMPLE STATIONERS"))
        assertEquals(StdCategory.CLOTHES, out("SAMPLE TAILORING"))
        assertNull(out("SAMPLE VETERAN"))
        assertNull(out("SAMPLE PHYSICS"))
        assertNull(out("SAMPLE OPTIMUS"))
        assertNull(out("SAMPLE NOJEWEL"))
        assertNull(out("SAMPLE JEWE"))
    }

    @Test
    fun hintsAreWholeWordsUnlessJoinable() {
        assertNull(out("SAMPLENASI"))
        assertNull(out("BAKERYSAMPLE"))
        assertNull(out("SAMPLE NASIB"))
        assertEquals(StdCategory.PARKING, out("SAMPLEPARKING01"))
    }

    @Test
    fun ambiguousWordsGiveNull() {
        for (s in listOf("MAS SAMPLE", "SAMPLE INN", "SAMPLE BAR", "SAMPLE PUB", "STAR SAMPLE", "JAYA MAJU GLOBAL",
            "PASAR SAMPLE", "SAMPLE MOTOR", "SAMPLE FOOD", "SAMPLE TRADING")) {
            assertNull(s, out(s))
        }
    }

    @Test
    fun personStyleNamesWithTypeLookingWordsGiveNull() {
        for (s in listOf("LEE MEE LING", "TAN MEE KEE", "NUR BUNGA SAMPLE", "AHMAD BIN MAS")) {
            assertNull(s, out(s))
        }
    }

    @Test
    fun hintsRespectDirection() {
        assertNull(inc("KEDAI MAKAN SAMPLE"))
        assertNull(inc("SAMPLE JEWELLERS"))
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
        assertTrue(MerchantList.brandCount in 150..500)
        assertTrue(MerchantList.hintCount in 200..800)
        assertEquals(MerchantList.keywordCount, MerchantList.brandCount + MerchantList.hintCount)
        assertEquals(StdCategory.entries.size, StdCategory.entries.map { it.walletName }.toSet().size)
    }

    @Test
    fun noKeywordIsListedTwice() = assertEquals(emptyList<String>(), MerchantList.conflicts)

    @Test
    fun otherKindsOfSpendingAreGuessed() {
        mapOf(
            "SAMPLE KITCHEN" to StdCategory.RESTAURANT, "SAMPLE KITCHEN CABINET" to StdCategory.HOME_GARDEN,
            "SAMPLE PATISSERIE" to StdCategory.BAR_CAFE, "SAMPLE FRESH MART" to StdCategory.GROCERIES,
            "SAMPLE CAR SPA" to StdCategory.VEHICLE_MAINTENANCE, "SAMPLE CAR RENTAL" to StdCategory.RENTALS,
            "SAMPLE AIRWAYS" to StdCategory.LONG_DISTANCE, "SAMPLE WATER BOARD" to StdCategory.ENERGY_UTILITIES,
            "SAMPLE COMPUTER" to StdCategory.ELECTRONICS, "SAMPLE AIRCOND" to StdCategory.HOME_REPAIRS,
            "SAMPLE MEDICAL HALL" to StdCategory.DRUG_STORE, "SAMPLE EYEWEAR" to StdCategory.HEALTH_CARE,
            "SAMPLE PET GROOMING" to StdCategory.PETS, "SAMPLE BOOKS" to StdCategory.BOOKS,
            "SAMPLE TEXTILE" to StdCategory.CLOTHES, "SAMPLE WATCHES" to StdCategory.JEWELS,
            "TASKA SAMPLE" to StdCategory.KIDS, "SAMPLE COURIER" to StdCategory.POSTAL,
            "SAMPLE KARAOKE" to StdCategory.CULTURE_EVENTS, "SAMPLE BOWLING" to StdCategory.ACTIVE_SPORT,
            "SAMPLE MONTESSORI" to StdCategory.EDUCATION, "SAMPLE MANICURE" to StdCategory.WELLNESS_BEAUTY,
            "SAMPLE FISHING" to StdCategory.HOBBIES, "SAMPLE LIQUOR" to StdCategory.ALCOHOL_TOBACCO,
            "ZAKAT SAMPLE" to StdCategory.CHARITY, "SEWA RUMAH SAMPLE" to StdCategory.RENT,
            "QUIT RENT SAMPLE" to StdCategory.TAXES, "KOMPAUN SAMPLE" to StdCategory.FINES,
            "SAMPLE ANNUAL FEE" to StdCategory.CHARGES, "SAMPLE LOTTERY" to StdCategory.LOTTERY,
        ).forEach { (payee, want) -> assertEquals(payee, want, out(payee)) }
        assertEquals(StdCategory.REFUNDS, inc("LEMBAGA HASIL SAMPLE"))
        assertEquals(StdCategory.WAGE, inc("KOMISEN SAMPLE"))
    }

    @Test
    fun placesAndPeopleThatLookLikeATypeGiveNull() {
        for (s in listOf("SAMPLE MASJID TANAH", "SAMAN BIN SAMPLE", "NORMAH BINTI SAMPLE", "DIAMOND SAMPLE", "SAMPLE KUCHING")) {
            assertNull(s, out(s))
        }
    }
}
