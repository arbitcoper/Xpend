package com.xpend.app

import com.xpend.app.data.db.AccountEntity
import com.xpend.app.data.db.AccountType
import com.xpend.app.data.db.BudgetPeriod
import com.xpend.app.data.db.CategoryEntity
import com.xpend.app.data.db.TransactionEntity
import com.xpend.app.data.db.TransactionSource
import com.xpend.app.data.db.TransactionType
import com.xpend.app.detection.TransactionParser
import com.xpend.app.export.BackupManager
import com.xpend.app.export.ExportManager
import com.xpend.app.ml.TxMlClass
import com.xpend.app.ml.TxMlClassifier
import com.xpend.app.ml.TxMlPrediction
import com.xpend.app.ui.screens.BudgetPaceCalculator
import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.util.zip.ZipFile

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

    @Test
    fun parsesDebitCardPosAndOnlineSms() {
        val dcSms = "Thank you for using your Debit Card no. XX5678 for Rs. 1,299.00 at Amazon on 12-12-26."
        val parsed = TransactionParser.parseSms("VM-SBIINB", dcSms, 1700000000000L)
        assertNotNull(parsed)
        assertEquals(TransactionType.EXPENSE, parsed!!.type)
        assertEquals(129900L, parsed.amountPaise)
        assertEquals("5678", parsed.accountLast4)
        assertEquals("Amazon", parsed.merchantName)
    }

    @Test
    fun parsesLoanEmiPromoFooterDrCrAndRcsNotifications() {
        val emiWithPromo = "Rs. 15,000.00 debited from A/c XX4821 towards Home Loan EMI. Avail cashback offer!"
        val parsedEmi = TransactionParser.parseSms("AX-HDFCBK", emiWithPromo, 1700000000000L)
        assertNotNull(parsedEmi)
        assertEquals(TransactionType.EXPENSE, parsedEmi!!.type)
        assertEquals(1500000L, parsedEmi.amountPaise)

        val promoLoan = "Pre-approved personal loan up to Rs. 5,00,000! Apply now."
        assertNull(TransactionParser.parseSms("AX-HDFCBK", promoLoan, 1700000000000L))

        val drSms = "Rs. 500.00 DR from A/c XX1234 at FreshMart."
        val parsedDr = TransactionParser.parseSms("VM-CANBNK", drSms, 1700000000000L)
        assertNotNull(parsedDr)
        assertEquals(TransactionType.EXPENSE, parsedDr!!.type)
        assertEquals(50000L, parsedDr.amountPaise)

        val rcsNotif = TransactionParser.parseNotification(
            packageName = "com.google.android.apps.messaging",
            title = "HDFC Bank",
            text = "A/c XX4821 credited with Rs. 2,500.00",
            timestamp = 1700000000000L
        )
        assertNotNull(rcsNotif)
        assertEquals(TransactionType.INCOME, rcsNotif!!.type)
        assertEquals(250000L, rcsNotif.amountPaise)
    }

    @Test
    fun offlineMlClassifierRejectsPromosAndClassifiesTransactions() {
        val modelFile = listOf(
            File("src/main/assets/xpend_tx_model.json"),
            File("app/src/main/assets/xpend_tx_model.json")
        ).first { it.exists() }
        val classifier = TxMlClassifier(modelFile.readText())

        val promo = "Congrats! Rs 500 cashback is waiting for you on Google Pay! Claim now"
        val promoPred = classifier.predict(promo)
        assertEquals(TxMlClass.IGNORE, promoPred.predictedClass)
        assertNull(
            TransactionParser.parseNotification(
                "com.google.android.apps.nbu.paisa.user",
                "Reward",
                promo,
                1700000000000L,
                promoPred
            )
        )

        val emi = "Rs. 15,000.00 debited from A/c XX4821 towards Home Loan EMI. Avail cashback offer!"
        val emiPred = classifier.predict(emi)
        assertEquals(TxMlClass.EXPENSE, emiPred.predictedClass)
        assertEquals(
            TransactionType.EXPENSE,
            TransactionParser.parseSms("AX-HDFCBK", emi, 1700000000000L, emiPred)?.type
        )

        val income = "You've got ₹4970 from Rahul on Google Pay!"
        val incomePred = classifier.predict(income)
        assertEquals(TxMlClass.INCOME, incomePred.predictedClass)
        assertEquals(
            497000L,
            TransactionParser.parseNotification(
                "com.google.android.apps.nbu.paisa.user",
                "Money received",
                income,
                1700000000000L,
                incomePred
            )?.amountPaise
        )

        val selfTx = "Self transfer successful: ₹3,000 transferred to your own account XX9012"
        val selfPred = classifier.predict(selfTx)
        assertEquals(TxMlClass.TRANSFER, selfPred.predictedClass)
    }

    @Test
    fun xlsxWorkbookIsValidZipWithNotes() {
        val tempFile = File.createTempFile("xpend_test_", ".xlsx")
        try {
            val acc = AccountEntity(id = 1L, name = "HDFC", type = AccountType.SAVINGS, balancePaise = 100_000L, last4Digits = "4821")
            val cat = CategoryEntity(id = 1L, name = "Food", iconKey = "food", colorHex = 0xFFF59E0BL)
            val tx = TransactionEntity(
                id = 10L,
                type = TransactionType.EXPENSE,
                amountPaise = 25000L,
                merchantName = "GPay Tea Stall",
                note = "Evening snacks & tea",
                categoryId = 1L,
                accountId = 1L,
                timestamp = 1700000000000L,
                source = TransactionSource.NOTIFICATION
            )
            ExportManager.writeRealXlsxWorkbook(
                file = tempFile,
                transactions = listOf(tx),
                categories = mapOf(1L to cat),
                accounts = mapOf(1L to acc),
                periodLabel = "Test Period"
            )
            assertTrue(tempFile.length() > 0L)
            ZipFile(tempFile).use { zip ->
                assertNotNull(zip.getEntry("[Content_Types].xml"))
                assertNotNull(zip.getEntry("xl/workbook.xml"))
                assertNotNull(zip.getEntry("xl/styles.xml"))
                val sheet2 = zip.getEntry("xl/worksheets/sheet2.xml")
                assertNotNull(sheet2)
                val xml = zip.getInputStream(sheet2).bufferedReader(Charsets.UTF_8).readText()
                assertTrue(xml.contains("GPay Tea Stall"))
                assertTrue(xml.contains("Evening snacks &amp; tea"))
            }
        } finally {
            tempFile.delete()
        }
    }

    @Test
    fun upiCreditNotFlippedByMl() {
        val biasedExpenseMl = TxMlPrediction(
            predictedClass = TxMlClass.EXPENSE,
            confidence = 0.88f,
            ignoreProb = 0.02f,
            expenseProb = 0.88f,
            incomeProb = 0.08f,
            transferProb = 0.02f,
            normalizedTokens = emptyList()
        )
        val notif = TransactionParser.parseNotification(
            packageName = "com.google.android.apps.nbu.paisa.user",
            title = "Money received",
            text = "Rahul paid you ₹500 via UPI",
            timestamp = 1700000000000L,
            mlPrediction = biasedExpenseMl
        )
        assertNotNull(notif)
        assertEquals(TransactionType.INCOME, notif!!.type)

        val sms = TransactionParser.parseSms(
            sender = "AX-HDFCBK",
            body = "A/c XX4821 credited by Rs. 500.00 via UPI. Avl Bal Rs. 9,500.00.",
            timestamp = 1700000001000L,
            mlPrediction = biasedExpenseMl
        )
        assertNotNull(sms)
        assertEquals(TransactionType.INCOME, sms!!.type)
    }

    @Test
    fun extractsDistinctBalanceAndRefForSameAmountSms() {
        val sms1 = TransactionParser.parseSms(
            sender = "AX-HDFCBK",
            body = "Rs. 200.00 debited from A/c XX4821 to Chai Point via UPI. Ref 111222333. Avl Bal Rs. 5,000.00",
            timestamp = 1700000000000L
        )
        val sms2 = TransactionParser.parseSms(
            sender = "AX-HDFCBK",
            body = "Rs. 200.00 debited from A/c XX4821 to Chai Point via UPI. Ref 111222444. Avl Bal Rs. 4,800.00",
            timestamp = 1700000030000L
        )
        assertNotNull(sms1)
        assertNotNull(sms2)
        assertEquals(500000L, sms1!!.balancePaise)
        assertEquals(480000L, sms2!!.balancePaise)
        assertNotEquals(sms1.balancePaise, sms2.balancePaise)
        assertNotEquals(sms1.refId, sms2.refId)
    }
}
