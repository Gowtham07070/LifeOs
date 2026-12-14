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
@Entity(tableName = "bills")
data class Bill(@PrimaryKey val id: String, val title: String, val kind: String, val amountPaise: Long, val firstDue: String, val intervalMonths: Int, val installments: Int?, val paidCount: Int = 0, val active: Boolean = true)
@Entity(tableName = "bill_payments")
data class BillPayment(@PrimaryKey val id: String, val billId: String, val installment: Int, val dueDate: String, val amountPaise: Long, val paidAt: Long)
@Entity(tableName = "payment_inbox", indices=[Index(value=["reference","direction"])])
data class DetectedPayment(@PrimaryKey val id: String, val source: String, val direction: String, val amountPaise: Long, val reference: String?, val detectedAt: Long, val status: String = "PENDING", val ledgerId: String? = null)
@Entity(tableName = "tasks")
data class Task(@PrimaryKey val id: String, val title: String, val done: Boolean = false, val revision: Long = 0,
    @ColumnInfo(defaultValue="'NORMAL'") val priority:String="NORMAL", val dueDate:String?=null,
    @ColumnInfo(defaultValue="''") val notes:String="",
    @ColumnInfo(defaultValue="'TODO'") val status:String="TODO",
    @ColumnInfo(defaultValue="'NONE'") val repeatRule:String="NONE", val projectId:String?=null)
@Entity(tableName="task_projects")
data class TaskProject(@PrimaryKey val id:String,val title:String)
@Entity(tableName="subtasks")
data class Subtask(@PrimaryKey val id:String,val taskId:String,val title:String,val done:Boolean=false)
@Entity(tableName="focus_sessions")
data class FocusSession(@PrimaryKey val id:String,val taskId:String?,val startedAt:Long,val endsAt:Long,val finishedAt:Long?,val status:String)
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
    @Query("SELECT * FROM bills ORDER BY firstDue,id") fun bills(): Flow<List<Bill>>
    @Query("SELECT * FROM bill_payments ORDER BY paidAt DESC") fun billPayments(): Flow<List<BillPayment>>
    @Query("SELECT * FROM bills WHERE id=:id") suspend fun bill(id: String): Bill?
    @Insert suspend fun insertBill(row: Bill)
    @Insert suspend fun insertBillPayment(row: BillPayment)
    @Query("UPDATE bills SET paidCount=paidCount+1, active=:active WHERE id=:id AND paidCount=:expected AND active=1") suspend fun advanceBill(id:String,expected:Int,active:Boolean):Int
    @Query("UPDATE bills SET active=0 WHERE id=:id AND active=1") suspend fun stopBill(id:String):Int
    @Query("SELECT * FROM payment_inbox ORDER BY detectedAt DESC") fun detectedPayments():Flow<List<DetectedPayment>>
    @Query("SELECT * FROM payment_inbox WHERE id=:id") suspend fun detected(id:String):DetectedPayment?
    @Query("SELECT * FROM payment_inbox WHERE reference=:reference AND direction=:direction") suspend fun matchingPayments(reference:String,direction:String):List<DetectedPayment>
    @Query("SELECT * FROM payment_inbox WHERE reference=:reference") suspend fun paymentsWithReference(reference:String):List<DetectedPayment>
    @Query("UPDATE payment_inbox SET status='CONFLICT' WHERE reference=:reference AND status='PENDING'") suspend fun flagPaymentConflict(reference:String):Int
    @Insert(onConflict=OnConflictStrategy.IGNORE) suspend fun insertDetected(row:DetectedPayment):Long
    @Query("UPDATE payment_inbox SET status='RECORDED', ledgerId=:ledgerId, reference=:reference WHERE id=:id AND status='PENDING'") suspend fun recordDetectedWithReference(id:String,ledgerId:String,reference:String):Int
    @Query("UPDATE payment_inbox SET status='DISMISSED', ledgerId=NULL WHERE id=:id AND status IN ('PENDING','CONFLICT')") suspend fun rejectPayment(id:String):Int
    @Query("UPDATE payment_inbox SET status='PENDING' WHERE id=:id AND status='CONFLICT'") suspend fun releasePaymentConflict(id:String):Int
    @Query("SELECT COUNT(*) FROM payment_inbox WHERE reference IS NULL AND source=:source AND direction=:direction AND amountPaise=:amount AND status!='DISMISSED' AND detectedAt BETWEEN :from AND :to") suspend fun similarUnreferenced(source:String,direction:String,amount:Long,from:Long,to:Long):Int
    @Query("UPDATE payment_inbox SET status='MANUAL_APPROVED' WHERE id=:id AND status='CAPTURED'") suspend fun approveCaptured(id:String):Int
    @Query("UPDATE payment_inbox SET status='DISMISSED', ledgerId=NULL WHERE id=:id AND status='CAPTURED'") suspend fun rejectCaptured(id:String):Int
    @Query("UPDATE payment_inbox SET status='DISMISSED', ledgerId=NULL WHERE ledgerId=:ledgerId AND status='CAPTURED'") suspend fun dismissCapturedFor(ledgerId:String):Int
    @Query("SELECT * FROM expenses WHERE id=:id") suspend fun ledgerEntry(id:String):Expense?
    @Query("UPDATE payment_inbox SET status=:status, ledgerId=:ledgerId WHERE id=:id AND status='PENDING'") suspend fun resolveDetected(id:String,status:String,ledgerId:String?):Int
    @Insert suspend fun insertExpense(expense: Expense)
    @Query("UPDATE expenses SET title=:title, amountPaise=:amount, kind=:kind, category=:category, accountId=:accountId, revision=revision+1 WHERE id=:id AND revision=:revision")
    suspend fun updateExpense(id: String, revision: Long, title: String, amount: Long, kind: String, category: String, accountId: String?): Int
    @Query("DELETE FROM expenses WHERE id=:id AND revision=:revision") suspend fun deleteExpense(id: String, revision: Long): Int
    @Query("SELECT * FROM tasks WHERE id=:id") suspend fun task(id:String):Task?
    @Query("SELECT * FROM task_projects ORDER BY title") fun projects():Flow<List<TaskProject>>
    @Query("SELECT * FROM task_projects WHERE id=:id") suspend fun project(id:String):TaskProject?
    @Insert suspend fun insertProject(row:TaskProject)
    @Query("SELECT * FROM subtasks ORDER BY rowid") fun subtasks():Flow<List<Subtask>>
    @Insert suspend fun insertSubtask(row:Subtask)
    @Query("UPDATE subtasks SET done=:done WHERE id=:id") suspend fun toggleSubtask(id:String,done:Boolean):Int
    @Query("DELETE FROM subtasks WHERE taskId=:id") suspend fun deleteSubtasks(id:String)
    @Query("UPDATE tasks SET title=:title,priority=:priority,dueDate=:due,notes=:notes,repeatRule=:repeat,projectId=:project,revision=revision+1 WHERE id=:id AND revision=:revision")
    suspend fun editTask(id:String,revision:Long,title:String,priority:String,due:String?,notes:String,repeat:String,project:String?):Int
    @Query("DELETE FROM tasks WHERE id=:id AND revision=:revision") suspend fun deleteTask(id:String,revision:Long):Int
    @Query("UPDATE tasks SET done=:done,status=:status,revision=revision+1 WHERE id=:id AND revision=:revision") suspend fun transitionTask(id:String,revision:Long,status:String,done:Boolean):Int
    @Insert suspend fun insertTask(task: Task)
    @Query("UPDATE tasks SET done = :done, status=CASE WHEN :done THEN 'DONE' ELSE 'TODO' END, revision = revision + 1 WHERE id = :id AND revision = :revision") suspend fun updateTask(id: String, done: Boolean, revision: Long): Int
    @Query("SELECT * FROM focus_sessions ORDER BY startedAt DESC") fun focusSessions():Flow<List<FocusSession>>
    @Query("SELECT * FROM focus_sessions WHERE status='RUNNING' LIMIT 1") suspend fun runningFocus():FocusSession?
    @Query("SELECT * FROM focus_sessions WHERE id=:id") suspend fun focus(id:String):FocusSession?
    @Insert suspend fun insertFocus(row:FocusSession)
    @Query("UPDATE focus_sessions SET finishedAt=:at,status=:status WHERE id=:id AND status='RUNNING'") suspend fun finishFocus(id:String,at:Long,status:String):Int
    @Insert suspend fun enqueue(op: Outbox)
}
@Database(entities = [Expense::class, Task::class, Outbox::class, Account::class, Transfer::class, SavingsGoal::class, SavingsMovement::class, MonthlyBudget::class, Bill::class, BillPayment::class, DetectedPayment::class, TaskProject::class, Subtask::class, FocusSession::class, Workspace::class, WorkspaceMember::class, CompanyExpense::class, CompanyShare::class, CompanyRepayment::class, AssignmentDraft::class, Habit::class, HabitDay::class], version = 9, exportSchema = true)
abstract class LifeDatabase : RoomDatabase() { abstract fun dao(): LifeDao; abstract fun companyDao():CompanyDao; abstract fun habitDao():HabitDao }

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

val MIGRATION_4_5=object:Migration(4,5){
    override fun migrate(db:SupportSQLiteDatabase){
        db.execSQL("CREATE TABLE IF NOT EXISTS bills (id TEXT NOT NULL PRIMARY KEY,title TEXT NOT NULL,kind TEXT NOT NULL,amountPaise INTEGER NOT NULL,firstDue TEXT NOT NULL,intervalMonths INTEGER NOT NULL,installments INTEGER,paidCount INTEGER NOT NULL,active INTEGER NOT NULL)")
        db.execSQL("CREATE TABLE IF NOT EXISTS bill_payments (id TEXT NOT NULL PRIMARY KEY,billId TEXT NOT NULL,installment INTEGER NOT NULL,dueDate TEXT NOT NULL,amountPaise INTEGER NOT NULL,paidAt INTEGER NOT NULL)")
        db.execSQL("CREATE TABLE IF NOT EXISTS payment_inbox (id TEXT NOT NULL PRIMARY KEY,source TEXT NOT NULL,direction TEXT NOT NULL,amountPaise INTEGER NOT NULL,reference TEXT,detectedAt INTEGER NOT NULL,status TEXT NOT NULL,ledgerId TEXT)")
        db.execSQL("CREATE INDEX IF NOT EXISTS index_payment_inbox_reference_direction ON payment_inbox(reference,direction)")
    }
}

val MIGRATION_5_6=object:Migration(5,6){
    override fun migrate(db:SupportSQLiteDatabase){
        db.execSQL("ALTER TABLE tasks ADD COLUMN priority TEXT NOT NULL DEFAULT 'NORMAL'")
        db.execSQL("ALTER TABLE tasks ADD COLUMN dueDate TEXT")
        db.execSQL("ALTER TABLE tasks ADD COLUMN notes TEXT NOT NULL DEFAULT ''")
        db.execSQL("ALTER TABLE tasks ADD COLUMN status TEXT NOT NULL DEFAULT 'TODO'")
        db.execSQL("ALTER TABLE tasks ADD COLUMN repeatRule TEXT NOT NULL DEFAULT 'NONE'")
        db.execSQL("ALTER TABLE tasks ADD COLUMN projectId TEXT")
        db.execSQL("UPDATE tasks SET status='DONE' WHERE done=1")
        db.execSQL("CREATE TABLE IF NOT EXISTS task_projects (id TEXT NOT NULL PRIMARY KEY,title TEXT NOT NULL)")
        db.execSQL("CREATE TABLE IF NOT EXISTS subtasks (id TEXT NOT NULL PRIMARY KEY,taskId TEXT NOT NULL,title TEXT NOT NULL,done INTEGER NOT NULL)")
    }
}

val MIGRATION_6_7=object:Migration(6,7){
    override fun migrate(db:SupportSQLiteDatabase){
        db.execSQL("CREATE TABLE IF NOT EXISTS focus_sessions (id TEXT NOT NULL PRIMARY KEY,taskId TEXT,startedAt INTEGER NOT NULL,endsAt INTEGER NOT NULL,finishedAt INTEGER,status TEXT NOT NULL)")
    }
}

val MIGRATION_7_8=object:Migration(7,8){
    override fun migrate(db:SupportSQLiteDatabase){
        db.execSQL("CREATE TABLE IF NOT EXISTS workspaces (id TEXT NOT NULL PRIMARY KEY,name TEXT NOT NULL)")
        db.execSQL("CREATE TABLE IF NOT EXISTS workspace_members (id TEXT NOT NULL PRIMARY KEY,workspaceId TEXT NOT NULL,name TEXT NOT NULL)")
        db.execSQL("CREATE TABLE IF NOT EXISTS company_expenses (id TEXT NOT NULL PRIMARY KEY,workspaceId TEXT NOT NULL,title TEXT NOT NULL,payerId TEXT NOT NULL,amountPaise INTEGER NOT NULL,createdAt INTEGER NOT NULL,split INTEGER NOT NULL)")
        db.execSQL("CREATE TABLE IF NOT EXISTS company_shares (id TEXT NOT NULL PRIMARY KEY,expenseId TEXT NOT NULL,memberId TEXT NOT NULL,amountPaise INTEGER NOT NULL)")
        db.execSQL("CREATE TABLE IF NOT EXISTS company_repayments (id TEXT NOT NULL PRIMARY KEY,shareId TEXT NOT NULL,amountPaise INTEGER NOT NULL,createdAt INTEGER NOT NULL)")
        db.execSQL("CREATE TABLE IF NOT EXISTS assignment_drafts (id TEXT NOT NULL PRIMARY KEY,workspaceId TEXT NOT NULL,memberId TEXT NOT NULL,title TEXT NOT NULL,dueDate TEXT,createdAt INTEGER NOT NULL)")
    }
}

val MIGRATION_8_9=object:Migration(8,9){
    override fun migrate(db:SupportSQLiteDatabase){
        db.execSQL("CREATE TABLE IF NOT EXISTS habits (id TEXT NOT NULL PRIMARY KEY,title TEXT NOT NULL,createdDate TEXT NOT NULL,active INTEGER NOT NULL)")
        db.execSQL("CREATE TABLE IF NOT EXISTS habit_days (habitId TEXT NOT NULL,day TEXT NOT NULL,PRIMARY KEY(habitId,day))")
    }
}
