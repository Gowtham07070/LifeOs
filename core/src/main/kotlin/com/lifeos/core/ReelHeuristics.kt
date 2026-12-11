package com.lifeos.core
object ReelHeuristics {
    val packages=setOf("com.instagram.android","com.google.android.youtube","com.facebook.katana")
    fun isSupportedMarker(pkg:String,viewIds:List<String>):Boolean {
        val markers=when(pkg){
            "com.instagram.android"->listOf("clips_viewer","reel_viewer","clips_video","clips_pager")
            "com.google.android.youtube"->listOf("reel_recycler","reel_watch","shorts_player","shorts_container")
            "com.facebook.katana"->listOf("reels_viewer","reel_pager","short_video")
            else->emptyList()
        }
        return viewIds.any{id->id.startsWith(pkg+":id/") && markers.any{m->id.substringAfter(":id/").contains(m,true)}}
    }
    fun shouldCount(nowElapsed:Long,lastElapsed:Long):Boolean=lastElapsed<0 || nowElapsed-lastElapsed>=1200
}
