<p align="center">
  <img src="docs/branding/banner.png" alt="Multi-Android" width="100%">
</p>

<p align="center">
  HarmonyOS, iOS (iDroid), Android (AEmulator), Linux (proot + terminal) and Windows (Wine + Box64) inside one Android app. One package, one APK, no external app.
</p>

<p align="center">
  <a href="LICENSE"><img src="https://img.shields.io/badge/license-AGPL--3.0-818cf8.svg" alt="License: AGPL-3.0"></a>
  <a href="https://github.com/cameleonnbss/Multi-Android/releases"><img src="https://img.shields.io/github/v/release/cameleonnbss/Multi-Android?label=release&color=22d3ee" alt="Latest release"></a>
  <a href="https://github.com/cameleonnbss/Multi-Android/actions/workflows/build.yml"><img src="https://img.shields.io/github/actions/workflow/status/cameleonnbss/Multi-Android/build.yml?branch=main&label=build" alt="Build status"></a>
  <img src="https://img.shields.io/badge/platform-Android%2012%2B%20%C2%B7%20arm64-818cf8?logo=android&logoColor=white" alt="Platform: Android 12+ · arm64">
</p>

<p align="center">
  <b>English</b> · <a href="README.fr.md">Français</a> · <a href="README.ja.md">日本語</a> · <a href="README.zh.md">简体中文</a>
</p>

---

## Everything is integrated in the app

Multi-Android is one Android app for every system, with the package `com.cameleonnbss.multiandroid` and one APK. **Everything is built into the app:** no separate emulator app, no module APK download, no Play Store or GitHub redirect to get an engine, and no root.

- **HarmonyOS:** built-in engine. It creates a container, downloads HarmonyOS firmware from HUAWEI servers and starts the system inside the app.
- **iOS:** built-in iDroid v0.14.1 engine (`:idroid` module). Import an IPSW and start iOS inside the app.
- **Android:** built-in AEmulator 0.0.0.3 engine (`:aemu` module), plus the official firmware catalogue (LineageOS, GrapheneOS, /e/OS, Samsung, Xiaomi, Google Pixel, AOSP GSI and more).
- **Linux:** built-in proot 5.1.107.107, Talloc 2.6.0, libandroid-shmem 0.7, Alpine 3.25.1 rootfs and terminal. Download Alpine, Debian, Ubuntu Base, Arch Linux ARM or Kali with SHA-256 checks.
- **Windows:** built-in Wine 10.10 + Box64 0.4.4 + Xvfb. Open an `.exe`, `.msi`, `.bat`, `.cmd` or `.com` and its window appears inside the app.

The app opens on a clear home screen: one card per platform with a simple icon and its compatibility status. Permissions, licenses, About and catalogue refresh live in the menu at the top right.

<p align="center">
  <img src="docs/screenshots/home.png" alt="Multi-Android home screen" width="320">
  &nbsp;&nbsp;
  <img src="docs/screenshots/about.png" alt="Multi-Android About screen" width="320">
</p>

## Platforms

Compatibility has exactly three labels: **Compatible**, **Peut fonctionner** or **Incompatible**. An Incompatible item disables its download and launch, with a short reason.

| Platform | Engine inside the APK | License | Status |
|---|---|---|---|
| **HarmonyOS** | Built-in container engine, firmware from HUAWEI servers (7 GB phone, 12 GB desktop) | AGPL-3.0 | Compatible on supported Adreno / Mali GPUs, kernel 4.19+ |
| **iOS** | iDroid v0.14.1 (`:idroid`): native runtime, kernel, GPU host, IPSW import | GPL-3.0 (tiann/iDroid) | Compatible on arm64 phones; about 13 GB free needed |
| **Android** | AEmulator 0.0.0.3 (`:aemu`): patched QEMU, arm64 guest engines, firmware importers, official catalogue | GPL-3.0 (uxazu/AEmulator) | Compatible on arm64 phones; 1–3 GB free per firmware |
| **Linux** | proot 5.1.107.107, Talloc 2.6.0, libandroid-shmem 0.7, Alpine 3.25.1 mini rootfs, PTY terminal | GPL-2.0 / LGPL-3.0 / MIT and others | Compatible on arm64 phones |
| **Windows apps and games** | Wine 10.10, Box64 0.4.4, Xvfb, xdotool | LGPL-2.1 / MIT | Peut fonctionner on compatible phones; 8 GB free recommended |
| Windows (full system) | Needs a Windows kernel | — | Incompatible on a stock Android phone |

## The app

- **Onboarding permissions:** explains notifications (download progress) and firmware storage (`Downloads/Multi-Android`) and asks at the right time.
- **Home:** title, phone summary, five platform cards with icon and status, and an overflow menu.
- **Platform pages:** engine module, downloadable firmwares from official sources, live progress, **Download**, **Launch**, and **Downloads** to pause, resume or remove a download.
- **About:** name, version, short description, built-in engines with their licenses, link to the GitHub repository and a button to review permissions.
- **Licenses:** Multi-Android's own AGPL-3.0 license and every bundled part, read from the APK assets.
- **Theme:** one brand accent color (`#818CF8`), dark navy surfaces and a matching splash screen; no Android default colors.

## Installation

1. Open the [latest release](https://github.com/cameleonnbss/Multi-Android/releases/tag/v0.7.0) and install the single APK: **[`Multi-Android-0.7.0.apk`](https://github.com/cameleonnbss/Multi-Android/releases/download/v0.7.0/Multi-Android-0.7.0.apk)**. Its SHA-256 is in `SHA256SUMS` on the same release.
2. Required: Android 12 or newer on an arm64 phone.
3. Open **Multi-Android**, read the permission explanations and allow notifications and storage.
4. Pick a platform on the home screen, open the module or tap **Download** for a firmware, then tap **Launch** when the file is ready.

> Builds from GitHub Actions use a temporary debug signing key. Uninstall any older Multi-Android APK before installing this version; engine containers and module workspaces are removed with the app.

## Build

`sh build.sh` produces `build/multi-android.apk`. GitHub Actions runs the repository checks, the engine tests and the build, then uploads the single APK. Requirements and steps are in [docs/building.md](docs/building.md). More notes: [how it works](docs/how-it-works.md), [Mali GPUs](docs/mali.md), [releasing](docs/releasing.md).

## Licenses and attributions

Multi-Android is released under the [GNU Affero General Public License v3.0](LICENSE). Built-in components keep their own licenses; the full list is in [THIRD_PARTY.md](THIRD_PARTY.md) and inside the app under **Menu → Licenses**.

| Component | Author / project | License |
|---|---|---|
| Multi-Android app, icon and banner | cameleonnbss | AGPL-3.0 |
| HarmonyOS engine | Multi-Android, fork of Droidmony (NarYuki); Mali port by adamk324, Mesa Turnip 27.0.0-devel and PanVK 26.3.0-devel | AGPL-3.0 |
| AEmulator 0.0.0.3 | uxazu | GPL-3.0 |
| iDroid v0.14.1 | tiann | GPL-3.0 |
| proot 5.1.107.107 | Termux / proot-me | GPL-2.0 |
| Talloc 2.6.0 / libandroid-shmem 0.7 | Samba / Termux | LGPL-3.0 / MIT |
| Alpine Linux 3.25.1 mini rootfs | Alpine Linux | MIT and others |
| Wine 10.10 | WineHQ | LGPL-2.1 |
| Box64 0.4.4 | ptitSeb | MIT |
| Xvfb, xdotool | X.Org / Jordan Sissel | MIT |
| Mesa, OpenHarmony drivers, Material Symbols, AndroidX | Mesa, Huawei, Google, AOSP | MIT / Apache-2.0 and others |

## Disclaimer

Multi-Android is an independent project and is not affiliated with or endorsed by Huawei, Google, Apple, Vivo, MediaTek or Arm. HarmonyOS, HUAWEI, Pura, MateBook and AppGallery are trademarks of Huawei; Android is a trademark of Google LLC; iOS is a trademark of Apple Inc. This repository contains no HUAWEI firmware, no Apple software and no Google proprietary images. Engines download firmware from the official servers of their vendors, and the app only links to official firmware sources.
