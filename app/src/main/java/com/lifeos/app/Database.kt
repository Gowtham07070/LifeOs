package com.lifeos.app
import androidx.room.*
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "expenses")
data class Expense(@PrimaryKey val id: String, val title: String, val amountPaise: Long, val createdAt: Long,
    @ColumnInfo(defaultValue = "'EXPENSE'") val kind: String = "EXPENSE",
    @ColumnInfo(defaultValue = "'Other'") val category: String = "Other",
    @ColumnInfo(defaultValue = "0") val revision: Long = 0)
@Entity(tableName = "tasks")
data class Task(@PrimaryKey val id: String, val title: String, val done: Boolean = false, val revision: Long = 0)
@Entity(tableName = "outbox")
data class Outbox(@PrimaryKey val id: String, val entityId: String, val entityType: String, val operation: String, val createdAt: Long, val revision: Long = 0)
@Dao
interface LifeDao {
    @Query("SELECT * FROM expenses ORDER BY createdAt DESC") fun expenses(): Flow<List<Expense>>
    @Query("SELECT * FROM tasks ORDER BY rowid DESC") fun tasks(): Flow<List<Task>>
    @Query("SELECT COUNT(*) FROM outbox") fun pending(): Flow<Int>
    @Insert suspend fun insertExpense(expense: Expense)
    @Query("UPDATE expenses SET title=:title, amountPaise=:amount, kind=:kind, category=:category, revision=revision+1 WHERE id=:id AND revision=:revision")
    suspend fun updateExpense(id: String, revision: Long, title: String, amount: Long, kind: String, category: String): Int
    @Query("DELETE FROM expenses WHERE id=:id AND revision=:revision") suspend fun deleteExpense(id: String, revision: Long): Int
    @Insert suspend fun insertTask(task: Task)
    @Query("UPDATE tasks SET done = :done, revision = revision + 1 WHERE id = :id AND revision = :revision") suspend fun updateTask(id: String, done: Boolean, revision: Long): Int
    @Insert suspend fun enqueue(op: Outbox)
}
@Database(entities = [Expense::class, Task::class, Outbox::class], version = 2, exportSchema = true)
abstract class LifeDatabase : RoomDatabase() { abstract fun dao(): LifeDao }

val MIGRATION_1_2 = object : Migration(1,2) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE expenses ADD COLUMN kind TEXT NOT NULL DEFAULT 'EXPENSE'")
        db.execSQL("ALTER TABLE expenses ADD COLUMN category TEXT NOT NULL DEFAULT 'Other'")
        db.execSQL("ALTER TABLE expenses ADD COLUMN revision INTEGER NOT NULL DEFAULT 0")
    }
}
