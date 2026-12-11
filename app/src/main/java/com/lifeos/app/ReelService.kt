package com.lifeos.app
import android.accessibilityservice.AccessibilityService
import android.graphics.Color
import android.graphics.PixelFormat
import android.os.SystemClock
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import com.lifeos.core.ReelHeuristics
import com.lifeos.core.FocusSchedule
import java.time.LocalTime
import java.time.LocalDate

internal object ReelLocal {
    const val PREFS="reel_limits"
    fun today()=LocalDate.now().toString()
    fun count(p:android.content.SharedPreferences)=if(p.getString("date",null)==today())p.getInt("count",0) else 0
}
class ReelService:AccessibilityService(){
    private var overlay:View?=null
    private var counter:TextView?=null
    private var lastExit=-1L
    private var lastElapsed=-1L
    private var lastPackage=""
    private var lastMarker=""
    private var lastIndex=-1
    private var snoozeUntil=0L
    private val prefs by lazy{getSharedPreferences(ReelLocal.PREFS,MODE_PRIVATE)}
    private val windows by lazy{getSystemService(WINDOW_SERVICE) as WindowManager}
    override fun onAccessibilityEvent(event:AccessibilityEvent?){
        if(event==null)return
        val pkg=event.packageName?.toString()?:return
        if(pkg==packageName){hideCounter();return}
        if(!prefs.getBoolean("enabled",false)){hide();hideCounter();return}
        if(pkg !in ReelHeuristics.packages){hide();hideCounter();lastIndex=-1;lastMarker="";lastPackage="";return}
        val clock=LocalTime.now()
        val nowElapsed=SystemClock.elapsedRealtime()
        val scheduled=prefs.getBoolean("schedule",false) &&
            runCatching{FocusSchedule.active(clock.hour*60+clock.minute,prefs.getInt("start",540),prefs.getInt("end",1020))}.getOrDefault(false)
        if(scheduled && (event.eventType==AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED || event.eventType==AccessibilityEvent.TYPE_VIEW_SCROLLED)){
            hide();hideCounter()
            if(lastExit<0 || nowElapsed-lastExit>=1500){
                lastExit=nowElapsed
                performGlobalAction(GLOBAL_ACTION_HOME)
            }
            return
        }
        if(event.eventType==AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED){
            if(pkg!=lastPackage){hide();hideCounter();lastIndex=-1;lastMarker="";lastPackage=""}
            return
        }
        if(event.eventType!=AccessibilityEvent.TYPE_VIEW_SCROLLED || pkg !in ReelHeuristics.packages)return
        // Inspect only view resource IDs, never text or media.
        val ids=mutableListOf<String>()
        var node=event.source
        repeat(6){
            val current=node?:return@repeat
            current.viewIdResourceName?.let{ids.add(it)}
            node=current.parent
        }
        if(!ReelHeuristics.isSupportedMarker(pkg,ids))return
        val now=SystemClock.elapsedRealtime()
        val marker=ids.firstOrNull().orEmpty()
        val index=event.toIndex
        if(index>=0 && pkg==lastPackage && marker==lastMarker && index==lastIndex)return
        if(!ReelHeuristics.shouldCount(now,lastElapsed))return
        lastElapsed=now;lastPackage=pkg;lastMarker=marker;lastIndex=index
        val count=(ReelLocal.count(prefs)+1).coerceAtMost(1000000)
        prefs.edit().putString("date",ReelLocal.today()).putInt("count",count).apply()
        if(prefs.getBoolean("floating",false))showCounter(count) else hideCounter()
        if(prefs.getBoolean("interrupt",false) && count>=prefs.getInt("limit",50) && now>=snoozeUntil){
            if(prefs.getBoolean("hard_limit",false)){hide();hideCounter();performGlobalAction(GLOBAL_ACTION_HOME)} else show(count)
        }
    }
    private fun show(count:Int){
        if(overlay!=null)return
        val layout=LinearLayout(this).apply{
            orientation=LinearLayout.VERTICAL;gravity=Gravity.CENTER;setPadding(36,36,36,36);setBackgroundColor(Color.rgb(17,20,30))
            addView(TextView(this@ReelService).apply{text="Time for a scrolling break";textSize=24f;setTextColor(Color.WHITE);gravity=Gravity.CENTER})
            addView(TextView(this@ReelService).apply{text="$count estimated reel transitions today. You can leave or take a five-minute extension.";textSize=16f;setTextColor(Color.WHITE);gravity=Gravity.CENTER;setPadding(0,20,0,20)})
            addView(Button(this@ReelService).apply{text="Go to home screen";setOnClickListener{hide();performGlobalAction(GLOBAL_ACTION_HOME)}})
            addView(Button(this@ReelService).apply{text="Continue for 5 minutes";setOnClickListener{snoozeUntil=SystemClock.elapsedRealtime()+300000L;hide()}})
        }
        val params=WindowManager.LayoutParams(WindowManager.LayoutParams.MATCH_PARENT,WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,PixelFormat.TRANSLUCENT).apply{gravity=Gravity.CENTER}
        try{windows.addView(layout,params);overlay=layout}catch(_:Exception){overlay=null}
    }
    private fun showCounter(count:Int){
        val label="$count / "+prefs.getInt("limit",50)+" reels~"
        counter?.let{it.text=label;return}
        val view=TextView(this).apply{
            text=label;textSize=13f;setTextColor(Color.WHITE);setPadding(20,12,20,12)
            background=android.graphics.drawable.GradientDrawable().apply{setColor(Color.rgb(49,39,77));cornerRadius=30f}
        }
        val params=WindowManager.LayoutParams(WindowManager.LayoutParams.WRAP_CONTENT,WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE,PixelFormat.TRANSLUCENT).apply{gravity=Gravity.TOP or Gravity.END;x=16;y=100}
        try{windows.addView(view,params);counter=view}catch(_:Exception){counter=null}
    }
    private fun hideCounter(){counter?.let{try{windows.removeView(it)}catch(_:Exception){}};counter=null}
    private fun hide(){overlay?.let{try{windows.removeView(it)}catch(_:Exception){}};overlay=null}
    override fun onInterrupt(){hide();hideCounter()}
    override fun onUnbind(intent:android.content.Intent?):Boolean{hide();hideCounter();return super.onUnbind(intent)}
    override fun onDestroy(){hide();hideCounter();super.onDestroy()}
}
