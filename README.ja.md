<p align="center">
  <img src="docs/branding/banner.svg" alt="Multi-Android" width="100%">
</p>

<p align="center">
  HarmonyOS、iOS（iDroid）、Android、Linux、Windows を Android スマホで動かす。1 つのアプリ、1 つのパッケージ、1 つの APK。
</p>

<p align="center">
  <a href="LICENSE"><img src="https://img.shields.io/badge/license-AGPL--3.0-blue.svg" alt="License: AGPL-3.0"></a>
  <a href="https://github.com/cameleonnbss/Multi-Android/releases"><img src="https://img.shields.io/github/v/release/cameleonnbss/Multi-Android?include_prereleases&label=release" alt="Latest release"></a>
  <img src="https://img.shields.io/badge/platform-Android%2012%2B%20%C2%B7%20arm64-3ddc84?logo=android&logoColor=white" alt="Platform: Android 12+ · arm64">
</p>

<p align="center">
  <a href="README.md">English</a> · <a href="README.fr.md">Français</a> · <b>日本語</b> · <a href="README.zh.md">简体中文</a>
</p>

---

## Multi-Android とは

Multi-Android は、すべてのシステムを 1 つにまとめた Android アプリです。パッケージは `com.cameleonnbss.multiandroid`、APK は 1 つだけです。AGPL-3.0 の HarmonyOS エンジンの上流プロジェクトを基にしたフォークです。

- **権限オンボーディング**：初回起動時に通知（ダウンロード進捗）、ファームウェア保存（`Downloads/Multi-Android`）、アプリインストール（AEmulator と iDroid 用）を、短い説明とともに適切なタイミングで求めます。ホーム画面から再設定できます。
- **ホーム画面**：HarmonyOS、iOS、Android、Linux、Windows の 5 つのプラットフォームカードを表示します。カードをタップすると各ページへ移動します。
- **プラットフォームページ**：公式ソースからダウンロードできるファームウェアとアプリを一覧表示し、**ダウンロード**ボタン、リアルタイムの進捗、準備完了時の**起動**ボタンを備えます。内蔵の HarmonyOS エンジンと 32 ソースのカタログもここから利用できます。

互換性ラベルは **Compatible**、**Peut fonctionner**、**Incompatible** の 3 つだけです。Incompatible の項目は短い理由とともにダウンロードをブロックします。

## プラットフォーム

| プラットフォーム | ページの内容 |
|---|---|
| **HarmonyOS** | 内蔵エンジンと HUAWEI サーバーからのファームウェアダウンロード（スマホ 7 GB、デスクトップ 12 GB）。ボタン 1 つでエンジンを起動します。別 APK は不要です。 |
| **iOS** | iDroid（`dev.idroid.panel`）を公式 GitHub リリースからワンタップで取得し、ページから起動します。iOS ファームウェアは iDroid 内で取得します。 |
| **Android** | AEmulator（`app.aemu`、公式 `app.aemu.apk`、GPL-3.0）をワンタップで取得。LineageOS、Evolution X、/e/OS、GrapheneOS、crDroid、Samsung、Vivo OriginOS、Xiaomi、OPPO、OnePlus、Nothing、Honor、Huawei、Google Pixel、AOSP GSI など 32 の公式ソースを内蔵し、ZIP、tar.md5、tgz、イメージを直接ダウンロードして SHA-256 を確認します。 |
| **Linux** | DroidLux、Termux、DroidNative、Linux-For-Android、Andronix、UserLAnd、proot-distro を直接ダウンロードまたは公式ページから利用します。 |
| **Windows** | Winlator と Mobox で Windows アプリとゲームを実行します。完全な Windows は Incompatible で、無効な **「En développement」** ボタンを表示します。 |

## インストール

1. [リリースページ](https://github.com/cameleonnbss/Multi-Android/releases/tag/v0.3.1) を開き、唯一の APK **`Multi-Android-0.3.1.apk`** をインストールします。SHA-256 は同じリリースの `SHA256SUMS` にあります。
2. **Multi-Android** を開き、権限の説明を読んで通知とストレージを許可します。アプリのインストールも同時に許可できます。
3. ホーム画面でプラットフォームを選択し、ページで **ダウンロード** をタップします。進捗を確認し、準備ができたら **起動** をタップします。ファームウェアは AEmulator がインストールされていればそこで開き、APK は Android のインストーラーを開きます。
4. プラットフォームページ右上の **Téléchargements** で一時停止、再開、削除、完了ファイルを開く操作ができます。

> GitHub Actions のビルドは一時的なデバッグ鍵で署名されます。このバージョンをインストールする前に古い Multi-Android APK をアンインストールしてください。エンジンのコンテナも一緒に削除されます。

## ライセンスとクレジット

Multi-Android は [AGPL-3.0 ライセンス](LICENSE) で公開されています。他のプロジェクトの成果を基にしており、[THIRD_PARTY.md](THIRD_PARTY.md) に記載しています：AGPL-3.0 の上流 HarmonyOS エンジンプロジェクトと貢献者、Mali GPU ポートの [adamk324](https://github.com/adamk324)、[iDroid](https://github.com/tiann/iDroid)、[AEmulator](https://github.com/uxazu/AEmulator)、DroidLux、Andronix、Linux-For-Android、DroidNative、Termux + proot-distro、UserLAnd、Winlator、Mobox。

## 免責事項

Multi-Android は独立したプロジェクトであり、Huawei、Google、Apple、Vivo、MediaTek、Arm とは関係ありません。HarmonyOS、HUAWEI、Pura、MateBook、AppGallery は Huawei の商標、Android は Google LLC の商標、iOS は Apple Inc. の商標です。このリポジトリには HUAWEI のファームウェア、Apple のソフトウェア、Google の独自イメージは含まれていません。
