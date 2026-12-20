# Android Reverse Engineering & Compatibility Report

## Overview
Evaluating how desktop-centric automation and agent frameworks map to Android OS security and API boundaries.

## Key Findings
1. **OS Automation**: Desktop OS libraries (`pyautogui`, `selenium`, `playwright`) cannot execute natively on Android due to sandboxing.
2. **Android Equivalents**: 
   - Screen Capture: `MediaProjection` API.
   - GUI Interaction: Android Accessibility Service (`AccessibilityNodeInfo` & gesture dispatch).
   - Audio Pipeline: `AudioRecord`, `SpeechRecognizer`, and `TextToSpeech` / remote Kokoro streaming.
   - Persistence: Room Database with FTS and encrypted secure preferences.
