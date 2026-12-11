package com.lifeos.core

/** A user-supplied bank statement export, not cryptographically authenticated by LifeOS. */
data class StatementEvidence(val reference:String,val amountPaise:Long,val direction:PaymentDirection)
object StatementMatcher {
    fun parse(csv:String):List<StatementEvidence>{
        require(csv.length in 1..1000000)
        val lines=csv.removePrefix("\uFEFF").lineSequence().map{it.trim()}.filter{it.isNotEmpty()}.toList()
        require(lines.size in 2..10001 && lines.first().lowercase()=="reference,amount,direction")
        return lines.drop(1).map{line->
            val cells=line.split(",").map{it.trim().removeSurrounding("\"")}
            require(cells.size==3&&cells[0].matches(Regex("[0-9]{12}")))
            val amount=Money.parseRupees(cells[1])
            val direction=PaymentDirection.valueOf(cells[2].uppercase())
            require(direction!=PaymentDirection.REFUND)
            StatementEvidence(cells[0],amount,direction)
        }
    }
    fun match(candidate:PaymentCandidate,records:List<StatementEvidence>):StatementEvidence?{
        val reference=candidate.reference?:return null
        val matching=records.filter{it.reference==reference}
        val only=matching.singleOrNull()?:return null
        return only.takeIf{it.amountPaise==candidate.amountPaise&&it.direction==candidate.direction}
    }
}
