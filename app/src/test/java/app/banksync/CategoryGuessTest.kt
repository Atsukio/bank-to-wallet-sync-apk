package app.banksync

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** All names, ids and amounts are made up. */
class CategoryGuessTest {
    private val groceries = WalletApi.Category("c-groc", "Groceries · Food & Drinks", "Groceries", "food_and_drinks__groceries")
    private val fuel = WalletApi.Category("c-fuel", "Fuel · Vehicle", "Fuel", "vehicle__fuel")
    private val cafe = WalletApi.Category("c-cafe", "Bar, cafe · Food & Drinks", "Bar, cafe", "food_and_drinks__bar_cafe")
    private val customFuel = WalletApi.Category("c-mine", "Fuel · Car", "Fuel", "")
    private val categories = listOf(customFuel, groceries, fuel, cafe)

    private fun past(text: String, id: String, name: String = id, income: Boolean = false) = PastRecord(listOf(text), id, name, income)

    @Test
    fun standardCategoriesMatchByNameOrSystemIdAndNeverACustomOne() {
        assertEquals("c-fuel", CategoryGuess.standard("Fuel", categories)?.id)
        // Renamed by the user, still found by its system id.
        val renamed = WalletApi.Category("c-food", "Supermarket", "Supermarket", "food_and_drinks__groceries")
        assertEquals("c-food", CategoryGuess.standard("Groceries", listOf(renamed))?.id)
        assertEquals("c-cafe", CategoryGuess.standard("Bar, cafe", categories)?.id)
        assertNull(CategoryGuess.standard("Fuel", listOf(customFuel)))
    }

    @Test
    fun aSlightlyDifferentSpellingIsFoundByItsFirstWordWhenOnlyOneFits() {
        val restaurants = WalletApi.Category("c-rest", "Restaurants & fast food", "Restaurants & fast food", "food_and_drinks__restaurants")
        assertEquals("c-rest", CategoryGuess.standard("Restaurant, fast-food", listOf(restaurants, groceries))?.id)
        // Two candidates: no guess rather than a coin toss.
        val restaurantBar = WalletApi.Category("c-rb", "Restaurant bar", "Restaurant bar", "food_and_drinks__restaurant_bar")
        assertNull(CategoryGuess.standard("Restaurant, fast-food", listOf(restaurants, restaurantBar)))
        // A custom category never counts.
        assertNull(CategoryGuess.standard("Restaurant, fast-food", listOf(WalletApi.Category("c-mine", "Restaurants", "Restaurants", ""))))
    }

    @Test
    fun aSharedWordTheUsersRecordsAgreeOnWins() {
        val history = listOf(
            past("Kopi Sample Lama", "c-cafe"), past("Kopi Example Baru", "c-cafe"), past("Kopi Demo Jaya", "c-cafe"), past("Other Shop", "c-x"),
        )
        assertEquals("c-cafe" to "c-cafe", CategoryGuess.fromWords("KOPI NEW CORNER", false, history))
    }

    @Test
    fun fewOrDisagreeingRecordsGiveNoWordGuess() {
        assertNull(CategoryGuess.fromWords("KOPI NEW CORNER", false, listOf(past("Kopi Sample", "c-cafe"), past("Kopi Example", "c-cafe"))))
        val split = listOf(past("Kopi One", "c-cafe"), past("Kopi Two", "c-food"), past("Kopi Three", "c-x"))
        assertNull(CategoryGuess.fromWords("KOPI NEW CORNER", false, split))
    }

    @Test
    fun boilerplateShortWordsAndTheOtherDirectionTeachNothing() {
        val history = listOf(past("Alpha Enterprise", "c-a"), past("Beta Enterprise", "c-a"), past("Abc Co", "c-b"), past("Abc Ltd", "c-b"))
        assertNull(CategoryGuess.fromWords("GAMMA ENTERPRISE", false, history))
        assertNull(CategoryGuess.fromWords("ABC NEW", false, history))
        val kopi = listOf(past("Kopi One", "c-cafe"), past("Kopi Two", "c-cafe"), past("Kopi Three", "c-cafe"))
        assertNull(CategoryGuess.fromWords("KOPI NEW", true, kopi))
    }

    @Test
    fun aSharedFirstNameIsNoEvidence() {
        val people = listOf(past("Ahmad Sample", "c-gift"), past("Ahmad Example", "c-gift"), past("Ahmad Demo", "c-gift"))
        assertNull(CategoryGuess.fromWords("AHMAD NEW STORE", false, people))
    }

    @Test
    fun initialsAndPlaceNamesDontMisfire() {
        assertNull(MerchantList.match("LIM J T", false))
        assertEquals(StdCategory.PUBLIC_TRANSPORT, MerchantList.match("PASAR SENI LRT", false))
        assertNull(MerchantList.match("SAMPLE VENDING MACHINES", false))
        assertNull(MerchantList.match("SAMPLE CREATIVE WORKSHOP", false))
        assertEquals(StdCategory.VEHICLE_MAINTENANCE, MerchantList.match("SAMPLE AUTO WORKSHOP", false))
    }

    @Test
    fun theUsersRecordsComeBeforeTheBuiltInList() {
        val history = listOf(past("Shell Sample One", "c-mine", "Fuel"), past("Shell Sample Two", "c-mine", "Fuel"), past("Shell Demo", "c-mine", "Fuel"))
        assertEquals("c-mine", CategoryGuess.pick("SHELL NEW STATION", false, history, categories)?.id)
        assertEquals("c-fuel", CategoryGuess.pick("SHELL NEW STATION", false, emptyList(), categories)?.id)
    }

    @Test
    fun aBuiltInMatchWithoutThatStandardCategoryGivesNothing() {
        assertNull(CategoryGuess.pick("SHELL NEW STATION", false, emptyList(), listOf(customFuel)))
        assertNull(CategoryGuess.pick("SAMPLE PERSON NAME", false, emptyList(), categories))
    }

    @Test
    fun categorizerGuessesOnlyWhenOnAndAfterRealEvidence() {
        fun pick(payee: String, guessing: Categorizer.Guessing?, rules: List<WalletRule> = emptyList()) =
            Categorizer.pick("You paid RM50.00 to $payee", payee, -50.0, "a-1", emptyMap(), emptyList(), rules, emptyList(), emptySet(), guessing)
        val on = Categorizer.Guessing(categories, "l-guess")
        assertNull(pick("SHELL NEW STATION", null))
        val guess = pick("SHELL NEW STATION", on)
        assertEquals("c-fuel", guess?.id)
        assertEquals(CategorySource.GUESS, guess?.source)
        assertEquals(listOf("l-guess"), guess?.labelIds)
        assertEquals(emptyList<String>(), pick("SHELL NEW STATION", Categorizer.Guessing(categories, ""))?.labelIds)
        // A Wallet rule is real evidence and beats the guess.
        val rule = WalletRule(listOf("shell"), "c-mine", "Fuel", emptyList())
        assertEquals(CategorySource.WALLET_RULE, pick("SHELL NEW STATION", on, listOf(rule))?.source)
    }

    @Test
    fun missingListsStandardCategoriesNotFound() {
        val missing = CategoryGuess.missing(categories)
        assertEquals(StdCategory.entries.size - 3, missing.size)
        assertEquals(false, "Fuel" in missing)
        assertEquals(true, "Taxi" in missing)
    }

    @Test
    fun labelErrorsAreToldApart() {
        assertEquals(true, CategoryGuess.labelRefused("Label 'l-1' not found"))
        assertEquals(true, CategoryGuess.labelRefused("Unknown label id l-1"))
        assertEquals(true, CategoryGuess.labelRefused("label l-1 is archived"))
        // A body Wallet won't take is a real refusal, not a label that's gone.
        assertEquals(false, CategoryGuess.labelRefused("labelIds must be an array"))
        assertEquals(false, CategoryGuess.labelRefused("{\"field\":\"labelIds\",\"message\":\"invalid\"}"))
        assertEquals(false, CategoryGuess.labelRefused("category 'c-1' is a system category"))
        assertEquals(false, CategoryGuess.labelRefused(null))
    }

    @Test
    fun aRefusedCategoryIsNeverGuessed() {
        val g = Categorizer.Guessing(categories, "")
        assertNull(Categorizer.pick("x", "SHELL NEW STATION", -5.0, "a-1", emptyMap(), emptyList(), emptyList(), emptyList(), setOf("c-fuel"), g))
    }

    private val health = WalletApi.Category("c-health", "Health care, doctor", "Health care, doctor", "life__health_care_doctor")
    private val drugs = WalletApi.Category("c-drug", "Drug-store, chemist", "Drug-store, chemist", "shopping__drug_store_chemist")

    private fun guess(payee: String, vararg have: WalletApi.Category) = CategoryGuess.pick(payee, false, emptyList(), have.toList())?.id

    @Test
    fun aPharmacyWithABranchCodeIsGuessed() {
        assertEquals("c-drug", guess("SAMPLE PHARMACY-ABCD KUCHING", drugs, health))
        assertEquals("c-drug", guess("SAMPLEPHARMACY ABCD", drugs, health))
        assertEquals("c-drug", guess("SAMPLE CARE PHARMAC", drugs, health))
    }

    @Test
    fun aHiddenCategoryFallsBackToARelatedOne() {
        assertEquals("c-health", guess("SAMPLE PHARMACY-ABCD KUCHING", health, groceries))
        assertEquals("c-cafe", guess("RESTORAN SAMPLE", cafe, groceries))
        // Taxes hidden: never the Taxi category.
        assertNull(guess("CUKAI TANAH SAMPLE", WalletApi.Category("c-taxi", "Taxi", "Taxi", "transportation__taxi")))
        assertNull(guess("SAMPLE PHARMACY", WalletApi.Category("c-mine", "Pharmacy", "Pharmacy", ""), groceries))
    }

    @Test
    fun anotherSpellingIsFoundByATellingWordWhenOnlyOneFits() {
        val pharmacy = WalletApi.Category("c-ph", "Medicine & pharmacy", "Medicine & pharmacy", "shopping__x")
        assertEquals("c-ph", guess("SAMPLE PHARMACY", pharmacy, health))
        // "Health" fits both, "doctor" only one.
        val beauty = WalletApi.Category("c-hb", "Health and beauty", "Health and beauty", "shopping__health_and_beauty")
        val doctor = WalletApi.Category("c-doc", "Doctor, health", "Doctor, health", "life__doctor")
        assertEquals("c-doc", guess("KLINIK SAMPLE", beauty, doctor))
    }

    @Test
    fun theReasonForNoGuessIsExplained() {
        fun why(payee: String?, vararg have: WalletApi.Category) = CategoryGuess.whyNot(payee, false, have.toList())
        assertEquals(true, "no merchant name" in why(null, groceries))
        assertEquals(true, "nothing in the name" in why("SAMPLE PERSON NAME", groceries))
        assertEquals(true, "aren't loaded" in why("SAMPLE PHARMACY"))
        assertEquals(true, "Drug-store, chemist" in why("SAMPLE PHARMACY", groceries))
    }
}
