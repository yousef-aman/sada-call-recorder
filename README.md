<div align="center">

# Sada · صدى

**Every call has an echo.**

[العربية](README.ar.md) · English

[![Download APK](https://img.shields.io/badge/Download-APK-2ea44f?style=for-the-badge&logo=android&logoColor=white)](https://github.com/yousef-aman/sada-call-recorder/releases/latest)

[![License](https://img.shields.io/github/license/yousef-aman/sada-call-recorder?color=blue)](LICENSE)
[![Android 13+](https://img.shields.io/badge/Android-13%2B-3DDC84?logo=android&logoColor=white)](#requirements--limitations)
[![Latest release](https://img.shields.io/github/v/release/yousef-aman/sada-call-recorder?include_prereleases)](https://github.com/yousef-aman/sada-call-recorder/releases/latest)
[![Downloads](https://img.shields.io/github/downloads/yousef-aman/sada-call-recorder/total?color=2ea44f)](https://github.com/yousef-aman/sada-call-recorder/releases)
[![CI](https://github.com/yousef-aman/sada-call-recorder/actions/workflows/ci.yml/badge.svg)](https://github.com/yousef-aman/sada-call-recorder/actions/workflows/ci.yml)
[![Get it on Obtainium](https://img.shields.io/badge/Obtainium-add%20app-7b4fd0)](obtainium://add/https://github.com/yousef-aman/sada-call-recorder)
[![GitHub stars](https://img.shields.io/github/stars/yousef-aman/sada-call-recorder?style=social)](https://github.com/yousef-aman/sada-call-recorder/stargazers)

</div>

Sada is an Android 13+ call recorder that automatically records **both sides** of regular phone calls. It needs no root, no Shizuku and no computer after a one-time setup. Everything stays on your phone: no accounts, no analytics, no internet access needed.

> **Beta.** Version 1.0.0-beta.1 is the first public release and has only been tested on one device so far. See [Compatibility](#compatibility).

## Features

- 🎙️ Automatic recording of incoming and outgoing calls
- ⚖️ Per-channel voice balancing so your voice and theirs end up at a similar loudness (one real call went from a 23 dB gap to 3 dB)
- 🎧 Stereo files with your voice on the left and theirs on the right, AAC `.m4a`, about 0.5 MB per minute
- 📅 Recordings grouped by day, with contact names from the call log and Arabic-aware search
- ▶️ Player with 1×, 1.5× and 2× speeds
- 📊 Who-spoke-when timeline, and the option to listen to one side only
- 🗣️ Who-talked-more percentage, with a playful line
- 🗓️ Sada Monthly: a shareable card with your month in numbers (hours, calls, longest call, chattiest day), with no names or phone numbers on it
- 📥 Import earlier recordings from `Recordings/Sada`, for example after reinstalling
- 💾 Free space shown as the hours of calls it can still hold
- 🏃 A marathon badge on calls of an hour or more, and milestones as your library grows
- ✨ Animated splash screen
- 🔒 Optional fingerprint lock (the screen is also protected with `FLAG_SECURE`)
- ⚡ Quick Settings tile to toggle auto-recording
- 🎨 Material You themed icon
- 🌍 English and Arabic UI, with a per-app language setting
- 📴 Fully offline: files stay on the device in `Recordings/Sada`

## Screenshots

<table>
  <tr>
    <td align="center"><img src="docs/screenshots/en/list.png" width="220" alt="Recordings list"><br>Recordings</td>
    <td align="center"><img src="docs/screenshots/en/player.png" width="220" alt="Player"><br>Player</td>
    <td align="center"><img src="docs/screenshots/en/settings.png" width="220" alt="Settings"><br>Settings</td>
    <td align="center"><img src="docs/screenshots/en/setup.png" width="220" alt="Setup"><br>Setup</td>
  </tr>
</table>

## How it works

Android only lets system apps, or the `shell` identity, capture call audio. Sada gets the `shell` identity by itself:

1. You pair Sada once with Android's built-in **Wireless debugging** by typing a 6-digit code into Sada's notification.
2. Sada connects to your phone's own `adbd` and starts a small, persistent **recording engine** as `shell`. Audio capture uses the bundled scrcpy-server, and the ADB pairing code is ported from Shizuku.
3. The engine lives until the next reboot. After a boot, or once Wi-Fi connects, Sada turns Wireless debugging on for a few seconds, restarts the engine, and turns it off again.
4. The app and the engine talk over Binder, so another app cannot command the engine.

```mermaid
flowchart LR
    A[Sada app] -- "pair once (6-digit code)" --> B[adbd on your phone]
    A -- "start engine" --> B
    B --> C["Recording engine (shell)"]
    C -- "call audio via scrcpy-server" --> D[(Recordings/Sada)]
    A <-- "Binder" --> C
```

## Install

- **GitHub Releases:** open the [Releases page](https://github.com/yousef-aman/sada-call-recorder/releases) and download `sada-<version>.apk` from **Assets** under the newest release. A `.sha256` file is published next to it.
- **Obtainium:** [add Sada to Obtainium](obtainium://add/https://github.com/yousef-aman/sada-call-recorder) to get updates straight from GitHub Releases. If the link does not open, paste `https://github.com/yousef-aman/sada-call-recorder` into Obtainium manually.
- **IzzyOnDroid:** planned, not available yet.

Play Protect may warn you when installing an APK from outside Google Play. Choose **Install anyway** (or **Don't send**).

## Setup

Sada walks you through these five steps on first launch.

1. **Permissions.** Grant the permissions Sada asks for (phone state, call log and contacts for names, notifications).
2. **Battery optimization.** Exempt Sada so Android does not stop it while the app is closed.
3. **Developer options and USB debugging.** Open *Settings > About phone > Software information* and tap **Build number** seven times. Then open *Settings > Developer options* and turn on **USB debugging**. It must stay on.
4. **Pairing.** Open *Settings > Developer options > Wireless debugging*, tap the words (not just the switch) to open its page, turn it on, and tap **Pair device with pairing code**. A 6-digit code appears. In Sada tap **Start pairing** and type the code into Sada's notification.
5. **Start the engine.** Tap **Start** in Sada. It starts the engine in about two seconds and turns Wireless debugging off again. If Android asks *Allow wireless debugging on this network?*, choose **Always allow**.

Tip: in Developer options, enable **Disable adb authorization timeout**. Otherwise the pairing can expire after 7 days without use.

## Requirements & limitations

- Android 13 or newer (minSdk 33), arm64 devices only.
- **Developer options and USB debugging must stay enabled.** The engine runs inside adbd's process group, so if adbd stops, the engine stops. Once Sada has `WRITE_SECURE_SETTINGS` it re-enables USB debugging itself.
- Wi-Fi is needed once after each reboot to start the engine. A network can be marked **Always allow** for wireless debugging.
- Regular phone calls only. WhatsApp and other VoIP calls are not recorded.
- Some vendors may block call audio. Please [report your device](#compatibility).

> **Legal notice.** Recording laws differ by country and region, and many require the consent of everyone on the call. You are responsible for using Sada lawfully. The author accepts no liability for misuse.

## FAQ

**Do I need root?**
No.

**Do I need Shizuku?**
No. Sada pairs with Wireless debugging itself. It only reuses Shizuku's open-source ADB pairing code.

**Does it drain the battery?**
The engine is idle between calls. Sada only does real work while a call is being recorded, plus a few seconds after a boot or Wi-Fi connection to restart the engine.

**Is leaving USB debugging on a security risk?**
USB debugging alone does not let anyone in: a computer or app needs an authorized key, and Wireless debugging is off except for the few seconds Sada needs it. Sada's engine accepts commands only over Binder from Sada. Still, leaving developer options on is a trade-off, so use a screen lock and do not authorize computers you do not trust.

**Why do I need Wi-Fi after a reboot?**
Android only allows Wireless debugging to start when connected to a Wi-Fi network. Sada needs it briefly to start the engine again.

**Does it record WhatsApp or other VoIP calls?**
No. Regular phone calls only.

## Privacy

Sada is fully offline. Recordings are stored on your device in `Recordings/Sada`, and nothing is uploaded anywhere.

Sada holds the `INTERNET` permission only to talk to your phone's own `adbd`: ADB over the phone's loopback address, with the port found through mDNS on your local network. There is no outbound internet traffic, no analytics and no accounts.

## Compatibility

| Device | Android | Skin | Status |
| --- | --- | --- | --- |
| Samsung Galaxy Note20 Ultra | 13 | One UI | Works, both sides recorded |

Tried Sada on another phone? [Report your device](https://github.com/yousef-aman/sada-call-recorder/issues/new?template=device_report.yml), whether it works or not.

## Build from source

You need JDK 21, the Android SDK, NDK `27.0.12077973` and CMake `3.22.1`. Gradle finds the SDK through the `ANDROID_HOME` environment variable or an `sdk.dir` line in `local.properties`.

```bash
git clone https://github.com/yousef-aman/sada-call-recorder.git
cd sada-call-recorder
./gradlew testDebugUnitTest lintDebug assembleDebug
```

The debug APK is written to `app/build/outputs/apk/debug/`. See [CONTRIBUTING.md](CONTRIBUTING.md) for details.

## Contributing

Bug reports, device reports, translations and pull requests are welcome. Read [CONTRIBUTING.md](CONTRIBUTING.md) first. Report security issues privately as described in [SECURITY.md](SECURITY.md). Everyone taking part is expected to follow the [Code of Conduct](CODE_OF_CONDUCT.md).

## Credits

Sada builds on the work of others. Full license texts are in `app/src/main/assets/licenses/` and attributions are in [NOTICE](NOTICE).

- [scrcpy-server](https://github.com/Genymobile/scrcpy) 5.0.1 (Apache-2.0, Genymobile / Romain Vimont)
- [Shizuku](https://github.com/RikkaApps/Shizuku) 13.6.0 ADB pairing code (Apache-2.0, RikkaApps)
- BoringSSL (OpenSSL / ISC)
- [Bouncy Castle](https://www.bouncycastle.org/) 1.70 (MIT)
- [HiddenApiBypass](https://github.com/LSPosed/AndroidHiddenApiBypass) 6.1 (Apache-2.0, LSPosed)
- AndroidX, Jetpack Compose and Media3 (Apache-2.0)

## License

[Apache License 2.0](LICENSE).

## Author

Made by [Yousef Aman](https://yousefaman.com).
