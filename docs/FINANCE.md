# Offline ledger

v2 migration retains original expenses, assigns category Other and kind EXPENSE. Edits/deletes use optimistic revision checks and atomic local outbox records. Net income is not a verified bank balance. Outbox is a local journal, not a replay-ready sync protocol. Cloud implementation must handle legacy records and deletions explicitly. Test migration, persistence, stale edits and privacy before real use.

Android instrumentation suite checks database close/reopen, atomic queue records, stale edit rejection, deletion and wrong-key rejection. Tests are newly added; execution results pending. A dedicated v1 to v2 migration fixture and production recovery workflow remain pending.
