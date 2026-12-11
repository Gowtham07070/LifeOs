# LifeOS v0.4 — offline accounts and transfers

Native Android, four palettes, encrypted Room storage, private income/expenses, account nicknames with opening balances, bank/cash/wallet accounts, account-linked entries, internal transfers, private task completion and local outbox journal. Existing transactions stay unassigned during migration. Account balances are estimates; transfers do not count as income or expense. No real financial information until security and recovery are verified. V0.3 CI and offline instrumentation passed; V0.4 tests pending. Account editing/archive, savings/budgets, automatic payment listener, Google login, cloud sync, collaboration, focus and recovery remain pending.

Build: JDK 17, SDK 35, Gradle 8.9; `gradle :core:smokeTest :app:assembleDebug :app:lintDebug`.
