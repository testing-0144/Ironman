# Kokoro Open TTS Repository Analysis

## 1. Overview & Architecture
Kokoro Open TTS (https://github.com/OpenTTSGroup/kokoro-open-tts) is a community-driven server deployment wrapper for Kokoro TTS offering REST and WebSocket APIs for streaming audio generation.

## 2. Core Modules & Directory Structure
- `server/`: FastAPI / gRPC server wrappers.
- `api/`: REST endpoints for text synthesis and voice selection.

## 3. Key Algorithms & Internal Workflows
- **Streaming Audio Pipeline**: Chunked text generation converted to audio stream chunks sent over HTTP/WebSocket.

## 4. Porting Assessment for Android
- **Directly Reusable Concepts**: API contract, WebSocket audio streaming protocol.
- **Android Adaptation**: Kotlin Retrofit / Ktor client integrating with Kokoro Open TTS streaming server endpoints for zero-latency voice responses.
