package com.lifeos.app

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import kotlinx.coroutines.*

@Composable internal fun CloudFriendsScreen(){
    val context=LocalContext.current
    val app=remember{FirebaseApp.getApps(context).firstOrNull{it.name==FirebaseApp.DEFAULT_APP_NAME}}
    val auth=remember(app){app?.let{FirebaseAuth.getInstance(it)}}
    var uid by remember(auth){mutableStateOf(auth?.currentUser?.uid)}
    DisposableEffect(auth){
        val listener=FirebaseAuth.AuthStateListener{uid=it.currentUser?.uid}
        auth?.addAuthStateListener(listener)
        onDispose{auth?.removeAuthStateListener(listener)}
    }
    val current=uid
    if(app==null||current==null){
        Text("Shared tasks",style=MaterialTheme.typography.headlineSmall)
        Text("Connect your Google account in Settings to use online collaboration. Private tasks and company drafts remain available offline.")
        return
    }
    key(current){CloudFriendsContent(remember(current){CloudCollab(app,current)},current)}
}

@Composable private fun CloudFriendsContent(repo:CloudCollab,uid:String){
    var profile by remember{mutableStateOf("")}
    var savedProfile by remember{mutableStateOf<String?>(null)}
    var connections by remember{mutableStateOf<List<CloudConnection>>(emptyList())}
    var selected by remember{mutableStateOf<String?>(null)}
    var tasks by remember{mutableStateOf<List<CloudTask>>(emptyList())}
    var invite by remember{mutableStateOf("")};var title by remember{mutableStateOf("")};var notes by remember{mutableStateOf("")};var due by remember{mutableStateOf("")}
    var busy by remember{mutableStateOf(false)};var error by remember{mutableStateOf("")}
    val clipboard=LocalClipboardManager.current
    val scope=rememberCoroutineScope()
    suspend fun reload(){
        try{
            savedProfile=repo.myName();profile=savedProfile.orEmpty()
            connections=repo.connections()
            val c=connections.firstOrNull{it.id==selected&&it.status=="ACCEPTED"}
            tasks=if(c!=null)repo.tasks(c)else emptyList()
            if(c==null)selected=null
        }catch(e:Exception){connections=emptyList();tasks=emptyList();selected=null;throw e}
    }
    fun submit(block:suspend()->Unit){
        if(busy)return;busy=true;error=""
        scope.launch{try{block()}catch(e:CancellationException){throw e}catch(_:Exception){tasks=emptyList();error="Online operation unavailable. Check sign-in, connection, access and deployed rules, then refresh."}finally{busy=false}}
    }
    LaunchedEffect(uid){busy=true;try{reload()}catch(e:CancellationException){throw e}catch(_:Exception){error="Cloud collaboration is unavailable. Verify configuration and deployed rules."}finally{busy=false}}
    val c=connections.firstOrNull{it.id==selected&&it.status=="ACCEPTED"}
    Column(verticalArrangement=Arrangement.spacedBy(10.dp)){
        Text("Friends & shared tasks",style=MaterialTheme.typography.headlineSmall)
        Text("Online only. Share tasks explicitly with accepted connections. Personal finance and local private tasks are not uploaded.",style=MaterialTheme.typography.bodySmall)
        OutlinedButton(enabled=!busy,onClick={submit{reload()}}){Text("Refresh online")}
        OutlinedTextField(profile,{profile=it},label={Text("Nickname visible to signed-in users with your code")},modifier=Modifier.fillMaxWidth(),enabled=!busy)
        Button(enabled=!busy&&profile.isNotBlank(),onClick={submit{repo.saveProfile(profile);reload()}}){Text("Save profile")}
        Text("Your invitation code")
        TextButton(onClick={clipboard.setText(AnnotatedString(uid))}){Text("Copy my code")}
        OutlinedTextField(invite,{invite=it},label={Text("Friend's code")},modifier=Modifier.fillMaxWidth(),singleLine=true,enabled=!busy)
        Button(enabled=!busy&&savedProfile!=null&&invite.isNotBlank(),onClick={submit{repo.invite(invite.trim());invite="";reload()}}){Text("Send request")}
        Text("Connections",style=MaterialTheme.typography.titleLarge)
        connections.forEach{x->Card(Modifier.fillMaxWidth()){Column(Modifier.padding(12.dp)){
            Text(x.other(uid),style=MaterialTheme.typography.bodySmall)
            Text(x.status)
            if(x.status=="PENDING"){
                Row{
                    if(x.recipient==uid){TextButton(enabled=!busy,onClick={submit{repo.respond(x,"ACCEPTED");reload()}}){Text("Accept")};TextButton(enabled=!busy,onClick={submit{repo.respond(x,"DECLINED");reload()}}){Text("Decline")}}
                    else TextButton(enabled=!busy,onClick={submit{repo.respond(x,"CANCELLED");reload()}}){Text("Cancel")}
                }
            }else if(x.status=="ACCEPTED"){
                Row{
                    TextButton(enabled=!busy,onClick={submit{selected=x.id;tasks=emptyList();tasks=repo.tasks(x)}}){Text("Open shared tasks")}
                    TextButton(enabled=!busy,onClick={submit{repo.respond(x,"REVOKED");reload()}}){Text("Remove connection")}
                }
            }
        }}}
        c?.let{active->
            HorizontalDivider()
            Text("Assign a task",style=MaterialTheme.typography.titleLarge)
            OutlinedTextField(title,{title=it},label={Text("Task title")},modifier=Modifier.fillMaxWidth(),enabled=!busy)
            OutlinedTextField(notes,{notes=it},label={Text("Shared notes")},modifier=Modifier.fillMaxWidth(),enabled=!busy)
            OutlinedTextField(due,{due=it},label={Text("Due date YYYY-MM-DD (optional)")},modifier=Modifier.fillMaxWidth(),enabled=!busy)
            Button(enabled=!busy&&title.isNotBlank(),onClick={submit{repo.assign(active,title,notes,due.trim().takeIf{it.isNotEmpty()});title="";notes="";due="";tasks=repo.tasks(active)}}){Text("Send assignment")}
            Text("Tasks for this connection",style=MaterialTheme.typography.titleMedium)
            tasks.forEach{t->Card(Modifier.fillMaxWidth()){Column(Modifier.padding(12.dp)){
                Text(t.title,style=MaterialTheme.typography.titleMedium);Text(t.state+" · "+(if(t.owner==uid)"Assigned by you" else "Assigned to you"))
                if(t.notes.isNotBlank())Text(t.notes)
                if(t.due!=null)Text("Due: "+t.due)
                if(t.signedOffBy!=null)Text("Assignee sign-off recorded",style=MaterialTheme.typography.bodySmall)
                val actions=if(t.assignee==uid)when(t.state){"ASSIGNED"->listOf("Accept" to "ACCEPTED","Decline" to "DECLINED");"ACCEPTED"->listOf("Start" to "IN_PROGRESS");"IN_PROGRESS"->listOf("Submit & sign off" to "SUBMITTED");else->emptyList()}
                else when(t.state){"SUBMITTED"->listOf("Approve" to "COMPLETED","Request changes" to "IN_PROGRESS");"ASSIGNED","ACCEPTED","IN_PROGRESS"->listOf("Cancel" to "CANCELLED");else->emptyList()}
                actions.forEach{(label,state)->TextButton(enabled=!busy,onClick={submit{repo.transition(active,t,state);tasks=repo.tasks(active)}}){Text(label)}}
            }}}
        }
        if(busy)LinearProgressIndicator(Modifier.fillMaxWidth())
        if(error.isNotBlank())Text(error,color=MaterialTheme.colorScheme.error)
        Text("No automatic offline replay yet. Connection and task changes require internet. Sign-off is an authenticated app acknowledgment, not a certified signature.",style=MaterialTheme.typography.bodySmall)
    }
}
