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
import java.time.Instant
import java.time.YearMonth
import java.time.ZoneId
import kotlinx.coroutines.launch
import kotlinx.coroutines.CancellationException

@Composable internal fun PlanningScreen(repo: LifeRepository) {
    val goals by repo.goals.collectAsStateWithLifecycle(initialValue=emptyList())
    val moves by repo.savingsMovements.collectAsStateWithLifecycle(initialValue=emptyList())
    val budgets by repo.budgets.collectAsStateWithLifecycle(initialValue=emptyList())
    val entries by repo.expenses.collectAsStateWithLifecycle(initialValue=emptyList())
    var section by remember { mutableStateOf(0) }
    var goalName by remember { mutableStateOf("") }
    var target by remember { mutableStateOf("") }
    var allocationGoal by remember { mutableStateOf<String?>(null) }
    var allocation by remember { mutableStateOf("") }
    var withdrawal by remember { mutableStateOf(false) }
    var category by remember { mutableStateOf("Food") }
    var limit by remember { mutableStateOf("") }
    var month by remember { mutableStateOf(YearMonth.now()) }
    var menu by remember { mutableStateOf(false) }
    var goalMenu by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf("") }
    val scope=rememberCoroutineScope()
    val zone=ZoneId.systemDefault()
    fun submit(block:suspend()->Unit){if(busy)return;busy=true;error="";scope.launch{try{block()}catch(e:CancellationException){throw e}catch(_:Exception){error="Unable to save. Check the amount or available allocation."}finally{busy=false}}}
    Column(verticalArrangement=Arrangement.spacedBy(10.dp)){
        Text("Financial planning",style=MaterialTheme.typography.headlineSmall)
        FlowRow(horizontalArrangement=Arrangement.spacedBy(8.dp),verticalArrangement=Arrangement.spacedBy(4.dp)){
            FilterChip(selected=section==0,onClick={section=0;error=""},enabled=!busy,label={Text("Savings goals")})
            FilterChip(selected=section==1,onClick={section=1;error=""},enabled=!busy,label={Text("Budgets")})
        }
        if(section==0){
            Text("Savings allocations track money set aside. They do not initiate a transfer or change your recorded bank balance.",style=MaterialTheme.typography.bodySmall)
            goals.forEach{goal->
                val saved=runCatching{PlanningMath.saved(moves.filter{it.goalId==goal.id}.map{it.deltaPaise})}.getOrNull()
                Card(Modifier.fillMaxWidth()){
                    Column(Modifier.padding(14.dp),verticalArrangement=Arrangement.spacedBy(6.dp)){
                        Text(goal.name,style=MaterialTheme.typography.titleMedium)
                        Text((saved?.let{Money.display(it)}?:"Review amount")+" / "+Money.display(goal.targetPaise))
                        if(saved!=null && saved>=0){
                            LinearProgressIndicator(progress={PlanningMath.fraction(saved,goal.targetPaise)},modifier=Modifier.fillMaxWidth())
                            Text(if(saved>=goal.targetPaise)"Goal reached" else Money.display(goal.targetPaise-saved)+" remaining")
                        }
                        TextButton(onClick={allocationGoal=goal.id},enabled=!busy){Text("Manage allocation")}
                    }
                }
            }
            Text("New savings goal",style=MaterialTheme.typography.titleLarge)
            OutlinedTextField(goalName,{goalName=it},label={Text("Goal name")},singleLine=true,enabled=!busy,modifier=Modifier.fillMaxWidth())
            OutlinedTextField(target,{target=it},label={Text("Target (₹)")},singleLine=true,keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Decimal),enabled=!busy,modifier=Modifier.fillMaxWidth())
            Button(onClick={submit{repo.addGoal(goalName,target);goalName="";target=""}},enabled=!busy && goalName.isNotBlank() && target.isNotBlank()){Text("Create goal")}
            HorizontalDivider()
            Text("Record savings allocation",style=MaterialTheme.typography.titleMedium)
            Box{
                OutlinedButton(onClick={goalMenu=true},enabled=!busy && goals.isNotEmpty()){Text(goals.firstOrNull{it.id==allocationGoal}?.name?:"Select goal")}
                DropdownMenu(expanded=goalMenu,onDismissRequest={goalMenu=false}){goals.forEach{g->DropdownMenuItem(text={Text(g.name)},onClick={allocationGoal=g.id;goalMenu=false})}}
            }
            FlowRow(horizontalArrangement=Arrangement.spacedBy(8.dp),verticalArrangement=Arrangement.spacedBy(4.dp)){
                FilterChip(selected=!withdrawal,onClick={withdrawal=false},enabled=!busy,label={Text("Set aside")})
                FilterChip(selected=withdrawal,onClick={withdrawal=true},enabled=!busy,label={Text("Withdraw")})
            }
            OutlinedTextField(allocation,{allocation=it},label={Text("Amount (₹)")},singleLine=true,keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Decimal),enabled=!busy,modifier=Modifier.fillMaxWidth())
            Button(onClick={allocationGoal?.let{g->submit{repo.allocateSavings(g,allocation,withdrawal);allocation=""}}},enabled=!busy && allocationGoal!=null && allocation.isNotBlank()){Text("Save allocation")}
            Text("Recent allocations",style=MaterialTheme.typography.titleMedium)
            moves.take(20).forEach{m->Text((goals.firstOrNull{it.id==m.goalId}?.name?:"Goal")+" · "+Money.display(m.deltaPaise))}
        } else {
            Text("Monthly category budgets",style=MaterialTheme.typography.titleLarge)
            FlowRow(horizontalArrangement=Arrangement.spacedBy(8.dp),verticalArrangement=Arrangement.spacedBy(4.dp)){
                OutlinedButton(onClick={month=month.minusMonths(1)},enabled=!busy){Text("Previous")}
                Text(month.toString(),modifier=Modifier.padding(top=12.dp))
                OutlinedButton(onClick={month=month.plusMonths(1)},enabled=!busy){Text("Next")}
            }
            val monthly=entries.filter{it.kind=="EXPENSE" && YearMonth.from(Instant.ofEpochMilli(it.createdAt).atZone(zone))==month}
            budgets.filter{it.month==month.toString()}.forEach{budget->
                val spent=runCatching{monthly.filter{it.category==budget.category}.fold(0L){a,e->Math.addExact(a,e.amountPaise)}}.getOrNull()
                Card(Modifier.fillMaxWidth()){
                    Column(Modifier.padding(14.dp),verticalArrangement=Arrangement.spacedBy(6.dp)){
                        Text(budget.category,style=MaterialTheme.typography.titleMedium)
                        Text((spent?.let{Money.display(it)}?:"Review amount")+" / "+Money.display(budget.limitPaise))
                        if(spent!=null){
                            LinearProgressIndicator(progress={PlanningMath.fraction(spent,budget.limitPaise)},modifier=Modifier.fillMaxWidth(),color=if(spent>budget.limitPaise)MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary)
                            val remaining=PlanningMath.remainingBudget(budget.limitPaise,spent)
                            Text(if(remaining>=0)Money.display(remaining)+" remaining" else Money.display(-remaining)+" over budget",color=if(remaining<0)MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface)
                        }
                        TextButton(onClick={category=budget.category;limit=java.math.BigDecimal.valueOf(budget.limitPaise,2).toPlainString()},enabled=!busy){Text("Edit limit")}
                    }
                }
            }
            Text("Set or update a category limit",style=MaterialTheme.typography.titleMedium)
            Box{
                OutlinedButton(onClick={menu=true},enabled=!busy){Text(category)}
                DropdownMenu(expanded=menu,onDismissRequest={menu=false}){PlanningMath.expenseCategories.forEach{c->DropdownMenuItem(text={Text(c)},onClick={category=c;menu=false})}}
            }
            OutlinedTextField(limit,{limit=it},label={Text("Monthly limit (₹)")},singleLine=true,keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Decimal),enabled=!busy,modifier=Modifier.fillMaxWidth())
            Button(onClick={submit{repo.setBudget(month.toString(),category,limit);limit=""}},enabled=!busy && limit.isNotBlank()){Text("Save budget")}
            Text("Budgets use the transaction date and your phone's current time zone. Transfers and savings allocations are excluded.",style=MaterialTheme.typography.bodySmall)
        }
        if(error.isNotBlank())Text(error,color=MaterialTheme.colorScheme.error)
    }
}
