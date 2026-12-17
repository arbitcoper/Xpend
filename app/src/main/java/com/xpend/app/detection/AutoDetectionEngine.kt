package com.xpend.app.detection

import android.content.Context
import android.content.Intent
import android.provider.Settings
import com.xpend.app.XpendApplication
import com.xpend.app.data.db.CategoryEntity
import com.xpend.app.data.db.TransactionEntity
import com.xpend.app.data.db.TransactionType
import com.xpend.app.overlay.QuickConfirmOverlayService
import com.xpend.app.worker.NotificationHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

object AutoDetectionEngine {
    private const val DEDUP_WINDOW_MS = 5 * 60 * 1000L

    suspend fun processParsedTransaction(
        context: Context,
        parsed: ParsedTransaction
    ) = withContext(Dispatchers.IO) {
        val app = context.applicationContext as XpendApplication
        val db = app.database
        val repo = app.repository
        val prefs = app.preferences.settings.value

        val recentWindow = db.transactionDao().getInRange(
            parsed.timestamp - DEDUP_WINDOW_MS,
            parsed.timestamp + DEDUP_WINDOW_MS
        )

        // 1. Deduplicate identical or cross-source alerts within 5 minutes,
        //    but preserve distinct transactions that carry a different closing balance or UTR/Ref.
        val exactDup = recentWindow.firstOrNull {
            it.fingerprint == parsed.fingerprint && !isDistinctRealTransaction(it, parsed)
        }
        if (exactDup != null) return@withContext

        val accounts = repo.getAllAccounts()
        val matchedAccount = if (parsed.accountLast4.isNotBlank()) {
            accounts.firstOrNull {
                it.last4Digits == parsed.accountLast4 || it.debitCardLast4 == parsed.accountLast4
            }
        } else {
            null
        } ?: accounts.firstOrNull() ?: return@withContext

        val matchedToAccount = if (parsed.toAccountLast4.isNotBlank()) {
            accounts.firstOrNull {
                (it.last4Digits == parsed.toAccountLast4 || it.debitCardLast4 == parsed.toAccountLast4) &&
                    it.id != matchedAccount.id
            }
        } else {
            null
        } ?: if (parsed.type == TransactionType.TRANSFER) accounts.firstOrNull { it.id != matchedAccount.id } else null

        // 2. Check cross-account Debit + Credit pair -> automatic Self-Transfer merge!
        val recentSameAmount = recentWindow.firstOrNull {
            it.amountPaise == parsed.amountPaise && !isDistinctRealTransaction(it, parsed)
        }

        if (recentSameAmount != null) {
            val isOppositeBankPair = (recentSameAmount.type == TransactionType.EXPENSE && parsed.type == TransactionType.INCOME && recentSameAmount.accountId != matchedAccount.id) ||
                (recentSameAmount.type == TransactionType.INCOME && parsed.type == TransactionType.EXPENSE && recentSameAmount.accountId != matchedAccount.id)

            if (isOppositeBankPair) {
                val fromId = if (recentSameAmount.type == TransactionType.EXPENSE) recentSameAmount.accountId else matchedAccount.id
                val toId = if (recentSameAmount.type == TransactionType.INCOME) recentSameAmount.accountId else matchedAccount.id
                repo.updateTransaction(
                    recentSameAmount,
                    recentSameAmount.copy(
                        type = TransactionType.TRANSFER,
                        merchantName = "Self Transfer",
                        accountId = fromId,
                        toAccountId = toId,
                        categoryId = null,
                        needsReview = false
                    )
                )
                return@withContext
            }

            if (recentSameAmount.source != parsed.source) {
                val betterMerchant = if (recentSameAmount.merchantName.startsWith("Bank") && !parsed.merchantName.startsWith("Bank")) {
                    parsed.merchantName
                } else recentSameAmount.merchantName
                // Prefer explicit SMS credit/debit type if an earlier app notification guessed opposite on the same account
                val correctedType = if (parsed.source == com.xpend.app.data.db.TransactionSource.SMS &&
                    recentSameAmount.type != parsed.type
                ) parsed.type else recentSameAmount.type
                if (betterMerchant != recentSameAmount.merchantName || correctedType != recentSameAmount.type) {
                    repo.updateTransaction(
                        recentSameAmount,
                        recentSameAmount.copy(merchantName = betterMerchant, type = correctedType)
                    )
                }
                return@withContext
            }
        }

        // 3. Apply merchant rules or heuristic category
        val rules = repo.getAllMerchantRules()
        val categories = repo.getAllCategories()
        var cleanMerchant = parsed.merchantName
        var matchedCategoryId: Long? = null
        var ruleAccountId: Long? = null

        if (parsed.type != TransactionType.TRANSFER) {
            for (rule in rules) {
                val matched = if (rule.isRegex) {
                    runCatching {
                        Regex(rule.matchPattern, RegexOption.IGNORE_CASE).containsMatchIn(parsed.rawMessage) ||
                            Regex(rule.matchPattern, RegexOption.IGNORE_CASE).containsMatchIn(parsed.merchantName)
                    }.getOrDefault(false)
                } else {
                    parsed.merchantName.contains(rule.matchPattern, ignoreCase = true) ||
                        parsed.rawMessage.contains(rule.matchPattern, ignoreCase = true)
                }
                if (matched) {
                    cleanMerchant = rule.cleanMerchantName.ifBlank { cleanMerchant }
                    matchedCategoryId = rule.categoryId
                    ruleAccountId = rule.accountId
                    db.merchantRuleDao().incrementMatch(rule.id)
                    break
                }
            }
            if (matchedCategoryId == null) {
                matchedCategoryId = suggestCategoryId(parsed.type, cleanMerchant, categories)
            }
        }

        val finalAccountId = ruleAccountId ?: matchedAccount.id

        // 4. Save into Needs Review queue so nothing is ever lost
        val tx = TransactionEntity(
            type = parsed.type,
            amountPaise = parsed.amountPaise,
            merchantName = cleanMerchant,
            rawMerchantName = parsed.merchantName,
            description = "",
            note = "",
            categoryId = matchedCategoryId,
            accountId = finalAccountId,
            toAccountId = matchedToAccount?.id,
            timestamp = parsed.timestamp,
            source = parsed.source,
            sourcePackage = parsed.sourcePackage,
            rawMessage = parsed.rawMessage,
            fingerprint = parsed.fingerprint,
            needsReview = true
        )

        val newId = repo.addTransaction(tx)

        // 5. Trigger side-corner circular popup / quick-confirm notification
        if (prefs.showPostPaymentSheet) {
            withContext(Dispatchers.Main) {
                if (Settings.canDrawOverlays(context)) {
                    val intent = Intent(context, QuickConfirmOverlayService::class.java).apply {
                        putExtra(QuickConfirmOverlayService.EXTRA_TX_ID, newId)
                    }
                    context.startService(intent)
                } else {
                    NotificationHelper.showQuickConfirmNotification(
                        context = context,
                        txId = newId,
                        merchant = cleanMerchant,
                        amountPaise = parsed.amountPaise,
                        isIncome = parsed.type == TransactionType.INCOME
                    )
                }
            }
        }
    }

    fun suggestCategoryId(
        type: TransactionType,
        merchant: String,
        categories: List<CategoryEntity>
    ): Long? {
        if (type == TransactionType.TRANSFER) return null
        val m = merchant.lowercase()
        val targetName = when {
            type == TransactionType.INCOME -> when {
                m.contains("salary") || m.contains("payroll") -> "Salary"
                m.contains("refund") || m.contains("cashback") -> "Refund & Cashback"
                else -> "Salary"
            }
            m.containsAny("swiggy", "zomato", "cafe", "coffee", "restaurant", "pizza", "burger", "dining", "chai", "bakery") -> "Food & Dining"
            m.containsAny("blinkit", "zepto", "instamart", "bigbasket", "dmart", "mart", "grocery", "groceries", "supermarket", "milk") -> "Groceries"
            m.containsAny("hpcl", "bpcl", "iocl", "indian oil", "petrol", "diesel", "fuel", "shell") -> "Fuel"
            m.containsAny("uber", "ola", "rapido", "metro", "irctc", "indigo", "airlines", "cab", "parking", "toll") -> "Transport"
            m.containsAny("amazon", "flipkart", "myntra", "ajio", "zara", "nykaa", "mall", "store") -> "Shopping"
            m.containsAny("netflix", "spotify", "prime", "youtube", "hotstar", "apple", "google one", "subscription") -> "Subscriptions"
            m.containsAny("airtel", "jio", "vi ", "bsnl", "electricity", "bescom", "water", "gas", "broadband", "bill") -> "Bills & Utilities"
            m.containsAny("apollo", "pharmeasy", "1mg", "medplus", "hospital", "clinic", "pharmacy", "doctor") -> "Health"
            m.containsAny("bookmyshow", "pvr", "inox", "cinema", "movie", "game", "steam") -> "Entertainment"
            m.containsAny("rent", "nobroker", "society", "maintenance") -> "Rent & Housing"
            else -> "Other"
        }
        return categories.firstOrNull { it.name.equals(targetName, ignoreCase = true) }?.id
            ?: categories.firstOrNull()?.id
    }

    private fun String.containsAny(vararg terms: String): Boolean = terms.any { this.contains(it) }

    private fun isDistinctRealTransaction(existing: TransactionEntity, incoming: ParsedTransaction): Boolean {
        val existingBal = TransactionParser.extractBalancePaise(existing.rawMessage)
        if (incoming.balancePaise != null && existingBal != null && incoming.balancePaise != existingBal) {
            return true
        }
        val existingRef = TransactionParser.extractRefId(existing.rawMessage)
        if (incoming.refId.isNotBlank() && existingRef.isNotBlank() && !incoming.refId.equals(existingRef, ignoreCase = true)) {
            return true
        }
        return false
    }
}
