# Freefall Repository Analysis

## 1. Overview & Architecture
Freefall (https://github.com/walidboulanouar/freefall) is a desktop-oriented computer use and screen-understanding automation framework designed to interact with GUI applications via screenshots, OCR, and coordinate-based mouse/keyboard actions.

## 2. Core Modules & Directory Structure
- `vision/`: Screenshot capture and visual analysis pipelines.
- `automation/`: PyAutoGUI and OS-level input simulation bindings.
- `agents/`: Vision-language model (VLM) prompting for UI element grounding.

## 3. Key Algorithms & Internal Workflows
- **Screen Understanding Loop**: Captures desktop screen -> sends to VLM (e.g., GPT-4o / Claude 3.5 Sonnet) -> parses bounding box coordinates -> performs click/type actions.

## 4. Porting Assessment for Android
- **Directly Reusable Concepts**: Prompt engineering for UI grounding, coordinate normalization logic.
- **Android Adaptation**: Desktop PyAutoGUI cannot run on Android. Must replace with Android Accessibility Service (`AccessibilityNodeInfo`), `MediaProjection` API for screen capture, and modern Android gesture injection (`AccessibilityService.dispatchGesture`).
