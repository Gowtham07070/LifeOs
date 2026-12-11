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
    LaunchedEffect(Unit){while(true){count=ReelLocal.count(prefs);delay(1000)}}
    if(consent)AlertDialog(onDismissRequest={consent=false},title={Text("Enable scrolling detection?")},
        text={Text("LifeOS uses Android Accessibility to recognize supported short-video scroll events by their interface resource IDs. It does not read or save text, messages, passwords, or video contents. Counting and reminders are optional; you can stop them at any time.")},
        confirmButton={TextButton(onClick={enabled=true;prefs.edit().putBoolean("enabled",true).apply();consent=false}){Text("Enable")}},
        dismissButton={TextButton(onClick={consent=false}){Text("Cancel")}})
    Column(verticalArrangement=Arrangement.spacedBy(12.dp)){
        Text("Scrolling discipline",style=MaterialTheme.typography.titleLarge)
        Text("Experimental reel transition estimates for supported Instagram, YouTube Shorts and Facebook interfaces. Changes in other apps can prevent detection.",style=MaterialTheme.typography.bodySmall)
        Card(Modifier.fillMaxWidth(),colors=CardDefaults.cardColors(containerColor=MaterialTheme.colorScheme.primaryContainer)){
            Column(Modifier.padding(20.dp),verticalArrangement=Arrangement.spacedBy(8.dp)){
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
        Text("The reminder is dismissible. This is not strict application blocking, and not an exact video count. Nothing is shared or uploaded.",style=MaterialTheme.typography.bodySmall)
        if(error.isNotBlank())Text(error,color=MaterialTheme.colorScheme.error)
    }
}
