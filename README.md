<p align="center">
  <img src="docs/branding/banner.svg" alt="Multi-Android" width="100%">
</p>

<p align="center">
  Run HarmonyOS, iOS (iDroid), Android, Linux and Windows on your Android phone. One app, one setup, direct firmware downloads.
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

Multi-Android is a fork of [NarYuki/Droidmony](https://github.com/NarYuki/Droidmony) with a hub app that puts several systems behind one front door. The hub runs one setup for battery, background limits, permissions and unknown-app installs, then shows one card per system with the result for your phone. Its HarmonyOS engine runs on the phone's CPU without root or a virtual machine, and the other systems run through separate open-source apps that the hub installs from their official releases. Compatibility varies by phone: Snapdragon/Adreno is tested, MediaTek Dimensity with Immortalis-G925 is in test, and older Mali, Xclipse or PowerVR GPUs are not supported yet.

## Systems

| System | How it runs | Status on this phone |
|---|---|---|
| **HarmonyOS** | Droidmony engine (this fork) with its built-in firmware downloader from HUAWEI's servers. Runs on the phone's CPU; no root, no virtual machine. Firmware: 7 GB phone, 12 GB desktop. | Works on Snapdragon/Adreno (tested). Mali/Immortalis in test: Xiaomi 15T Pro starts; Vivo X200 Pro expected, not tested. |
| **iOS (iDroid)** | [iDroid](https://github.com/tiann/iDroid) (`dev.idroid.panel`), installed from its official GitHub release. The "iOS (global)" firmware is downloaded inside iDroid from Apple's servers. | Depends on iDroid and the GPU; the hub shows Compatible, Peut fonctionner or Incompatible for your phone. |
| **Android** | [AEmulator](https://github.com/uxazu/AEmulator) (GPL-3.0), the open-source emulator that boots real Android 2.3 to 17 images, and the Multi-Android Emulator app with the firmware catalogue and direct downloads. The hub installs both from their official releases. | Compatible on arm64 Android 8+ phones; the hub downloads the official AEmulator APK and opens it. Official AOSP GSI, LineageOS and Limbo pages are also listed. |
| **Linux** | DroidLux, Andronix, Linux-For-Android, DroidNative, Termux + proot-distro or UserLAnd. No root; native ARM speed. | Works on arm64 Android 11+. About 2 to 3 GB free per distribution. |
| **Windows** | Winlator and Mobox (Wine + Box64/Box86, no root) for Windows apps and older games. Full Windows is not possible on a stock phone yet. | Windows apps and games: may work, 8 to 16 GB free. Full Windows: incompatible; its button reads "En développement" and is disabled, with links to Winlator and Mobox. |

## Install

1. Open the [releases page](https://github.com/cameleonnbss/Multi-Android/releases/tag/v0.2.2-enhanced) and install the **hub APK** (`multi-android-hub-0.2.0-debug.apk`) first.
2. Open **Multi-Android**, go through the one-time setup, then choose a system. The hub downloads the engine or the other apps from their official releases, shows the SHA-256, and opens Android's installer.
3. For HarmonyOS, open the engine, check **Requirements**, create a container and start it. Save open work first: the first start on a MediaTek Mali phone can restart the phone.

> Builds from GitHub Actions use a temporary debug signing key. Uninstall an older Droidmony build before installing the engine; its containers are removed with it.

## Compatibility

The hub checks your phone (SoC, GPU, RAM, free storage) and shows exactly one label per system and per item: **Compatible**, **Peut fonctionner** or **Incompatible**. An Incompatible item has its download button disabled, with a short reason and "Téléchargement bloqué"; no download starts. The full phone matrix, the Vivo X200 Pro section and the test checklist are in [docs/devices.md](docs/devices.md).

## Build

The engine is built with `sh build.sh` and the hub app with `./gradlew :hub:assembleDebug`; GitHub Actions builds both APKs and runs the engine tests. Requirements and steps are in [docs/building.md](docs/building.md). More technical notes: [how it works](docs/how-it-works.md), [Mali GPUs](docs/mali.md), [releasing](docs/releasing.md).

## Credits and licences

Multi-Android is released under the [AGPL-3.0 licence](LICENSE). It is built on the work of others, credited in [THIRD_PARTY.md](THIRD_PARTY.md):

- **HarmonyOS engine:** fork of [Droidmony](https://github.com/NarYuki/Droidmony) by NarYuki and contributors, under AGPL-3.0; Mali GPU port by [adamk324](https://github.com/adamk324), built on Mesa's Turnip and PanVK and on [panvk-kbase-android](https://github.com/zenithblue-oss/panvk-kbase-android).
- **iOS:** [iDroid](https://github.com/tiann/iDroid) by tiann.
- **Android emulation:** [AEmulator](https://github.com/uxazu/AEmulator) by uxazu.
- **Linux:** DroidLux, Andronix, Linux-For-Android, DroidNative, Termux + proot-distro and UserLAnd.
- **Windows:** Winlator and Mobox.

## Disclaimer

Multi-Android is an independent project and is not affiliated with or endorsed by Huawei, Google, Apple, Vivo, MediaTek or Arm. HarmonyOS, HUAWEI, Pura, MateBook and AppGallery are trademarks of Huawei; Android is a trademark of Google LLC; iOS is a trademark of Apple Inc. This repository contains no HUAWEI firmware, no Apple software and no Google proprietary images. Engines download firmware from the official servers of their vendors, and the hub only links to official sources and releases.
