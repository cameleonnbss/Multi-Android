# Which phones can run Droid Harmony Enhanced

Droid Harmony Enhanced is a fork of [Droidmony](https://github.com/NarYuki/Droidmony) with wider device support. This page says what is tested, what is expected, and what cannot work yet. State: 2026-12-29.

The app checks your phone on the **Requirements** page of its setup guide. It shows the SoC, the detected GPU and the Vulkan driver it will use (Turnip or PanVK).

## Minimum for every phone

- arm64 Android phone, Android 12 or newer, Linux 4.19 or newer.
- An **Adreno** GPU (Snapdragon) or a **Mali/Immortalis with a command stream frontend** (see the GPU table below).
- 13 GB of free storage to make a phone container (22 GB for the desktop container). The firmware is downloaded from HUAWEI's server: **7 GB** for the phone, 12 GB for the desktop.
- About 4 GB of RAM free: HarmonyOS runs 100 to 150 processes.
- The battery limit and the child-process limit must be lifted in Droidmony's setup.

> **Warning: the first start on a new Mali/MediaTek phone can restart the phone.** Save open work in other apps first. This happened once during upstream testing before a MediaTek memory fault was fixed; it can still happen on untested phones.

## Tested

| Phone | SoC | GPU | Android / kernel | Result |
|---|---|---|---|---|
| Galaxy S26 (SM8850) | Snapdragon 8 Elite Gen 5 | Adreno 840 | Android 17 / 6.12 | Setup guide, home screen, touch, sound, Wi-Fi, SIM state, browser, gallery, camera (photo and film with sound) work |
| Xiaomi 14 Ultra (SM8650) | Snapdragon 8 Gen 3 | Adreno 750 | Android 16 / 6.6 | Starts and shows the first page of the setup guide; nothing further tried |
| Xiaomi 18 Pro | Snapdragon 8 Gen 5 | Adreno 845 | — | Starts (as reported in release 0.2.0) |
| Xiaomi 15T Pro | MediaTek Dimensity 9400+ (MT6991) | Immortalis-G925 MC12 | Android 17 / 6.6 | Starts; setup guide, lock screen, home screen, settings and start sound work. Browser, camera, films and a long run not tried |

The Adreno 850 driver is built in and not tested yet.

## Expected to work (same path as a tested phone, not tested yet)

These phones use the same GPU driver and fence code as a tested phone, but nobody has reported a run on them yet.

| Phone | SoC | GPU | Why it should work |
|---|---|---|---|
| **Vivo X200 Pro / X200 Pro Mini (PD2405, V2405A)** | **MediaTek Dimensity 9400 (MT6991)** | **Immortalis-G925 MC12** | Same SoC family, GPU and MediaTek allocator path as the tested Xiaomi 15T Pro. Kernel 6.6, 120 Hz, 4 KB or 16 KB pages are handled dynamically |
| Vivo X200 / X200 FE, OPPO Find X8 / X8 Pro | Dimensity 9400 / 9400+ | Immortalis-G925 MC12 | Same as above |
| Vivo X300 / X300 Pro, OPPO Find X9 / X9 Pro | Dimensity 9500 | Immortalis-G925 / G1-Ultra | Newer PanVK models, kbase command stream frontend |
| Vivo X100 / X100 Pro, Xiaomi 14T Pro, POCO X7 Pro | Dimensity 9300 / 9300+ / 8400 | Immortalis-G720 / G720 MC12 | Command stream frontend, PanVK model known |
| Oppo Find X7, Vivo X90 Pro, Xiaomi 13T Pro | Dimensity 9200 / 9200+ / 8300 | Immortalis-G715 / G615 | Command stream frontend, PanVK model known |
| Pixel 8 / 9 / 9a | Google Tensor G3 / G4 | Mali-G715 / G615 | Command stream frontend, PanVK model known |
| Galaxy Tab S10+ / S10 Ultra (MediaTek variant) | MediaTek Dimensity 9300+ | Immortalis-G720 MC12 | Command stream frontend, PanVK model known |
| Snapdragon 8 Gen 2 and older flagships | Adreno 740 and older | Adreno 740, 730, 660, 650 ... | Turnip supports older Adreno GPUs; speed on old phones is not known. 6 GB RAM recommended |

Memory matters: 8 GB phones may start but struggle. 12 GB and more is recommended. Phones with a small GPU (Mali-G610/G310 class, old Adreno) may draw slowly because of HarmonyOS' glass effects.

## Cannot work (for now)

| GPU / phone family | Why |
|---|---|
| Samsung Exynos with **Xclipse** (RDNA), e.g. Galaxy S24/S24+/S24 Ultra/S25 Exynos | No Vulkan driver in Droidmony for Xclipse. HarmonyOS needs a Vulkan driver; this would need a new driver and fence path |
| **PowerVR** (some MediaTek Helio, Unisoc, older Samsung) | No Vulkan driver in Droidmony |
| Older **Mali job-manager** GPUs: G78, G77, G76, G72, G71, G68, G57, G52, G51, G31 (Pixel 6/7, Galaxy S21 Exynos, Helio G99/G100, many cheap phones) | PanVK knows them, but they submit work through a job manager, not the command stream frontend. The fences in `drivers/kbase.h` exist only for the command stream frontend. New fence code is needed |
| Mali-G510 | Not in PanVK's model table |
| Mali-T series | Too old: no Vulkan driver |
| MediaTek Helio G series (G85, G99, G100, ...) | Mali-G52 / G57 job-manager GPUs: not supported yet |
| 32-bit only phones, Android 11 or older, Linux kernel older than 4.19 | The runtime and app need arm64, Android 12+ and Linux 4.19+ |

### What the app does on an unsupported GPU

Droidmony only checks whether `/dev/mali0` or `/dev/kgsl-3d0` exists (or the SoC is Qualcomm). On an unsupported Mali GPU it will show a check mark on the Requirements page and HarmonyOS may stop at the logo. On phones without either device the start is refused with a clear message that shows the SoC and expected GPU path. "Save all logs" on the container's Logs page includes the detected SoC, GPU driver and kernel, and is the information needed to improve support.

## The Vivo X200 Pro target

Hardware: MediaTek Dimensity 9400 (MT6991), Arm Immortalis-G925 MC12, 12 or 16 GB RAM, 1260x2800 120 Hz screen, Android 15 to 17, kernel 6.6.

What is already in place for this phone:

- **GPU driver:** PanVK (`vulkan.mali.so`) from Mesa 26.3 with the panvk-kbase-android patches, loaded by `drivers/vulkan/icd.cc` on `/dev/mali0` when `/dev/kgsl-3d0` is absent.
- **Fences:** `drivers/kbase.h` uses Arm kbase's command stream frontend (the same path as the tested Xiaomi 15T Pro).
- **MediaTek allocator:** `native/screen.cc` skips MediaTek's two extra gralloc files to find the picture's dma-buf, and asks for CPU-cached buffers on Mali so the GPU's atomics do not hit uncached memory and panic the phone.
- **Cache coherence with the display:** `drivers/mali/mali.patch` imports screen buffers without the shared CPU cache (64-byte stale pieces were seen before).
- **Shader constant read clamp:** `drivers/mali/mali.patch` keeps out-of-range constant reads inside the table.
- **Page size:** allocations and fences use the running kernel's page size (`sysconf(_SC_PAGESIZE)`), so 4 KB and 16 KB page kernels both work.
- **Screen size/DPI:** HarmonyOS is laid out from the actual window size and density reported by Android, not from a fixed model table.

### Test checklist for the Vivo X200 Pro (and any new phone)

1. Install the APK from the [releases](https://github.com/cameleonnbss/Droid-Harmony-Enhanced/releases).
2. Open **Requirements** (setup guide, phone step). It should show `MediaTek MT6991`, `Immortalis-G925 MC12`, `Mali kbase /dev/mali0` and `PanVK (vulkan.mali.so)`. Take a screenshot.
3. Lift the battery limit and the child-process limit.
4. Create a phone container (13 GB free, 7 GB download). Keep the phone cool and charging if possible.
5. Save open work, then start the container. If the phone restarts, note at which point it happened.
6. Check: setup guide, lock screen, home screen, settings, drag a panel (glass effect), sound.
7. Open **Logs** on the container and use **Save all logs**. Send the zip with the Requirements screenshot.
8. Report the result, good or bad, on the fork's issues: <https://github.com/cameleonnbss/Droid-Harmony-Enhanced/issues>.

### Liste de vérification (français)

1. Installez l'APK depuis les [versions](https://github.com/cameleonnbss/Droid-Harmony-Enhanced/releases).
2. Ouvrez la page **Configuration requise** (étape « téléphone ») : elle doit afficher `MediaTek MT6991`, `Immortalis-G925 MC12`, `Mali kbase /dev/mali0` et `PanVK (vulkan.mali.so)`. Faites une capture d'écran.
3. Autorisez Droidmony à ignorer l'optimisation de batterie et levez la limite sur les processus enfants.
4. Créez un conteneur téléphone (13 Go libres, téléchargement de 7 Go).
5. Sauvegardez votre travail, puis démarrez le conteneur. Si le téléphone redémarre, notez à quel moment.
6. Vérifiez : assistant de démarrage, écran de verrouillage, accueil, réglages, fluidité (glisser un panneau), son.
7. Dans **Journaux**, appuyez sur **Enregistrer tous les journaux** et envoyez le fichier zip avec la capture d'écran.
8. Signalez le résultat, positif ou non, dans les issues du dépôt : <https://github.com/cameleonnbss/Droid-Harmony-Enhanced/issues>.

## iDroid compatibility (the other engine)

The hub app checks both engines. [iDroid](https://github.com/tiann/iDroid) runs iOS on Android with a different runtime. Its own documentation lists Adreno (mostly supported, test phone Adreno 840, Adreno 740 uses Turnip), Mali-G715 (Pixel 9a / 9 Pro XL), Mali-G925-Immortalis (Xiaomi 15S Pro), Mali-G2 Ultra and Mali-G615 as GPU-tested, and PanVK as a fallback on Mali kbase. So on the Vivo X200 Pro, both engines are in the expected-to-work group, and both should be tested with the same warnings.
