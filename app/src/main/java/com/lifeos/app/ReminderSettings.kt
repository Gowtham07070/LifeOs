package com.lifeos.app
import android.Manifest
import android.content.Context
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp

@Composable internal fun ReminderSettings(){
    val context=LocalContext.current
    val prefs=remember{context.getSharedPreferences(DailyReminder.PREFS,Context.MODE_PRIVATE)}
    var enabled by remember{mutableStateOf(prefs.getBoolean("enabled",false))}
    var hour by remember{mutableStateOf(prefs.getInt("hour",9).toString())}
    var error by remember{mutableStateOf("")}
    val request=rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()){granted->if(!granted)error="Notification permission not granted."}
    Column(verticalArrangement=Arrangement.spacedBy(8.dp)){
        Text("Daily reminders",style=MaterialTheme.typography.titleLarge)
        Text("A private generic reminder for due tasks, bills or unfinished habits. Android may delay delivery.",style=MaterialTheme.typography.bodySmall)
        Switch(checked=enabled,onCheckedChange={enabled=it;DailyReminder.schedule(context,it);if(it&&Build.VERSION.SDK_INT>=33)request.launch(Manifest.permission.POST_NOTIFICATIONS)})
        OutlinedTextField(hour,{hour=it},label={Text("Earliest hour (0–23)")},singleLine=true,modifier=Modifier.fillMaxWidth())
        StudioButton(onClick={val h=hour.toIntOrNull();if(h==null||h !in 0..23)error="Enter an hour from 0 to 23" else{prefs.edit().putInt("hour",h).apply();error="Saved"}}){Text("Save reminder time")}
        if(error.isNotBlank())Text(error)
    }
}
