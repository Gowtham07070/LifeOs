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
import androidx.compose.ui.Alignment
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

/** The daily focus target shown on the Home ring and the Focus page. Stored on the device only. */
internal object FocusGoal {
    private const val PREFS = "focus_goal"
    private const val KEY = "minutes"
    const val DEFAULT = 120
    val choices = listOf(60, 90, 120, 180, 240)
    fun minutes(context: Context): Int = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getInt(KEY, DEFAULT).coerceIn(15, 600)
    fun save(context: Context, minutes: Int): Boolean {
        require(minutes in 15..600)
        return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putInt(KEY, minutes).commit()
    }
}

/** Minutes of finished focus sessions that started on [day]. */
internal fun focusMinutesOn(sessions: List<FocusSession>, day: LocalDate, zone: ZoneId = ZoneId.systemDefault()): Long =
    sessions.filter { it.finishedAt != null && java.time.Instant.ofEpochMilli(it.startedAt).atZone(zone).toLocalDate() == day }
        .sumOf { ((it.finishedAt ?: it.startedAt) - it.startedAt).coerceAtLeast(0) / 60000 }

@Composable internal fun FocusScreen(repo:LifeRepository,initialSection:Int=0){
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
    var section by remember(initialSection){mutableIntStateOf(initialSection.coerceIn(0,3))}
    var goal by remember{mutableIntStateOf(FocusGoal.minutes(context))}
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
        FlowRow(horizontalArrangement=Arrangement.spacedBy(8.dp),verticalArrangement=Arrangement.spacedBy(4.dp)){
            StudioChip(selected=section==0,onClick={section=0},label={Text("Focus timer")})
            StudioChip(selected=section==1,onClick={section=1;refreshUsage()},label={Text("Screen time")})
            StudioChip(selected=section==2,onClick={section=2},label={Text("App limits")})
            StudioChip(selected=section==3,onClick={section=3},label={Text("Reels & Shorts")})
        }
        if(section==0){
            val remaining=active?.let{((it.endsAt-now).coerceAtLeast(0)+999)/1000}?:minutes*60L
            StudioCard(Modifier.fillMaxWidth()){Column(Modifier.padding(20.dp),horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.spacedBy(12.dp)){
                Text("Deep work",style=MaterialTheme.typography.titleMedium)
                StudioTimerRing("%02d:%02d".format(remaining/60,remaining%60),if(active==null)"Ready when you are" else "Focusing",if(active==null).85f else (remaining*1000f/(active.endsAt-active.startedAt).coerceAtLeast(1)).coerceIn(0f,1f))
                FlowRow(horizontalArrangement=Arrangement.spacedBy(6.dp)){listOf(15,25,50).forEach{m->StudioChip(selected=minutes==m,onClick={minutes=m},enabled=active==null,label={Text("$m min")})}}
                if(active==null){
                    Box{StudioSecondary(onClick={menu=true}){Text(tasks.firstOrNull{it.id==taskId}?.title?:"No linked task")};DropdownMenu(expanded=menu,onDismissRequest={menu=false}){DropdownMenuItem(text={Text("No linked task")},onClick={taskId=null;menu=false});tasks.filter{!it.done}.forEach{t->DropdownMenuItem(text={Text(t.title)},onClick={taskId=t.id;menu=false})}}}
                    StudioButton(enabled=!busy,onClick={submit{now=System.currentTimeMillis();repo.startFocus(minutes,taskId,now)}}){Text("Start focus")}
                }else{
                    Text(tasks.firstOrNull{it.id==active.taskId}?.title?:"Personal focus",style=MaterialTheme.typography.bodySmall)
                    StudioButton(enabled=!busy,onClick={submit{repo.stopFocus(active.id)}}){Text("End session")}
                }
            }}
            val today=focusMinutesOn(sessions,LocalDate.now())
            StudioCard(Modifier.fillMaxWidth()){Column(Modifier.padding(16.dp),verticalArrangement=Arrangement.spacedBy(10.dp)){
                Row(verticalAlignment=Alignment.CenterVertically){
                    Text("Today",style=MaterialTheme.typography.titleMedium,modifier=Modifier.weight(1f))
                    Text("$today of $goal min",style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
                }
                StudioProgress(today.toFloat()/goal,tone=Tone.GOLD)
                if(today>=goal)Text("Daily focus goal reached.",style=MaterialTheme.typography.bodySmall,color=Life.tones.winText)
                Text("Daily goal",style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
                FlowRow(horizontalArrangement=Arrangement.spacedBy(6.dp),verticalArrangement=Arrangement.spacedBy(4.dp)){
                    FocusGoal.choices.forEach{m->StudioChip(selected=goal==m,onClick={if(FocusGoal.save(context,m))goal=m else error="Unable to save the focus goal."},label={Text(if(m%60==0)"${m/60} h" else "${m/60} h ${m%60} min")})}
                }
            }}
            StudioSection("Session history")
            StudioCard(Modifier.fillMaxWidth()){Column(Modifier.padding(horizontal=14.dp,vertical=5.dp)){
                val completed=sessions.filter{it.status!="RUNNING"}.take(30)
                if(completed.isEmpty())Text("No focus sessions yet.",modifier=Modifier.padding(vertical=9.dp),style=MaterialTheme.typography.bodySmall)
                completed.forEachIndexed{i,s->
                    if(i>0)HorizontalDivider(color=MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha=.15f))
                    StudioRow(tasks.firstOrNull{it.id==s.taskId}?.title?:"Personal focus",s.status.lowercase().replaceFirstChar{it.uppercase()},((s.finishedAt?:s.startedAt)-s.startedAt).coerceAtLeast(0).div(60000).toString()+"m",R.drawable.nav_focus,tone=Tone.GOLD)
                }
            }}
            TrendChart("Weekly focus time",(6 downTo 0).map{offset->val day=LocalDate.now().minusDays(offset.toLong());PlotPoint(day.dayOfWeek.name.take(3),focusMinutesOn(sessions,day).toDouble())},"Focus minutes",line=true,format={it.toLong().toString()+" min"})
        }else if(section==1){
            Text("Today's estimated app use",style=MaterialTheme.typography.titleLarge)
            Text("Read on demand from Android usage access. Only listed social apps are displayed; no raw events are saved or uploaded. This is total app time, not a reel count.",style=MaterialTheme.typography.bodySmall)
            StudioSecondary(onClick={try{context.startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS))}catch(_:Exception){error="Open Android settings and search Usage access."}}){Text("Manage usage access")}
            StudioButton(onClick={refreshUsage()}){Text("Refresh statistics")}
            val current=report
            if(current==null)Text("Refresh to load statistics.")
            else if(!current.granted)Text("Usage access is disabled. Enable it in Android settings, then refresh.")
            else {TrendChart("Weekly social app time",current.week,"Minutes",line=true,format={it.toLong().toString()+" min"});current.entries.forEach{line->
                val mins=line.millis/60000
                StudioCard(Modifier.fillMaxWidth()){Row(Modifier.padding(14.dp)){Text(line.name,Modifier.weight(1f));Text("${mins/60}h ${mins%60}m")}}
            }}
        }
        if(section==2)UsageGoalsScreen()
        if(section==3)VideoCountScreen()
        if(error.isNotBlank())Text(error,color=MaterialTheme.colorScheme.error)
    }
}
