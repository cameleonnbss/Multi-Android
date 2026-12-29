<p align="center">
  <img src="docs/branding/banner.svg" alt="Multi-Android" width="100%">
</p>

<p align="center">
  Run HarmonyOS, iOS (iDroid), Android, Linux and Windows on your Android phone. One app, one package, one APK.
</p>

<p align="center">
  <a href="LICENSE"><img src="https://img.shields.io/badge/license-AGPL--3.0-blue.svg" alt="License: AGPL-3.0"></a>
  <a href="https://github.com/cameleonnbss/Multi-Android/releases"><img src="https://img.shields.io/github/v/release/cameleonnbss/Multi-Android?include_prereleases&label=release" alt="Latest release"></a>
  <a href="https://github.com/cameleonnbss/Multi-Android/actions/workflows/build.yml"><img src="https://img.shields.io/github/actions/workflow/status/cameleonnbss/Multi-Android/build.yml?branch=main&label=build" alt="Build status"></a>
  <img src="https://img.shields.io/badge/platform-Android%2012%2B%20%C2%B7%20arm64-3ddc84?logo=android&logoColor=white" alt="Platform: Android 12+ · arm64">
</p>

<p align="center">
  <b>English</b> · <a href="README.fr.md">Français</a> · <a href="README.ja.md">日本語</a> · <a href="README.zh.md">简体中文</a>
</p>

---

## What is Multi-Android

Multi-Android is one Android app for all the systems. It is a fork of [NarYuki/Droidmony](https://github.com/NarYuki/Droidmony), with a single package (`com.cameleonnbss.multiandroid`) and a single APK that contains:

- the **dashboard / onboarding** (the only launcher screen), which checks the phone (SoC, GPU, RAM, free storage, kernel, Android version) and shows one label per system and per item: **Compatible**, **Peut fonctionner** or **Incompatible**. An Incompatible item has its download disabled with a short reason, and no download starts;
- the **built-in HarmonyOS engine**: it runs on the phone's CPU with no root and no virtual machine, creates containers and downloads HarmonyOS firmware (7 GB phone, 12 GB desktop) from HUAWEI's servers. No separate engine APK;
- the **built-in Emulator / Firmwares catalogue**: 32 official sources (LineageOS, Evolution X, /e/OS, GrapheneOS, crDroid, Samsung, Vivo OriginOS, Xiaomi, OPPO, OnePlus, Nothing, Motorola, Honor, Huawei, Google Pixel, AOSP GSI, Linux and Windows) with direct downloads, SHA-256 and hardware compatibility, with blocked downloads when Incompatible;
- **iOS (iDroid)**, **AEmulator** (open-source Android 2.3 to 17 emulator, GPL-3.0), **Linux** and **Windows** sections.

AEmulator and iDroid stay third-party apps: Multi-Android downloads their official APK from their GitHub releases in one tap, verifies it and opens Android's installer. The user installs only one app from this repository: **Multi-Android**.

## Sections

| Section | How it runs | Status |
|---|---|---|
| **HarmonyOS** | Built into Multi-Android: engine + firmware downloader. No root, no virtual machine. Firmware: 7 GB phone, 12 GB desktop. | Works on Snapdragon/Adreno (tested). Mali/Immortalis in test: Xiaomi 15T Pro starts; Vivo X200 Pro (Dimensity 9400, Immortalis-G925 MC12) expected, not tested. |
| **iOS (iDroid)** | [iDroid](https://github.com/tiann/iDroid) (`dev.idroid.panel`), installed in one tap from its official GitHub release. The "iOS (global)" firmware is downloaded inside iDroid from Apple's servers. | Depends on iDroid and the GPU; the dashboard shows **Compatible**, **Peut fonctionner** or **Incompatible** for your phone. |
| **Emulator / Firmwares** | Built-in catalogue with 32 official sources and direct downloads; [AEmulator](https://github.com/uxazu/AEmulator) (`app.aemu`, APK officiel `app.aemu.apk` v0.0.0.3, GPL-3.0) is downloaded in one tap from `uxazu/AEmulator`, SHA-256 checked, and opened at `app.aemu.ui.MainActivity`. | Catalogue: Compatible on arm64 Android 12+. AEmulator: Compatible on arm64 Android 8+ phones. Incompatible hardware blocks the download. |
| **Android** | Official AOSP GSI, LineageOS and Limbo x86 links, plus AEmulator above. | GSI and LineageOS install through the bootloader (fastboot), not inside this app. Limbo runs in software, so it is slow. |
| **Linux** | DroidLux, Andronix, Linux-For-Android, DroidNative, Termux + proot-distro or UserLAnd. No root; native ARM speed. | Works on arm64 Android 11+. About 2 to 3 GB free per distribution. |
| **Windows** | Winlator and Mobox (Wine + Box64/Box86, no root) for Windows apps and older games. Full Windows is not possible on a stock phone yet. | Windows apps and games: may work, 8 to 16 GB free. **Windows complet**: Incompatible; its button reads **"En développement"** and is disabled, with links to Winlator and Mobox. |

## Install

1. Open the [releases page](https://github.com/cameleonnbss/Multi-Android/releases/tag/v0.3.0) and install the single APK: **`Multi-Android-0.3.0.apk`**. The SHA-256 is in `SHA256SUMS` on the same release.
2. Open **Multi-Android**. The dashboard checks your phone and shows the compatibility of each system.
3. Choose a system:
   - **HarmonyOS**: open the built-in engine, check **Requirements**, create a container and start it. Save open work first: the first start on a MediaTek Mali phone can restart the phone.
   - **Emulator / Firmwares**: open the built-in catalogue and download a firmware from an official source when the label is Compatible or Peut fonctionner. For AEmulator, tap Download: the official APK is fetched, SHA-256 checked, then opened in Android's installer.
   - **iOS**: tap Download for iDroid, install it, then choose the "iOS (global)" firmware inside iDroid.
4. For an Incompatible item, the button is disabled and the reason is shown: **Téléchargement bloqué**.

> Builds from GitHub Actions use a temporary debug signing key. Uninstall an older Droidmony or separate hub/engine build before installing Multi-Android; containers from the old engine are removed with it.

## Compatibility

The dashboard checks your phone (SoC, GPU, RAM, free storage, kernel, Android version) and shows exactly one label per system and per item: **Compatible**, **Peut fonctionner** or **Incompatible**. It works on every Android 12+ arm64 phone, all brands and ROMs. The full phone matrix, the Vivo X200 Pro section and the test checklist are in [docs/devices.md](docs/devices.md).

## Build

Everything is built by `sh build.sh` into `build/multi-android.apk`; GitHub Actions runs the repository checks, the engine tests and this build, then uploads the single APK. The signed release workflow and the `Multi-Android release` workflow both publish `Multi-Android-<version>.apk`. Requirements and steps are in [docs/building.md](docs/building.md). More technical notes: [how it works](docs/how-it-works.md), [Mali GPUs](docs/mali.md), [releasing](docs/releasing.md).

## Credits and licences

Multi-Android is released under the [AGPL-3.0 licence](LICENSE). It is built on the work of others, credited in [THIRD_PARTY.md](THIRD_PARTY.md):

- **HarmonyOS engine:** fork of [Droidmony](https://github.com/NarYuki/Droidmony) by NarYuki and contributors, under AGPL-3.0; Mali GPU port by [adamk324](https://github.com/adamk324), built on Mesa's Turnip and PanVK and on [panvk-kbase-android](https://github.com/zenithblue-oss/panvk-kbase-android).
- **iOS:** [iDroid](https://github.com/tiann/iDroid) by tiann.
- **Android emulation:** [AEmulator](https://github.com/uxazu/AEmulator) by uxazu.
- **Linux:** DroidLux, Andronix, Linux-For-Android, DroidNative, Termux + proot-distro and UserLAnd.
- **Windows:** Winlator and Mobox.

## Disclaimer

Multi-Android is an independent project and is not affiliated with or endorsed by Huawei, Google, Apple, Vivo, MediaTek or Arm. HarmonyOS, HUAWEI, Pura, MateBook and AppGallery are trademarks of Huawei; Android is a trademark of Google LLC; iOS is a trademark of Apple Inc. This repository contains no HUAWEI firmware, no Apple software and no Google proprietary images. Engines download firmware from the official servers of their vendors, and the app only links to official sources and releases.
