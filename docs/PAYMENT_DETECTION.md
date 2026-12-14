# Payment detection

PaymentListener is a NotificationListenerService that reads alerts only from the installed Google Pay, PhonePe and Paytm packages (UID-checked; SMS, forwarded text and unknown senders are ignored). It requires Android notification access and the in-app detection switch. Text is processed transiently; only sanitized candidates (amount, direction, optional 12-digit UPI reference, source, time) are stored in the encrypted inbox. Each candidate is then auto-captured or held for review, as below.

## Parsing rules (V0.41)
- OTPs, UPI PIN prompts, failed, pending, processing, cancelled and collect-request alerts are ignored.
- The same amount repeated in the title and body (for example `₹250 paid` and `Paid ₹250.00`) counts as one amount. Different amounts in one alert need manual entry.
- "paid you", "sent you" and "transferred you" are incoming money, not expenses.
- A balance word only blocks automatic reading when an amount is attached to it (`Avl Bal ₹4,000`). A funding source such as `from Paytm Balance` does not.
- Alerts that cannot be read safely are not guessed. They are counted under a fixed reason label so the owner can add them manually.

## Diagnostics
The Payment inbox shows today's counts: alerts seen from supported apps, added for approval, already in the inbox, not completed payments, could not be read (by reason) and save failures, plus whether Android currently has the listener connected and whether notification access is granted. Counters live in the `payment_diagnostics` preferences and never contain notification text, names, amounts or references. When Android disconnects the listener (common with OEM battery managers), LifeOS asks Android to bind it again.

## Auto-capture with Approve or Reject
Auto-capture is on by default (`PaymentCaptureSettings`, preference `payment_detection/auto_record`).
- A clean alert is recorded in the ledger at once with the status `CAPTURED`, titled after the app (for example "Google Pay payment" or "PhonePe receipt"), category Other, and queued for sync.
- It stays in the Payment inbox until the owner chooses. Approve keeps the entry (with any title, category or account edits) and marks it `MANUAL_APPROVED`. Reject removes the entry from the ledger, queues the delete for sync and marks the alert `DISMISSED`.
- Deleting a captured entry from the ledger clears its review, so it never waits for an entry that is gone.
- Nothing is auto-captured when it could double count: a UPI reference already seen (`CONFLICT`), or an alert without a reference that matches the same app, direction and amount within 10 minutes. Those wait as `PENDING` or `CONFLICT` and reach the ledger only on Approve.
- With auto-capture off, every alert waits as `PENDING`, as before.

## Pending approval visibility
The Finance Inbox chip counts everything awaiting review (`PENDING`, `CONFLICT`, `CAPTURED`), and Home and the ledger show a notice that opens the inbox.

Do not claim full transaction coverage or verified bank balance. Real notification wording varies by app version and must be checked on the owner's device using the diagnostics above.
