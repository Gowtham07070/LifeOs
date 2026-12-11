# LifeOS v0.5 — offline savings and budgets

Native Android starter: four palettes, encrypted Room, private income/expenses, bank/cash/wallet accounts, account transfers, savings allocation goals, monthly category budgets, task completion and a local outbox journal. Savings allocations are not bank transfers; account balances are estimates. Transfers and allocations are excluded from income/expense totals. V0.3 CI and instrumentation passed; newer milestones require CI/runtime verification. Native payment listener, subscriptions, Google login/cloud sync, collaboration, digital discipline, backup/recovery and release remain pending. No sensitive real data until privacy and recovery are verified.

Build: JDK 17, SDK 35, Gradle 8.9; `gradle :core:smokeTest :app:assembleDebug :app:lintDebug`.
