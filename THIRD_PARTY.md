# Work of others

Multi-Android itself is under the [AGPL-3.0](LICENSE). What is listed here keeps its own licence, and so do the changes to it: `chip/msh.patch` is Apache 2.0, `drivers/mesa/mesa.patch` MIT.

Release v0.6.0: https://github.com/cameleonnbss/Multi-Android/releases/tag/v0.6.0

The app shows the full list with all texts under Settings › Licenses, from `app/src/main/assets/licenses/`.

| What | Where | Licence |
|---|---|---|
| OpenHarmony: interface headers of the audio driver | `drivers/audio/audio_vdi/` | Apache 2.0, Copyright (c) Huawei Device Co., Ltd. |
| OpenHarmony: HUKS, PIN and user authentication drivers. Fetched when building, changed by `chip/msh.patch`; the results are in the app | `chip/` | Apache 2.0 |
| OpenHarmony: HDF's `hdi-gen` and the bounds checking functions, fetched when building; a tool and headers for the row above | `chip/gen.sh` | BSD 3-Clause; Mulan PSL v2 |
| OpenHarmony: how fast the pointer moves (`etc/pointer_motion_acceleration_config.json` of `multimodalinput_input`, commit `765943786`); `MouseDynamic` is changed | `overlay/multimodalinput/` | Apache 2.0, Copyright (c) Huawei Device Co., Ltd. |
| LLVM's libc++ 15.0.7, headers, fetched when building | `chip/fetch.sh` | Apache 2.0 with LLVM exceptions |
| Mesa 27.0.0-devel (Turnip, zink, EGL). Built from a checkout, changed by `drivers/mesa/mesa.patch`; the results are in the app | `drivers/mesa/` | MIT; some files BSD, Boost or CC0: `app/src/main/assets/licenses/mesa.txt` |
| Mesa 26.3.0-devel (PanVK), with the patches of panvk-kbase-android, both fetched when building; the result is in the app | `drivers/mali/` | MIT; the declarations of Arm's kernel driver in them GPL 2.0 with the syscall note |
| Material Symbols, the icons | `app/src/main/res/drawable/` | Apache 2.0, Google |
| The Android robot, changed: the legacy container logo | `app/src/main/res/drawable/front.xml`, `docs/social.svg` and `.png` | CC BY 3.0, Google |
| HarmonyOS Sans, the lettering in the preview (outlines; the font itself is not included) | `docs/social.svg` and `.png` | HarmonyOS Sans Fonts License Agreement, Huawei Device Co., Ltd. |
| Multi-Android banner and icon (app adaptive icon and splash) | `docs/branding/banner.svg`, `docs/branding/banner.png`, `docs/branding/icon.svg`, `docs/branding/icon.png`, `app/src/main/res/mipmap-*/` | Original artwork for this project, AGPL-3.0 |
| Headers of musl, Linux (Adreno's and Mali's drivers among them), Vulkan, GCC's libstdc++, zlib and zstd | `tools/sysroot.sh` | MIT; GPL 2.0 with the syscall note; Apache 2.0; GPL 3.0 with the runtime library exception; Zlib; BSD 3-Clause |
| Jetpack Compose, AndroidX, Kotlin and what they bring | Gradle | Apache 2.0 |
| Gradle Wrapper | `gradle/wrapper/` | Apache 2.0 |
| HarmonyOS engine: fork of Droidmony (NarYuki), with the Mali port by adamk324 and Mesa Turnip / PanVK drivers; shipped in Multi-Android v0.6.0 | `runtime/`, `drivers/`, `app/src/main/kotlin/com/cameleonnbss/multiandroid/` | AGPL-3.0, https://github.com/cameleonnbss/Multi-Android |
| AEmulator 0.0.0.3: emulator engine (patched QEMU, arm64 guest engines, binder daemon, GL bridge, importers) embedded as the `:aemu` module and launched inside Multi-Android | `tools/aemu.py`, `aemu/build.gradle.kts`, `app/src/main/kotlin/com/cameleonnbss/multiandroid/hub/AemuLaunch.kt`, `app/src/main/assets/licenses/aemulator-gpl-3.0.txt` | GPL-3.0, uxazu, https://github.com/uxazu/AEmulator |
| iDroid: iOS runtime embedded as the `:idroid` module (Java app, resources, ikernel, GPU host and guest assets) and launched inside Multi-Android. Fetched at build time by `tools/idroid.py` from tag v0.14.1, SHA-256 pinned; native runtime and guest assets come from the official v0.14.1 release APK, also SHA-256 pinned | `idroid/build.gradle.kts`, `idroid-hiddenapi/build.gradle.kts`, `tools/idroid.py`, `app/src/main/kotlin/com/cameleonnbss/multiandroid/hub/IdroidLaunch.kt`, `app/src/main/assets/licenses/idroid-gpl-3.0.txt` | GPL-3.0, tiann, https://github.com/tiann/iDroid |
| proot 5.1.107.106 (Termux package, aarch64) and its loader, bundled in the APK as `libproot.so`; Talloc 2.6.0 (`libtalloc.so`) and libandroid-shmem 0.7 (`libandroid-shmem.so`) | `tools/fetch_engines.sh`, `app/src/main/kotlin/com/cameleonnbss/multiandroid/hub/LinuxEngine.kt` | GPL-2.0, https://github.com/termux/proot ; LGPL-3.0, https://talloc.samba.org/ ; libandroid-shmem from Termux packages (https://github.com/termux/libandroid-shmem) |
| Alpine Linux mini rootfs 3.25.1 (aarch64), extracted on the phone from `assets/engines/alpine.tar.gz` | `tools/fetch_engines.sh`, `app/src/main/assets/catalogue.json` | Alpine Linux and its packages' licences (free software; see https://alpinelinux.org/) |
| Wine 10.10 (x86_64) and Box64 0.4.4 (aarch64), with the glibc aarch64 rootfs of the Winlator 11.3 APK. Fetched when building by a script pinned with SHA-256 (`5593adf02d807874fed7a734bdc90b9bbbdd85aae1f4403c38369f17799630dc`), extracted on the phone into private storage as `assets/windows/{rootfs.tar.zst,box64.tzst,box64rc}` | `tools/windows_runtime.py`, `app/src/main/kotlin/com/cameleonnbss/multiandroid/hub/WindowsEngine.kt` | Wine: LGPL-2.1, https://www.winehq.org/ ; Box64: MIT, https://github.com/ptitSeb/box64 ; Winlator: https://github.com/brunodev85/winlator (GPL-3.0 app code; its rootfs bundles Wine, Box64 and other free software with their own licences) |
| Xvfb 21.1.7, xkbcomp, xkb-data, xdotool 3.20160805.1 and their X11/glibc libraries, from Debian bookworm arm64 packages pinned with SHA-256, packed as `assets/windows/xserver.tar.gz` and overlaid on the rootfs | `tools/windows_runtime.py`, `app/src/main/kotlin/com/cameleonnbss/multiandroid/hub/WindowsEngine.kt` | Xvfb/xkbcomp/X11: MIT (some parts GPL-3.0), https://www.x.org ; xdotool: MIT, https://github.com/jordansissel/xdotool ; Debian packages keep their own licences (see https://packages.debian.org/bookworm/) |
| Linux distributions downloaded by the user from their official servers after installation: Alpine 3.25.1, Debian 12 genericcloud arm64, Ubuntu Base 24.04.5, Arch Linux ARM aarch64, Kali Rolling (Docker layer). Not shipped in the APK; each keeps its own licences | `app/src/main/kotlin/com/cameleonnbss/multiandroid/hub/LinuxDistros.kt`, `app/src/main/assets/catalogue.json` | Alpine: MIT and others ; Debian: DFSG ; Ubuntu: various free licences ; Arch Linux ARM: GPL and others ; Kali: DFSG/GPL and others |
| zstd-jni 1.5.7-3: decompresses the Windows runtime archive on the phone | Gradle (`com.github.luben:zstd-jni`) | BSD-2-Clause, https://github.com/luben/zstd-jni |

Nothing in this repository comes from a HUAWEI firmware.
