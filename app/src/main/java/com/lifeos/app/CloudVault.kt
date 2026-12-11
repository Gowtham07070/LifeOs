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
import com.lifeos.core.BackupCipher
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

internal class VaultSyncConflict:Exception("Both local and remote snapshots changed; export local backup before reconciliation")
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
        fun authorized()=enabled&&auth.currentUser?.uid==uid&&owner==uid
        if(!authorized())return@withLock
        val encoded=prefs.getString("secret",null)?:error("Recovery key unavailable")
        val bytes=DeviceSecret.open(alias,encoded,uid)
        val password=String(bytes,Charsets.UTF_8).toCharArray();bytes.fill(0)
        val backup=(context.applicationContext as LifeOSApplication).repository.backup
        val local=backup.snapshotBytes()
        try{
            val digest=backup.digest(local)
            val db=CloudStore.get(app);val ref=db.collection("vault_backups").document(uid)
            val dev=device()
            var expected=prefs.getLong("revision",0)
            var baseline=prefs.getString("baseline",null)
            val remote=ref.get(Source.SERVER).await()
            check(authorized())
            val revision=remote.getLong("revision")?:0L
            val remoteBlob=remote.getBlob("ciphertext")?.toBytes()
            try{
                if(remote.exists()){
                    require(remoteBlob!=null)
                    if(revision!=expected || baseline==null){
                        val plain=BackupCipher.decrypt(remoteBlob,password)
                        val remoteDigest=try{backup.digest(plain)}finally{plain.fill(0)}
                        val pending=prefs.getString("operation",null)
                        if(digest==remoteDigest){
                            baseline=digest;expected=revision
                            check(prefs.edit().putLong("revision",revision).putString("baseline",digest).remove("operation").remove("operationDigest").commit())
                        }else if(pending!=null&&remote.getString("operation")==pending&&remoteDigest==prefs.getString("operationDigest",null)){
                            baseline=remoteDigest;expected=revision
                            check(prefs.edit().putLong("revision",revision).putString("baseline",remoteDigest).remove("operation").remove("operationDigest").commit())
                        }else if(baseline!=null&&digest==baseline&&revision>expected){
                            val imported=backup.importSnapshot(remoteBlob,password,digest){authorized()}
                            check(prefs.edit().putLong("revision",revision).putString("baseline",imported).remove("operation").remove("operationDigest").putString("status","Encrypted cloud changes applied").commit())
                            return@withLock
                        }else throw VaultSyncConflict()
                    }
                }else if(expected!=0L||baseline!=null)throw VaultSyncConflict()
                if(remote.exists()&&baseline==digest){
                    prefs.edit().putString("status","Up to date").apply()
                    return@withLock
                }
                val encrypted=BackupCipher.encrypt(local,password)
                try{
                    require(encrypted.size<=700000){"Snapshot too large for single-document sync"}
                    val operation=UUID.randomUUID().toString()
                    check(prefs.edit().putString("operation",operation).putString("operationDigest",digest).commit())
                    val newRev=db.runTransaction{tx->
                        check(authorized())
                        val old=tx.get(ref);val current=old.getLong("revision")?:0L
                        if(current!=expected)throw VaultSyncConflict()
                        tx.set(ref,mapOf("ciphertext" to Blob.fromBytes(encrypted),"revision" to current+1,"device" to dev,"operation" to operation,"updatedAt" to FieldValue.serverTimestamp()))
                        current+1
                    }.await()
                    check(prefs.edit().putLong("revision",newRev).putString("baseline",digest).remove("operation").remove("operationDigest").putString("status","Encrypted changes synced").commit())
                }finally{encrypted.fill(0)}
            }finally{remoteBlob?.fill(0)}
        }finally{local.fill(0);password.fill(' ')}
    }
    suspend fun restore(uid:String,password:CharArray)=uploadMutex.withLock {
        require(auth.currentUser?.uid==uid&&(owner==null||owner==uid))
        val snapshot=CloudStore.get(app).collection("vault_backups").document(uid).get(Source.SERVER).await()
        check(auth.currentUser?.uid==uid)
        val blob=snapshot.getBlob("ciphertext")?.toBytes()?:error("No backup")
        try{
            val imported=(context.applicationContext as LifeOSApplication).repository.backup.importSnapshot(blob,password,null){auth.currentUser?.uid==uid&&(owner==null||owner==uid)}
            check(prefs.edit().putString("owner",uid).putLong("revision",snapshot.getLong("revision")!!).putString("baseline",imported).remove("operation").remove("operationDigest").putString("status","Cloud snapshot restored; enable sync to continue").commit())
        }finally{blob.fill(0)}
    }
    fun recordStatus(value:String){prefs.edit().putString("status",value).apply()}
}
class VaultSyncWorker(context:Context,params:WorkerParameters):CoroutineWorker(context,params){
    override suspend fun doWork():Result{
        val vault=CloudVault(applicationContext)
        if(!vault.enabled)return Result.success()
        return try{vault.upload();Result.success()}
        catch(e:CancellationException){throw e}
        catch(e:VaultSyncConflict){vault.recordStatus("Conflict: local and cloud snapshots differ. Neither was overwritten. Export local backup before reconciliation.");Result.failure()}
        catch(e:Exception){vault.recordStatus("Sync paused or unavailable; check account, password, size and cloud revision.");if(runAttemptCount<3)Result.retry() else Result.failure()}
    }
}
