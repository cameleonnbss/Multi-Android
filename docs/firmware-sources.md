# Firmware sources in Multi-Android

This page lists the official sources wired in the firmware catalogue of Multi-Android
v0.6.0 (`app/src/main/assets/catalogue.json`, merged with `catalogue-extra.json`).
The app opens official pages or APIs only. No firmware file is stored in this
repository, and no third-party mirror is used.

The URLs below were checked on **2026-12-29** from the build environment with `curl`
and a browser User-Agent. "Live" means the endpoint answered with valid data (HTTP 200
and the expected JSON, HTML or archive). "Blocked" means the official URL refused
automated checks or its data is rendered by JavaScript; the page still opens in the
browser. The same status is shown in the app (`verified` field of each source).

## Android custom ROMs

| Source | Official URL | API / format | Status 2026-12-29 | Notes |
| --- | --- | --- | --- | --- |
| LineageOS | https://download.lineageos.org/ | Device list from https://wiki.lineageos.org/devices/; builds from `GET {api}/devices/{codename}/builds` (JSON array with `version`, `date`, `files[]`: `url`, `sha256`, `size`, `os_sdk_level`, `type`) | **Live.** `caiman` (Pixel 9 Pro) returned Android 17 / LineageOS 24.0 nightly with SHA-256 and size. | Direct download from `mirrorbits.lineageos.org`. SHA-256 verified. |
| Evolution X | https://evolution-x.org/devices | OTA repo `Evolution-X/OTA` branch `cnb`: `GET raw.githubusercontent.com/Evolution-X/OTA/cnb/builds/{Codename}.json` → `response[]` with `filename`, `download`, `size`, `sha256`, `version`, `timestamp`. 42 devices embedded. | **Metadata live** for all 42 codenames. `evolution-x.org` and `cdn.evolution-x.org` return HTTP 403 to `curl` (Cloudflare). | Download URL is `cdn.evolution-x.org/.../download`. The app offers **Open in browser** when a server refuses non-browser clients. |
| /e/OS | https://doc.e.foundation/devices | `GET {api}/devices?page_size=100&page=N` (298 devices) and `GET {api}/devices/{device}/downloads` → `builds[].files[]` with `url`, `sha256`, `size`, `filename`, `ftype` | **Live.** `caiman` returned JSON with SHA-256, Android 15 and 2.0 GB size. | Direct download from `images.ecloud.global`. SHA-256 verified. |
| GrapheneOS | https://grapheneos.org/releases | HTML page parsed live: `<section id=codename>` and `releases.grapheneos.org/{codename}-install-{version}.zip` / `-ota_update-{version}.zip` / `.sig` | **Live.** 25 Pixel devices listed, direct ZIP URLs answer. | Publishes detached `.sig` signatures, not SHA-256. The app lists install and OTA ZIPs and shows the signature URL in the notes. Pixel devices only. |
| crDroid | https://crdroid.net/devices | `/devices` HTML parsed live (cards: codename, device name, version links `codename/NN`); version pages parsed for `sourceforge.net/projects/crdroid/files/...zip/download` | **Device page live.** `caiman/13` lists crDroid 17.0 (Android 17). SourceForge download URL returned HTTP 403 to `curl`. | Hosted on SourceForge; the app offers **Open in browser** when needed. No SHA-256 on the page. |
| CalyxOS | https://calyxos.org/install/ | Portal only. Device pages `calyxos.org/install/devices/<codename>`, installer https://install.calyxos.org | **Pages live.** `release.calyxinstitute.org` returned HTTP 403 and has no public direct file link. | Installed through the official browser installer (WebUSB). App opens the pages and gives the steps. Pixel only. |
| PixelExperience | https://download.pixelexperience.org/devices | Portal only. Device pages and changelog links | **Pages live, legacy.** Latest builds on the site are from 2024. | Treated as an archive. Marked **Incompatible** for recent phones. |
| AOSP GSI | https://developer.android.com/topic/generic-system-image/releases | Static direct links on `dl.google.com/developers/android/.../images/gsi/` (arm64 AOSP and arm64+GMS) | **Live.** Links extracted from the official page. | Direct download. Works on Treble arm64 phones with an unlocked bootloader (fastboot or DSU). |
| Paranoid Android | https://paranoidandroid.co/ | Portal only | **Blocked** (HTTP 403, Cloudflare challenge). | Kept for reference. Marked **Incompatible** (no reachable build list). |

## Stock / OEM firmware

OEM firmware is mostly delivered by vendor tools or on-device updates. Where the
vendor publishes direct packages or packages on its official portal, the app shows
the official page and the steps. Sources for another brand or SoC are marked
**Incompatible** and their downloads are blocked.

| Brand | Official URL(s) | Format | Status 2026-12-29 | Notes |
| --- | --- | --- | --- | --- |
| Google Pixel | https://developers.google.com/android/images · https://developers.google.com/android/ota | Factory image and full OTA pages; tables give direct `dl.google.com` ZIPs per device | **Pages live** (HTTP 200); the table is rendered by JavaScript. | Portal with steps. Pixel 9 Pro has codename `caiman`. |
| Samsung Galaxy | https://www.samsung.com/us/support/owners/app/smart-switch/ · https://www.samsung.com/fr/support/ | Smart Switch (PC/mobile) and FUS update servers; no public raw firmware listing | **Pages live** (US Smart Switch, US and FR support pages HTTP 200). | Portal with steps. No direct link by design. |
| Vivo / OriginOS | https://www.vivo.com/en/support/system-update · https://www.vivo.com/in/support/upgradePackageHome · https://www.vivo.com/in/support/upgradePackageData?id=246 · https://www.vivo.com.cn/service.html · https://www.vivo.com/fr/support | Official update portals; China upgrade pages link to `sysupwrdl.vivo.com.cn` ZIP packages | **Pages live** (HTTP 200). | Portal with steps. X200 Pro: India page `id=246`, global system-update page and China service portal. |
| Xiaomi / Redmi / POCO | https://new.c.mi.com/global/miuidownload/index · https://hyperos.mi.com/ · https://www.mi.com/global/support/ | Official MIUI / HyperOS recovery ROM listing | **Pages live** (HTTP 200). | Portal: user picks device and region on the official page. |
| OPPO / ColorOS | https://www.oppo.com/en/rom · https://www.oppo.com/en/support/ | ColorOS Assistant / System Upgrade Tool (Windows) and support pages | **Pages live** (HTTP 200). | Portal with steps. |
| OnePlus / OxygenOS | https://www.oneplus.com/support | Support pages; updates on the phone | **Live** (HTTP 200). | Portal with steps. No public raw firmware list. |
| Realme / realme UI | https://www.realme.com/in/support/software-update · https://www.realme.com/eu/support/software-update · https://www.realme.com/support | realme UI Update Tool (Windows) and regional pages | **Live** (HTTP 200). | Portal with steps. |
| Nothing / Nothing OS | https://us.nothing.tech/nothing-os · https://support.nothing.tech/hc/en-us/articles/16770210422545-How-do-I-download-the-latest-firmware | Nothing OS page (Open Beta) and support article | **Page live** (HTTP 200); support article returned HTTP 403 to `curl`. | Portal with steps; normal updates arrive over the air. |
| Motorola | https://en-us.support.motorola.com/app/answers/detail/a_id/158726 · https://support.motorola.com/ | Software Fix / Rescue and Smart Assistant (official Lenovo installer) | **Blocked** (HTTP 403 to `curl`); pages open in the browser. | Portal with steps. |
| Honor | https://www.honor.com/global/support/content/en-us15847981 · https://www.hihonor.com/global/support/ | System update guide and support pages | **Live** (HTTP 200). | Portal with steps. Honor does not publish raw firmware files. |
| Huawei / EMUI | https://consumer.huawei.com/en/support/ · https://consumer.huawei.com/fr/support/ | Support pages | **Live** (HTTP 200). | Portal with steps. HarmonyOS is handled by the built-in engine below. |

## HarmonyOS

| Source | Official URL | Format | Status 2026-12-29 | Notes |
| --- | --- | --- | --- | --- |
| Huawei HarmonyOS support | https://consumer.huawei.com/en/support/ · https://consumer.huawei.com/fr/support/ | Support portal; the integrated Multi-Android engine downloads HarmonyOS firmware from Huawei servers | **Live** (HTTP 200). | The engine creates the container, downloads the firmware (~7 GB phone, ~12 GB desktop) and starts the system inside the app. Needs Android 12+, arm64, Linux 4.19+, an Adreno or Mali/Immortalis GPU and enough free space. Other GPUs are **Incompatible** and launch is blocked. |

## Linux

The Linux module downloads distributions from their official servers and verifies
SHA-256 before extracting them. The catalogue also lists the official pages.

| Distribution | Official URL | Format | Status 2026-12-29 | Notes |
| --- | --- | --- | --- | --- |
| Alpine Linux 3.25.1 | https://dl-cdn.alpinelinux.org/alpine/latest-stable/releases/aarch64/alpine-minirootfs-3.25.1-aarch64.tar.gz | Direct mini rootfs (aarch64) | **Live.** SHA-256 `ec3045bc…964`. | Direct download in the catalogue and in the Linux module. A bundled copy is also extracted from the APK. |
| Debian 12 Bookworm | https://cloud.debian.org/images/cloud/ | Official arm64 genericcloud image | **Live.** | Downloaded by the Linux module with SHA-256 verification. |
| Ubuntu Base 24.04.5 | https://cdimage.ubuntu.com/ubuntu-base/releases/ | Official arm64 base archive | **Live.** | Downloaded by the Linux module with SHA-256 verification. |
| Arch Linux ARM | https://archlinuxarm.org/platforms/armv8/generic | Official Generic ARMv8 rootfs | **Live.** | Downloaded by the Linux module with SHA-256 verification. |
| Kali Linux 2026.4 | https://www.kali.org/get-kali/#kali-arm | Official arm64 container image `kalilinux/kali-rolling` | **Live.** | Downloaded by the Linux module with digest verification. |
| Linux kernel | https://www.kernel.org/ | Homepage of the catalogue source | **Live** (HTTP 200). | Reference page. |

## Built-in engine modules

The platform pages link to the built-in modules. They do not download or install a
separate engine APK.

| Platform | Engine inside the APK | Firmware | Status 2026-12-29 |
| --- | --- | --- | --- |
| HarmonyOS | Built-in container engine (AGPL-3.0) | Downloaded by the engine from Huawei servers | Engine included; compatibility gate checks SoC, GPU, kernel, Android version and free space. |
| iOS | iDroid v0.14.1 (`:idroid`, GPL-3.0) | IPSW imported by the user or downloaded by iDroid from Apple servers | Included in the APK. Adreno or Mali/Immortalis, arm64, about 13 GB free. |
| Android | AEmulator 0.0.0.3 (`:aemu`, GPL-3.0) | Recovery ZIP, Odin `.tar.md5`, factory image `.tgz`, GSI/system image, other ROM ZIPs from the catalogue above | Included in the APK. Android 8.0+ (API 26), arm64. Incompatible files show **Incompatible** and cannot be downloaded. |
| Linux | proot 5.1.107.106, Talloc 2.6.0, libandroid-shmem 0.7, PTY terminal | Alpine, Debian, Ubuntu Base, Arch Linux ARM, Kali | Included in the APK. Android 11+, arm64, about 3 GB free. |
| Windows apps and games | Wine 10.10, Box64 0.4.4, Xvfb 21.1.7, xdotool 3.20160805.1 | User files (`.exe`, `.msi`, `.bat`, `.cmd`, `.com`) | Included in the APK. Android 11+, arm64, Adreno or Mali/Immortalis, 8 GB free recommended. |
| Windows (full system) | None | Not offered | Marked **Incompatible** on a stock Android phone; no download. |

## Compatibility and download gating

Sources, firmware files and modules show exactly one of three labels:
**Compatible**, **Peut fonctionner** or **Incompatible**. Rules are in
`app/src/main/kotlin/com/cameleonnbss/multiandroid/emulator/Compat.kt` (catalogue,
firmware formats, file size) and `app/src/main/kotlin/com/cameleonnbss/multiandroid/hub/Device.kt`
(HarmonyOS, iDroid, Linux, Windows and AEmulator platforms).

- A firmware for another brand, SoC family or Pixel-only system is **Incompatible**.
- A source or firmware that needs a Vulkan GPU on a detected PowerVR, Xclipse or
  unsupported GPU is **Incompatible**.
- A firmware larger than the free storage is **Incompatible**.
- An **Incompatible** file or module disables its download and launch buttons and the
  downloader refuses to start it.
- A file from another device's build folder shows **Peut fonctionner** with the
  selected codename and a warning.

## Not wired / rejected

- Third-party firmware mirrors (SamFirm-like sites, SamMobile, random Telegram
  channels): refused, to respect the official-sources-only rule.
- Samsung FUS direct download: no public, documented, stable API from Samsung; kept as
  Smart Switch instructions only.
- Apple IPSW files: not hosted here; iDroid downloads them from Apple servers itself.
- Windows desktop download: rejected, no official or reliable method; shown as
  **Incompatible**.
- No firmware file is bundled in the repository or re-hosted by the app.

## How the checks were run

```sh
curl -sSL -D - -o /tmp/out -A "Mozilla/5.0 (Linux; Android 16; Pixel 9) AppleWebKit/537.36 Chrome/140 Mobile Safari/537.36" <url>
# JSON APIs: inspected the response with python3 -m json.tool
# GitHub: https://api.github.com/repos/<repo> and /releases
```

Re-run the same commands (or tap **Refresh catalogue** after editing it) when a source
changes; update `verified` in `catalogue.json` and this file.
