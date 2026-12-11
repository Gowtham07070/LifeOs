package com.lifeos.core
import java.time.LocalDate
object BillSchedule {
    fun due(first:String,interval:Int,index:Int):String {
        require(interval in setOf(1,3,12) && index>=0)
        return LocalDate.parse(first).plusMonths(Math.multiplyExact(interval.toLong(),index.toLong())).toString()
    }
}
