package com.xpend.app.data.db

import androidx.room.Entity
import androidx.room.PrimaryKey
import kotlinx.serialization.Serializable

enum class AccountType {
    SAVINGS, CURRENT, CASH, WALLET, CREDIT_CARD
}

enum class CategoryKind {
    EXPENSE, INCOME, BOTH
}

enum class TransactionType {
    EXPENSE, INCOME, TRANSFER
}

enum class TransactionSource {
    MANUAL, SMS, NOTIFICATION, RECURRING
}

enum class BudgetPeriod {
    WEEKLY, MONTHLY, CUSTOM
}

enum class SplitDirection {
    OWES_YOU, YOU_OWE, SETTLEMENT_IN, SETTLEMENT_OUT
}

enum class RecurrenceFrequency {
    DAILY, WEEKLY, MONTHLY, YEARLY
}

@Serializable
@Entity(tableName = "accounts")
data class AccountEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val type: AccountType,
    val last4Digits: String = "",
    val debitCardLast4: String = "",
    val balancePaise: Long = 0L,
    val creditLimitPaise: Long = 0L,
    val billingDayOfMonth: Int = 1,
    val dueDayOfMonth: Int = 20,
    val colorHex: Long = 0xFF8B5CF6,
    val isArchived: Boolean = false,
    val createdAt: Long = System.currentTimeMillis()
)

@Serializable
@Entity(tableName = "categories")
data class CategoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val iconKey: String,
    val colorHex: Long,
    val kind: CategoryKind = CategoryKind.EXPENSE,
    val isDefault: Boolean = false,
    val usageCount: Int = 0,
    val sortOrder: Int = 0
)

@Serializable
@Entity(tableName = "transactions")
data class TransactionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val type: TransactionType,
    val amountPaise: Long,
    val merchantName: String,
    val rawMerchantName: String = "",
    val description: String = "",
    val note: String = "",
    val categoryId: Long? = null,
    val secondaryCategoryId: Long? = null,
    val accountId: Long,
    val toAccountId: Long? = null,
    val personId: Long? = null,
    val tags: String = "",
    val timestamp: Long = System.currentTimeMillis(),
    val source: TransactionSource = TransactionSource.MANUAL,
    val sourcePackage: String = "",
    val rawMessage: String = "",
    val fingerprint: String = "",
    val needsReview: Boolean = false,
    val receiptUri: String? = null,
    val isStarred: Boolean = false,
    val isDeleted: Boolean = false,
    val deletedAt: Long? = null
)

@Serializable
@Entity(tableName = "budgets")
data class BudgetEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val categoryId: Long? = null,
    val limitPaise: Long,
    val period: BudgetPeriod = BudgetPeriod.MONTHLY,
    val customDays: Int = 30,
    val alertThresholdPercent: Int = 80,
    val isActive: Boolean = true
)

@Serializable
@Entity(tableName = "merchant_rules")
data class MerchantRuleEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val matchPattern: String,
    val cleanMerchantName: String,
    val categoryId: Long,
    val accountId: Long? = null,
    val isRegex: Boolean = false,
    val priority: Int = 0,
    val matchCount: Int = 0
)

@Serializable
@Entity(tableName = "people")
data class PersonEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val phone: String = "",
    val note: String = "",
    val createdAt: Long = System.currentTimeMillis()
)

@Serializable
@Entity(tableName = "split_records")
data class SplitRecordEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val personId: Long,
    val transactionId: Long? = null,
    val amountPaise: Long,
    val direction: SplitDirection,
    val description: String,
    val dueDateMillis: Long? = null,
    val timestamp: Long = System.currentTimeMillis(),
    val isSettled: Boolean = false,
    val isDeleted: Boolean = false,
    val deletedAt: Long? = null
)

@Serializable
@Entity(tableName = "recurring_rules")
data class RecurringRuleEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val type: TransactionType = TransactionType.EXPENSE,
    val amountPaise: Long,
    val categoryId: Long? = null,
    val accountId: Long,
    val frequency: RecurrenceFrequency = RecurrenceFrequency.MONTHLY,
    val dayOfMonth: Int = 1,
    val nextDueMillis: Long,
    val autoAdd: Boolean = true,
    val isActive: Boolean = true
)

@Serializable
@Entity(tableName = "subscriptions")
data class SubscriptionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val amountPaise: Long,
    val categoryId: Long? = null,
    val accountId: Long,
    val billingCycle: RecurrenceFrequency = RecurrenceFrequency.MONTHLY,
    val nextRenewalMillis: Long,
    val reminderDaysBefore: Int = 2,
    val isActive: Boolean = true
)

@Serializable
@Entity(tableName = "savings_goals")
data class SavingsGoalEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val targetPaise: Long,
    val savedPaise: Long = 0L,
    val targetDateMillis: Long? = null,
    val accountId: Long? = null,
    val colorHex: Long = 0xFF10B981,
    val iconKey: String = "savings"
)

@Serializable
@Entity(tableName = "tags")
data class TagEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val colorHex: Long = 0xFF6366F1
)
