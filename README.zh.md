<p align="center">
  <img src="docs/branding/banner.svg" alt="Multi-Android" width="100%">
</p>

<p align="center">
  在 Android 手机上运行 HarmonyOS、iOS（iDroid）、Android、Linux 和 Windows。一个应用、一个包名、一个 APK。
</p>

<p align="center">
  <a href="LICENSE"><img src="https://img.shields.io/badge/license-AGPL--3.0-blue.svg" alt="License: AGPL-3.0"></a>
  <a href="https://github.com/cameleonnbss/Multi-Android/releases"><img src="https://img.shields.io/github/v/release/cameleonnbss/Multi-Android?include_prereleases&label=release" alt="Latest release"></a>
  <img src="https://img.shields.io/badge/platform-Android%2012%2B%20%C2%B7%20arm64-3ddc84?logo=android&logoColor=white" alt="Platform: Android 12+ · arm64">
</p>

<p align="center">
  <a href="README.md">English</a> · <a href="README.fr.md">Français</a> · <a href="README.ja.md">日本語</a> · <b>简体中文</b>
</p>

---

## 什么是 Multi-Android

Multi-Android 是一个整合所有系统的 Android 应用，包名为 `com.cameleonnbss.multiandroid`，只有一个 APK。它基于一个 AGPL-3.0 的上游 HarmonyOS 引擎项目。

- **权限引导**：首次启动时，应用会用简短说明并在合适的时机请求通知（下载进度）、固件存储（保存到 `Downloads/Multi-Android`）以及应用安装（用于 AEmulator 和 iDroid）。可在首页重新管理。
- **首页**：显示五张平台卡片：HarmonyOS、iOS、Android、Linux、Windows。点击卡片进入对应页面。
- **平台页面**：列出官方来源的可下载固件和应用，带**下载**按钮、实时进度和准备就绪后的**启动**按钮。内置的 HarmonyOS 引擎和 32 个来源的固件目录也可从这里进入。

兼容性只有三个标签：**Compatible**、**Peut fonctionner** 和 **Incompatible**。Incompatible 项目会隐藏或阻止下载，并给出简短原因。

## 平台

| 平台 | 页面内容 |
|---|---|
| **HarmonyOS** | 内置引擎及其从 HUAWEI 服务器下载固件的功能（手机 7 GB，桌面版 12 GB）。一个按钮即可启动引擎，无需单独 APK。 |
| **iOS** | iDroid（`dev.idroid.panel`），从官方 GitHub 发布一键下载并从页面启动。iOS 固件在 iDroid 内下载。 |
| **Android** | AEmulator（`app.aemu`，官方 `app.aemu.apk`，GPL-3.0）一键下载，以及内置的 32 个官方来源目录：LineageOS、Evolution X、/e/OS、GrapheneOS、crDroid、Samsung、Vivo OriginOS、Xiaomi、OPPO、OnePlus、Nothing、Honor、Huawei、Google Pixel、AOSP GSI 等。直接下载 ZIP、tar.md5、tgz 和镜像，并校验 SHA-256。 |
| **Linux** | DroidLux、Termux、DroidNative、Linux-For-Android、Andronix、UserLAnd 和 proot-distro，提供直接下载和官方页面。 |
| **Windows** | 使用 Winlator 和 Mobox 运行 Windows 应用和游戏。完整 Windows 标记为 Incompatible，并显示禁用的“En développement”按钮。 |

## 安装

1. 打开[发布页面](https://github.com/cameleonnbss/Multi-Android/releases/tag/v0.3.1)，安装唯一的 APK：**`Multi-Android-0.3.1.apk`**。SHA-256 位于同一发布的 `SHA256SUMS` 中。
2. 打开 **Multi-Android**，阅读权限说明并允许通知和存储。也可以同时允许安装应用。
3. 在首页选择平台，在平台页面点击**下载**。查看进度，文件就绪后点击**启动**。固件在已安装 AEmulator 时于其中打开；APK 打开 Android 安装程序。
4. 通过平台页面右上角的 **Téléchargements** 暂停、继续、删除或打开已完成的文件。

> GitHub Actions 构建使用临时调试密钥签名。安装此版本前请先卸载旧的 Multi-Android APK；引擎容器也会随应用一起删除。

## 许可与致谢

Multi-Android 以 [AGPL-3.0 许可](LICENSE)发布。它基于其他项目的成果，详见 [THIRD_PARTY.md](THIRD_PARTY.md)：AGPL-3.0 上游 HarmonyOS 引擎项目及其贡献者、Mali GPU 移植 [adamk324](https://github.com/adamk324)、[iDroid](https://github.com/tiann/iDroid)、[AEmulator](https://github.com/uxazu/AEmulator)、DroidLux、Andronix、Linux-For-Android、DroidNative、Termux + proot-distro、UserLAnd、Winlator、Mobox。

## 免责声明

Multi-Android 是独立项目，与 Huawei、Google、Apple、Vivo、MediaTek 或 Arm 无关。HarmonyOS、HUAWEI、Pura、MateBook 和 AppGallery 是 Huawei 的商标；Android 是 Google LLC 的商标；iOS 是 Apple Inc. 的商标。本仓库不包含 HUAWEI 固件、Apple 软件或 Google 专有镜像。
