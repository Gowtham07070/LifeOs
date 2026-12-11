package com.lifeos.app
import androidx.room.withTransaction
import com.lifeos.core.Money
import com.lifeos.core.BillSchedule
import com.lifeos.core.PaymentCandidate
import com.lifeos.core.PaymentDirection
import com.lifeos.core.EntryKind
import com.lifeos.core.LedgerTotals
import com.lifeos.core.PlanningMath
import java.util.UUID
class LifeRepository(private val db: LifeDatabase) {
    private val dao = db.dao()
    val expenses = dao.expenses(); val tasks = dao.tasks(); val pending = dao.pending()
    val accounts = dao.accounts(); val transfers = dao.transfers()
    val goals=dao.goals(); val savingsMovements=dao.savingsMovements(); val budgets=dao.budgets()
    val bills=dao.bills(); val billPayments=dao.billPayments(); val detectedPayments=dao.detectedPayments()
    private fun id() = UUID.randomUUID().toString()
    suspend fun saveEntry(existing: Expense?, title: String, rupees: String, kind: EntryKind, category: String, accountId: String? = existing?.accountId) {
        require(title.isNotBlank() && title.length <= 200 && category.isNotBlank() && category.length <= 80)
        val amount = Money.parseRupees(rupees).also { require(it <= LedgerTotals.MAX_ENTRY) }
        val now = System.currentTimeMillis()
        db.withTransaction {
            if (accountId != null) require(dao.account(accountId) != null)
            if (existing == null) {
                val row = Expense(id(),title.trim(),amount,now,kind.name,category.trim(),accountId=accountId)
                dao.insertExpense(row)
                dao.enqueue(Outbox(id(),row.id,"PRIVATE_LEDGER","CREATE",now))
            } else {
                check(dao.updateExpense(existing.id,existing.revision,title.trim(),amount,kind.name,category.trim(),accountId) == 1)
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
    suspend fun addAccount(name: String, type: String, opening: String) {
        require(name.isNotBlank() && name.length <= 80 && type in setOf("Bank","Cash","Wallet"))
        val openingPaise = if (opening.isBlank()) 0L else java.math.BigDecimal(opening.trim()).setScale(2,java.math.RoundingMode.UNNECESSARY).movePointRight(2).longValueExact()
        require(openingPaise in -LedgerTotals.MAX_ENTRY..LedgerTotals.MAX_ENTRY)
        val row=Account(id(),name.trim(),type,openingPaise)
        db.withTransaction {
            dao.insertAccount(row)
            dao.enqueue(Outbox(id(),row.id,"PRIVATE_ACCOUNT","CREATE",System.currentTimeMillis()))
        }
    }
    suspend fun addTransfer(from: String, to: String, rupees: String) {
        require(from != to)
        val amount=Money.parseRupees(rupees).also{require(it <= LedgerTotals.MAX_ENTRY)}
        val row=Transfer(id(),from,to,amount,System.currentTimeMillis())
        db.withTransaction {
            require(dao.account(from)!=null && dao.account(to)!=null)
            dao.insertTransfer(row)
            dao.enqueue(Outbox(id(),row.id,"PRIVATE_TRANSFER","CREATE",row.createdAt))
        }
    }
    suspend fun removeTransfer(row: Transfer) {
        db.withTransaction {
            check(dao.deleteTransfer(row.id)==1)
            dao.enqueue(Outbox(id(),row.id,"PRIVATE_TRANSFER","DELETE",System.currentTimeMillis(),1))
        }
    }
    suspend fun addGoal(name: String, rupees: String) {
        require(name.isNotBlank() && name.length <= 100)
        val target=Money.parseRupees(rupees).also{require(it <= LedgerTotals.MAX_ENTRY)}
        val row=SavingsGoal(id(),name.trim(),target,System.currentTimeMillis())
        db.withTransaction { dao.insertGoal(row); dao.enqueue(Outbox(id(),row.id,"PRIVATE_GOAL","CREATE",row.createdAt)) }
    }
    suspend fun allocateSavings(goalId: String, rupees: String, withdraw: Boolean) {
        val amount=Money.parseRupees(rupees).also{require(it <= LedgerTotals.MAX_ENTRY)}
        val delta=if(withdraw) -amount else amount
        val row=SavingsMovement(id(),goalId,delta,System.currentTimeMillis())
        db.withTransaction {
            require(dao.goal(goalId)!=null)
            PlanningMath.applySavings(dao.saved(goalId),delta)
            dao.insertSavingsMovement(row)
            dao.enqueue(Outbox(id(),row.id,"PRIVATE_SAVINGS_MOVEMENT","CREATE",row.createdAt))
        }
    }
    suspend fun setBudget(month: String, category: String, rupees: String) {
        require(java.time.YearMonth.parse(month).toString()==month && category in PlanningMath.expenseCategories)
        val limit=Money.parseRupees(rupees).also{require(it <= LedgerTotals.MAX_ENTRY)}
        val key=month+"|"+category
        db.withTransaction {
            val previous=dao.budget(key)
            val row=MonthlyBudget(key,month,category,limit,(previous?.revision ?: -1L)+1)
            dao.upsertBudget(row)
            dao.enqueue(Outbox(id(),key,"PRIVATE_BUDGET",if(previous==null)"CREATE" else "UPDATE",System.currentTimeMillis(),row.revision))
        }
    }
    suspend fun addBill(title:String,kind:String,rupees:String,firstDue:String,interval:Int,installments:Int?) {
        require(title.isNotBlank() && title.length<=100 && kind in setOf("Subscription","EMI"))
        require(interval in setOf(1,3,12) && ((kind=="EMI" && installments!=null && installments in 1..600 && interval==1) || (kind=="Subscription" && installments==null)))
        val date=java.time.LocalDate.parse(firstDue)
        require(date.year in 1900..2200)
        val amount=Money.parseRupees(rupees).also{require(it<=LedgerTotals.MAX_ENTRY)}
        val row=Bill(id(),title.trim(),kind,amount,date.toString(),interval,installments)
        db.withTransaction{dao.insertBill(row);dao.enqueue(Outbox(id(),row.id,"PRIVATE_BILL","CREATE",System.currentTimeMillis()))}
    }
    suspend fun markBillPaid(id:String,expected:Int) {
        db.withTransaction{
            val bill=dao.bill(id)?:error("Bill missing")
            require(bill.active && bill.paidCount==expected)
            val due=BillSchedule.due(bill.firstDue,bill.intervalMonths,expected)
            val row=BillPayment(bill.id+":"+expected,bill.id,expected,due,bill.amountPaise,System.currentTimeMillis())
            val active=bill.installments==null || expected+1<bill.installments
            check(dao.advanceBill(id,expected,active)==1)
            dao.insertBillPayment(row)
            dao.enqueue(Outbox(this.id(),row.id,"PRIVATE_BILL_PAYMENT","CREATE",row.paidAt))
            dao.enqueue(Outbox(this.id(),id,"PRIVATE_BILL","UPDATE",row.paidAt,expected.toLong()+1))
        }
    }
    suspend fun stopBill(id:String) {
        db.withTransaction{
            check(dao.stopBill(id)==1)
            dao.enqueue(Outbox(this.id(),id,"PRIVATE_BILL","STOP",System.currentTimeMillis()))
        }
    }
    suspend fun capturePayment(eventId:String,source:String,candidate:PaymentCandidate,at:Long) {
        require(candidate.amountPaise in 1..LedgerTotals.MAX_ENTRY)
        db.withTransaction{
            val ref=candidate.reference
            val existing=if(ref==null)emptyList() else dao.matchingPayments(ref,candidate.direction.name)
            if(existing.any{it.amountPaise==candidate.amountPaise})return@withTransaction
            val status=if(existing.isNotEmpty())"CONFLICT" else "PENDING"
            dao.insertDetected(DetectedPayment(eventId,source,candidate.direction.name,candidate.amountPaise,ref,at,status))
        }
    }
    suspend fun resolvePayment(id:String,title:String,category:String,accountId:String?,record:Boolean) {
        db.withTransaction{
            val row=dao.detected(id)?:error("Payment missing")
            require(row.status=="PENDING")
            if(!record){check(dao.resolveDetected(id,"DISMISSED",null)==1);return@withTransaction}
            require(row.direction in setOf(PaymentDirection.DEBIT.name,PaymentDirection.CREDIT.name))
            require(title.isNotBlank() && title.length<=200 && category.isNotBlank() && category.length<=80)
            if(accountId!=null) require(dao.account(accountId)!=null)
            val kind=if(row.direction=="DEBIT")EntryKind.EXPENSE else EntryKind.INCOME
            val entry=Expense(this.id(),title.trim(),row.amountPaise,row.detectedAt,kind.name,category.trim(),accountId=accountId)
            dao.insertExpense(entry)
            check(dao.resolveDetected(id,"RECORDED",entry.id)==1)
            dao.enqueue(Outbox(this.id(),entry.id,"PRIVATE_LEDGER","CREATE",System.currentTimeMillis()))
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
