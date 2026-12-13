package com.lifeos.core
import java.math.BigDecimal
import java.math.RoundingMode
object Money {
    fun parseRupees(input: String): Long = BigDecimal(input.trim())
        .setScale(2, RoundingMode.UNNECESSARY).movePointRight(2).longValueExact()
        .also { require(it > 0) { "Enter a positive amount" } }
    /** Parses one person's share of a split. Zero is allowed in any written form ("0", "0.0", " 0.00 "); negatives and sub-paise are not. */
    fun parseShare(input: String): Long = BigDecimal(input.trim())
        .setScale(2, RoundingMode.UNNECESSARY).movePointRight(2).longValueExact()
        .also { require(it >= 0) { "A share cannot be negative" } }
    fun display(paise: Long): String = "₹" + BigDecimal.valueOf(paise, 2).toPlainString()
}
object SplitEngine {
    fun equal(total: Long, members: List<String>): Map<String, Long> {
        require(total > 0 && members.isNotEmpty() && members.all { it.isNotBlank() })
        require(members.distinct().size == members.size)
        val sorted = members.sorted()
        return sorted.mapIndexed { i, member -> member to (total / sorted.size + if (i.toLong() < total % sorted.size) 1L else 0L) }.toMap()
    }
    fun fixed(total: Long, shares: Map<String, Long>): Map<String, Long> {
        require(total > 0 && shares.isNotEmpty())
        require(shares.all { (key, amount) -> key.isNotBlank() && amount >= 0 })
        require(shares.values.fold(0L, Math::addExact) == total) { "Shares must equal expense" }
        return shares.toMap()
    }
    fun outstanding(share: Long, repaid: Long): Long {
        require(share >= 0 && repaid in 0..share)
        return share - repaid
    }
}
enum class AssignmentState { ASSIGNED, ACCEPTED, DECLINED, IN_PROGRESS, SUBMITTED, COMPLETED }
object TaskWorkflow {
    fun transition(from: AssignmentState, to: AssignmentState, actorIsAssignee: Boolean, actorIsReviewer: Boolean): Boolean = when (from to to) {
        AssignmentState.ASSIGNED to AssignmentState.ACCEPTED,
        AssignmentState.ASSIGNED to AssignmentState.DECLINED,
        AssignmentState.ACCEPTED to AssignmentState.IN_PROGRESS,
        AssignmentState.IN_PROGRESS to AssignmentState.SUBMITTED -> actorIsAssignee
        AssignmentState.SUBMITTED to AssignmentState.COMPLETED,
        AssignmentState.SUBMITTED to AssignmentState.IN_PROGRESS -> actorIsReviewer
        else -> false
    }
}
