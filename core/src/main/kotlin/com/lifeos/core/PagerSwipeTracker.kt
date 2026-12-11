package com.lifeos.core

import kotlin.math.abs

/** One settled vertical page movement, not one count per accessibility event.
 * Only feed this tracker scroll events from an identified short-video pager.
 */
class PagerSwipeTracker {
    private var dy=0L
    private var dx=0L
    private var height=0
    private var lastTime=-1L
    private var lastY=0
    private var lastX=0
    private var index=-1
    private var changedIndex=false
    fun add(time:Long,deltaY:Int,deltaX:Int,from:Int,to:Int,viewportHeight:Int){
        if(viewportHeight<1)return
        if(time==lastTime&&deltaY==lastY&&deltaX==lastX)return
        lastTime=time;lastY=deltaY;lastX=deltaX
        height=maxOf(height,viewportHeight)
        if(abs(deltaY.toLong())>1)dy+=deltaY.toLong()
        if(abs(deltaX.toLong())>1)dx+=deltaX.toLong()
        // A real single-page selection index can supplement platforms with missing deltas.
        if(from>=0&&to==from){
            if(index>=0&&index!=to)changedIndex=true
            index=to
        }
    }
    fun finish():Boolean{
        val moved=height>0&&abs(dy)>=height*0.48&&abs(dy)>abs(dx)*1.5
        val result=moved||(changedIndex&&abs(dx)<maxOf(8,height/10)&&abs(dy)<height*0.48)
        resetBurst()
        return result
    }
    private fun resetBurst(){dy=0;dx=0;height=0;lastTime=-1;lastY=0;lastX=0;changedIndex=false}
    fun reset(){resetBurst();index=-1}
}
