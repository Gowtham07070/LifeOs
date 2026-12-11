package com.lifeos.app
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import kotlinx.coroutines.*

@Composable internal fun CloudVaultScreen(){
    val context=LocalContext.current
    val vault=remember{CloudVault(context.applicationContext)}
    val auth=remember{FirebaseApp.getApps(context).firstOrNull{it.name==FirebaseApp.DEFAULT_APP_NAME}?.let{FirebaseAuth.getInstance(it)}}
    var uid by remember{mutableStateOf(auth?.currentUser?.uid)}
    DisposableEffect(auth){val listener=FirebaseAuth.AuthStateListener{uid=it.currentUser?.uid};auth?.addAuthStateListener(listener);onDispose{auth?.removeAuthStateListener(listener)}}
    var password by remember{mutableStateOf("")};var confirmation by remember{mutableStateOf("")}
    var status by remember{mutableStateOf(vault.status)};var enabled by remember{mutableStateOf(vault.enabled)}
    var busy by remember{mutableStateOf(false)};var message by remember{mutableStateOf("")};var confirm by remember{mutableStateOf(false)}
    val scope=rememberCoroutineScope()
    LaunchedEffect(Unit){while(true){status=vault.status;enabled=vault.enabled;delay(1500)}}
    val current=uid
    Column(verticalArrangement=Arrangement.spacedBy(8.dp)){
        Text("Automatic encrypted cloud sync",style=MaterialTheme.typography.titleLarge)
        Text("Opt in to encrypted snapshots under your Google account about every 12 hours. Changes upload or download if only one device changed since the last sync. If both changed, sync stops without overwriting either. Restore an empty vault before enabling another device. No record-level merge.",style=MaterialTheme.typography.bodySmall)
        Text(status)
        if(current==null)Text("Sign in with Google first.")
        else if(vault.owner!=null&&vault.owner!=current)Text("This device vault is bound to a different account. No uploads are allowed.")
        else{
            OutlinedTextField(password,{password=it},label={Text("Recovery password (12+ characters)")},visualTransformation=PasswordVisualTransformation(),enabled=!busy,modifier=Modifier.fillMaxWidth())
            OutlinedTextField(confirmation,{confirmation=it},label={Text("Confirm for automatic backup")},visualTransformation=PasswordVisualTransformation(),enabled=!busy,modifier=Modifier.fillMaxWidth())
            StudioButton(enabled=!busy&&password.length in 12..256&&password==confirmation,onClick={
                val secret=password.toCharArray();password="";confirmation="";busy=true
                scope.launch{try{withContext(Dispatchers.IO){vault.enable(current,secret)};message="Sync scheduled";enabled=true}catch(e:CancellationException){throw e}catch(_:Exception){message="Unable to enable backup. Check the original recovery password and account."}finally{secret.fill(' ');busy=false}}
            }){Text("Enable automatic sync")}
            if(enabled){StudioSecondary(onClick={vault.schedule();message="Backup requested"}){Text("Sync now")};TextButton(onClick={vault.disable();enabled=false}){Text("Pause automatic sync")}}
            StudioSecondary(enabled=!busy&&password.length in 12..256,onClick={confirm=true}){Text("Restore cloud snapshot into empty vault")}
        }
        if(message.isNotBlank())Text(message)
    }
    if(confirm&&current!=null)AlertDialog(onDismissRequest={confirm=false},title={Text("Restore your encrypted snapshot?")},text={Text("Existing local records will not be replaced. After restoration, enable sync using the same recovery password.")},confirmButton={TextButton(onClick={
        confirm=false;val secret=password.toCharArray();password="";confirmation="";busy=true
        scope.launch{try{vault.restore(current,secret);message="Snapshot restored"}catch(e:CancellationException){throw e}catch(_:Exception){message="Restore failed: check the empty vault, password, account and network."}finally{secret.fill(' ');busy=false}}
    }){Text("Restore")}},dismissButton={TextButton(onClick={confirm=false}){Text("Cancel")}})
}
