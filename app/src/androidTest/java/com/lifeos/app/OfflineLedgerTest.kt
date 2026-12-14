package com.lifeos.app

import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.lifeos.core.EntryKind
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import net.zetetic.database.sqlcipher.SupportOpenHelperFactory
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.security.SecureRandom
import java.util.UUID

@RunWith(AndroidJUnit4::class)
class OfflineLedgerTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val name = "test-" + UUID.randomUUID() + ".db"
    private val key = ByteArray(32).also { SecureRandom().nextBytes(it) }
    private var db: LifeDatabase? = null

    @Before fun setup() { System.loadLibrary("sqlcipher") }
    @After fun cleanup() { db?.close(); context.deleteDatabase(name); key.fill(0) }

    private fun open(passphrase: ByteArray = key): LifeDatabase {
        return Room.databaseBuilder(context, LifeDatabase::class.java, name)
            .openHelperFactory(SupportOpenHelperFactory(passphrase.copyOf()))
            .addMigrations(MIGRATION_1_2,MIGRATION_2_3,MIGRATION_3_4,MIGRATION_4_5,MIGRATION_5_6,MIGRATION_6_7,MIGRATION_7_8,MIGRATION_8_9).build()
    }

    @Test fun habitCheckinsAreIdempotent()=runBlocking{
        val repo=LifeRepository(open().also{db=it})
        repo.habits.add("Read")
        val habit=repo.habits.habits.first().single()
        val date=java.time.LocalDate.now()
        repo.habits.check(habit.id,date,true);repo.habits.check(habit.id,date,true)
        assertEquals(1,repo.habits.days.first().size)
        repo.habits.check(habit.id,date,false);assertTrue(repo.habits.days.first().isEmpty())
        repo.habits.archive(habit.id);assertFalse(repo.habits.habits.first().single().active)
    }

    @Test fun legacyV1VaultMigratesWithoutDataLoss()=runBlocking{
        val factory=SupportOpenHelperFactory(key.copyOf())
        val config=androidx.sqlite.db.SupportSQLiteOpenHelper.Configuration.builder(context).name(name).callback(object:androidx.sqlite.db.SupportSQLiteOpenHelper.Callback(1){
            override fun onCreate(sql:androidx.sqlite.db.SupportSQLiteDatabase){
                sql.execSQL("CREATE TABLE expenses (id TEXT NOT NULL PRIMARY KEY,title TEXT NOT NULL,amountPaise INTEGER NOT NULL,createdAt INTEGER NOT NULL)")
                sql.execSQL("CREATE TABLE tasks (id TEXT NOT NULL PRIMARY KEY,title TEXT NOT NULL,done INTEGER NOT NULL,revision INTEGER NOT NULL)")
                sql.execSQL("CREATE TABLE outbox (id TEXT NOT NULL PRIMARY KEY,entityId TEXT NOT NULL,entityType TEXT NOT NULL,operation TEXT NOT NULL,createdAt INTEGER NOT NULL,revision INTEGER NOT NULL)")
                sql.execSQL("INSERT INTO expenses VALUES ('legacy','Legacy expense',25050,1)")
                sql.execSQL("INSERT INTO tasks VALUES ('task','Legacy task',1,0)")
                sql.execSQL("INSERT INTO outbox VALUES ('op','legacy','PRIVATE_EXPENSE','CREATE',1,0)")
            }
            override fun onUpgrade(sql:androidx.sqlite.db.SupportSQLiteDatabase,oldVersion:Int,newVersion:Int){error("Unexpected fixture upgrade")}
        }).build()
        val legacy=factory.create(config)
        try{legacy.writableDatabase.query("SELECT COUNT(*) FROM expenses").use{assertTrue(it.moveToFirst())}}finally{legacy.close()}
        val store=open().also{db=it};val repo=LifeRepository(store)
        val entry=repo.expenses.first().single()
        assertEquals("legacy",entry.id);assertEquals(25050L,entry.amountPaise);assertEquals("EXPENSE",entry.kind);assertNull(entry.accountId)
        assertEquals("DONE",repo.tasks.first().single().status)
        assertEquals(1,repo.pending.first())
        assertTrue(repo.habits.habits.first().isEmpty())
    }

    @Test fun guardedSnapshotReplacementRejectsLocalChanges()=runBlocking{
        val repo=LifeRepository(open().also{db=it})
        val password="sample-test-recovery-phrase".toCharArray()
        repo.saveEntry(null,"Initial","10",EntryKind.EXPENSE,"Other")
        val snapshot=repo.backup.snapshotBytes()
        val baseline=repo.backup.digest(snapshot);snapshot.fill(0)
        val envelope=repo.backup.export(password)
        repo.saveEntry(null,"Later","20",EntryKind.EXPENSE,"Other")
        assertTrue(runCatching{repo.backup.importSnapshot(envelope,password,baseline){true}}.isFailure)
        assertEquals(2,repo.expenses.first().size)
        val current=repo.backup.snapshotBytes();val digest=repo.backup.digest(current);current.fill(0)
        assertTrue(runCatching{repo.backup.importSnapshot(envelope,password,digest){false}}.isFailure)
        assertEquals(2,repo.expenses.first().size)
        repo.backup.importSnapshot(envelope,password,digest){true}
        assertEquals("Initial",repo.expenses.first().single().title)
        password.fill(' ');envelope.fill(0)
    }

    @Test fun encryptedBackupRestoresOnlyEmptyVault()=runBlocking{
        val repo=LifeRepository(open().also{db=it})
        repo.saveEntry(null,"Lunch","250",EntryKind.EXPENSE,"Food")
        repo.addTask("Read")
        val password="sample-test-recovery-phrase".toCharArray()
        val encrypted=repo.backup.export(password)
        assertFalse(String(encrypted,Charsets.UTF_8).contains("Lunch"))
        assertTrue(runCatching{repo.backup.restore(encrypted,password)}.isFailure)
        val secondName="restore-"+UUID.randomUUID()+".db"
        val second=Room.databaseBuilder(context,LifeDatabase::class.java,secondName).openHelperFactory(SupportOpenHelperFactory(key.copyOf())).build()
        try{
            val target=LifeRepository(second)
            assertTrue(runCatching{target.backup.restore(encrypted,"wrong-test-recovery-password".toCharArray())}.isFailure)
            assertTrue(target.expenses.first().isEmpty())
            target.backup.restore(encrypted,password)
            assertEquals(25000L,target.expenses.first().single().amountPaise)
            assertEquals("Read",target.tasks.first().single().title)
            assertEquals(2,target.pending.first())
        }finally{second.close();context.deleteDatabase(secondName);password.fill(' ');encrypted.fill(0)}
    }

    @Test fun companyExpenseSeparateAndRepaymentCapped()=runBlocking{
        val repo=LifeRepository(open().also{db=it})
        val company=repo.company
        company.createWorkspace("Test company")
        val w=company.workspaces.first().single()
        company.addMember(w.id,"Friend")
        val group=company.members.first()
        val payer=group.single{it.name=="Me"}.id
        val friend=group.single{it.name=="Friend"}.id
        company.recordExpense(w.id,"Hosting",payer,"1000")
        val e=company.expenses.first().single()
        assertFalse(e.split)
        company.splitEqual(e.id,listOf(payer,friend))
        assertTrue(runCatching{company.splitEqual(e.id,listOf(payer,friend))}.isFailure)
        val share=company.shares.first().single{it.memberId==friend}
        assertEquals(50000L,share.amountPaise)
        company.recordRepayment(share.id,"200")
        assertTrue(runCatching{company.recordRepayment(share.id,"301")}.isFailure)
        company.recordRepayment(share.id,"300")
        assertEquals(50000L,company.repayments.first().sumOf{it.amountPaise})
        assertTrue(repo.expenses.first().isEmpty())
        company.draftAssignment(w.id,friend,"Review","2026-12-12")
        assertEquals(friend,company.assignments.first().single().memberId)
        assertTrue(repo.tasks.first().isEmpty())
    }

    @Test fun focusSessionSurvivesRestart()=runBlocking{
        var store=open().also{db=it};var repo=LifeRepository(store)
        repo.addTask("Read")
        val task=repo.tasks.first().single()
        repo.startFocus(25,task.id,1000L)
        assertTrue(runCatching{repo.startFocus(25,null,1001L)}.isFailure)
        store.close();db=null
        store=open().also{db=it};repo=LifeRepository(store)
        val session=repo.focusSessions.first().single()
        assertEquals(task.id,session.taskId)
        assertEquals(1501000L,session.endsAt)
        repo.stopFocus(session.id,session.endsAt)
        assertEquals("COMPLETED",repo.focusSessions.first().single().status)
        repo.startFocus(15,null,2000000L)
        val second=repo.focusSessions.first().single{it.status=="RUNNING"}
        repo.stopFocus(second.id,2001000L)
        assertEquals("CANCELLED",repo.focusSessions.first().single{it.id==second.id}.status)
    }

    @Test fun advancedTasksPersist()=runBlocking{
        var store=open().also{db=it};var repo=LifeRepository(store)
        repo.addProject("Study")
        val project=repo.projects.first().single()
        repo.saveTask(null,"Learn","HIGH","2026-12-11","Notes","DAILY",project.id)
        val task=repo.tasks.first().single()
        repo.addSubtask(task.id,"Read")
        repo.toggleSubtask(repo.subtasks.first().single().id,true)
        repo.setTaskStatus(task,"DONE")
        assertEquals(2,repo.tasks.first().size)
        assertEquals("2026-12-12",repo.tasks.first().single{!it.done}.dueDate)
        store.close();db=null
        store=open().also{db=it};repo=LifeRepository(store)
        assertTrue(repo.subtasks.first().single().done)
        assertEquals(project.id,repo.tasks.first().single{!it.done}.projectId)
    }

    @Test fun billAndPaymentInboxAreIdempotent()=runBlocking{
        val repo=LifeRepository(open().also{db=it})
        repo.addBill("Laptop","EMI","1000","2026-01-31",1,2)
        val bill=repo.bills.first().single()
        repo.markBillPaid(bill.id,0)
        assertTrue(runCatching{repo.markBillPaid(bill.id,0)}.isFailure)
        repo.markBillPaid(bill.id,1)
        assertEquals("2026-02-28",repo.billPayments.first().single{it.installment==1}.dueDate)
        assertFalse(repo.bills.first().single().active)
        assertTrue(repo.expenses.first().isEmpty())
        val candidate=com.lifeos.core.PaymentCandidate(25000,com.lifeos.core.PaymentDirection.DEBIT,"123456789012",true)
        assertTrue(repo.capturePayment("one","Google Pay",candidate,1))
        assertFalse(repo.capturePayment("two","PhonePe",candidate,2))
        assertEquals(1,repo.detectedPayments.first().size)
        assertEquals(1,repo.paymentsAwaitingReview.first())
        assertTrue(runCatching{repo.resolvePayment("one","Food","Food",null,true)}.isFailure)
        val evidence=com.lifeos.core.StatementEvidence("123456789012",25000,com.lifeos.core.PaymentDirection.DEBIT)
        assertTrue(runCatching{repo.resolvePayment("one","Food","Food",null,true,evidence.copy(amountPaise=1))}.isFailure)
        repo.resolvePayment("one","Food","Food",null,true,evidence)
        assertTrue(runCatching{repo.resolvePayment("one","Food","Food",null,true,evidence)}.isFailure)
        assertEquals(25000L,repo.expenses.first().single().amountPaise)
    }

    @Test fun referenceFreeAlertRequiresIndependentMatch() = runBlocking {
        val store=open().also{db=it}
        val repo=LifeRepository(store)
        val alert=com.lifeos.core.PaymentCandidate(100,com.lifeos.core.PaymentDirection.DEBIT,null,true)
        assertTrue(repo.capturePayment("test-no-ref","Google Pay",alert,1))
        assertFalse(repo.capturePayment("test-no-ref","Google Pay",alert,1))
        assertEquals(1,repo.detectedPayments.first().size)
        assertTrue(repo.expenses.first().isEmpty())
        val evidence=com.lifeos.core.StatementEvidence("123456789012",100,com.lifeos.core.PaymentDirection.DEBIT)
        assertTrue(runCatching{repo.resolvePayment("test-no-ref","Test","Other",null,true,evidence)}.isFailure)
        assertTrue(runCatching{repo.resolvePayment("test-no-ref","Test","Other",null,true,evidence,"999999999999")}.isFailure)
        repo.resolvePayment("test-no-ref","Test","Other",null,true,evidence,"123456789012")
        assertEquals("123456789012",repo.detectedPayments.first().single().reference)
        assertEquals(100L,repo.expenses.first().single().amountPaise)
        repo.capturePayment("later-reference","Google Pay",alert.copy(reference="123456789012"),2)
        assertEquals(1,repo.detectedPayments.first().size)
    }

    @Test fun simplePaymentApprovalAndRejection() = runBlocking {
        val store=open().also{db=it}
        val repo=LifeRepository(store)
        val debit=com.lifeos.core.PaymentCandidate(100,com.lifeos.core.PaymentDirection.DEBIT,null,true)
        repo.capturePayment("manual-one","Google Pay",debit,1)
        repo.capturePayment("manual-one","Google Pay",debit,1)
        assertEquals(1,repo.detectedPayments.first().size)
        assertTrue(repo.expenses.first().isEmpty())
        assertEquals(1,repo.paymentsAwaitingReview.first())
        repo.reviewPayment("manual-one",true,"Tea")
        assertEquals(0,repo.paymentsAwaitingReview.first())
        assertEquals("MANUAL_APPROVED",repo.detectedPayments.first().single().status)
        assertEquals("Tea",repo.expenses.first().single().title)
        assertEquals(100L,repo.expenses.first().single().amountPaise)
        assertTrue(runCatching{repo.reviewPayment("manual-one",true,"again")}.isFailure)
        repo.capturePayment("manual-two","Google Pay",debit.copy(direction=com.lifeos.core.PaymentDirection.CREDIT),2)
        repo.reviewPayment("manual-two",false)
        assertEquals(1,repo.expenses.first().size)
        assertEquals("DISMISSED",repo.detectedPayments.first().single{it.id=="manual-two"}.status)
        repo.capturePayment("manual-three","Google Pay",debit.copy(direction=com.lifeos.core.PaymentDirection.CREDIT),3)
        repo.reviewPayment("manual-three",true)
        assertEquals("Google Pay receipt",repo.expenses.first().single{it.kind=="INCOME"}.title)
        assertEquals(2,repo.expenses.first().size)
        assertFalse(repo.capturePayment("fake","Unknown SMS",debit,4))
        assertTrue(repo.detectedPayments.first().none{it.id=="fake"})
        repo.capturePayment("conflict-a","Google Pay",debit.copy(reference="123456789012"),5)
        repo.capturePayment("conflict-b","Google Pay",debit.copy(reference="123456789012",amountPaise=200),6)
        assertTrue(runCatching{repo.reviewPayment("conflict-a",true)}.isFailure)
        repo.reviewPayment("conflict-b",false)
        assertEquals(2,repo.expenses.first().size)
    }

    @Test fun rejectingOneSideOfAConflictReleasesTheOther() = runBlocking {
        val repo=LifeRepository(open().also{db=it})
        val debit=com.lifeos.core.PaymentCandidate(100,com.lifeos.core.PaymentDirection.DEBIT,"123456789012",true)
        suspend fun status(id:String)=repo.detectedPayments.first().single{it.id==id}.status
        repo.capturePayment("conflict-a","Google Pay",debit,5)
        repo.capturePayment("conflict-b","Google Pay",debit.copy(amountPaise=200),6)
        assertEquals("CONFLICT",status("conflict-a"));assertEquals("CONFLICT",status("conflict-b"))
        repo.reviewPayment("conflict-b",false)
        assertEquals("DISMISSED",status("conflict-b"))
        assertEquals("PENDING",status("conflict-a"))
        repo.reviewPayment("conflict-a",true,"Groceries")
        assertEquals("MANUAL_APPROVED",status("conflict-a"))
        assertEquals(100L,repo.expenses.first().single().amountPaise)
        // An approved sibling still counts: later alerts with the same reference stay blocked, even after one is rejected.
        repo.capturePayment("conflict-c","Google Pay",debit.copy(amountPaise=300),7)
        repo.capturePayment("conflict-d","Google Pay",debit.copy(amountPaise=400),8)
        repo.reviewPayment("conflict-c",false)
        assertEquals("CONFLICT",status("conflict-d"))
        assertTrue(runCatching{repo.reviewPayment("conflict-d",true)}.isFailure)
        assertEquals(1,repo.expenses.first().size)
        // Three-way conflict: rejecting one of three leaves the other two blocked until only one is left.
        val other=debit.copy(reference="555555555555")
        repo.capturePayment("three-a","PhonePe",other,9)
        repo.capturePayment("three-b","PhonePe",other.copy(amountPaise=200),10)
        repo.capturePayment("three-c","PhonePe",other.copy(amountPaise=300),11)
        repo.reviewPayment("three-a",false)
        assertEquals("CONFLICT",status("three-b"));assertEquals("CONFLICT",status("three-c"))
        repo.reviewPayment("three-b",false)
        assertEquals("PENDING",status("three-c"))
    }

    @Test fun dismissedAlertDoesNotBlockALaterOneWithTheSameReference() = runBlocking {
        val repo=LifeRepository(open().also{db=it})
        val debit=com.lifeos.core.PaymentCandidate(100,com.lifeos.core.PaymentDirection.DEBIT,"987654321098",true)
        assertTrue(repo.capturePayment("misread","Paytm",debit.copy(amountPaise=10),1))
        repo.reviewPayment("misread",false)
        assertTrue(repo.capturePayment("genuine","Paytm",debit,2))
        assertEquals("PENDING",repo.detectedPayments.first().single{it.id=="genuine"}.status)
        repo.reviewPayment("genuine",true,"Cab")
        assertEquals("Cab",repo.expenses.first().single().title)
        // The same alert arriving again is still ignored as a duplicate.
        assertFalse(repo.capturePayment("misread-again","Paytm",debit.copy(amountPaise=10),3))
    }

    @Test fun capturedPaymentIsInTheLedgerUntilApprovedOrRejected() = runBlocking {
        val repo=LifeRepository(open().also{db=it})
        suspend fun row(id:String)=repo.detectedPayments.first().single{it.id==id}
        val debit=com.lifeos.core.PaymentCandidate(25000,com.lifeos.core.PaymentDirection.DEBIT,"111122223333",true)
        assertTrue(repo.capturePayment("auto-1","Google Pay",debit,1_000,autoRecord=true))
        assertEquals("CAPTURED",row("auto-1").status)
        val entry=repo.expenses.first().single()
        assertEquals(entry.id,row("auto-1").ledgerId)
        assertEquals("Google Pay payment",entry.title);assertEquals(25000L,entry.amountPaise);assertEquals("EXPENSE",entry.kind);assertEquals(1_000L,entry.createdAt)
        assertEquals(1,repo.paymentsAwaitingReview.first())
        assertEquals(1,repo.pending.first())
        // The same alert again, under another event id, is still recorded once.
        assertFalse(repo.capturePayment("auto-1-again","Google Pay",debit,1_500,autoRecord=true))
        assertEquals(1,repo.expenses.first().size)
        repo.reviewPayment("auto-1",true,"Lunch")
        assertEquals("MANUAL_APPROVED",row("auto-1").status)
        assertEquals(entry.id,row("auto-1").ledgerId)
        assertEquals("Lunch",repo.expenses.first().single().title)
        assertEquals(0,repo.paymentsAwaitingReview.first())
        assertTrue(runCatching{repo.reviewPayment("auto-1",true)}.isFailure)
        assertTrue(runCatching{repo.reviewPayment("auto-1",false)}.isFailure)
        // Incoming money is recorded as income; Reject takes it back out of the ledger, even after an edit there.
        val credit=com.lifeos.core.PaymentCandidate(50000,com.lifeos.core.PaymentDirection.CREDIT,null,true)
        assertTrue(repo.capturePayment("auto-2","PhonePe",credit,2_000_000,autoRecord=true))
        val income=repo.expenses.first().single{it.kind=="INCOME"}
        assertEquals("PhonePe receipt",income.title)
        repo.saveEntry(income,"Refund from Asha","500",EntryKind.INCOME,"Other")
        repo.reviewPayment("auto-2",false)
        assertEquals("DISMISSED",row("auto-2").status);assertNull(row("auto-2").ledgerId)
        assertEquals(listOf("Lunch"),repo.expenses.first().map{it.title})
        // Outbox: create, title change, create, edit, delete.
        assertEquals(5,repo.pending.first())
    }

    @Test fun captureWithoutAutoRecordStillWaitsOutsideTheLedger() = runBlocking {
        val repo=LifeRepository(open().also{db=it})
        val debit=com.lifeos.core.PaymentCandidate(100,com.lifeos.core.PaymentDirection.DEBIT,null,true)
        assertTrue(repo.capturePayment("manual","Paytm",debit,1,autoRecord=false))
        assertEquals("PENDING",repo.detectedPayments.first().single().status)
        assertTrue(repo.expenses.first().isEmpty())
    }

    @Test fun unreferencedRepeatWithinTenMinutesWaitsForReview() = runBlocking {
        val repo=LifeRepository(open().also{db=it})
        suspend fun status(id:String)=repo.detectedPayments.first().single{it.id==id}.status
        val minute=60_000L;val start=1_000_000_000L
        val tea=com.lifeos.core.PaymentCandidate(2000,com.lifeos.core.PaymentDirection.DEBIT,null,true)
        assertTrue(repo.capturePayment("tea-1","Google Pay",tea,start,autoRecord=true))
        assertEquals("CAPTURED",status("tea-1"))
        // Same app, amount and direction five minutes later: possibly the same alert re-posted, so it is not recorded.
        assertTrue(repo.capturePayment("tea-2","Google Pay",tea,start+5*minute,autoRecord=true))
        assertEquals("PENDING",status("tea-2"))
        assertEquals(1,repo.expenses.first().size)
        // A different amount, another app or a later time is a separate payment.
        assertTrue(repo.capturePayment("snack","Google Pay",tea.copy(amountPaise=3000),start+6*minute,autoRecord=true))
        assertTrue(repo.capturePayment("tea-phonepe","PhonePe",tea,start+6*minute,autoRecord=true))
        assertTrue(repo.capturePayment("tea-later","Google Pay",tea,start+30*minute,autoRecord=true))
        assertEquals("CAPTURED",status("snack"));assertEquals("CAPTURED",status("tea-phonepe"));assertEquals("CAPTURED",status("tea-later"))
        assertEquals(4,repo.expenses.first().size)
        // The held repeat can still be approved into the ledger.
        repo.reviewPayment("tea-2",true)
        assertEquals(5,repo.expenses.first().size)
    }

    @Test fun referenceClashIsNotRecordedAndRejectingTheCapturedOneReleasesIt() = runBlocking {
        val repo=LifeRepository(open().also{db=it})
        suspend fun status(id:String)=repo.detectedPayments.first().single{it.id==id}.status
        val debit=com.lifeos.core.PaymentCandidate(100,com.lifeos.core.PaymentDirection.DEBIT,"444455556666",true)
        repo.capturePayment("first","Google Pay",debit,1,autoRecord=true)
        repo.capturePayment("second","Google Pay",debit.copy(amountPaise=900),2,autoRecord=true)
        assertEquals("CAPTURED",status("first"));assertEquals("CONFLICT",status("second"))
        assertEquals(listOf(100L),repo.expenses.first().map{it.amountPaise})
        repo.reviewPayment("first",false)
        assertTrue(repo.expenses.first().isEmpty())
        assertEquals("PENDING",status("second"))
        repo.reviewPayment("second",true)
        assertEquals(listOf(900L),repo.expenses.first().map{it.amountPaise})
    }

    @Test fun deletingACapturedEntryFromTheLedgerClearsItsReview() = runBlocking {
        val repo=LifeRepository(open().also{db=it})
        val debit=com.lifeos.core.PaymentCandidate(100,com.lifeos.core.PaymentDirection.DEBIT,"777788889999",true)
        repo.capturePayment("gone","Paytm",debit,1,autoRecord=true)
        repo.removeEntry(repo.expenses.first().single())
        val row=repo.detectedPayments.first().single()
        assertEquals("DISMISSED",row.status);assertNull(row.ledgerId)
        assertEquals(0,repo.paymentsAwaitingReview.first())
    }

    @Test fun syncRefusesOlderSnapshotThatWouldDropHabits() = runBlocking {
        val repo=LifeRepository(open().also{db=it})
        val password="sample-test-recovery-phrase".toCharArray()
        repo.saveEntry(null,"Lunch","250",EntryKind.EXPENSE,"Food")
        repo.habits.add("Read")
        val plain=repo.backup.snapshotBytes()
        val local=repo.backup.digest(plain)
        val root=org.json.JSONObject(String(plain,Charsets.UTF_8));plain.fill(0)
        val tables=root.getJSONObject("tables");tables.remove("habits");tables.remove("habit_days")
        root.put("schema",8)
        val older=com.lifeos.core.BackupCipher.encrypt(root.toString().toByteArray(Charsets.UTF_8),password)
        assertTrue(runCatching{repo.backup.importSnapshot(older,password,local){true}}.isFailure)
        assertEquals("Read",repo.habits.habits.first().single().title)
        assertEquals("Lunch",repo.expenses.first().single().title)
        // Restoring the same older backup into an empty vault still works.
        val emptyName="test-"+UUID.randomUUID()+".db"
        val empty=Room.databaseBuilder(context,LifeDatabase::class.java,emptyName)
            .openHelperFactory(SupportOpenHelperFactory(key.copyOf()))
            .addMigrations(MIGRATION_1_2,MIGRATION_2_3,MIGRATION_3_4,MIGRATION_4_5,MIGRATION_5_6,MIGRATION_6_7,MIGRATION_7_8,MIGRATION_8_9).build()
        try{
            val fresh=LifeRepository(empty)
            fresh.backup.restore(older,password)
            assertEquals("Lunch",fresh.expenses.first().single().title)
            assertTrue(fresh.habits.habits.first().isEmpty())
        }finally{empty.close();context.deleteDatabase(emptyName);password.fill(' ');older.fill(0)}
    }

    @Test fun savingsAndBudgetsPersist() = runBlocking {
        var store=open().also{db=it}
        var repo=LifeRepository(store)
        repo.addGoal("Laptop","80000")
        val goal=repo.goals.first().single()
        repo.allocateSavings(goal.id,"5000",false)
        repo.allocateSavings(goal.id,"1000",true)
        assertTrue(runCatching{repo.allocateSavings(goal.id,"4001",true)}.isFailure)
        repo.setBudget("2026-12","Food","4000")
        repo.setBudget("2026-12","Food","4500")
        store.close();db=null
        store=open().also{db=it};repo=LifeRepository(store)
        assertEquals(400000L,repo.savingsMovements.first().sumOf{it.deltaPaise})
        assertEquals(450000L,repo.budgets.first().single().limitPaise)
        assertEquals(1L,repo.budgets.first().single().revision)
        assertEquals(5,repo.pending.first())
        assertTrue(repo.expenses.first().isEmpty())
    }

    @Test fun accountsAndTransfersPersist() = runBlocking {
        var store=open().also{db=it}
        var repo=LifeRepository(store)
        repo.addAccount("Bank","Bank","1000")
        repo.addAccount("Cash","Cash","0")
        val bank=repo.accounts.first().single{it.name=="Bank"}.id
        val cash=repo.accounts.first().single{it.name=="Cash"}.id
        repo.saveEntry(null,"Lunch","100",EntryKind.EXPENSE,"Food",bank)
        repo.addTransfer(bank,cash,"200")
        assertTrue(runCatching{repo.addTransfer(bank,bank,"50")}.isFailure)
        assertTrue(runCatching{repo.addTransfer(bank,"missing","50")}.isFailure)
        store.close();db=null
        store=open().also{db=it};repo=LifeRepository(store)
        assertEquals(bank,repo.expenses.first().single().accountId)
        assertEquals(20000L,repo.transfers.first().single().amountPaise)
        assertEquals(4,repo.pending.first())
        repo.removeTransfer(repo.transfers.first().single())
        assertTrue(repo.transfers.first().isEmpty())
        assertEquals(5,repo.pending.first())
    }

    @Test fun ledgerAndTaskSurviveRestart() = runBlocking {
        var store = open().also { db=it }
        var repo = LifeRepository(store)
        repo.saveEntry(null,"Salary","35000.00",EntryKind.INCOME,"Salary")
        repo.saveEntry(null,"Lunch","250.50",EntryKind.EXPENSE,"Food")
        repo.addTask("Offline task")
        repo.setTask(repo.tasks.first().single(),true)
        assertEquals(4,repo.pending.first())
        store.close(); db=null
        store=open().also{db=it}; repo=LifeRepository(store)
        assertEquals(2,repo.expenses.first().size)
        assertEquals(25050L,repo.expenses.first().single{it.kind=="EXPENSE"}.amountPaise)
        assertTrue(repo.tasks.first().single().done)
        assertEquals(4,repo.pending.first())
    }

    @Test fun staleEditsCannotOverwriteAndFailedWritesDoNotQueue() = runBlocking {
        val repo=LifeRepository(open().also{db=it})
        repo.saveEntry(null,"Lunch","250",EntryKind.EXPENSE,"Food")
        val original=repo.expenses.first().single()
        repo.saveEntry(original,"Lunch updated","300",EntryKind.EXPENSE,"Food")
        assertTrue(runCatching{repo.saveEntry(original,"Stale","999",EntryKind.EXPENSE,"Food")}.isFailure)
        assertEquals(30000L,repo.expenses.first().single().amountPaise)
        assertEquals(2,repo.pending.first())
        val current=repo.expenses.first().single()
        repo.removeEntry(current)
        assertTrue(repo.expenses.first().isEmpty())
        assertEquals(3,repo.pending.first())
    }

    @Test fun wrongDatabaseKeyCannotReadPrivateLedger() = runBlocking {
        val store=open().also{db=it}
        LifeRepository(store).saveEntry(null,"Private test transaction","123",EntryKind.EXPENSE,"Other")
        store.close(); db=null
        val wrong=key.copyOf().apply{this[0]=(this[0].toInt() xor 1).toByte()}
        val wrongStore=open(wrong)
        try {
            assertTrue(runCatching{wrongStore.dao().expenses().first()}.isFailure)
        } finally { wrongStore.close(); wrong.fill(0) }
        val reopened=open().also{db=it}
        assertEquals("Private test transaction",reopened.dao().expenses().first().single().title)
    }
}
