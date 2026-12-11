package com.xpend.app

import com.xpend.app.data.db.BudgetPeriod
import com.xpend.app.data.db.TransactionSource
import com.xpend.app.data.db.TransactionType
import com.xpend.app.detection.TransactionParser
import com.xpend.app.export.BackupManager
import com.xpend.app.ui.screens.BudgetPaceCalculator
import org.junit.Assert.*
import org.junit.Test

class TransactionParserTest {

    @Test
    fun parsesBankDebitSms() {
        val sms = "Rs. 260.00 debited from A/c XX4821 on 06-12-26 to Corner Cafe via UPI. Ref 123456."
        val parsed = TransactionParser.parseSms("AX-HDFCBK", sms, 1700000000000L)
        assertNotNull(parsed)
        assertEquals(TransactionType.EXPENSE, parsed!!.type)
        assertEquals(26000L, parsed.amountPaise)
        assertEquals("4821", parsed.accountLast4)
        assertEquals("Corner Cafe", parsed.merchantName)
        assertEquals(TransactionSource.SMS, parsed.source)
    }

    @Test
    fun parsesBankCreditSms() {
        val sms = "Your A/c XX9012 is credited with INR 12,500.50 on 06-12-26. Info: Salary."
        val parsed = TransactionParser.parseSms("VM-ICICIB", sms, 1700000000000L)
        assertNotNull(parsed)
        assertEquals(TransactionType.INCOME, parsed!!.type)
        assertEquals(1250050L, parsed.amountPaise)
        assertEquals("9012", parsed.accountLast4)
    }

    @Test
    fun ignoresOtpAndFailedSms() {
        val otp = "Your OTP for INR 5,000 transaction on card XX1234 is 849201. Do not share."
        val failed = "Transaction of Rs. 450.00 at Swiggy failed due to insufficient balance."
        assertNull(TransactionParser.parseSms("AX-HDFCBK", otp, 1700000000000L))
        assertNull(TransactionParser.parseSms("AX-HDFCBK", failed, 1700000000000L))
    }

    @Test
    fun parsesUpiNotification() {
        val parsed = TransactionParser.parseNotification(
            packageName = "com.google.android.apps.nbu.paisa.user",
            title = "Payment successful",
            text = "₹260 paid to Corner Café",
            timestamp = 1700000000000L
        )
        assertNotNull(parsed)
        assertEquals(TransactionType.EXPENSE, parsed!!.type)
        assertEquals(26000L, parsed.amountPaise)
        assertEquals(TransactionSource.NOTIFICATION, parsed.source)
    }

    @Test
    fun budgetPaceWarningTriggersWhenProjectedExceedsLimit() {
        val stats = BudgetPaceCalculator.compute(
            spentPaise = 4900_00L,
            limitPaise = 5500_00L,
            daysElapsed = 25,
            totalDaysInPeriod = 30,
            alertThresholdPercent = 80
        )
        assertEquals(89, stats.percentUsed)
        assertEquals("Watch it", stats.statusLabel)
        assertTrue(stats.projectedEndPaise > stats.limitPaise)
    }

    @Test
    fun extractsGoogleDriveFileIdFromShareLinks() {
        assertEquals(
            "1aBcDeFgHiJkLmNoPqRsTuVwXyZ",
            BackupManager.extractGoogleDriveFileId("https://drive.google.com/file/d/1aBcDeFgHiJkLmNoPqRsTuVwXyZ/view?usp=sharing")
        )
        assertEquals(
            "1aBcDeFgHiJkLmNoPqRsTuVwXyZ",
            BackupManager.extractGoogleDriveFileId("https://drive.google.com/open?id=1aBcDeFgHiJkLmNoPqRsTuVwXyZ")
        )
        assertNull(
            BackupManager.extractGoogleDriveFileId("not-a-valid-link")
        )
    }

    @Test
    fun parsesGpaySelfTransferAndIgnoresPinMessages() {
        val selfNotif = TransactionParser.parseNotification(
            packageName = "com.google.android.apps.nbu.paisa.user",
            title = "Self transfer successful",
            text = "₹5,000 transferred to your own account XX9012",
            timestamp = 1700000000000L
        )
        assertNotNull(selfNotif)
        assertEquals(TransactionType.TRANSFER, selfNotif!!.type)
        assertEquals(500000L, selfNotif.amountPaise)
        assertEquals("9012", selfNotif.accountLast4)

        val pinSms = "Do not share your UPI PIN or MPIN 4829 for Rs. 1,000 request."
        assertNull(TransactionParser.parseSms("AX-HDFCBK", pinSms, 1700000000000L))
    }

    @Test
    fun budgetPeriodWindowsAreConsistent() {
        val now = 1700000000000L
        val (wStart, wElapsed, wTotal) = BudgetPaceCalculator.periodWindow(BudgetPeriod.WEEKLY, 7, now)
        assertTrue(wStart <= now)
        assertTrue(wElapsed in 1..7)
        assertEquals(7, wTotal)

        val (cStart, cElapsed, cTotal) = BudgetPaceCalculator.periodWindow(BudgetPeriod.CUSTOM, 14, now)
        assertTrue(cStart <= now)
        assertEquals(14, cElapsed)
        assertEquals(14, cTotal)
    }

    @Test
    fun parsesFourDigitAmountsWithoutCommasAccurately() {
        val gpay = TransactionParser.parseNotification(
            packageName = "com.google.android.apps.nbu.paisa.user",
            title = "Money received",
            text = "User paid you ₹4970",
            timestamp = 1700000000000L
        )
        assertNotNull(gpay)
        assertEquals(497000L, gpay!!.amountPaise)

        val sms = TransactionParser.parseSms(
            sender = "AX-HDFCBK",
            body = "A/c XX4821 credited with Rs. 4,970.00 via UPI.",
            timestamp = 1700000005000L
        )
        assertNotNull(sms)
        assertEquals(497000L, sms!!.amountPaise)
    }
}
