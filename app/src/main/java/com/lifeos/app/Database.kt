package com.lifeos.app
import androidx.room.*
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "expenses")
data class Expense(@PrimaryKey val id: String, val title: String, val amountPaise: Long, val createdAt: Long)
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
    @Insert suspend fun insertTask(task: Task)
    @Query("UPDATE tasks SET done = :done, revision = revision + 1 WHERE id = :id AND revision = :revision") suspend fun updateTask(id: String, done: Boolean, revision: Long): Int
    @Insert suspend fun enqueue(op: Outbox)
}
@Database(entities = [Expense::class, Task::class, Outbox::class], version = 1, exportSchema = true)
abstract class LifeDatabase : RoomDatabase() { abstract fun dao(): LifeDao }
