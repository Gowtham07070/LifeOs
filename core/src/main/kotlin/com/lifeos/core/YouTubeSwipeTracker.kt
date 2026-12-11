package com.lifeos.core

import kotlin.math.abs

/** Handles YouTube's duplicate scroll event families. Prefer actual RecyclerView
 * page deltas; use a separate enclosing-page stream only when the recycler is silent.
 * A single burst produces at most one count. No media metadata is used.
 */
class YouTubeSwipeTracker {
    private val recycler=PagerSwipeTracker()
    private val enclosing=PagerSwipeTracker()
    private var recyclerMoved=false
    private var enclosingMoved=false
    fun add(recyclerEvent:Boolean,time:Long,dy:Int,dx:Int,from:Int,to:Int,height:Int){
        if(height<=0||abs(dy.toLong())<=1||abs(dx.toLong())>=abs(dy.toLong()))return
        if(recyclerEvent){
            recyclerMoved=true
            recycler.add(time,dy,dx,from,to,height)
        }else{
            enclosingMoved=true
            enclosing.add(time,dy,dx,from,to,height)
        }
    }
    fun finish():Boolean{
        val primary=recycler.finish()
        val secondary=enclosing.finish()
        val result=if(recyclerMoved)primary else enclosingMoved&&secondary
        recyclerMoved=false;enclosingMoved=false
        return result
    }
    fun reset(){recycler.reset();enclosing.reset();recyclerMoved=false;enclosingMoved=false}
}
