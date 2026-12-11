package com.lifeos.core

data class AccountMovement(val accountId: String?, val kind: EntryKind, val amount: Long)
data class AccountTransfer(val from: String, val to: String, val amount: Long)
object AccountMath {
    fun balance(id: String, opening: Long, entries: Iterable<AccountMovement>, transfers: Iterable<AccountTransfer>): Long {
        var total=opening
        entries.filter{it.accountId==id}.forEach{
            require(it.amount>0)
            total=if(it.kind==EntryKind.INCOME) Math.addExact(total,it.amount) else Math.subtractExact(total,it.amount)
        }
        transfers.forEach{
            require(it.amount>0 && it.from!=it.to)
            if(it.from==id) total=Math.subtractExact(total,it.amount)
            if(it.to==id) total=Math.addExact(total,it.amount)
        }
        return total
    }
}
