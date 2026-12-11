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

/** Counts confirmed vertical pager transitions, not viewer entry or control clicks. */
class ShortsScrollTracker {
    private var index: Int? = null
    private var accumulated = 0L
    private var lastEvent = -1L
    private var lastCount = -1L
    private var pendingIndexedConfirmation = false

    fun reset() { index = null; accumulated = 0L; lastEvent = -1L; lastCount = -1L; pendingIndexedConfirmation = false }
    fun seed(visibleIndex: Int) { if (index == null && visibleIndex >= 0) index = visibleIndex }

    fun accept(now: Long, from: Int, to: Int, dx: Int, dy: Int, pageHeight: Int): Boolean {
        // Android uses -1 for unavailable scroll data.
        val vertical = if (dy == -1) 0L else dy.toLong()
        val horizontal = if (dx == -1) 0L else dx.toLong()
        if (kotlin.math.abs(horizontal) > kotlin.math.abs(vertical)) return false
        if (lastEvent >= 0 && now - lastEvent > 1000L) { accumulated = 0L; pendingIndexedConfirmation = false }
        lastEvent = now
        val settled = from.takeIf { it >= 0 && it == to }
        if (settled != null) {
            val previous = index
            index = settled
            if (previous != null) {
                accumulated = 0L
                if (previous == settled) return false
                // A delta-only report may immediately precede the indexed event.
                if (pendingIndexedConfirmation) { pendingIndexedConfirmation = false; return false }
                lastCount = now
                return true
            }
        }
        if (vertical == 0L || pageHeight <= 0) return false
        accumulated += vertical
        if (kotlin.math.abs(accumulated) < pageHeight * 0.65) return false
        accumulated = 0L
        if (lastCount >= 0 && now - lastCount < 350L) return false
        lastCount = now
        pendingIndexedConfirmation = settled == null
        return true
    }
}
