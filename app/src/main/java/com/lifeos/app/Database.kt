package com.lifeos.app
import androidx.room.*
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "expenses")
data class Expense(@PrimaryKey val id: String, val title: String, val amountPaise: Long, val createdAt: Long,
    @ColumnInfo(defaultValue = "'EXPENSE'") val kind: String = "EXPENSE",
    @ColumnInfo(defaultValue = "'Other'") val category: String = "Other",
    @ColumnInfo(defaultValue = "0") val revision: Long = 0, val accountId: String? = null)
@Entity(tableName = "accounts")
data class Account(@PrimaryKey val id: String, val name: String, val type: String, val openingPaise: Long)
@Entity(tableName = "transfers")
data class Transfer(@PrimaryKey val id: String, val fromId: String, val toId: String, val amountPaise: Long, val createdAt: Long)
@Entity(tableName = "savings_goals")
data class SavingsGoal(@PrimaryKey val id: String, val name: String, val targetPaise: Long, val createdAt: Long)
@Entity(tableName = "savings_movements")
data class SavingsMovement(@PrimaryKey val id: String, val goalId: String, val deltaPaise: Long, val createdAt: Long)
@Entity(tableName = "budgets")
data class MonthlyBudget(@PrimaryKey val id: String, val month: String, val category: String, val limitPaise: Long, val revision: Long)
@Entity(tableName = "tasks")
data class Task(@PrimaryKey val id: String, val title: String, val done: Boolean = false, val revision: Long = 0)
@Entity(tableName = "outbox")
data class Outbox(@PrimaryKey val id: String, val entityId: String, val entityType: String, val operation: String, val createdAt: Long, val revision: Long = 0)
@Dao
interface LifeDao {
    @Query("SELECT * FROM expenses ORDER BY createdAt DESC") fun expenses(): Flow<List<Expense>>
    @Query("SELECT * FROM tasks ORDER BY rowid DESC") fun tasks(): Flow<List<Task>>
    @Query("SELECT COUNT(*) FROM outbox") fun pending(): Flow<Int>
    @Query("SELECT * FROM accounts ORDER BY name, id") fun accounts(): Flow<List<Account>>
    @Query("SELECT * FROM transfers ORDER BY createdAt DESC, id DESC") fun transfers(): Flow<List<Transfer>>
    @Query("SELECT * FROM accounts WHERE id=:id") suspend fun account(id: String): Account?
    @Insert suspend fun insertAccount(account: Account)
    @Insert suspend fun insertTransfer(transfer: Transfer)
    @Query("DELETE FROM transfers WHERE id=:id") suspend fun deleteTransfer(id: String): Int
    @Query("SELECT * FROM savings_goals ORDER BY createdAt DESC, id") fun goals(): Flow<List<SavingsGoal>>
    @Query("SELECT * FROM savings_movements ORDER BY createdAt DESC, id") fun savingsMovements(): Flow<List<SavingsMovement>>
    @Query("SELECT * FROM savings_goals WHERE id=:id") suspend fun goal(id: String): SavingsGoal?
    @Query("SELECT COALESCE(SUM(deltaPaise),0) FROM savings_movements WHERE goalId=:id") suspend fun saved(id: String): Long
    @Insert suspend fun insertGoal(goal: SavingsGoal)
    @Insert suspend fun insertSavingsMovement(movement: SavingsMovement)
    @Query("SELECT * FROM budgets ORDER BY month DESC, category") fun budgets(): Flow<List<MonthlyBudget>>
    @Query("SELECT * FROM budgets WHERE id=:id") suspend fun budget(id: String): MonthlyBudget?
    @Upsert suspend fun upsertBudget(budget: MonthlyBudget)
    @Insert suspend fun insertExpense(expense: Expense)
    @Query("UPDATE expenses SET title=:title, amountPaise=:amount, kind=:kind, category=:category, accountId=:accountId, revision=revision+1 WHERE id=:id AND revision=:revision")
    suspend fun updateExpense(id: String, revision: Long, title: String, amount: Long, kind: String, category: String, accountId: String?): Int
    @Query("DELETE FROM expenses WHERE id=:id AND revision=:revision") suspend fun deleteExpense(id: String, revision: Long): Int
    @Insert suspend fun insertTask(task: Task)
    @Query("UPDATE tasks SET done = :done, revision = revision + 1 WHERE id = :id AND revision = :revision") suspend fun updateTask(id: String, done: Boolean, revision: Long): Int
    @Insert suspend fun enqueue(op: Outbox)
}
@Database(entities = [Expense::class, Task::class, Outbox::class, Account::class, Transfer::class, SavingsGoal::class, SavingsMovement::class, MonthlyBudget::class], version = 4, exportSchema = true)
abstract class LifeDatabase : RoomDatabase() { abstract fun dao(): LifeDao }

val MIGRATION_1_2 = object : Migration(1,2) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE expenses ADD COLUMN kind TEXT NOT NULL DEFAULT 'EXPENSE'")
        db.execSQL("ALTER TABLE expenses ADD COLUMN category TEXT NOT NULL DEFAULT 'Other'")
        db.execSQL("ALTER TABLE expenses ADD COLUMN revision INTEGER NOT NULL DEFAULT 0")
    }
}

val MIGRATION_2_3 = object : Migration(2,3) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE expenses ADD COLUMN accountId TEXT")
        db.execSQL("CREATE TABLE IF NOT EXISTS accounts (id TEXT NOT NULL PRIMARY KEY, name TEXT NOT NULL, type TEXT NOT NULL, openingPaise INTEGER NOT NULL)")
        db.execSQL("CREATE TABLE IF NOT EXISTS transfers (id TEXT NOT NULL PRIMARY KEY, fromId TEXT NOT NULL, toId TEXT NOT NULL, amountPaise INTEGER NOT NULL, createdAt INTEGER NOT NULL)")
    }
}

val MIGRATION_3_4 = object : Migration(3,4) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("CREATE TABLE IF NOT EXISTS savings_goals (id TEXT NOT NULL PRIMARY KEY, name TEXT NOT NULL, targetPaise INTEGER NOT NULL, createdAt INTEGER NOT NULL)")
        db.execSQL("CREATE TABLE IF NOT EXISTS savings_movements (id TEXT NOT NULL PRIMARY KEY, goalId TEXT NOT NULL, deltaPaise INTEGER NOT NULL, createdAt INTEGER NOT NULL)")
        db.execSQL("CREATE TABLE IF NOT EXISTS budgets (id TEXT NOT NULL PRIMARY KEY, month TEXT NOT NULL, category TEXT NOT NULL, limitPaise INTEGER NOT NULL, revision INTEGER NOT NULL)")
    }
}
