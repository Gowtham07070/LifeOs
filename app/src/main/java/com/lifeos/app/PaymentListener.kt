package com.lifeos.app
import android.app.Notification
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import com.lifeos.core.PaymentParser
import com.lifeos.core.PaymentDetection
import java.security.MessageDigest
import kotlinx.coroutines.*

internal val paymentSources=mapOf(
    "com.google.android.apps.nbu.paisa.user" to "Google Pay",
    "com.phonepe.app" to "PhonePe",
    "net.one97.paytm" to "Paytm"
)
class PaymentListener:NotificationListenerService(){
    private val scope=CoroutineScope(SupervisorJob()+Dispatchers.IO)
    private val parser=PaymentParser(paymentSources.keys)
    override fun onListenerConnected(){
        super.onListenerConnected()
        val cutoff=System.currentTimeMillis()-24*60*60*1000L
        runCatching{activeNotifications}.getOrNull()?.filter{it.packageName in paymentSources&&it.postTime>=cutoff}?.forEach{onNotificationPosted(it)}
    }
    override fun onNotificationPosted(sbn:StatusBarNotification){
        val label=paymentSources[sbn.packageName]?:return
        // The notification must originate from the installed package UID, not SMS or forwarded text.
        val uid=runCatching{packageManager.getPackageUid(sbn.packageName,0)}.getOrNull()?:return
        if(uid!=sbn.uid)return
        if(!getSharedPreferences("payment_detection",MODE_PRIVATE).getBoolean("enabled",false))return
        val extras=sbn.notification.extras
        val body=extras.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString()
            ?:extras.getCharSequence(Notification.EXTRA_TEXT)?.toString().orEmpty()
        val title=extras.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty()
        val result=parser.parse(sbn.packageName,(title+" "+body).trim()) as? PaymentDetection.Detected?:return
        if(result.candidate.direction==com.lifeos.core.PaymentDirection.REFUND)return
        val eventId=MessageDigest.getInstance("SHA-256").digest((sbn.key+":"+sbn.postTime+":"+result.candidate.direction+":"+result.candidate.amountPaise).toByteArray()).joinToString(""){"%02x".format(it)}
        scope.launch{
            if(getSharedPreferences("payment_detection",MODE_PRIVATE).getBoolean("enabled",false)){
                try{(application as LifeOSApplication).repository.capturePayment(eventId,label,result.candidate,sbn.postTime)}
                catch(e:CancellationException){throw e}catch(_:Exception){/* Do not log sensitive notification data. */}
            }
        }
    }
    override fun onDestroy(){scope.cancel();super.onDestroy()}
}
