# Only PK Reply (Auto Reply)

Android app (`com.buddyapps.autoreply`) that sends AI-powered auto-replies to incoming messages on WhatsApp, Messenger, Facebook, Instagram, Threads, TikTok, Muse and SMS. Replies go through each app's notification direct-reply action, so no account login or WhatsApp API is needed.

## Download

- Direct APK: [`autoreply-v2.1.apk`](autoreply-v2.1.apk) (version 2.1, versionCode 5, Android 8.0+)
- Or install from [GitHub Releases](https://github.com/onlyprimepk/only-pk-reply/releases/latest).

## Features

- Continuous two-way replies with per-contact conversation memory and duplicate-message protection.
- Hinglish / Hindi / English understanding with short, human-like replies.
- Per-app ON/OFF switches, per-chat **Stop / Resume**, and global auto-reply toggle.
- Multi-provider AI: Gemini, OpenAI, Anthropic, DeepSeek, OpenRouter or any OpenAI-compatible endpoint, with primary/fallback failover.
- API keys encrypted on-device; nothing is hardcoded.
- Sensitive-message blocking (OTP, passwords, bank details, emergencies) and configurable personality, delay and reply length.
- Optional manual approval with Send / Skip / Stop chat actions.
- Built-in simulator to test replies without waiting for a real message.

## Build

This project is set up for the on-phone Android toolchain (`aapt2`, `d8`, `apksigner`) and has no Gradle dependency:

```bash
bash /root/.agents/skills/android-app/build-apk.sh autoreply
```

The APK is written to `autoreply/build/app.apk`.

## Structure

- `java/com/buddyapps/autoreply/AutoReplyService.java` — notification listener and reply pipeline.
- `java/com/buddyapps/autoreply/ReplyBrain.java` — safety checks, memory, AI/template reply logic.
- `java/com/buddyapps/autoreply/ai/` — provider presets, encrypted key storage, HTTP client.
- `java/com/buddyapps/autoreply/data/` — conversation memory, contact rules.
- `java/com/buddyapps/autoreply/*Activity.java` — dashboard, settings, provider setup, permissions.
