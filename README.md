<div align="center">

<!-- Animated Glowing Cyan-Blue Header Banner -->
<img src="https://capsule-render.vercel.app/api?type=waving&color=0:0B0D10,50:0284C7,100:00E5FF&height=200&section=header&text=KINETIX&fontSize=64&fontColor=F3F6FA&animation=fadeIn&fontAlignY=38&desc=Floating%20AI%20Multi-Step%20Voice%20Agent%20%26%20Hand-Gesture%20Android%20APK&descSize=18&descAlignY=62&descColor=BAE6FD" width="100%" alt="KINETIX Banner"/>

<br/>

[![Download APK](https://img.shields.io/badge/DOWNLOAD%20APK-v1.1.1-00E5FF?style=for-the-badge&logo=android&logoColor=0B0D10)](https://github.com/dixu-the-op-dev/Kinetix/raw/main/releases/Kinetix-v1.1.1-debug.apk)
[![Latest Release](https://img.shields.io/github/v/release/dixu-the-op-dev/Kinetix?style=for-the-badge&color=38BDF8&logo=github)](https://github.com/dixu-the-op-dev/Kinetix/releases/latest)
[![Kotlin](https://img.shields.io/badge/Kotlin-2.0.21-7F52FF?style=for-the-badge&logo=kotlin&logoColor=white)](https://kotlinlang.org)
[![Jetpack Compose](https://img.shields.io/badge/Jetpack%20Compose-Material%203-0284C7?style=for-the-badge&logo=jetpackcompose&logoColor=white)](https://developer.android.com/compose)
[![Android](https://img.shields.io/badge/Android-8.0%2B%20(API%2026--35)-30D158?style=for-the-badge&logo=android&logoColor=white)](https://developer.android.com)

<br/>

<p>
  <strong>KINETIX</strong> reimagines Android Voice Access with an <strong>iOS-inspired Liquid Glass UI</strong>, a morphing <strong>Dynamic Island voice bar</strong> featuring an animated <strong>24×24 pixel Jarvis mascot</strong>, autonomous multi-step control powered by <strong>Gemini (<code>AQ.</code> auth keys)</strong> or <strong>Groq (all free-tier models + live sync)</strong>, and a <strong>draggable &amp; resizable MediaPipe 21-point Hand-Gesture mini-tab</strong>.
</p>

<br/>

<a href="https://github.com/dixu-the-op-dev/Kinetix/releases/tag/v1.1.1"><strong>📦 Releases</strong></a>
&nbsp;&nbsp;•&nbsp;&nbsp;
<a href="#-features"><strong>✨ Features</strong></a>
&nbsp;&nbsp;•&nbsp;&nbsp;
<a href="#-ai-providers"><strong>🤖 AI Providers</strong></a>
&nbsp;&nbsp;•&nbsp;&nbsp;
<a href="#-hand-gestures"><strong>🖐️ Gestures</strong></a>
&nbsp;&nbsp;•&nbsp;&nbsp;
<a href="#-quick-setup"><strong>🚀 Quick Setup</strong></a>
&nbsp;&nbsp;•&nbsp;&nbsp;
<a href="#-architecture"><strong>🏗️ Architecture</strong></a>

</div>

---

## ✨ Features

| Feature | Description |
| :--- | :--- |
| 🏝️ **iOS Dynamic Island Voice Bar** | True OLED `#000000` morphing capsule that smoothly expands when listening, thinking, or executing — complete with a live 5-bar cyan equalizer & mini pixel Jarvis avatar. |
| 🤖 **24×24 Pixel Jarvis Mascot** | Pure Compose `Canvas` robot (zero GIF/video bloat) with 6 animated states: `IDLE`, `LISTENING` (RMS mouth equalizer), `THINKING`, `EXECUTING`, `SUCCESS`, and `ERROR`. |
| 🧠 **Autonomous Multi-Step Agent** | Reads compact visible Accessibility UI trees (passwords/OTP/CVV strictly stripped), plans next action via Gemini or Groq, and executes taps, typing, scrolling, and app launches. |
| 🖐️ **Resizable Hand-Gesture Mini-Tab** | Bottom-right frosted-glass floating camera window (`140×185dp` default, freely draggable & resizable `110×145dp` → `220×290dp`, persists bounds in DataStore) with crisp 21-point exoskeleton. |
| 🎙️ **Wake-Word Service** | Toggleable foreground mic service listening for `"Hey Kinetix"` (customizable) with phone-call auto-pause and subtle chime feedback. |
| 🎨 **iOS Liquid Glass Design** | Obsidian `#0B0D10` theme, specular hairline glass cards, inset grouped Settings headers, iOS `#30D158` pill toggles, and spring-animated floating pill navigation bar. |
| 🔒 **Privacy & Security First** | Hardware-backed `EncryptedSharedPreferences` (Android Keystore) for API keys, backup exclusion rules, strict UI-tree sanitization, and floating `Confirm / Cancel` safety banner for payments/deletions/sends. |
| ⚡ **Low-RAM Discipline** | CameraX `320×240`, `STRATEGY_KEEP_ONLY_LATEST`, configurable FPS cap (`15 / 24 / 30`), auto-pause on screen off, GPU-composited animations tuned for ~3 GB RAM devices. |

---

## 🤖 AI Providers

Switch between **Gemini** and **Groq** anytime inside **Settings**:

### 🔷 Google Gemini (New `AQ.` Auth Keys + Live Sync)
- Sends keys via the official **`x-goog-api-key`** HTTP header (no key in URL query strings).
- Works with **new Google AI Studio `AQ.` authorization keys** and restricted `AIza` keys.
- Tap **Sync** in Settings to fetch all live `generateContent` models directly from Google AI Studio.
- Pre-populated active models:
  - `gemini-3.5-flash-lite` *(default — fast & free-tier friendly)*
  - `gemini-3.8-flash`
  - `gemini-helium`
  - `gemini-3.5-flash`
  - `gemini-3.1-flash-lite`
  - `gemini-4-neon`
  - `gemini-4-carbon`

### ⚡ Groq Console (All Free-Tier Models + Live Sync)
- Tap **Sync** in Settings to fetch every active chat/reasoning model enabled on your Groq account live from `GET /openai/v1/models`.
- Pre-populated models:
  - `openai/gpt-oss-120b` *(default)*
  - `openai/gpt-oss-20b`
  - `qwen/qwen3.8-27b`
  - `qwen/qwen3-32b`
  - `llama-3.3-70b-versatile`
  - `llama-3.1-8b-instant`
  - `meta-llama/llama-4-scout-17b-16e-instruct`
  - `meta-llama/llama-4-maverick-17b-128e-instruct`
  - `deepseek-r1-distill-llama-70b`
  - `gemma2-9b-it`
  - `mixtral-8x7b-32768`

---

## 🖐️ Hand Gestures

Powered by **MediaPipe 21-point Hand Landmarker** (`hand_landmarker.task` bundled right inside the APK — works out of the box):

| Gesture | Landmarks | Action |
| :--- | :--- | :--- |
| **Index Move** | `8` | EMA-smoothed floating cyan cursor dot |
| **Pinch** | `4` ↔ `8` | Tap at cursor (`450ms` cooldown + cyan ripple) |
| **Pinch Hold** | `4` ↔ `8` (`600ms`) | Long press |
| **2-Finger Up / Down** | `8, 12` `Δy` | Scroll page ↑ / ↓ (`500ms` cooldown) |
| **Open Palm Hold** | All extended (`700ms`) | System Back |
| **Closed Fist** | All curled | Media Play / Pause |

---

## 🏗️ Architecture

```mermaid
flowchart LR
    U["Voice / Text / Wake Word"] --> W["WakeWordService"]
    W --> O["AgentOrchestrator"]
    O --> A["KinetixAccessibilityService"]
    A --> C["UiTreeCompactor (strips OTP/PIN/Password)"]
    C --> P{"AiPlannerClient"}
    P -->|x-goog-api-key| G["Gemini API (AQ. / AIza)"]
    P -->|Bearer| Q["Groq API (All Free Models)"]
    G --> S["SensitiveActionGuard"]
    Q --> S
    S --> D["OverlayController (Dynamic Island + Mini-Tab)"]
    S --> A
    CAM["CameraX 320x240"] --> MP["MediaPipe HandLandmarker (21-pt)"]
    MP --> GC["GestureClassifier"]
    GC --> A
    O --> R["Room DB History"]
```

---

## 🚀 Quick Setup

1. **Download & Install** the latest APK from [Releases](https://github.com/dixu-the-op-dev/Kinetix/releases/latest) *(Android 8.0+ / API 26–35)*.
2. **Add your API Key** in **Settings → AI Provider**:
   - **Gemini:** Paste your `AQ.…` key from [Google AI Studio](https://aistudio.google.com/apikey) and tap **Test**.
   - **Groq:** Paste your `gsk_…` key from [Groq Console](https://console.groq.com/keys), tap **Sync** to pull live models, and tap **Test**.
3. **Grant Permissions** under **Settings → System & Permissions**:
   - `Accessibility Service` *(enables UI reading, gesture taps & preferred overlay host)*
   - `Microphone` & `Camera`
   - `Display Over Other Apps` & `Notifications`
4. Toggle **Wake Word Detection** (`"Hey Kinetix"`) and **Floating Gesture Mini-Tab**!

---

## 🛠️ Build from Source

```bash
git clone https://github.com/dixu-the-op-dev/Kinetix.git
cd Kinetix
gradle testDebugUnitTest assembleDebug
# APK -> app/build/outputs/apk/debug/app-debug.apk
```

---

<div align="center">
  <img src="https://capsule-render.vercel.app/api?type=waving&color=0:00E5FF,50:0284C7,100:0B0D10&height=90&section=footer" width="100%" alt="Footer"/>
  <sub>Built with ❤️ in Kotlin &amp; Jetpack Compose • <strong>KINETIX v1.1.0</strong></sub>
</div>
