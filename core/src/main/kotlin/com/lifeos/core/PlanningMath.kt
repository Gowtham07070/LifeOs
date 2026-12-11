package com.lifeos.core

object PlanningMath {
    val expenseCategories=listOf("Food","Transport","Shopping","Rent","Bills","Health","Education","Other")
    fun applySavings(current: Long, delta: Long): Long {
        require(current>=0 && delta!=0L)
        return Math.addExact(current,delta).also{require(it>=0){"Withdrawal exceeds allocation"}}
    }
    fun saved(movements: Iterable<Long>): Long = movements.fold(0L){sum,delta->Math.addExact(sum,delta)}
    fun remainingBudget(limit: Long, spent: Long): Long {
        require(limit>0 && spent>=0)
        return Math.subtractExact(limit,spent)
    }
    fun fraction(current: Long, target: Long): Float {
        require(current>=0 && target>0)
        return (current.toDouble()/target.toDouble()).coerceIn(0.0,1.0).toFloat()
    }
}
