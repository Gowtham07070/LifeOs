package com.lifeos.app

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp

@Composable internal fun VideoCountScreen(){
    val context=LocalContext.current
    val store=remember(context){VideoCounts.from(context)}
    val counts by rememberVideoCounts()
    val usage by rememberTodayUsage()
    var message by remember{mutableStateOf("")}
    Column(Modifier.fillMaxWidth(),verticalArrangement=Arrangement.spacedBy(12.dp)){
        StudioHero{
            Text("Reels & Shorts",style=MaterialTheme.typography.headlineSmall)
            Text("Saved counts + manual logging",style=MaterialTheme.typography.titleMedium)
            Text("Automatic native swipe detection is unavailable. No accessibility, external overlay, or embedded player.",style=MaterialTheme.typography.bodySmall)
        }
        counts.forEach{s->
            var draft by remember(s.key){mutableStateOf("")}
            var goal by remember(s.key){mutableStateOf(s.goal.toString())}
            var correct by remember(s.key){mutableStateOf(false)}
            var correction by remember(s.key){mutableStateOf("")}
            StudioCard(Modifier.fillMaxWidth()){
                Column(Modifier.padding(16.dp),verticalArrangement=Arrangement.spacedBy(9.dp)){
                    Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(8.dp)){
                        StudioIcon(if(s.key=="ig")R.drawable.studio_instagram else R.drawable.studio_youtube)
                        Text(s.title,Modifier.weight(1f),style=MaterialTheme.typography.titleMedium)
                    }
                    Text(s.count.toString()+" / "+s.goal,style=MaterialTheme.typography.headlineLarge,color=MaterialTheme.colorScheme.primary)
                    LinearProgressIndicator(progress={(s.count.toFloat()/s.goal).coerceIn(0f,1f)},modifier=Modifier.fillMaxWidth())
                    Text("Previously detected today: "+s.legacy+" · Manually logged: "+s.manual,style=MaterialTheme.typography.bodySmall)
                    if(s.lastDetectedDate.isNotEmpty())Text("Last automatic record: "+s.lastDetectedCount+" on "+s.lastDetectedDate,style=MaterialTheme.typography.bodySmall)
                    Text(if(s.count>=s.goal)"Goal reached — native app is not blocked" else (s.goal-s.count).toString()+" remaining to your goal",style=MaterialTheme.typography.bodySmall)
                    Text("Total app time: "+UsageGoals.display(usage?.get(s.key)),style=MaterialTheme.typography.bodySmall)
                    Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){
                        StudioButton(onClick={message=if(store.add(s.key,1))("Logged one "+(if(s.key=="ig")"Reel" else "Short")) else "Unable to save."},modifier=Modifier.weight(1f)){Text("+1 watched")}
                        StudioSecondary(onClick={message=if(store.add(s.key,5))"Logged five videos." else "Unable to save."},modifier=Modifier.weight(1f)){Text("+5 watched")}
                    }
                    OutlinedTextField(draft,{draft=it.filter(Char::isDigit).take(7)},label={Text("Videos to add")},singleLine=true,keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Number),modifier=Modifier.fillMaxWidth())
                    StudioSecondary(onClick={val n=draft.toIntOrNull();if(n==null||n !in 1..1000000)message="Enter a positive number." else if(store.add(s.key,n)){draft="";message="Logged "+n+" videos."}else message="Unable to save."},modifier=Modifier.fillMaxWidth()){Text("Add manual count")}
                    StudioSecondary(onClick={correction=s.manual.toString();correct=true},modifier=Modifier.fillMaxWidth()){Text("Correct manual entries")}
                    if(correct)AlertDialog(onDismissRequest={correct=false},title={Text("Correct manually logged videos")},text={OutlinedTextField(correction,{correction=it.filter(Char::isDigit).take(7)},label={Text("Manual count only")},keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Number))},confirmButton={TextButton(onClick={val n=correction.toIntOrNull();if(n!=null&&n in 0..1000000&&store.setManual(s.key,n)){correct=false;message="Manual count corrected."}else message="Unable to save manual count."}){Text("Save")}},dismissButton={TextButton(onClick={correct=false}){Text("Cancel")}})
                    OutlinedTextField(goal,{goal=it.filter(Char::isDigit).take(5)},label={Text("Daily count goal")},singleLine=true,keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Number),modifier=Modifier.fillMaxWidth())
                    StudioSecondary(onClick={val n=goal.toIntOrNull();message=if(n!=null&&n in 1..10000&&store.setGoal(s.key,n))"Goal saved." else "Enter a goal from 1 to 10000."},modifier=Modifier.fillMaxWidth()){Text("Save count goal")}
                }
            }
        }
        Text("Counts reset at midnight. Previous automatic records are kept separately. Manually log only videos watched after the last recorded count. Count goals are informational; use Android Digital Wellbeing for actual whole-app time limits.",style=MaterialTheme.typography.bodySmall)
        StudioSecondary(onClick={if(!UsageGoals.openWellbeing(context))message="Open Android Settings manually."},modifier=Modifier.fillMaxWidth()){Text("Configure Android app timers")}
        if(message.isNotBlank())Text(message,style=MaterialTheme.typography.bodyMedium)
    }
}
