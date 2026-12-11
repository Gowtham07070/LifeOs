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
import com.lifeos.core.ShortVideoQuota
import com.lifeos.core.PagerSwipeTracker
import com.lifeos.core.YouTubeSwipeTracker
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
    companion object {
        private var connected:java.lang.ref.WeakReference<ReelService>?=null
        // Explicit owner-initiated shutdown, never triggered by a payment app.
        internal fun disableByOwner():Boolean {
            val service=connected?.get()?:return false
            service.handler.removeCallbacksAndMessages(null)
            service.clearViewer()
            service.disableSelf()
            return true
        }
    }
    private val prefs by lazy{getSharedPreferences(ReelLocal.PREFS,MODE_PRIVATE)}
    private val overlayManager by lazy{getSystemService(WINDOW_SERVICE) as WindowManager}
    private val handler=Handler(Looper.getMainLooper())
    private var overlay:View?=null
    private var counter:TextView?=null
    private var overlayKey=""
    private var overlayText=""
    private var current=""
    private var currentDay=""
    private var lastScan=-1L
    private val tracker=PagerSwipeTracker()
    private val youtubeTracker=YouTubeSwipeTracker()
    private val debug by lazy{(applicationInfo.flags and android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE)!=0}
    private fun diagnostic(message:String){if(debug)android.util.Log.d("LifeOSShorts",message)}
    private data class Pager(val pkg:String,val height:Int,val uniqueLargeList:Boolean,val exactPager:Boolean=true)
    private fun dp(v:Int)=(v*resources.displayMetrics.density+.5f).toInt()
    private fun pagerClass(value:CharSequence?)=value?.toString()?.let{it.contains("RecyclerView")||it.contains("ViewPager")}==true
    private fun isPager(pkg:String,id:String?):Boolean{
        if(id==null||!id.startsWith(pkg+":id/"))return false
        val name=id.substringAfter(":id/")
        return when(pkg){
            ShortVideoQuota.YOUTUBE->name in setOf("reel_recycler","reel_pager","reel_view_pager","shorts_pager","shorts_recycler","shorts_view_pager")
            ShortVideoQuota.INSTAGRAM->name in setOf("clips_viewer_view_pager","clips_viewer_recycler_view","clips_pager","reels_view_pager","reel_view_pager")
            else->false
        }
    }
    private fun activeRoot():AccessibilityNodeInfo?{
        val initial=rootInActiveWindow?:return null
        if(initial.packageName?.toString()!=packageName)return initial
        return getWindows().firstOrNull{it.type==android.view.accessibility.AccessibilityWindowInfo.TYPE_APPLICATION&&it.isActive}?.root?:initial
    }
    private fun activePager():Pager?{
        val root=activeRoot()?:return null
        val pkg=root.packageName?.toString()?:return null
        if(pkg !in ShortVideoQuota.packages)return null
        val q=java.util.ArrayDeque<AccessibilityNodeInfo>();q.add(root)
        var inspected=0;var height=0;var lists=0;var ytViewerHeight=0
        val minHeight=resources.displayMetrics.heightPixels/2
        while(q.isNotEmpty()&&inspected++<500){
            val node=q.removeFirst()
            if(!node.isVisibleToUser)continue
            val bounds=Rect();node.getBoundsInScreen(bounds)
            if(pkg==ShortVideoQuota.YOUTUBE&&bounds.height()>=minHeight){
                val name=node.viewIdResourceName?.substringAfter(":id/").orEmpty()
                if(name in setOf("reel_watch_fragment_root","reel_watch_player","reel_player_page_container"))ytViewerHeight=maxOf(ytViewerHeight,bounds.height())
            }
            if(bounds.height()>=minHeight&&pagerClass(node.className)){
                lists++
                if(isPager(pkg,node.viewIdResourceName))height=maxOf(height,bounds.height())
            }
            for(i in 0 until minOf(node.childCount,50))node.getChild(i)?.let{q.add(it)}
        }
        if(height>0)return Pager(pkg,height,lists==1)
        // Some YouTube builds omit the recycler from the accessibility-service tree.
        // A full-screen reel-specific root is still positive viewer evidence.
        if(pkg==ShortVideoQuota.YOUTUBE&&ytViewerHeight>0)return Pager(pkg,ytViewerHeight,lists<=1,false)
        return null
    }
    private fun scheduled():Boolean{
        val clock=LocalTime.now()
        return prefs.getBoolean("schedule",false)&&runCatching{FocusSchedule.active(clock.hour*60+clock.minute,prefs.getInt("start",540),prefs.getInt("end",1020))}.getOrDefault(false)
    }
    private val settle=Runnable{
        val key=current
        val moved=if(key=="yt")youtubeTracker.finish() else tracker.finish()
        if(key=="yt")diagnostic("settled moved="+moved)
        if(moved&&key.isNotEmpty()&&inspect()&&current==key&&!scheduled()){
            if(!ShortVideoQuota.blocked(ReelLocal.count(prefs,key),ReelLocal.limit(prefs,key))){
                ReelLocal.advance(prefs,key)
                render(key)
            }
        }
    }
    private val poll=object:Runnable{
        override fun run(){inspect();handler.postDelayed(this,800L)}
    }
    override fun onServiceConnected(){super.onServiceConnected();connected=java.lang.ref.WeakReference(this);handler.removeCallbacks(poll);handler.post(poll)}
    private fun clearViewer(){
        current="";handler.removeCallbacks(settle);tracker.reset();youtubeTracker.reset();hideBlock();hideCounter()
    }
    private fun inspect(pager:Pager?=activePager()):Boolean{
        lastScan=SystemClock.elapsedRealtime()
        if(!prefs.getBoolean("enabled",false)||pager==null){clearViewer();return false}
        val key=ShortVideoQuota.key(pager.pkg)?:run{clearViewer();return false}
        val day=ReelLocal.today()
        if(current!=key||currentDay!=day){
            current=key;currentDay=day;handler.removeCallbacks(settle);tracker.reset();youtubeTracker.reset()
        }
        render(key)
        return true
    }
    private fun render(key:String){
        val n=ReelLocal.count(prefs,key);val limit=ReelLocal.limit(prefs,key);val blocked=scheduled()
        if(blocked||ShortVideoQuota.blocked(n,limit)){
            hideCounter();showBlock(key,n,limit,blocked)
        }else{hideBlock();showCounter(n,limit)}
    }
    override fun onAccessibilityEvent(event:AccessibilityEvent?){
        if(event==null)return
        val pkg=event.packageName?.toString().orEmpty()
        if(pkg==packageName)return
        if(pkg !in ShortVideoQuota.packages){
            if(event.eventType==AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED||event.eventType==AccessibilityEvent.TYPE_WINDOWS_CHANGED)clearViewer()
            return
        }
        if(event.eventType==AccessibilityEvent.TYPE_VIEW_SCROLLED&&pkg==ShortVideoQuota.YOUTUBE){
            val klass=event.className?.toString().orEmpty()
            val recycler=klass.contains("RecyclerView")||klass.contains("ViewPager")
            val enclosing=klass=="android.view.ViewGroup"||klass=="android.widget.FrameLayout"
            if(!recycler&&!enclosing)return
            val pager=activePager()
            val source=event.source
            val id=source?.viewIdResourceName
            val rect=Rect()
            source?.getBoundsInScreen(rect)
            val sourceName=id?.substringAfter(":id/").orEmpty()
            val isExact=isPager(pkg,id)
            val ownViewer=sourceName in setOf("reel_watch_fragment_root","reel_watch_player","reel_player_page_container","reel_player_page_content","reel_player_overlay_root","reel_watch_refresher")
            val noId=id.isNullOrBlank()
            // Require positive Shorts viewer evidence and a pager-family scroll, not a feed/comments list.
            val relevant=if(recycler)isExact||(noId&&pager?.uniqueLargeList==true&&(rect.height()>=resources.displayMetrics.heightPixels/2||source==null))
                else ownViewer||isExact
            diagnostic("scroll recycler="+recycler+" exact="+isExact+" enclosing="+ownViewer+" missingId="+noId+" viewer="+(pager?.pkg==pkg)+" relevant="+relevant+" dy="+event.scrollDeltaY+" dx="+event.scrollDeltaX)
            if(pager==null||pager.pkg!=pkg){inspect(pager);return}
            if(!inspect(pager)||scheduled()||ShortVideoQuota.blocked(ReelLocal.count(prefs,"yt"),ReelLocal.limit(prefs,"yt")))return
            if(relevant){
                youtubeTracker.add(recycler,event.eventTime,event.scrollDeltaY,event.scrollDeltaX,event.fromIndex,event.toIndex,pager.height)
                handler.removeCallbacks(settle);handler.postDelayed(settle,400L)
            }
            return
        }
        if(event.eventType==AccessibilityEvent.TYPE_VIEW_SCROLLED&&pkg in ShortVideoQuota.packages&&pagerClass(event.className)){
            val pager=activePager()
            if(pager==null||pager.pkg!=pkg){inspect(pager);return}
            if(!inspect(pager)||scheduled()||ShortVideoQuota.blocked(ReelLocal.count(prefs,current),ReelLocal.limit(prefs,current)))return
            val sourceId=event.source?.viewIdResourceName
            // Only the exact full-screen pager, never the enclosing Instagram tab pager,
            // a comments list, a generic ViewGroup duplicate, or a home-feed recycler.
            val relevant=isPager(pkg,sourceId)||(sourceId.isNullOrBlank()&&pager.uniqueLargeList)
            if(relevant){
                tracker.add(event.eventTime,event.scrollDeltaY,event.scrollDeltaX,event.fromIndex,event.toIndex,pager.height)
                handler.removeCallbacks(settle);handler.postDelayed(settle,330L)
            }
            return
        }
        if(event.eventType==AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED||SystemClock.elapsedRealtime()-lastScan>=500L)inspect()
    }
    private fun showCounter(n:Int,limit:Int){
        val label="$n / $limit"
        counter?.let{if(it.text.toString()!=label)it.text=label;return}
        val view=TextView(this).apply{
            text=label;textSize=14f;setTextColor(Color.rgb(248,233,200));typeface=Typeface.DEFAULT_BOLD
            gravity=Gravity.CENTER;setPadding(dp(16),dp(6),dp(16),dp(6))
            background=GradientDrawable().apply{setColor(Color.argb(225,17,17,16));cornerRadius=dp(24).toFloat();setStroke(dp(1),Color.rgb(217,184,115))}
        }
        val params=WindowManager.LayoutParams(WindowManager.LayoutParams.WRAP_CONTENT,WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE,PixelFormat.TRANSLUCENT).apply{gravity=Gravity.TOP or Gravity.CENTER_HORIZONTAL;y=dp(8)}
        try{overlayManager.addView(view,params);counter=view}catch(_:Exception){counter=null}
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
            addView(Button(this@ReelService).apply{text="Return to browsing";setOnClickListener{hideBlock();performGlobalAction(GLOBAL_ACTION_BACK);handler.postDelayed({inspect()},350L)}})
        }
        val params=WindowManager.LayoutParams(WindowManager.LayoutParams.MATCH_PARENT,WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,PixelFormat.OPAQUE).apply{gravity=Gravity.CENTER}
        try{overlayManager.addView(layout,params);overlay=layout;overlayKey=key;overlayText=signature}catch(_:Exception){overlay=null;performGlobalAction(GLOBAL_ACTION_BACK)}
    }
    private fun hideCounter(){counter?.let{runCatching{overlayManager.removeView(it)}};counter=null}
    private fun hideBlock(){overlay?.let{runCatching{overlayManager.removeView(it)}};overlay=null;overlayKey="";overlayText=""}
    override fun onInterrupt(){clearViewer()}
    override fun onUnbind(intent:android.content.Intent?):Boolean{if(connected?.get()===this)connected=null;handler.removeCallbacksAndMessages(null);clearViewer();return super.onUnbind(intent)}
    override fun onDestroy(){if(connected?.get()===this)connected=null;handler.removeCallbacksAndMessages(null);clearViewer();super.onDestroy()}
}
