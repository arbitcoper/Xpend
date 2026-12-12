package com.xpend.app.data.repo

import android.content.Context
import androidx.room.withTransaction
import com.xpend.app.XpendApplication
import com.xpend.app.data.db.*
import com.xpend.app.ml.TxMlClass
import com.xpend.app.widget.XpendWidgetProvider
import kotlinx.coroutines.flow.Flow

class XpendRepository(
    private val db: XpendDatabase,
    private val appContext: Context
) {
    val accounts: Flow<List<AccountEntity>> = db.accountDao().observeAll()
    val categories: Flow<List<CategoryEntity>> = db.categoryDao().observeAll()
    val transactions: Flow<List<TransactionEntity>> = db.transactionDao().observeAll()
    val starredTransactions: Flow<List<TransactionEntity>> = db.transactionDao().observeStarred()
    val trashTransactions: Flow<List<TransactionEntity>> = db.transactionDao().observeTrash()
    val needsReviewTransactions: Flow<List<TransactionEntity>> = db.transactionDao().observeNeedsReview()
    val needsReviewCount: Flow<Int> = db.transactionDao().observeNeedsReviewCount()
    val budgets: Flow<List<BudgetEntity>> = db.budgetDao().observeAll()
    val merchantRules: Flow<List<MerchantRuleEntity>> = db.merchantRuleDao().observeAll()
    val people: Flow<List<PersonEntity>> = db.personDao().observeAll()
    val splitRecords: Flow<List<SplitRecordEntity>> = db.splitRecordDao().observeAll()
    val trashSplitRecords: Flow<List<SplitRecordEntity>> = db.splitRecordDao().observeTrash()
    val recurringRules: Flow<List<RecurringRuleEntity>> = db.recurringRuleDao().observeAll()
    val subscriptions: Flow<List<SubscriptionEntity>> = db.subscriptionDao().observeAll()
    val savingsGoals: Flow<List<SavingsGoalEntity>> = db.savingsGoalDao().observeAll()
    val tags: Flow<List<TagEntity>> = db.tagDao().observeAll()

    suspend fun addTransaction(tx: TransactionEntity): Long {
        val id = db.withTransaction {
            val insertedId = db.transactionDao().insert(tx)
            applyBalanceEffect(tx, sign = 1)
            tx.categoryId?.let { db.categoryDao().incrementUsage(it) }
            insertedId
        }
        XpendWidgetProvider.requestUpdate(appContext)
        return id
    }

    suspend fun updateTransaction(oldTx: TransactionEntity, newTx: TransactionEntity) {
        db.withTransaction {
            applyBalanceEffect(oldTx, sign = -1)
            db.transactionDao().update(newTx)
            applyBalanceEffect(newTx, sign = 1)
            if (newTx.categoryId != null && newTx.categoryId != oldTx.categoryId) {
                db.categoryDao().incrementUsage(newTx.categoryId)
            }
        }
        // Teach on-device ML personalizer when user confirms or corrects an auto-detected alert
        if (newTx.rawMessage.isNotBlank() && (oldTx.needsReview && !newTx.needsReview || oldTx.type != newTx.type)) {
            val targetClass = when (newTx.type) {
                TransactionType.EXPENSE -> TxMlClass.EXPENSE
                TransactionType.INCOME -> TxMlClass.INCOME
                TransactionType.TRANSFER -> TxMlClass.TRANSFER
            }
            (appContext.applicationContext as? XpendApplication)?.mlPersonalizer?.learn(newTx.rawMessage, targetClass)
        }
        XpendWidgetProvider.requestUpdate(appContext)
    }

    suspend fun deleteTransaction(tx: TransactionEntity) {
        if (tx.isDeleted) return
        db.withTransaction {
            applyBalanceEffect(tx, sign = -1)
            db.transactionDao().update(
                tx.copy(
                    isDeleted = true,
                    deletedAt = System.currentTimeMillis(),
                    needsReview = false
                )
            )
        }
        // Teach on-device ML personalizer to ignore similar false positives if trashed from Needs Review
        if (tx.needsReview && tx.rawMessage.isNotBlank()) {
            (appContext.applicationContext as? XpendApplication)?.mlPersonalizer?.learn(tx.rawMessage, TxMlClass.IGNORE)
        }
        XpendWidgetProvider.requestUpdate(appContext)
    }

    suspend fun restoreTransaction(tx: TransactionEntity) {
        if (!tx.isDeleted) return
        db.withTransaction {
            val restored = tx.copy(isDeleted = false, deletedAt = null)
            db.transactionDao().update(restored)
            applyBalanceEffect(restored, sign = 1)
        }
        XpendWidgetProvider.requestUpdate(appContext)
    }

    suspend fun permanentlyDeleteTransaction(tx: TransactionEntity) {
        db.transactionDao().delete(tx)
    }

    suspend fun toggleStar(tx: TransactionEntity) {
        db.transactionDao().update(tx.copy(isStarred = !tx.isStarred))
    }

    suspend fun purgeExpiredTrash() {
        val cutoff = System.currentTimeMillis() - 30L * 24 * 60 * 60 * 1000
        db.transactionDao().purgeExpiredTrash(cutoff)
        db.splitRecordDao().purgeExpiredTrash(cutoff)
    }

    private suspend fun applyBalanceEffect(tx: TransactionEntity, sign: Int) {
        val delta = tx.amountPaise * sign
        when (tx.type) {
            TransactionType.EXPENSE -> {
                val acc = db.accountDao().getById(tx.accountId) ?: return
                // Credit card spending increases card outstanding (negative balance or debt tracked cleanly as negative)
                db.accountDao().adjustBalance(acc.id, -delta)
            }
            TransactionType.INCOME -> {
                db.accountDao().adjustBalance(tx.accountId, delta)
            }
            TransactionType.TRANSFER -> {
                val toId = tx.toAccountId
                if (toId != null && toId != tx.accountId) {
                    db.accountDao().adjustBalance(tx.accountId, -delta)
                    db.accountDao().adjustBalance(toId, delta)
                }
            }
        }
    }

    suspend fun saveAccount(account: AccountEntity): Long {
        val id = db.accountDao().insert(account)
        XpendWidgetProvider.requestUpdate(appContext)
        return id
    }
    suspend fun updateAccount(account: AccountEntity) {
        db.accountDao().update(account)
        XpendWidgetProvider.requestUpdate(appContext)
    }
    suspend fun deleteAccount(account: AccountEntity) {
        db.withTransaction {
            val txCount = db.transactionDao().countForAccount(account.id)
            if (txCount > 0) {
                // Archive instead of leaving orphaned transactions
                db.accountDao().update(account.copy(isArchived = true))
            } else {
                db.accountDao().delete(account)
            }
        }
        XpendWidgetProvider.requestUpdate(appContext)
    }

    suspend fun saveCategory(category: CategoryEntity): Long = db.categoryDao().insert(category)
    suspend fun deleteCategoryAndReassign(category: CategoryEntity, fallbackCategoryId: Long?) {
        db.withTransaction {
            db.transactionDao().reassignCategory(category.id, fallbackCategoryId)
            db.categoryDao().delete(category)
        }
    }

    suspend fun saveBudget(budget: BudgetEntity): Long = db.budgetDao().insert(budget)
    suspend fun deleteBudget(budget: BudgetEntity) = db.budgetDao().delete(budget)

    suspend fun saveMerchantRule(rule: MerchantRuleEntity): Long = db.merchantRuleDao().insert(rule)
    suspend fun deleteMerchantRule(rule: MerchantRuleEntity) = db.merchantRuleDao().delete(rule)

    suspend fun savePerson(person: PersonEntity): Long = db.personDao().insert(person)
    suspend fun deletePerson(person: PersonEntity) {
        db.withTransaction {
            db.splitRecordDao().deleteForPerson(person.id)
            db.personDao().delete(person)
        }
    }

    suspend fun saveSplitRecord(record: SplitRecordEntity): Long = db.splitRecordDao().insert(record)
    suspend fun deleteSplitRecord(record: SplitRecordEntity) {
        if (record.isDeleted) return
        db.splitRecordDao().update(record.copy(isDeleted = true, deletedAt = System.currentTimeMillis()))
    }
    suspend fun restoreSplitRecord(record: SplitRecordEntity) {
        if (!record.isDeleted) return
        db.splitRecordDao().update(record.copy(isDeleted = false, deletedAt = null))
    }
    suspend fun permanentlyDeleteSplitRecord(record: SplitRecordEntity) = db.splitRecordDao().delete(record)

    suspend fun saveRecurringRule(rule: RecurringRuleEntity): Long = db.recurringRuleDao().insert(rule)
    suspend fun deleteRecurringRule(rule: RecurringRuleEntity) = db.recurringRuleDao().delete(rule)

    suspend fun saveSubscription(sub: SubscriptionEntity): Long = db.subscriptionDao().insert(sub)
    suspend fun deleteSubscription(sub: SubscriptionEntity) = db.subscriptionDao().delete(sub)

    suspend fun saveGoal(goal: SavingsGoalEntity): Long = db.savingsGoalDao().insert(goal)
    suspend fun deleteGoal(goal: SavingsGoalEntity) = db.savingsGoalDao().delete(goal)

    suspend fun saveTag(tag: TagEntity): Long = db.tagDao().insert(tag)
    suspend fun deleteTag(tag: TagEntity) = db.tagDao().delete(tag)

    suspend fun getAllTransactionsInRange(startMillis: Long, endMillis: Long): List<TransactionEntity> =
        db.transactionDao().getInRange(startMillis, endMillis)

    suspend fun getAllAccounts(): List<AccountEntity> = db.accountDao().getAll()
    suspend fun getAllCategories(): List<CategoryEntity> = db.categoryDao().getAll()
    suspend fun getAllBudgets(): List<BudgetEntity> = db.budgetDao().getAll()
    suspend fun getAllMerchantRules(): List<MerchantRuleEntity> = db.merchantRuleDao().getAll()
}
