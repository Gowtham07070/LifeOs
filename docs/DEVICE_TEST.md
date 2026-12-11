# Xiaomi physical test

Android 12 M2010J19CI, 1080x2340, 440 dpi, default font. V0.21 installed, cold launch success; Home, Finance, Tasks, Focus and Settings navigation verified via ADB UI tree. Bottom label visible height was only 10 pixels. Root safe drawing insets and a single inset owner for navigation were added; retest required. V0.22 CI APK upgrade rejected because ephemeral GitHub debug signatures differ. Never clear existing data without consent. Use a consistent owner-controlled signing key for subsequent test APKs.
