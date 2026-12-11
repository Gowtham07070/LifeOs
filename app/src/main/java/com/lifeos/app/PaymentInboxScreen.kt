@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package com.lifeos.app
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
    fun submit(block:suspend()->Unit){if(busy)return;busy=true;error="";scope.launch{try{block()}catch(e:CancellationException){throw e}catch(_:Exception){error="Unable to update this payment."}finally{busy=false}}}
    Column(verticalArrangement=Arrangement.spacedBy(10.dp)){
        Text("Payment detection",style=MaterialTheme.typography.headlineSmall)
        Text("Optional notification access. Only supported Google Pay, PhonePe and Paytm payment alerts are parsed on-device. Raw notification text is not stored. Detected transactions require confirmation.",style=MaterialTheme.typography.bodySmall)
        Row{Column(Modifier.weight(1f)){Text("Enable automatic detection");Text("Off by default",style=MaterialTheme.typography.bodySmall)}
            Switch(checked=enabled,onCheckedChange={enabled=it;prefs.edit().putBoolean("enabled",it).apply()})}
        OutlinedButton(onClick={try{context.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))}catch(_:Exception){error="Open Android settings and search Notification access."}}){Text("Manage Android notification access")}
        Text("Check for existing manual entries or transfers before recording. Refunds and conflicting references must be reconciled manually.",style=MaterialTheme.typography.bodySmall)
        rows.forEach{r->Card(Modifier.fillMaxWidth()){Column(Modifier.padding(14.dp)){
            Text(r.source+" · "+r.direction,style=MaterialTheme.typography.titleMedium)
            Text(Money.display(r.amountPaise)+" · "+r.status)
            if(r.reference==null)Text("No reference — check duplicates",style=MaterialTheme.typography.bodySmall)
            if(r.status=="PENDING")Row{
                if(r.direction!="REFUND")TextButton(enabled=!busy,onClick={selected=r;title=r.source+" payment";category="Other";account=null}){Text("Review")}
                TextButton(enabled=!busy,onClick={submit{repo.resolvePayment(r.id,"","Other",null,false);if(selected?.id==r.id)selected=null}}){Text("Dismiss")}
            }
        }}}
        selected?.let{r->
            Text("Confirm "+Money.display(r.amountPaise),style=MaterialTheme.typography.titleLarge)
            OutlinedTextField(title,{title=it},label={Text("Merchant or description")},singleLine=true,enabled=!busy,modifier=Modifier.fillMaxWidth())
            OutlinedTextField(category,{category=it},label={Text("Category")},singleLine=true,enabled=!busy,modifier=Modifier.fillMaxWidth())
            AccountPicker("Account",accounts,account,true,!busy){account=it}
            FlowRow(horizontalArrangement=Arrangement.spacedBy(6.dp),verticalArrangement=Arrangement.spacedBy(4.dp)){Button(enabled=!busy && title.isNotBlank() && category.isNotBlank(),onClick={submit{repo.resolvePayment(r.id,title,category,account,true);selected=null}}){Text("Record privately")}
                TextButton(enabled=!busy,onClick={selected=null}){Text("Cancel")}}
        }
        if(error.isNotBlank())Text(error,color=MaterialTheme.colorScheme.error)
        if(rows.isEmpty())Text("No supported payment alerts detected yet.")
    }
}
