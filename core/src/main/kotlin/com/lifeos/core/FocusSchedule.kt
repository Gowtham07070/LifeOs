package com.lifeos.core
object FocusSchedule {
    fun active(minute:Int,start:Int,end:Int):Boolean{
        require(minute in 0..1439&&start in 0..1439&&end in 0..1439&&start!=end)
        return if(start<end)minute in start until end else minute>=start||minute<end
    }
    fun parse(value:String):Int{
        require(value.matches(Regex("[0-9]{2}:[0-9]{2}")))
        val h=value.substringBefore(':').toInt();val m=value.substringAfter(':').toInt()
        require(h in 0..23&&m in 0..59)
        return h*60+m
    }
}
