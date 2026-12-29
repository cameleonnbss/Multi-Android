<p align="center">
  <img src="docs/branding/banner.svg" alt="Multi-Android" width="100%">
</p>

<p align="center">
  HarmonyOS、iOS（iDroid）、Android、Linux、Windows 模块全部集成在一个 Android 应用中。一个包，一个 APK，不需要外部应用。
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

Multi-Android 是一个整合所有系统的 Android 应用，包名为 `com.cameleonnbss.multiandroid`，只有一个 APK。所有操作都在应用内完成：没有单独的模拟器应用，不需要为模块下载 APK，也没有获取引擎的应用商店或 GitHub 链接。它基于一个 AGPL-3.0 的上游 HarmonyOS 引擎项目分支。

- **权限引导**：首次启动时，Multi-Android 会说明并适时申请通知权限（下载进度）和固件存储权限（保存到 `Downloads/Multi-Android`）。可在首页重新管理。
- **首页**：显示 HarmonyOS、iOS、Android、Linux、Windows 五张平台卡片。点击卡片进入对应页面。
- **平台页面**：每个页面包含引擎模块和来自官方来源的可下载固件，提供**下载**按钮、实时进度，以及文件就绪后的**启动**按钮。点击**启动**会把完成的文件导入应用内的平台模块。

兼容性只有三个标签：**Compatible**、**Peut fonctionner**、**Incompatible**。Incompatible 项目会隐藏或禁用下载，并显示简短原因。

## 平台模块

| 平台 | 应用内的内容 |
|---|---|
| **HarmonyOS** | 完整的内置引擎。它创建容器，从 HUAWEI 服务器下载 HarmonyOS 固件（手机 7 GB，桌面 12 GB），并在应用内启动系统。不需要单独的 APK。 |
| **iOS** | 应用内 iOS 模块（iDroid，GPL-3.0）：私有固件空间、IPSW 导入、格式和可用空间检查。iDroid 引擎核心尚未合并到 APK，模块显示 **En développement**。 |
| **Android** | 应用内 Android 模块（AEmulator，GPL-3.0）：私有固件空间，支持 recovery ZIP、Odin tar.md5、工厂镜像、GSI 和系统镜像导入，并检查格式和可用空间。另含官方目录：LineageOS、Evolution X、/e/OS、GrapheneOS、crDroid、Samsung、Vivo OriginOS、Xiaomi、OPPO、OnePlus、Nothing、Motorola、Honor、Huawei、Google Pixel、AOSP GSI 等，直接下载 ZIP、tar.md5、tgz 和镜像并校验 SHA-256。AEmulator 引擎核心尚未合并到 APK，模块显示 **En développement**。 |
| **Linux** | 应用内 Linux 模块（proot，GPL-2.0）：私有空间和 Linux 发行版压缩包导入。页面列出 Alpine、Debian、Ubuntu Base、Arch Linux ARM 和 Kali 的官方页面。proot 二进制和内置终端尚未合并到 APK，模块显示 **En développement**。 |
| **Windows** | 应用内 Windows 模块（Wine，LGPL-2.1；Box64，MIT）：用于应用和游戏的私有空间。Wine 与 Box64 运行环境尚未合并到 APK，模块显示 **En développement**。完整 Windows 仍为 Incompatible，并显示禁用的 **“En développement”** 按钮。 |

## 安装

1. 打开[发布页面](https://github.com/cameleonnbss/Multi-Android/releases/tag/v0.3.2)，安装唯一的 APK：**`Multi-Android-0.3.2.apk`**。SHA-256 位于同一发布版本的 `SHA256SUMS` 中。
2. 打开 **Multi-Android**，阅读权限说明并允许通知和存储权限。
3. 在首页选择平台。在平台页面打开模块，或点击**下载**获取固件。查看进度，文件就绪后点击**启动**，文件会导入应用内模块。
4. 平台页面右上角的 **Téléchargements** 可以暂停、继续或删除下载。模块页面也可以从手机导入文件。

> GitHub Actions 构建使用临时调试密钥。安装此版本前请先卸载旧的 Multi-Android APK；引擎容器和模块空间会随应用一起删除。

## 许可与致谢

Multi-Android 以 [AGPL-3.0 许可](LICENSE) 发布，基于其他项目的工作，详见 [THIRD_PARTY.md](THIRD_PARTY.md)：AGPL-3.0 上游 HarmonyOS 引擎项目及贡献者、Mali GPU 移植 [adamk324](https://github.com/adamk324)、[iDroid](https://github.com/tiann/iDroid)、[AEmulator](https://github.com/uxazu/AEmulator)、[proot](https://proot-me.github.io/)、[Wine](https://www.winehq.org/)、[Box64](https://github.com/ptitSeb/box64)。

## 免责声明

Multi-Android 是独立项目，与 Huawei、Google、Apple、Vivo、MediaTek、Arm 无关。HarmonyOS、HUAWEI、Pura、MateBook、AppGallery 是 Huawei 的商标；Android 是 Google LLC 的商标；iOS 是 Apple Inc. 的商标。本仓库不包含 HUAWEI 固件、Apple 软件或 Google 专有镜像。
