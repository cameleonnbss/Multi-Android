# Emulator and firmware catalogue in Multi-Android

The firmware catalogue is part of the single Multi-Android app
(package `com.cameleonnbss.multiandroid`, `:app` module). It lists official firmware
sources, shows the compatibility verdict for the phone in hand, downloads files into
`Downloads/Multi-Android` (or a folder chosen with the system picker) and imports them
into the built-in Android module (AEmulator). It is not a flasher: it never unlocks a
bootloader and never ships or hosts a firmware file.

- Entry point in the app: the **Android** platform page and its sources, plus the
  **Downloads** screen.
- Engine: AEmulator 0.0.0.3, merged in the APK as the `:aemu` module.
- Languages: English and French (system language; `values/` and `values-fr/`).
- Android 12+ (minSdk 31), arm64-v8a, targetSdk 28, version 0.6.0 (versionCode 10).

## What it does

1. **Catalogue home** — device card, flashing warning, categories, search across OS
   names, brands, models and codenames, and matching sources/devices pinned for the
   detected phone. The domain logic is in `app/src/main/kotlin/com/cameleonnbss/multiandroid/emulator/`.
2. **Platform pages** — each category opens its official sources. A source shows what
   it is, when it was live-checked, its requirements, its note and its official links.
   Device sources list devices (searchable, the phone's own codename pinned on top);
   tap a device to load its official builds.
3. **Compatibility** — every source, firmware file and platform shows one of three
   labels: **Compatible**, **Peut fonctionner** or **Incompatible**. Rules are in
   `emulator/Compat.kt` (catalogue) and `hub/Device.kt` (platform modules). An
   Incompatible file has its Download button disabled with a one-line reason, and the
   downloader refuses to start it. A source or firmware that needs a Vulkan GPU on a
   detected PowerVR, Xclipse or unsupported GPU is Incompatible. The Android module
   filter keeps only files AEmulator can open.
4. **Firmware detail** — file name, size, version, Android version, date, source,
   SHA-256 when the source publishes one, the direct link, the AEmulator format line
   and the warning.
5. **Downloader** — foreground service with notification, progress, pause/resume
   (HTTP Range, partial file kept in app storage), SHA-256 verification when the
   catalogue or API publishes a digest, then save to `Downloads/Multi-Android`
   (MediaStore on Android 10+, direct file on Android 8/9 when storage access is
   granted) or to a folder chosen with SAF. One download runs at a time, the rest wait
   in the queue. File names are sanitized before saving.
6. **Module import** — a finished download can be imported into the AEmulator module,
   or the user can pick any file with the system picker. Files stay in the app's
   private storage.

## Catalogue

`app/src/main/assets/catalogue.json` is the bundled catalogue (available offline for
browsing; device lists and builds are fetched live). **Refresh catalogue** fetches the
same file from `main` of `cameleonnbss/Multi-Android` and caches it in the app's
private storage; if the file is unreachable, the bundled copy is kept.

`app/src/main/assets/catalogue-extra.json` is merged on top of it at load time
(`CatalogueStore.merge`). It can replace or add categories and sources, and patch
existing entries through a `patches` category (never shown in the UI).

Schema (compact JSON):

```json
{
  "version": 1,
  "updated": "2026-12-29",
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
| `github_releases` | Latest 3 releases from the GitHub API; assets filtered by `assetFilter` (regex) | `repo`, `assetFilter` |
| `fdroid` | Latest suggested APK from the F-Droid package API | `packageName` |
| `static` | Direct file links listed in the catalogue (AOSP GSI, Alpine rootfs) | `items` with `url`, `fileName` |
| `portal` | Official pages only, with steps (Samsung, vivo, Pixel, …) | `items` with `url`, `instructions` |

`items` entries also accept `portal: true` (link only), `wip: true` (disabled
"In development" button, no download), `size`, `sha256`, `version`, `android`,
`date`, `notes`.

### Compatibility rules (`Compat.kt`)

- App/engine sources (`github_releases`, `fdroid`): arm64 required; AEmulator needs
  Android 8.0 (API 26); Winlator/Mobox/GameHub are "May work" on Adreno or
  Mali/Immortalis and Incompatible on other detected GPUs; Linux-For-Android and
  proot-distro are "May work" because they work inside Termux; HarmonyOS engine
  sources need an Adreno or Mali/Immortalis GPU.
- OEM portals: only the brand of the phone is Compatible; another brand is
  Incompatible (other brand, other SoC) and direct files from it cannot be downloaded.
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
`.apk` → not a firmware. These are name-based hints, not a guarantee that a firmware
boots.

### How to add a source

1. Pick an official API or official page (no mirrors, no third-party firmware sites).
2. Check it really answers (`curl -sSL -D - ...`).
3. Add an entry to the right category in `catalogue.json` (or in
   `catalogue-extra.json` for additions that must not touch the base file), or a new
   `github_releases` / `portal` / `static` entry, which needs no app code.
4. For a new dynamic protocol, add a fetcher in
   `app/src/main/kotlin/com/cameleonnbss/multiandroid/emulator/Net.kt`
   (`Sources.listDevices` / `Sources.loadBuilds`), and add the kind to
   `Source.isDeviceSource`. Add its compatibility rule in `Compat.kt`.
5. Document it in `docs/firmware-sources.md` with the check result.
6. Build with `sh build.sh` (or `./gradlew :app:assembleDebug`) and run the unit tests
   with `./gradlew :app:testDebugUnitTest`.

## Tests

Unit tests for the transverse logic live in `app/src/test/kotlin/`:

- `emulator/CatalogueTest.kt` — catalogue parsing, merge and bundled catalogue checks.
- `emulator/CompatTest.kt` — SoC/GPU/brand/GPU-gate compatibility and AEmulator formats.
- `emulator/DownloadLogicTest.kt` — file name sanitization, size/progress formats,
  Android API labels, stable ids and download task state.
- `hub/CompatTest.kt` — platform compatibility verdicts and labels.

`sh build.sh` runs `:shared:jvmTest` and the app unit tests for the built variant.
