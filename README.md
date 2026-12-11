# LifeOS — v0.2 Android starter
Offline-first personal finance, productivity and team collaboration.
Room and SQLCipher local storage, pending outbox, expense and task screens, pure Kotlin split and payment parser. The original local milestone had 29 passing core smoke tests; Android build/runtime still unverified. Cloud sync, Google login, native payment listener, savings UI and collaborative workspaces remain pending. Do not store real financial data until privacy and recovery are verified.
Build with JDK 17, Android SDK 35 and Gradle 8.9: gradle :core:smokeTest :app:assembleDebug.
Firebase config, signing keys and personal data must stay outside Git.
