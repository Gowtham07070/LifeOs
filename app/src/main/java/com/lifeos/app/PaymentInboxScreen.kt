package com.lifeos.app

import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lifeos.core.Money
import kotlinx.coroutines.*

@Composable internal fun PaymentInboxScreen(repo:LifeRepository){
    val context=LocalContext.current
    val prefs=remember{context.getSharedPreferences("payment_detection",android.content.Context.MODE_PRIVATE)}
    var enabled by remember{mutableStateOf(prefs.getBoolean("enabled",false))}
    var access by remember{mutableStateOf(LifePermissions.payment(context))}
    var diagnostics by remember{mutableStateOf(PaymentDiagnostics.snapshot(context))}
    val rows by repo.detectedPayments.collectAsStateWithLifecycle(initialValue=emptyList())
    val lifecycle=LocalLifecycleOwner.current.lifecycle
    // Android can revoke notification access (or an OEM can unbind the listener) while the switch stays on, so re-check on every return.
    DisposableEffect(lifecycle){
        val observer=LifecycleEventObserver{_,event->if(event==Lifecycle.Event.ON_RESUME){access=LifePermissions.payment(context);enabled=prefs.getBoolean("enabled",false);diagnostics=PaymentDiagnostics.snapshot(context)}}
        lifecycle.addObserver(observer)
        onDispose{lifecycle.removeObserver(observer)}
    }
    LaunchedEffect(rows){diagnostics=PaymentDiagnostics.snapshot(context)}
    val scope=rememberCoroutineScope()
    var busy by remember{mutableStateOf<String?>(null)}
    var error by remember{mutableStateOf("")}
    var showHistory by remember{mutableStateOf(false)}
    val notes=remember{mutableStateMapOf<String,String>()}
    val pending=rows.filter{it.status=="PENDING"||it.status=="CONFLICT"}
    val history=rows.filterNot{it.status=="PENDING"||it.status=="CONFLICT"}
    fun submit(row:DetectedPayment,approve:Boolean){
        if(busy!=null)return
        busy=row.id;error=""
        val note=notes[row.id].orEmpty()
        scope.launch{
            try{repo.reviewPayment(row.id,approve,note);notes.remove(row.id)}
            catch(e:CancellationException){throw e}
            catch(_:Exception){error="Unable to save this decision. Refresh and try again."}
            finally{busy=null}
        }
    }
    Column(verticalArrangement=Arrangement.spacedBy(12.dp)){
        Text("Payment inbox",style=MaterialTheme.typography.headlineSmall)
        Text("Review detected payments. Approve only if you recognize the transaction. Rejected alerts never affect your balance.",style=MaterialTheme.typography.bodyMedium)
        Row(verticalAlignment=Alignment.CenterVertically){
            Column(Modifier.weight(1f)){
                Text("Automatic detection",style=MaterialTheme.typography.titleSmall)
                Text(when{
                    !enabled->"Detection is off"
                    !access->"Notification access is off, so no payment alerts reach LifeOS"
                    !diagnostics.listenerConnected->"Waiting for Android to connect payment detection"
                    else->"Listening for Google Pay, PhonePe and Paytm alerts"
                },style=MaterialTheme.typography.bodySmall,color=if(enabled&&(!access||!diagnostics.listenerConnected))MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Switch(checked=enabled,onCheckedChange={enabled=it;prefs.edit().putBoolean("enabled",it).apply()})
        }
        StudioSecondary(onClick={try{context.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))}catch(_:Exception){error="Open Android notification access in Settings."}}){Text(if(access)"Manage notification access" else "Allow notification access")}
        if(enabled&&access&&!diagnostics.listenerConnected)Text("If this does not change after a minute, turn LifeOS notification access off and on again. Some phones also need Autostart allowed and battery restrictions removed for LifeOS.",style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
        if(enabled)PaymentDetectionToday(diagnostics)
        Row(verticalAlignment=Alignment.CenterVertically){
            Text("Needs review",style=MaterialTheme.typography.titleMedium,modifier=Modifier.weight(1f))
            Text(pending.size.toString(),color=MaterialTheme.colorScheme.primary,style=MaterialTheme.typography.titleMedium)
        }
        if(pending.isEmpty())StudioCard(Modifier.fillMaxWidth()){Column(Modifier.padding(18.dp)){Text("You're all caught up",style=MaterialTheme.typography.titleMedium);Text("New detected payments will appear here.",style=MaterialTheme.typography.bodySmall)}}
        pending.forEach{r->key(r.id){
            val debit=r.direction=="DEBIT"
            val conflict=r.status=="CONFLICT"
            StudioCard(Modifier.fillMaxWidth(),shape=RoundedCornerShape(20.dp),colors=CardDefaults.cardColors(containerColor=MaterialTheme.colorScheme.surfaceContainer)){
                Column(Modifier.padding(16.dp),verticalArrangement=Arrangement.spacedBy(12.dp)){
                    Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(11.dp)){
                        StudioIcon(R.drawable.nav_wallet)
                        Column(Modifier.weight(1f)){
                            Text(r.source,style=MaterialTheme.typography.titleMedium)
                            Text(if(debit)"Outgoing payment" else "Incoming payment",style=MaterialTheme.typography.bodySmall)
                        }
                        Text((if(debit)"−" else "+")+Money.display(r.amountPaise),style=MaterialTheme.typography.headlineMedium,color=if(debit)MaterialTheme.colorScheme.error else Color(0xff72c79c))
                    }
                    Text(if(conflict)"Conflicting transaction reference — approval blocked" else "Awaiting your approval",style=MaterialTheme.typography.labelMedium,color=if(conflict)MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary)
                    if(!conflict)OutlinedTextField(value=notes[r.id].orEmpty(),onValueChange={notes[r.id]=it.take(200)},label={Text("Note (optional)")},placeholder={Text("e.g. Lunch, salary")},modifier=Modifier.fillMaxWidth(),maxLines=3,enabled=busy==null,supportingText={Text("Saved as the transaction description if approved.")})
                    Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(8.dp)){
                        StudioSecondary(onClick={submit(r,false)},enabled=busy==null,modifier=Modifier.weight(1f)){Text("Reject")}
                        StudioButton(onClick={submit(r,true)},enabled=busy==null&&!conflict&&r.direction in setOf("DEBIT","CREDIT"),modifier=Modifier.weight(1f)){Text("Approve")}
                    }
                }
            }
        }}
        Text("Approved payments are manually confirmed, not bank-verified. Alerts without references may be duplicated across separate notifications; check existing entries before approving.",style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
        if(history.isNotEmpty()){
            TextButton(onClick={showHistory=!showHistory}){Text(if(showHistory)"Hide reviewed payments" else "Reviewed payments ("+history.size+")")}
            if(showHistory)history.forEach{r->StudioCard(Modifier.fillMaxWidth()){Column(Modifier.padding(14.dp),verticalArrangement=Arrangement.spacedBy(4.dp)){
                Text(r.source+" · "+(if(r.direction=="DEBIT")"Debit" else "Credit"),style=MaterialTheme.typography.titleMedium)
                Text(Money.display(r.amountPaise))
                Text(when(r.status){"MANUAL_APPROVED"->"Approved manually";"RECORDED"->"Recorded · statement matched";"DISMISSED"->"Rejected";else->r.status},style=MaterialTheme.typography.labelMedium)
            }}}
        }
        if(error.isNotBlank())Text(error,color=MaterialTheme.colorScheme.error)
    }
}

/** Today's detection counts, so a missing expense can be traced to "no alert arrived", "alert not understood" or "waiting for approval". */
@Composable private fun PaymentDetectionToday(d:PaymentDiagnosticSnapshot){
    StudioCard(Modifier.fillMaxWidth()){
        Column(Modifier.padding(16.dp),verticalArrangement=Arrangement.spacedBy(6.dp)){
            Text("Today's detection",style=MaterialTheme.typography.titleSmall)
            if(d.alertsSeen==0){
                Text("No alerts from Google Pay, PhonePe or Paytm have reached LifeOS today.",style=MaterialTheme.typography.bodySmall)
            }else{
                DetectionRow("Payment app alerts seen",d.alertsSeen)
                DetectionRow("Added below for approval",d.addedToInbox)
                if(d.alreadyInInbox>0)DetectionRow("Already in the inbox",d.alreadyInInbox)
                if(d.notPayments>0)DetectionRow("Not a completed payment",d.notPayments)
                if(d.manualTotal>0){
                    DetectionRow("Could not be read automatically",d.manualTotal,MaterialTheme.colorScheme.error)
                    d.needsManualEntry.forEach{(reason,count)->Text("· "+reason+" ("+count+")",style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)}
                    Text("Add these from the ledger with the amount shown in the payment app.",style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
                }
                if(d.saveFailures>0)DetectionRow("Could not be saved",d.saveFailures,MaterialTheme.colorScheme.error)
            }
            Text("Counts only. LifeOS does not keep the text of your notifications.",style=MaterialTheme.typography.labelSmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable private fun DetectionRow(label:String,count:Int,color:Color=MaterialTheme.colorScheme.onSurface){
    Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){
        Text(label,style=MaterialTheme.typography.bodySmall,modifier=Modifier.weight(1f))
        Text(count.toString(),style=MaterialTheme.typography.labelLarge,color=color)
    }
}
