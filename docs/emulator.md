# Emulator app (Droid Harmony Enhanced — Emulator)

`emulator/` is a standalone Android app (Kotlin + Jetpack Compose, Material 3) that lists
official firmware sources and downloads the file directly into the phone's storage.
It is not a flasher: it never unlocks a bootloader, never installs a ROM and never
hosts a firmware file. Every download comes from the official project or vendor server.

- Application ID: `dev.droidharmony.emulator`
- Version: `0.1.0` (versionCode 1)
- minSdk 26 (Android 8.0), targetSdk 36, compileSdk 37.1 (same toolchain as `app/`: AGP 9.5.3, Kotlin 2.5.0, Gradle 9.9.4, JDK 21)
- The module has no committed Gradle wrapper binary: the workflow installs Gradle 9.9.4 with `gradle/actions/setup-gradle`
- Languages: English and French (system language, `values/` + `values-fr/`)
- No account, no login, no hidden unlock step: the bundled catalogue is complete on first start.

## What it does

1. **Home** — device card, flashing warning, categories, and "Pinned for your device".
   Search works on OS names, brands, models and codenames (embedded device lists included).
2. **Categories** — Android custom ROMs, Stock / OEM firmware, iOS (via iDroid),
   HarmonyOS (Droid Harmony engine), Linux, Windows (Wine / PC games).
3. **Sources** — each source shows what it is, when it was live-checked, requirements
   for apps, and official links. Device sources list devices (searchable, the phone's
   own codename is pinned on top); tap a device to load its official builds.
4. **Firmware detail** — file name, size, version, Android version, date, source,
   SHA-256 (when the source publishes one), the direct link, and the warning.
5. **Downloader** — foreground service with notification, progress, pause / resume
   (HTTP Range, partial file kept in app storage), SHA-256 check before the file is
   published, save to `Downloads/Emulator` (MediaStore on Android 10+, direct file on
   Android 8/9) or to a folder chosen with the system folder picker (SAF). Works with
   multi-GB files; one download runs at a time, the rest wait in the queue.
6. **Device aware** — manufacturer, model, codename (`Build.DEVICE`) are detected;
   matching OEM source and matching device entries are pinned, everything else stays
   browsable.

## Catalogue

`emulator/app/src/main/assets/catalogue.json` is the default catalogue (bundled in the APK,
available offline for browsing; build lists are fetched live). "Refresh catalogue" fetches
the same file from `main` on GitHub and caches it in the app's private storage; if the
file is unreachable (offline, or not yet on `main`), the bundled copy is kept.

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

`items` entries also accept `portal: true` (link only), `size`, `sha256`, `version`,
`android`, `date`, `notes`.

### How to add a source

1. Pick an official API or official page (no mirrors, no third-party firmware sites).
2. Check it really answers (`curl -sSL -D - ...`).
3. Add an entry to the right category in `catalogue.json` (or a new `github_releases` /
   `portal` / `static` entry, which need no app code).
4. For a new dynamic protocol, add a fetcher in `emulator/app/src/main/java/dev/droidharmony/emulator/Net.kt`
   (`Sources.listDevices` / `Sources.loadBuilds`), and add the kind to `Source.isDeviceSource`.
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
publishes or updates the prerelease **`emulator-v0.1.0`** with the APK and `SHA256SUMS`.
It does not create or move the tags `v0.1.0`, `v0.2.0` (upstream) or `v0.2.1-enhanced`.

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
  in the repository or re-hosted by the app.
- The app cannot install firmware. Custom ROMs need an unlocked bootloader and a
  recovery/fastboot flow done by the user; OEM stock firmware needs the vendor tool
  (Smart Switch, Software Fix, ColorOS Assistant, …).
- A warning is shown on Home, in every category, and in every firmware detail dialog.
- No bootloader unlock, no exploit, no bypass, no root.

## Integration with the main app (still to do when merging)

- The main agent's hub app (`app/`, package `moe.n4tsu.ash`) can link to this app's
  launcher activity (`dev.droidharmony.emulator/.MainActivity`) or merge the
  catalogue into its own "Emulator" section.
- The "Droid Harmony Enhanced" engine source lists releases of
  `cameleonnbss/Droid-Harmony-Enhanced`; once the main agent publishes the engine
  release (for example `v0.2.1-enhanced`), its APK appears automatically. A dedicated
  "Download HarmonyOS firmware" deep link could be added when the engine exposes its
  own download entry point.
- iDroid integration is limited to downloading the iDroid APK and offering "Open
  iDroid" when `dev.idroid.panel` is installed; iDroid remains the component that
  downloads iOS firmware from Apple's servers.
