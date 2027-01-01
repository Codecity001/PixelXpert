<p align="center">
  <picture>
    <source media="(prefers-color-scheme: dark)" srcset=".github/assets/pixelxpert_startup_dark.svg" />
    <source media="(prefers-color-scheme: light)" srcset=".github/assets/pixelxpert_startup_light.svg" />
    <img src=".github/assets/pixelxpert_startup_light.svg" alt="PixelXpertFork Startup Animation" width="144" height="144" />
  </picture>
</p>

<h1 align="center">PixelXpertFork</h1>

> Maintained fork of [siavash79/PixelXpert](https://github.com/siavash79/PixelXpert) (`sh.siava.pixelxpert`), combining modern Kotlin + Jetpack Compose (Material 3 Expressive) & LibXposed API 102 architecture with non-destructive upgrades, multi-root support, and Canary-exclusive customizations for Google Pixel devices.

### For Pixel Stock Android 17 (API 37) and newer:
[![Latest Stable Release](https://img.shields.io/github/v/release/Codecity001/PixelXpert?color=green&include_prereleases&label=Download%20Latest%20Stable)](https://github.com/Codecity001/PixelXpert/releases/latest)
[![Latest Canary Release](https://img.shields.io/badge/Download%20Latest-Canary-blue)](https://github.com/Codecity001/PixelXpert/releases/tag/canary_builds)
![Downloads - Stable channel](https://img.shields.io/github/downloads/Codecity001/PixelXpert/total?color=red&label=Downloads%20-%20Stable%20Channel)

### For Older Pixel Stock Builds:
- **Android 16 QPR1 – QPR3 (API 36):** [![v6.0.9](https://img.shields.io/badge/Download-v6.0.9-blue)](https://github.com/Codecity001/PixelXpert/releases/tag/v6.0.9)
- **Android 13 (Dec 2022) – Android 16 (June 2025):** [![v4.3.0](https://img.shields.io/badge/Download-v4.3.0-blue)](https://github.com/siavash79/PixelXpert/releases/tag/v4.3.0)
- **Android 12 / 12.1 – Android 13 (up to Nov 2022):** [![v2.4.1](https://img.shields.io/badge/Download-v2.4.1-blue)](https://github.com/siavash79/PixelXpert/releases/tag/v2.4.1)

![Header Image](https://github.com/Codecity001/PixelXpert/blob/canary/.github/PixelXpert_Banner_1280.jpg?raw=true)

PixelXpertFork is a mixed **Xposed + Magisk/KernelSU/APatch** module that brings deep, system-level customizations to Google Pixel stock firmware without requiring a custom ROM. Please read the compatibility and installation sections carefully before downloading.

---

## Features

PixelXpertFork offers extensive customizations across Android Framework, SystemUI, Pixel Launcher, Settings, and Google Dialer, all configured through a Material 3 Expressive Jetpack Compose app with fuzzy search:

- **Status Bar**: Multi-row status bar & icon layout, Compose/legacy clock positioning, date formatting, colors & hardware `RenderEffect` shadow/outline, portrait/landscape/cutout & shade-header padding, height scaling, battery bar, live network traffic & usage statistics, VoLTE/VoWiFi indicators, per-area icon hiding, double-tap to sleep, and long-press app switching.
- **Quick Settings**: Custom QS/QQS grid rows & columns (portrait & landscape), live QS layout refresh without restarting SystemUI, customizable brightness/tile layout order, dual-icon adaptive brightness toggle, tile label scaling, one-finger pulldown/pullup, custom footer text, and built-in QS tiles (Caffeine, High-Brightness Flashlight, Volume).
- **Lock Screen & Security**: UDFPS icon/circle & background blur hiding, synchronous Compose PIN scrambler, Easy Unlock, fingerprint while dozing, AOD notification icon limit scaling, keyguard dim & charging info, lock screen QS/power menu protection, double-tap to sleep, hold-screen torch, and custom carrier text.
- **Navigation, Gestures & Pixel Launcher**: Native Recents "Clear all" pill (with optional fixed-width layout), real-time visual edge/zone indicators for gesture tuning, custom back & swipe-up actions, keyboard cursor control keys, gesture pill sizing/coloring, 3-button layout customization, Taskbar modes, home screen double-tap actions with haptics, forced themed icons, screen-off hardware key remapping, and face-up screen sleep.
- **Notifications, Display & Power**: Expand/collapse-all notifications, heads-up auto-dismiss decay, ongoing notification controls, custom media volume steps, brightness range override, all screen rotations, cutout & desktop app-handle hiding, insecure screenshot/screen record, advanced power menu, and high-brightness flashlight.
- **Phone & Dialer, Hotspot, Package Manager & Misc**: Call vibration, call recording announcement silencing, hotspot SSID/client/timeout/approval controls, Package Manager tweaks (downgrade, mismatched signatures, and configurable Off / 5-min / Persistent bypasses for Developer Verification, in-call install blocks, and Play Protect install scans), wireless ADB static port pinning, BAL-safe clipboard smart actions, NTP time sync, Settings entry injection, and App Clone enabler.
- **UI, Diagnostics & In-App Updater**: Custom bare-vector animated startup icon & Settings hero header (with Material You palette sync and a 7-tap Hook Audit easter egg), live per-package Hook Status monitor with selective restarts, built-in single-pass Hook Auditor with Markdown export, and a streaming in-app updater that saves module zips to `Downloads` and installs directly via Magisk, KernelSU, or APatch.

---

## Compatibility

PixelXpertFork is **ONLY compatible with stock Pixel firmware on Google Pixel devices (`arm64-v8a`)**. Custom ROMs (LineageOS, Pixel Experience, etc.) and non-Pixel stock ROMs (OneUI, HyperOS, etc.) are not supported.

| Pixel Stock Android Version | Recommended Version |
| :--- | :--- |
| **Android 17 (API 37) and newer** | [Latest Stable](https://github.com/Codecity001/PixelXpert/releases/latest) or [Latest Canary](https://github.com/Codecity001/PixelXpert/releases/tag/canary_builds) |
| **Android 16 QPR1 – QPR3 (API 36)** | [v6.0.9](https://github.com/Codecity001/PixelXpert/releases/tag/v6.0.9) |
| **Android 13 (Dec 2022) – Android 16 (June 2025)** | [v4.3.0](https://github.com/siavash79/PixelXpert/releases/tag/v4.3.0) |
| **Android 12 / 12.1 – Android 13 (up to Nov 2022)** | [v2.4.1](https://github.com/siavash79/PixelXpert/releases/tag/v2.4.1) |

---

## Prerequisites

- **Compatible Device & ROM**: Google Pixel running stock firmware matching the table above.
- **Root Manager**: **Magisk 25.0+**, **KernelSU (KSU)**, or **APatch**.
- **Xposed Framework**: **LSPosed with LibXposed API 102 support** (e.g., [Vector / JingMatrix LSPosed](https://github.com/JingMatrix/Vector/releases) or closed-source LSPosed builds supporting API 102).

> **Note for KernelSU / APatch users:** PixelXpertFork installs as a standard user app and does **not** require a systemless overlay metamodule (such as Mountify or NoMount). Upgrades from legacy system-app installs automatically back up and restore your preferences.

---

## How to Install

1. Download the module zip matching your Android version from the links above.
2. Flash the zip in **Magisk**, **KernelSU**, or **APatch**.
3. **KernelSU / APatch only:** Manually grant root access to **PixelXpertFork** in your root manager (Magisk grants it automatically).
4. Open **LSPosed**, enable **PixelXpertFork**, and verify its scopes are active (`SystemUI`, `Pixel Launcher`, `System Framework`, `Settings`, and `Google Dialer`).
5. Reboot your device.
6. Open **PixelXpertFork**, verify hooks in the **Hooks** tab, and apply your customizations.

---

## Release Channels

PixelXpertFork is distributed in two channels, both supporting automated updates through the **in-app updater** and your root manager:

- **Stable**: Published on the [GitHub Releases](https://github.com/Codecity001/PixelXpert/releases/latest) page and available in-app.
- **Canary**: Rolling builds with the latest features and fixes, published under [`canary_builds`](https://github.com/Codecity001/PixelXpert/releases/tag/canary_builds) and via GitHub Actions.

You can switch between Stable and Canary at any time from the in-app **Update** screen.

---

## Translations

[![Crowdin](https://badges.crowdin.net/pixelxpertfork/localized.svg)](https://crowdin.com/project/pixelxpertfork)  
Want to help translate PixelXpertFork to your language? Visit [Crowdin](https://crowdin.com/project/pixelxpertfork).

---

## Donations

This project is open source and free to use, build, or fork. If you would like to give back, please consider donating to your favorite charity or helping fund education for children in need at [Child Foundation](https://mycf.childfoundation.org/s/donate).

---

## Credits / Thanks

- Android Team
- [@topjohnwu](https://github.com/topjohnwu) for Magisk
- [@rovo89](https://github.com/rovo89) for Xposed
- Team LSPosed & [@JingMatrix](https://github.com/JingMatrix)
- [@apsun](https://github.com/apsun) for remote-preferences
- [@nijel8](https://github.com/nijel8) for double-tap to wake
- [@anirudhgupta109](https://github.com/anirudhgupta109) for PixelXpert-Next
- [@Mahmud0808](https://github.com/Mahmud0808) (UI design & Pixel Launcher Enhanced inspiration)

**Graphic design:**
- JstormZx@Telegram (Icon and Banner)
- RKBDI@Telegram (Icon)

**Original authors:**
- [@siavash79](https://github.com/siavash79) & [@ElTifo](https://github.com/ElTifo)

**Fork maintainer:**
- [@Codecity001](https://github.com/Codecity001)

