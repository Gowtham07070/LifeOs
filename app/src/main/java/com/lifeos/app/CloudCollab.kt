package com.lifeos.app

import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreSettings
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.Source
import com.google.firebase.firestore.DocumentSnapshot
import kotlinx.coroutines.tasks.await
import java.time.LocalDate

data class CloudConnection(val id:String,val sender:String,val recipient:String,val status:String){
    fun other(uid:String)=if(sender==uid)recipient else sender
}
data class CloudTask(val id:String,val owner:String,val assignee:String,val title:String,val notes:String,val due:String?,val state:String,val revision:Long,val signedOffBy:String?)
internal object CloudStore {
    private val instances=mutableMapOf<String,FirebaseFirestore>()
    @Synchronized fun get(app:FirebaseApp):FirebaseFirestore=instances.getOrPut(app.name){
        FirebaseFirestore.getInstance(app).apply{
            // Never persist shared records to disk. All reads use SERVER, all writes transactions.
            firestoreSettings=FirebaseFirestoreSettings.Builder().setPersistenceEnabled(false).build()
        }
    }
}
internal class CloudCollab(app:FirebaseApp,private val uid:String){
    private val auth=FirebaseAuth.getInstance(app)
    private val db=CloudStore.get(app)
    private fun checkUser(){check(auth.currentUser?.uid==uid){"Account changed"}}
    private fun profile(id:String)=db.collection("profiles").document(id)
    private fun connection(id:String)=db.collection("connections").document(id)
    private fun requireCode(id:String){require(id.matches(Regex("[A-Za-z0-9_-]{1,128}")))}
    suspend fun myName():String?{checkUser();return profile(uid).get(Source.SERVER).await().getString("displayName").also{checkUser()}}
    /** A connected friend's nickname, for labelling shared tasks; null if they have not set one. */
    suspend fun displayName(other:String):String?{checkUser();requireCode(other);return profile(other).get(Source.SERVER).await().getString("displayName")?.takeIf{it.isNotBlank()}.also{checkUser()}}
    suspend fun saveProfile(name:String){
        require(name.isNotBlank()&&name.length<=80);checkUser()
        db.runTransaction{tx->tx.set(profile(uid),mapOf("uid" to uid,"displayName" to name.trim(),"updatedAt" to FieldValue.serverTimestamp()));Unit}.await()
        checkUser()
    }
    suspend fun connections():List<CloudConnection>{
        checkUser()
        val collection=db.collection("connections")
        val a=collection.whereEqualTo("senderUid",uid).limit(100).get(Source.SERVER).await()
        val b=collection.whereEqualTo("recipientUid",uid).limit(100).get(Source.SERVER).await()
        checkUser()
        return (a.documents+b.documents).distinctBy{it.id}.map{CloudConnection(it.id,it.getString("senderUid")!!,it.getString("recipientUid")!!,it.getString("status")!!)}
    }
    suspend fun invite(other:String){
        checkUser();requireCode(uid);requireCode(other);require(other!=uid)
        val ref=connection(uid+"~"+other)
        db.runTransaction{tx->tx.set(ref,mapOf("senderUid" to uid,"recipientUid" to other,"status" to "PENDING","createdAt" to FieldValue.serverTimestamp(),"updatedAt" to FieldValue.serverTimestamp()));Unit}.await()
        checkUser()
    }
    suspend fun respond(c:CloudConnection,state:String){
        checkUser()
        db.runTransaction{tx->
            val ref=connection(c.id);val old=tx.get(ref)
            check(old.getString("status")==c.status)
            tx.update(ref,mapOf("status" to state,"updatedAt" to FieldValue.serverTimestamp()));Unit
        }.await()
        checkUser()
    }
    suspend fun tasks(c:CloudConnection):List<CloudTask>{
        checkUser()
        val result=connection(c.id).collection("tasks").limit(100).get(Source.SERVER).await()
        checkUser()
        return result.documents.map{it.toTask()}
    }
    suspend fun assign(c:CloudConnection,title:String,notes:String,due:String?,operationId:String=java.util.UUID.randomUUID().toString()){
        checkUser();require(title.isNotBlank()&&title.length<=200&&notes.length<=4000);if(due!=null)LocalDate.parse(due)
        val ref=connection(c.id).collection("tasks").document(operationId)
        val data=mapOf("ownerUid" to uid,"assigneeUid" to c.other(uid),"title" to title.trim(),"notes" to notes,"dueDate" to due,"state" to "ASSIGNED","revision" to 0L,"signedOffBy" to null,"signedOffAt" to null,"createdAt" to FieldValue.serverTimestamp(),"updatedAt" to FieldValue.serverTimestamp())
        db.runTransaction{tx->
            val old=tx.get(ref)
            if(old.exists()){check(old.getString("ownerUid")==uid && old.getString("assigneeUid")==c.other(uid) && old.getString("title")==title.trim() && old.getString("notes")==notes && old.getString("dueDate")==due)}else tx.set(ref,data)
            Unit
        }.await()
        checkUser()
    }
    suspend fun transition(c:CloudConnection,t:CloudTask,state:String){
        checkUser()
        val ref=connection(c.id).collection("tasks").document(t.id)
        db.runTransaction{tx->
            val old=tx.get(ref)
            if(old.getLong("revision")==t.revision+1 && old.getString("state")==state)return@runTransaction Unit
            check(old.getLong("revision")==t.revision&&old.getString("state")==t.state){"Task changed"}
            val change=mutableMapOf<String,Any?>("state" to state,"revision" to t.revision+1,"updatedAt" to FieldValue.serverTimestamp())
            if(state=="SUBMITTED"){change["signedOffBy"]=uid;change["signedOffAt"]=FieldValue.serverTimestamp()}
            else if(state!="COMPLETED"){change["signedOffBy"]=null;change["signedOffAt"]=null}
            tx.update(ref,change);Unit
        }.await()
        checkUser()
    }
    private fun DocumentSnapshot.toTask()=CloudTask(id,getString("ownerUid")!!,getString("assigneeUid")!!,getString("title")!!,getString("notes").orEmpty(),getString("dueDate"),getString("state")!!,getLong("revision")!!,getString("signedOffBy"))
}
