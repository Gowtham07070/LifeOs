@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package com.lifeos.app
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import com.lifeos.core.StatementEvidence
import com.lifeos.core.StatementMatcher
import com.lifeos.core.PaymentCandidate
import com.lifeos.core.PaymentDirection
import android.content.ComponentName
import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lifeos.core.Money
import kotlinx.coroutines.*

@Composable internal fun PaymentInboxScreen(repo:LifeRepository){
    val context=LocalContext.current
    val prefs=remember{context.getSharedPreferences("payment_detection",android.content.Context.MODE_PRIVATE)}
    var enabled by remember{mutableStateOf(prefs.getBoolean("enabled",false))}
    val rows by repo.detectedPayments.collectAsStateWithLifecycle(initialValue=emptyList())
    val accounts by repo.accounts.collectAsStateWithLifecycle(initialValue=emptyList())
    var selected by remember{mutableStateOf<DetectedPayment?>(null)}
    var title by remember{mutableStateOf("")};var account by remember{mutableStateOf<String?>(null)}
    var category by remember{mutableStateOf("Other")};var busy by remember{mutableStateOf(false)}
    var error by remember{mutableStateOf("")}
    val scope=rememberCoroutineScope()
    var evidence by remember{mutableStateOf<StatementEvidence?>(null)}
    var evidenceConfirmed by remember{mutableStateOf(false)}
    var manualReference by remember{mutableStateOf("")}
    fun submit(block:suspend()->Unit){if(busy)return;busy=true;error="";scope.launch{try{block()}catch(e:CancellationException){throw e}catch(_:Exception){error="Unable to update this payment."}finally{busy=false}}}
    val picker=rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()){uri->
        val row=selected
        val reference=row?.reference?:manualReference.trim()
        evidence=null;evidenceConfirmed=false
        if(uri!=null&&row!=null)submit{
            val records=withContext(Dispatchers.IO){
                val text=context.contentResolver.openInputStream(uri)?.bufferedReader()?.use{reader->
                    val buf=CharArray(4096);val out=StringBuilder()
                    while(true){val n=reader.read(buf);if(n<0)break;require(out.length+n<=1000000);out.append(buf,0,n)}
                    out.toString()
                }?:error("No statement")
                StatementMatcher.parse(text)
            }
            if(selected?.id==row.id){
                evidence=StatementMatcher.match(PaymentCandidate(row.amountPaise,PaymentDirection.valueOf(row.direction),reference,true),records)
                if(evidence==null)error="No unique matching statement entry. Nothing recorded."
            }
        }
    }
    Column(verticalArrangement=Arrangement.spacedBy(10.dp)){
        Text("Payment verification",style=MaterialTheme.typography.headlineSmall)
        Text("Supported payment-app alerts appear in this unverified inbox, even when a reference is missing. SMS and unknown sources are ignored. Independent statement matching is required before recording.",style=MaterialTheme.typography.bodySmall)
        Row{Column(Modifier.weight(1f)){Text("Enable automatic detection");Text("Off by default",style=MaterialTheme.typography.bodySmall)}
            Switch(checked=enabled,onCheckedChange={enabled=it;prefs.edit().putBoolean("enabled",it).apply()})}
        OutlinedButton(onClick={try{context.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))}catch(_:Exception){error="Open Android settings and search Notification access."}}){Text("Manage Android notification access")}
        Text("Check for existing manual entries or transfers before recording. Refunds and conflicting references must be reconciled manually.",style=MaterialTheme.typography.bodySmall)
        rows.forEach{r->Card(Modifier.fillMaxWidth()){Column(Modifier.padding(14.dp)){
            Text(r.source+" · "+r.direction,style=MaterialTheme.typography.titleMedium)
            Text(Money.display(r.amountPaise)+" · "+(if(r.status=="PENDING")"UNVERIFIED" else r.status))
            Text("Reference: "+(r.reference?:"Missing — add from payment details"),style=MaterialTheme.typography.bodySmall)
            if(r.status=="PENDING")Row{
                if(r.direction!="REFUND")TextButton(enabled=!busy,onClick={selected=r;title=r.source+" payment";category="Other";account=null;evidence=null;evidenceConfirmed=false;manualReference=""}){Text("Review")}
                TextButton(enabled=!busy,onClick={submit{repo.resolvePayment(r.id,"","Other",null,false);if(selected?.id==r.id)selected=null}}){Text("Dismiss")}
            }
        }}}
        selected?.let{r->
            Text("Verify "+Money.display(r.amountPaise),style=MaterialTheme.typography.titleLarge)
            if(r.reference==null){
                Text("Copy the 12-digit UPI reference from the original transaction details in your payment app. This alert is not proof of settlement.",style=MaterialTheme.typography.bodySmall)
                OutlinedTextField(manualReference,{manualReference=it.filter(Char::isDigit).take(12);evidence=null;evidenceConfirmed=false},label={Text("UPI transaction reference")},singleLine=true,enabled=!busy,modifier=Modifier.fillMaxWidth())
            }
            Text("Import a CSV independently downloaded from your bank, converted to the header reference,amount,direction. Use a 12-digit UPI reference, rupees without grouping commas, and DEBIT or CREDIT. LifeOS does not authenticate the bank or the file.",style=MaterialTheme.typography.bodySmall)
            OutlinedButton(enabled=!busy&&(r.reference!=null||manualReference.length==12),onClick={picker.launch(arrayOf("text/*","application/csv","application/octet-stream"))}){Text("Import statement CSV")}
            if(evidence!=null){
                Text("Statement entry matches reference, amount and direction.",color=MaterialTheme.colorScheme.primary)
                Row{Checkbox(checked=evidenceConfirmed,onCheckedChange={evidenceConfirmed=it});Text("I obtained this record independently from my bank and checked it is not already recorded.",Modifier.weight(1f).padding(top=10.dp))}
            }else Text("Unverified — not added to your ledger.",color=MaterialTheme.colorScheme.error)
            OutlinedTextField(title,{title=it},label={Text("Merchant or description")},singleLine=true,enabled=!busy,modifier=Modifier.fillMaxWidth())
            OutlinedTextField(category,{category=it},label={Text("Category")},singleLine=true,enabled=!busy,modifier=Modifier.fillMaxWidth())
            AccountPicker("Account",accounts,account,true,!busy){account=it}
            FlowRow(horizontalArrangement=Arrangement.spacedBy(6.dp),verticalArrangement=Arrangement.spacedBy(4.dp)){Button(enabled=!busy && evidence!=null && evidenceConfirmed && title.isNotBlank() && category.isNotBlank(),onClick={val match=evidence;submit{repo.resolvePayment(r.id,title,category,account,true,match,manualReference);selected=null;evidence=null;evidenceConfirmed=false}}){Text("Record matched payment")}
                TextButton(enabled=!busy,onClick={selected=null}){Text("Cancel")}}
        }
        if(error.isNotBlank())Text(error,color=MaterialTheme.colorScheme.error)
        if(rows.isEmpty())Text("No supported payment alerts detected yet.")
    }
}
