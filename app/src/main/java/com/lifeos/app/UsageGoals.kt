package com.lifeos.app

import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.Intent
import android.provider.Settings
import android.os.UserManager
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import androidx.lifecycle.repeatOnLifecycle
import java.time.LocalDate
import java.time.ZoneId

internal data class UsageGoal(val key:String,val pkg:String,val name:String,val defaultMinutes:Int)
internal object UsageGoals {
    val apps=listOf(UsageGoal("ig","com.instagram.android","Instagram",30),UsageGoal("yt","com.google.android.youtube","YouTube",45))
    fun prefs(context:Context)=context.getSharedPreferences("usage_goals",Context.MODE_PRIVATE)
    fun minutes(context:Context,app:UsageGoal)=prefs(context).getInt(app.key+"_minutes",app.defaultMinutes).coerceIn(1,1440)
    fun save(context:Context,app:UsageGoal,minutes:Int){require(minutes in 1..1440);prefs(context).edit().putInt(app.key+"_minutes",minutes).apply()}
    // Android aggregates usage into interval buckets. These are estimates of total
    // foreground app time, not individual Reels/Shorts or precise stopwatch values.
    // Null means unavailable (permission denied, locked user, or query failure).
    fun today(context:Context):Map<String,Long>?=runCatching {
        if(!LifePermissions.usage(context)||!context.getSystemService(UserManager::class.java).isUserUnlocked)return null
        val start=LocalDate.now().atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
        val end=System.currentTimeMillis()
        if(end<=start)return apps.associate{it.key to 0L}
        val stats=context.getSystemService(UsageStatsManager::class.java).queryAndAggregateUsageStats(start,end)?:return null
        apps.associate{app->app.key to (stats[app.pkg]?.totalTimeInForeground?:0L).coerceIn(0L,end-start)}
    }.getOrNull()
    fun display(millis:Long?):String=if(millis==null)"Unavailable" else {
        val m=millis/60000L
        if(m>=60) "${m/60}h ${m%60}m" else "${m}m"
    }
    fun openWellbeing(context:Context):Boolean{
        // OEMs may not expose a dedicated settings activity. Fall back to Settings.
        if(runCatching{context.startActivity(Intent("android.settings.WELLBEING_SETTINGS"));true}.getOrDefault(false))return true
        return runCatching{context.startActivity(Intent(Settings.ACTION_SETTINGS));true}.getOrDefault(false)
    }
}

@Composable internal fun rememberTodayUsage():State<Map<String,Long>?>{
    val context=LocalContext.current
    val lifecycle=LocalLifecycleOwner.current.lifecycle
    val state=remember{mutableStateOf<Map<String,Long>?>(null)}
    LaunchedEffect(context,lifecycle){
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED){
            while(true){
                state.value=withContext(Dispatchers.IO){UsageGoals.today(context)}
                delay(15000)
            }
        }
    }
    return state
}
