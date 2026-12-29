# Firmware sources wired in the Emulator app

> Note for v0.3.2: external engine apps (AEmulator, iDroid, Winlator, Mobox, Termux) are no longer downloaded, installed or linked by the app. Each platform has a module inside Multi-Android; see `docs/notes/0.3.2.md`. Some older catalogue sections below describe the former layout.

All URLs below were checked on **2026-12-29** from the build environment with `curl`
(browser User-Agent). "Live" means the endpoint answered with valid data (HTTP 200 and
the expected JSON/HTML). "Blocked" means the URL is the official one but automated
checks were refused or the data is client-rendered. The same status is shown in the app
(`verified` field of each source in `catalogue.json`).

Only official project, vendor or Google sources are used. No mirrors, no third-party
firmware sites. No firmware file is stored in this repository.

## 0. Android emulator — AEmulator

| Source | Official URL | API / format | Status 2026-12-29 | Notes |
| --- | --- | --- | --- | --- |
| AEmulator (`app.aemu`) | https://github.com/uxazu/AEmulator | GitHub releases API `repos/uxazu/AEmulator/releases?per_page=3`. Latest: `0.0.0.3` (pre-release, 2026-10-18), asset `app.aemu.apk` (69,961,439 bytes, digest `sha256:ad4acbfc9cdab3d1ecfb592b6d25acc4a63bca5f10fb5fe204b06a45cb27b6b8`); older `0.0.0.2` `AEmulator-app.aemu.apk`, `0.0.0.1` `AEmulator-0.0.0.1.apk`. Package `app.aemu`, launcher activity `app.aemu/.ui.MainActivity` (checked in `app/src/main/AndroidManifest.xml` and `app/build.gradle.kts` of the repo; the activity also has a VIEW intent for `content`/`file` with zip/tar/gzip/octet-stream). | **Live.** Releases and digests returned by the GitHub API. GPL-3.0. | The app downloads the official APK (SHA-256 from the GitHub digest), offers Install, then Open in AEmulator for supported files. A second asset `app.aemu.0003.apk` (package `app.aemu.v0003`) and the clone builds are filtered out. Requirements: Android 8.0+, arm64-v8a, 1–3 GB free per firmware, no root. |

## 1. Android custom ROMs

| Source | Official URL | API / format | Status 2026-12-29 | Notes |
| --- | --- | --- | --- | --- |
| LineageOS | https://download.lineageos.org/ | `GET /api/v2/devices/{codename}/builds` (JSON array; each build has `version`, `date`, `files[]` with `url`, `sha256`, `size`, `os_sdk_level`, `type`). Device list parsed live from https://wiki.lineageos.org/devices/ (627 codenames extracted during the check). | **Live.** `caiman` (Pixel 9 Pro) returned Android 17 / LineageOS 24.0 nightly with SHA-256 and size. `/api/v2/devices` (list) is 404, hence the wiki device list. | Direct download (mirrorbits.lineageos.org). SHA-256 verified. |
| Evolution X | https://evolution-x.org/devices | OTA repo https://github.com/Evolution-X/OTA (branch `cnb`): `GET raw.githubusercontent.com/Evolution-X/OTA/cnb/builds/{Codename}.json` → `response[]` with `filename`, `download`, `size`, `sha256`, `version`, `timestamp`. 42 devices embedded. | **Metadata live.** Raw JSON answered for all 42 codenames. `evolution-x.org` and `cdn.evolution-x.org` return **HTTP 403** to curl (Cloudflare bot check). | Download URL is `cdn.evolution-x.org/.../download`. In-app download may be refused by Cloudflare; the app offers "Open in browser". |
| /e/OS | https://doc.e.foundation/devices | `GET https://images.ecloud.global/api/v2/devices?page_size=100&page=N` (298 devices) and `GET /api/v2/devices/{device}/downloads` → `builds[].files[]` with `url`, `sha256`, `size`, `filename`, `ftype`. | **Live.** `caiman` returned 16.7 KB of JSON with SHA-256, Android 15, size 2.0 GB. | Direct download from images.ecloud.global. SHA-256 verified. |
| GrapheneOS | https://grapheneos.org/releases | HTML page parsed live: `<section id=codename>` + `releases.grapheneos.org/{codename}-install-{version}.zip` / `-ota_update-{version}.zip` / `.sig`. | **Live.** 25 devices listed (Pixel 11 series … Pixel 9 Pro `caiman` 2026122600), direct zip URLs answer. | Publishes detached `.sig` signatures, not SHA-256. The app lists install and OTA zips (signature links shown in notes). |
| crDroid | https://crdroid.net/devices | `/devices` HTML parsed live (cards: codename, device name, version links `codename/NN`); version page parsed live for `sourceforge.net/projects/crdroid/files/...zip/download`. | **Device page live.** `caiman/13` page lists crDroid 17.0 (Android 17) zip link on SourceForge. SourceForge download URL returned **HTTP 403** to curl. | Hosted on SourceForge; may refuse non-browser clients. The app offers "Open in browser". No SHA-256 shown on the device page. |
| CalyxOS | https://calyxos.org/install/ | Portal only. Device pages `calyxos.org/install/devices/<codename>` (live, e.g. `/caiman`), installer https://install.calyxos.org. | **Pages live.** `release.calyxinstitute.org` returned HTTP 403 (`Access Denied`); no public direct file link found. | Installed through the official browser installer (WebUSB). App opens the pages and gives steps. |
| PixelExperience | https://download.pixelexperience.org/devices | Portal only. Device page `/{codename}` (live, e.g. `/lavender`); changelog links redirect to `get.pixelexperience.org` which returns **HTML, not a zip**. | **Pages live, legacy.** Latest builds on the site are from 2024. | Treated as an archive; app opens the official pages. |
| AOSP GSI | https://developer.android.com/topic/generic-system-image/releases | Static direct links on `dl.google.com/developers/android/.../images/gsi/` (arm64 AOSP and arm64+GMS, Android 16 `CP11.251209.009.A1` and Android 17 beta `DP11.261109.014`). | **Live.** Links extracted from the official page. | Direct download. Works on Treble arm64 devices (fastboot / DSU). |
| Paranoid Android | https://paranoidandroid.co/ | Portal only. | **Not reachable** (HTTP 403, Cloudflare challenge). | Kept for reference. No build list. |

## 2. Stock / OEM firmware

OEM firmware is mostly delivered by vendor tools or updates on the phone. No shady
mirrors are used. Where the vendor publishes direct packages, the official page links
to them; otherwise the app shows the official page and steps.

| Brand | Official URL(s) | Format | Status 2026-12-29 | Notes |
| --- | --- | --- | --- | --- |
| Google Pixel | https://developers.google.com/android/images · https://developers.google.com/android/ota | Factory image + full OTA pages. The device table is rendered by JavaScript; the `.md` variant has no table. | **Pages live** (HTTP 200), table not present in raw HTML. | Portal: app opens the official pages. Tables give direct `dl.google.com` zips for each device (Pixel 9 Pro = `caiman`). |
| Samsung Galaxy | https://www.samsung.com/us/support/owners/app/smart-switch/ · https://www.samsung.com/fr/support/ | Smart Switch (PC/mobile) and FUS update servers; no public raw firmware listing. | **Pages live** (US Smart Switch page, FR/US support pages HTTP 200; FR Smart Switch URL is 404 and not used). | Portal with steps. No direct link by design (Samsung does not publish one). |
| Vivo / OriginOS | https://www.vivo.com/en/support/system-update · https://www.vivo.com/in/support/upgradePackageHome · https://www.vivo.com/in/support/upgradePackageData?id=246 · https://www.vivo.com.cn/service.html · https://www.vivo.com/fr/support | Official update portals; China upgrade pages (`vivo.com.cn/upgrade/detail?modelId=...`) link to direct `sysupwrdl.vivo.com.cn` zip packages. India packages need the on-page verification code. | **Pages live** (all listed URLs HTTP 200; `vivo.com.cn/upgrade/` root is 404 but `upgrade/detail?modelId=245&type=1` is 200). | X200 Pro (PD2405 / V2405A): India page id=246, global system-update page, China service portal. Portal with steps. |
| Xiaomi / Redmi / POCO | https://new.c.mi.com/global/miuidownload/index · https://hyperos.mi.com/ · https://www.mi.com/global/support/ | Official MIUI/HyperOS recovery ROM listing (zips served from Xiaomi domains). | **Pages live** (HTTP 200). | Portal: app opens the official ROM page; user picks device/region and downloads. |
| OPPO / ColorOS | https://www.oppo.com/en/rom · https://www.oppo.com/en/support/ | ColorOS Assistant / System Upgrade Tool (Windows), support pages. | **Pages live** (HTTP 200). `support.oppo.com/fr/software-update/` returned 403 and is not used. | Portal with steps. |
| OnePlus / OxygenOS | https://www.oneplus.com/support | Support pages; updates on the phone. | **Live** (HTTP 200). `oneplus.com/global/support/software-update` is 404 and not used. | Portal with steps. No public raw firmware list. |
| Realme / realme UI | https://www.realme.com/in/support/software-update · https://www.realme.com/eu/support/software-update · https://www.realme.com/support | realme UI Update Tool (Windows), regional pages. | **Live** (HTTP 200). | Portal with steps. |
| Nothing / Nothing OS | https://us.nothing.tech/nothing-os · https://support.nothing.tech/hc/en-us/articles/16770210422545-How-do-I-download-the-latest-firmware | Nothing OS page (Open Beta), support article. | **Page live** (HTTP 200); support article returned 403 to curl (bot check) and opens in the browser. | Normal updates are OTA on the phone; Open Beta is on the Nothing OS page. Portal. |
| Motorola | https://en-us.support.motorola.com/app/answers/detail/a_id/158726 · https://support.motorola.com/ | Software Fix / Rescue and Smart Assistant (Lenovo official installer), support. | **Blocked** (HTTP 403 to curl on support pages); official Lenovo installer link is listed on the page. | Portal with steps; pages open in the browser. |
| Honor | https://www.honor.com/global/support/content/en-us15847981 · https://www.hihonor.com/global/support/ | System update guide, support pages. | **Live** (HTTP 200). | Honor does not publish raw firmware files. Portal with steps. |
| Huawei / EMUI | https://consumer.huawei.com/en/support/ · https://consumer.huawei.com/fr/support/ | Support pages. | **Live** (HTTP 200). | No public raw firmware list from Huawei. Portal with steps. (HarmonyOS engine is separate, see section 4.) |

## 3. iOS — iDroid

| Source | Official URL | API / format | Status 2026-12-29 | Notes |
| --- | --- | --- | --- | --- |
| iDroid (`dev.idroid.panel`) | https://github.com/tiann/iDroid | GitHub API `repos/tiann/iDroid/releases?per_page=3` → `iDroid-beta.apk` + `.sha256`, `iDroid-v0.13.0.apk`, … | **Live.** Repo active (pushed 2026-12-29, GPL-3.0); releases and APK assets present. | The app downloads the official APK and offers "Open iDroid" when the package is installed. iDroid itself fetches "firmware iOS global" from Apple servers; the Emulator app never hosts Apple firmware. |

## 4. HarmonyOS — Multi-Android engine

| Source | Official URL | API / format | Status 2026-12-29 | Notes |
| --- | --- | --- | --- | --- |
| Multi-Android engine (Droid Harmony Enhanced) | https://github.com/cameleonnbss/Multi-Android | GitHub releases API (`{repo}/releases`); assets filtered to `.apk` and `SHA256SUMS`. | **Live, no release yet** (API returns `[]`). The main agent publishes the engine release on this fork. | Once published, its APK appears automatically. Firmware (~7 GB phone / ~12 GB desktop) is downloaded by the engine from Huawei servers. |
| Multi-Android (upstream) | https://github.com/NarYuki | GitHub releases API; assets `Multi-Android-0.2.0.apk`, `Multi-Android-0.1.0.apk`, `SHA256SUMS`. | **Live.** Releases v0.2.0 and v0.1.0 with APK + SHA256SUMS. | Same engine family. Requirements shown in the app. |

## 5. Linux

| Source | Official URL | API / format | Status 2026-12-29 | Notes |
| --- | --- | --- | --- | --- |
| Termux | https://termux.dev/ (F-Droid) | F-Droid API `https://f-droid.org/api/v1/packages/com.termux` → suggested version code 1002 (0.118.3); APK `https://f-droid.org/repo/com.termux_1002.apk` (HEAD 200, `application/vnd.android.package-archive`). | **Live.** | APK from official F-Droid repo. No root. |
| DroidLux | https://github.com/Thorrden/DroidLux | GitHub releases: v0.4.0 assets `DroidLux-v0.4.0-arm64-v8a.apk`, `-universal.apk` (debug excluded). | **Live** (pushed 2026-12-12, Apache-2.0). | Full Linux desktop, no root; downloads the distro on first start. |
| Andronix | https://andronix.app/ | Portal: Google Play (https://play.andronix.app/), GitHub `AndronixApp/andronix` (release v2.1.6 has no assets), https://docs.andronix.app/. | **Live** (site and repo HTTP 200). | Termux + proot, no root. Does not run directly: works inside Termux. Marked "May work" with that reason. |
| DroidNative | https://github.com/DroidNative/DroidNativeApp | GitHub releases: `beta-0.1` with `app-fdroid-release.apk`, `app-play-release.apk` (play-release is filtered; debug excluded). | **Live** (GPL-3.0). | Linux desktop apps in their own windows; Void Linux; ~1 GB on first start; no root. |
| Linux-For-Android | https://github.com/pdev-labs/Linux-For-Android | GitHub releases: `rolling-latest` pre-release (`linux-for-android-rolling.tar.gz`, `SHA256SUMS`) and stable v1.7.1. | **Live** (docs at https://docs.pdevlabs.me/linux-for-android). | Does not run directly: bash installer + manager inside Termux (proot-distro), not a standalone APK; no root. |
| proot-distro | https://github.com/termux/proot-distro | Portal. GitHub releases v5.12.0 (no APK assets; installed inside Termux with `pkg install proot-distro`). | **Live**. | Does not run directly: Termux plugin. |

## 6. Windows (Wine / PC games)

Separated in the app: **Windows applications and games** (Winlator, Mobox, GameHub, marked "May work" with limits) and a **"Windows complet (bureau PC)"** row marked **In development** (`wip: true`, disabled button, no download). A complete Windows desktop cannot boot on a stock Android phone today.

| Source | Official URL | API / format | Status 2026-12-29 | Notes |
| --- | --- | --- | --- | --- |
| Winlator | https://github.com/brunodev85/winlator | GitHub releases: v11.3.0 asset `Winlator_11.3.apk` (157.7 MB). | **Live**. | Wine + Box64/Box86 + Turnip; no root; Adreno recommended, Mali/Immortalis limited. |
| Mobox | https://github.com/olegos2/mobox | Portal. GitHub repo archived 2024-11-23, no releases. | **Repo reachable, archived, no releases.** | Does not run directly: Wine + Box64 inside Termux; follow README. No APK published. |
| GameHub | https://gamehub.xiaoji.com/ · https://play.google.com/store/apps/details?id=com.xiaoji.egggame | Portal; official APK on the site, Play Store build. | **Live** (HTTP 200). | GameSir/Xiaoji PC emulator + cloud gaming; needs a Steam/Epic/GOG account for store games. |
| Windows complet (bureau PC) | https://learn.microsoft.com/windows/arm/ | Status row only, no file. | **Not possible today** on a stock Android phone. | `wip: true`: disabled button "In development" ("En développement"), no download offered. |

The AEmulator entry and the Windows-complete row are added by
`emulator/app/src/main/assets/catalogue-extra.json`, merged over `catalogue.json` at
load time. Mobox, Andronix, Linux-For-Android and proot-distro notes are patched the
same way.

## Compatibility gating

Sources, firmware files and engines show **Compatible**, **May work** or **Incompatible**
from the detected phone (SoC, GPU, arm64, Android version, free storage). Rules are in
`emulator/app/src/main/java/dev/multiandroid/emulator/Compat.kt` and summarised in
`docs/emulator.md`. An Incompatible file has its Download button disabled with a one-line
reason, and the downloader refuses to start it.

## Not wired / rejected

- Third-party firmware mirrors (SamFirm-like sites, SamMobile, firmwares from random
  Telegram channels, etc.): refused, to respect the "official sources only" rule.
- Samsung FUS direct download: no public, documented, stable API from Samsung; kept as
  Smart Switch instructions only.
- Apple IPSW files: not hosted here; iDroid downloads them from Apple's servers itself.
- Third-party APKs: never copied into the repo; they are fetched from their official
  GitHub or F-Droid releases (AEmulator, iDroid, DroidLux, Winlator, …).
- Windows desktop download: rejected, no official or reliable method; shown as
  "In development" only.

## How the checks were run

```sh
curl -sSL -D - -o /tmp/out -A "Mozilla/5.0 (Linux; Android 16; Pixel 9) AppleWebKit/537.36 Chrome/140 Mobile Safari/537.36" <url>
# JSON APIs: inspected the response with python3 -m json.tool
# GitHub: https://api.github.com/repos/<repo> and /releases
```

Re-run the same commands (or tap "Refresh catalogue" after editing it) when a source
changes; update `verified` in `catalogue.json` and this file.
