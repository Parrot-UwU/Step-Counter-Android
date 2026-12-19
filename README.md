# Step Counter

An Android step counter that keeps counting in the background and syncs with Health Connect.

## Features
- Foreground service using the step sensor, so counting continues when the app is closed.
- **Home-screen widget** with today's steps.
- Health Connect read and write.
- Diagnostics screen for sensor and permission checks.

## Tech
Java, Android foreground service (health type), App Widget, Health Connect, WebView UI through a JS bridge. Min SDK 29.

## Install (no coding needed)
Download the latest APK from the **Releases** page of this repository, open it on your Android phone and allow "Install unknown apps" when asked. Only install APKs from sources you trust.

## Build it yourself (for developers)
1. Install [Android Studio](https://developer.android.com/studio) and open this folder.
2. Let Gradle sync, then press **Run** on a device or emulator.
3. Or from a terminal: `./gradlew assembleDebug` (APK ends up in `app/build/outputs/apk/debug/`).

## About
Built by **Ansh**, founder of [Ansh Infotech](https://anshinfotech.odoo.com), a laptop and PC repair shop in Ghaziabad. I design the product, test it on real devices and make the decisions; AI coding tools help me write the code.

<!-- CHECK: draft text, edit so it is true for you -->
## Why I built it
Most step apps are heavy with ads. I wanted a plain counter that stays alive in the background.

## Disclaimer
This project is provided "as is", without warranty of any kind. It is made by an individual for learning and personal use. If anything goes wrong, including bugs, data loss, device or account problems, or misuse, the author is not responsible. Use it at your own risk and keep backups of anything important.
