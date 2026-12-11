@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
package com.lifeos.app

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.res.painterResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import com.lifeos.core.*
import java.time.*
import kotlinx.coroutines.delay

internal data class PlotPoint(val label:String,val first:Double,val second:Double=0.0)
@Composable internal fun TrendChart(title:String,points:List<PlotPoint>,firstLabel:String,secondLabel:String?=null,line:Boolean=false,format:(Double)->String={it.toLong().toString()},showGrid:Boolean=true){
    if(points.isEmpty())return
    val primary=MaterialTheme.colorScheme.primary
    val secondary=Color(0xffed8796)
    val grid=MaterialTheme.colorScheme.outline.copy(alpha=.22f)
    var selected by remember(points){mutableIntStateOf(points.lastIndex)}
    val hi=maxOf(1.0,points.maxOf{maxOf(it.first,if(secondLabel!=null)it.second else 0.0)})
    val lo=minOf(0.0,points.minOf{minOf(it.first,if(secondLabel!=null)it.second else 0.0)})
    StudioCard(Modifier.fillMaxWidth(),colors=CardDefaults.cardColors(containerColor=MaterialTheme.colorScheme.surfaceContainer)){
        Column(Modifier.padding(14.dp),verticalArrangement=Arrangement.spacedBy(8.dp)){
            Text(title,style=MaterialTheme.typography.titleMedium)
            FlowRow(horizontalArrangement=Arrangement.spacedBy(12.dp)){Text(firstLabel,color=primary,style=MaterialTheme.typography.labelMedium);if(secondLabel!=null)Text(secondLabel,color=secondary,style=MaterialTheme.typography.labelMedium)}
            Canvas(Modifier.fillMaxWidth().height(142.dp).pointerInput(points){detectTapGestures{p->selected=((p.x/size.width)*points.size).toInt().coerceIn(0,points.lastIndex)}}){
                val gap=size.width/points.size;val h=size.height-8.dp.toPx()
                fun y(v:Double)=(4.dp.toPx()+h*(hi-v)/(hi-lo)).toFloat()
                if(showGrid)for(i in 0..3){val yy=y(lo+(hi-lo)*i/3);drawLine(grid,Offset(0f,yy),Offset(size.width,yy),1.dp.toPx())}
                val zero=y(0.0)
                val series=if(secondLabel==null)listOf(primary) else listOf(primary,secondary)
                series.forEachIndexed{j,color->
                    fun value(p:PlotPoint)=if(j==0)p.first else p.second
                    if(line){
                        points.zipWithNext().forEachIndexed{i,(a,b)->drawLine(color,Offset(gap*(i+.5f),y(value(a))),Offset(gap*(i+1.5f),y(value(b))),2.dp.toPx(),cap=StrokeCap.Round)}
                        points.forEachIndexed{i,p->drawCircle(color,if(i==selected)4.dp.toPx() else 2.5.dp.toPx(),Offset(gap*(i+.5f),y(value(p))))}
                    }else points.forEachIndexed{i,p->
                        val v=value(p);val yy=y(v);val w=gap*(if(series.size==1).50f else .26f)
                        val x=gap*(i+.5f)-w*series.size/2+j*w
                        drawRoundRect(color.copy(alpha=if(i==selected)1f else .72f),Offset(x,minOf(yy,zero)),Size(w*.88f,kotlin.math.abs(zero-yy)),cornerRadius=androidx.compose.ui.geometry.CornerRadius(2.dp.toPx()))
                    }
                }
            }
            Row(Modifier.fillMaxWidth()){points.forEach{p->Text(p.label,Modifier.weight(1f),style=MaterialTheme.typography.labelSmall,textAlign=TextAlign.Center,maxLines=1)}}
            val p=points[selected]
            Text(p.label+" · "+firstLabel+" "+format(p.first)+(secondLabel?.let{" · "+it+" "+format(p.second)}?:""),style=MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable internal fun SpendingDonut(categories:Map<String,Long>){
    val colors=listOf(MaterialTheme.colorScheme.primary,Color(0xffed8796),Color(0xff82bda9),Color(0xff83a9db),Color(0xffbc9fe3),Color(0xffdfa66d))
    val entries=categories.entries.toList()
    val total=entries.sumOf{it.value.toDouble()}
    StudioCard(Modifier.fillMaxWidth()){Column(Modifier.padding(14.dp),verticalArrangement=Arrangement.spacedBy(8.dp)){
        Text("Spending categories",style=MaterialTheme.typography.titleMedium)
        if(total<=0.0)Text("No expenses in this period.") else{
            Box(Modifier.fillMaxWidth(),contentAlignment=Alignment.Center){Canvas(Modifier.size(138.dp)){
                var start=-90f
                entries.forEachIndexed{i,e->val sweep=(e.value/total*360).toFloat();drawArc(colors[i%colors.size],start,sweep,false,style=Stroke(18.dp.toPx()),topLeft=Offset(10.dp.toPx(),10.dp.toPx()),size=Size(size.width-20.dp.toPx(),size.height-20.dp.toPx()));start+=sweep}
            };Column(horizontalAlignment=Alignment.CenterHorizontally){Text("Spent",style=MaterialTheme.typography.labelSmall);Text(Money.display(total.toLong()),style=MaterialTheme.typography.labelMedium)}}
            entries.forEachIndexed{i,e->Row(verticalAlignment=Alignment.CenterVertically){Canvas(Modifier.size(10.dp)){drawCircle(colors[i%colors.size])};Spacer(Modifier.width(8.dp));Text(e.key,Modifier.weight(1f),style=MaterialTheme.typography.bodyMedium);Text(Money.display(e.value),style=MaterialTheme.typography.bodyMedium)}}
        }
    }}
}
@Composable internal fun HomeOverview(repo:LifeRepository,onAdd:()->Unit,onTask:()->Unit,onReports:()->Unit,onPlanning:()->Unit,onFocus:()->Unit){
    val entries by repo.expenses.collectAsStateWithLifecycle(initialValue=emptyList())
    val tasks by repo.tasks.collectAsStateWithLifecycle(initialValue=emptyList())
    val goals by repo.goals.collectAsStateWithLifecycle(initialValue=emptyList())
    val moves by repo.savingsMovements.collectAsStateWithLifecycle(initialValue=emptyList())
    val sessions by repo.focusSessions.collectAsStateWithLifecycle(initialValue=emptyList())
    val context=LocalContext.current
    val prefs=remember{context.getSharedPreferences(ReelLocal.PREFS,android.content.Context.MODE_PRIVATE)}
    var pulse by remember{mutableIntStateOf(0)}
    LaunchedEffect(Unit){while(true){pulse++;delay(1000)}}
    val usage=remember(pulse){listOf("ig","yt").map{ReelLocal.count(prefs,it) to ReelLocal.limit(prefs,it)}}
    val goal=goals.firstOrNull()
    val saved=goal?.let{g->moves.filter{it.goalId==g.id}.sumOf{it.deltaPaise}}?:0L
    val today=LocalDate.now()
    val focusMinutes=sessions.filter{it.finishedAt!=null&&Instant.ofEpochMilli(it.startedAt).atZone(ZoneId.systemDefault()).toLocalDate()==today}.sumOf{((it.finishedAt?:it.startedAt)-it.startedAt).coerceAtLeast(0)/60000}
    Column(Modifier.fillMaxWidth(),verticalArrangement=Arrangement.spacedBy(12.dp)){
    BoxWithConstraints(Modifier.fillMaxWidth()){
        val stack=maxWidth<290.dp||LocalDensity.current.fontScale>1.3f
        val metrics=listOf(
            Triple("Tasks today",tasks.count{it.done}.toString()+" / "+tasks.size,R.drawable.nav_tasks),
            Triple("Reels today",usage[0].first.toString()+" / "+usage[0].second,R.drawable.studio_reels),
            Triple("Shorts today",usage[1].first.toString()+" / "+usage[1].second,R.drawable.studio_reels),
            Triple("Focus time",focusMinutes.toString()+"m",R.drawable.nav_focus)
        )
        Column(Modifier.fillMaxWidth(),verticalArrangement=Arrangement.spacedBy(12.dp)){
            if(stack){
                StudioButton(onClick=onAdd,modifier=Modifier.fillMaxWidth()){Icon(painterResource(R.drawable.studio_plus),null,Modifier.size(17.dp));Spacer(Modifier.width(6.dp));Text("Add transaction")}
                StudioSecondary(onClick=onTask,modifier=Modifier.fillMaxWidth()){Icon(painterResource(R.drawable.nav_tasks),null,Modifier.size(17.dp));Spacer(Modifier.width(6.dp));Text("New task")}
                metrics.forEach{(name,value,icon)->HomeMetric(name,value,icon,Modifier.fillMaxWidth(),if(name=="Tasks today")onTask else onFocus)}
            }else{
                Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(12.dp)){
                    StudioButton(onClick=onAdd,modifier=Modifier.weight(1f)){Icon(painterResource(R.drawable.studio_plus),null,Modifier.size(17.dp));Spacer(Modifier.width(6.dp));Text("Add transaction")}
                    StudioSecondary(onClick=onTask,modifier=Modifier.weight(1f)){Icon(painterResource(R.drawable.nav_tasks),null,Modifier.size(17.dp));Spacer(Modifier.width(6.dp));Text("New task")}
                }
                metrics.chunked(2).forEach{row->
                    Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(12.dp)){
                        row.forEach{(name,value,icon)->HomeMetric(name,value,icon,Modifier.weight(1f),if(name=="Tasks today")onTask else onFocus)}
                    }
                }
            }
        }
    }
    val history=remember(entries){runCatching{(5 downTo 0).map{offset->val mo=YearMonth.now().minusMonths(offset.toLong());val r=FinanceReport.monthly(entries.map{ReportEntry(EntryKind.valueOf(it.kind),it.amountPaise,it.category,it.createdAt)},mo,ZoneId.systemDefault());PlotPoint(mo.month.name.take(3),r.income/100.0,r.expenses/100.0)}}.getOrDefault(emptyList())}
    TrendChart("Cash flow",history,"Income","Expenses",format={Money.display((it*100).toLong())})
    StudioSecondary(onClick=onReports,modifier=Modifier.fillMaxWidth()){Text("View analytics")}
    StudioSection("Savings goal","View",onPlanning)
    StudioCard(modifier=Modifier.fillMaxWidth(),onClick=onPlanning){Column(Modifier.padding(16.dp),verticalArrangement=Arrangement.spacedBy(8.dp)){
        if(goal==null)Text("Create your first savings goal") else{Text(goal.name,style=MaterialTheme.typography.titleMedium);Text(Money.display(saved)+" of "+Money.display(goal.targetPaise));LinearProgressIndicator(progress={(saved.toDouble()/goal.targetPaise.coerceAtLeast(1)).toFloat().coerceIn(0f,1f)},modifier=Modifier.fillMaxWidth())}
    }}
    StudioSection("Recent transactions")
    StudioCard(Modifier.fillMaxWidth()){Column(Modifier.padding(horizontal=14.dp,vertical=5.dp)){
        if(entries.isEmpty())Text("No recorded transactions.",modifier=Modifier.padding(vertical=9.dp),style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
        entries.take(5).forEachIndexed{i,e->
            if(i>0)HorizontalDivider(color=MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha=.15f))
            StudioRow(e.title,e.category+" · "+(if(e.kind=="INCOME")"Income" else "Expense"),(if(e.kind=="INCOME")"+" else "−")+Money.display(e.amountPaise))
        }
    }}
    }
}

@Composable private fun HomeMetric(name:String,value:String,icon:Int,modifier:Modifier,onClick:()->Unit){
    StudioCard(modifier=modifier.heightIn(min=116.dp),onClick=onClick){
        Column(Modifier.fillMaxWidth().padding(14.dp),verticalArrangement=Arrangement.spacedBy(4.dp)){
            Icon(painterResource(icon),null,tint=MaterialTheme.colorScheme.primary,modifier=Modifier.size(20.dp))
            Spacer(Modifier.height(5.dp))
            Text(name,style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
            Text(value,style=MaterialTheme.typography.headlineSmall)
            Text(if(name=="Tasks today")"Keep moving" else if(name=="Focus time")"Today" else "Daily limit",style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
