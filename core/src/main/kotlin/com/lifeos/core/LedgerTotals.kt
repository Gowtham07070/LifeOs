package com.lifeos.core
enum class EntryKind { INCOME, EXPENSE }
data class LedgerAmount(val kind: EntryKind, val amountPaise: Long)
data class LedgerSummary(val income: Long, val expenses: Long) { val net: Long get() = Math.subtractExact(income,expenses) }
object LedgerTotals {
    const val MAX_ENTRY = 100_000_000_000L
    fun summarize(entries: Iterable<LedgerAmount>): LedgerSummary {
        var income = 0L
        var expenses = 0L
        for (entry in entries) {
            require(entry.amountPaise > 0)
            when(entry.kind) {
                EntryKind.INCOME -> income = Math.addExact(income,entry.amountPaise)
                EntryKind.EXPENSE -> expenses = Math.addExact(expenses,entry.amountPaise)
            }
        }
        return LedgerSummary(income,expenses)
    }
}
