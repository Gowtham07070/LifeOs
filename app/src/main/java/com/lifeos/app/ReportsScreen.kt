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
        Text("Recorded private transactions · not bank balance",style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
        FlowRow(horizontalArrangement=Arrangement.spacedBy(6.dp),verticalArrangement=Arrangement.spacedBy(4.dp)){
            StudioSecondary(onClick={month=month.minusMonths(1)}){Text("Previous")}
            Text(month.toString(),Modifier.padding(top=14.dp))
            StudioSecondary(onClick={month=month.plusMonths(1)}){Text("Next")}
        }
        FlowRow(horizontalArrangement=Arrangement.spacedBy(6.dp)){listOf(3,6,12).forEach{n->StudioChip(selected=range==n,onClick={range=n},label={Text(n.toString()+" months")})}}
        FlowRow(horizontalArrangement=Arrangement.spacedBy(6.dp)){StudioChip(selected=!line,onClick={line=false},label={Text("Bar")});StudioChip(selected=line,onClick={line=true},label={Text("Line")});StudioChip(selected=grid,onClick={grid=!grid},label={Text("Grid")})}
        if(history==null){Text("Unable to calculate totals.");return@Column}
        val current=history.last()
        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(10.dp)){
            StudioCard(Modifier.weight(1f)){Column(Modifier.padding(14.dp)){Text("Net this month",style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant);Text(Money.display(current.net),style=MaterialTheme.typography.headlineSmall)}}
            StudioCard(Modifier.weight(1f)){Column(Modifier.padding(14.dp)){Text("Net income ratio",style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant);Text(if(current.income==0L)"—" else (100.0*current.net/current.income).toInt().toString()+"%",style=MaterialTheme.typography.headlineSmall)}}
        }
        StudioCard(Modifier.fillMaxWidth()){Column(Modifier.padding(14.dp)){Text("This month's income",style=MaterialTheme.typography.bodySmall);Text(Money.display(current.income),style=MaterialTheme.typography.titleLarge);Text("This month's expenses",style=MaterialTheme.typography.bodySmall);Text(Money.display(current.expenses),style=MaterialTheme.typography.titleLarge,color=androidx.compose.ui.graphics.Color(0xffed8796))}}
        val points=history.map{PlotPoint(YearMonth.parse(it.month).month.name.take(3),it.income/100.0,it.expenses/100.0)}
        val currency:(Double)->String={Money.display((it*100).toLong())}
        TrendChart("Cash flow",points,"Income","Expenses",line,currency,grid)
        SpendingDonut(current.categories)
        TrendChart("Net income trend",history.map{PlotPoint(YearMonth.parse(it.month).month.name.take(3),it.net/100.0)},"Net income",line=true,format=currency,showGrid=grid)
    }
}
