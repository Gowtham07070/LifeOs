package com.lifeos.app
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.*
import kotlinx.coroutines.tasks.await
import com.lifeos.core.Money
import com.lifeos.core.SplitEngine
import com.lifeos.core.LedgerTotals

data class OnlineCompany(val id:String,val name:String,val owner:String)
data class OnlineMember(val id:String,val companyId:String,val owner:String,val member:String,val status:String)
data class OnlineShare(val slot:Int,val uid:String?,val amount:Long,val paid:Long)
data class OnlineExpense(val id:String,val title:String,val payer:String,val amount:Long,val split:Boolean,val shares:List<OnlineShare>)
internal class CloudCompany(app:FirebaseApp,private val uid:String){
    private val auth=FirebaseAuth.getInstance(app)
    private val db=CloudStore.get(app)
    private fun verify(){check(auth.currentUser?.uid==uid)}
    private fun company(id:String)=db.collection("companies").document(id)
    private fun membership(id:String,member:String)=db.collection("company_memberships").document(id+"~"+member)
    private fun now()=FieldValue.serverTimestamp()
    private fun amount(value:String)=Money.parseRupees(value).also{require(it<=LedgerTotals.MAX_ENTRY)}
    private fun share(value:String)=Money.parseShare(value).also{require(it<=LedgerTotals.MAX_ENTRY)}
    private fun DocumentSnapshot.toMember()=OnlineMember(id,getString("companyId")!!,getString("ownerUid")!!,getString("memberUid")!!,getString("status")!!)
    private fun DocumentSnapshot.toCompany()=OnlineCompany(id,getString("name")!!,getString("ownerUid")!!)
    private fun slot(who:String?,amount:Long=0,paid:Long=0)=mapOf("uid" to who,"amount" to amount,"paid" to paid)
    suspend fun companies():List<OnlineCompany>{
        verify()
        val owned=db.collection("companies").whereEqualTo("ownerUid",uid).limit(100).get(Source.SERVER).await().documents.map{it.toCompany()}
        val invited=invitations().filter{it.status=="ACCEPTED"}.map{company(it.companyId).get(Source.SERVER).await().toCompany()}
        verify();return (owned+invited).distinctBy{it.id}
    }
    suspend fun invitations():List<OnlineMember>{
        verify();val rows=db.collection("company_memberships").whereEqualTo("memberUid",uid).limit(100).get(Source.SERVER).await().documents.map{it.toMember()};verify();return rows
    }
    suspend fun members(c:OnlineCompany):List<OnlineMember>{
        verify();require(c.owner==uid)
        val rows=db.collection("company_memberships").whereEqualTo("ownerUid",uid).whereEqualTo("companyId",c.id).limit(100).get(Source.SERVER).await().documents.map{it.toMember()};verify();return rows
    }
    suspend fun create(name:String){
        verify();require(name.isNotBlank()&&name.length<=100)
        val ref=db.collection("companies").document()
        db.runTransaction{it.set(ref,mapOf("ownerUid" to uid,"name" to name.trim(),"createdAt" to now()));Unit}.await();verify()
    }
    suspend fun invite(c:OnlineCompany,person:String){
        verify();require(c.owner==uid&&person!=uid&&person.matches(Regex("[A-Za-z0-9_-]{1,128}")))
        db.runTransaction{it.set(membership(c.id,person),mapOf("companyId" to c.id,"ownerUid" to uid,"memberUid" to person,"status" to "PENDING","updatedAt" to now()));Unit}.await();verify()
    }
    suspend fun respond(m:OnlineMember,status:String){
        verify();db.runTransaction{tx->val ref=membership(m.companyId,m.member);check(tx.get(ref).getString("status")==m.status);tx.update(ref,mapOf("status" to status,"updatedAt" to now()));Unit}.await();verify()
    }
    suspend fun expenses(c:OnlineCompany):List<OnlineExpense>{
        verify()
        val rows=company(c.id).collection("expenses").limit(100).get(Source.SERVER).await().documents.map{d->
            val shares=(1..4).map{i->val s=d.get("s"+i) as Map<*,*>;OnlineShare(i,s["uid"] as? String,(s["amount"] as Number).toLong(),(s["paid"] as Number).toLong())}
            OnlineExpense(d.id,d.getString("title")!!,d.getString("payerUid")!!,d.getLong("amount")!!,d.getBoolean("split")!!,shares)
        };verify();return rows
    }
    suspend fun record(c:OnlineCompany,title:String,rupees:String){
        verify();require(title.isNotBlank()&&title.length<=200)
        val value=amount(rupees)
        val data=mutableMapOf<String,Any>("title" to title.trim(),"payerUid" to uid,"amount" to value,"split" to false,"createdAt" to now(),"updatedAt" to now())
        (1..4).forEach{data["s"+it]=slot(null)}
        val ref=company(c.id).collection("expenses").document()
        db.runTransaction{it.set(ref,data);Unit}.await();verify()
    }
    suspend fun allocate(c:OnlineCompany,e:OnlineExpense,codes:List<String>,fixed:List<String>?){
        verify();require(e.payer==uid&&!e.split&&codes.size in 1..4&&codes.distinct().size==codes.size&&codes.all{it.matches(Regex("[A-Za-z0-9_-]{1,128}"))})
        val values=if(fixed==null)SplitEngine.equal(e.amount,codes)else{
            require(fixed.size==codes.size)
            SplitEngine.fixed(e.amount,codes.zip(fixed.map{share(it)}).toMap())
        }
        val data=mutableMapOf<String,Any>("split" to true,"updatedAt" to now())
        for(i in 1..4){val person=codes.getOrNull(i-1);data["s"+i]=slot(person,values[person]?:0)}
        val ref=company(c.id).collection("expenses").document(e.id)
        db.runTransaction{tx->check(tx.get(ref).getBoolean("split")==false);tx.update(ref,data);Unit}.await();verify()
    }
    suspend fun repay(c:OnlineCompany,e:OnlineExpense,s:OnlineShare,rupees:String){
        verify();require(e.payer==uid&&s.uid!=null&&s.uid!=uid)
        val delta=amount(rupees)
        val ref=company(c.id).collection("expenses").document(e.id)
        db.runTransaction{tx->
            val old=tx.get(ref);val row=old.get("s"+s.slot) as Map<*,*>
            check(row["uid"]==s.uid&&(row["paid"] as Number).toLong()==s.paid&&(row["amount"] as Number).toLong()==s.amount)
            val next=Math.addExact(s.paid,delta);require(next<=s.amount)
            tx.update(ref,mapOf("s"+s.slot to slot(s.uid,s.amount,next),"updatedAt" to now()));Unit
        }.await();verify()
    }
}
