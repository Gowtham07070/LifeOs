package com.lifeos.app
import android.content.Context
import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import com.lifeos.core.FocusSchedule
import androidx.compose.animation.core.*
import androidx.compose.ui.draw.scale

@Composable internal fun ReelScreen(){
    val context=LocalContext.current
    val prefs=remember{context.getSharedPreferences(ReelLocal.PREFS,Context.MODE_PRIVATE)}
    var enabled by remember{mutableStateOf(prefs.getBoolean("enabled",false))}
    var interrupt by remember{mutableStateOf(prefs.getBoolean("interrupt",false))}
    var limit by remember{mutableStateOf(prefs.getInt("limit",50).toString())}
    var savedLimit by remember{mutableIntStateOf(prefs.getInt("limit",50))}
    var count by remember{mutableIntStateOf(ReelLocal.count(prefs))}
    var error by remember{mutableStateOf("")}
    var consent by remember{mutableStateOf(false)}
    var floating by remember{mutableStateOf(prefs.getBoolean("floating",false))}
    var hard by remember{mutableStateOf(prefs.getBoolean("hard_limit",false))}
    var schedule by remember{mutableStateOf(prefs.getBoolean("schedule",false))}
    var start by remember{mutableStateOf("%02d:%02d".format(prefs.getInt("start",540)/60,prefs.getInt("start",540)%60))}
    var end by remember{mutableStateOf("%02d:%02d".format(prefs.getInt("end",1020)/60,prefs.getInt("end",1020)%60))}
    var restrictConsent by remember{mutableStateOf(false)}
    LaunchedEffect(Unit){while(true){count=ReelLocal.count(prefs);delay(1000)}}
    if(consent)AlertDialog(onDismissRequest={consent=false},title={Text("Enable scrolling detection?")},
        text={Text("LifeOS uses Android Accessibility to recognize supported short-video scroll events by their interface resource IDs. It does not read or save text, messages, passwords, or video contents. Counting and reminders are optional; you can stop them at any time.")},
        confirmButton={TextButton(onClick={enabled=true;prefs.edit().putBoolean("enabled",true).apply();consent=false}){Text("Enable")}},
        dismissButton={TextButton(onClick={consent=false}){Text("Cancel")}})
    if(restrictConsent)AlertDialog(onDismissRequest={restrictConsent=false},title={Text("Enable scheduled app exits?")},
        text={Text("During your selected daily window, LifeOS sends you back to the home screen when supported Instagram, YouTube or Facebook app events are detected. Android settings remain available so you can turn this off. This is not tamper-proof device management.")},
        confirmButton={TextButton(onClick={try{val s=FocusSchedule.parse(start);val e=FocusSchedule.parse(end);require(s!=e);prefs.edit().putInt("start",s).putInt("end",e).putBoolean("schedule",true).apply();schedule=true;error=""}catch(_:Exception){error="Enter two different valid HH:MM times."};restrictConsent=false}){Text("Enable schedule")}},
        dismissButton={TextButton(onClick={restrictConsent=false}){Text("Cancel")}})
    Column(verticalArrangement=Arrangement.spacedBy(12.dp)){
        Text("Scrolling discipline",style=MaterialTheme.typography.titleLarge)
        Text("Experimental reel transition estimates for supported Instagram, YouTube Shorts and Facebook interfaces. Changes in other apps can prevent detection.",style=MaterialTheme.typography.bodySmall)
        Card(Modifier.fillMaxWidth(),colors=CardDefaults.cardColors(containerColor=MaterialTheme.colorScheme.primaryContainer)){
            Column(Modifier.padding(20.dp),verticalArrangement=Arrangement.spacedBy(8.dp)){
                BrainMascot(count>=savedLimit)
                Text("Today's estimated transitions")
                Text(count.toString(),style=MaterialTheme.typography.displayMedium)
                LinearProgressIndicator(progress={(count.toFloat()/savedLimit.coerceAtLeast(1)).coerceIn(0f,1f)},modifier=Modifier.fillMaxWidth())
                Text("Limit: "+savedLimit+" · "+(if(count>=savedLimit)"Break time" else "Within limit"))
            }
        }
        Row{Column(Modifier.weight(1f)){Text("Enable counting");Text("Off by default",style=MaterialTheme.typography.bodySmall)}
            Switch(checked=enabled,onCheckedChange={if(it)consent=true else{enabled=false;prefs.edit().putBoolean("enabled",false).apply()}})}
        OutlinedButton(onClick={try{context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))}catch(_:Exception){error="Open Android Accessibility settings manually."}}){Text("Manage Android accessibility access")}
        OutlinedTextField(limit,{limit=it},label={Text("Daily limit")},singleLine=true,modifier=Modifier.fillMaxWidth())
        Button(onClick={val n=limit.toIntOrNull();if(n==null||n !in 1..10000)error="Enter a limit from 1 to 10000." else{savedLimit=n;prefs.edit().putInt("limit",n).apply();error=""}}){Text("Save limit")}
        Row{Column(Modifier.weight(1f)){Text("Show break reminder at limit");Text("Continue or leave at any time.",style=MaterialTheme.typography.bodySmall)}
            Switch(checked=interrupt,onCheckedChange={interrupt=it;prefs.edit().putBoolean("interrupt",it).apply()})}
        Row{Column(Modifier.weight(1f)){Text("Floating reel counter");Text("Shows on supported reel events.",style=MaterialTheme.typography.bodySmall)}
            Switch(checked=floating,onCheckedChange={floating=it;prefs.edit().putBoolean("floating",it).apply()})}
        Row{Column(Modifier.weight(1f)){Text("Exit app at limit");Text("Requires counting and break control above.",style=MaterialTheme.typography.bodySmall)}
            Switch(checked=hard,onCheckedChange={hard=it;prefs.edit().putBoolean("hard_limit",it).apply()})}
        HorizontalDivider()
        Text("Scheduled focus restrictions",style=MaterialTheme.typography.titleLarge)
        Text("Daily exit window for Instagram, YouTube and Facebook. You can choose an overnight window. Requires enabled counting and accessibility access.",style=MaterialTheme.typography.bodySmall)
        OutlinedTextField(start,{start=it},label={Text("Start (HH:MM)")},singleLine=true,modifier=Modifier.fillMaxWidth())
        OutlinedTextField(end,{end=it},label={Text("End (HH:MM)")},singleLine=true,modifier=Modifier.fillMaxWidth())
        Button(onClick={restrictConsent=true}){Text(if(schedule)"Update schedule" else "Enable schedule")}
        if(schedule)TextButton(onClick={schedule=false;prefs.edit().putBoolean("schedule",false).apply()}){Text("Disable schedule")}
        Text("Restrictions are best-effort and can be disabled. No text, messages or media are stored. Counts are estimates.",style=MaterialTheme.typography.bodySmall)
        if(error.isNotBlank())Text(error,color=MaterialTheme.colorScheme.error)
    }
}

@Composable private fun BrainMascot(atLimit:Boolean){
    val animation=rememberInfiniteTransition(label="brain breathing")
    val scale by animation.animateFloat(initialValue=0.95f,targetValue=1.08f,animationSpec=infiniteRepeatable(tween(1300,easing=FastOutSlowInEasing),RepeatMode.Reverse),label="breathing")
    Column(horizontalAlignment=androidx.compose.ui.Alignment.CenterHorizontally,modifier=Modifier.fillMaxWidth()){
        Text("🧠",style=MaterialTheme.typography.displayMedium,modifier=Modifier.scale(scale))
        Text(if(atLimit)"Time to recharge!" else "You've got this!",style=MaterialTheme.typography.bodySmall)
    }
}
