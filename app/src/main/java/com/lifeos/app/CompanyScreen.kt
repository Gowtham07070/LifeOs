@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package com.lifeos.app
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lifeos.core.Money
import kotlinx.coroutines.*

@Composable internal fun CompanyScreen(repo:CompanyRepository){
    val workspaces by repo.workspaces.collectAsStateWithLifecycle(initialValue=emptyList())
    val members by repo.members.collectAsStateWithLifecycle(initialValue=emptyList())
    val expenses by repo.expenses.collectAsStateWithLifecycle(initialValue=emptyList())
    val shares by repo.shares.collectAsStateWithLifecycle(initialValue=emptyList())
    val repayments by repo.repayments.collectAsStateWithLifecycle(initialValue=emptyList())
    val assignments by repo.assignments.collectAsStateWithLifecycle(initialValue=emptyList())
    var selected by remember{mutableStateOf<String?>(null)}
    var workspaceName by remember{mutableStateOf("")};var memberName by remember{mutableStateOf("")}
    var title by remember{mutableStateOf("")};var amount by remember{mutableStateOf("")};var payer by remember{mutableStateOf<String?>(null)}
    var splitId by remember{mutableStateOf<String?>(null)};var picked by remember{mutableStateOf<Set<String>>(emptySet())}
    var custom by remember{mutableStateOf(false)};var fixed by remember{mutableStateOf<Map<String,String>>(emptyMap())}
    var repayShare by remember{mutableStateOf<String?>(null)};var repayAmount by remember{mutableStateOf("")}
    var assignee by remember{mutableStateOf<String?>(null)};var taskTitle by remember{mutableStateOf("")};var due by remember{mutableStateOf("")}
    var busy by remember{mutableStateOf(false)};var error by remember{mutableStateOf("")}
    val scope=rememberCoroutineScope()
    fun submit(block:suspend()->Unit){if(busy)return;busy=true;error="";scope.launch{try{block()}catch(e:CancellationException){throw e}catch(_:Exception){error="Unable to save. Check members, amounts and totals."}finally{busy=false}}}
    val workspace=workspaces.firstOrNull{it.id==selected}
    val group=members.filter{it.workspaceId==selected}
    fun person(id:String)=group.firstOrNull{it.id==id}?.name?:"Member"
    Column(verticalArrangement=Arrangement.spacedBy(10.dp)){
        Text("Company workspace",style=MaterialTheme.typography.headlineSmall)
        Text("Offline drafts on this device. Members are local labels, not authenticated users. No invitations, remote assignments or signatures are sent.",style=MaterialTheme.typography.bodySmall)
        var menu by remember{mutableStateOf(false)}
        Box{OutlinedButton(onClick={menu=true},enabled=workspaces.isNotEmpty()&&!busy){Text(workspace?.name?:"Select workspace")};DropdownMenu(expanded=menu,onDismissRequest={menu=false}){workspaces.forEach{w->DropdownMenuItem(text={Text(w.name)},onClick={selected=w.id;payer=null;assignee=null;splitId=null;repayShare=null;menu=false})}}}
        OutlinedTextField(workspaceName,{workspaceName=it},label={Text("New company name")},modifier=Modifier.fillMaxWidth())
        Button(enabled=!busy&&workspaceName.isNotBlank(),onClick={submit{repo.createWorkspace(workspaceName);workspaceName=""}}){Text("Create workspace")}
        workspace?.let{w->
            HorizontalDivider()
            Text("Members",style=MaterialTheme.typography.titleLarge)
            group.forEach{Text(it.name)}
            OutlinedTextField(memberName,{memberName=it},label={Text("Member nickname")},modifier=Modifier.fillMaxWidth())
            Button(enabled=!busy&&memberName.isNotBlank(),onClick={submit{repo.addMember(w.id,memberName);memberName=""}}){Text("Add local member")}
            HorizontalDivider()
            Text("Draft task assignment",style=MaterialTheme.typography.titleLarge)
            OutlinedTextField(taskTitle,{taskTitle=it},label={Text("Task")},modifier=Modifier.fillMaxWidth())
            MemberPicker("Assign to",group,assignee,!busy){assignee=it}
            OutlinedTextField(due,{due=it},label={Text("Due date YYYY-MM-DD (optional)")},modifier=Modifier.fillMaxWidth())
            Button(enabled=!busy&&assignee!=null&&taskTitle.isNotBlank(),onClick={assignee?.let{m->submit{repo.draftAssignment(w.id,m,taskTitle,due.trim().takeIf{it.isNotEmpty()});taskTitle="";due=""}}}){Text("Save assignment draft")}
            assignments.filter{it.workspaceId==w.id}.forEach{a->Text(a.title+" · "+person(a.memberId)+" · "+(a.dueDate?:"No deadline")+" · Not sent")}
            HorizontalDivider()
            Text("Company expenses",style=MaterialTheme.typography.titleLarge)
            Text("Separate from your personal ledger. Record actual payments; split now or later.",style=MaterialTheme.typography.bodySmall)
            OutlinedTextField(title,{title=it},label={Text("Expense description")},modifier=Modifier.fillMaxWidth())
            OutlinedTextField(amount,{amount=it},label={Text("Amount (₹)")},modifier=Modifier.fillMaxWidth())
            MemberPicker("Paid by",group,payer,!busy){payer=it}
            Button(enabled=!busy&&payer!=null&&title.isNotBlank()&&amount.isNotBlank(),onClick={payer?.let{p->submit{repo.recordExpense(w.id,title,p,amount);title="";amount=""}}}){Text("Record · split later")}
            val localExpenses=expenses.filter{it.workspaceId==w.id}
            val total=runCatching{localExpenses.fold(0L){a,e->Math.addExact(a,e.amountPaise)}}.getOrNull()
            Text("Recorded total: "+(total?.let{Money.display(it)}?:"Review total"))
            localExpenses.forEach{e->Card(Modifier.fillMaxWidth()){Column(Modifier.padding(14.dp),verticalArrangement=Arrangement.spacedBy(6.dp)){
                Text(e.title,style=MaterialTheme.typography.titleMedium)
                Text(Money.display(e.amountPaise)+" · Paid by "+person(e.payerId))
                if(!e.split){
                    Text("Unallocated")
                    TextButton(enabled=!busy,onClick={splitId=e.id;picked=group.map{it.id}.toSet();custom=false;fixed=emptyMap()}){Text("Allocate shares")}
                }else{
                    shares.filter{it.expenseId==e.id}.forEach{s->
                        val paid=repayments.filter{it.shareId==s.id}.sumOf{it.amountPaise}
                        val remaining=if(s.memberId==e.payerId)0L else s.amountPaise-paid
                        Text(person(s.memberId)+" · Share "+Money.display(s.amountPaise))
                        if(s.memberId!=e.payerId){Text("Owes "+person(e.payerId)+": "+Money.display(remaining))
                            if(remaining>0)TextButton(enabled=!busy,onClick={repayShare=s.id;repayAmount=java.math.BigDecimal.valueOf(remaining,2).toPlainString()}){Text("Record repayment")}}
                    }
                }
            }}}
            splitId?.let{id->
                Text("Allocate expense",style=MaterialTheme.typography.titleLarge)
                Text("Once allocated, shares are fixed in this version.")
                FlowRow(horizontalArrangement=Arrangement.spacedBy(6.dp),verticalArrangement=Arrangement.spacedBy(4.dp)){FilterChip(selected=!custom,onClick={custom=false},label={Text("Equal")});Spacer(Modifier.width(8.dp));FilterChip(selected=custom,onClick={custom=true},label={Text("Fixed amount")})}
                group.forEach{m->Row{Checkbox(m.id in picked,{checked->picked=if(checked)picked+m.id else picked-m.id},enabled=!busy);Text(m.name,Modifier.padding(top=12.dp))};if(custom&&m.id in picked)OutlinedTextField(fixed[m.id].orEmpty(),{fixed=fixed+(m.id to it)},label={Text(m.name+" share (₹)")},modifier=Modifier.fillMaxWidth())}
                Button(enabled=!busy&&picked.isNotEmpty(),onClick={submit{if(custom)repo.splitFixed(id,picked.associateWith{fixed[it].orEmpty()})else repo.splitEqual(id,picked.toList());splitId=null}}){Text("Confirm allocation")}
                TextButton(onClick={splitId=null},enabled=!busy){Text("Cancel")}
            }
            repayShare?.let{id->
                Text("Record repayment received",style=MaterialTheme.typography.titleLarge)
                Text("This is a local record of money already paid, not a money transfer.")
                OutlinedTextField(repayAmount,{repayAmount=it},label={Text("Amount received (₹)")},modifier=Modifier.fillMaxWidth())
                Button(enabled=!busy&&repayAmount.isNotBlank(),onClick={submit{repo.recordRepayment(id,repayAmount);repayShare=null;repayAmount=""}}){Text("Confirm receipt")}
                TextButton(onClick={repayShare=null},enabled=!busy){Text("Cancel")}
            }
            Text("Repayment history",style=MaterialTheme.typography.titleMedium)
            val localIds=localExpenses.map{it.id}.toSet()
            repayments.filter{r->shares.any{it.id==r.shareId&&it.expenseId in localIds}}.take(30).forEach{r->val s=shares.firstOrNull{it.id==r.shareId};Text((s?.let{person(it.memberId)}?:"Member")+" · "+Money.display(r.amountPaise))}
        }
        if(error.isNotBlank())Text(error,color=MaterialTheme.colorScheme.error)
    }
}
@Composable private fun MemberPicker(label:String,members:List<WorkspaceMember>,selected:String?,enabled:Boolean,onSelect:(String)->Unit){
    var menu by remember{mutableStateOf(false)}
    Box{OutlinedButton(enabled=enabled&&members.isNotEmpty(),onClick={menu=true}){Text(label+": "+(members.firstOrNull{it.id==selected}?.name?:"Choose member"))};DropdownMenu(expanded=menu,onDismissRequest={menu=false}){members.forEach{m->DropdownMenuItem(text={Text(m.name)},onClick={onSelect(m.id);menu=false})}}}
}
