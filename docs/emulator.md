# Emulator app (Multi-Android — Emulator)

> Note for v0.3.2: external engine apps (AEmulator, iDroid, Winlator, Mobox, Termux) are no longer downloaded, installed or linked by the app. Each platform has a module inside Multi-Android; see `docs/notes/0.3.2.md`. Some older catalogue sections below describe the former layout.

`emulator/` is a standalone Android app (Kotlin + Jetpack Compose, Material 3) for the
**Multi-Android** project that lists official firmware sources and downloads the file
directly into the phone's storage. It is the catalogue / downloader / installer around
AEmulator (and the other engines); it is not an emulator core.
It is not a flasher: it never unlocks a bootloader, never installs a ROM and never
hosts a firmware file. Every download comes from the official project or vendor server.

- Application ID: `AEmulator`
- Version: `0.1.1` (versionCode 2)
- Launcher label: `Multi-Android — Emulator` (package id stays `AEmulator`)
- minSdk 26 (Android 8.0), targetSdk 36, compileSdk 37.1 (same toolchain as `app/`: AGP 9.5.3, Kotlin 2.5.0, Gradle 9.9.4, JDK 21)
- The module has no committed Gradle wrapper binary: the workflow installs Gradle 9.9.4 with `gradle/actions/setup-gradle`
- Languages: English and French (system language, `values/` + `values-fr/`)
- No account, no login, no hidden unlock step: the bundled catalogue is complete on first start.

## What it does

1. **Home** — device card, flashing warning, categories, and "Pinned for your device".
   Search works on OS names, brands, models and codenames (embedded device lists included).
2. **Categories** — Android emulator (AEmulator), Android custom ROMs, Stock / OEM firmware,
   iOS (via iDroid), HarmonyOS (Multi-Android engine), Linux, Windows (apps/games with
   Winlator, Mobox, GameHub; a separate "Windows complet" row is marked "In development"
   and has no download).
   Every source, firmware file and engine shows one of three states: **Compatible**,
   **May work** ("Peut fonctionner") or **Incompatible**. An incompatible file has its
   Download button disabled, with a one-line reason, and the downloader refuses to start
   it. States come from the detected phone: SoC vendor/model, GPU, arm64, Android
   version, free storage.
   In device lists and firmware lists a filter **Compatible AEmulator** keeps only the
   files AEmulator can open.
   Every firmware card has an **AEmulator line**: usable as recovery ZIP, Odin tar.md5,
   factory image or GSI/system image, or not usable (for example an APK).
3. **Sources** — each source shows what it is, when it was live-checked, requirements
   for apps, and official links. Device sources list devices (searchable, the phone's
   own codename is pinned on top); tap a device to load its official builds.
4. **Firmware detail** — file name, size, version, Android version, date, source,
   SHA-256 (when the source publishes one), the direct link, and the warning.
5. **AEmulator** — the `aemulator` source fetches the latest official APK from
   github.com/uxazu/AEmulator releases (package `app.aemu`, size, version and SHA-256
   from the GitHub asset digest) and downloads it with the same downloader. A finished
   APK gets an **Install** button (system installer); when `app.aemu` is installed the
   source shows **Open AEmulator** and finished firmware files get **Open in AEmulator**
   (VIEW intent on the saved file, as AEmulator's manifest accepts it). A help card in
   the AEmulator screen and in Downloads explains the steps and where files are saved
   (`Downloads/Emulator` or the chosen folder).
6. **Downloader** — foreground service with notification, progress, pause / resume
   (HTTP Range, partial file kept in app storage), SHA-256 check before the file is
   published, save to `Downloads/Emulator` (MediaStore on Android 10+, direct file on
   Android 8/9) or to a folder chosen with the system folder picker (SAF). Works with
   multi-GB files; one download runs at a time, the rest wait in the queue.
7. **Device aware** — manufacturer, model, codename (`Build.DEVICE`), SoC
   (`Build.SOC_MANUFACTURER`/`SOC_MODEL`), GPU (sysfs when readable, else a hint from
   `Build.HARDWARE`), arm64 ABIs, Android version and free storage are detected;
   matching OEM source and matching device entries are pinned. What the phone cannot
   use is still visible but marked Incompatible and cannot be downloaded.

## Catalogue

`emulator/app/src/main/assets/catalogue.json` is the default catalogue (bundled in the APK,
available offline for browsing; build lists are fetched live). "Refresh catalogue" fetches
the same file from `main` of `cameleonnbss/Multi-Android` and caches it in the app's private storage; if the
file is unreachable (offline, or not yet on `main`), the bundled copy is kept.

`emulator/app/src/main/assets/catalogue-extra.json` is merged on top of it at load time
(`CatalogueStore.merge`): it adds the `emulator` category (AEmulator source), appends the
`windows_full` row (In development) to the Windows category, updates the Windows
description, and patches notes/names of some existing sources (Mobox, Andronix,
Linux-For-Android, proot-distro, DHE). It also applies after a remote refresh.

Schema (compact JSON):

```json
{
  "version": 1,
  "categories": [
    {
      "id": "custom_roms", "icon": "rom",
      "name": {"en": "Android custom ROMs", "fr": "ROM Android personnalisées"},
      "description": {"en": "...", "fr": "..."},
      "sources": [
        {
          "id": "lineageos", "name": "LineageOS", "kind": "lineage",
          "homepage": "https://download.lineageos.org/",
          "api": "https://download.lineageos.org/api/v2",
          "description": {"en": "...", "fr": "..."},
          "verified": "2026-12-29",
          "devices": [{"codename": "caiman", "name": "Pixel 9 Pro"}]
        }
      ]
    }
  ]
}
```

### Source kinds

| kind | What the app does | Extra fields |
| --- | --- | --- |
| `lineage` | Device list parsed live from the wiki devices page; builds fetched from `{api}/devices/{codename}/builds` | `api`, `devicesPage` |
| `evox` | Device list is embedded; builds fetched from `{api}/{fileCodename}.json` | `api`, `devices` (`extra` = file name in OTA repo) |
| `eos` | Devices from `{api}/devices?page_size=100&page=N`; builds from `{api}/devices/{device}/downloads` | `api` |
| `graphene` | Devices and packages parsed live from the releases HTML page | `api` (page URL) |
| `crdroid` | Devices parsed live from `/devices`; version pages parsed live for SourceForge links | `api` (site root) |
| `github_releases` | Latest 3 releases from the GitHub API; assets filtered by `assetFilter` (regex) | `repo`, `assetFilter`, `packageName` (optional, "Open app" button) |
| `fdroid` | Latest suggested APK from the F-Droid package API | `packageName` |
| `static` | Direct file links listed in the catalogue (AOSP GSI) | `items` with `url`, `fileName` |
| `portal` | Official pages only, with steps (Samsung, vivo, Pixel, …) | `items` with `url`, `instructions` |

`items` entries also accept `portal: true` (link only), `wip: true` (disabled
"In development" button, no download), `size`, `sha256`, `version`, `android`, `date`,
`notes`.

### Compatibility rules (`Compat.kt`)

- App/engine sources (`github_releases`, `fdroid`): arm64 required; AEmulator also needs
  Android 8.0+ (API 26); Winlator/Mobox are "May work" (Adreno better, Mali/Immortalis
  limited); Linux-For-Android and proot-distro are "May work" because they only work
  inside Termux; the HarmonyOS engines are "May work" under 7 GB free.
- OEM portals: only the brand of the phone is Compatible; another brand is Incompatible
  (other brand, other SoC) and direct files from it cannot be downloaded.
- GrapheneOS and CalyxOS: Pixel only (CalyxOS "May work" on Pixel); PixelExperience
  (archive 2024) and Paranoid Android (unreachable) are Incompatible.
- AOSP GSI: "May work" on arm64 (needs Project Treble and an unlocked bootloader).
- Device ROM builds: Compatible when the selected codename matches the phone, else
  "May work" with the reason (build for another device).
- Any file larger than the free storage is Incompatible (not enough space).

### AEmulator file rules (`Compat.aemuUse`)

`.tar.md5`/`.tar` → Odin archive; `.tgz`/`.tar.gz` → factory image; `.img*`,
`*.new.dat(.br)` and GSI zips → GSI/system image; other `.zip` → recovery ZIP;
install/factory archives (GrapheneOS, CalyxOS) → install ZIP (not listed by AEmulator);
`.apk` → not a firmware. These are name-based hints, not a guarantee that a firmware boots.

### How to add a source

1. Pick an official API or official page (no mirrors, no third-party firmware sites).
2. Check it really answers (`curl -sSL -D - ...`).
3. Add an entry to the right category in `catalogue.json` (or in
   `catalogue-extra.json` for additions that must not touch the base file), or a new
   `github_releases` / `portal` / `static` entry, which needs no app code.
4. For a new dynamic protocol, add a fetcher in `emulator/app/src/main/java/dev/multiandroid/emulator/Net.kt`
   (`Sources.listDevices` / `Sources.loadBuilds`), and add the kind to `Source.isDeviceSource`.
   Add its compatibility rule in `Compat.kt`.
5. Document it in `docs/firmware-sources.md` with the check result.
6. Build (`./gradlew assembleDebug` in `emulator/`) and test on a device.

## Build

```sh
cd emulator
export JAVA_HOME=/path/to/jdk-21
export ANDROID_HOME=/path/to/android-sdk   # needs platform android-37.1, build-tools 36.0.0 and 37.0.0
gradle --no-daemon assembleDebug            # Gradle 9.9.4; or ./gradlew after `gradle wrapper`
# APK: emulator/build/app/outputs/apk/debug/app-debug.apk
```

`emulator/` has its own `settings.gradle.kts` and `build.gradle.kts`, so it builds
independently from the repository root project and touches no root file. The APK is
debug-signed (no release key in this module). The workflow
`.github/workflows/emulator.yml` runs this build on pushes and pull requests that touch
`emulator/**`, uploads the `emulator-apk` artifact, and on pushes to `feat/emulator`
publishes the prerelease **`emulator-v0.1.1`** with the APK, its `SHA256SUMS` and the
APK SHA-256 in the release body. It leaves `emulator-v0.1.0` (its own APK) untouched and
does not create or move the tags `v0.1.0`, `v0.2.0` (upstream) or `v0.2.1-enhanced`.

## Downloader behaviour

- Transport: `HttpURLConnection` with a browser-like User-Agent, manual redirect
  handling (up to 6), `Range: bytes=<n>-` resume. A server that ignores `Range`
  (HTTP 200) restarts the file from zero.
- Staging: `filesDir/staging/<id>.part`; metadata in `filesDir/tasks/<id>.json`, so a
  task survives an app restart and shows as Paused with Resume.
- Verify: if the source gave a SHA-256, the file is hashed before saving. A mismatch
  deletes the partial file and marks the task Failed.
- Publish: MediaStore Downloads (`Downloads/Emulator`) on Android 10+, direct file in
  `Downloads/Emulator` on Android 8/9 (needs storage permission), or the folder chosen
  in Downloads (SAF tree URI, persisted permission). The staging file is deleted after
  a successful copy.
- Cloudflare/SourceForge: Evolution X (`cdn.evolution-x.org`) and crDroid (SourceForge)
  can refuse non-browser clients. The app says so in the source note and offers
  "Open in browser" as fallback.

## Honesty and legal

- Only official project, vendor or Google sources are wired. No firmware is bundled
  in the repository or re-hosted by the app. Third-party APKs (AEmulator, iDroid, apps)
  are downloaded from their official GitHub/F-Droid releases, never copied into this repo.
- The app cannot install firmware. Custom ROMs need an unlocked bootloader and a
  recovery/fastboot flow done by the user; OEM stock firmware needs the vendor tool
  (Smart Switch, Software Fix, ColorOS Assistant, …).
- A warning is shown on Home, in every category, and in every firmware detail dialog.
- No bootloader unlock, no exploit, no bypass, no root. No fake emulator core: AEmulator
  is a separate GPL-3.0 app, downloaded from its own releases.
- A complete Windows desktop is not offered: the "Windows complet" row is a disabled
  "In development" status with no download.

## Integration with the main app (still to do when merging)

- The main agent's hub app (`app/`, package `com.cameleonnbss.multiandroid.ash`) can link to this app's
  launcher activity (`AEmulator/.MainActivity`) or merge the
  catalogue into its own "Emulator" section.
- The "Multi-Android engine (Droid Harmony Enhanced)" source lists releases of
  `cameleonnbss/Multi-Android`; once the main agent publishes the engine release (for
  example `v0.2.1-enhanced`), its APK appears automatically. A dedicated "Download
  HarmonyOS firmware" deep link could be added when the engine exposes its own download
  entry point.
- iDroid integration is limited to downloading the iDroid APK and offering "Open
  iDroid" when `dev.idroid.panel` is installed; iDroid remains the component that
  downloads iOS firmware from Apple's servers.
