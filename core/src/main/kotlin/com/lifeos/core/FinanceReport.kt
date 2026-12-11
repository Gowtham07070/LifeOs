package com.lifeos.core
import java.time.Instant
import java.time.YearMonth
import java.time.ZoneId
data class ReportEntry(val kind:EntryKind,val amount:Long,val category:String,val timestamp:Long)
data class ReportMonth(val month:String,val income:Long,val expenses:Long,val categories:Map<String,Long>){
    val net:Long get()=Math.subtractExact(income,expenses)
}
object FinanceReport{
    fun monthly(entries:List<ReportEntry>,month:YearMonth,zone:ZoneId):ReportMonth{
        val selected=entries.filter{YearMonth.from(Instant.ofEpochMilli(it.timestamp).atZone(zone))==month}
        val totals=LedgerTotals.summarize(selected.map{LedgerAmount(it.kind,it.amount)})
        val categories=selected.filter{it.kind==EntryKind.EXPENSE}.groupBy{it.category}.mapValues{(_,rows)->rows.fold(0L){a,r->Math.addExact(a,r.amount)}}.toList().sortedByDescending{it.second}.toMap()
        return ReportMonth(month.toString(),totals.income,totals.expenses,categories)
    }
}
