# IRONMAN Architecture Specification

## Architecture Overview
IRONMAN follows a Clean Architecture and MVVM pattern in Kotlin with Jetpack Compose:
- **Presentation Layer**: Jetpack Compose UI, floating AI orb overlay, voice waveform animations, chat interface.
- **Domain / Agent Layer**: Multi-agent orchestrator, specialized agent runners (Research, Browser, Coding, Android Control, Voice, Memory).
- **Data / Infrastructure Layer**: Retrofit/Ktor API clients for OpenAI, Gemini, Anthropic, OpenRouter, Ollama, Kokoro TTS; Room Database for persistent memory; Android Accessibility & MediaProjection services for device automation.
