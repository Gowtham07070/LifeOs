@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package com.lifeos.app

import android.app.AppOpsManager
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.Intent
import android.os.Process
import android.provider.Settings
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.*
import java.time.LocalDate
import java.time.ZoneId

private data class UsageLine(val name:String,val millis:Long)
private data class UsageReport(val granted:Boolean,val entries:List<UsageLine>,val week:List<PlotPoint> = emptyList())
private fun usageReport(context:Context):UsageReport {
    val ops=context.getSystemService(AppOpsManager::class.java)
    val permitted=ops.unsafeCheckOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS,Process.myUid(),context.packageName)==AppOpsManager.MODE_ALLOWED
    if(!permitted)return UsageReport(false,emptyList())
    val manager=context.getSystemService(UsageStatsManager::class.java)
    val begin=LocalDate.now().atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
    val now=System.currentTimeMillis()
    val tracked=mapOf("com.instagram.android" to "Instagram","com.google.android.youtube" to "YouTube","com.facebook.katana" to "Facebook","com.snapchat.android" to "Snapchat","com.zhiliaoapp.musically" to "TikTok")
    val rows=manager.queryAndAggregateUsageStats(begin,now)
    val zone=ZoneId.systemDefault()
    val week=(6 downTo 0).map{offset->
        val day=LocalDate.now().minusDays(offset.toLong())
        val start=day.atStartOfDay(zone).toInstant().toEpochMilli()
        val end=minOf(now,day.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli())
        val stats=if(end>start)manager.queryAndAggregateUsageStats(start,end) else emptyMap()
        PlotPoint(day.dayOfWeek.name.take(3),tracked.keys.sumOf{stats[it]?.totalTimeInForeground?.coerceAtLeast(0)?:0L}/60000.0)
    }
    return UsageReport(true,tracked.map{(pkg,label)->UsageLine(label,rows[pkg]?.totalTimeInForeground?.coerceAtLeast(0)?:0L)}.sortedByDescending{it.millis},week)
}

@Composable internal fun FocusScreen(repo:LifeRepository){
    val context=LocalContext.current
    val sessions by repo.focusSessions.collectAsStateWithLifecycle(initialValue=emptyList())
    val tasks by repo.tasks.collectAsStateWithLifecycle(initialValue=emptyList())
    val active=sessions.firstOrNull{it.status=="RUNNING"}
    var now by remember{mutableLongStateOf(System.currentTimeMillis())}
    var minutes by remember{mutableIntStateOf(25)}
    var taskId by remember{mutableStateOf<String?>(null)}
    var menu by remember{mutableStateOf(false)}
    var busy by remember{mutableStateOf(false)}
    var error by remember{mutableStateOf("")}
    var report by remember{mutableStateOf<UsageReport?>(null)}
    var section by remember{mutableIntStateOf(0)}
    val scope=rememberCoroutineScope()
    fun submit(block:suspend()->Unit){if(busy)return;busy=true;error="";scope.launch{try{block()}catch(e:CancellationException){throw e}catch(_:Exception){error="Unable to update focus session."}finally{busy=false}}}
    fun refreshUsage(){scope.launch{try{report=withContext(Dispatchers.IO){usageReport(context)}}catch(e:CancellationException){throw e}catch(_:Exception){error="Unable to read usage statistics."}}}
    LaunchedEffect(active?.id){
        while(active!=null){
            now=System.currentTimeMillis()
            if(now>=active.endsAt){
                try{repo.stopFocus(active.id,now)}catch(e:CancellationException){throw e}catch(_:Exception){error="Unable to finish session; reopen Focus to retry."}
                break
            }
            delay(1000)
        }
    }
    Column(verticalArrangement=Arrangement.spacedBy(12.dp)){
        Text("Digital discipline",style=MaterialTheme.typography.headlineMedium)
        FlowRow(horizontalArrangement=Arrangement.spacedBy(8.dp),verticalArrangement=Arrangement.spacedBy(4.dp)){
            FilterChip(selected=section==0,onClick={section=0},label={Text("Focus timer")})
            FilterChip(selected=section==1,onClick={section=1;refreshUsage()},label={Text("Screen time")})
            FilterChip(selected=section==2,onClick={section=2},label={Text("Reels")})
        }
        if(section==0){
            Text("Private focus sessions.",style=MaterialTheme.typography.bodySmall)
            if(active!=null){
                val remaining=((active.endsAt-now).coerceAtLeast(0)+999)/1000
                Card(Modifier.fillMaxWidth(),colors=CardDefaults.cardColors(containerColor=MaterialTheme.colorScheme.primaryContainer)){Column(Modifier.padding(20.dp)){
                    Text("Focus session")
                    Text("%02d:%02d".format(remaining/60,remaining%60),style=MaterialTheme.typography.displayMedium)
                    Text(tasks.firstOrNull{it.id==active.taskId}?.title?:"Personal focus")
                    LinearProgressIndicator(progress={((now-active.startedAt).toDouble()/(active.endsAt-active.startedAt).toDouble()).coerceIn(0.0,1.0).toFloat()},modifier=Modifier.fillMaxWidth().padding(vertical=10.dp))
                    Button(enabled=!busy,onClick={submit{repo.stopFocus(active.id)}}){Text("End session")}
                }}
            }else{
                FlowRow(horizontalArrangement=Arrangement.spacedBy(8.dp),verticalArrangement=Arrangement.spacedBy(4.dp)){listOf(15,25,50).forEach{m->FilterChip(selected=minutes==m,onClick={minutes=m},label={Text("$m min")})}}
                Box{OutlinedButton(onClick={menu=true}){Text(tasks.firstOrNull{it.id==taskId}?.title?:"No linked task")};DropdownMenu(expanded=menu,onDismissRequest={menu=false}){DropdownMenuItem(text={Text("No linked task")},onClick={taskId=null;menu=false});tasks.filter{!it.done}.forEach{t->DropdownMenuItem(text={Text(t.title)},onClick={taskId=t.id;menu=false})}}}
                Button(enabled=!busy,onClick={submit{now=System.currentTimeMillis();repo.startFocus(minutes,taskId,now)}}){Text("Start focus")}
            }
            TrendChart("Weekly focus time",(6 downTo 0).map{offset->val day=LocalDate.now().minusDays(offset.toLong());PlotPoint(day.dayOfWeek.name.take(3),sessions.filter{it.finishedAt!=null&&java.time.Instant.ofEpochMilli(it.startedAt).atZone(ZoneId.systemDefault()).toLocalDate()==day}.sumOf{((it.finishedAt?:it.startedAt)-it.startedAt).coerceAtLeast(0)/60000}.toDouble())},"Focus minutes",line=true,format={it.toLong().toString()+" min"})
            Text("Session history",style=MaterialTheme.typography.titleLarge)
            sessions.filter{it.status!="RUNNING"}.take(30).forEach{s->Text(((s.finishedAt?:s.startedAt)-s.startedAt).coerceAtLeast(0).div(60000).toString()+" min · "+s.status+" · "+(tasks.firstOrNull{it.id==s.taskId}?.title?:"Personal focus"))}
        }else if(section==1){
            Text("Today's estimated app use",style=MaterialTheme.typography.titleLarge)
            Text("Read on demand from Android usage access. Only listed social apps are displayed; no raw events are saved or uploaded. This is total app time, not a reel count.",style=MaterialTheme.typography.bodySmall)
            OutlinedButton(onClick={try{context.startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS))}catch(_:Exception){error="Open Android settings and search Usage access."}}){Text("Manage usage access")}
            Button(onClick={refreshUsage()}){Text("Refresh statistics")}
            val current=report
            if(current==null)Text("Refresh to load statistics.")
            else if(!current.granted)Text("Usage access is disabled. Enable it in Android settings, then refresh.")
            else {TrendChart("Weekly social app time",current.week,"Minutes",line=true,format={it.toLong().toString()+" min"});current.entries.forEach{line->
                val mins=line.millis/60000
                Card(Modifier.fillMaxWidth()){Row(Modifier.padding(14.dp)){Text(line.name,Modifier.weight(1f));Text("${mins/60}h ${mins%60}m")}}
            }}
        }
        if(section==2)ReelScreen()
        if(error.isNotBlank())Text(error,color=MaterialTheme.colorScheme.error)
    }
}
