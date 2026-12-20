# IRONMAN — Android-First Autonomous Personal AI Assistant

IRONMAN is an open-source, modular Android personal AI assistant built with **Kotlin**, **Jetpack Compose**, and **Material 3**. It combines the best architectural patterns synthesized from deep analysis of 10 open-source assistant, vision, multi-agent, and voice repositories into one clean, native Android application.

## Key Features

- **Animated Arc-Reactor Orb & Dual-Layer Voice Waveform**: Interactive hero orb on the dark Liquid Glass cockpit dashboard, plus a draggable floating orb overlay across secondary tabs.
- **Voice-First (English, Hindi & Hinglish)**: Android `SpeechRecognizer` with live RMS amplitude tracking, **Kokoro Open TTS** remote streaming client (with caching, speed, format & preview), and automatic built-in Android TTS fallback.
- **Built-in Gemini AI (No API Key Needed)**: Powered by Firebase AI Logic (`gemini-4-hydrogen` with `gemini-3.5-flash-lite` automatic transient failover) and App Check attestation.
- **Encrypted AI Provider Vault**: Add **OpenAI**, **Anthropic**, **OpenRouter**, **Gemini API**, **Ollama (Local)**, or custom OpenAI-compatible endpoints. Keys are encrypted with **Android Keystore (AES-256-GCM)**, never logged, and decrypted in memory only.
- **Multi-Agent Command Center**: 11 core specialized agents plus custom natural-language agent creation, powered by a parallel DAG mission orchestrator.
- **Screen Understanding & Safe Android Control**: Zero-permission Android Photo Picker screenshot analysis via Gemini Vision, optional user-authorized **Accessibility Service** node reading/clicking/typing/scrolling, confirmation gates, Emergency Stop kill switch, and verified audit logs.
- **Tools & MCP Bridge**: Real clock/timezone, device/battery telemetry, deterministic safe calculator, browser search launcher, and HTTP MCP webhook caller.
- **Room Memory Vault**: Local persistent memory with search, categories, importance ratings, privacy pause toggle, and automatic `"remember ..."` / `"yaad rakh ..."` capture.

## Getting Started (For Founders)

1. Open the app on your Android phone or emulator.
2. Tap the **Arc-Reactor Orb** to speak or type directly — built-in Gemini AI works immediately with no API key setup.
3. Open **Core → AI Engine** or **Setup → Configure Vault** to add your own encrypted OpenAI, Anthropic, or OpenRouter API keys.
4. Open **Setup → Voice & Kokoro TTS** to pick **English**, **Hindi**, or **Hinglish**, or connect a remote Kokoro Open TTS server URL.
5. Open **Screen** to analyze any screenshot or optionally enable Android Accessibility Control.

## Architecture & Research Docs

- `ARCHITECTURE.md` — Clean Architecture / MVVM overview
- `REPOSITORY_ANALYSIS.md` & `REVERSE_ENGINEERING/` — Analysis of all 10 source repositories
- `ANDROID_PORTING_STRATEGY.md` — Desktop-to-Android API mapping
- `SECURITY_ARCHITECTURE.md` — Keystore, permission boundaries, and Emergency Stop
- `DEVELOPMENT_ROADMAP.md` — Full phased roadmap including future macOS companion

## License

Licensed under the MIT License. See [`LICENSE`](LICENSE).
