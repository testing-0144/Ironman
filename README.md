<div align="center">
  <img src="docs/assets/ironman_logo.jpg" alt="IRONMAN Logo" width="112" />
  <h1>IRONMAN</h1>
  <p><strong>Android-First Autonomous AI Assistant, Multi-Agent Command Center & Mobile Workspace</strong></p>

  <p>
    <a href="../../releases/latest"><img src="https://img.shields.io/badge/Release-v1.0.0-00E5FF?style=for-the-badge&logo=android&logoColor=0A0E17" alt="Release v1.0.0" /></a>
    <a href="#build-from-source"><img src="https://img.shields.io/badge/Kotlin-2.4-7F52FF?style=for-the-badge&logo=kotlin&logoColor=white" alt="Kotlin 2.4" /></a>
    <a href="#architecture--security"><img src="https://img.shields.io/badge/Jetpack_Compose-Material_3-4285F4?style=for-the-badge&logo=jetpackcompose&logoColor=white" alt="Jetpack Compose Material 3" /></a>
    <a href="../../releases"><img src="https://img.shields.io/badge/Android-API_24--37-3DDC84?style=for-the-badge&logo=android&logoColor=0A0E17" alt="Android API 24-37" /></a>
    <a href="LICENSE"><img src="https://img.shields.io/badge/License-MIT-F59E0B?style=for-the-badge" alt="MIT License" /></a>
  </p>

  <img src="docs/assets/ironman_banner.jpg" alt="IRONMAN Autonomous AI Assistant Banner" width="100%" />
</div>

---

## Releases & Direct Download

Download the latest signed/verified **Release APK** or **Google Play App Bundle (`.aab`)** directly from the **[Releases](../../releases)** page. Every push to `main` or version tag (`v*.*.*`) automatically runs the full Robolectric verification suite, compiles release artifacts, computes SHA-256 checksums, and publishes the release bundle.

| Artifact | Format | Target | Download |
| :--- | :--- | :--- | :--- |
| **Android Installer** | `ironman-v1.0.0-release.apk` | Android 7.0+ (API 24–37) | [Download Latest Release APK](../../releases/latest) |
| **Play App Bundle** | `ironman-v1.0.0-release.aab` | Play Store / Bundletool | [View Release Assets](../../releases) |
| **Checksums** | `checksums-sha256.txt` | Integrity Verification | [Verify Checksums](../../releases/latest) |

```bash
# Verify downloaded APK integrity before sideloading
sha256sum -c checksums-sha256.txt
```

See [`RELEASE_NOTES.md`](RELEASE_NOTES.md) for the complete `v1.0.0` changelog.

---

## Interface & Visual Showcase

<table>
  <tr>
    <td align="center">
      <img src="docs/assets/screenshot_showcase.jpg" alt="IRONMAN Voice Orb, Multi-Agent Orchestrator & Mobile IDE" width="100%" />
      <sub><strong>Left:</strong> Liquid Glass Voice Orb Cockpit &nbsp;•&nbsp; <strong>Center:</strong> Multi-Agent DAG Orchestrator &nbsp;•&nbsp; <strong>Right:</strong> On-Device Code Workspace & GitHub Inspector</sub>
    </td>
  </tr>
  <tr>
    <td align="center">
      <img src="docs/assets/screenshot_automation_sync.jpg" alt="IRONMAN Accessibility Control, AES-256 Key Vault & Cloud Sync" width="100%" />
      <sub><strong>Left:</strong> Visual Screen Grounding & Safe Accessibility Control &nbsp;•&nbsp; <strong>Center:</strong> Android Keystore AES-256-GCM Provider Vault &nbsp;•&nbsp; <strong>Right:</strong> Cross-Device Cloud Sync</sub>
    </td>
  </tr>
</table>

---

## Core Capabilities

- **Liquid Glass Arc-Reactor Cockpit**: Interactive animated voice orb with dual-layer RMS waveform telemetry, smooth haptic feedback, and a draggable floating assistant overlay across secondary views.
- **Voice-First Multilingual Engine (English, Hindi & Hinglish)**: Live Android `SpeechRecognizer` with real-time amplitude bars, **Kokoro Open TTS** remote streaming playback with caching and speed controls, plus automatic on-device `Android Speech Engine` fallback.
- **Ironman Neural Core + Encrypted BYOK Vault**: Zero-config hardware-attested **Ironman Neural Core** active out of the box, paired with an **Android Keystore (AES-256-GCM)** encrypted vault supporting **OpenAI**, **Anthropic**, **OpenRouter**, **Gemini API**, **Ollama (Local)**, and custom OpenAI-compatible endpoints.
- **Multi-Agent DAG Orchestrator**: 11 specialized built-in agents (Research, Coding, Browser, File, Scheduling, Voice, Memory, Screen Understanding, Android Control, Communication, Orchestrator) plus custom natural-language agent creation and parallel execution graphs.
- **Visual Screen Grounding & Safe Android Automation**: Zero-permission Android Photo Picker screenshot analysis via **Ironman Vision**, optional user-authorized **Accessibility Service** node inspection/interaction, confirmation gates, Emergency Stop kill switch, and verified execution audit logs.
- **Conzyx Mobile Workspace & GitHub Inspector**: Built-in on-device file workspace, live semantic symbol indexing, token/budget guardrails, and live GitHub repository, branch, issue, and CI run monitoring.
- **Cross-Device Cloud Sync & Offline Cache**: Room local database caching offline agent snapshots and autonomous task runs, synced securely across signed-in Android devices via Google Credential Manager and Cloud Firestore.
- **System Assistant Integration**: Quick Settings tile (`Ask Ironman`), standard Android `ASSIST` / `VOICE_COMMAND` intent handling, live device telemetry briefings, and Material You dynamic color support.

---

## Architecture & Security

IRONMAN follows **Clean Architecture** and **MVVM** with Jetpack Compose, StateFlow, Room, DataStore, and hardware-backed cryptography:

- **Zero Broad Storage Permissions**: Media and screenshot inspection uses the system Photo Picker (`ActivityResultContracts.PickVisualMedia`) exclusively.
- **Hardware-Backed Key Vault**: All third-party API secrets are encrypted via `AndroidKeyStore` (`AES/GCM/NoPadding`), never written in plaintext logs or backups, and decrypted in memory only when executing requests.
- **Zero-Trust Cloud Isolation**: Cross-device sync enforces per-user document ownership rules scoped to `users/{uid}/...` authenticated via Google Sign-In.
- **Verified Action Guardrails**: Sensitive Accessibility interactions require explicit user approval and can be aborted instantaneously via the persistent Emergency Stop control.

---

## Build From Source

### Requirements
- Android Studio Narwhal / Ladybug or newer
- JDK 17 (Temurin recommended)
- Android SDK Platform 37 (Compile/Target) & Min SDK 24

### Commands

```bash
# 1. Run full Robolectric & JVM verification suite
./gradlew :app:testDebugUnitTest

# 2. Build signed Release APK, App Bundle & SHA-256 checksums via Gradle task
./gradlew :app:packageGithubRelease -PreleaseVersionName=1.0.0 -PreleaseVersionCode=1

# Or run the all-in-one CI/CD release script (auto-provisions keystores & version):
./scripts/release.sh

# Outputs:
#   app/build/outputs/github-release/ironman-v1.0.0-release.apk
#   app/build/outputs/github-release/ironman-v1.0.0-release.aab
#   app/build/outputs/github-release/checksums-sha256.txt
```

### Automated CI & Release Pipeline

- **CI Verification** (`.github/workflows/android-ci.yml`): Runs unit tests and debug builds on pull requests and `main` commits.
- **Automated Releases** (`.github/workflows/android-release.yml` + `scripts/release.sh`): Triggered automatically on `main` pushes, semantic version tags (`v*.*.*`), or manual workflow dispatch—auto-increments `versionName`/`versionCode`, runs `:app:packageGithubRelease`, computes SHA-256 checksums, and publishes/updates GitHub Release assets automatically.

---

## Documentation

- [`ARCHITECTURE.md`](ARCHITECTURE.md) — Clean Architecture, MVVM & module layering
- [`SECURITY_ARCHITECTURE.md`](SECURITY_ARCHITECTURE.md) — Keystore AES-256-GCM vault, permission scopes & Emergency Stop
- [`ANDROID_PORTING_STRATEGY.md`](ANDROID_PORTING_STRATEGY.md) — Native Android API mapping & service architecture
- [`DEVELOPMENT_ROADMAP.md`](DEVELOPMENT_ROADMAP.md) — Complete engineering milestones (Phases 0–12)
- [`RELEASE_NOTES.md`](RELEASE_NOTES.md) — Version history & release artifact notes

---

## License

Licensed under the MIT License. See [`LICENSE`](LICENSE).
