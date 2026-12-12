package com.xpend.app.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverter
import androidx.room.TypeConverters
import androidx.room.migration.Migration
import androidx.room.withTransaction
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.sync.withLock

class XpendTypeConverters {
    @TypeConverter fun fromAccountType(v: AccountType): String = v.name
    @TypeConverter fun toAccountType(v: String): AccountType = AccountType.valueOf(v)

    @TypeConverter fun fromCategoryKind(v: CategoryKind): String = v.name
    @TypeConverter fun toCategoryKind(v: String): CategoryKind = CategoryKind.valueOf(v)

    @TypeConverter fun fromTransactionType(v: TransactionType): String = v.name
    @TypeConverter fun toTransactionType(v: String): TransactionType = TransactionType.valueOf(v)

    @TypeConverter fun fromTransactionSource(v: TransactionSource): String = v.name
    @TypeConverter fun toTransactionSource(v: String): TransactionSource = TransactionSource.valueOf(v)

    @TypeConverter fun fromBudgetPeriod(v: BudgetPeriod): String = v.name
    @TypeConverter fun toBudgetPeriod(v: String): BudgetPeriod = BudgetPeriod.valueOf(v)

    @TypeConverter fun fromSplitDirection(v: SplitDirection): String = v.name
    @TypeConverter fun toSplitDirection(v: String): SplitDirection = SplitDirection.valueOf(v)

    @TypeConverter fun fromRecurrenceFrequency(v: RecurrenceFrequency): String = v.name
    @TypeConverter fun toRecurrenceFrequency(v: String): RecurrenceFrequency = RecurrenceFrequency.valueOf(v)
}

@Database(
    entities = [
        AccountEntity::class,
        CategoryEntity::class,
        TransactionEntity::class,
        BudgetEntity::class,
        MerchantRuleEntity::class,
        PersonEntity::class,
        SplitRecordEntity::class,
        RecurringRuleEntity::class,
        SubscriptionEntity::class,
        SavingsGoalEntity::class,
        TagEntity::class
    ],
    version = 4,
    exportSchema = false
)
@TypeConverters(XpendTypeConverters::class)
abstract class XpendDatabase : RoomDatabase() {
    abstract fun accountDao(): AccountDao
    abstract fun categoryDao(): CategoryDao
    abstract fun transactionDao(): TransactionDao
    abstract fun budgetDao(): BudgetDao
    abstract fun merchantRuleDao(): MerchantRuleDao
    abstract fun personDao(): PersonDao
    abstract fun splitRecordDao(): SplitRecordDao
    abstract fun recurringRuleDao(): RecurringRuleDao
    abstract fun subscriptionDao(): SubscriptionDao
    abstract fun savingsGoalDao(): SavingsGoalDao
    abstract fun tagDao(): TagDao

    companion object {
        @Volatile
        private var INSTANCE: XpendDatabase? = null

        fun getInstance(context: Context): XpendDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: buildDatabase(context.applicationContext).also { INSTANCE = it }
            }
        }

        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE transactions ADD COLUMN secondaryCategoryId INTEGER")
                db.execSQL("ALTER TABLE transactions ADD COLUMN isDeleted INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE transactions ADD COLUMN deletedAt INTEGER")
            }
        }

        private val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE transactions ADD COLUMN isStarred INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE split_records ADD COLUMN isDeleted INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE split_records ADD COLUMN deletedAt INTEGER")
            }
        }

        private val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE accounts ADD COLUMN debitCardLast4 TEXT NOT NULL DEFAULT ''")
            }
        }

        private fun buildDatabase(context: Context): XpendDatabase {
            return Room.databaseBuilder(context, XpendDatabase::class.java, "xpend_ledger.db")
                .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4)
                .build()
        }

        private val seedLock = kotlinx.coroutines.sync.Mutex()

        suspend fun seedDefaults(db: XpendDatabase) {
            seedLock.lock()
            try {
                db.withTransaction {
                    // Deduplicate any previously double-seeded categories by name
                    val existingCats = db.categoryDao().getAll()
                    if (existingCats.isEmpty()) {
                        db.categoryDao().insertAll(defaultCategories())
                    } else {
                        val seen = mutableMapOf<String, Long>()
                        for (cat in existingCats) {
                            val key = cat.name.trim().lowercase()
                            val keepId = seen[key]
                            if (keepId == null) {
                                seen[key] = cat.id
                            } else {
                                db.transactionDao().reassignCategory(cat.id, keepId)
                                db.categoryDao().delete(cat)
                            }
                        }
                    }

                    // Deduplicate any previously double-seeded default accounts
                    val existingAccs = db.accountDao().getAll()
                    if (existingAccs.isEmpty()) {
                        db.accountDao().insert(
                            AccountEntity(
                                name = "Primary Bank",
                                type = AccountType.SAVINGS,
                                last4Digits = "",
                                balancePaise = 0L,
                                colorHex = 0xFF8B5CF6
                            )
                        )
                        db.accountDao().insert(
                            AccountEntity(
                                name = "Cash Wallet",
                                type = AccountType.CASH,
                                last4Digits = "",
                                balancePaise = 0L,
                                colorHex = 0xFF10B981
                            )
                        )
                    } else {
                        val seenAcc = mutableSetOf<String>()
                        val txCount = db.transactionDao().getInRange(0L, Long.MAX_VALUE).size
                        if (txCount == 0) {
                            for (acc in existingAccs) {
                                val key = "${acc.name.trim().lowercase()}_${acc.type.name}"
                                if (!seenAcc.add(key) && acc.balancePaise == 0L) {
                                    db.accountDao().delete(acc)
                                }
                            }
                        }
                    }
                }
            } finally {
                seedLock.unlock()
            }
        }

        fun defaultCategories(): List<CategoryEntity> = listOf(
            CategoryEntity(name = "Food & Dining", iconKey = "restaurant", colorHex = 0xFF22D3EE, kind = CategoryKind.EXPENSE, isDefault = true, sortOrder = 1),
            CategoryEntity(name = "Groceries", iconKey = "shopping_cart", colorHex = 0xFFA855F7, kind = CategoryKind.EXPENSE, isDefault = true, sortOrder = 2),
            CategoryEntity(name = "Shopping", iconKey = "shopping_bag", colorHex = 0xFF10B981, kind = CategoryKind.EXPENSE, isDefault = true, sortOrder = 3),
            CategoryEntity(name = "Fuel", iconKey = "local_gas_station", colorHex = 0xFFF97316, kind = CategoryKind.EXPENSE, isDefault = true, sortOrder = 4),
            CategoryEntity(name = "Transport", iconKey = "directions_car", colorHex = 0xFF3B82F6, kind = CategoryKind.EXPENSE, isDefault = true, sortOrder = 5),
            CategoryEntity(name = "Bills & Utilities", iconKey = "receipt_long", colorHex = 0xFFEAB308, kind = CategoryKind.EXPENSE, isDefault = true, sortOrder = 6),
            CategoryEntity(name = "Entertainment", iconKey = "movie", colorHex = 0xFFEC4899, kind = CategoryKind.EXPENSE, isDefault = true, sortOrder = 7),
            CategoryEntity(name = "Health", iconKey = "medical_services", colorHex = 0xFFEF4444, kind = CategoryKind.EXPENSE, isDefault = true, sortOrder = 8),
            CategoryEntity(name = "Subscriptions", iconKey = "autorenew", colorHex = 0xFF6366F1, kind = CategoryKind.EXPENSE, isDefault = true, sortOrder = 9),
            CategoryEntity(name = "Rent & Housing", iconKey = "home", colorHex = 0xFF14B8A6, kind = CategoryKind.EXPENSE, isDefault = true, sortOrder = 10),
            CategoryEntity(name = "Salary", iconKey = "payments", colorHex = 0xFF22C55E, kind = CategoryKind.INCOME, isDefault = true, sortOrder = 11),
            CategoryEntity(name = "Refund & Cashback", iconKey = "replay", colorHex = 0xFF06B6D4, kind = CategoryKind.BOTH, isDefault = true, sortOrder = 12),
            CategoryEntity(name = "Split & Settlements", iconKey = "group", colorHex = 0xFFF43F5E, kind = CategoryKind.BOTH, isDefault = true, sortOrder = 13),
            CategoryEntity(name = "Other", iconKey = "category", colorHex = 0xFF9CA3AF, kind = CategoryKind.BOTH, isDefault = true, sortOrder = 14)
        )
    }
}
