# Account model

Manual bank, cash and wallet nicknames only; no bank account numbers or credentials. Opening balances, assigned income/expense and internal transfers calculate an estimated balance. Transfers are single atomic local records and never enter global income/expense totals. Negative balances are permitted to reflect manual reconciliation. Legacy entries remain unassigned. Account deletion/editing is not supported yet. Transfers can be removed with confirmation. V2 to V3 migration is additive; migration fixture testing remains pending. No actual payments are initiated.
