package com.lifeos.app

import android.Manifest
import android.app.AppOpsManager
import android.app.NotificationManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Process
import android.provider.Settings
import android.view.accessibility.AccessibilityManager
import android.accessibilityservice.AccessibilityServiceInfo
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import kotlinx.coroutines.delay
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner

internal object LifePermissions {
    fun payment(context:Context):Boolean=runCatching {
        context.getSystemService(NotificationManager::class.java)
            .isNotificationListenerAccessGranted(ComponentName(context,PaymentListener::class.java))
    }.getOrDefault(false)
    fun reels(context:Context):Boolean=runCatching {
        val target=ComponentName(context,ReelService::class.java)
        context.getSystemService(AccessibilityManager::class.java)
            .getEnabledAccessibilityServiceList(AccessibilityServiceInfo.FEEDBACK_ALL_MASK).any{
                val service=it.resolveInfo.serviceInfo
                ComponentName(service.packageName,service.name)==target
            }
    }.getOrDefault(false)
    fun usage(context:Context):Boolean=runCatching{
        context.getSystemService(AppOpsManager::class.java)
            .unsafeCheckOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS,Process.myUid(),context.packageName)==AppOpsManager.MODE_ALLOWED
    }.getOrDefault(false)
    fun notifications(context:Context):Boolean=runCatching{
        context.getSystemService(NotificationManager::class.java).areNotificationsEnabled()
            && (Build.VERSION.SDK_INT<33 || context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)==PackageManager.PERMISSION_GRANTED)
    }.getOrDefault(false)
}

@Composable internal fun PermissionSetup(onFinish:()->Unit){
    val context=LocalContext.current
    val lifecycle=LocalLifecycleOwner.current.lifecycle
    val paymentPrefs=remember{context.getSharedPreferences("payment_detection",Context.MODE_PRIVATE)}
    val reelPrefs=remember{context.getSharedPreferences(ReelLocal.PREFS,Context.MODE_PRIVATE)}
    var payment by remember{mutableStateOf(LifePermissions.payment(context))}
    var reels by remember{mutableStateOf(LifePermissions.reels(context))}
    var usage by remember{mutableStateOf(LifePermissions.usage(context))}
    var notifications by remember{mutableStateOf(LifePermissions.notifications(context))}
    var paymentOn by remember{mutableStateOf(paymentPrefs.getBoolean("enabled",false))}
    var reelsOn by remember{mutableStateOf(reelPrefs.getBoolean("enabled",false))}
    var paymentCompatible by rememberSaveable{mutableStateOf(reelPrefs.getBoolean("payment_compatible",false))}
    var confirmCompatible by remember{mutableStateOf(false)}
    var pending by rememberSaveable{mutableStateOf("")}
    var requestedNotifications by rememberSaveable{mutableStateOf(false)}
    var error by remember{mutableStateOf("")}
    fun refresh(){
        payment=LifePermissions.payment(context);reels=LifePermissions.reels(context)
        usage=LifePermissions.usage(context);notifications=LifePermissions.notifications(context)
        // Enable the optional feature only after the user requests it AND the OS grants access.
        if(pending=="payment"&&payment){paymentPrefs.edit().putBoolean("enabled",true).apply()}
        if(pending=="reels"&&reels){paymentCompatible=false;reelPrefs.edit().putBoolean("enabled",true).putBoolean("payment_compatible",false).apply()}
        paymentOn=paymentPrefs.getBoolean("enabled",false)
        reelsOn=reelPrefs.getBoolean("enabled",false)
        if((pending=="payment"&&payment)||(pending=="reels"&&reels)||pending=="usage")pending=""
    }
    DisposableEffect(lifecycle){
        val observer=LifecycleEventObserver{_,event->if(event==Lifecycle.Event.ON_RESUME)refresh()}
        lifecycle.addObserver(observer)
        onDispose{lifecycle.removeObserver(observer)}
    }
    LaunchedEffect(Unit){while(true){refresh();delay(1000)}}
    val requestNotifications=rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()){refresh()}
    fun open(action:String,key:String){
        pending=key;error=""
        try{context.startActivity(Intent(action))}catch(_:Exception){pending="";error="Open Android Settings to grant this access manually."}
    }
    val ready=listOf(payment&&paymentOn,(reels&&reelsOn)||(paymentCompatible&&!reels),usage,notifications)
    val allReady=ready.all{it}
    if(confirmCompatible)AlertDialog(onDismissRequest={confirmCompatible=false},title={Text("Use LifeOS without short-video accessibility?")},
        text={Text("Choose this mode if you need to keep accessibility off for payment compatibility. Reels and Shorts counting and blocking will be unavailable. Payment detection continues through notification access. You can explicitly enable the guard later in Focus settings.")},
        confirmButton={TextButton(onClick={
            confirmCompatible=false;paymentCompatible=true;pending=""
            reelPrefs.edit().putBoolean("enabled",false).putBoolean("payment_compatible",true).apply()
            if(LifePermissions.reels(context)&&!ReelService.disableByOwner())open(Settings.ACTION_ACCESSIBILITY_SETTINGS,"")
            refresh()
        }){Text("Use without guard")}},dismissButton={TextButton(onClick={confirmCompatible=false}){Text("Cancel")}})
    Column(Modifier.fillMaxSize().padding(horizontal=20.dp)){
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(vertical=16.dp),verticalArrangement=Arrangement.spacedBy(12.dp)){
        Icon(painterResource(R.drawable.orbit_mark),contentDescription=null,modifier=Modifier.size(54.dp),tint=MaterialTheme.colorScheme.primary)
        Text("Set up LifeOS",style=MaterialTheme.typography.headlineMedium)
        Text("Complete the access checks below. For payment compatibility you may explicitly choose to use LifeOS without the short-video guard. Android asks you to personally approve permissions.",style=MaterialTheme.typography.bodyMedium)
        PermissionCard("Payment detection","Notification access is needed to capture supported payment-app alerts. SMS and unknown senders are ignored. Alerts require your approval before recording.",payment&&paymentOn,if(payment)"Enable detection" else "Allow notification access"){
            if(payment){paymentPrefs.edit().putBoolean("enabled",true).apply();refresh()}
            else open(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS,"payment")
        }
        PermissionCard("Reels & Shorts guard","Accessibility access identifies supported short-video viewers and displays your daily counter and limit. LifeOS does not store messages or video contents.",reels&&reelsOn,if(reels)"Enable guard" else "Allow accessibility"){
            paymentCompatible=false
            reelPrefs.edit().putBoolean("payment_compatible",false).apply()
            if(reels){reelPrefs.edit().putBoolean("enabled",true).apply();refresh()}
            else open(Settings.ACTION_ACCESSIBILITY_SETTINGS,"reels")
        }
        if(paymentCompatible&&!reels)Text("Payment-compatible mode: short-video guard off.",style=MaterialTheme.typography.bodySmall)
        else OutlinedButton(onClick={confirmCompatible=true}){Text("Use without short-video guard")}
        PermissionCard("Screen-time analytics","Usage access lets LifeOS calculate time spent in supported social apps.",usage,"Allow usage access"){open(Settings.ACTION_USAGE_ACCESS_SETTINGS,"usage")}
        PermissionCard("Task & bill reminders","Notification permission allows LifeOS to deliver private reminders. Reminder scheduling is configured separately in Settings.",notifications,"Allow reminders"){
            if(Build.VERSION.SDK_INT>=33&&context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)!=PackageManager.PERMISSION_GRANTED&&!requestedNotifications){requestedNotifications=true;requestNotifications.launch(Manifest.permission.POST_NOTIFICATIONS)}
            else{
                try{context.startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE,context.packageName))}catch(_:Exception){error="Open app notification settings manually."}
            }
        }
        if(error.isNotBlank())Text(error,color=MaterialTheme.colorScheme.error)
        Text("No contacts, location, camera, microphone or bank credentials are required. Special access cannot be silently granted.",style=MaterialTheme.typography.bodySmall)
        }
        HorizontalDivider()
        Column(Modifier.fillMaxWidth().padding(vertical=12.dp),verticalArrangement=Arrangement.spacedBy(8.dp)){
            Text(ready.count{it}.toString()+" / 4 access checks ready",style=MaterialTheme.typography.labelLarge)
            LinearProgressIndicator(progress={ready.count{it}/4f},modifier=Modifier.fillMaxWidth())
            Button(enabled=allReady,onClick={refresh();if(LifePermissions.payment(context)&&paymentPrefs.getBoolean("enabled",false)&&((LifePermissions.reels(context)&&reelPrefs.getBoolean("enabled",false))||(paymentCompatible&&!LifePermissions.reels(context)))&&LifePermissions.usage(context)&&LifePermissions.notifications(context))onFinish()},modifier=Modifier.fillMaxWidth()){Text("Continue to LifeOS")}
            if(!allReady)Text("Complete all access checks or choose payment-compatible mode for the short-video guard.",style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable private fun PermissionCard(title:String,description:String,ready:Boolean,action:String,onClick:()->Unit){
    Card(Modifier.fillMaxWidth(),colors=CardDefaults.cardColors(containerColor=MaterialTheme.colorScheme.surfaceContainer)){
        Column(Modifier.padding(16.dp),verticalArrangement=Arrangement.spacedBy(8.dp)){
            Row(verticalAlignment=Alignment.CenterVertically){
                Text(title,Modifier.weight(1f),style=MaterialTheme.typography.titleMedium)
                Text(if(ready)"Ready" else "Not enabled",color=if(ready)MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,style=MaterialTheme.typography.labelSmall)
            }
            Text(description,style=MaterialTheme.typography.bodySmall)
            if(!ready)OutlinedButton(onClick=onClick){Text(action)}
        }
    }
}
