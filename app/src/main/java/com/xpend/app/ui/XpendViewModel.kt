package com.xpend.app.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.xpend.app.XpendApplication
import com.xpend.app.data.db.*
import com.xpend.app.data.prefs.XpendSettings
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class XpendViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application as XpendApplication
    val repo = app.repository
    val prefs = app.preferences
    val database = app.database

    val settings: StateFlow<XpendSettings> = prefs.settings
    val accounts = repo.accounts.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val categories = repo.categories.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val transactions = repo.transactions.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val starredTransactions = repo.starredTransactions.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val trashTransactions = repo.trashTransactions.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val needsReview = repo.needsReviewTransactions.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val needsReviewCount = repo.needsReviewCount.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)
    val budgets = repo.budgets.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val merchantRules = repo.merchantRules.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val people = repo.people.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val splitRecords = repo.splitRecords.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val trashSplitRecords = repo.trashSplitRecords.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val recurringRules = repo.recurringRules.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val subscriptions = repo.subscriptions.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val savingsGoals = repo.savingsGoals.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    fun completeOnboarding() {
        prefs.update { it.copy(onboardingDone = true) }
    }

    fun updateSettings(transform: (XpendSettings) -> XpendSettings) {
        prefs.update(transform)
    }

    fun addTransaction(tx: TransactionEntity) = viewModelScope.launch { repo.addTransaction(tx) }
    fun updateTransaction(oldTx: TransactionEntity, newTx: TransactionEntity) = viewModelScope.launch {
        repo.updateTransaction(oldTx, newTx)
    }
    fun toggleStar(tx: TransactionEntity) = viewModelScope.launch { repo.toggleStar(tx) }
    fun deleteTransaction(tx: TransactionEntity) = viewModelScope.launch { repo.deleteTransaction(tx) }
    fun restoreTransaction(tx: TransactionEntity) = viewModelScope.launch { repo.restoreTransaction(tx) }
    fun permanentlyDeleteTransaction(tx: TransactionEntity) = viewModelScope.launch { repo.permanentlyDeleteTransaction(tx) }
    fun confirmTransaction(tx: TransactionEntity, categoryId: Long? = tx.categoryId) = viewModelScope.launch {
        repo.updateTransaction(tx, tx.copy(categoryId = categoryId, needsReview = false))
    }

    fun saveAccount(account: AccountEntity) = viewModelScope.launch { repo.saveAccount(account) }
    fun deleteAccount(account: AccountEntity) = viewModelScope.launch { repo.deleteAccount(account) }

    fun saveCategory(category: CategoryEntity) = viewModelScope.launch { repo.saveCategory(category) }
    fun deleteCategory(category: CategoryEntity, fallbackId: Long?) = viewModelScope.launch {
        repo.deleteCategoryAndReassign(category, fallbackId)
    }

    fun saveBudget(budget: BudgetEntity) = viewModelScope.launch { repo.saveBudget(budget) }
    fun deleteBudget(budget: BudgetEntity) = viewModelScope.launch { repo.deleteBudget(budget) }

    fun saveMerchantRule(rule: MerchantRuleEntity) = viewModelScope.launch { repo.saveMerchantRule(rule) }
    fun deleteMerchantRule(rule: MerchantRuleEntity) = viewModelScope.launch { repo.deleteMerchantRule(rule) }

    fun savePerson(person: PersonEntity) = viewModelScope.launch { repo.savePerson(person) }
    fun deletePerson(person: PersonEntity) = viewModelScope.launch { repo.deletePerson(person) }

    fun saveSplitRecord(record: SplitRecordEntity) = viewModelScope.launch { repo.saveSplitRecord(record) }
    fun deleteSplitRecord(record: SplitRecordEntity) = viewModelScope.launch { repo.deleteSplitRecord(record) }
    fun restoreSplitRecord(record: SplitRecordEntity) = viewModelScope.launch { repo.restoreSplitRecord(record) }
    fun permanentlyDeleteSplitRecord(record: SplitRecordEntity) = viewModelScope.launch { repo.permanentlyDeleteSplitRecord(record) }

    fun saveRecurringRule(rule: RecurringRuleEntity) = viewModelScope.launch { repo.saveRecurringRule(rule) }
    fun deleteRecurringRule(rule: RecurringRuleEntity) = viewModelScope.launch { repo.deleteRecurringRule(rule) }

    fun saveSubscription(sub: SubscriptionEntity) = viewModelScope.launch { repo.saveSubscription(sub) }
    fun deleteSubscription(sub: SubscriptionEntity) = viewModelScope.launch { repo.deleteSubscription(sub) }

    fun saveGoal(goal: SavingsGoalEntity) = viewModelScope.launch { repo.saveGoal(goal) }
    fun deleteGoal(goal: SavingsGoalEntity) = viewModelScope.launch { repo.deleteGoal(goal) }
}
