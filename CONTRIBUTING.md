# Contributing to IRONMAN

Thank you for helping build an open, secure, Android-first personal AI assistant!

## Guidelines

1. **Kotlin & Jetpack Compose First**: Follow Material 3, edge-to-edge layout, and `48.dp` minimum touch targets.
2. **Respect Android Security Boundaries**: Never bypass OS permissions, never hide background mic/screen usage, and keep confirmation gates around device control actions.
3. **Zero Plaintext Secrets**: Store user-provided keys exclusively through `SecureKeyVault` (Android Keystore AES-256-GCM) and never log secret values.
4. **Honest Execution**: Only mark execution log entries as verified after checking real Android API return values.
5. **Run Checks**: Ensure `./gradlew :app:testDebugUnitTest :app:assembleDebug` passes before opening a pull request.
