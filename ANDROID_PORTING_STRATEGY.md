# Android Porting Strategy

## Porting Matrix
- **Voice Assistant**: Rebuilt in Kotlin using Coroutines, AudioRecord, and streaming APIs.
- **Screen Understanding**: Rebuilt using `MediaProjection` + OCR + Vision LLM API grounding.
- **Agent Orchestration**: Rebuilt using lightweight Kotlin state machine DAGs.
- **Browser & App Control**: Rebuilt using Android Accessibility Service and Intent dispatching.
- **TTS Engine**: Hybrid architecture supporting local Android TTS and remote Kokoro Open TTS streaming endpoints.
- **Memory**: Room Database + secure encrypted storage.
