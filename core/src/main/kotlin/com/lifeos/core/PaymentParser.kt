package com.lifeos.core

enum class PaymentDirection { DEBIT, CREDIT, REFUND }
data class PaymentCandidate(val amountPaise: Long, val direction: PaymentDirection, val reference: String?, val requiresReview: Boolean)
sealed interface PaymentDetection {
    data object Ignored : PaymentDetection
    data class Review(val reason: String) : PaymentDetection
    data class Detected(val candidate: PaymentCandidate) : PaymentDetection
}
object PaymentReviewReason {
    const val REFUND_UNCLEAR = "Refund status is unclear"
    const val MULTIPLE_DIRECTIONS = "Multiple payment directions"
    const val AMOUNT_AMBIGUOUS = "Amount or balance needs confirmation"
    const val INVALID_FORMAT = "Invalid amount format"
    const val INVALID_AMOUNT = "Invalid amount"
    const val MULTIPLE_REFERENCES = "Multiple transaction references"
    val all = listOf(REFUND_UNCLEAR, MULTIPLE_DIRECTIONS, AMOUNT_AMBIGUOUS, INVALID_FORMAT, INVALID_AMOUNT, MULTIPLE_REFERENCES)
}
class PaymentParser(private val allowedSources: Set<String>) {
    private val currency = Regex("(?:₹|(?i:INR|Rs\\.?))\\s*([0-9][0-9,]*(?:\\.[0-9]{1,2})?)(?![0-9.,])")
    private val grouped = Regex("(?:[0-9]+|[0-9]{1,3}(?:,[0-9]{3})+|[0-9]{1,2}(?:,[0-9]{2})*,[0-9]{3})(?:\\.[0-9]{1,2})?")
    private val reference = Regex("(?i)\\b(?:UPI\\s*(?:ref(?:erence)?|transaction\\s*id)|UTR|RRN)\\s*(?:no\\.?|number)?\\s*[:#-]?\\s*([0-9]{12})(?![0-9])")
    private val secret = Regex("(?i)\\b(?:otp|one[- ]time password|verification code|upi pin)\\b")
    private val unsuccessful = Regex("(?i)\\b(?:failed|declined|unsuccessful|pending|processing|cancelled|canceled|request(?:ed)?|collect request)\\b")
    // Someone else paying the user ("Asha paid you ₹100") is incoming money even though it contains "paid".
    private val incoming = Regex("(?i)\\b(?:paid|sent|transferred)\\s+you\\b")
    private val debit = Regex("(?i)\\b(?:debited|paid|sent|spent)\\b")
    private val credit = Regex("(?i)\\b(?:credited|received)\\b")
    private val refund = Regex("(?i)\\b(?:refund(?:ed)?|reversed|reversal)\\b")
    private val confirmedRefund = Regex("(?i)\\b(?:refunded|credited|received|reversed|successful|completed)\\b")
    // A balance word only makes the amount ambiguous when an amount is attached to it ("Avl Bal ₹4,000").
    // A funding source such as "from Paytm Balance" leaves the single transaction amount unambiguous.
    private val balanceAmount = Regex("(?i)\\b(?:bal|balance)\\b\\s*(?:is|of|:|-)?\\s*(?:₹|INR|Rs\\.?)")
    private val unsupported = Regex("(?i)\\b(?:limit|cashback offer|due|bill reminder)\\b")
    fun parse(source: String, text: String): PaymentDetection {
        if (source !in allowedSources || text.length > 4096 || secret.containsMatchIn(text)) return PaymentDetection.Ignored
        if (unsuccessful.containsMatchIn(text)) return PaymentDetection.Ignored
        val isIncoming = incoming.containsMatchIn(text)
        val outgoingText = incoming.replace(text, " ")
        val isDebit = debit.containsMatchIn(outgoingText)
        val isCredit = isIncoming || credit.containsMatchIn(text)
        val direction = when {
            refund.containsMatchIn(text) && confirmedRefund.containsMatchIn(text) -> PaymentDirection.REFUND
            refund.containsMatchIn(text) -> return PaymentDetection.Review(PaymentReviewReason.REFUND_UNCLEAR)
            isDebit && isCredit -> return PaymentDetection.Review(PaymentReviewReason.MULTIPLE_DIRECTIONS)
            isDebit -> PaymentDirection.DEBIT
            isCredit -> PaymentDirection.CREDIT
            else -> return PaymentDetection.Ignored
        }
        val raws = currency.findAll(text).map { it.groupValues[1] }.toList()
        if (raws.isEmpty() || balanceAmount.containsMatchIn(text) || unsupported.containsMatchIn(text)) return PaymentDetection.Review(PaymentReviewReason.AMOUNT_AMBIGUOUS)
        if (raws.any { !grouped.matches(it) }) return PaymentDetection.Review(PaymentReviewReason.INVALID_FORMAT)
        // Payment apps often repeat the amount in the title and body; repeats of one exact value are one amount.
        val amounts = raws.map { raw -> runCatching { Money.parseRupees(raw.replace(",", "")) }.getOrElse { return PaymentDetection.Review(PaymentReviewReason.INVALID_AMOUNT) } }.distinct()
        if (amounts.size != 1) return PaymentDetection.Review(PaymentReviewReason.AMOUNT_AMBIGUOUS)
        val refs = reference.findAll(text).map { it.groupValues[1] }.distinct().toList()
        if (refs.size > 1) return PaymentDetection.Review(PaymentReviewReason.MULTIPLE_REFERENCES)
        return PaymentDetection.Detected(PaymentCandidate(amounts.single(), direction, refs.singleOrNull(), true))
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
