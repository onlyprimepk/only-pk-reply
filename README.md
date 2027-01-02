# OnlyPK Auto Reply

Android app (`com.buddyapps.autoreply`) that sends AI-powered auto-replies to incoming messages on WhatsApp, Messenger, Facebook, Instagram, Threads, TikTok, Muse and SMS. Replies go through each app's notification direct-reply action, so no account login or WhatsApp API is needed.

## Download

- Direct APK: [`autoreply-v3.5.3.apk`](autoreply-v3.5.3.apk) (version 3.5.3, versionCode 19, minSdk 26, targetSdk 36)
- Previous APKs preserved: [`autoreply-v3.5.2.apk`](autoreply-v3.5.2.apk), [`autoreply-v2.1.apk`](autoreply-v2.1.apk)
- Or install from [GitHub Releases](https://github.com/onlyprimepk/onlyprimepk/releases/latest).

## Features

### Auto-reply (original, preserved)
- Continuous two-way replies with per-contact conversation memory and duplicate-message protection.
- Personal, casual conversational replies with automatic language matching for Hindi, English, Nepali, Bhojpuri, Hinglish and Roman Hindi / Roman Nepali.
- Central system prompt shared across all providers and fallbacks; per-sender and per-platform conversation context, reply length, emoji usage and honest AI disclosure.
- Per-app ON/OFF switches, per-chat **Stop / Resume**, global auto-reply toggle, sensitive-message blocking and optional manual approval.

### Multi-provider AI
- Gemini, OpenAI, Anthropic, DeepSeek, OpenRouter or any OpenAI-compatible endpoint, with primary/fallback failover.
- API keys are encrypted on-device; nothing is hardcoded.

### ONLY PK · JARVIS MODE (full-screen)
- Full-screen JARVIS-style HUD with the central original animated character, reactive grid/aurora/orbits and a real RMS waveform while listening.
- Six selectable original character styles: Nova (Anime Girl), Astra (Futuristic Holo), Kai (Anime Boy), Mira (Cute Companion), Orion (Pro JARVIS), Riya (Hinglish Assistant).
- 18 character states: idle, blink, listen, think, speak, lip-sync, greeting, farewell, curious, serious, confused, celebrating and emotion-driven states.
- Live voice conversation: mic, speech recognition, text-to-speech, partial results, Stop / Interrupt / Mute, continuous listen again, real RMS waveform and voice replies. Recognition start is now bounded with a timeout; a missing mic permission is reported instead of hanging.
- Multilingual assistant language settings: Automatic (Devanagari detection), Hindi, English, Hinglish, Bhojpuri, Nepali and the other supported system languages.
- Human-like configurable personality, including a new `Jarvis` personality option; the ONLY PK voice system prompt explicitly requires natural, honest replies and forbids claiming actions that were not actually performed.

### Multimodal image input
- Gallery can select multiple images; each image is read, downsampled, and sent as a real vision message.
- A Camera button captures through the system camera using a MediaStore output URI (with storage permission handling only on Android 8.0–9.0).
- Multiple images are analysed together; unreadable images are reported honestly instead of being silently dropped.

### File conversation engine
- PDF, TXT, MD, CSV, JSON, XML, DOCX, XLSX and PPTX are extracted locally with Android platform APIs only.
- Text is parsed from OOXML parts; PDF text streams are inflated and decoded; images are passed to the configured vision provider.
- Files are listed with extracted preview, and Ask / Summarize sends only readable content and real image data to the configured provider. Unsupported formats are reported.

### Existing dashboards, settings and controls
- Assistant dashboard with Chat, Voice, Vision, Files, Reactions, Commands, Apps, Status and History tabs.
- Assistant Settings includes continuous live conversation, language, personality, memory turns, conversation context, media privacy, history and reaction-log clearing.
- Quick commands execute real actions: open/launch supported apps, toggle per-app auto-reply, open Wi-Fi/Bluetooth settings, dial a number, set a timer, battery/status/last reply, hide/show bubble, and stop. Unimplemented third-party call behavior is explicitly refused rather than faked.

### Verification
- On-device diagnostics run through the Assistant Status tab or `onlypk://diagnostics`; they check PDF/DOCX/XLSX/PPTX/TXT extraction, locale mapping, character/personality options, quick commands and existing ReplyBrain safety. Current report: **18/18 passed**.
- Internal deep links: `onlypk://jarvis`, `onlypk://files`, `onlypk://vision`, `onlypk://settings`, plus tab links for voice/reactions/commands/apps/history/status. These are for automation/shortcuts and only open existing screens.

## Build

This project is set up for the on-phone Android toolchain (`aapt2`, `d8`, `apksigner`) and has no Gradle dependency:

```bash
bash /root/.agents/skills/android-app/build-apk.sh onlyprimepk
```

The APK is written to `onlyprimepk/build/app.apk`.

## Structure

- `java/com/buddyapps/autoreply/` — main dashboard, settings, providers, permission, contacts and reply engine.
- `java/com/buddyapps/autoreply/ai/` — provider presets, encrypted key storage, HTTP client.
- `java/com/buddyapps/autoreply/data/` — conversation memory, contact rules.
- `java/com/buddyapps/autoreply/assistant/` — full-screen ONLY PK JARVIS mode, HUD stage, animated character, voice, media intelligence, file conversation, reactions, adapters, dashboard and settings.

## Known limitations

Android Notification Access only exposes what the sending app puts in its notification. Private chat databases, Reels video frames, voice-message audio and native tap-back reaction buttons are not available to third-party apps; emoji reactions therefore go through a real direct-reply `RemoteInput` when one exists, otherwise a Copy suggestion is shown.
Speech recognition and TTS depend on the device's system engines; on-device mic tests must be run on a real foreground display because the background test display could not inject touches.
No-Gradle build constrains native SDKs; supported extraction uses platform/Java ZIP, XML and Deflate decoding only.
