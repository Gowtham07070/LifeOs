package com.lifeos.app
import android.content.Context
import androidx.work.*
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import org.json.JSONArray
import org.json.JSONObject
import java.security.MessageDigest
import java.util.UUID

internal data class SharedAction(val id:String,val connection:String,val sender:String,val recipient:String,val type:String,val title:String="",val notes:String="",val due:String?=null,val task:String="",val state:String="",val next:String="",val revision:Long=0,val failed:Boolean=false)
internal class SharedTaskQueue(private val context:Context,private val uid:String){
    companion object{private val lock=Any()}
    private val prefs=context.getSharedPreferences("shared_actions",Context.MODE_PRIVATE)
    private val key=MessageDigest.getInstance("SHA-256").digest(uid.toByteArray()).joinToString(""){"%02x".format(it)}
    private val alias="lifeos.shared.queue.v1"
    private fun read():List<SharedAction>{
        val encoded=prefs.getString(key,null)?:return emptyList()
        val bytes=DeviceSecret.open(alias,encoded,uid)
        try{
            val arr=JSONArray(String(bytes,Charsets.UTF_8))
            return (0 until arr.length()).map{n->val o=arr.getJSONObject(n);SharedAction(o.getString("id"),o.getString("connection"),o.getString("sender"),o.getString("recipient"),o.getString("type"),o.optString("title"),o.optString("notes"),if(o.isNull("due"))null else o.getString("due"),o.optString("task"),o.optString("state"),o.optString("next"),o.optLong("revision"),o.optBoolean("failed"))}
        }finally{bytes.fill(0)}
    }
    private fun write(rows:List<SharedAction>){
        val arr=JSONArray()
        rows.forEach{a->arr.put(JSONObject().put("id",a.id).put("connection",a.connection).put("sender",a.sender).put("recipient",a.recipient).put("type",a.type).put("title",a.title).put("notes",a.notes).put("due",a.due?:JSONObject.NULL).put("task",a.task).put("state",a.state).put("next",a.next).put("revision",a.revision).put("failed",a.failed))}
        val bytes=arr.toString().toByteArray()
        try{check(prefs.edit().putString(key,DeviceSecret.seal(alias,bytes,uid)).commit())}finally{bytes.fill(0)}
    }
    fun list():List<SharedAction> = synchronized(lock){read()}
    private fun append(row:SharedAction){
        require(row.sender==uid||row.recipient==uid)
        synchronized(lock){val rows=read();require(rows.size<100);write(rows+row)}
        schedule()
    }
    fun assignment(c:CloudConnection,title:String,notes:String,due:String?){
        require(title.isNotBlank()&&title.length<=200&&notes.length<=4000)
        if(due!=null)java.time.LocalDate.parse(due)
        append(SharedAction(UUID.randomUUID().toString(),c.id,c.sender,c.recipient,"ASSIGN",title.trim(),notes,due))
    }
    fun transition(c:CloudConnection,t:CloudTask,next:String){
        append(SharedAction(UUID.randomUUID().toString(),c.id,c.sender,c.recipient,"TRANSITION",task=t.id,state=t.state,next=next,revision=t.revision))
    }
    fun discard(id:String){synchronized(lock){write(read().filterNot{it.id==id})}}
    fun fail(id:String){synchronized(lock){write(read().map{if(it.id==id)it.copy(failed=true)else it})}}
    fun schedule(){
        val request=OneTimeWorkRequestBuilder<SharedReplayWorker>().setInputData(workDataOf("uid" to uid)).setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()).build()
        WorkManager.getInstance(context).enqueueUniqueWork("lifeos-shared-"+key,ExistingWorkPolicy.APPEND_OR_REPLACE,request)
    }
    fun cacheConnections(rows:List<CloudConnection>){
        val arr=JSONArray();rows.filter{it.status=="ACCEPTED"}.forEach{c->arr.put(JSONObject().put("id",c.id).put("sender",c.sender).put("recipient",c.recipient))}
        val bytes=arr.toString().toByteArray()
        synchronized(lock){try{check(prefs.edit().putString(key+"_connections",DeviceSecret.seal(alias,bytes,uid+":connections")).commit())}finally{bytes.fill(0)}}
    }
    fun cachedConnections():List<CloudConnection> = synchronized(lock){
        val stored=prefs.getString(key+"_connections",null)?:return@synchronized emptyList()
        val bytes=DeviceSecret.open(alias,stored,uid+":connections")
        try{val a=JSONArray(String(bytes,Charsets.UTF_8));(0 until a.length()).map{val o=a.getJSONObject(it);CloudConnection(o.getString("id"),o.getString("sender"),o.getString("recipient"),"ACCEPTED")}}finally{bytes.fill(0)}
    }
}
class SharedReplayWorker(context:Context,params:WorkerParameters):CoroutineWorker(context,params){
    override suspend fun doWork():Result{
        val uid=inputData.getString("uid")?:return Result.failure()
        val app=FirebaseApp.getApps(applicationContext).firstOrNull{it.name==FirebaseApp.DEFAULT_APP_NAME}?:return Result.success()
        val auth=FirebaseAuth.getInstance(app)
        if(auth.currentUser?.uid!=uid)return Result.success()
        val queue=SharedTaskQueue(applicationContext,uid)
        val repo=CloudCollab(app,uid)
        val rows=try{queue.list()}catch(_:Exception){return Result.failure()}
        for(a in rows.filter{!it.failed}){
            if(auth.currentUser?.uid!=uid)return Result.success()
            try{
                val c=repo.connections().firstOrNull{it.id==a.connection&&it.status=="ACCEPTED"}
                if(c==null){queue.fail(a.id);continue}
                if(a.type=="ASSIGN")repo.assign(c,a.title,a.notes,a.due,a.id)
                else {
                    val t=CloudTask(a.task,"","","","",null,a.state,a.revision,null)
                    repo.transition(c,t,a.next)
                }
                queue.discard(a.id)
            }catch(e:CancellationException){throw e}
            catch(e:FirebaseFirestoreException){
                if(e.code in setOf(FirebaseFirestoreException.Code.PERMISSION_DENIED,FirebaseFirestoreException.Code.NOT_FOUND,FirebaseFirestoreException.Code.INVALID_ARGUMENT,FirebaseFirestoreException.Code.FAILED_PRECONDITION)){queue.fail(a.id);continue}
                return if(runAttemptCount<8)Result.retry() else Result.failure()
            }catch(_:IllegalArgumentException){queue.fail(a.id)}
            catch(_:IllegalStateException){queue.fail(a.id)}
            catch(_:Exception){return if(runAttemptCount<8)Result.retry()else Result.failure()}
        }
        return Result.success()
    }
}
