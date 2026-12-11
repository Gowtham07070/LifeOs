package com.lifeos.app
import androidx.room.withTransaction
import com.lifeos.core.Money
import java.util.UUID
class LifeRepository(private val db: LifeDatabase) {
    private val dao = db.dao()
    val expenses = dao.expenses(); val tasks = dao.tasks(); val pending = dao.pending()
    private fun id() = UUID.randomUUID().toString()
    suspend fun addExpense(title: String, rupees: String) {
        require(title.isNotBlank() && title.length <= 200)
        val row = Expense(id(),title.trim(),Money.parseRupees(rupees),System.currentTimeMillis())
        db.withTransaction { dao.insertExpense(row); dao.enqueue(Outbox(id(),row.id,"PRIVATE_EXPENSE","CREATE",row.createdAt)) }
    }
    suspend fun addTask(title: String) {
        require(title.isNotBlank() && title.length <= 200)
        val row = Task(id(),title.trim())
        db.withTransaction { dao.insertTask(row); dao.enqueue(Outbox(id(),row.id,"PRIVATE_TASK","CREATE",System.currentTimeMillis())) }
    }
    suspend fun setTask(task: Task, done: Boolean) {
        db.withTransaction {
            check(dao.updateTask(task.id,done,task.revision) == 1) { "Task changed; retry" }
            dao.enqueue(Outbox(id(),task.id,"PRIVATE_TASK","UPDATE",System.currentTimeMillis(),task.revision+1))
        }
    }
}
