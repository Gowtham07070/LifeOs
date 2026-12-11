package com.lifeos.app

import android.content.SharedPreferences
import java.net.URI
import java.time.LocalDate
import org.json.JSONArray

internal enum class VideoSource(val key:String,val label:String){
    INSTAGRAM("ig","Instagram Reels"),YOUTUBE("yt","YouTube Shorts")
}
internal data class ViewerItem(val source:VideoSource,val id:String){
    val url:String get()=if(source==VideoSource.YOUTUBE)"https://www.youtube.com/shorts/"+id else "https://www.instagram.com/reel/"+id+"/"
    val embed:String get()=if(source==VideoSource.YOUTUBE)"https://www.youtube.com/embed/"+id+"?playsinline=1&autoplay=0" else "https://www.instagram.com/reel/"+id+"/embed/"
    companion object{
        fun parse(raw:String):ViewerItem?=runCatching{
            val uri=URI(raw.trim())
            if(!uri.scheme.equals("https",true)||uri.userInfo!=null||uri.port!=-1)return null
            val host=uri.host?.lowercase()?:return null
            val path=uri.path.orEmpty().trim('/').split('/')
            if(host in setOf("youtube.com","www.youtube.com","m.youtube.com")&&path.size==2&&path[0]=="shorts"&&path[1].matches(Regex("[A-Za-z0-9_-]{11}")))ViewerItem(VideoSource.YOUTUBE,path[1])
            else if(host in setOf("instagram.com","www.instagram.com")&&path.size==2&&path[0]=="reel"&&path[1].matches(Regex("[A-Za-z0-9_-]{1,64}")))ViewerItem(VideoSource.INSTAGRAM,path[1])
            else null
        }.getOrNull()
    }
}
internal data class ViewerQuota(val count:Int,val limit:Int){val blocked:Boolean get()=count>=limit}
internal class ViewerStore(private val prefs:SharedPreferences,private val today:()->String={LocalDate.now().toString()}){
    private fun key(source:VideoSource,suffix:String)=source.key+"_"+suffix
    fun quota(source:VideoSource):ViewerQuota{
        val day=today()
        val count=if(prefs.getString(key(source,"date"),"")==day)prefs.getInt(key(source,"count"),0).coerceAtLeast(0) else 0
        val requested=prefs.getInt(key(source,"limit"),100).coerceIn(1,10000)
        val locked=if(prefs.getString(key(source,"locked_date"),"")==day)prefs.getInt(key(source,"locked_limit"),requested).coerceIn(1,10000) else requested
        return ViewerQuota(count,minOf(requested,locked))
    }
    @Synchronized fun saveLimit(source:VideoSource,limit:Int):Boolean{
        require(limit in 1..10000)
        val before=quota(source)
        val editor=prefs.edit().putInt(key(source,"limit"),limit)
        if(before.blocked)editor.putString(key(source,"locked_date"),today()).putInt(key(source,"locked_limit"),before.limit)
        if(before.count>=limit)editor.putString(key(source,"locked_date"),today()).putInt(key(source,"locked_limit"),minOf(before.limit,limit))
        return editor.commit()
    }
    // Counts admissions to the controlled queue, not playback, watch duration or external swipes.
    // Never increments from recomposition, redirects, reloading an existing item, or a failed commit.
    @Synchronized fun admit(source:VideoSource):Boolean{
        val q=quota(source)
        if(q.blocked)return false
        val next=q.count+1
        val editor=prefs.edit().putString(key(source,"date"),today()).putInt(key(source,"count"),next)
        if(next>=q.limit)editor.putString(key(source,"locked_date"),today()).putInt(key(source,"locked_limit"),q.limit)
        return editor.commit()
    }
    fun queue(source:VideoSource):List<ViewerItem>{
        return runCatching{
            val a=JSONArray(prefs.getString(key(source,"queue"),"[]"))
            (0 until minOf(a.length(),500)).mapNotNull{ViewerItem.parse(a.optString(it))}.filter{it.source==source}.distinct()
        }.getOrDefault(emptyList())
    }
    fun add(source:VideoSource,items:List<ViewerItem>):Boolean{
        val all=(queue(source)+items.filter{it.source==source}).distinct().take(500)
        return prefs.edit().putString(key(source,"queue"),JSONArray(all.map{it.url}).toString()).commit()
    }
    fun remove(source:VideoSource,item:ViewerItem):Boolean=
        prefs.edit().putString(key(source,"queue"),JSONArray(queue(source).filter{it!=item}.map{it.url}).toString()).commit()
}
