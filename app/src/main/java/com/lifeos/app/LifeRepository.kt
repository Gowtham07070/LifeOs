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
import kotlinx.coroutines.flow.map
internal val awaitingReviewStatuses=setOf("PENDING","CONFLICT")
class LifeRepository(private val db: LifeDatabase) {
    private val dao = db.dao()
    val company = CompanyRepository(db)
    val backup = VaultBackup(db)
    val habits = HabitRepository(db)
    val expenses = dao.expenses(); val tasks = dao.tasks(); val pending = dao.pending()
    val accounts = dao.accounts(); val transfers = dao.transfers()
    val goals=dao.goals(); val savingsMovements=dao.savingsMovements(); val budgets=dao.budgets()
    val bills=dao.bills(); val billPayments=dao.billPayments(); val detectedPayments=dao.detectedPayments()
    /** Detected payments that are not in the ledger yet because they still wait for Approve or Reject. */
    val paymentsAwaitingReview=detectedPayments.map{rows->rows.count{it.status in awaitingReviewStatuses}}
    val projects=dao.projects();val subtasks=dao.subtasks()
    val focusSessions=dao.focusSessions()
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
    /** Adds a detected payment to the review inbox. Returns true only when a new inbox row was written. */
    suspend fun capturePayment(eventId:String,source:String,candidate:PaymentCandidate,at:Long):Boolean {
        require(candidate.amountPaise in 1..LedgerTotals.MAX_ENTRY)
        return db.withTransaction{
            val ref=candidate.reference?.takeIf{it.matches(Regex("[0-9]{12}"))}
            if(source !in paymentSources.values || candidate.direction==PaymentDirection.REFUND)return@withTransaction false
            val existing=if(ref==null)emptyList() else dao.paymentsWithReference(ref)
            if(existing.any{it.amountPaise==candidate.amountPaise&&it.direction==candidate.direction.name})return@withTransaction false
            // A row the user already dismissed no longer competes for this reference.
            val competing=existing.filter{it.status!="DISMISSED"}
            val status=if(competing.isNotEmpty())"CONFLICT" else "PENDING"
            if(ref!=null&&competing.isNotEmpty())dao.flagPaymentConflict(ref)
            dao.insertDetected(DetectedPayment(eventId,source,candidate.direction.name,candidate.amountPaise,ref,at,status))!=-1L
        }
    }
    suspend fun resolvePayment(id:String,title:String,category:String,accountId:String?,record:Boolean,evidence:com.lifeos.core.StatementEvidence?=null,manualReference:String?=null) {
        db.withTransaction{
            val row=dao.detected(id)?:error("Payment missing")
            require(row.status=="PENDING")
            if(!record){check(dao.resolveDetected(id,"DISMISSED",null)==1);return@withTransaction}
            require(row.direction in setOf(PaymentDirection.DEBIT.name,PaymentDirection.CREDIT.name))
            val ref=requireNotNull(row.reference?:manualReference?.trim()?.takeIf{it.matches(Regex("[0-9]{12}"))})
            require(evidence!=null&&evidence.reference==ref&&evidence.amountPaise==row.amountPaise&&evidence.direction.name==row.direction)
            require(dao.paymentsWithReference(ref).all{it.id==row.id})
            require(title.isNotBlank() && title.length<=200 && category.isNotBlank() && category.length<=80)
            if(accountId!=null) require(dao.account(accountId)!=null)
            val kind=if(row.direction=="DEBIT")EntryKind.EXPENSE else EntryKind.INCOME
            val entry=Expense(this.id(),title.trim(),row.amountPaise,row.detectedAt,kind.name,category.trim(),accountId=accountId)
            dao.insertExpense(entry)
            check(dao.recordDetectedWithReference(id,entry.id,ref)==1)
            dao.enqueue(Outbox(this.id(),entry.id,"PRIVATE_LEDGER","CREATE",System.currentTimeMillis()))
        }
    }
    suspend fun reviewPayment(id:String,approve:Boolean,note:String=""){
        require(note.trim().length<=200)
        db.withTransaction{
            val row=dao.detected(id)?:error("Payment missing")
            if(!approve){
                require(row.status in setOf("PENDING","CONFLICT"))
                check(dao.rejectPayment(id)==1)
                // Rejecting the wrong half of a conflict leaves one candidate for the reference: it becomes approvable again.
                row.reference?.let{ref->
                    val remaining=dao.paymentsWithReference(ref).filter{it.status!="DISMISSED"}
                    remaining.singleOrNull()?.takeIf{it.status=="CONFLICT"}?.let{check(dao.releasePaymentConflict(it.id)==1)}
                }
                return@withTransaction
            }
            require(row.status=="PENDING")
            require(row.source in paymentSources.values)
            require(row.amountPaise in 1..LedgerTotals.MAX_ENTRY)
            require(row.direction in setOf(PaymentDirection.DEBIT.name,PaymentDirection.CREDIT.name))
            row.reference?.let{ref->require(dao.paymentsWithReference(ref).all{it.id==row.id||it.status=="DISMISSED"})}
            val kind=if(row.direction=="DEBIT")EntryKind.EXPENSE else EntryKind.INCOME
            val title=note.trim().ifBlank{row.source+(if(kind==EntryKind.EXPENSE)" payment" else " receipt")}
            val entry=Expense(this.id(),title,row.amountPaise,row.detectedAt,kind.name,"Other",accountId=null)
            dao.insertExpense(entry)
            check(dao.resolveDetected(id,"MANUAL_APPROVED",entry.id)==1)
            dao.enqueue(Outbox(this.id(),entry.id,"PRIVATE_LEDGER","CREATE",System.currentTimeMillis()))
        }
    }
    suspend fun addProject(title:String){
        require(title.isNotBlank() && title.length<=100)
        val row=TaskProject(id(),title.trim())
        db.withTransaction{dao.insertProject(row);dao.enqueue(Outbox(id(),row.id,"PRIVATE_PROJECT","CREATE",System.currentTimeMillis()))}
    }
    suspend fun saveTask(existing:Task?,title:String,priority:String,due:String?,notes:String,repeat:String,project:String?){
        require(title.isNotBlank() && title.length<=200 && notes.length<=4000)
        require(priority in setOf("LOW","NORMAL","HIGH") && repeat in setOf("NONE","DAILY","WEEKLY","MONTHLY"))
        if(due!=null)require(java.time.LocalDate.parse(due).year in 1900..2200)
        require(repeat=="NONE" || due!=null)
        db.withTransaction{
            if(project!=null)require(dao.project(project)!=null)
            if(existing==null){
                val row=Task(id(),title.trim(),priority=priority,dueDate=due,notes=notes,repeatRule=repeat,projectId=project)
                dao.insertTask(row);dao.enqueue(Outbox(id(),row.id,"PRIVATE_TASK","CREATE",System.currentTimeMillis()))
            }else{
                check(dao.editTask(existing.id,existing.revision,title.trim(),priority,due,notes,repeat,project)==1)
                dao.enqueue(Outbox(id(),existing.id,"PRIVATE_TASK","UPDATE",System.currentTimeMillis(),existing.revision+1))
            }
        }
    }
    suspend fun setTaskStatus(task:Task,status:String){
        require(status in setOf("TODO","DOING","DONE"))
        db.withTransaction{
            val current=dao.task(task.id)?:error("Task missing")
            require(current.revision==task.revision)
            if(current.status==status)return@withTransaction
            check(dao.transitionTask(task.id,task.revision,status,status=="DONE")==1)
            dao.enqueue(Outbox(id(),task.id,"PRIVATE_TASK","UPDATE",System.currentTimeMillis(),task.revision+1))
            if(status=="DONE" && current.status!="DONE" && current.repeatRule!="NONE" && current.dueDate!=null){
                val date=java.time.LocalDate.parse(current.dueDate)
                val next=when(current.repeatRule){"DAILY"->date.plusDays(1);"WEEKLY"->date.plusWeeks(1);else->date.plusMonths(1)}.toString()
                val nextId=UUID.nameUUIDFromBytes((current.id+":"+next).toByteArray()).toString()
                if(dao.task(nextId)==null){
                    val row=current.copy(id=nextId,done=false,status="TODO",revision=0,dueDate=next)
                    dao.insertTask(row);dao.enqueue(Outbox(id(),row.id,"PRIVATE_TASK","CREATE",System.currentTimeMillis()))
                }
            }
        }
    }
    suspend fun removeTask(task:Task){
        db.withTransaction{
            check(dao.deleteTask(task.id,task.revision)==1)
            dao.deleteSubtasks(task.id)
            dao.enqueue(Outbox(id(),task.id,"PRIVATE_TASK","DELETE",System.currentTimeMillis(),task.revision+1))
        }
    }
    suspend fun addSubtask(taskId:String,title:String){
        require(title.isNotBlank() && title.length<=200)
        val row=Subtask(id(),taskId,title.trim())
        db.withTransaction{require(dao.task(taskId)!=null);dao.insertSubtask(row);dao.enqueue(Outbox(id(),row.id,"PRIVATE_SUBTASK","CREATE",System.currentTimeMillis()))}
    }
    suspend fun toggleSubtask(subtaskId:String,done:Boolean){
        db.withTransaction{check(dao.toggleSubtask(subtaskId,done)==1);dao.enqueue(Outbox(id(),subtaskId,"PRIVATE_SUBTASK","UPDATE",System.currentTimeMillis()))}
    }
    suspend fun startFocus(minutes:Int,taskId:String?,now:Long=System.currentTimeMillis()){
        require(minutes in 1..180 && now>=0)
        db.withTransaction{
            val running=dao.runningFocus()
            if(running!=null){
                require(now>=running.endsAt){"A focus session is already running"}
                check(dao.finishFocus(running.id,running.endsAt,"COMPLETED")==1)
            }
            if(taskId!=null)require(dao.task(taskId)!=null)
            dao.insertFocus(FocusSession(id(),taskId,now,Math.addExact(now,minutes*60_000L),null,"RUNNING"))
        }
    }
    suspend fun stopFocus(sessionId:String,now:Long=System.currentTimeMillis()){
        db.withTransaction{
            val row=dao.focus(sessionId)?:error("Missing session")
            require(row.status=="RUNNING")
            val completed=now>=row.endsAt
            check(dao.finishFocus(sessionId,if(completed)row.endsAt else now.coerceAtLeast(row.startedAt),if(completed)"COMPLETED" else "CANCELLED")==1)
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
