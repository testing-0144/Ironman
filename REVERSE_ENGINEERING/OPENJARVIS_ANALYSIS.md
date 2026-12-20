# OpenJarvis Repository Analysis

## 1. Overview & Architecture
OpenJarvis (https://github.com/open-jarvis/OpenJarvis) is a comprehensive open-source JARVIS-inspired desktop assistant framework integrating voice synthesis, system commands, and smart orchestration.

## 2. Core Modules & Directory Structure
- `orchestrator/`: Master agent decision loop.
- `tts/`: Speech synthesis pipeline integration.
- `system/`: OS-level command execution.

## 3. Key Algorithms & Internal Workflows
- **Voice-First Loop**: Continuous audio stream monitoring -> wake word detection -> STT -> LLM intent classification -> Tool execution -> TTS response.

## 4. Porting Assessment for Android
- **Directly Reusable Concepts**: JARVIS persona prompt engineering, audio pipeline synchronization.
- **Android Adaptation**: Rebuild audio pipeline using Android `AudioRecord` / `SpeechRecognizer` and Jetpack Compose floating orb UI.
