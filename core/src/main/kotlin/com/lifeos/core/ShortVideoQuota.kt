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
    fun viewer(pkg:String,ids:List<String>)=pkg in packages && ReelHeuristics.isSupportedMarker(pkg,ids)
}
