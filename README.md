<p align="center">
  <img src="docs/branding/banner.svg" alt="Multi-Android" width="100%">
</p>

<p align="center">
  HarmonyOS, iOS (iDroid), Android, Linux and Windows modules inside one Android app. One package, one APK, no external app.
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

Multi-Android is one Android app for every system, with the package `com.cameleonnbss.multiandroid` and one APK. Everything happens inside the app: no separate emulator app, no APK download for a module and no store or GitHub link to get an engine. It is a fork of an upstream AGPL-3.0 HarmonyOS engine project.

The app is organised in clear pages:

- **Onboarding permissions**: on first launch, Multi-Android explains each Android permission and asks for it at the right time: notifications (download progress) and firmware storage (saves archives in `Downloads/Multi-Android`). You can manage them again from the home screen.
- **Home screen**: five platform cards: **HarmonyOS**, **iOS**, **Android**, **Linux** and **Windows**. Each card shows one compatibility label and opens its platform page.
- **Platform pages**: each page has its engine module and its downloadable firmwares from official sources, with a **Download** button, live progress, and a **Launch** button when the file is ready. **Launch** imports the finished file into the platform module, inside the app.

Compatibility has exactly three labels: **Compatible**, **Peut fonctionner** or **Incompatible**. An Incompatible item hides or disables the download, with a short reason. No download starts for an Incompatible item.

## Platform modules

| Platform | What is inside the app |
|---|---|
| **HarmonyOS** | Full built-in engine. It creates a container, downloads HarmonyOS firmware from HUAWEI servers (7 GB phone, 12 GB desktop) and starts the system inside the app. No separate APK. |
| **iOS** | iOS module (iDroid, GPL-3.0) inside the app: private firmware workspace, IPSW import, format check and free-space check. The iDroid engine core is not merged into the APK yet; the module shows **En développement**. |
| **Android** | Android module (AEmulator, GPL-3.0) inside the app: private firmware workspace, import of recovery ZIP, Odin tar.md5, factory images, GSI and system images, format and free-space checks. Plus the built-in official catalogue: LineageOS, Evolution X, /e/OS, GrapheneOS, crDroid, Samsung, Vivo OriginOS, Xiaomi, OPPO, OnePlus, Nothing, Motorola, Honor, Huawei, Google Pixel, AOSP GSI and more. Direct ZIP, tar.md5, tgz and image downloads, SHA-256 checked. The AEmulator engine core is not merged into the APK yet; the module shows **En développement**. |
| **Linux** | Working Linux engine inside the app: proot (Termux, GPL-2.0), Talloc and libandroid-shmem come with the APK, plus the Alpine mini rootfs (bundled and downloadable from the Linux page). The module extracts the rootfs into private storage and starts a real Linux shell in the built-in terminal. `apk add` works over the phone's network. Debian, Ubuntu Base, Arch Linux ARM and Kali pages stay listed for compatible tar.gz rootfs archives. |
| **Windows** | Windows module (Wine, LGPL-2.1; Box64, MIT) inside the app: private workspace for applications and games. The Wine and Box64 runtime is not merged into the APK yet; the module shows **En développement**. Full Windows is marked Incompatible with a disabled **"En développement"** button. |

## Install

1. Open the [releases page](https://github.com/cameleonnbss/Multi-Android/releases/tag/v0.3.3) and install the single APK: **`Multi-Android-0.3.3.apk`**. Its SHA-256 is in `SHA256SUMS` on the same release.
2. Open **Multi-Android**, read the permission explanations and allow notifications and storage.
3. Pick a platform on the home screen. On the platform page, open the module or tap **Download** for a firmware. Follow the progress, then tap **Launch** when the file is ready. The file is imported into the in-app module.
4. Use **Téléchargements** at the top right of a platform page to pause, resume or remove downloads. The module page also imports a file from your phone.

> Builds from GitHub Actions use a temporary debug signing key. Uninstall any older Multi-Android APK before installing this version; engine containers and module workspaces are removed with the app.

## Build

Everything is built by `sh build.sh` into `build/multi-android.apk`; GitHub Actions runs the repository checks, the engine tests and this build, then uploads the single APK. Requirements and steps are in [docs/building.md](docs/building.md). More technical notes: [how it works](docs/how-it-works.md), [Mali GPUs](docs/mali.md), [releasing](docs/releasing.md).

## Credits and licences

Multi-Android is released under the [AGPL-3.0 licence](LICENSE). It is built on the work of others, credited in [THIRD_PARTY.md](THIRD_PARTY.md):

- **HarmonyOS engine:** built on an upstream AGPL-3.0 project and its contributors; Mali GPU port by [adamk324](https://github.com/adamk324), built on Mesa's Turnip and PanVK and on [panvk-kbase-android](https://github.com/zenithblue-oss/panvk-kbase-android).
- **iOS module:** based on [iDroid](https://github.com/tiann/iDroid) by tiann (GPL-3.0).
- **Android module:** based on [AEmulator](https://github.com/uxazu/AEmulator) by uxazu (GPL-3.0).
- **Linux module:** [proot](https://proot-me.github.io/) (GPL-2.0) and [Talloc](https://talloc.samba.org/) (LGPL-3.0) from the Termux packages, libandroid-shmem (Termux), and the official [Alpine Linux](https://alpinelinux.org/) mini rootfs.
- **Windows module:** based on [Wine](https://www.winehq.org/) (LGPL-2.1) and [Box64](https://github.com/ptitSeb/box64) (MIT).

## Disclaimer

Multi-Android is an independent project and is not affiliated with or endorsed by Huawei, Google, Apple, Vivo, MediaTek or Arm. HarmonyOS, HUAWEI, Pura, MateBook and AppGallery are trademarks of Huawei; Android is a trademark of Google LLC; iOS is a trademark of Apple Inc. This repository contains no HUAWEI firmware, no Apple software and no Google proprietary images. Engines download firmware from the official servers of their vendors, and the app only links to official firmware sources.
