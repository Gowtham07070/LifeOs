package com.lifeos.app

import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable internal fun UsageGoalsScreen(){
    val context=LocalContext.current
    val automatic by rememberTodayUsage()
    val scope=rememberCoroutineScope()
    var refreshed by remember{mutableStateOf<Map<String,Long>?>(null)}
    var error by remember{mutableStateOf("")}
    var revision by remember{mutableIntStateOf(0)}
    LaunchedEffect(automatic){refreshed=automatic}
    StudioHero{
        Text("Digital discipline",style=MaterialTheme.typography.headlineSmall)
        Text("Daily app time goals",style=MaterialTheme.typography.titleMedium)
        Text("No accessibility service, screen recording or external overlay.",style=MaterialTheme.typography.bodySmall)
    }
    Column(Modifier.fillMaxWidth(),verticalArrangement=Arrangement.spacedBy(12.dp)){
        UsageGoals.apps.forEach{app->
            val goal=remember(revision,app){UsageGoals.minutes(context,app)}
            var draft by remember(app){mutableStateOf(goal.toString())}
            val used=refreshed?.get(app.key)
            val limitMillis=goal*60000L
            StudioCard(Modifier.fillMaxWidth()){
                Column(Modifier.padding(16.dp),verticalArrangement=Arrangement.spacedBy(9.dp)){
                    Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(9.dp)){
                        StudioIcon(if(app.key=="ig")R.drawable.studio_instagram else R.drawable.studio_youtube)
                        Column(Modifier.weight(1f)){
                            Text(app.name,style=MaterialTheme.typography.titleMedium)
                            Text("Total app foreground time · estimated",style=MaterialTheme.typography.bodySmall)
                        }
                    }
                    Text(UsageGoals.display(used)+" / "+goal+"m",style=MaterialTheme.typography.headlineMedium,color=MaterialTheme.colorScheme.primary)
                    if(used!=null){
                        LinearProgressIndicator(progress={(used.toDouble()/limitMillis).coerceIn(0.0,1.0).toFloat()},modifier=Modifier.fillMaxWidth())
                        Text(if(used>=limitMillis)"Goal reached — LifeOS does not block the app" else UsageGoals.display(limitMillis-used)+" remaining to goal",style=MaterialTheme.typography.bodySmall)
                    }else Text("Usage unavailable. Check Android Usage access.",style=MaterialTheme.typography.bodySmall)
                    OutlinedTextField(draft,{draft=it.filter(Char::isDigit).take(4)},label={Text("Daily goal (minutes)")},singleLine=true,keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Number),modifier=Modifier.fillMaxWidth())
                    StudioButton(onClick={val m=draft.toIntOrNull();if(m==null||m !in 1..1440)error="Enter a goal between 1 and 1440 minutes." else{UsageGoals.save(context,app,m);revision++;error=""}},modifier=Modifier.fillMaxWidth()){Text("Save "+app.name+" goal")}
                    StudioSecondary(onClick={if(!UsageGoals.openWellbeing(context))error="Open Android Settings manually."},modifier=Modifier.fillMaxWidth()){Text("Configure Android app timer")}
                }
            }
        }
        Text("LifeOS goals are informational. For actual blocking, open Android Settings → Digital Wellbeing → App timers, select Instagram or YouTube, and enter your desired daily limit. LifeOS cannot set or verify system timers. Android may limit the whole app, not just videos.",style=MaterialTheme.typography.bodySmall)
        StudioSecondary(onClick={try{context.startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS))}catch(_:Exception){error="Open Android Settings and search Usage access."}},modifier=Modifier.fillMaxWidth()){Text("Manage usage access")}
        StudioButton(onClick={scope.launch{refreshed=withContext(Dispatchers.IO){UsageGoals.today(context)}}},modifier=Modifier.fillMaxWidth()){Text("Refresh usage")}
        if(error.isNotEmpty())Text(error,color=MaterialTheme.colorScheme.error)
    }
}
