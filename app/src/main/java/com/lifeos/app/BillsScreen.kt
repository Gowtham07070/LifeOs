@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package com.lifeos.app
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lifeos.core.*
import kotlinx.coroutines.*
import java.time.LocalDate

@Composable internal fun BillsScreen(repo:LifeRepository){
    val bills by repo.bills.collectAsStateWithLifecycle(initialValue=emptyList())
    val history by repo.billPayments.collectAsStateWithLifecycle(initialValue=emptyList())
    var title by remember{mutableStateOf("")};var amount by remember{mutableStateOf("")}
    var due by remember{mutableStateOf(LocalDate.now().toString())};var kind by remember{mutableStateOf("Subscription")}
    var interval by remember{mutableIntStateOf(1)};var count by remember{mutableStateOf("12")}
    var busy by remember{mutableStateOf(false)};var error by remember{mutableStateOf("")}
    var confirm by remember{mutableStateOf<Bill?>(null)};var stopping by remember{mutableStateOf<Bill?>(null)}
    val scope=rememberCoroutineScope()
    fun submit(block:suspend()->Unit){if(busy)return;busy=true;error="";scope.launch{try{block()}catch(e:CancellationException){throw e}catch(_:Exception){error="Unable to save. Check date, amount and installments."}finally{busy=false}}}
    confirm?.let{b->AlertDialog(onDismissRequest={if(!busy)confirm=null},title={Text("Mark installment paid?")},text={Text("This records a bill payment only. It does not create an expense or move money. Record the actual expense in the ledger separately.")},confirmButton={TextButton(enabled=!busy,onClick={submit{repo.markBillPaid(b.id,b.paidCount);confirm=null}}){Text("Mark paid")}},dismissButton={TextButton(enabled=!busy,onClick={confirm=null}){Text("Cancel")}})}
    stopping?.let{b->AlertDialog(onDismissRequest={if(!busy)stopping=null},title={Text("Stop tracking this bill?")},text={Text("Payment history is retained.")},confirmButton={TextButton(enabled=!busy,onClick={submit{repo.stopBill(b.id);stopping=null}}){Text("Stop")}},dismissButton={TextButton(enabled=!busy,onClick={stopping=null}){Text("Cancel")}})}
    Column(verticalArrangement=Arrangement.spacedBy(10.dp)){
        StudioSection("Upcoming payments")
        Text("Offline due-date tracker. No automatic debit or duplicate ledger entry.",style=MaterialTheme.typography.bodySmall)
        bills.forEach{b->StudioCard(Modifier.fillMaxWidth()){Column(Modifier.padding(14.dp)){
            val detail=if(b.active){val next=BillSchedule.due(b.firstDue,b.intervalMonths,b.paidCount);"Due "+next+(if(LocalDate.parse(next)<LocalDate.now())" · overdue" else "")}else if(b.installments!=null&&b.paidCount>=b.installments)"Completed" else "Stopped"
            StudioRow(b.title,detail,Money.display(b.amountPaise))
            Text(if(b.installments==null)"Payments recorded: "+b.paidCount else "${b.paidCount} / ${b.installments} installments")
            if(b.active)FlowRow(horizontalArrangement=Arrangement.spacedBy(6.dp),verticalArrangement=Arrangement.spacedBy(4.dp)){TextButton(enabled=!busy,onClick={confirm=b}){Text("Mark paid")};TextButton(enabled=!busy,onClick={stopping=b}){Text("Stop tracking")}}
        }}}
        if(bills.isEmpty())StudioCard(Modifier.fillMaxWidth()){Text("No upcoming payments.",modifier=Modifier.padding(14.dp))}
        var showAdd by remember{mutableStateOf(false)}
        StudioButton(onClick={showAdd=!showAdd}){Text(if(showAdd)"Close bill form" else "+ Add bill")}
        if(showAdd){
        Text("New recurring bill",style=MaterialTheme.typography.titleLarge)
        Row{listOf("Subscription","EMI").forEach{k->StudioChip(selected=kind==k,onClick={kind=k;interval=1},enabled=!busy,label={Text(k)},modifier=Modifier.padding(end=8.dp))}}
        OutlinedTextField(title,{title=it},label={Text("Name")},singleLine=true,enabled=!busy,modifier=Modifier.fillMaxWidth())
        OutlinedTextField(amount,{amount=it},label={Text("Payment amount (₹)")},singleLine=true,enabled=!busy,modifier=Modifier.fillMaxWidth())
        OutlinedTextField(due,{due=it},label={Text("First due date (YYYY-MM-DD)")},singleLine=true,enabled=!busy,modifier=Modifier.fillMaxWidth())
        if(kind=="EMI")OutlinedTextField(count,{count=it},label={Text("Monthly installments")},singleLine=true,enabled=!busy,modifier=Modifier.fillMaxWidth())
        else Row{listOf(1,3,12).forEach{i->StudioChip(selected=interval==i,onClick={interval=i},enabled=!busy,label={Text(if(i==1)"Monthly" else if(i==3)"Quarterly" else "Yearly")},modifier=Modifier.padding(end=4.dp))}}
        StudioButton(enabled=!busy && title.isNotBlank() && amount.isNotBlank(),onClick={submit{repo.addBill(title,kind,amount,due,interval,if(kind=="EMI")count.toInt() else null);title="";amount=""}}){Text("Save bill")}
        }
        if(error.isNotBlank())Text(error,color=MaterialTheme.colorScheme.error)
        Text("Recent payment records",style=MaterialTheme.typography.titleMedium)
        history.take(30).forEach{p->Text((bills.firstOrNull{it.id==p.billId}?.title?:"Bill")+" · "+p.dueDate+" · "+Money.display(p.amountPaise))}
    }
}
