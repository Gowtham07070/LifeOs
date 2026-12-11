@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package com.lifeos.app
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lifeos.core.*
import java.time.YearMonth
import java.time.ZoneId

@Composable internal fun ReportsScreen(repo:LifeRepository){
    val entries by repo.expenses.collectAsStateWithLifecycle(initialValue=emptyList())
    var month by remember{mutableStateOf(YearMonth.now())}
    val report=remember(entries,month){runCatching{
        val rows=entries.map{ReportEntry(EntryKind.valueOf(it.kind),it.amountPaise,it.category,it.createdAt)}
        (0..5).reversed().map{FinanceReport.monthly(rows,month.minusMonths(it.toLong()),ZoneId.systemDefault())}
    }.getOrNull()}
    Column(verticalArrangement=Arrangement.spacedBy(12.dp)){
        Text("Financial reports",style=MaterialTheme.typography.headlineSmall)
        Text("Private, recorded transactions only. Transfers, opening balances and savings allocations are excluded.",style=MaterialTheme.typography.bodySmall)
        FlowRow(horizontalArrangement=Arrangement.spacedBy(6.dp),verticalArrangement=Arrangement.spacedBy(4.dp)){
            OutlinedButton(onClick={month=month.minusMonths(1)}){Text("Previous")}
            Text(month.toString(),Modifier.padding(top=14.dp))
            OutlinedButton(onClick={month=month.plusMonths(1)}){Text("Next")}
        }
        if(report==null){Text("Unable to calculate totals.");return@Column}
        val current=report.last()
        Card(Modifier.fillMaxWidth(),colors=CardDefaults.cardColors(containerColor=MaterialTheme.colorScheme.primaryContainer)){
            Column(Modifier.padding(16.dp),verticalArrangement=Arrangement.spacedBy(5.dp)){
                Text("Net recorded income");Text(Money.display(current.net),style=MaterialTheme.typography.headlineMedium)
                Text("Income: "+Money.display(current.income));Text("Expenses: "+Money.display(current.expenses))
                if(current.income>0)Text("Net income ratio: "+("%.1f".format(current.net.toDouble()/current.income*100))+"%")
            }
        }
        Text("Category breakdown",style=MaterialTheme.typography.titleLarge)
        if(current.categories.isEmpty())Text("No expenses in this month.")
        current.categories.forEach{(name,value)->
            Row{Text(name,Modifier.weight(1f));Text(Money.display(value))}
            LinearProgressIndicator(progress={(value.toDouble()/current.expenses.coerceAtLeast(1)).toFloat().coerceIn(0f,1f)},modifier=Modifier.fillMaxWidth())
        }
        Text("Six-month trend",style=MaterialTheme.typography.titleLarge)
        val maximum=report.maxOf{maxOf(it.income,it.expenses)}.coerceAtLeast(1)
        report.forEach{r->
            Text(r.month,style=MaterialTheme.typography.titleMedium)
            Text("Income "+Money.display(r.income),style=MaterialTheme.typography.bodySmall)
            LinearProgressIndicator(progress={(r.income.toDouble()/maximum).toFloat()},modifier=Modifier.fillMaxWidth())
            Text("Expenses "+Money.display(r.expenses),style=MaterialTheme.typography.bodySmall)
            LinearProgressIndicator(progress={(r.expenses.toDouble()/maximum).toFloat()},modifier=Modifier.fillMaxWidth(),color=MaterialTheme.colorScheme.tertiary)
        }
    }
}
