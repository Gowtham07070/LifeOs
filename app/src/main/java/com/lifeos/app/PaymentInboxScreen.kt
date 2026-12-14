@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package com.lifeos.app

import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.layout.*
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
import com.lifeos.core.EntryKind
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.first
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

/** What the person chose for a captured payment before approving it. */
private data class CaptureDraft(val title: String = "", val category: String = "Other", val accountId: String? = null)

private val TimeLabel = DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT)

/**
 * Captured payments: every Google Pay, PhonePe and Paytm alert waits here, already filled in,
 * until it is approved into the ledger or rejected. Nothing reaches the ledger without Approve.
 */
@Composable internal fun PaymentInboxScreen(repo:LifeRepository){
    val context=LocalContext.current
    val prefs=remember{context.getSharedPreferences("payment_detection",android.content.Context.MODE_PRIVATE)}
    var enabled by remember{mutableStateOf(prefs.getBoolean("enabled",false))}
    var access by remember{mutableStateOf(LifePermissions.payment(context))}
    var diagnostics by remember{mutableStateOf(PaymentDiagnostics.snapshot(context))}
    val rows by repo.detectedPayments.collectAsStateWithLifecycle(initialValue=emptyList())
    val accounts by repo.accounts.collectAsStateWithLifecycle(initialValue=emptyList())
    val lifecycle=LocalLifecycleOwner.current.lifecycle
    // Android can revoke notification access (or an OEM can unbind the listener) while the switch stays on, so re-check on every return.
    DisposableEffect(lifecycle){
        val observer=LifecycleEventObserver{_,event->if(event==Lifecycle.Event.ON_RESUME){access=LifePermissions.payment(context);enabled=prefs.getBoolean("enabled",false);diagnostics=PaymentDiagnostics.snapshot(context)}}
        lifecycle.addObserver(observer)
        onDispose{lifecycle.removeObserver(observer)}
    }
    LaunchedEffect(rows){diagnostics=PaymentDiagnostics.snapshot(context)}
    val scope=rememberCoroutineScope()
    var busy by remember{mutableStateOf(false)}
    var error by remember{mutableStateOf("")}
    var done by remember{mutableStateOf("")}
    var showHistory by remember{mutableStateOf(false)}
    var showDetails by remember{mutableStateOf(false)}
    var confirmAll by remember{mutableStateOf(false)}
    var editing by remember{mutableStateOf<String?>(null)}
    val drafts=remember{mutableStateMapOf<String,CaptureDraft>()}
    val zone=remember{ZoneId.systemDefault()}
    val today=LocalDate.now(zone)
    val pending=rows.filter{it.status in awaitingReviewStatuses}
    val approvable=pending.filter{it.status in setOf("PENDING","CAPTURED")&&it.direction in setOf("DEBIT","CREDIT")}
    val history=rows.filterNot{it.status in awaitingReviewStatuses}
    val approvedToday=history.filter{it.status in setOf("MANUAL_APPROVED","RECORDED")&&Instant.ofEpochMilli(it.detectedAt).atZone(zone).toLocalDate()==today}

    fun defaultTitle(r:DetectedPayment)=r.source+(if(r.direction=="DEBIT")" payment" else " receipt")
    fun kindOf(r:DetectedPayment)=if(r.direction=="DEBIT")EntryKind.EXPENSE else EntryKind.INCOME

    /** Approves one payment, then applies the category and account the person picked. Returns a short summary. */
    suspend fun approve(r:DetectedPayment):String{
        val draft=drafts[r.id]?:CaptureDraft()
        repo.reviewPayment(r.id,true,draft.title)
        drafts.remove(r.id)
        val title=draft.title.trim().ifBlank{defaultTitle(r)}
        if(draft.category!="Other"||draft.accountId!=null){
            val ledgerId=repo.detectedPayments.first().firstOrNull{it.id==r.id}?.ledgerId
            val entry=ledgerId?.let{id->repo.expenses.first().firstOrNull{it.id==id}}
            try{
                checkNotNull(entry)
                repo.saveEntry(entry,entry.title,java.math.BigDecimal.valueOf(entry.amountPaise,2).toPlainString(),kindOf(r),draft.category,draft.accountId)
            }catch(e:CancellationException){throw e}catch(_:Exception){
                return "$title was approved, but its category and account couldn't be saved. Tap it in the ledger to set them."
            }
            return "$title approved, added to ${draft.category}."
        }
        return "$title approved, added to your ledger."
    }
    fun act(block:suspend()->Unit){
        if(busy)return
        busy=true;error="";done=""
        scope.launch{
            try{block()}catch(e:CancellationException){throw e}catch(_:Exception){error="Unable to save this decision. It may have changed; check the list and try again."}finally{busy=false}
        }
    }

    if(confirmAll){
        AlertDialog(onDismissRequest={if(!busy)confirmAll=false},
            title={Text(if(approvable.size==1)"Approve 1 payment?" else "Approve all ${approvable.size} payments?")},
            text={Text("Each one is added to your ledger as it is filled in now. Payments flagged as possible duplicates stay here for you to check.")},
            confirmButton={TextButton(enabled=!busy,onClick={
                confirmAll=false
                val batch=approvable.toList()
                act{
                    var ok=0;var failed=0
                    for(r in batch){try{approve(r);ok++}catch(e:CancellationException){throw e}catch(_:Exception){failed++}}
                    done=if(ok==1)"1 payment approved." else "$ok payments approved."
                    if(failed>0)error=if(failed==1)"1 payment couldn't be approved. It is still in the list." else "$failed payments couldn't be approved. They are still in the list."
                }
            }){Text("Approve all")}},
            dismissButton={TextButton(enabled=!busy,onClick={confirmAll=false}){Text("Cancel")}})
    }

    Column(verticalArrangement=Arrangement.spacedBy(14.dp)){
        StudioCard(Modifier.fillMaxWidth()){Column(Modifier.padding(16.dp),verticalArrangement=Arrangement.spacedBy(10.dp)){
            Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(12.dp)){
                StudioIcon(R.drawable.nav_wallet,tone=if(enabled&&access)Tone.WIN else Tone.GOLD)
                Column(Modifier.weight(1f)){
                    Text(if(enabled)"Capturing Google Pay, PhonePe and Paytm" else "Payment capture is off",style=MaterialTheme.typography.titleMedium)
                    val warning=enabled&&(!access||!diagnostics.listenerConnected)
                    Text(when{
                        !enabled->"Turn it on to catch payments without typing them."
                        !access->"Notification access is off, so no payment alerts reach LifeOS."
                        !diagnostics.listenerConnected->"Waiting for Android to connect payment capture."
                        else->"Each payment waits here until you approve it."
                    },style=MaterialTheme.typography.bodySmall,color=if(warning)MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Switch(checked=enabled,onCheckedChange={enabled=it;prefs.edit().putBoolean("enabled",it).apply()})
            }
            if(enabled){
                Row(Modifier.fillMaxWidth()){
                    CaptureCount(pending.size,"to approve",Modifier.weight(1f))
                    CaptureCount(approvedToday.size,"approved today",Modifier.weight(1f))
                    CaptureCount(diagnostics.alreadyInInbox,if(diagnostics.alreadyInInbox==1)"duplicate skipped" else "duplicates skipped",Modifier.weight(1f))
                }
            }
            if(enabled&&!access)StudioAccent(onClick={try{context.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))}catch(_:Exception){error="Open Android settings and search for Notification access."}},small=true){Text("Allow notification access")}
            if(enabled&&access&&!diagnostics.listenerConnected)Text("If this doesn't change after a minute, turn LifeOS notification access off and on again. Some phones also need Autostart allowed and battery limits removed for LifeOS.",style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
            if(enabled)TextButton(onClick={showDetails=!showDetails},contentPadding=PaddingValues(0.dp)){Text(if(showDetails)"Hide today's capture details" else "Today's capture details")}
        }}
        if(enabled&&showDetails)PaymentDetectionToday(diagnostics)

        Row(verticalAlignment=Alignment.CenterVertically){
            Text("To approve",style=MaterialTheme.typography.headlineSmall,modifier=Modifier.weight(1f))
            if(approvable.size>1)StudioSecondary(onClick={confirmAll=true},enabled=!busy,small=true){Text("Approve all ${approvable.size}")}
        }
        if(done.isNotBlank())Text(done,style=MaterialTheme.typography.bodyMedium,color=Life.tones.winText)
        if(error.isNotBlank())Text(error,style=MaterialTheme.typography.bodyMedium,color=MaterialTheme.colorScheme.error)
        if(pending.isEmpty())StudioCard(Modifier.fillMaxWidth()){Column(Modifier.padding(18.dp),verticalArrangement=Arrangement.spacedBy(4.dp)){
            Text("Nothing to approve",style=MaterialTheme.typography.titleMedium)
            Text(if(enabled)"New payments from your apps will show up here." else "Turn on payment capture above, or add entries yourself from the ledger.",style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
        }}
        pending.forEach{r->key(r.id){
            val debit=r.direction=="DEBIT"
            val conflict=r.status=="CONFLICT"
            val draft=drafts[r.id]?:CaptureDraft()
            val open=editing==r.id
            StudioCard(Modifier.fillMaxWidth()){Column(Modifier.padding(16.dp),verticalArrangement=Arrangement.spacedBy(10.dp)){
                Row(verticalAlignment=Alignment.CenterVertically){
                    StudioTag((if(debit)"Paid out, " else "Came in, ")+r.source,if(debit)Tone.GOLD else Tone.WIN)
                    Spacer(Modifier.weight(1f))
                    Text(Instant.ofEpochMilli(r.detectedAt).atZone(zone).let{if(it.toLocalDate()==today)it.toLocalTime().format(TimeLabel) else displayDate(it.toLocalDate().toString())},
                        style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Row(verticalAlignment=Alignment.CenterVertically){
                    Text(draft.title.ifBlank{defaultTitle(r)},style=MaterialTheme.typography.titleMedium,modifier=Modifier.weight(1f))
                    Text((if(debit)"−" else "+")+Inr.format(r.amountPaise),style=MoneyStyle.copy(fontSize=MaterialTheme.typography.headlineMedium.fontSize),
                        color=if(debit)MaterialTheme.colorScheme.onSurface else Life.tones.winText)
                }
                if(conflict){
                    StudioTag("Possible duplicate",Tone.RED)
                    Text("Another payment has the same reference. Reject the one that's wrong, and the other can be approved.",style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
                }else{
                    FlowRow(horizontalArrangement=Arrangement.spacedBy(6.dp),verticalArrangement=Arrangement.spacedBy(6.dp)){
                        StudioChip(selected=false,enabled=!busy,onClick={editing=if(open)null else r.id},label={Text(draft.category)})
                        StudioChip(selected=false,enabled=!busy,onClick={editing=if(open)null else r.id},label={Text(accounts.firstOrNull{it.id==draft.accountId}?.name?:"No account")})
                        StudioChip(selected=open,enabled=!busy,onClick={editing=if(open)null else r.id},label={Text(if(open)"Done" else "Edit")})
                    }
                    if(open){
                        OutlinedTextField(draft.title,{drafts[r.id]=draft.copy(title=it.take(200))},label={Text("What was it for?")},placeholder={Text(defaultTitle(r))},singleLine=true,enabled=!busy,modifier=Modifier.fillMaxWidth())
                        if(debit)FlowRow(horizontalArrangement=Arrangement.spacedBy(6.dp),verticalArrangement=Arrangement.spacedBy(2.dp)){
                            ExpenseCategories.forEach{c->StudioChip(selected=draft.category==c,enabled=!busy,onClick={drafts[r.id]=draft.copy(category=c)},label={Text(c)})}
                        } else FlowRow(horizontalArrangement=Arrangement.spacedBy(6.dp),verticalArrangement=Arrangement.spacedBy(2.dp)){
                            IncomeCategories.forEach{c->StudioChip(selected=draft.category==c,enabled=!busy,onClick={drafts[r.id]=draft.copy(category=c)},label={Text(c)})}
                        }
                        AccountPicker("Account",accounts,draft.accountId,allowUnassigned=true,enabled=!busy){drafts[r.id]=draft.copy(accountId=it)}
                    }
                }
                Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(8.dp)){
                    if(!conflict)StudioButton(onClick={act{done=approve(r);if(editing==r.id)editing=null}},enabled=!busy&&r.direction in setOf("DEBIT","CREDIT"),modifier=Modifier.weight(1f)){Text("Approve")}
                    StudioOutline(onClick={act{repo.reviewPayment(r.id,false);drafts.remove(r.id);done=defaultTitle(r)+" rejected. It won't reach your ledger."}},enabled=!busy,modifier=Modifier.weight(1f)){Text("Reject")}
                }
            }}
        }}
        Text("Approving confirms a payment you recognise. LifeOS reads the alert from your payment app; it doesn't check with your bank.",style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
        if(history.isNotEmpty()){
            TextButton(onClick={showHistory=!showHistory}){Text(if(showHistory)"Hide reviewed payments" else "Reviewed payments (${history.size})")}
            if(showHistory)StudioCard(Modifier.fillMaxWidth()){Column(Modifier.padding(horizontal=14.dp,vertical=4.dp)){
                history.take(50).forEachIndexed{i,r->
                    if(i>0)HorizontalDivider(color=MaterialTheme.colorScheme.outlineVariant)
                    StudioRow(r.source+(if(r.direction=="DEBIT")", paid out" else ", came in"),
                        when(r.status){"MANUAL_APPROVED"->"Approved";"RECORDED"->"Recorded, statement matched";"DISMISSED"->"Rejected";else->r.status}+", "+displayDate(Instant.ofEpochMilli(r.detectedAt).atZone(zone).toLocalDate().toString()),
                        (if(r.direction=="DEBIT")"−" else "+")+Inr.format(r.amountPaise),R.drawable.nav_wallet,
                        tone=if(r.status=="DISMISSED")Tone.PRIMARY else Tone.WIN)
                }
            }}
        }
    }
}

@Composable private fun CaptureCount(value:Int,label:String,modifier:Modifier){
    Column(modifier){
        Text(value.toString(),style=MoneyStyle.copy(fontSize=MaterialTheme.typography.headlineSmall.fontSize))
        Text(label,style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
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
