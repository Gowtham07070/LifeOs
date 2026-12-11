package com.lifeos.app

import android.accessibilityservice.AccessibilityService
import android.content.SharedPreferences
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Rect
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import com.lifeos.core.ReelHeuristics
import com.lifeos.core.ShortVideoQuota
import com.lifeos.core.PagerSwipeTracker
import com.lifeos.core.FocusSchedule
import java.time.LocalDate
import java.time.LocalTime

internal object ReelLocal {
    const val PREFS="reel_limits"
    fun today()=LocalDate.now().toString()
    fun count(p:SharedPreferences,key:String)=ShortVideoQuota.count(p.getString(key+"_date",null),today(),p.getInt(key+"_count",0))
    fun requested(p:SharedPreferences,key:String)=p.getInt(key+"_limit",100).coerceIn(1,10000)
    fun limit(p:SharedPreferences,key:String)=ShortVideoQuota.limit(requested(p,key),if(p.getString(key+"_lock_date",null)==today())p.getInt(key+"_lock_limit",100) else null)
    fun hit(p:SharedPreferences,key:String){val l=limit(p,key);if(count(p,key)>=l)p.edit().putString(key+"_lock_date",today()).putInt(key+"_lock_limit",l).apply()}
    fun advance(p:SharedPreferences,key:String){val n=ShortVideoQuota.advance(count(p,key),limit(p,key));p.edit().putString(key+"_date",today()).putInt(key+"_count",n).apply();hit(p,key)}
    fun saveLimit(p:SharedPreferences,key:String,n:Int){hit(p,key);p.edit().putInt(key+"_limit",n.coerceIn(1,10000)).apply();hit(p,key)}
}

class ReelService:AccessibilityService(){
    private val prefs by lazy{getSharedPreferences(ReelLocal.PREFS,MODE_PRIVATE)}
    private val windows by lazy{getSystemService(WINDOW_SERVICE) as WindowManager}
    private val handler=Handler(Looper.getMainLooper())
    private var overlay:View?=null
    private var counter:TextView?=null
    private var overlayKey=""
    private var overlayText=""
    private var current=""
    private var currentDay=""
    private var lastElapsed=-1L
    private var lastIndex=-1
    private var lastMarker=""
    private var lastScan=-1L
    private val shortsTracker=PagerSwipeTracker()
    private var shortsLastVisible=-1L
    private data class PagerScroll(val time:Long,val from:Int,val to:Int,val dx:Int,val dy:Int,val height:Int)
    private fun youtubePager(node:AccessibilityNodeInfo):Boolean{
        val id=node.viewIdResourceName.orEmpty()
        val name=id.substringAfter(":id/","")
        // Actual YouTube Shorts reel_recycler may expose isScrollable=false.
        // Its exact ID and full-height bounds are more reliable than that flag.
        return id.startsWith(ShortVideoQuota.YOUTUBE+":id/") &&
            name in setOf("reel_recycler","reel_pager","reel_view_pager","shorts_pager","shorts_recycler","shorts_view_pager")
    }
    private fun pagerClass(value:CharSequence?)=value?.toString()?.let{it.contains("RecyclerView")||it.contains("ViewPager")}==true
    private fun youtubeScroll(event:AccessibilityEvent):PagerScroll?{
        // Ignore the duplicate ViewGroup/FrameLayout scroll notifications emitted for the same swipe.
        if(!pagerClass(event.className))return null
        val source=event.source
        if(source!=null&&youtubePager(source)){
            val bounds=Rect();source.getBoundsInScreen(bounds)
            if(bounds.height()>=resources.displayMetrics.heightPixels/2)
                return PagerScroll(event.eventTime,event.fromIndex,event.toIndex,event.scrollDeltaX,event.scrollDeltaY,bounds.height())
        }
        // Missing source IDs occur on some accessibility events. Accept only when
        // the active YouTube tree contains one large list and it is the Shorts pager.
        if(!source?.viewIdResourceName.isNullOrBlank())return null
        val root=rootInActiveWindow?:return null
        if(root.packageName?.toString()!=ShortVideoQuota.YOUTUBE)return null
        val queue=java.util.ArrayDeque<AccessibilityNodeInfo>();queue.add(root)
        var inspected=0;var largeLists=0;var height=0
        while(queue.isNotEmpty()&&inspected++<400){
            val node=queue.removeFirst()
            if(!node.isVisibleToUser)continue
            val bounds=Rect();node.getBoundsInScreen(bounds)
            if(pagerClass(node.className)&&bounds.height()>=resources.displayMetrics.heightPixels/2){
                largeLists++
                if(youtubePager(node))height=bounds.height()
            }
            for(i in 0 until minOf(node.childCount,50))node.getChild(i)?.let{queue.add(it)}
        }
        if(height<=0||largeLists!=1)return null
        return PagerScroll(event.eventTime,event.fromIndex,event.toIndex,event.scrollDeltaX,event.scrollDeltaY,height)
    }
    private val settleShorts=Runnable{
        if(shortsTracker.finish()&&current=="yt"){
            inspect(false,-1,"")
            if(current=="yt"){
                val clock=LocalTime.now()
                val scheduled=prefs.getBoolean("schedule",false)&&runCatching{FocusSchedule.active(clock.hour*60+clock.minute,prefs.getInt("start",540),prefs.getInt("end",1020))}.getOrDefault(false)
                if(!scheduled&&!ShortVideoQuota.blocked(ReelLocal.count(prefs,"yt"),ReelLocal.limit(prefs,"yt"))){
                    ReelLocal.advance(prefs,"yt")
                    inspect(false,-1,"")
                }
            }
        }
    }
    private val poll=object:Runnable{
        override fun run(){inspect(false,-1,"");handler.postDelayed(this,800L)}
    }
    private fun dp(v:Int)=(v*resources.displayMetrics.density+.5f).toInt()
    override fun onServiceConnected(){super.onServiceConnected();handler.removeCallbacks(poll);handler.post(poll)}
    private fun clearViewer(){current="";lastIndex=-1;lastMarker="";handler.removeCallbacks(settleShorts);shortsTracker.reset();hideBlock();hideCounter()}
    private fun scan(root:AccessibilityNodeInfo,pkg:String):Boolean {
        val queue=java.util.ArrayDeque<AccessibilityNodeInfo>();queue.add(root)
        var inspected=0
        while(queue.isNotEmpty()&&inspected++<400){
            val node=queue.removeFirst()
            if(node.isVisibleToUser){
                val id=node.viewIdResourceName
                if(id!=null&&ShortVideoQuota.viewer(pkg,listOf(id)))return true
                for(i in 0 until minOf(node.childCount,50))node.getChild(i)?.let{queue.add(it)}
            }
        }
        return false
    }
    private fun scrollMarker(event:AccessibilityEvent,pkg:String):String {
        var node=event.source
        repeat(8){
            val n=node?:return ""
            val id=n.viewIdResourceName
            if(id!=null&&ReelHeuristics.isSupportedMarker(pkg,listOf(id)))return id
            node=n.parent
        }
        return ""
    }
    override fun onAccessibilityEvent(event:AccessibilityEvent?){
        if(event==null)return
        val pkg=event.packageName?.toString().orEmpty()
        if(pkg==packageName)return
        val now=SystemClock.elapsedRealtime()
        if(event.eventType==AccessibilityEvent.TYPE_VIEW_SCROLLED&&pkg in ShortVideoQuota.packages){
            if(pkg==ShortVideoQuota.YOUTUBE){
                youtubeScroll(event)?.let{inspect(true,-1,"",it);return}
            }else{
                val marker=scrollMarker(event,pkg)
                if(marker.isNotEmpty()){inspect(true,event.toIndex,marker);return}
            }
        }
        if(event.eventType==AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED||now-lastScan>=500L)inspect(false,-1,"")
    }
    private fun inspect(scrolled:Boolean,index:Int,marker:String,pager:PagerScroll?=null){
        lastScan=SystemClock.elapsedRealtime()
        if(!prefs.getBoolean("enabled",false)){shortsTracker.reset();shortsLastVisible=-1L;clearViewer();return}
        val initial=rootInActiveWindow?:run{clearViewer();return}
        val root=if(initial.packageName?.toString()==packageName&&current.isNotEmpty())windows.firstOrNull{it.type==android.view.accessibility.AccessibilityWindowInfo.TYPE_APPLICATION&&it.isActive}?.root?:initial else initial
        val pkg=root.packageName?.toString().orEmpty()
        if(pkg!=ShortVideoQuota.YOUTUBE){shortsTracker.reset();shortsLastVisible=-1L}
        val key=ShortVideoQuota.key(pkg)?:run{clearViewer();return}
        if(!scan(root,pkg)){
            if(shortsLastVisible>=0&&lastScan-shortsLastVisible>1500L){shortsTracker.reset();shortsLastVisible=-1L}
            clearViewer();return
        }
        val day=ReelLocal.today()
        val now=SystemClock.elapsedRealtime()
        val first=current!=key||currentDay!=day
        if(first){if(currentDay!=day)shortsTracker.reset();current=key;currentDay=day;lastIndex=-1;lastMarker=""}
        if(key=="yt"){
            shortsLastVisible=now

        }
        val clock=LocalTime.now()
        val scheduled=prefs.getBoolean("schedule",false)&&runCatching{FocusSchedule.active(clock.hour*60+clock.minute,prefs.getInt("start",540),prefs.getInt("end",1020))}.getOrDefault(false)
        if(!scheduled&&!ShortVideoQuota.blocked(ReelLocal.count(prefs,key),ReelLocal.limit(prefs,key))){
            val duplicate=index>=0&&index==lastIndex&&marker==lastMarker
            val countTransition=if(key=="yt"){
                pager?.let{
                    shortsTracker.add(it.time,it.dy,it.dx,it.from,it.to,it.height)
                    handler.removeCallbacks(settleShorts)
                    handler.postDelayed(settleShorts,330L)
                }
                false
            }else first||(scrolled&&!duplicate&&ReelHeuristics.shouldCount(now,lastElapsed))
            if(countTransition){
                ReelLocal.advance(prefs,key);lastElapsed=now;lastIndex=index;lastMarker=marker
            }
        }
        val n=ReelLocal.count(prefs,key);val limit=ReelLocal.limit(prefs,key)
        if(scheduled||ShortVideoQuota.blocked(n,limit)){
            hideCounter();showBlock(key,n,limit,scheduled)
        }else{hideBlock();showCounter(n,limit)}
    }
    private fun showCounter(n:Int,limit:Int){
        val label="$n / $limit"
        counter?.let{it.text=label;return}
        val view=TextView(this).apply{
            text=label;textSize=14f;setTextColor(Color.rgb(248,233,200));typeface=Typeface.DEFAULT_BOLD
            gravity=Gravity.CENTER;setPadding(dp(16),dp(6),dp(16),dp(6))
            background=GradientDrawable().apply{setColor(Color.argb(225,17,17,16));cornerRadius=dp(24).toFloat();setStroke(dp(1),Color.rgb(217,184,115))}
        }
        val params=WindowManager.LayoutParams(WindowManager.LayoutParams.WRAP_CONTENT,WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE,PixelFormat.TRANSLUCENT).apply{gravity=Gravity.TOP or Gravity.CENTER_HORIZONTAL;y=dp(8)}
        try{windows.addView(view,params);counter=view}catch(_:Exception){counter=null}
    }
    private fun showBlock(key:String,n:Int,limit:Int,scheduled:Boolean){
        val name=if(key=="ig")"Reels" else "Shorts"
        val summary=if(scheduled)"Scheduled focus time" else "$name limit reached"
        val display="$n / $limit"
        val signature=key+summary+display
        if(overlay!=null&&overlayKey==key&&overlayText==signature)return
        hideBlock()
        val layout=LinearLayout(this).apply{
            orientation=LinearLayout.VERTICAL;gravity=Gravity.CENTER;setPadding(dp(24),dp(24),dp(24),dp(24));setBackgroundColor(Color.rgb(17,17,16))
            addView(TextView(this@ReelService).apply{text=display;textSize=38f;typeface=Typeface.DEFAULT_BOLD;setTextColor(Color.rgb(217,184,115));gravity=Gravity.CENTER})
            addView(TextView(this@ReelService).apply{text=summary;textSize=22f;setTextColor(Color.WHITE);gravity=Gravity.CENTER;setPadding(0,dp(12),0,dp(8))})
            addView(TextView(this@ReelService).apply{text=if(scheduled)"Available when your focus window ends." else "Available again after midnight.";textSize=15f;setTextColor(Color.LTGRAY);gravity=Gravity.CENTER})
            addView(Button(this@ReelService).apply{text="Return to browsing";setOnClickListener{hideBlock();performGlobalAction(GLOBAL_ACTION_BACK);handler.postDelayed({inspect(false,-1,"")},350L)}})
        }
        val params=WindowManager.LayoutParams(WindowManager.LayoutParams.MATCH_PARENT,WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,PixelFormat.OPAQUE).apply{gravity=Gravity.CENTER}
        try{windows.addView(layout,params);overlay=layout;overlayKey=key;overlayText=signature}catch(_:Exception){overlay=null;performGlobalAction(GLOBAL_ACTION_BACK)}
    }
    private fun hideCounter(){counter?.let{runCatching{windows.removeView(it)}};counter=null}
    private fun hideBlock(){overlay?.let{runCatching{windows.removeView(it)}};overlay=null;overlayKey="";overlayText=""}
    override fun onInterrupt(){clearViewer()}
    override fun onUnbind(intent:android.content.Intent?):Boolean{handler.removeCallbacksAndMessages(null);clearViewer();return super.onUnbind(intent)}
    override fun onDestroy(){handler.removeCallbacksAndMessages(null);clearViewer();super.onDestroy()}
}
