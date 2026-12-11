package com.lifeos.app
import androidx.room.withTransaction
import com.lifeos.core.Money
import com.lifeos.core.EntryKind
import com.lifeos.core.LedgerTotals
import java.util.UUID
class LifeRepository(private val db: LifeDatabase) {
    private val dao = db.dao()
    val expenses = dao.expenses(); val tasks = dao.tasks(); val pending = dao.pending()
    private fun id() = UUID.randomUUID().toString()
    suspend fun saveEntry(existing: Expense?, title: String, rupees: String, kind: EntryKind, category: String) {
        require(title.isNotBlank() && title.length <= 200 && category.isNotBlank() && category.length <= 80)
        val amount = Money.parseRupees(rupees).also { require(it <= LedgerTotals.MAX_ENTRY) }
        val now = System.currentTimeMillis()
        db.withTransaction {
            if (existing == null) {
                val row = Expense(id(),title.trim(),amount,now,kind.name,category.trim())
                dao.insertExpense(row)
                dao.enqueue(Outbox(id(),row.id,"PRIVATE_LEDGER","CREATE",now))
            } else {
                check(dao.updateExpense(existing.id,existing.revision,title.trim(),amount,kind.name,category.trim()) == 1)
                dao.enqueue(Outbox(id(),existing.id,"PRIVATE_LEDGER","UPDATE",now,existing.revision+1))
            }
        }
    }
    suspend fun removeEntry(entry: Expense) {
        db.withTransaction {
            check(dao.deleteExpense(entry.id,entry.revision) == 1)
            dao.enqueue(Outbox(id(),entry.id,"PRIVATE_LEDGER","DELETE",System.currentTimeMillis(),entry.revision+1))
        }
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
