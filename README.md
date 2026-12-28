# Little Red's Big Studio (Native Android)

Native Kotlin + Jetpack Compose Android rebuild of **Little Red's Big Studio** for **Little Red Big Smile (Red)** — built around an obsidian black and crimson red visual system, free-first routing, real Buddy AI reasoning, private knowledge preservation, and self-healing diagnostics.

- **Creator YouTube Channel:** https://m.youtube.com/channel/UCESaIz5i9XJ1pGk7OV_l28g
- **Package Name:** `com.littleredbigstudio`
- **Target Baseline:** Android 7.0+ (API 24–36), optimized for Samsung Galaxy A12 (SM-A125F, Android 12)

## Implemented Architecture

- **Buddy AI (Firebase AI Logic + App Check):** Real streaming chat, original lyrics, structured JSON storyboards, YouTube Partner Programme release kits, and multimodal image inspection using `gemini-4-hydrogen` (`ThinkingLevel.LOW`) with split-timeout failover to `gemini-3.5-flash-lite` (`ThinkingLevel.MINIMAL`). Zero client API keys; no billing required for these core models.
- **Red's Ways Of Thinking (Private Layer):** All **38 verbatim entries** are preserved untouched at the repository root (`/Red's Ways Of Thinking` and `/ziAnBw1A (1).txt`) and bundled privately in `app/src/main/assets/reds_ways_of_thinking_private.txt`. `RedThinkingEngine` retrieves relevant entries with strict epistemic framing (fact vs inference vs creative interpretation vs uncertainty vs Red's perspective). Raw entries are never exposed in ordinary user UI or diagnostics.
- **Free Live Web Research:** OkHttp client calling DuckDuckGo Instant Answer API with Wikipedia OpenSearch fallback — clickable source URLs and explicit provenance labels; never fabricates results.
- **Red Default Voice Architecture:** `BuddyVoiceManager` keeps `Red` as the default profile, chunks long replies on sentence boundaries so Android TTS speaks complete responses without truncation, and honestly labels device TTS as a fallback when external cloned voice runners (`Qwen3-TTS`, `Chatterbox`, `Applio/RVC`, `Seed-VC`) are not rendering audio directly.
- **Unified Isolated Projects & Backup:** Create, rename, switch, delete, export verified JSON backups (SAF `CreateDocument`), and restore verified JSON backups (SAF `OpenDocument`). Each project isolates its own lyrics, audio references, mix edits, storyboard, aspect ratio, YouTube release kit, and artifacts.
- **Audio Workshop (Mix):** Non-destructive Undo/Redo checkpoints, Red's QRange controls, stereo pan, 3-band EQ, Fade In/Out, and stem faders alongside external Demucs launching. Session controls persist locally; offline DSP mastering/bouncing is honestly labeled as requiring external runners or a DAW.
- **Video & YouTube Workspace:** Aspect ratio selector (`16:9`, `9:16`, `1:1`), structured Buddy AI storyboard generation (with clearly labeled offline template fallback), editable YouTube titles/descriptions/tags/hook script/thumbnail brief, and open Wan 2.2 / Z-Image routes.
- **Self-Healing & Owner-Only Control Center:** Salted SHA-256 local Owner PIN gate protecting System Health Dashboard, circuit breaker reset, config rollback checkpoints, AI Brain integrity status (`38/38`), Voice Management, Failover Policy Matrix (blocking singing→speech, video→still, search→fabricated, song→loop), and redacted event log.

## Honest Scope & Free-First Limits

- Heavy GPU inference (singing voice conversion, RVC training, vocal stem separation, full music generation, AI video rendering) cannot run locally on mobile CPU and currently launches verified free/open external browser runners (Hugging Face Spaces / Colab).
- Optional cross-device account sync (`SupabaseRepository`) requires `SUPABASE_URL` and `SUPABASE_PUBLISHABLE_KEY` in `.env` or AI Studio Secrets; local Studio projects and Buddy AI work without it.
- Release distribution to Google Play requires Red's own release upload keystore and Play Console signing configuration.

## Build & Verify

Provide `app/google-services.json` locally or set `ANDROID_GOOGLE_SERVICES_JSON_BASE64` in GitHub Actions before running Android builds.

Every successful **Android CI** run uploads an installable debug APK as the `little-reds-big-studio-debug-<commit>` artifact for 14 days. Open the run in **Actions**, scroll to **Artifacts**, and download the ZIP; extract it and open `app-debug.apk` on your Android device. Approve installation from that source if Android prompts you. Debug builds use CI Firebase placeholders unless the repository secret is configured, so cloud sign-in/sync may not work.

```bash
./gradlew :app:testDebugUnitTest
./gradlew :app:assembleDebug
```

## Publishing a Signed APK

The **Android APK Release** workflow builds and signs a release APK, then attaches it to a GitHub Release. Before running it, add these repository Actions secrets:

- `ANDROID_RELEASE_KEYSTORE_BASE64`: base64-encoded release keystore
- `ANDROID_RELEASE_KEYSTORE_PASSWORD`
- `ANDROID_RELEASE_KEY_ALIAS`
- `ANDROID_RELEASE_KEY_PASSWORD`
- `ANDROID_GOOGLE_SERVICES_JSON_BASE64`: base64-encoded `app/google-services.json`

Run the workflow manually with a tag matching `versionName` in `app/build.gradle.kts` (currently `v1.0.0`). The signing key and Firebase configuration are written only to the ephemeral runner and are not committed.
