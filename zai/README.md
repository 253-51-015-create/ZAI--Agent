# ZAI v1.1 — lightweight Android voice+chat agent

Light (~3 MB APK, no heavy ML models). Wake word, Bangla/English/Banglish STT,
on-screen control, calls/messages, and an LLM brain for open conversation when
internet is available. Replies are **text** in the ZAI chat screen (no TTS).

## What's new in v1.1
- Removed Vosk entirely → no model downloads, tiny APK
- LLM brain (any OpenAI-compatible API: OpenAI / Groq / OpenRouter)
- Banglish → Bangla transliteration when typing messages
- Text replies in a chat UI; you can also type commands

## Full setup & APK build

### Option A — Android Studio (easiest)
1. **Download this project** (the zip below) and unzip it.
2. Install **Android Studio**: https://developer.android.com/studio
3. Open Android Studio → **Open** → select the unzipped `zai` folder.
4. Wait for Gradle sync (first time downloads ~2 GB of SDK — one-time).
5. Menu **Build ▸ Build App Bundle(s) / APK(s) ▸ Build APK(s)**.
6. Click "locate" in the popup → you get `app/build/outputs/apk/debug/app-debug.apk`.
7. Copy that APK to your phone → tap it → allow "install from unknown sources" → install.

### Option B — GitHub Actions (no PC software)
1. Create a free GitHub account → new repository → upload all `zai/` files.
2. Add this file as `.github/workflows/build.yml`:
```yaml
name: Build APK
on: [push]
jobs:
  build:
    runs-on: ubuntu-latest
    steps:
      - uses: actions/checkout@v4
      - uses: actions/setup-java@v4
        with: { distribution: temurin, java-version: '17' }
      - uses: android-actions/setup-android@v3
      - run: chmod +x ./gradlew && ./gradlew assembleDebug
      - uses: actions/upload-artifact@v4
        with: { name: zai-apk, path: app/build/outputs/apk/debug/app-debug.apk }
```
3. Push → Actions tab → wait ~5 min → download the `zai-apk` artifact.
4. Copy APK to phone and install.

> Note: the zip doesn't include `gradlew`/`gradle-wrapper.jar`. If building with
> Option B, run `gradle wrapper` once locally, or use Option A (Android Studio
> generates the wrapper automatically on first sync).

### On the phone (first launch)
1. Open **ZAI** app.
2. Tap **⚙ Permissions** → allow microphone, contacts, phone + enable ZAI in Accessibility settings.
3. (Optional) Tap **🧠 LLM settings** → paste an API key:
   - Free option: Groq (console.groq.com, free key) → URL `https://api.groq.com/openai/v1`
   - OpenAI: platform.openai.com → URL `https://api.openai.com/v1`
4. Tap **▶ Start ZAI service**.

### Disable battery optimization for ZAI
Settings ▸ Apps ▸ ZAI ▸ Battery ▸ **Unrestricted** — required for always-on listening.

## How to use
```
"ZAI"                          → wakes (session stays open for follow-ups)
"open whatsapp" / "watsap khul"→ opens app
"call ammu"                    → dials contact
"search best biryani near me"  → web search
"find file invoice"            → lists matching files
"whatsapp message to rafi saying kemon acho"  → types "কেমন আছো" in WhatsApp
"scroll down" / "niche jao"    → scrolls the screen
"tap play"                     → taps that button
"set alarm 7 30"               → sets alarm
"what's the weather today?"    → answered by LLM (any question, any topic)
"shut zai" / "so jao"          → ZAI sleeps
```
No internet? Device actions still work; open chat questions need internet + key.

## Project layout (11 source files only)
```
app/src/main/java/com/zai/agent/
├── ZaiApp.kt                        — app + event bus
├── MainActivity.kt                  — chat UI + permissions + LLM key
├── core/Resolver.kt                 — apps/contacts/files/actions + chat intents
├── core/Banglish.kt                 — Banglish→Bangla transliteration
├── llm/LlmBrain.kt                  — OpenAI-compatible brain
├── agent/ZaiAccessibilityService.kt — on-screen hands
├── agent/CommandRouter.kt           — intent routing + LLM fallback
└── agent/ZaiForegroundService.kt    — always-on mic + wake/session logic
```

## Notes on Bangla recognition
Bangla/English STT uses Google's speech service on the phone (needs internet,
which is also what powers the LLM). It handles spoken Bangla, English, and
Banglish accents well. The old nonexistent `vosk-model-small-bn-0.3` was
replaced by this approach — nothing to download.
