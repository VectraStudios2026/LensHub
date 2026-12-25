# LensHub — M08T AI Glasses Companion & Multi-Device PTT Hub

A custom Android replacement app + zero-install Companion Web Client for `M08T` ("Hey Lens") AI Glasses, featuring simultaneous multi-device audio listening and selective per-device Push-to-Talk (PTT) microphone routing.

## What's Inside This Package

- **`LensHub-v1.0.0.apk`** — Ready-to-install Android APK (Android 8.0+ / API 26+, optimized for phones & foldables like Samsung Galaxy Z Fold).
- **`web-client/index.html`** — Standalone copy of the Companion Web Client (also embedded inside the Android app and served automatically over Wi-Fi).
- **`source/android/`** — Full Kotlin + Jetpack Compose Android Studio / Gradle source code.

## Quick Start

### 1. Install the Android App
1. Copy `LensHub-v1.0.0.apk` to your Android phone/tablet.
2. Tap the APK in your file manager and allow "Install unknown apps" if prompted.
3. Open **LensHub** and grant Bluetooth & Microphone permissions.

### 2. Connect Your M08T AI Glasses
1. Pair `M08T_F2B7` to your phone in Android Bluetooth Settings (for audio/mic).
2. In LensHub, open the **Glasses** tab and tap **BLE Scan** to connect over BLE and read battery level & GATT services.
3. If your firmware uses custom GATT UUIDs or hex command frames for shutter/video/Wi-Fi sync, customize them under **Me -> M08T BLE Protocol Mapper**.

### 3. Connect Multiple Devices & Use Push-to-Talk (PTT)
1. Open the **Hub & PTT** tab in LensHub and note the local Hub URL (e.g., `http://192.168.1.42:8765`).
2. On any other device on the same Wi-Fi network or phone hotspot (PC/laptop, second phone, tablet, or radio/BT bridge), open that URL in Chrome/Edge/Safari.
3. Enter a device name, choose its category, and click **Connect & Stream Audio to Glasses**.
4. **Listen to All**: You will hear all connected, unmuted devices mixed together in your glasses, with individual volume sliders and mute buttons.
5. **Talk to One**: Hold **HOLD PTT** on any device card—or select a device and hold the bottom **Master PTT** bar or your phone's **Volume Down** key—to route your glasses microphone *exclusively* to that device while remaining muted to all others.

### 4. Configure AI Features (Optional)
- Open **Me -> AI Provider** to enter your own **Google Gemini** or **OpenAI** API key for live Voice Assistant, Smart Image Recognition, and AI Translation.
- If left blank, the app automatically runs in **Offline Demo Fallback** mode.
