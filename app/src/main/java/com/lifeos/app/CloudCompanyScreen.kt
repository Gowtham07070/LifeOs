@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package com.lifeos.app
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import com.lifeos.core.Money
import kotlinx.coroutines.*

@Composable internal fun CloudCompanyScreen(){
    val context=LocalContext.current
    val app=remember{FirebaseApp.getApps(context).firstOrNull{it.name==FirebaseApp.DEFAULT_APP_NAME}}
    val auth=remember(app){app?.let{FirebaseAuth.getInstance(it)}}
    var uid by remember(auth){mutableStateOf(auth?.currentUser?.uid)}
    DisposableEffect(auth){val listener=FirebaseAuth.AuthStateListener{uid=it.currentUser?.uid};auth?.addAuthStateListener(listener);onDispose{auth?.removeAuthStateListener(listener)}}
    val user=uid
    if(app==null||user==null){Text("Sign in and create a profile in Shared tasks first.");return}
    key(user){CompanyOnlineContent(remember(user){CloudCompany(app,user)},user)}
}
@Composable private fun CompanyOnlineContent(repo:CloudCompany,uid:String){
    var companies by remember{mutableStateOf<List<OnlineCompany>>(emptyList())}
    var invitations by remember{mutableStateOf<List<OnlineMember>>(emptyList())}
    var members by remember{mutableStateOf<List<OnlineMember>>(emptyList())}
    var expenses by remember{mutableStateOf<List<OnlineExpense>>(emptyList())}
    var selected by remember{mutableStateOf<String?>(null)}
    var name by remember{mutableStateOf("")};var invite by remember{mutableStateOf("")}
    var title by remember{mutableStateOf("")};var amount by remember{mutableStateOf("")}
    var split by remember{mutableStateOf<OnlineExpense?>(null)};var codes by remember{mutableStateOf("")};var fixed by remember{mutableStateOf("")}
    var repay by remember{mutableStateOf<Pair<OnlineExpense,OnlineShare>?>(null)};var received by remember{mutableStateOf("")}
    var busy by remember{mutableStateOf(false)};var error by remember{mutableStateOf("")}
    val scope=rememberCoroutineScope()
    suspend fun reload(){
        companies=repo.companies();invitations=repo.invitations()
        val c=companies.firstOrNull{it.id==selected}
        expenses=if(c!=null)repo.expenses(c)else emptyList()
        members=if(c!=null&&c.owner==uid)repo.members(c)else emptyList()
        if(c==null)selected=null
    }
    fun submit(block:suspend()->Unit){if(busy)return;busy=true;error="";scope.launch{try{block()}catch(e:CancellationException){throw e}catch(_:Exception){expenses=emptyList();members=emptyList();error="Unable to complete online. Check membership, amounts, network and deployed rules; refresh."}finally{busy=false}}}
    LaunchedEffect(uid){try{reload()}catch(e:CancellationException){throw e}catch(_:Exception){error="Online company unavailable. Verify Firebase setup."}}
    val c=companies.firstOrNull{it.id==selected}
    Column(verticalArrangement=Arrangement.spacedBy(10.dp)){
        Text("Shared companies",style=MaterialTheme.typography.headlineSmall)
        Text("Online member-consented expense ledger. Private ledger and local company drafts are never copied here. Create your public nickname in Shared tasks first.",style=MaterialTheme.typography.bodySmall)
        StudioSecondary(enabled=!busy,onClick={submit{reload()}}){Text("Refresh")}
        OutlinedTextField(name,{name=it},label={Text("Company name")},modifier=Modifier.fillMaxWidth())
        StudioButton(enabled=!busy&&name.isNotBlank(),onClick={submit{repo.create(name);name="";reload()}}){Text("Create shared company")}
        invitations.filter{it.status=="PENDING"||it.status=="ACCEPTED"}.forEach{m->StudioCard(Modifier.fillMaxWidth()){Column(Modifier.padding(12.dp)){
            Text("Company "+m.companyId);Text(m.status)
            if(m.status=="PENDING"){FlowRow(horizontalArrangement=Arrangement.spacedBy(6.dp),verticalArrangement=Arrangement.spacedBy(4.dp)){TextButton(enabled=!busy,onClick={submit{repo.respond(m,"ACCEPTED");reload()}}){Text("Accept invitation")};TextButton(enabled=!busy,onClick={submit{repo.respond(m,"DECLINED");reload()}}){Text("Decline")}}}
            else TextButton(enabled=!busy,onClick={submit{repo.respond(m,"REVOKED");reload()}}){Text("Leave")}
        }}}
        var menu by remember{mutableStateOf(false)}
        Box{StudioSecondary(enabled=!busy&&companies.isNotEmpty(),onClick={menu=true}){Text(c?.name?:"Select company")};DropdownMenu(expanded=menu,onDismissRequest={menu=false}){companies.forEach{w->DropdownMenuItem(text={Text(w.name)},onClick={menu=false;selected=w.id;expenses=emptyList();members=emptyList();split=null;repay=null;submit{reload()}})}}}
        c?.let{w->
            Text(w.name,style=MaterialTheme.typography.titleLarge)
            if(w.owner==uid){
                Text("Invite members by their LifeOS code")
                OutlinedTextField(invite,{invite=it},label={Text("Member code")},modifier=Modifier.fillMaxWidth())
                StudioButton(enabled=!busy&&invite.isNotBlank(),onClick={submit{repo.invite(w,invite.trim());invite="";reload()}}){Text("Invite")}
                members.forEach{m->Text(m.member+" · "+m.status);if(m.status in listOf("PENDING","ACCEPTED"))TextButton(enabled=!busy,onClick={submit{repo.respond(m,"REVOKED");reload()}}){Text("Revoke access")}}
            }
            HorizontalDivider()
            Text("Record a payment you made",style=MaterialTheme.typography.titleLarge)
            OutlinedTextField(title,{title=it},label={Text("Expense description")},modifier=Modifier.fillMaxWidth())
            OutlinedTextField(amount,{amount=it},label={Text("Amount (₹)")},modifier=Modifier.fillMaxWidth())
            StudioButton(enabled=!busy&&title.isNotBlank()&&amount.isNotBlank(),onClick={submit{repo.record(w,title,amount);title="";amount="";reload()}}){Text("Record · split later")}
            expenses.forEach{e->StudioCard(Modifier.fillMaxWidth()){Column(Modifier.padding(12.dp)){
                Text(e.title,style=MaterialTheme.typography.titleMedium);Text(Money.display(e.amount)+" · payer "+(if(e.payer==uid)"you" else e.payer))
                if(!e.split){Text("Unsplit");if(e.payer==uid)TextButton(enabled=!busy,onClick={split=e;codes=uid;fixed=""}){Text("Allocate shares")}}
                else e.shares.filter{it.uid!=null}.forEach{s->
                    Text((if(s.uid==uid)"You" else s.uid)+" · "+Money.display(s.amount))
                    if(s.uid!=e.payer){Text("Outstanding "+Money.display(s.amount-s.paid));if(e.payer==uid&&s.paid<s.amount)TextButton(enabled=!busy,onClick={repay=e to s;received=""}){Text("Confirm repayment")}}
                }
            }}}
            split?.let{e->
                Text("Split "+Money.display(e.amount))
                Text("Up to four accepted member codes, comma-separated. Include yourself if applicable. Leave fixed amounts empty for equal split.")
                OutlinedTextField(codes,{codes=it},label={Text("Member codes")},modifier=Modifier.fillMaxWidth())
                OutlinedTextField(fixed,{fixed=it},label={Text("Fixed rupee amounts, comma-separated")},modifier=Modifier.fillMaxWidth())
                StudioButton(enabled=!busy,onClick={submit{repo.allocate(w,e,codes.split(',').map{it.trim()}.filter{it.isNotEmpty()},fixed.takeIf{it.isNotBlank()}?.split(',')?.map{it.trim()});split=null;reload()}}){Text("Confirm split")}
                TextButton(onClick={split=null}){Text("Cancel")}
            }
            repay?.let{(e,s)->
                Text("Confirm money already received (not an actual transfer)")
                OutlinedTextField(received,{received=it},label={Text("Received amount (₹)")},modifier=Modifier.fillMaxWidth())
                StudioButton(enabled=!busy&&received.isNotBlank(),onClick={submit{repo.repay(w,e,s,received);repay=null;reload()}}){Text("Save repayment")}
                TextButton(onClick={repay=null}){Text("Cancel")}
            }
        }
        if(error.isNotBlank())Text(error,color=MaterialTheme.colorScheme.error)
        if(busy)LinearProgressIndicator(Modifier.fillMaxWidth())
    }
}
