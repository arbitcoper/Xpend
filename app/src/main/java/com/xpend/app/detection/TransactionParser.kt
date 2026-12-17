package com.xpend.app.detection

import com.xpend.app.data.db.TransactionSource
import com.xpend.app.data.db.TransactionType
import com.xpend.app.ml.TxMlClass
import com.xpend.app.ml.TxMlPrediction
import kotlin.math.roundToLong

data class ParsedTransaction(
    val type: TransactionType,
    val amountPaise: Long,
    val merchantName: String,
    val accountLast4: String,
    val toAccountLast4: String = "",
    val balancePaise: Long? = null,
    val refId: String = "",
    val timestamp: Long,
    val source: TransactionSource,
    val sourcePackage: String,
    val rawMessage: String,
    val fingerprint: String
)

object TransactionParser {

    private val HARD_IGNORE_KEYWORDS = listOf(
        "otp", "one time password", "verification code", "verify your",
        "upi pin", "mpin", "atm pin", "pin is", "enter pin", "cvv", "password",
        "failed", "declined", "unsuccessful", "could not be processed",
        "collect request", "has requested", "requested money",
        "mandate created", "e-mandate", "kyc"
    )

    private val PROMO_ONLY_KEYWORDS = listOf(
        "due soon", "reminder", "offer", "cashback up to", "win ",
        "pre-approved", "apply now", "loan"
    )

    private val STRONG_TX_VERBS = listOf(
        "debited", "credited", "withdrawn", "deducted", "deposited",
        "spent", "paid", "received", "emi"
    )

    private val DR_ABBR_REGEX = Regex("""\bdr\b""")
    private val CR_ABBR_REGEX = Regex("""\bcr\b""")

    private val TRANSFER_KEYWORDS = listOf(
        "self transfer", "self-transfer", "transferred to self", "sent to self",
        "own account", "between your accounts", "to your a/c", "credit card bill",
        "card payment", "self a/c", "self account"
    )

    private val DEBIT_KEYWORDS = listOf(
        "debited", "spent", "paid", "sent", "withdrawn", "charged",
        "purchase", "txn of", "txn rs", "payment of", "deducted",
        "used at", "used for", "using your", "using debit card", "using card",
        "pos ", "ecom", "atm", "wdl", "transferred to"
    )

    private val CREDIT_KEYWORDS = listOf(
        "credited", "received", "deposited", "refund", "cashback received",
        "sent you", "paid you", "added to your"
    )

    private val AMOUNT_REGEX = Regex(
        """(?:rs\.?|inr|₹)\s*([0-9]{1,3}(?:,[0-9]{2,3})+(?:\.[0-9]{1,2})?|[0-9]+(?:\.[0-9]{1,2})?)""",
        RegexOption.IGNORE_CASE
    )

    private val LAST4_REGEX = Regex(
        """(?:a/c|acct|account|card|dc|cc|xx+|x\*+|\*{2,4}|ending\s+(?:with\s+|in\s+)?)\s*(?:no\.?\s*)?[x*]*([0-9]{4})\b""",
        RegexOption.IGNORE_CASE
    )

    private val MERCHANT_TO_REGEX = Regex(
        """(?:to|at|towards|for|merchant|vpa)\s+(?!rs\.?\b|inr\b|₹|using\b|your\b|[0-9]+(?:\.[0-9]+)?\b)([A-Za-z0-9@._&\-\s]{2,36}?)(?:\s+(?:on|via|using|ref|utr|avl|bal|info|from|through|upi)|\s*[.,;\n]|$)""",
        RegexOption.IGNORE_CASE
    )

    private val UPI_SLASH_MERCHANT_REGEX = Regex(
        """UPI/(?:DR|CR)/[^/]+/([^/\n\r]{2,30})""",
        RegexOption.IGNORE_CASE
    )

    private val BALANCE_REGEX = Regex(
        """(?:avl\.?\s*bal(?:ance)?|a/c\s*bal(?:ance)?|available\s*bal(?:ance)?|closing\s*bal(?:ance)?|clr\s*bal(?:ance)?|bal(?:ance)?)\s*(?:is|:)?\s*(?:rs\.?|inr|₹)?\s*([0-9]{1,3}(?:,[0-9]{2,3})*(?:\.[0-9]{1,2})?|[0-9]+(?:\.[0-9]{1,2})?)""",
        RegexOption.IGNORE_CASE
    )

    private val REF_REGEX = Regex(
        """(?:utr|ref(?:\s*no\.?)?|rrn|txn\s*id)[:\s#/-]*([A-Za-z0-9]{6,22})\b""",
        RegexOption.IGNORE_CASE
    )

    val KNOWN_PAYMENT_PACKAGES = setOf(
        "com.google.android.apps.nbu.paisa.user", // Google Pay
        "com.phonepe.app",                        // PhonePe
        "net.one97.paytm",                        // Paytm
        "in.org.npci.upiapp",                     // BHIM
        "in.amazon.mShop.android.shopping",       // Amazon Pay
        "com.dreamplug.androidapp",               // CRED
        "com.csam.icici.bank.imobile",            // iMobile Pay
        "com.snapwork.hdfc",                      // HDFC Bank
        "com.sbi.lotusintouch",                   // SBI YONO
        "com.axis.mobile",                        // Axis Mobile
        "com.msf.kbank.mobile",                   // Kotak
        "com.fss.indus",                          // IndusInd
        "com.idfcfirstbank.optimus",              // IDFC First
        "money.super.payments",                   // super.money
        "com.naviapp",                            // Navi
        "com.slice",                              // Slice
        "money.jupiter"                           // Jupiter
    )

    fun parseSms(
        sender: String,
        body: String,
        timestamp: Long,
        mlPrediction: TxMlPrediction? = null
    ): ParsedTransaction? {
        val lower = body.lowercase()
        if (HARD_IGNORE_KEYWORDS.any { lower.contains(it) }) return null
        if (mlPrediction != null && mlPrediction.predictedClass == TxMlClass.IGNORE && mlPrediction.ignoreProb >= 0.72f) {
            return null
        }
        if (mlPrediction == null && shouldIgnore(lower)) return null

        val hasBankCue = lower.contains("a/c") || lower.contains("acct") ||
            lower.contains("upi") || lower.contains("card") ||
            lower.contains("bank") || lower.contains("vpa") ||
            sender.any { it.isLetter() }
        if (!hasBankCue) return null

        val type = resolveType(lower, mlPrediction) ?: return null
        val amountPaise = extractAmountPaise(body) ?: return null
        if (amountPaise <= 0L) return null

        val allLast4 = LAST4_REGEX.findAll(body).map { it.groupValues[1].trim() }.toList()
        val last4 = allLast4.firstOrNull().orEmpty()
        val toLast4 = if (allLast4.size >= 2) allLast4[1] else ""

        val fallback = when (type) {
            TransactionType.TRANSFER -> "Self Transfer"
            TransactionType.INCOME -> "Bank Credit"
            TransactionType.EXPENSE -> "Bank Payment"
        }
        val merchant = if (type == TransactionType.TRANSFER) "Self Transfer" else extractMerchant(body, fallback)
        val fingerprint = buildFingerprint(type, amountPaise, merchant)

        return ParsedTransaction(
            type = type,
            amountPaise = amountPaise,
            merchantName = merchant,
            accountLast4 = last4,
            toAccountLast4 = toLast4,
            balancePaise = extractBalancePaise(body),
            refId = extractRefId(body),
            timestamp = timestamp,
            source = TransactionSource.SMS,
            sourcePackage = sender,
            rawMessage = body,
            fingerprint = fingerprint
        )
    }

    fun parseNotification(
        packageName: String,
        title: String,
        text: String,
        timestamp: Long,
        mlPrediction: TxMlPrediction? = null
    ): ParsedTransaction? {
        val combined = "$title\n$text".trim()
        val lower = combined.lowercase()
        if (combined.isBlank()) return null
        if (HARD_IGNORE_KEYWORDS.any { lower.contains(it) }) return null
        if (mlPrediction != null && mlPrediction.predictedClass == TxMlClass.IGNORE && mlPrediction.ignoreProb >= 0.72f) {
            return null
        }
        if (mlPrediction == null && shouldIgnore(lower)) return null

        val isKnownPaymentApp = packageName in KNOWN_PAYMENT_PACKAGES
        val hasPaymentCue = isKnownPaymentApp ||
            lower.contains("upi") || lower.contains("debited") ||
            lower.contains("credited") || lower.contains("withdrawn") ||
            lower.contains("a/c") || lower.contains("acct") ||
            lower.contains("paid to") || lower.contains("you paid") ||
            lower.contains("money sent") || lower.contains("received") ||
            lower.contains("self transfer")

        if (!hasPaymentCue) return null

        val type = resolveType(lower, mlPrediction) ?: return null
        val amountPaise = extractAmountPaise(combined) ?: return null
        if (amountPaise <= 0L) return null

        val allLast4 = LAST4_REGEX.findAll(combined).map { it.groupValues[1].trim() }.toList()
        val last4 = allLast4.firstOrNull().orEmpty()
        val toLast4 = if (allLast4.size >= 2) allLast4[1] else ""

        val merchant = if (type == TransactionType.TRANSFER) {
            "Self Transfer"
        } else {
            extractNotificationMerchant(title, text)
                ?: extractMerchant(combined, fallback = appDisplayName(packageName))
        }
        val fingerprint = buildFingerprint(type, amountPaise, merchant)

        return ParsedTransaction(
            type = type,
            amountPaise = amountPaise,
            merchantName = merchant,
            accountLast4 = last4,
            toAccountLast4 = toLast4,
            balancePaise = extractBalancePaise(combined),
            refId = extractRefId(combined),
            timestamp = timestamp,
            source = TransactionSource.NOTIFICATION,
            sourcePackage = packageName,
            rawMessage = combined,
            fingerprint = fingerprint
        )
    }

    private fun shouldIgnore(lower: String): Boolean {
        if (HARD_IGNORE_KEYWORDS.any { lower.contains(it) }) return true
        val hasPromo = PROMO_ONLY_KEYWORDS.any { lower.contains(it) }
        if (hasPromo && STRONG_TX_VERBS.none { lower.contains(it) }) return true
        return false
    }

    private fun resolveType(lower: String, mlPrediction: TxMlPrediction?): TransactionType? {
        val deterministic = detectType(lower)
        if (deterministic == TransactionType.TRANSFER) return TransactionType.TRANSFER
        // Keep unambiguous deterministic bank/UPI credit & debit signals intact;
        // only allow ML to upgrade a transaction to TRANSFER or resolve ambiguous text.
        if (deterministic != null) {
            if (mlPrediction != null && mlPrediction.predictedClass == TxMlClass.TRANSFER && mlPrediction.confidence >= 0.78f) {
                return TransactionType.TRANSFER
            }
            return deterministic
        }
        return if (mlPrediction != null && mlPrediction.predictedClass != TxMlClass.IGNORE && mlPrediction.confidence >= 0.55f) {
            when (mlPrediction.predictedClass) {
                TxMlClass.EXPENSE -> TransactionType.EXPENSE
                TxMlClass.INCOME -> TransactionType.INCOME
                TxMlClass.TRANSFER -> TransactionType.TRANSFER
                TxMlClass.IGNORE -> null
            }
        } else null
    }

    private fun detectType(lower: String): TransactionType? {
        if (TRANSFER_KEYWORDS.any { lower.contains(it) }) return TransactionType.TRANSFER
        val strippedCreditPhrases = lower
            .replace("paid you", " ")
            .replace("sent you", " ")
        val isCredit = CREDIT_KEYWORDS.any { lower.contains(it) } || CR_ABBR_REGEX.containsMatchIn(lower)
        val isDebit = DEBIT_KEYWORDS.any { strippedCreditPhrases.contains(it) } || DR_ABBR_REGEX.containsMatchIn(lower)
        return when {
            isDebit && !isCredit -> TransactionType.EXPENSE
            isCredit && !isDebit -> TransactionType.INCOME
            isDebit && isCredit -> {
                val debIdx = lower.indexOf("debited")
                val credIdx = lower.indexOf("credited")
                if (debIdx >= 0 && (credIdx < 0 || debIdx < credIdx)) TransactionType.EXPENSE
                else TransactionType.INCOME
            }
            else -> null
        }
    }

    fun extractBalancePaise(text: String): Long? {
        val match = BALANCE_REGEX.find(text) ?: return null
        val raw = match.groupValues[1].replace(",", "")
        val rupees = raw.toDoubleOrNull() ?: return null
        return (rupees * 100.0).roundToLong()
    }

    fun extractRefId(text: String): String {
        return REF_REGEX.find(text)?.groupValues?.getOrNull(1)?.trim().orEmpty()
    }

    private fun extractAmountPaise(text: String): Long? {
        val match = AMOUNT_REGEX.find(text) ?: return null
        val raw = match.groupValues[1].replace(",", "")
        val rupees = raw.toDoubleOrNull() ?: return null
        return (rupees * 100.0).roundToLong()
    }

    private fun extractNotificationMerchant(title: String, text: String): String? {
        val paidTo = Regex("""(?:paid|sent)\s+(?:to\s+)?([A-Za-z0-9@._&\-\s]{2,32})""", RegexOption.IGNORE_CASE)
            .find("$title $text")?.groupValues?.getOrNull(1)?.trim()
        if (!paidTo.isNullOrBlank() && !paidTo.equals("you", ignoreCase = true) && !paidTo.equals("self", ignoreCase = true)) {
            return cleanMerchant(paidTo)
        }
        val fromSender = Regex("""([A-Za-z0-9@._&\-\s]{2,32})\s+(?:paid|sent)\s+you""", RegexOption.IGNORE_CASE)
            .find("$title $text")?.groupValues?.getOrNull(1)?.trim()
        if (!fromSender.isNullOrBlank()) {
            return cleanMerchant(fromSender)
        }
        return null
    }

    private fun extractMerchant(text: String, fallback: String): String {
        val slashMatch = UPI_SLASH_MERCHANT_REGEX.find(text)?.groupValues?.getOrNull(1)?.trim()
        if (!slashMatch.isNullOrBlank()) return cleanMerchant(slashMatch)

        val toMatch = MERCHANT_TO_REGEX.find(text)?.groupValues?.getOrNull(1)?.trim()
        if (!toMatch.isNullOrBlank()) return cleanMerchant(toMatch)

        return fallback
    }

    private fun cleanMerchant(raw: String): String {
        return raw
            .replace(Regex("""\s+"""), " ")
            .trim(' ', '-', '.', ':', ',', ';')
            .take(36)
            .ifBlank { "Payment" }
    }

    private fun buildFingerprint(type: TransactionType, amountPaise: Long, merchant: String): String {
        val normalizedMerchant = merchant.lowercase().replace(Regex("[^a-z0-9]"), "").take(12)
        return "${type.name}_${amountPaise}_$normalizedMerchant"
    }

    fun appDisplayName(packageName: String): String = when (packageName) {
        "com.google.android.apps.nbu.paisa.user" -> "Google Pay"
        "com.phonepe.app" -> "PhonePe"
        "net.one97.paytm" -> "Paytm"
        "in.org.npci.upiapp" -> "BHIM"
        "in.amazon.mShop.android.shopping" -> "Amazon Pay"
        "com.dreamplug.androidapp" -> "CRED"
        else -> "UPI App"
    }
}
