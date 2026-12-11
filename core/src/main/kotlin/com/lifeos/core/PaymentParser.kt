package com.lifeos.core

enum class PaymentDirection { DEBIT, CREDIT, REFUND }
data class PaymentCandidate(val amountPaise: Long, val direction: PaymentDirection, val reference: String?, val requiresReview: Boolean)
sealed interface PaymentDetection {
    data object Ignored : PaymentDetection
    data class Review(val reason: String) : PaymentDetection
    data class Detected(val candidate: PaymentCandidate) : PaymentDetection
}
class PaymentParser(private val allowedSources: Set<String>) {
    private val currency = Regex("(?:₹|(?i:INR|Rs\\.?))\\s*([0-9][0-9,]*(?:\\.[0-9]{1,2})?)(?![0-9.,])")
    private val grouped = Regex("(?:[0-9]+|[0-9]{1,3}(?:,[0-9]{3})+|[0-9]{1,2}(?:,[0-9]{2})*,[0-9]{3})(?:\\.[0-9]{1,2})?")
    private val reference = Regex("(?i)\\b(?:UPI\\s*(?:ref(?:erence)?|transaction\\s*id)|UTR|RRN)\\s*(?:no\\.?|number)?\\s*[:#-]?\\s*([0-9]{12})(?![0-9])")
    private val secret = Regex("(?i)\\b(?:otp|one[- ]time password|verification code|upi pin)\\b")
    private val unsuccessful = Regex("(?i)\\b(?:failed|declined|unsuccessful|pending|processing|cancelled|canceled|request(?:ed)?|collect request)\\b")
    private val debit = Regex("(?i)\\b(?:debited|paid|sent|spent)\\b")
    private val credit = Regex("(?i)\\b(?:credited|received)\\b")
    private val refund = Regex("(?i)\\b(?:refund(?:ed)?|reversed|reversal)\\b")
    private val confirmedRefund = Regex("(?i)\\b(?:refunded|credited|received|reversed|successful|completed)\\b")
    private val unsupported = Regex("(?i)\\b(?:balance|bal|limit|cashback offer|due|bill reminder)\\b")
    fun parse(source: String, text: String): PaymentDetection {
        if (source !in allowedSources || text.length > 4096 || secret.containsMatchIn(text)) return PaymentDetection.Ignored
        if (unsuccessful.containsMatchIn(text)) return PaymentDetection.Ignored
        val direction = when {
            refund.containsMatchIn(text) && confirmedRefund.containsMatchIn(text) -> PaymentDirection.REFUND
            refund.containsMatchIn(text) -> return PaymentDetection.Review("Refund status is unclear")
            debit.containsMatchIn(text) && credit.containsMatchIn(text) -> return PaymentDetection.Review("Multiple payment directions")
            debit.containsMatchIn(text) -> PaymentDirection.DEBIT
            credit.containsMatchIn(text) -> PaymentDirection.CREDIT
            else -> return PaymentDetection.Ignored
        }
        val amounts = currency.findAll(text).map { it.groupValues[1] }.toList()
        if (amounts.size != 1 || unsupported.containsMatchIn(text)) return PaymentDetection.Review("Amount or balance needs confirmation")
        val raw = amounts.single()
        if (!grouped.matches(raw)) return PaymentDetection.Review("Invalid amount format")
        val amount = runCatching { Money.parseRupees(raw.replace(",", "")) }.getOrElse { return PaymentDetection.Review("Invalid amount") }
        val refs = reference.findAll(text).map { it.groupValues[1] }.distinct().toList()
        if (refs.size > 1) return PaymentDetection.Review("Multiple transaction references")
        return PaymentDetection.Detected(PaymentCandidate(amount, direction, refs.singleOrNull(), true))
    }
}
enum class DuplicateDecision { NEW_CANDIDATE, DUPLICATE, CONFLICT, REVIEW_NO_REFERENCE }
object PaymentDeduplication {
    fun assess(incoming: PaymentCandidate, existing: List<PaymentCandidate>): DuplicateDecision {
        val ref = incoming.reference ?: return DuplicateDecision.REVIEW_NO_REFERENCE
        val same = existing.filter { it.reference == ref && it.direction == incoming.direction }
        if (same.isEmpty()) return DuplicateDecision.NEW_CANDIDATE
        return if (same.any { it.amountPaise != incoming.amountPaise }) DuplicateDecision.CONFLICT else DuplicateDecision.DUPLICATE
    }
}
