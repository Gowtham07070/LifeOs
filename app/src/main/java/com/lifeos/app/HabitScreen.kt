@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package com.lifeos.app
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.*
import java.time.LocalDate

@Composable internal fun HabitScreen(repo:HabitRepository){
    val habits by repo.habits.collectAsStateWithLifecycle(initialValue=emptyList())
    val days by repo.days.collectAsStateWithLifecycle(initialValue=emptyList())
    var title by remember{mutableStateOf("")};var busy by remember{mutableStateOf(false)};var error by remember{mutableStateOf("")}
    var today by remember{mutableStateOf(LocalDate.now())}
    var archive by remember{mutableStateOf<Habit?>(null)}
    val scope=rememberCoroutineScope()
    LaunchedEffect(Unit){while(true){today=LocalDate.now();delay(60000)}}
    fun submit(block:suspend()->Unit){if(busy)return;busy=true;error="";scope.launch{try{block()}catch(e:CancellationException){throw e}catch(_:Exception){error="Unable to save habit."}finally{busy=false}}}
    archive?.let{h->AlertDialog(onDismissRequest={archive=null},title={Text("Archive habit?")},text={Text("Your check-in history is retained.")},confirmButton={TextButton(onClick={submit{repo.archive(h.id);archive=null}}){Text("Archive")}},dismissButton={TextButton(onClick={archive=null}){Text("Cancel")}})}
    Column(verticalArrangement=Arrangement.spacedBy(10.dp)){
        StudioSection("Daily habits")
        Text("Today · "+today)

        var expandedHabit by remember{mutableStateOf<String?>(null)}
        StudioCard(Modifier.fillMaxWidth()){Column(Modifier.padding(horizontal=14.dp,vertical=5.dp)){
        if(habits.none{it.active})Text("No daily habits yet.",modifier=Modifier.padding(vertical=9.dp),style=MaterialTheme.typography.bodySmall)
        habits.filter{it.active}.forEachIndexed{i,h->
            val dates=days.filter{it.habitId==h.id}.map{it.day}.toSet()
            val done=today.toString() in dates
            var streak=0;var d=if(done)today else today.minusDays(1)
            while(d.toString() in dates){streak++;d=d.minusDays(1)}
            if(i>0)HorizontalDivider(color=MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha=.15f))
            Row{Checkbox(checked=done,onCheckedChange={submit{repo.check(h.id,today,it)}},enabled=!busy);Column(Modifier.weight(1f).padding(top=8.dp)){Text(h.title,style=MaterialTheme.typography.titleSmall);Text("$streak day streak",style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)};TextButton(onClick={expandedHabit=if(expandedHabit==h.id)null else h.id}){Text("Details")}}
            if(expandedHabit==h.id){
                FlowRow(horizontalArrangement=Arrangement.spacedBy(4.dp),verticalArrangement=Arrangement.spacedBy(4.dp)){(6 downTo 0).forEach{offset->val date=today.minusDays(offset.toLong());StudioChip(selected=date.toString() in dates,enabled=!busy&&date>=LocalDate.parse(h.createdDate),onClick={submit{repo.check(h.id,date,date.toString() !in dates)}},label={Text(date.dayOfWeek.name.take(1))})}}
                TextButton(enabled=!busy,onClick={archive=h}){Text("Archive")}
            }
        }
        }}
        TrendChart("Weekly habit activity",(6 downTo 0).map{offset->val date=today.minusDays(offset.toLong());PlotPoint(date.dayOfWeek.name.take(3),days.count{it.day==date.toString()}.toDouble())},"Check-ins")
        OutlinedTextField(title,{title=it},label={Text("New daily habit")},modifier=Modifier.fillMaxWidth(),enabled=!busy)
        StudioButton(enabled=!busy&&title.isNotBlank(),onClick={submit{repo.add(title);title=""}}){Text("Create habit")}
        Text("Completed archived habits: "+habits.count{!it.active})
        if(error.isNotBlank())Text(error,color=MaterialTheme.colorScheme.error)
    }
}
