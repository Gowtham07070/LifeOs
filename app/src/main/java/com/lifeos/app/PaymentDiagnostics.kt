package com.lifeos.app

import android.content.Context
import com.lifeos.core.PaymentReviewReason
import java.time.LocalDate

/**
 * Privacy-safe, on-device counters that explain what payment detection did today.
 * Only counts, fixed reason labels and timestamps are stored: never notification text, amounts, names or references.
 */
internal data class PaymentDiagnosticSnapshot(
    val day: String,
    val alertsSeen: Int,
    val addedToInbox: Int,
    val alreadyInInbox: Int,
    val notPayments: Int,
    val needsManualEntry: Map<String, Int>,
    val saveFailures: Int,
    val lastConnectedAt: Long,
    val lastDisconnectedAt: Long,
    val lastAlertAt: Long,
) {
    val manualTotal: Int get() = needsManualEntry.values.sum()
    /** True when Android last reported the listener as connected and has not disconnected it since. */
    val listenerConnected: Boolean get() = lastConnectedAt > 0 && lastConnectedAt >= lastDisconnectedAt
}

internal enum class PaymentOutcome { ADDED, ALREADY_IN_INBOX, NOT_A_PAYMENT, SAVE_FAILED }

internal object PaymentDiagnostics {
    private const val PREFS = "payment_diagnostics"
    private const val DAY = "day"
    private const val SEEN = "seen"
    private const val ADDED = "added"
    private const val DUPLICATE = "duplicate"
    private const val IGNORED = "ignored"
    private const val FAILED = "save_failed"
    private const val REVIEW_PREFIX = "review_"
    private const val CONNECTED = "connected_at"
    private const val DISCONNECTED = "disconnected_at"
    private const val LAST_ALERT = "last_alert_at"
    private val dailyKeys = listOf(SEEN, ADDED, DUPLICATE, IGNORED, FAILED) + PaymentReviewReason.all.indices.map { REVIEW_PREFIX + it }

    private fun prefs(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    @Synchronized fun connected(context: Context, at: Long = System.currentTimeMillis()) { prefs(context).edit().putLong(CONNECTED, at).apply() }
    @Synchronized fun disconnected(context: Context, at: Long = System.currentTimeMillis()) { prefs(context).edit().putLong(DISCONNECTED, at).apply() }

    /** Called once for each notification from a supported payment app, before parsing. */
    @Synchronized fun alertSeen(context: Context, at: Long = System.currentTimeMillis(), day: LocalDate = LocalDate.now()) {
        increment(context, SEEN, day) { it.putLong(LAST_ALERT, at) }
    }

    @Synchronized fun outcome(context: Context, outcome: PaymentOutcome, day: LocalDate = LocalDate.now()) {
        increment(context, when (outcome) {
            PaymentOutcome.ADDED -> ADDED
            PaymentOutcome.ALREADY_IN_INBOX -> DUPLICATE
            PaymentOutcome.NOT_A_PAYMENT -> IGNORED
            PaymentOutcome.SAVE_FAILED -> FAILED
        }, day)
    }

    /** [reason] must be one of [PaymentReviewReason.all]; anything else is counted under the generic ambiguous label. */
    @Synchronized fun needsManualEntry(context: Context, reason: String, day: LocalDate = LocalDate.now()) {
        val index = PaymentReviewReason.all.indexOf(reason).takeIf { it >= 0 } ?: PaymentReviewReason.all.indexOf(PaymentReviewReason.AMOUNT_AMBIGUOUS)
        increment(context, REVIEW_PREFIX + index, day)
    }

    @Synchronized fun snapshot(context: Context, day: LocalDate = LocalDate.now()): PaymentDiagnosticSnapshot {
        val p = prefs(context)
        val current = p.getString(DAY, null) == day.toString()
        fun count(key: String) = if (current) p.getInt(key, 0) else 0
        val reviews = PaymentReviewReason.all.withIndex().associate { (i, label) -> label to count(REVIEW_PREFIX + i) }.filterValues { it > 0 }
        return PaymentDiagnosticSnapshot(day.toString(), count(SEEN), count(ADDED), count(DUPLICATE), count(IGNORED), reviews, count(FAILED),
            p.getLong(CONNECTED, 0), p.getLong(DISCONNECTED, 0), p.getLong(LAST_ALERT, 0))
    }

    @Synchronized fun clear(context: Context) { prefs(context).edit().clear().commit() }

    private fun increment(context: Context, key: String, day: LocalDate, extra: (android.content.SharedPreferences.Editor) -> Unit = {}) {
        val p = prefs(context)
        val editor = p.edit()
        val sameDay = p.getString(DAY, null) == day.toString()
        if (!sameDay) { dailyKeys.forEach { editor.remove(it) }; editor.putString(DAY, day.toString()) }
        editor.putInt(key, (if (sameDay) p.getInt(key, 0) else 0) + 1)
        extra(editor)
        editor.apply()
    }
}
