package com.lifeos.app
import android.content.Context
import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.unit.sp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import com.lifeos.core.FocusSchedule

@Composable internal fun ReelScreen(){
    val context=LocalContext.current
    val prefs=remember{context.getSharedPreferences(ReelLocal.PREFS,Context.MODE_PRIVATE)}
    var access by remember{mutableStateOf(LifePermissions.reels(context))}
    var enabled by remember{mutableStateOf(LifePermissions.reels(context)&&prefs.getBoolean("enabled",false))}
    var stopConsent by remember{mutableStateOf(false)}
    var consent by remember{mutableStateOf(false)}
    var tick by remember{mutableIntStateOf(0)}
    var ig by remember{mutableStateOf(ReelLocal.requested(prefs,"ig").toString())}
    var yt by remember{mutableStateOf(ReelLocal.requested(prefs,"yt").toString())}
    var error by remember{mutableStateOf("")}
    var schedule by remember{mutableStateOf(prefs.getBoolean("schedule",false))}
    var start by remember{mutableStateOf("%02d:%02d".format(prefs.getInt("start",540)/60,prefs.getInt("start",540)%60))}
    var end by remember{mutableStateOf("%02d:%02d".format(prefs.getInt("end",1020)/60,prefs.getInt("end",1020)%60))}
    LaunchedEffect(Unit){while(true){tick++;access=LifePermissions.reels(context);enabled=access&&prefs.getBoolean("enabled",false);delay(800)}}
    fun openAccess(){try{context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))}catch(_:Exception){error="Open Android Accessibility settings and select LifeOS."}}
    fun disableGuard(){
        prefs.edit().putBoolean("enabled",false).putBoolean("payment_compatible",true).apply()
        enabled=false
        if(access&&!ReelService.disableByOwner())openAccess()
    }
    if(stopConsent)AlertDialog(onDismissRequest={stopConsent=false},title={Text("Turn off short-video accessibility?")},
        text={Text("This turns off the actual Android accessibility service, not just the counter. Reels and Shorts counting and blocking will stop. Your saved counts and limits are retained. Payment notification detection and the rest of LifeOS remain available. Android will require your consent to enable accessibility again.")},
        confirmButton={TextButton(onClick={stopConsent=false;disableGuard()}){Text("Turn off accessibility")}},
        dismissButton={TextButton(onClick={stopConsent=false}){Text("Cancel")}})
    val snapshot=remember(tick){listOf("ig","yt").map{key->Triple(key,ReelLocal.count(prefs,key),ReelLocal.limit(prefs,key))}}
    if(consent)AlertDialog(onDismissRequest={consent=false},title={Text("Enable short-video guard?")},
        text={Text("LifeOS uses Android Accessibility to inspect supported viewer resource identifiers and detect transitions. It never reads or stores messages, media or passwords. An estimated count appears only over detected Reels and Shorts. At the limit the viewer is covered. Normal browsing is not intentionally blocked. App updates can affect detection. Payment apps may restrict transactions while this accessibility service is enabled. You can revoke Android access at any time.")},
        confirmButton={TextButton(onClick={prefs.edit().putBoolean("enabled",true).putBoolean("payment_compatible",false).apply();consent=false;if(!access)openAccess() else enabled=true}){Text("Enable")}},
        dismissButton={TextButton(onClick={consent=false}){Text("Cancel")}})
    Column(verticalArrangement=Arrangement.spacedBy(12.dp)){
        StudioHero{Column(Modifier.fillMaxWidth(),horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.spacedBy(6.dp)){
            Text("🧠",fontSize=42.sp)
            Text("Take control of your scroll",style=MaterialTheme.typography.titleMedium)
            Text("Independent Reels and Shorts limits",style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
        }}
        snapshot.forEach{(key,count,limit)->
            StudioCard(Modifier.fillMaxWidth(),colors=CardDefaults.cardColors(containerColor=MaterialTheme.colorScheme.surfaceContainer)){
                Column(Modifier.padding(18.dp),verticalArrangement=Arrangement.spacedBy(8.dp)){
                    Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(9.dp)){StudioIcon(R.drawable.studio_reels);Text(if(key=="ig")"Instagram Reels" else "YouTube Shorts",style=MaterialTheme.typography.titleMedium)}
                    Text("$count / $limit",style=MaterialTheme.typography.headlineMedium,color=if(count>=limit)MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary)
                    LinearProgressIndicator(progress={(count.toFloat()/limit).coerceIn(0f,1f)},modifier=Modifier.fillMaxWidth())
                    Text(if(!enabled)"Guard off · saved count" else if(count>=limit)"Blocked until midnight" else (limit-count).toString()+" remaining today",style=MaterialTheme.typography.bodySmall)
                }
            }
        }
        StudioCard(Modifier.fillMaxWidth()){Column(Modifier.padding(14.dp),verticalArrangement=Arrangement.spacedBy(8.dp)){
            Row(verticalAlignment=Alignment.CenterVertically){Column(Modifier.weight(1f)){Text("Enable guard");Text(if(access)"Android accessibility is on" else "Android accessibility is off",style=MaterialTheme.typography.bodySmall)};Switch(checked=enabled,onCheckedChange={if(it)consent=true else stopConsent=true})}
            Text("Payment compatibility",style=MaterialTheme.typography.titleMedium)
            Text("If a UPI app blocks payments because of accessibility, turn off LifeOS accessibility. Payment detection uses separate notification access and can remain enabled. Do not override payment security warnings.",style=MaterialTheme.typography.bodySmall)
            if(access)StudioSecondary(onClick={stopConsent=true},modifier=Modifier.fillMaxWidth()){Text("Turn off accessibility")}
            else Text("Short-video guard is inactive. Re-enable it only when you choose.",style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
            StudioSecondary(onClick={openAccess()},modifier=Modifier.fillMaxWidth()){Text("Manage Android accessibility access")}
        }}
        Text("Set daily limits",style=MaterialTheme.typography.titleLarge)
        OutlinedTextField(ig,{ig=it.filter(Char::isDigit).take(5)},label={Text("Instagram Reels limit")},singleLine=true,modifier=Modifier.fillMaxWidth())
        OutlinedTextField(yt,{yt=it.filter(Char::isDigit).take(5)},label={Text("YouTube Shorts limit")},singleLine=true,modifier=Modifier.fillMaxWidth())
        StudioButton(onClick={val a=ig.toIntOrNull();val b=yt.toIntOrNull();if(a==null||b==null||a !in 1..10000||b !in 1..10000)error="Enter limits from 1 to 10000." else{ReelLocal.saveLimit(prefs,"ig",a);ReelLocal.saveLimit(prefs,"yt",b);tick++;error=""}}){Text("Save limits")}
        Text("Independent limits reset at midnight. Once reached, raising a limit takes effect tomorrow. Counts are estimates, not completed video views.",style=MaterialTheme.typography.bodySmall)
        HorizontalDivider()
        Text("Scheduled focus restrictions",style=MaterialTheme.typography.titleLarge)
        Text("Block detected short-video viewers during your selected daily window, including overnight.",style=MaterialTheme.typography.bodySmall)
        OutlinedTextField(start,{start=it},label={Text("Start (HH:MM)")},singleLine=true,modifier=Modifier.fillMaxWidth())
        OutlinedTextField(end,{end=it},label={Text("End (HH:MM)")},singleLine=true,modifier=Modifier.fillMaxWidth())
        StudioButton(onClick={try{val s=FocusSchedule.parse(start);val e=FocusSchedule.parse(end);require(s!=e);prefs.edit().putInt("start",s).putInt("end",e).putBoolean("schedule",true).apply();schedule=true;error=""}catch(_:Exception){error="Enter two different valid HH:MM times."}}){Text(if(schedule)"Update schedule" else "Enable schedule")}
        if(schedule)TextButton(onClick={schedule=false;prefs.edit().putBoolean("schedule",false).apply()}){Text("Disable schedule")}
        if(error.isNotBlank())Text(error,color=MaterialTheme.colorScheme.error)
    }
}
