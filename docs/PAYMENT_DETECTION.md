# Payment detection

PaymentListener is a NotificationListenerService that reads alerts only from the installed Google Pay, PhonePe and Paytm packages (UID-checked; SMS, forwarded text and unknown senders are ignored). It requires Android notification access and the in-app detection switch. Text is processed transiently; only sanitized candidates (amount, direction, optional 12-digit UPI reference, source, time) are stored in the encrypted inbox. All candidates require Approve or Reject before reaching the ledger.

## Parsing rules (V0.41)
- OTPs, UPI PIN prompts, failed, pending, processing, cancelled and collect-request alerts are ignored.
- The same amount repeated in the title and body (for example `₹250 paid` and `Paid ₹250.00`) counts as one amount. Different amounts in one alert need manual entry.
- "paid you", "sent you" and "transferred you" are incoming money, not expenses.
- A balance word only blocks automatic reading when an amount is attached to it (`Avl Bal ₹4,000`). A funding source such as `from Paytm Balance` does not.
- Alerts that cannot be read safely are not guessed. They are counted under a fixed reason label so the owner can add them manually.

## Diagnostics
The Payment inbox shows today's counts: alerts seen from supported apps, added for approval, already in the inbox, not completed payments, could not be read (by reason) and save failures, plus whether Android currently has the listener connected and whether notification access is granted. Counters live in the `payment_diagnostics` preferences and never contain notification text, names, amounts or references. When Android disconnects the listener (common with OEM battery managers), LifeOS asks Android to bind it again.

## Pending approval visibility
Detected payments are not expenses until approved. The Finance Inbox chip shows the waiting count, and Home and the ledger show a notice that opens the inbox.

Do not claim full transaction coverage or verified bank balance. Real notification wording varies by app version and must be checked on the owner's device using the diagnostics above.
