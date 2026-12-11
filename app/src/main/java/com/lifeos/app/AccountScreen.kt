@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package com.lifeos.app

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.KeyboardType
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lifeos.core.*
import kotlinx.coroutines.launch
import kotlinx.coroutines.CancellationException

@Composable internal fun AccountPicker(label: String, accounts: List<Account>, selected: String?, allowUnassigned: Boolean, enabled: Boolean, onSelect: (String?) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        StudioSecondary(onClick={open=true},enabled=enabled && (accounts.isNotEmpty() || allowUnassigned)){
            Text(label+": "+(accounts.firstOrNull{it.id==selected}?.name ?: if(allowUnassigned) "Unassigned" else "Choose account"))
        }
        DropdownMenu(expanded=open,onDismissRequest={open=false}){
            if(allowUnassigned) DropdownMenuItem(text={Text("Unassigned")},onClick={onSelect(null);open=false})
            accounts.forEach{a->DropdownMenuItem(text={Text(a.name+" · "+a.type)},onClick={onSelect(a.id);open=false})}
        }
    }
}

@Composable internal fun AccountsScreen(repo: LifeRepository) {
    val accounts by repo.accounts.collectAsStateWithLifecycle(initialValue=emptyList())
    val entries by repo.expenses.collectAsStateWithLifecycle(initialValue=emptyList())
    val transfers by repo.transfers.collectAsStateWithLifecycle(initialValue=emptyList())
    var name by remember { mutableStateOf("") }
    var type by remember { mutableStateOf("Bank") }
    var opening by remember { mutableStateOf("") }
    var from by remember { mutableStateOf<String?>(null) }
    var to by remember { mutableStateOf<String?>(null) }
    var amount by remember { mutableStateOf("") }
    var delete by remember { mutableStateOf<Transfer?>(null) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf("") }
    val scope=rememberCoroutineScope()
    fun submit(block:suspend()->Unit) { if(busy)return; busy=true; error=""; scope.launch { try{block()}catch(e:CancellationException){throw e}catch(_:Exception){error="Could not save. Check account details and amount."}finally{busy=false} } }
    delete?.let { row ->
        AlertDialog(onDismissRequest={if(!busy)delete=null},title={Text("Remove recorded transfer?")},text={Text("This corrects your local ledger, not the original bank payment.")},
            confirmButton={TextButton(enabled=!busy,onClick={submit{repo.removeTransfer(row);delete=null}}){Text("Remove")}},
            dismissButton={TextButton(enabled=!busy,onClick={delete=null}){Text("Cancel")}})
    }
    Column(verticalArrangement=Arrangement.spacedBy(10.dp)){
        StudioSection("Your accounts")
        Text("Estimated balances from your entries. No connection to banks.",style=MaterialTheme.typography.bodySmall)
        StudioCard(Modifier.fillMaxWidth()){Column(Modifier.padding(horizontal=14.dp,vertical=5.dp)){
            if(accounts.isEmpty())Text("No accounts yet.",style=MaterialTheme.typography.bodySmall,modifier=Modifier.padding(vertical=9.dp))
            accounts.forEachIndexed{i,a->
                val balance=runCatching{AccountMath.balance(a.id,a.openingPaise,entries.map{AccountMovement(it.accountId,EntryKind.valueOf(it.kind),it.amountPaise)},transfers.map{AccountTransfer(it.fromId,it.toId,it.amountPaise)})}.getOrNull()
                if(i>0)HorizontalDivider(color=MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha=.15f))
                StudioRow(a.name,a.type,balance?.let{Money.display(it)}?:"Review balance")
            }
        }}
        var showAdd by remember{mutableStateOf(false)}
        var showTransfer by remember{mutableStateOf(false)}
        StudioButton(onClick={showAdd=!showAdd}){Text(if(showAdd)"Close account form" else "+ Add account")}
        if(showAdd){
        Text("Add account",style=MaterialTheme.typography.titleLarge)
        OutlinedTextField(name,{name=it},label={Text("Account nickname")},singleLine=true,enabled=!busy,modifier=Modifier.fillMaxWidth())
        FlowRow(horizontalArrangement=Arrangement.spacedBy(6.dp),verticalArrangement=Arrangement.spacedBy(4.dp)){listOf("Bank","Cash","Wallet").forEach{t->StudioChip(selected=type==t,onClick={type=t},enabled=!busy,label={Text(t)})}}
        OutlinedTextField(opening,{opening=it},label={Text("Opening balance (₹, optional)")},singleLine=true,keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Text),enabled=!busy,modifier=Modifier.fillMaxWidth())
        StudioButton(onClick={submit{repo.addAccount(name,type,opening);name="";opening=""}},enabled=!busy && name.isNotBlank()){Text("Create account")}
        }
        StudioSecondary(onClick={showTransfer=!showTransfer}){Text(if(showTransfer)"Close transfer form" else "Record account transfer")}
        if(showTransfer){
        Text("Record account transfer",style=MaterialTheme.typography.titleLarge)
        Text("Transfers move money between your accounts and do not count as income or spending.",style=MaterialTheme.typography.bodySmall)
        AccountPicker("From",accounts,from,false,!busy){from=it;if(to==it)to=null}
        AccountPicker("To",accounts.filter{it.id!=from},to,false,!busy){to=it}
        OutlinedTextField(amount,{amount=it},label={Text("Amount (₹)")},singleLine=true,keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Decimal),enabled=!busy,modifier=Modifier.fillMaxWidth())
        StudioButton(enabled=!busy && from!=null && to!=null && from!=to && amount.isNotBlank(),onClick={val f=from;val t=to;if(f!=null && t!=null)submit{repo.addTransfer(f,t,amount);amount=""}}){Text("Record transfer")}
        }
        if(error.isNotBlank()) Text(error,color=MaterialTheme.colorScheme.error)
        Text("Transfer history",style=MaterialTheme.typography.titleMedium)
        transfers.forEach{t->
            StudioCard(Modifier.fillMaxWidth()){
                Column(Modifier.padding(12.dp)){
                    Text((accounts.firstOrNull{it.id==t.fromId}?.name?:"Account")+" → "+(accounts.firstOrNull{it.id==t.toId}?.name?:"Account"))
                    Text(Money.display(t.amountPaise))
                    TextButton(enabled=!busy,onClick={delete=t}){Text("Remove record")}
                }
            }
        }
    }
}
