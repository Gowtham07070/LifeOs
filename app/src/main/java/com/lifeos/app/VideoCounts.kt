package com.lifeos.app

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.delay
import java.time.LocalDate

internal data class VideoCount(val key:String,val title:String,val legacy:Int,val manual:Int,val goal:Int,val lastDetectedCount:Int,val lastDetectedDate:String){
    val count:Int get()=(legacy.toLong()+manual).coerceAtMost(1000000L).toInt()
}
internal class VideoCounts(private val saved:SharedPreferences,private val legacy:SharedPreferences,private val today:()->String={LocalDate.now().toString()}){
    fun get(key:String):VideoCount{
        require(key=="ig"||key=="yt")
        val date=legacy.getString(key+"_date","").orEmpty()
        val old=legacy.getInt(key+"_count",0).coerceIn(0,1000000)
        val manual=if(saved.getString(key+"_date","")==today())saved.getInt(key+"_manual",0).coerceIn(0,1000000) else 0
        val goal=saved.getInt(key+"_goal",legacy.getInt(key+"_limit",100)).coerceIn(1,10000)
        return VideoCount(key,if(key=="ig")"Instagram Reels" else "YouTube Shorts",if(date==today())old else 0,manual,goal,old,date)
    }
    @Synchronized fun add(key:String,n:Int):Boolean{
        require(n in 1..1000000)
        val s=get(key)
        val next=(s.manual.toLong()+n).coerceAtMost(1000000L).toInt()
        return saved.edit().putString(key+"_date",today()).putInt(key+"_manual",next).commit()
    }
    @Synchronized fun setManual(key:String,n:Int):Boolean{
        require(n in 0..1000000);get(key)
        return saved.edit().putString(key+"_date",today()).putInt(key+"_manual",n).commit()
    }
    fun setGoal(key:String,n:Int):Boolean{
        require(n in 1..10000);get(key)
        return saved.edit().putInt(key+"_goal",n).commit()
    }
    fun all()=listOf(get("ig"),get("yt"))
    companion object{
        fun from(context:Context)=VideoCounts(context.getSharedPreferences("manual_video_counts",Context.MODE_PRIVATE),context.getSharedPreferences("reel_limits",Context.MODE_PRIVATE))
    }
}
@Composable internal fun rememberVideoCounts():State<List<VideoCount>>{
    val context=LocalContext.current
    val lifecycle=LocalLifecycleOwner.current.lifecycle
    val store=remember(context){VideoCounts.from(context)}
    val state=remember{mutableStateOf(store.all())}
    LaunchedEffect(store,lifecycle){
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED){
            while(true){state.value=store.all();delay(1000)}
        }
    }
    return state
}
