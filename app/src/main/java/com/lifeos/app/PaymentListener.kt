package com.lifeos.app
import android.app.Notification
import android.content.ComponentName
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import com.lifeos.core.PaymentDirection
import com.lifeos.core.PaymentParser
import com.lifeos.core.PaymentDetection
import java.security.MessageDigest
import kotlinx.coroutines.*

internal val paymentSources=mapOf(
    "com.google.android.apps.nbu.paisa.user" to "Google Pay",
    "com.phonepe.app" to "PhonePe",
    "net.one97.paytm" to "Paytm"
)

/** Joins the visible notification text: title, then the expanded text, falling back to the short text or inbox-style lines. */
internal fun paymentNotificationText(title:CharSequence?,bigText:CharSequence?,text:CharSequence?,lines:Array<CharSequence>?):String{
    val body=bigText?.toString()?.takeIf{it.isNotBlank()}
        ?:text?.toString()?.takeIf{it.isNotBlank()}
        ?:lines?.joinToString(" ").orEmpty()
    return (title?.toString().orEmpty()+" "+body).trim()
}

class PaymentListener:NotificationListenerService(){
    private val scope=CoroutineScope(SupervisorJob()+Dispatchers.IO)
    private val parser=PaymentParser(paymentSources.keys)
    private fun detectionEnabled()=getSharedPreferences("payment_detection",MODE_PRIVATE).getBoolean("enabled",false)
    override fun onListenerConnected(){
        super.onListenerConnected()
        PaymentDiagnostics.connected(this)
        val cutoff=System.currentTimeMillis()-24*60*60*1000L
        runCatching{activeNotifications}.getOrNull()?.filter{it.packageName in paymentSources&&it.postTime>=cutoff}?.forEach{onNotificationPosted(it)}
    }
    override fun onListenerDisconnected(){
        PaymentDiagnostics.disconnected(this)
        // Some OEM battery managers unbind listeners; ask Android to bind again instead of staying silent until reboot.
        runCatching{NotificationListenerService.requestRebind(ComponentName(this,PaymentListener::class.java))}
        super.onListenerDisconnected()
    }
    override fun onNotificationPosted(sbn:StatusBarNotification){
        val label=paymentSources[sbn.packageName]?:return
        // The notification must originate from the installed package UID, not SMS or forwarded text.
        val uid=runCatching{packageManager.getPackageUid(sbn.packageName,0)}.getOrNull()?:return
        if(uid!=sbn.uid)return
        if(!detectionEnabled())return
        PaymentDiagnostics.alertSeen(this,sbn.postTime)
        val extras=sbn.notification.extras
        val text=paymentNotificationText(
            extras.getCharSequence(Notification.EXTRA_TITLE),
            extras.getCharSequence(Notification.EXTRA_BIG_TEXT),
            extras.getCharSequence(Notification.EXTRA_TEXT),
            extras.getCharSequenceArray(Notification.EXTRA_TEXT_LINES))
        val candidate=when(val result=parser.parse(sbn.packageName,text)){
            is PaymentDetection.Detected->result.candidate
            is PaymentDetection.Review->{PaymentDiagnostics.needsManualEntry(this,result.reason);return}
            PaymentDetection.Ignored->{PaymentDiagnostics.outcome(this,PaymentOutcome.NOT_A_PAYMENT);return}
        }
        if(candidate.direction==PaymentDirection.REFUND){PaymentDiagnostics.outcome(this,PaymentOutcome.NOT_A_PAYMENT);return}
        val eventId=MessageDigest.getInstance("SHA-256").digest((sbn.key+":"+sbn.postTime+":"+candidate.direction+":"+candidate.amountPaise).toByteArray()).joinToString(""){"%02x".format(it)}
        scope.launch{
            if(!detectionEnabled())return@launch
            val outcome=try{
                if((application as LifeOSApplication).repository.capturePayment(eventId,label,candidate,sbn.postTime,PaymentCaptureSettings.autoRecord(this@PaymentListener)))PaymentOutcome.ADDED else PaymentOutcome.ALREADY_IN_INBOX
            }catch(e:CancellationException){throw e}catch(_:Exception){PaymentOutcome.SAVE_FAILED /* Do not log sensitive notification data. */}
            PaymentDiagnostics.outcome(this@PaymentListener,outcome)
        }
    }
    override fun onDestroy(){scope.cancel();super.onDestroy()}
}
