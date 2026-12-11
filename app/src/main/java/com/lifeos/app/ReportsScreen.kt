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
    var range by remember{mutableIntStateOf(6)}
    var line by remember{mutableStateOf(false)}
    var grid by remember{mutableStateOf(true)}
    val history=remember(entries,month,range){runCatching{(range-1 downTo 0).map{offset->val mo=month.minusMonths(offset.toLong());FinanceReport.monthly(entries.map{ReportEntry(EntryKind.valueOf(it.kind),it.amountPaise,it.category,it.createdAt)},mo,ZoneId.systemDefault())}}.getOrNull()}
    Column(verticalArrangement=Arrangement.spacedBy(12.dp)){
        Text("Financial reports",style=MaterialTheme.typography.headlineSmall)
        Text("Recorded private transactions · not bank balance",style=MaterialTheme.typography.bodySmall)
        FlowRow(horizontalArrangement=Arrangement.spacedBy(6.dp),verticalArrangement=Arrangement.spacedBy(4.dp)){
            OutlinedButton(onClick={month=month.minusMonths(1)}){Text("Previous")}
            Text(month.toString(),Modifier.padding(top=14.dp))
            OutlinedButton(onClick={month=month.plusMonths(1)}){Text("Next")}
        }
        FlowRow(horizontalArrangement=Arrangement.spacedBy(6.dp)){listOf(3,6,12).forEach{n->FilterChip(selected=range==n,onClick={range=n},label={Text(n.toString()+" months")})}}
        FlowRow(horizontalArrangement=Arrangement.spacedBy(6.dp)){FilterChip(selected=!line,onClick={line=false},label={Text("Bar")});FilterChip(selected=line,onClick={line=true},label={Text("Line")});FilterChip(selected=grid,onClick={grid=!grid},label={Text("Grid")})}
        if(history==null){Text("Unable to calculate totals.");return@Column}
        val current=history.last()
        Card(Modifier.fillMaxWidth(),colors=CardDefaults.cardColors(containerColor=MaterialTheme.colorScheme.primaryContainer)){Column(Modifier.padding(16.dp)){Text("Net this month");Text(Money.display(current.net),style=MaterialTheme.typography.headlineMedium);Text("Income "+Money.display(current.income));Text("Expenses "+Money.display(current.expenses))}}
        val points=history.map{PlotPoint(YearMonth.parse(it.month).month.name.take(3),it.income/100.0,it.expenses/100.0)}
        val currency:(Double)->String={Money.display((it*100).toLong())}
        TrendChart("Cash flow",points,"Income","Expenses",line,currency,grid)
        SpendingDonut(current.categories)
        TrendChart("Net income trend",history.map{PlotPoint(YearMonth.parse(it.month).month.name.take(3),it.net/100.0)},"Net income",line=true,format=currency,showGrid=grid)
    }
}
