# Offline ledger

v2 migration retains original expenses, assigns category Other and kind EXPENSE. Edits/deletes use optimistic revision checks and atomic local outbox records. Net income is not a verified bank balance. Outbox is a local journal, not a replay-ready sync protocol. Cloud implementation must handle legacy records and deletions explicitly. Test migration, persistence, stale edits and privacy before real use.
