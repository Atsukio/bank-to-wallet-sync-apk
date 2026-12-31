package app.banksync

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MoneyPlusTest {
    @Test
    fun aMoneyPlusBonusIsMoneyPlus() {
        assertTrue(MoneyPlus.matches("ShopeePay Money+ Bonus Your bonus is in! Tap now to view more details."))
        assertTrue(MoneyPlus.matches("ShopeePay Your Money + earnings of RM0.05 are in"))
    }

    @Test
    fun otherShopeeNotificationsAreNot() {
        assertFalse(MoneyPlus.matches("ShopeePay ShopeePay money received! Sample Person has transferred RM5.00 to your ShopeePay wallet via DuitNow."))
        assertFalse(MoneyPlus.matches("Shopee Flash sale promo starts tonight"))
        assertFalse(MoneyPlus.matches("Send Money via DuitNow Successful Your RM5.00 transfer to ***** via DuitNow is successful."))
    }

    @Test
    fun onlyTheShopeeApp() {
        assertTrue(MoneyPlus.isShopee("Shopee"))
        assertTrue(MoneyPlus.isShopee("Shopee MY"))
        assertFalse(MoneyPlus.isShopee("Sample Bank"))
    }

    @Test
    fun aShopeePayTopUpIsRecognised() {
        assertTrue(MoneyPlus.isTopUp("Top-up Completed Your Top up request of RM12.30 is successful."))
        assertTrue(MoneyPlus.isTopUp("ShopeePay Your top-up request of RM5.00 was successful."))
    }

    @Test
    fun aPaymentOrTransferIsNotATopUp() {
        assertFalse(MoneyPlus.isTopUp("ShopeePay ShopeePay money received! Sample Person has transferred RM5.00 to your ShopeePay wallet via DuitNow."))
        assertFalse(MoneyPlus.isTopUp("Sample Bank You paid RM5.00 at Sample Shop"))
    }

    @Test
    fun aSweepToMoneyPlusIsRecognised() {
        assertTrue(MoneyPlus.isSweep("Money+ Auto-Sweep Successful RM1,234.50 has been successfully swept to Money+ via Auto-Sweep."))
        assertTrue(MoneyPlus.isSweep("ShopeePay RM5.00 was swept into your Money + balance."))
    }

    @Test
    fun otherMoneyPlusAlertsAreNotSweeps() {
        assertFalse(MoneyPlus.isSweep("ShopeePay Your Money + earnings of RM0.05 are in"))
        assertFalse(MoneyPlus.isSweep("ShopeePay You paid RM5.00 at Sample Shop with Money+"))
    }
}
