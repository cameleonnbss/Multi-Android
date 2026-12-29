<p align="center">
  <img src="docs/header.svg" alt="Droidmony" width="880">
</p>

<p align="center">
  <b>Droid Harmony Enhanced</b> — an enhanced fork of Droidmony that runs HUAWEI's HarmonyOS 7 on as many arm64 Android phones as possible, without root or a virtual machine.
</p>

<p align="center">
  <a href="#getting-started">Getting started</a> ·
  <a href="docs/devices.md">Supported phones</a> ·
  <a href="#how-it-works">How it works</a> ·
  <a href="docs/building.md">Build</a> ·
  <a href="README.ja.md">日本語</a> ·
  <a href="README.zh.md">简体中文</a>
</p>

---

**Droid Harmony Enhanced** is a community fork of [NarYuki/Droidmony](https://github.com/NarYuki/Droidmony). It keeps Droidmony's licence (AGPL-3.0), attribution and runtime, and focuses on wide device support: Snapdragon/Adreno phones, MediaTek Dimensity phones with Mali or Immortalis GPUs (first target: Vivo X200 Pro, PD2405 / V2405A, Dimensity 9400 MT6991 with Immortalis-G925 MC12), and clear answers on phones that cannot run it yet. It also adds a hub app that puts HarmonyOS, [iDroid](https://github.com/tiann/iDroid) (iOS on Android), Linux, Windows and Android tools behind one front door.

Droidmony starts HUAWEI's own HarmonyOS 7 on your Android phone. Its programs run directly on the phone's CPU, and Droidmony's runtime takes the kernel's place. Besides the HarmonyOS of the Pura 70 Pro+, it also runs the desktop one of the MateBook Pro.

> **Work in progress.** Expect rough edges. Snapdragon/Adreno phones are supported. Mali and Immortalis GPUs are on trial: on a Xiaomi 15T Pro (Dimensity 9400+, Immortalis-G925 MC12) it starts, and the setup guide, lock screen, home screen and settings are drawn right. Other Mali phones, including the Vivo X200 Pro (Dimensity 9400, Immortalis-G925 MC12), are expected to work by the same hardware path, but have not been tested yet. See [which phones work](docs/devices.md) and [which Mali GPUs may work](docs/mali.md).

## Vivo X200 Pro (first test phone)

Target device: **Vivo X200 Pro (PD2405 / V2405A)** — MediaTek Dimensity 9400 (MT6991), Arm Immortalis-G925 MC12, Android 15 to 17, Linux kernel 6.6, 1260x2800 120 Hz, 12 or 16 GB RAM.

**Status: expected to work, not tested yet.** The GPU and MediaTek memory path are the same family as the tested Xiaomi 15T Pro (MT6991, Immortalis-G925 MC12, kernel 6.6), so confidence is good, but no Vivo phone has been tried.

**Install steps**

1. Download the latest APK from the [releases](https://github.com/cameleonnbss/Multi-Android/releases) and install it. Debug builds made by GitHub Actions are signed with a temporary key; a later build with another key needs the app removed first, and its containers go with it.
2. Open Droidmony and go through its setup: lift the battery limit and the limit on child processes (on Vivo this may be under Developer options; use the ADB command shown in the app if the switch is not there).
3. Open **Requirements** (in the setup guide, step 2) and check that it shows MediaTek MT6991, the GPU as Immortalis-G925 MC12 / Mali kbase (`/dev/mali0`) and the Vulkan driver as PanVK (`vulkan.mali.so`).
4. Create a container. The app downloads the firmware from HUAWEI's server (**7 GB**, or 12 GB for the desktop) or takes an update package you already have. Creating a container needs **13 GB of free storage** (22 GB for the desktop).
5. Start it and go through the HarmonyOS setup guide.

**Warnings from upstream**

- **Save your open work first.** A first start on a new Mali/MediaTek phone can restart the phone. This happened once during upstream testing, before a memory fault was fixed, but it can happen again.
- Make sure Android's battery and child-process limits are lifted, or Android will stop HarmonyOS.
- Download and container creation use a lot of storage and network. Do not start on a nearly full phone.

**What should work on the Vivo X200 Pro:** start, HarmonyOS setup guide, lock screen, home screen, settings, and sound of the start. Screen, touch, Wi-Fi, SIM status, battery and brightness should follow Android.

**Known limits:** browser, camera and films inside HarmonyOS are not confirmed on Mali yet; a long run is not tested; AppGallery downloads, calls/SMS, Bluetooth, NFC, location, motion sensors, fingerprint, USB and alarms while asleep are not supported on any phone. See [docs/devices.md](docs/devices.md) for the full matrix and a French/English test checklist.

## Hub app: one front door for all systems

`hub/` holds a second, separate Android app, also called **Droid Harmony Enhanced** (package `dev.droidharmony.hub`, built by the same GitHub Actions run and attached to the same release).

- **One onboarding first.** Battery-optimisation exemption, maker background/auto-start settings, the child-process limit (`settings_enable_monitor_phantom_procs false`, with the ADB command to copy when the phone has no switch), notifications/camera/microphone/location permissions, "install unknown apps", and the per-GPU check. Each step shows its state, and it is done once for all engines.
- **Then a dashboard ("Choisir un système").** Cards show the result for this phone (SoC, GPU, RAM, free storage), what each engine needs, and honest status labels: compatible / may work / not supported, with the reason.
  - **HarmonyOS (Droidmony engine):** downloads this fork's engine APK from its official GitHub release, checks the SHA-256 of the download, opens the installer, and can launch the engine. Firmware is downloaded inside the engine from HUAWEI's servers (7 GB phone / 12 GB desktop). Warning: the first start can reboot a MediaTek Mali phone.
  - **iOS (iDroid, package `dev.idroid.panel`):** downloads/installs/opens [iDroid](https://github.com/tiann/iDroid) from its official GitHub release. Inside iDroid, choose the "iOS (global)" firmware; **iDroid downloads it from Apple's servers**. The hub hosts no Apple firmware.
  - **Linux:** DroidLux, Andronix, Linux-For-Android, DroidNative, Termux + proot-distro, UserLAnd. No root, native ARM speed, about 2 to 3 GB free per distribution.
  - **Windows:** Winlator and Mobox (Wine + Box64/Box86, no root). Many x86/x64 apps and older games, not every program; Windows files come from the user or the projects.
  - **Android:** honest limits of Android-in-Android without root, plus official links to AOSP GSI, LineageOS and Limbo (QEMU, slow without hardware acceleration). The hub bundles no Android images.

The hub never re-hosts a third-party APK: it asks the official GitHub release API for the asset URL, downloads it directly from GitHub, shows the SHA-256, and opens Android's installer. Where a project has no GitHub APK asset (website, F-Droid, Play), the card opens the official page in the browser. UI text is French or English, from the phone's language.

## What it can do

- **Several containers.** Keep the phone's and the desktop's HarmonyOS side by side, each with its own apps and data.
- **GPU graphics.** The interface, its glass effects and WebGL are drawn by the phone's GPU, on 120 Hz screens too.
- **Sound and cameras.** HarmonyOS uses the phone's speaker, microphone and cameras.
- **In step with your phone.** Network, SIM status, battery, screen brightness, clock and time zone follow Android.
- **Install `.hap` apps.** Unsigned ones too: Droidmony signs them on the phone.
- **Change what is inside.** Edit the model and serial number, open a root shell, read the logs, or start HUAWEI's own recovery.
- **Three-finger menu.** Swipe down for the on-screen PC keyboard, the performance overlay and power options. A button on the screen can open it too.

## Not supported yet

These are the next things to work on, in no fixed order. Help is welcome.

- **GPUs other than Adreno and newer Mali/Immortalis.** Phones with Xclipse, PowerVR or older job-manager Mali GPUs such as G57, G68, G77 and G78 cannot run HarmonyOS yet ([the list and why](docs/devices.md), [Mali details](docs/mali.md)).
- **Downloads from AppGallery.** It asks for a certificate that only HUAWEI's own devices carry. Signing in with a HUAWEI ID works, and `.hap` files can be installed from Droidmony.
- **Calls and SMS.** The SIM's status is shown, but HarmonyOS cannot use it to call or text.
- **Bluetooth, NFC and location.**
- **Motion sensors, vibration and fingerprint.**
- **USB.** HarmonyOS does not see devices on the USB port; only keyboards and mice are passed on by Android. Debugging works over Wi-Fi only, and has not been tried in full.
- **Alarms while the phone sleeps.** HarmonyOS cannot wake Android.
- **System updates from inside HarmonyOS.** They have not been confirmed to work.
- **Camera modes.** Portrait, night and pro mode take the same picture as photo mode.
- **HDR.** It can be switched on, but is still on trial.
- **Several containers running at once.** You can keep many, but only one runs at a time.
- **Other models.** Only the firmware of the Pura 70 Pro+ and the MateBook Pro has been tried.

## How it works

Each HarmonyOS process is an ordinary Linux process inside the app. What Android's kernel lacks, and the system calls an app may not make, are handled by Droidmony's runtime.

Graphics go to the phone's GPU through Mesa's Turnip driver (Adreno) or PanVK (Mali/Immortalis with Arm's kbase kernel driver), with a layer added for HarmonyOS. Drivers of Droidmony's own connect the display, touch, sound, video, cameras, Wi-Fi and SIM to Android.

More in [docs/how-it-works.md](docs/how-it-works.md).

## Getting started

1. Download the APK from the [releases](https://github.com/cameleonnbss/Multi-Android/releases) and install it, or [build it yourself](docs/building.md).
2. Open the app and lift the limits on battery and processes in its setup. HarmonyOS runs more than 100 processes.
3. Create a container. The app downloads the firmware from HUAWEI's server (7 GB, or 12 GB for the desktop), or takes an update package you already have.
4. Start it, and go through the setup guide.

Android 12 and Linux 4.19 or newer are needed. Making a container needs 13 GB of free storage, or 22 GB for the desktop. Check [docs/devices.md](docs/devices.md) for your phone before you start.

## Taking part

Faults, requests and reports on phones are welcome as [issues](https://github.com/cameleonnbss/Multi-Android/issues/new/choose). Upstream Droidmony has [discussions](https://github.com/NarYuki/Droidmony/discussions) and [CONTRIBUTING.md](CONTRIBUTING.md) that say how to contribute. Please report security problems [in private](SECURITY.md). For phone reports, include the **Save all logs** zip from the container's Logs page and what the Requirements page shows.

## Legal

Droidmony is an independent project, not affiliated with or endorsed by Huawei or Google. HarmonyOS, HUAWEI, Pura, MateBook and AppGallery are trademarks of Huawei; Android is a trademark of Google LLC. iDroid is a separate project by tiann. Droid Harmony Enhanced is an independent fork and is not affiliated with or endorsed by Huawei, Google, Vivo, MediaTek, Arm or Apple. This repository contains no HUAWEI firmware and no Apple software.

The Android robot is reproduced or modified from work created and shared by Google and used according to terms described in the [Creative Commons 3.0 Attribution License](https://creativecommons.org/licenses/by/3.0/).

## License

[AGPL-3.0](LICENSE). Other people's work stays under its own license: [THIRD_PARTY.md](THIRD_PARTY.md).

## Acknowledgements

Droidmony was made by [NarYuki](https://github.com/NarYuki) and contributors; it was inspired by [iDroid](https://github.com/tiann/iDroid). Our heartfelt thanks to its authors.

The port to Mali GPUs is by [adamk324](https://github.com/adamk324). It builds on Mesa's PanVK and on the patches of [panvk-kbase-android](https://github.com/zenithblue-oss/panvk-kbase-android) for Arm's kernel driver.
