package com.lifeos.app

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import androidx.work.*
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.Blob
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.Source
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.security.KeyStore
import java.util.UUID
import java.util.concurrent.TimeUnit
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

internal class VaultSyncConflict:Exception("Cloud snapshot exists on another device or changed")
internal object DeviceSecret {
    @Synchronized private fun key(alias:String):SecretKey {
        val ks=KeyStore.getInstance("AndroidKeyStore").apply{load(null)}
        return (ks.getKey(alias,null) as? SecretKey)?:KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES,"AndroidKeyStore").run{
            init(KeyGenParameterSpec.Builder(alias,KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).setKeySize(256).build());generateKey()
        }
    }
    fun seal(alias:String,plain:ByteArray,aad:String):String{
        val cipher=Cipher.getInstance("AES/GCM/NoPadding");cipher.init(Cipher.ENCRYPT_MODE,key(alias));cipher.updateAAD(aad.toByteArray())
        return Base64.encodeToString(cipher.iv+cipher.doFinal(plain),Base64.NO_WRAP)
    }
    fun open(alias:String,encoded:String,aad:String):ByteArray{
        val bytes=Base64.decode(encoded,Base64.NO_WRAP);require(bytes.size>=29)
        val cipher=Cipher.getInstance("AES/GCM/NoPadding");cipher.init(Cipher.DECRYPT_MODE,key(alias),GCMParameterSpec(128,bytes.copyOfRange(0,12)));cipher.updateAAD(aad.toByteArray())
        return cipher.doFinal(bytes,12,bytes.size-12)
    }
}
internal class CloudVault(private val context:Context){
    companion object{private val uploadMutex=Mutex()}
    private val prefs=context.getSharedPreferences("cloud_vault",Context.MODE_PRIVATE)
    private val app get()=FirebaseApp.getApps(context).firstOrNull{it.name==FirebaseApp.DEFAULT_APP_NAME}?:error("Firebase not configured")
    private val auth get()=FirebaseAuth.getInstance(app)
    private val alias="lifeos.cloud.recovery.v1"
    val owner get()=prefs.getString("owner",null)
    val enabled get()=prefs.getBoolean("enabled",false)
    val status get()=prefs.getString("status","Not scheduled")!!
    private fun device():String=prefs.getString("device",null)?:UUID.randomUUID().toString().also{check(prefs.edit().putString("device",it).commit())}
    fun enable(uid:String,password:CharArray){
        require(auth.currentUser?.uid==uid && password.size in 12..256)
        require(owner==null || owner==uid){"Vault is bound to another account"}
        val existing=prefs.getString("secret",null)
        if(existing!=null){
            val prior=DeviceSecret.open(alias,existing,uid)
            try{require(prior.contentEquals(String(password).toByteArray())){"Use original recovery password"}}finally{prior.fill(0)}
        }else{
            val bytes=String(password).toByteArray()
            try{check(prefs.edit().putString("owner",uid).putString("secret",DeviceSecret.seal(alias,bytes,uid)).commit())}finally{bytes.fill(0)}
        }
        device()
        check(prefs.edit().putBoolean("enabled",true).putString("status","Scheduled").commit())
        val constraints=Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()
        WorkManager.getInstance(context).enqueueUniquePeriodicWork("lifeos-vault-periodic",ExistingPeriodicWorkPolicy.KEEP,
            PeriodicWorkRequestBuilder<VaultSyncWorker>(12,TimeUnit.HOURS).setConstraints(constraints).build())
        schedule()
    }
    fun schedule(){
        WorkManager.getInstance(context).enqueueUniqueWork("lifeos-vault-now",ExistingWorkPolicy.KEEP,
            OneTimeWorkRequestBuilder<VaultSyncWorker>().setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()).build())
    }
    fun disable(){
        prefs.edit().putBoolean("enabled",false).putString("status","Paused").commit()
        WorkManager.getInstance(context).cancelUniqueWork("lifeos-vault-periodic")
        WorkManager.getInstance(context).cancelUniqueWork("lifeos-vault-now")
    }
    suspend fun upload()=uploadMutex.withLock {
        val uid=owner?:return@withLock
        if(!enabled||auth.currentUser?.uid!=uid)return@withLock
        val encoded=prefs.getString("secret",null)?:error("Recovery key unavailable")
        val bytes=DeviceSecret.open(alias,encoded,uid)
        val password=String(bytes,Charsets.UTF_8).toCharArray();bytes.fill(0)
        val blob=try{(context.applicationContext as LifeOSApplication).repository.backup.export(password)}finally{password.fill(' ')}
        try{
            require(blob.size<=700000){"Snapshot too large for free single-document backup"}
            val db=CloudStore.get(app);val ref=db.collection("vault_backups").document(uid)
            val dev=device();val expected=prefs.getLong("revision",0)
            val operation=prefs.getString("operation",null)?:UUID.randomUUID().toString().also{check(prefs.edit().putString("operation",it).commit())}
            val newRev=db.runTransaction{tx->
                check(enabled && auth.currentUser?.uid==uid && owner==uid)
                val old=tx.get(ref)
                val rev=old.getLong("revision")?:0L
                if(old.exists()&&old.getString("device")==dev&&old.getString("operation")==operation&&rev==expected+1)return@runTransaction rev
                if(rev!=expected||(old.exists()&&old.getString("device")!=dev))throw VaultSyncConflict()
                tx.set(ref,mapOf("ciphertext" to Blob.fromBytes(blob),"revision" to rev+1,"device" to dev,"operation" to operation,"updatedAt" to FieldValue.serverTimestamp()))
                rev+1
            }.await()
            check(prefs.edit().putLong("revision",newRev).remove("operation").putString("status","Encrypted snapshot uploaded").commit())
        }finally{blob.fill(0)}
    }
    suspend fun restore(uid:String,password:CharArray){
        require(auth.currentUser?.uid==uid && (owner==null||owner==uid))
        val snapshot=CloudStore.get(app).collection("vault_backups").document(uid).get(Source.SERVER).await()
        check(auth.currentUser?.uid==uid)
        val blob=snapshot.getBlob("ciphertext")?.toBytes()?:error("No backup")
        try{(context.applicationContext as LifeOSApplication).repository.backup.restore(blob,password)}finally{blob.fill(0)}
        // Restoring never grants this device writer ownership or overwrites a cloud snapshot.
    }
    fun recordStatus(value:String){prefs.edit().putString("status",value).apply()}
}
class VaultSyncWorker(context:Context,params:WorkerParameters):CoroutineWorker(context,params){
    override suspend fun doWork():Result{
        val vault=CloudVault(applicationContext)
        if(!vault.enabled)return Result.success()
        return try{vault.upload();Result.success()}
        catch(e:CancellationException){throw e}
        catch(e:Exception){vault.recordStatus("Upload paused or unavailable; check account, size and cloud revision.");if(runAttemptCount<3)Result.retry() else Result.failure()}
    }
}
