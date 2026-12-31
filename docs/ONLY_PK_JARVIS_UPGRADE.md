# ONLY PK · JARVIS AI OPERATING SYSTEM — upgrade notes

This document describes the in-place upgrade of `com.buddyapps.autoreply` into the full-screen ONLY PK JARVIS operating mode, while preserving the original auto-reply engine, provider stack and settings.

## Scope

- Existing auto-reply, notification listener, provider, contact-rule, memory and duplicate-prevention behavior is preserved.
- The original animated character engine was expanded rather than replaced.
- New full-screen mode, live voice loop, multimodal vision, file conversation engine and expanded settings were added.
- No API keys are stored or exposed by the app; they remain in the existing encrypted provider store.

## Architecture

### Full-screen mode
- `OnlyPkActivity` hosts the full-screen JARVIS HUD.
- `JarvisStageView` draws the background grid, orbital arcs, corner brackets and a 40-bar waveform driven by the real `SpeechRecognizer` RMS while listening.
- `AnimeAvatarView` renders the original character and all of its new states, including blinking, listening, thinking, speaking, lip-sync and reaction states.
- State changes flow through `AssistantBus` (`state`, `transcript`, `reaction`, `log` events). The avatar, stage, state chip and caption react to those events.
- TALK/Stop/Interrupt/Mute, character cycling, language cycling and Continuous ON/OFF are UI controls, not simulated actions.

### Live voice loop
- `AssistantVoice` wraps `SpeechRecognizer` and `TextToSpeech`.
- Recognition uses the configured language or automatic Devanagari detection; partial results are exposed.
- A readiness timeout of 6 seconds reports an error if the speech engine never becomes ready.
- On a result, `AssistantCore.ask` runs the shared brain; the reply is spoken through the multilingual TTS locale with Hindi/Bhojpuri/Hinglish fallbacks.
- With Continuous ON, listening resumes after the assistant finishes responding or when the turn completes without a reply.
- `stopListening()` now stops synchronously on the main thread, fixing a race that could destroy a recognizer immediately after starting it.

### Multimodal image input
- Gallery selection supports multiple images through `ClipData`.
- Camera capture uses the system camera and a MediaStore output URI; `WRITE_EXTERNAL_STORAGE` is requested only on Android 8.0–9.0 (`maxSdkVersion=28` in the manifest).
- `MediaIntelligence.visionAnswer` analyzes one image; `MediaIntelligence.visionAnswerMulti` sends multiple images and the question in one provider call.
- `MediaIntelligence.decodeUri` / `encodeBitmap` are now public so file handling can reuse the same safe bitmap read/scale path.

### File conversation engine
- `FilesActivity` is a dedicated multi-file screen with local extraction, previews, Summarize and Ask.
- `FileIntelligence.inspect` recognizes images, PDF, DOCX, XLSX and PPTX, and TXT/MD/CSV/JSON/XML.
- Text extraction uses only Android platform APIs: XMLPullParser for OOXML text parts and a small Deflate-based decoder for uncompressed PDF content streams.
- `FileIntelligence.answer` includes extracted text in the provider prompt and real image data for supported files; unreadable files are reported honestly.
- The URI path is also used for extension detection when a provider returns a display name without an extension.

### Settings and memory
- Assistant Settings now exposes conversation context / memory, memory turns (0, 2, 4, 8, 12, 20, 30), assistant language, personality (including `Jarvis`), continuous live conversation and history/reaction-log clearing.
- `AssistantCore` now guarantees that the current user question is present in provider history even when memory/context is off.
- The default language was restored to `Automatic` after UI tests.

### Executable quick commands
- Supported app launches, per-app auto-reply toggles, Wi-Fi/Bluetooth settings, dialer with a number, timer, battery/status/last reply, hide/show bubble, and stop.
- Requests such as "answer my call" or "record the call" are intentionally refused: the app does not secretly answer or record third-party calls.

## Verification performed
- Clean build: `bash /root/.agents/skills/android-app/build-apk.sh <project>` completed without Java errors.
- On-device diagnostics via `onlypk://diagnostics` (or Assistant Status → 🩺 Run Diagnostics) report **18/18 passed**:
  - synthetic PDF text extraction;
  - DOCX text extraction;
  - XLSX shared strings + cell extraction;
  - PPTX slide text extraction;
  - TXT/PDF/DOCX file-URI inspection;
  - Hindi/Bhojpuri/Nepali locale mapping;
  - Automatic Devanagari detection;
  - multilingual options;
  - six character styles;
  - Jarvis personality option;
  - battery quick command;
  - honest call-assistant refusal;
  - ReplyBrain sensitive-message skip and empty-message skip;
  - reply normalization and Hindi detection.
- UI smoke checks on the background display:
  - ONLY PK JARVIS mode opened with Astra, Automatic language and IDLE state.
  - Vision tab showed multi-image gallery and Camera controls.
  - File Conversation activity opened.
  - Status diagnostics showed the full 18/18 report.
- Live microphone testing could not be completed in the background test display because touch injection was cancelled; no crash was observed, and the readiness timeout was added specifically to surface a hung speech engine.

## Internal deep links
The main activity handles `android.intent.action.VIEW` links with scheme `onlypk`:
- `onlypk://jarvis`
- `onlypk://files`
- `onlypk://vision`
- `onlypk://settings`
- `onlypk://voice`
- `onlypk://reactions`
- `onlypk://commands`
- `onlypk://apps`
- `onlypk://history`
- `onlypk://status`
- `onlypk://diagnostics` (opens status and automatically runs diagnostics)

These links only open existing screens; they do not trigger recording, sending, calling or any other action.

## Known limitations
- Notification Access exposes only what the sending app puts in its notification.
- Private chat databases, Reels frames and voice-message audio bytes are not exposed.
- Native emoji/reaction actions are not available; the app uses real direct replies where supported and a Copy-emoji suggestion otherwise.
- Third-party call answering/recording is not implemented.
- The no-Gradle build does not include native document/vision SDKs; supported extraction uses platform/Java ZIP, XML and Deflate decoding only.
- Speech recognition/TTS depend on the device's system engines and may require network for some recognizer models.
