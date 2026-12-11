package com.lifeos.app
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.lifeos.core.BackupCipher
import kotlinx.coroutines.*
import java.io.ByteArrayOutputStream

@Composable internal fun BackupScreen(backup:VaultBackup){
    val context=LocalContext.current
    var password by remember{mutableStateOf("")}
    var confirmation by remember{mutableStateOf("")}
    var busy by remember{mutableStateOf(false)}
    var message by remember{mutableStateOf("")}
    var restoreConfirm by remember{mutableStateOf(false)}
    val scope=rememberCoroutineScope()
    fun process(uri:Uri,restore:Boolean){
        if(busy)return
        if(password.length !in 12..256){message="Enter your recovery password again.";return}
        val secret=password.toCharArray()
        password="";confirmation="";message="";busy=true
        scope.launch{
            try{
                withContext(Dispatchers.IO){
                    if(restore){
                        val bytes=context.contentResolver.openInputStream(uri)?.use{input->
                            val out=ByteArrayOutputStream();val buffer=ByteArray(8192);var count=0
                            while(true){val n=input.read(buffer);if(n<0)break;count+=n;require(count<=BackupCipher.MAX_FILE);out.write(buffer,0,n)}
                            out.toByteArray()
                        }?:error("Cannot read backup")
                        try{backup.restore(bytes,secret)}finally{bytes.fill(0)}
                    }else{
                        val bytes=backup.export(secret)
                        try{context.contentResolver.openOutputStream(uri,"wt")?.use{it.write(bytes)}?:error("Cannot write backup")}finally{bytes.fill(0)}
                    }
                }
                message=if(restore)"Backup restored into the empty vault." else "Encrypted backup written. If you selected Google Drive, its provider handles cloud upload."
            }catch(e:CancellationException){throw e}catch(_:Exception){
                message=if(restore)"Restore failed. Check the password, file version and that this vault is empty. Existing records were not replaced." else "Backup failed. Check available storage and the selected destination."
            }finally{secret.fill(' ');busy=false}
        }
    }
    val create=rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")){uri->if(uri!=null)process(uri,false)}
    val open=rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()){uri->if(uri!=null)process(uri,true)}
    if(restoreConfirm)AlertDialog(onDismissRequest={restoreConfirm=false},title={Text("Restore encrypted vault?")},text={Text("Restore only accepts an empty local vault and a backup from the same database schema. It does not overwrite existing records. Use the recovery password from export.")},confirmButton={TextButton(onClick={restoreConfirm=false;open.launch(arrayOf("application/octet-stream","*/*"))}){Text("Choose backup")}},dismissButton={TextButton(onClick={restoreConfirm=false}){Text("Cancel")}})
    Column(verticalArrangement=Arrangement.spacedBy(8.dp)){
        Text("Encrypted backup & recovery",style=MaterialTheme.typography.titleLarge)
        Text("Save a password-encrypted snapshot to local storage or a document provider such as Google Drive. Keep the recovery password separately; LifeOS cannot recover it.",style=MaterialTheme.typography.bodySmall)
        OutlinedTextField(password,{password=it},label={Text("Recovery password (12+ characters)")},visualTransformation=PasswordVisualTransformation(),singleLine=true,enabled=!busy,modifier=Modifier.fillMaxWidth())
        OutlinedTextField(confirmation,{confirmation=it},label={Text("Confirm password for export")},visualTransformation=PasswordVisualTransformation(),singleLine=true,enabled=!busy,modifier=Modifier.fillMaxWidth())
        StudioButton(enabled=!busy&&password.length in 12..256&&password==confirmation,onClick={create.launch("LifeOS-vault.lifeos")}){Text("Export encrypted backup")}
        StudioSecondary(enabled=!busy&&password.length in 12..256,onClick={restoreConfirm=true}){Text("Restore into empty vault")}
        Text("Includes local database records, not Android permissions, theme or scrolling preferences. No automatic cloud synchronization.",style=MaterialTheme.typography.bodySmall)
        if(busy)LinearProgressIndicator(Modifier.fillMaxWidth())
        if(message.isNotBlank())Text(message)
    }
}
