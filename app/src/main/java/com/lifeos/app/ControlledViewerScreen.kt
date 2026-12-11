package com.lifeos.app

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.webkit.WebView
import android.webkit.WebViewClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceError
import android.webkit.WebSettings
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlinx.coroutines.delay
import java.time.LocalDate

@Composable internal fun ControlledViewerScreen(){
    val context=LocalContext.current
    val store=remember{ViewerStore(context.getSharedPreferences("controlled_viewer",Context.MODE_PRIVATE))}
    var source by remember{mutableStateOf(VideoSource.YOUTUBE)}
    var revision by remember{mutableIntStateOf(0)}
    var day by remember{mutableStateOf(LocalDate.now().toString())}
    var selected by remember{mutableStateOf<ViewerItem?>(null)}
    var link by remember{mutableStateOf("")}
    var message by remember{mutableStateOf("")}
    val quota=remember(source,revision,day){store.quota(source)}
    val queue=remember(source,revision){store.queue(source)}
    var limitDraft by remember(source){mutableStateOf(store.quota(source).limit.toString())}
    LaunchedEffect(Unit){while(true){delay(1000);val now=LocalDate.now().toString();if(now!=day){selected=null;day=now;revision++}}}
    fun selectSource(s:VideoSource){if(source!=s){selected=null;source=s;link="";message="";revision++}}
    fun open(item:ViewerItem){
        if(item==selected)return
        if(store.admit(source)){selected=item;revision++;message=""}
        else{message="Daily limit reached or the count could not be saved. No new item opened.";revision++}
    }
    fun next(){
        val index=queue.indexOf(selected)
        val item=queue.getOrNull(index+1)
        if(item==null)message="End of your saved queue. Add another public video link."
        else open(item)
    }
    Column(Modifier.fillMaxWidth(),verticalArrangement=Arrangement.spacedBy(12.dp)){
        StudioHero{
            Text("Video viewer",style=MaterialTheme.typography.headlineSmall)
            Text("Controlled queue · no accessibility",style=MaterialTheme.typography.bodySmall)
            Text("Add public Reel or Shorts links. Count items opened in LifeOS, not verified plays or swipes in other apps.",style=MaterialTheme.typography.bodySmall)
        }
        Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){
            StudioChip(source==VideoSource.YOUTUBE,{selectSource(VideoSource.YOUTUBE)},{Text("Shorts")},Modifier.weight(1f))
            StudioChip(source==VideoSource.INSTAGRAM,{selectSource(VideoSource.INSTAGRAM)},{Text("Reels")},Modifier.weight(1f))
        }
        StudioCard(Modifier.fillMaxWidth()){
            Column(Modifier.padding(14.dp),verticalArrangement=Arrangement.spacedBy(8.dp)){
                Row(verticalAlignment=Alignment.CenterVertically){
                    Text(source.label,Modifier.weight(1f),style=MaterialTheme.typography.titleMedium)
                    Text(quota.count.toString()+" / "+quota.limit,style=MaterialTheme.typography.headlineSmall,color=MaterialTheme.colorScheme.primary)
                }
                LinearProgressIndicator(progress={(quota.count.toFloat()/quota.limit).coerceIn(0f,1f)},modifier=Modifier.fillMaxWidth())
                Text(if(quota.blocked)"Daily limit reached. No new queue items until midnight." else "Opened items today · "+(quota.limit-quota.count)+" remaining",style=MaterialTheme.typography.bodySmall)
                if(selected!=null){
                    StudioSecondary(onClick={selected=null;message=""},modifier=Modifier.fillMaxWidth()){Text("Close video")}
                }
            }
        }
        val item=selected
        if(item!=null){
            // This control strip is outside the player; no overlay or intercepted player gestures.
            StudioCard(Modifier.fillMaxWidth().pointerInput(item,quota.blocked,queue){
                var drag=0f
                detectVerticalDragGestures(onDragStart={drag=0f},onDragEnd={if(drag < -60.dp.toPx()&&!quota.blocked)next()}){_,amount->drag+=amount}
            }){
                Column(Modifier.fillMaxWidth().padding(12.dp),horizontalAlignment=Alignment.CenterHorizontally){
                    Text("Swipe up here for the next saved item",style=MaterialTheme.typography.bodySmall)
                    Text("↑",style=MaterialTheme.typography.titleLarge)
                }
            }
            key(item){EmbeddedVideo(item)}
            StudioButton(onClick={next()},enabled=!quota.blocked&&queue.indexOf(item)<queue.lastIndex,modifier=Modifier.fillMaxWidth()){Text("Next video")}
        }else{
            if(quota.blocked)StudioCard(Modifier.fillMaxWidth()){Column(Modifier.padding(20.dp)){Text("Limit reached",style=MaterialTheme.typography.headlineSmall);Text("Come back after midnight. Native apps are not controlled by this viewer.")}}
            else StudioButton(onClick={next()},enabled=queue.isNotEmpty(),modifier=Modifier.fillMaxWidth()){Text("Open first video")}
        }
        OutlinedTextField(link,{link=it.take(12000)},label={Text("Paste public video links (one per line)")},modifier=Modifier.fillMaxWidth(),minLines=2,maxLines=4)
        StudioSecondary(onClick={
            val parsed=link.lines().filter{it.isNotBlank()}.map{ViewerItem.parse(it)}
            if(parsed.isEmpty()||parsed.any{it==null||it.source!=source})message="Use only HTTPS "+source.label+" links for the selected source."
            else if(store.add(source,parsed.filterNotNull())){link="";revision++;message="Saved to your local queue."}
            else message="Could not save the queue."
        },modifier=Modifier.fillMaxWidth()){Text("Add links to queue")}
        StudioSection("Saved queue ("+queue.size+")")
        if(queue.isEmpty())Text("No saved videos. Paste links from public posts that permit embedding.",style=MaterialTheme.typography.bodySmall)
        queue.take(30).forEachIndexed{i,v->
            StudioCard(Modifier.fillMaxWidth()){
                Column(Modifier.padding(12.dp),verticalArrangement=Arrangement.spacedBy(5.dp)){
                    Text((i+1).toString()+". "+v.url,style=MaterialTheme.typography.bodySmall)
                    Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){
                        StudioSecondary(onClick={open(v)},enabled=!quota.blocked&&v!=selected,modifier=Modifier.weight(1f)){Text("Open")}
                        StudioSecondary(onClick={if(store.remove(source,v)){if(selected==v)selected=null;revision++}else message="Unable to remove link."},modifier=Modifier.weight(1f)){Text("Remove")}
                    }
                }
            }
        }
        if(queue.size>30)Text("First 30 entries shown. Next video can continue through the full queue.",style=MaterialTheme.typography.bodySmall)
        OutlinedTextField(limitDraft,{limitDraft=it.filter(Char::isDigit).take(5)},label={Text("Daily opened-item limit")},singleLine=true,keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Number),modifier=Modifier.fillMaxWidth())
        StudioSecondary(onClick={
            val n=limitDraft.toIntOrNull()
            if(n==null||n !in 1..10000)message="Enter 1 to 10000."
            else if(store.saveLimit(source,n)){revision++;message="Limit saved. An exhausted quota cannot be raised until tomorrow."}
            else message="Unable to save limit."
        },modifier=Modifier.fillMaxWidth()){Text("Save video limit")}
        Text("This viewer starts a separate daily count. Old native-app swipe counts are retained as historical data and not combined. Embedding depends on the content owner and platform. An opened item uses one slot even if the provider cannot play it. No credentials are collected. Links in the provider player may open an external app or browser; those sessions are not tracked. Use Android Digital Wellbeing to limit native apps.",style=MaterialTheme.typography.bodySmall)
        if(message.isNotBlank())Text(message,style=MaterialTheme.typography.bodyMedium)
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable private fun EmbeddedVideo(item:ViewerItem){
    val context=LocalContext.current
    val lifecycle=LocalLifecycleOwner.current.lifecycle
    var problem by remember(item){mutableStateOf("")}
    val web=remember(item,context){
        WebView(context).apply{
            settings.javaScriptEnabled=true
            settings.domStorageEnabled=true
            settings.allowFileAccess=false
            settings.allowContentAccess=false
            settings.mixedContentMode=WebSettings.MIXED_CONTENT_NEVER_ALLOW
            settings.mediaPlaybackRequiresUserGesture=true
            settings.javaScriptCanOpenWindowsAutomatically=false
            settings.setSupportMultipleWindows(false)
            // No JS bridge, injected scripts, credentials, network interception or custom SSL handling.
            webViewClient=object:WebViewClient(){
                override fun shouldOverrideUrlLoading(view:WebView,request:WebResourceRequest):Boolean{
                    if(!request.isForMainFrame)return false
                    val u=request.url
                    val same=u.scheme=="https"&&u.host==Uri.parse(item.embed).host&&u.path==Uri.parse(item.embed).path
                    if(same)return false
                    if(request.hasGesture()&&u.scheme=="https"){
                        runCatching{context.startActivity(Intent(Intent.ACTION_VIEW,u))}.onFailure{problem="Unable to open provider link."}
                    }else problem="Provider navigation stopped. Only the selected public embed is loaded here."
                    return true
                }
                override fun onReceivedError(view:WebView,request:WebResourceRequest,error:WebResourceError){
                    if(request.isForMainFrame)problem="The provider could not load this embed. Try another public link."
                }
            }
            loadUrl(item.embed,mapOf("Referer" to ("https://"+context.packageName)))
        }
    }
    DisposableEffect(lifecycle,web){
        val observer=LifecycleEventObserver{_,event->
            when(event){
                Lifecycle.Event.ON_PAUSE->web.onPause()
                Lifecycle.Event.ON_RESUME->web.onResume()
                else->Unit
            }
        }
        lifecycle.addObserver(observer)
        onDispose{lifecycle.removeObserver(observer);web.stopLoading();web.onPause();web.destroy()}
    }
    Column(verticalArrangement=Arrangement.spacedBy(6.dp)){
        Text("Official "+item.source.label+" embed",style=MaterialTheme.typography.labelLarge)
        AndroidView(factory={web},modifier=Modifier.fillMaxWidth().height(400.dp))
        if(problem.isNotBlank())Text(problem,color=MaterialTheme.colorScheme.error,style=MaterialTheme.typography.bodySmall)
        Text("If the player is blank, unavailable or requests sign-in, close this video and choose another public link.",style=MaterialTheme.typography.bodySmall)
    }
}
