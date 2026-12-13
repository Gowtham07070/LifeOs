package com.lifeos.app
import androidx.room.*
import kotlinx.coroutines.flow.Flow
import com.lifeos.core.Money
import com.lifeos.core.LedgerTotals
import com.lifeos.core.SplitEngine
import java.util.UUID

@Entity(tableName="workspaces")
data class Workspace(@PrimaryKey val id:String,val name:String)
@Entity(tableName="workspace_members")
data class WorkspaceMember(@PrimaryKey val id:String,val workspaceId:String,val name:String)
@Entity(tableName="company_expenses")
data class CompanyExpense(@PrimaryKey val id:String,val workspaceId:String,val title:String,val payerId:String,val amountPaise:Long,val createdAt:Long,val split:Boolean=false)
@Entity(tableName="company_shares")
data class CompanyShare(@PrimaryKey val id:String,val expenseId:String,val memberId:String,val amountPaise:Long)
@Entity(tableName="company_repayments")
data class CompanyRepayment(@PrimaryKey val id:String,val shareId:String,val amountPaise:Long,val createdAt:Long)
@Entity(tableName="assignment_drafts")
data class AssignmentDraft(@PrimaryKey val id:String,val workspaceId:String,val memberId:String,val title:String,val dueDate:String?,val createdAt:Long)

@Dao interface CompanyDao {
    @Query("SELECT * FROM workspaces ORDER BY name") fun workspaces():Flow<List<Workspace>>
    @Query("SELECT * FROM workspace_members ORDER BY name") fun members():Flow<List<WorkspaceMember>>
    @Query("SELECT * FROM company_expenses ORDER BY createdAt DESC") fun expenses():Flow<List<CompanyExpense>>
    @Query("SELECT * FROM company_shares") fun shares():Flow<List<CompanyShare>>
    @Query("SELECT * FROM company_repayments ORDER BY createdAt DESC") fun repayments():Flow<List<CompanyRepayment>>
    @Query("SELECT * FROM assignment_drafts ORDER BY createdAt DESC") fun assignments():Flow<List<AssignmentDraft>>
    @Query("SELECT * FROM workspaces WHERE id=:id") suspend fun workspace(id:String):Workspace?
    @Query("SELECT * FROM workspace_members WHERE id=:id") suspend fun member(id:String):WorkspaceMember?
    @Query("SELECT * FROM company_expenses WHERE id=:id") suspend fun expense(id:String):CompanyExpense?
    @Query("SELECT * FROM company_shares WHERE id=:id") suspend fun share(id:String):CompanyShare?
    @Query("SELECT COALESCE(SUM(amountPaise),0) FROM company_repayments WHERE shareId=:id") suspend fun repaid(id:String):Long
    @Insert suspend fun insertWorkspace(row:Workspace)
    @Insert suspend fun insertMember(row:WorkspaceMember)
    @Insert suspend fun insertExpense(row:CompanyExpense)
    @Insert suspend fun insertShares(rows:List<CompanyShare>)
    @Insert suspend fun insertRepayment(row:CompanyRepayment)
    @Insert suspend fun insertAssignment(row:AssignmentDraft)
    @Query("UPDATE company_expenses SET split=1 WHERE id=:id AND split=0") suspend fun markSplit(id:String):Int
}
class CompanyRepository(private val db:LifeDatabase){
    private val dao=db.companyDao()
    val workspaces=dao.workspaces();val members=dao.members();val expenses=dao.expenses();val shares=dao.shares();val repayments=dao.repayments();val assignments=dao.assignments()
    private fun id()=UUID.randomUUID().toString()
    private fun name(value:String)=value.trim().also{require(it.isNotBlank()&&it.length<=100)}
    private fun amount(rupees:String)=Money.parseRupees(rupees).also{require(it<=LedgerTotals.MAX_ENTRY)}
    private fun share(rupees:String)=Money.parseShare(rupees).also{require(it<=LedgerTotals.MAX_ENTRY)}
    private suspend fun requireMember(workspace:String,member:String){require(dao.member(member)?.workspaceId==workspace)}
    suspend fun createWorkspace(title:String){
        val row=Workspace(id(),name(title))
        db.withTransaction{dao.insertWorkspace(row);dao.insertMember(WorkspaceMember(id(),row.id,"Me"))}
    }
    suspend fun addMember(workspace:String,title:String){
        val row=WorkspaceMember(id(),workspace,name(title))
        db.withTransaction{require(dao.workspace(workspace)!=null);dao.insertMember(row)}
    }
    suspend fun recordExpense(workspace:String,title:String,payer:String,rupees:String){
        val row=CompanyExpense(id(),workspace,name(title),payer,amount(rupees),System.currentTimeMillis())
        db.withTransaction{requireMember(workspace,payer);dao.insertExpense(row)}
    }
    suspend fun splitEqual(expenseId:String,selected:List<String>){
        db.withTransaction{
            val e=dao.expense(expenseId)?:error("Missing expense")
            require(!e.split && selected.isNotEmpty() && selected.distinct().size==selected.size)
            selected.forEach{requireMember(e.workspaceId,it)}
            val values=SplitEngine.equal(e.amountPaise,selected)
            check(dao.markSplit(e.id)==1)
            dao.insertShares(values.map{(member,value)->CompanyShare(e.id+":"+member,e.id,member,value)})
        }
    }
    suspend fun splitFixed(expenseId:String,selected:Map<String,String>){
        db.withTransaction{
            val e=dao.expense(expenseId)?:error("Missing expense")
            require(!e.split && selected.isNotEmpty())
            selected.keys.forEach{requireMember(e.workspaceId,it)}
            val values=SplitEngine.fixed(e.amountPaise,selected.mapValues{(_,v)->share(v)})
            check(dao.markSplit(e.id)==1)
            dao.insertShares(values.map{(member,value)->CompanyShare(e.id+":"+member,e.id,member,value)})
        }
    }
    suspend fun recordRepayment(shareId:String,rupees:String){
        val value=amount(rupees)
        db.withTransaction{
            val share=dao.share(shareId)?:error("Missing allocation")
            val e=dao.expense(share.expenseId)?:error("Missing expense")
            require(share.memberId!=e.payerId)
            val remaining=SplitEngine.outstanding(share.amountPaise,dao.repaid(shareId))
            require(value<=remaining)
            dao.insertRepayment(CompanyRepayment(id(),shareId,value,System.currentTimeMillis()))
        }
    }
    suspend fun draftAssignment(workspace:String,member:String,title:String,due:String?){
        if(due!=null)java.time.LocalDate.parse(due)
        val row=AssignmentDraft(id(),workspace,member,name(title),due,System.currentTimeMillis())
        db.withTransaction{requireMember(workspace,member);dao.insertAssignment(row)}
    }
}
