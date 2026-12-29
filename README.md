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

Multi-Android is one Android app for every system, with the package `com.cameleonnbss.multiandroid` and one APK. It is a fork of an upstream AGPL-3.0 HarmonyOS engine project.

The app is organised in clear pages:

- **Onboarding permissions**: on first launch, Multi-Android explains each Android permission and asks for it at the right time: notifications (download progress), firmware storage (saves archives in `Downloads/Multi-Android`), and app installation (used to install AEmulator or iDroid). You can manage them again from the home screen.
- **Home screen**: five platform cards: **HarmonyOS**, **iOS**, **Android**, **Linux** and **Windows**. Each card shows one compatibility label and opens its platform page.
- **Platform pages**: each page lists its downloadable firmwares and apps from official sources, with a **Download** button, live progress, and a **Launch** button when the item is ready. The built-in HarmonyOS engine and the 32-source firmware catalogue are reachable from these pages.

Compatibility has exactly three labels: **Compatible**, **Peut fonctionner** or **Incompatible**. An Incompatible item hides or disables the download, with a short reason. No download starts for an Incompatible item.

## Platforms

| Platform | What the page contains |
|---|---|
| **HarmonyOS** | Built-in engine with its own firmware downloader from HUAWEI servers (7 GB phone, 12 GB desktop). One button launches the engine. No separate APK. Also lists the official Huawei sources. |
| **iOS** | iDroid (`dev.idroid.panel`), downloaded in one tap from its official GitHub release and launched from the page. iOS firmware is downloaded inside iDroid. |
| **Android** | AEmulator (`app.aemu`, official `app.aemu.apk`, GPL-3.0) downloaded in one tap, plus the built-in 32-source catalogue: LineageOS, Evolution X, /e/OS, GrapheneOS, crDroid, Samsung, Vivo OriginOS, Xiaomi, OPPO, OnePlus, Nothing, Honor, Huawei, Google Pixel, AOSP GSI and more. Direct ZIP, tar.md5, tgz and image downloads, SHA-256 checked. |
| **Linux** | DroidLux, Termux, DroidNative, Linux-For-Android, Andronix, UserLAnd and proot-distro, with direct downloads and official pages. |
| **Windows** | Winlator and Mobox for Windows apps and games. Full Windows is marked Incompatible with a disabled **"En développement"** button. |

## Install

1. Open the [releases page](https://github.com/cameleonnbss/Multi-Android/releases/tag/v0.3.1) and install the single APK: **`Multi-Android-0.3.1.apk`**. Its SHA-256 is in `SHA256SUMS` on the same release.
2. Open **Multi-Android**, read the permission explanations and allow notifications and storage. App installation can be allowed at the same time.
3. Pick a platform on the home screen. On the platform page, tap **Download** for a firmware or an app. Follow the progress on the page, then tap **Launch** when the file is ready. Firmware files open in AEmulator when it is installed; APKs open Android's installer.
4. Use **Téléchargements** at the top right of a platform page to pause, resume, remove or open finished files.

> Builds from GitHub Actions use a temporary debug signing key. Uninstall any older Multi-Android APK before installing this version; engine containers are removed with the app.

## Build

Everything is built by `sh build.sh` into `build/multi-android.apk`; GitHub Actions runs the repository checks, the engine tests and this build, then uploads the single APK. Requirements and steps are in [docs/building.md](docs/building.md). More technical notes: [how it works](docs/how-it-works.md), [Mali GPUs](docs/mali.md), [releasing](docs/releasing.md).

## Credits and licences

Multi-Android is released under the [AGPL-3.0 licence](LICENSE). It is built on the work of others, credited in [THIRD_PARTY.md](THIRD_PARTY.md):

- **HarmonyOS engine:** built on an upstream AGPL-3.0 project and its contributors; Mali GPU port by [adamk324](https://github.com/adamk324), built on Mesa's Turnip and PanVK and on [panvk-kbase-android](https://github.com/zenithblue-oss/panvk-kbase-android).
- **iOS:** [iDroid](https://github.com/tiann/iDroid) by tiann.
- **Android emulation:** [AEmulator](https://github.com/uxazu/AEmulator) by uxazu.
- **Linux:** DroidLux, Andronix, Linux-For-Android, DroidNative, Termux + proot-distro and UserLAnd.
- **Windows:** Winlator and Mobox.

## Disclaimer

Multi-Android is an independent project and is not affiliated with or endorsed by Huawei, Google, Apple, Vivo, MediaTek or Arm. HarmonyOS, HUAWEI, Pura, MateBook and AppGallery are trademarks of Huawei; Android is a trademark of Google LLC; iOS is a trademark of Apple Inc. This repository contains no HUAWEI firmware, no Apple software and no Google proprietary images. Engines download firmware from the official servers of their vendors, and the app only links to official sources and releases.
