<p align="center">
  <img src="docs/branding/banner.svg" alt="Multi-Android" width="100%">
</p>

<p align="center">
  <b>Multi-Android</b> — HarmonyOSをAndroidスマホで動かすDroidmonyの拡張フォークです。rootも仮想マシンも使いません。
</p>

<p align="center">
  <a href="#はじめかた">はじめかた</a> ·
  <a href="docs/devices.md">対応するスマホ</a> ·
  <a href="#仕組み">仕組み</a> ·
  <a href="docs/building.md">ビルド</a> ·
  <a href="README.md">English</a> ·
  <a href="README.fr.md">Français</a> ·
  <a href="README.zh.md">简体中文</a>
</p>

---

**Multi-Android** は [NarYuki/Droidmony](https://github.com/NarYuki/Droidmony) のコミュニティフォークです。Droidmonyのライセンス（AGPL-3.0）とクレジット、ランタイムはそのままに、より多くのスマホへの対応を目指します。Snapdragon/Adreno搭載機、MediaTek Dimensity + Mali/Immortalis搭載機（最初の対象は Vivo X200 Pro、PD2405 / V2405A、Dimensity 9400 MT6991 + Immortalis-G925 MC12）を対象とし、動かないスマホについても理由をはっきり示します。HarmonyOSと [iDroid](https://github.com/tiann/iDroid)（Android上のiOS）、Linux、Windowsを1つの入口から選べるハブアプリも追加します。

Droidmonyは、HUAWEI純正のHarmonyOS 7をAndroidスマホで起動します。プログラムはスマホのCPUで直接動き、カーネルの役目はDroidmonyのランタイムが引き受けます。Pura 70 Pro+のHarmonyOSに加えて、MateBook ProのデスクトップHarmonyOSも動きます。

> **開発中です。** 動かない機能や表示の不具合が残っています。Snapdragon搭載スマホに対応しています。Mali・ImmortalisのGPUは試験中です（[一覧](docs/mali.md)）。Xiaomi 15T Pro（Dimensity 9400+、Immortalis-G925 MC12）では起動し、初期設定、ロック画面、ホーム画面、設定が表示できます。Vivo X200 Pro（Dimensity 9400、Immortalis-G925 MC12）は同じ経路で動く見込みですが、まだ試していません。詳しくは [対応するスマホ](docs/devices.md) をご覧ください。

## できること

- **複数のコンテナ。** スマホ用とデスクトップ用のHarmonyOSを並べて、アプリもデータも別々に持てます。
- **GPU描画。** 画面、ガラス表現、WebGLをスマホのGPUで描きます。120Hzの画面にも対応しています。
- **音とカメラ。** HarmonyOSから、Androidのスピーカー、マイク、カメラを使えます。
- **Androidと連動。** ネットワーク、SIMの状態、電池、画面の明るさ、時計、タイムゾーンはAndroidに合わせて変わります。
- **`.hap` をインストール。** 未署名でも、Droidmonyがスマホ上で署名して入れます。
- **システムの編集。** 型番やシリアル番号を変えたり、rootシェルやログ、HUAWEI純正のリカバリーを開いたりできます。
- **3本指メニュー。** 上からスワイプすると、PC配列のキーボード、パフォーマンス表示、電源メニューが出ます。画面上のボタンでも開けます。

## 未対応・これから

これから取り組みたいものです。順番は決めていません。協力も歓迎します。

- **Adrenoと、新しいMali・Immortalis以外のGPU。** XclipseやPowerVRを積んだスマホと、G57・G68・G77・G78などの古いMaliではまだ動きません（[一覧と理由](docs/devices.md)、[Maliの詳細](docs/mali.md)）。
- **AppGalleryからのダウンロード。** HUAWEIの実機だけが持つ証明書を求められるため、使えません。HUAWEI IDのログインはできます。アプリは `.hap` ファイルをDroidmonyからインストールできます。
- **通話とSMS。** SIMの状態は表示されますが、HarmonyOSから電話やSMSは使えません。
- **Bluetooth、NFC、位置情報。**
- **モーションセンサー、振動、指紋認証。**
- **USB。** USB端子につないだ機器は、HarmonyOSからは見えません。キーボードとマウスだけは、Android経由で使えます。デバッグはWi-Fi経由だけで、まだ十分に試していません。
- **スリープ中のアラーム。** HarmonyOSからAndroidのスリープを解除できません。
- **HarmonyOS内からのシステム更新。** 正しく更新できるかどうかは、まだ確認していません。
- **カメラの撮影モード。** ポートレート、夜景、プロの各モードで撮っても、通常の写真と同じ仕上がりになります。
- **HDR。** オンにできますが、まだ試験中です。
- **複数コンテナの同時起動。** コンテナはいくつでも作れますが、動かせるのは1つずつです。
- **ほかの機種のファームウェア。** 試したのはPura 70 Pro+とMateBook Proだけです。

## 仕組み

HarmonyOSのプロセスは、1つずつがアプリの中の普通のLinuxプロセスとして動きます。Androidのカーネルに無い機能や、アプリには許されないシステムコールは、Droidmonyのランタイムが代わりに処理します。

描画はMesaのTurnipドライバ（Adreno）かPanVKドライバ（Mali・Immortalis、Armのkbaseカーネルドライバ）にHarmonyOS用の層を重ねて、スマホのGPUに渡します。画面、タッチ、音、動画、カメラ、Wi-Fi、SIMは専用のドライバがAndroidにつなぎます。

詳しくは [docs/how-it-works.md](docs/how-it-works.md)（英語）へ。

## はじめかた

1. [リリース](https://github.com/cameleonnbss/Multi-Android/releases)からAPKをダウンロードして、インストールします。[自分でビルド](docs/building.md)することもできます。
2. Droidmonyを開き、初回セットアップで電池とプロセス数の制限を外します。HarmonyOSは100個以上のプロセスを使います。
3. コンテナを作ります。ファームウェアはアプリがHUAWEIのサーバーからダウンロードします（7GB、デスクトップは12GB）。手持ちのアップデートファイルも使えます。コンテナの作成には13GB（デスクトップは22GB）の空き容量が必要です。
4. 起動して、初期設定を進めます。

Android 12以降、カーネル4.19以上が必要です。**新しいMali・MediaTekスマホでの初回起動は、スマホが再起動することがあります。** ほかのアプリの作業を先に保存してください。対応機種は [docs/devices.md](docs/devices.md) をご覧ください。

## ハブアプリ

`hub/` には別APKの「Multi-Android」ハブアプリがあります。最初に電池・バックグラウンド・子プロセス制限・権限・不明なアプリのインストールを一度だけ設定し、その後「システムを選ぶ」画面で HarmonyOS、iOS（iDroid）、Linux、Windows、Androidの情報を選べます。APKは各プロジェクトの公式GitHubリリースから直接ダウンロードし、SHA-256を表示します。ファームウェアは各エンジンが配布元から直接取得し、ハブはファームウェアを同梱・再配布しません。

## 参加する

不具合、要望、スマホでの動作報告は[issue](https://github.com/cameleonnbss/Multi-Android/issues/new/choose)へお願いします。プルリクエストの送り方は[CONTRIBUTING.ja.md](CONTRIBUTING.ja.md)にあります。アプリの翻訳も受け付けています（[翻訳のしかた](docs/translating.ja.md)）。脆弱性は[非公開で報告](SECURITY.md#セキュリティ)してください。

## 権利表記

Droidmonyは独立したプロジェクトで、HuaweiやGoogleとは関係ありません。HarmonyOS、HUAWEI、Pura、MateBook、AppGalleryはHuaweiの商標、AndroidはGoogle LLCの商標です。Multi-Androidは独立したフォークで、Huawei、Google、Vivo、MediaTek、Arm、Appleとは関係ありません。このリポジトリにHUAWEIのファームウェアやAppleのソフトウェアは含まれていません。

アイコンのドロイドは、Googleが作成・公開したAndroidロボットを改変したもので、[クリエイティブ・コモンズ 表示3.0](https://creativecommons.org/licenses/by/3.0/)に従って使っています。

## ライセンス

[AGPL-3.0](LICENSE)。他の人の成果物はそれぞれのライセンスに従います（[THIRD_PARTY.md](THIRD_PARTY.md)）。

## 謝辞

Droidmonyは[iDroid](https://github.com/tiann/iDroid)に着想を得ました。Droidmonyを作ったNarYukiと貢献者の皆さんに心から感謝いたします。

Mali GPUへの移植は[adamk324](https://github.com/adamk324)によるものです。MesaのPanVKと、Armのカーネルドライバ向けの[panvk-kbase-android](https://github.com/zenithblue-oss/panvk-kbase-android)のパッチを土台にしています。
