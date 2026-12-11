# LifeOS v0.3 — offline ledger

Native Android starter: four palettes, encrypted Room storage, private income and expense creation/edit/delete, category filtering, recorded net income, task completion, local outbox. Schema migration preserves legacy expenses. 29 historical local core tests plus five new ledger tests awaiting CI. Android build and runtime, encryption and migration testing pending. Cloud transport, Google login, accounts/transfers, savings/budgets, payment listener, collaboration, focus and recovery are not yet implemented. Do not use real financial data until security and recovery are tested.

Build with JDK 17, Android SDK 35, Gradle 8.9: `gradle :core:smokeTest :app:assembleDebug :app:lintDebug`.
