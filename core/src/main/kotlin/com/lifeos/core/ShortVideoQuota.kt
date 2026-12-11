package com.lifeos.core

/** Daily quota for positively identified viewer transitions, not watch completion. */
object ShortVideoQuota {
    const val INSTAGRAM="com.instagram.android"
    const val YOUTUBE="com.google.android.youtube"
    val packages=setOf(INSTAGRAM,YOUTUBE)
    fun key(pkg:String):String?=when(pkg){INSTAGRAM->"ig";YOUTUBE->"yt";else->null}
    fun count(storedDay:String?,today:String,stored:Int):Int=if(storedDay==today)stored.coerceAtLeast(0) else 0
    fun limit(requested:Int,lockedToday:Int?):Int=(lockedToday?.let{minOf(it,requested)}?:requested).coerceIn(1,10000)
    fun advance(count:Int,limit:Int):Int=if(count>=limit)count else count+1
    fun blocked(count:Int,limit:Int)=count>=limit
    fun viewer(pkg:String,ids:List<String>):Boolean{
        // A generic inline clips video is not enough to identify the full-screen viewer.
        val markers=when(pkg){
            INSTAGRAM->listOf("clips_viewer","reel_viewer","clips_pager")
            YOUTUBE->listOf("reel_recycler","reel_watch","shorts_player","shorts_container","reel_pager","reel_view_pager","shorts_pager","shorts_recycler","shorts_view_pager")
            else->emptyList()
        }
        return ids.any{id->id.startsWith(pkg+":id/")&&markers.any{m->id.substringAfter(":id/").contains(m,true)}}
    }
}
