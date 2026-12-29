<p align="center">
  <img src="docs/branding/banner.svg" alt="Multi-Android" width="100%">
</p>

<p align="center">
  HarmonyOS、iOS（iDroid）、Android、Linux、Windows の各モジュールを 1 つの Android アプリに。1 つのパッケージ、1 つの APK、外部アプリは不要です。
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

Multi-Android は、すべてのシステムを 1 つにまとめた Android アプリです。パッケージは `com.cameleonnbss.multiandroid`、APK は 1 つだけです。すべてがアプリの中で完結します。別のエミュレーターアプリも、モジュール用の APK ダウンロードも、エンジンを取得するストアや GitHub へのリンクもありません。AGPL-3.0 の HarmonyOS エンジンの上流プロジェクトを基にしたフォークです。

- **権限オンボーディング**：初回起動時に通知（ダウンロード進捗）とファームウェア保存（`Downloads/Multi-Android`）の権限を、短い説明とともに適切なタイミングで求めます。ホーム画面から再設定できます。
- **ホーム画面**：HarmonyOS、iOS、Android、Linux、Windows の 5 つのプラットフォームカードを表示します。カードをタップすると各ページへ移動します。
- **プラットフォームページ**：各ページにエンジンモジュールと公式ソースからダウンロードできるファームウェアを表示し、**ダウンロード**ボタン、リアルタイムの進捗、準備完了時の**起動**ボタンを備えます。**起動**をタップすると、完了したファイルがアプリ内のプラットフォームモジュールにインポートされます。

互換性ラベルは **Compatible**、**Peut fonctionner**、**Incompatible** の 3 つだけです。Incompatible の項目は短い理由とともにダウンロードをブロックします。

## プラットフォームモジュール

| プラットフォーム | アプリの中身 |
|---|---|
| **HarmonyOS** | 完全な内蔵エンジン。コンテナを作成し、HUAWEI サーバーからファームウェアをダウンロードして（スマホ 7 GB、デスクトップ 12 GB）、アプリ内でシステムを起動します。別 APK は不要です。 |
| **iOS** | iOS モジュール（iDroid、GPL-3.0）をアプリ内に統合。専用のファームウェア領域、IPSW のインポート、形式と空き容量の確認。iDroid のエンジン本体はまだ APK に統合されておらず、モジュールは **En développement** と表示します。 |
| **Android** | Android モジュール（AEmulator、GPL-3.0）をアプリ内に統合。専用領域、recovery ZIP、Odin tar.md5、ファクトリーイメージ、GSI、システムイメージのインポート、形式と空き容量の確認。さらに公式カタログ（LineageOS、Evolution X、/e/OS、GrapheneOS、crDroid、Samsung、Vivo OriginOS、Xiaomi、OPPO、OnePlus、Nothing、Motorola、Honor、Huawei、Google Pixel、AOSP GSI など）を内蔵し、ZIP、tar.md5、tgz、イメージを直接ダウンロードして SHA-256 を確認します。AEmulator のエンジン本体はまだ APK に統合されておらず、モジュールは **En développement** と表示します。 |
| **Linux** | Linux モジュール（proot、GPL-2.0）をアプリ内に統合。専用領域と Linux ディストリビューションのアーカイブのインポート。ページには Alpine、Debian、Ubuntu Base、Arch Linux ARM、Kali の公式ページを表示します。proot バイナリと内蔵ターミナルはまだ APK に統合されておらず、モジュールは **En développement** と表示します。 |
| **Windows** | Windows モジュール（Wine、LGPL-2.1、Box64、MIT）をアプリ内に統合。アプリとゲーム用の専用領域。Wine と Box64 のランタイムはまだ APK に統合されておらず、モジュールは **En développement** と表示します。完全な Windows は Incompatible で、無効な **「En développement」** ボタンを表示します。 |

## インストール

1. [リリースページ](https://github.com/cameleonnbss/Multi-Android/releases/tag/v0.3.3) を開き、唯一の APK **`Multi-Android-0.3.3.apk`** をインストールします。SHA-256 は同じリリースの `SHA256SUMS` にあります。
2. **Multi-Android** を開き、権限の説明を読んで通知とストレージを許可します。
3. ホーム画面でプラットフォームを選択し、ページでモジュールを開くか **ダウンロード** をタップします。進捗を確認し、準備ができたら **起動** をタップします。ファイルはアプリ内モジュールにインポートされます。
4. プラットフォームページ右上の **Téléchargements** で一時停止、再開、削除ができます。モジュールページからは端末内のファイルもインポートできます。

> GitHub Actions のビルドは一時的なデバッグ鍵で署名されます。このバージョンをインストールする前に古い Multi-Android APK をアンインストールしてください。エンジンのコンテナとモジュール領域も一緒に削除されます。

## ライセンスとクレジット

Multi-Android は [AGPL-3.0 ライセンス](LICENSE) で公開されています。他のプロジェクトの成果を基にしており、[THIRD_PARTY.md](THIRD_PARTY.md) に記載しています：AGPL-3.0 の上流 HarmonyOS エンジンプロジェクトと貢献者、Mali GPU ポートの [adamk324](https://github.com/adamk324)、[iDroid](https://github.com/tiann/iDroid)、[AEmulator](https://github.com/uxazu/AEmulator)、[proot](https://proot-me.github.io/)、[Wine](https://www.winehq.org/)、[Box64](https://github.com/ptitSeb/box64)。

## 免責事項

Multi-Android は独立したプロジェクトであり、Huawei、Google、Apple、Vivo、MediaTek、Arm とは関係ありません。HarmonyOS、HUAWEI、Pura、MateBook、AppGallery は Huawei の商標、Android は Google LLC の商標、iOS は Apple Inc. の商標です。このリポジトリには HUAWEI のファームウェア、Apple のソフトウェア、Google の独自イメージは含まれていません。
