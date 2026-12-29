<p align="center">
  <img src="docs/branding/banner.svg" alt="Multi-Android" width="100%">
</p>

<p align="center">
  Faites tourner HarmonyOS, iOS (iDroid), Android, Linux et Windows sur votre téléphone Android. Une seule app, un seul package, une seule APK.
</p>

<p align="center">
  <a href="LICENSE"><img src="https://img.shields.io/badge/license-AGPL--3.0-blue.svg" alt="Licence : AGPL-3.0"></a>
  <a href="https://github.com/cameleonnbss/Multi-Android/releases"><img src="https://img.shields.io/github/v/release/cameleonnbss/Multi-Android?include_prereleases&label=release" alt="Dernière version"></a>
  <a href="https://github.com/cameleonnbss/Multi-Android/actions/workflows/build.yml"><img src="https://img.shields.io/github/actions/workflow/status/cameleonnbss/Multi-Android/build.yml?branch=main&label=build" alt="État de la compilation"></a>
  <img src="https://img.shields.io/badge/platform-Android%2012%2B%20%C2%B7%20arm64-3ddc84?logo=android&logoColor=white" alt="Plateforme : Android 12+ · arm64">
</p>

<p align="center">
  <a href="README.md">English</a> · <b>Français</b> · <a href="README.ja.md">日本語</a> · <a href="README.zh.md">简体中文</a>
</p>

---

## Qu'est-ce que Multi-Android

Multi-Android est une seule application Android pour tous les systèmes. C'est un fork de [NarYuki/Droidmony](https://github.com/NarYuki/Droidmony), avec un package unique (`com.cameleonnbss.multiandroid`) et une seule APK qui contient :

- le **tableau de bord / onboarding** (seul écran de lancement), qui vérifie le téléphone (SoC, GPU, RAM, espace libre, noyau, version d'Android) et affiche une étiquette par système et par élément : **Compatible**, **Peut fonctionner** ou **Incompatible**. Un élément Incompatible a son bouton de téléchargement désactivé avec une raison courte, et aucun téléchargement ne démarre ;
- le **moteur HarmonyOS intégré** : il tourne sur le processeur du téléphone, sans root ni machine virtuelle, crée des conteneurs et télécharge le firmware HarmonyOS (7 Go téléphone, 12 Go bureau) depuis les serveurs HUAWEI. Aucun APK moteur séparé ;
- le **catalogue Emulator / Firmwares intégré** : 32 sources officielles (LineageOS, Evolution X, /e/OS, GrapheneOS, crDroid, Samsung, Vivo OriginOS, Xiaomi, OPPO, OnePlus, Nothing, Motorola, Honor, Huawei, Google Pixel, AOSP GSI, Linux et Windows) avec téléchargement direct, SHA-256 et compatibilité matérielle, avec téléchargement bloqué si Incompatible ;
- les sections **iOS (iDroid)**, **AEmulator** (émulateur Android 2.3 à 17 open source, GPL-3.0), **Linux** et **Windows**.

AEmulator et iDroid restent des apps tierces : Multi-Android télécharge leur APK officiel depuis leurs versions GitHub en un tap, le vérifie et ouvre l'installateur Android. L'utilisateur n'installe qu'une seule app depuis ce dépôt : **Multi-Android**.

## Sections

| Section | Fonctionnement | État |
|---|---|---|
| **HarmonyOS** | Intégré à Multi-Android : moteur + téléchargeur de firmware. Sans root, sans machine virtuelle. Firmware : 7 Go téléphone, 12 Go bureau. | Fonctionne sur Snapdragon/Adreno (testé). Mali/Immortalis en test : Xiaomi 15T Pro démarre ; Vivo X200 Pro (Dimensity 9400, Immortalis-G925 MC12) attendu, non testé. |
| **iOS (iDroid)** | [iDroid](https://github.com/tiann/iDroid) (`dev.idroid.panel`), installé en un tap depuis sa version GitHub officielle. Le firmware « iOS (global) » est téléchargé dans iDroid depuis les serveurs Apple. | Dépend d'iDroid et du GPU ; le tableau de bord affiche **Compatible**, **Peut fonctionner** ou **Incompatible** pour votre téléphone. |
| **Emulator / Firmwares** | Catalogue intégré avec 32 sources officielles et téléchargements directs ; [AEmulator](https://github.com/uxazu/AEmulator) (`app.aemu`, APK officiel `app.aemu.apk` v0.0.0.3, GPL-3.0) est téléchargé en un tap depuis `uxazu/AEmulator`, vérifié par SHA-256 et ouvert sur `app.aemu.ui.MainActivity`. | Catalogue : Compatible sur arm64 Android 12+. AEmulator : Compatible sur les téléphones arm64 Android 8+. Un matériel Incompatible bloque le téléchargement. |
| **Android** | Liens officiels AOSP GSI, LineageOS et Limbo x86, plus AEmulator ci-dessus. | GSI et LineageOS s'installent par le bootloader (fastboot), pas dans cette app. Limbo tourne en logiciel, donc lentement. |
| **Linux** | DroidLux, Andronix, Linux-For-Android, DroidNative, Termux + proot-distro ou UserLAnd. Sans root ; vitesse native ARM. | Fonctionne sur Android 11+ arm64. Environ 2 à 3 Go libres par distribution. |
| **Windows** | Winlator et Mobox (Wine + Box64/Box86, sans root) pour les apps Windows et les jeux anciens. Windows complet n'est pas possible sur un téléphone non modifié pour l'instant. | Apps et jeux Windows : peut fonctionner, 8 à 16 Go libres. **Windows complet** : Incompatible ; le bouton affiche **« En développement »** et il est désactivé, avec les liens Winlator et Mobox. |

## Installation

1. Ouvrez la [page des versions](https://github.com/cameleonnbss/Multi-Android/releases/tag/v0.3.0) et installez l'unique APK : **`Multi-Android-0.3.0.apk`**. Le SHA-256 est dans `SHA256SUMS` sur la même version.
2. Ouvrez **Multi-Android**. Le tableau de bord vérifie votre téléphone et affiche la compatibilité de chaque système.
3. Choisissez un système :
   - **HarmonyOS** : ouvrez le moteur intégré, vérifiez **Configuration requise**, créez un conteneur et démarrez-le. Sauvegardez votre travail : le premier démarrage sur un téléphone MediaTek Mali peut redémarrer le téléphone.
   - **Emulator / Firmwares** : ouvrez le catalogue intégré et téléchargez un firmware depuis une source officielle quand l'étiquette est Compatible ou Peut fonctionner. Pour AEmulator, touchez Télécharger : l'APK officiel est récupéré, vérifié par SHA-256, puis ouvert dans l'installateur Android.
   - **iOS** : touchez Télécharger pour iDroid, installez-le, puis choisissez le firmware « iOS (global) » dans iDroid.
4. Pour un élément Incompatible, le bouton est désactivé et la raison est affichée : **Téléchargement bloqué**.

> Les builds GitHub Actions utilisent une clé de signature de débogage temporaire. Désinstallez une ancienne version de Droidmony ou du hub/moteur séparé avant d'installer Multi-Android ; ses conteneurs sont supprimés avec elle.

## Compatibilité

Le tableau de bord vérifie votre téléphone (SoC, GPU, RAM, espace libre, noyau, version d'Android) et affiche exactement une étiquette par système et par élément : **Compatible**, **Peut fonctionner** ou **Incompatible**. Il fonctionne sur tous les téléphones Android 12+ arm64, toutes marques et toutes ROMs. Le tableau complet des téléphones, la section Vivo X200 Pro et la liste de vérification sont dans [docs/devices.md](docs/devices.md).

## Compilation

Tout se compile avec `sh build.sh` dans `build/multi-android.apk` ; GitHub Actions lance les contrôles du dépôt, les tests du moteur et cette compilation, puis envoie l'unique APK. Le workflow de version signée et le workflow `Multi-Android release` publient tous deux `Multi-Android-<version>.apk`. Les prérequis et les étapes sont dans [docs/building.md](docs/building.md) (en anglais). Autres notes : [fonctionnement](docs/how-it-works.md), [GPU Mali](docs/mali.md), [publier une version](docs/releasing.md).

## Crédits et licences

Multi-Android est publié sous [licence AGPL-3.0](LICENSE). Il s'appuie sur le travail d'autres projets, crédités dans [THIRD_PARTY.md](THIRD_PARTY.md) :

- **Moteur HarmonyOS :** fork de [Droidmony](https://github.com/NarYuki/Droidmony) par NarYuki et ses contributeurs, sous AGPL-3.0 ; portage GPU Mali par [adamk324](https://github.com/adamk324), basé sur Turnip et PanVK de Mesa et sur [panvk-kbase-android](https://github.com/zenithblue-oss/panvk-kbase-android).
- **iOS :** [iDroid](https://github.com/tiann/iDroid) par tiann.
- **Émulation Android :** [AEmulator](https://github.com/uxazu/AEmulator) par uxazu.
- **Linux :** DroidLux, Andronix, Linux-For-Android, DroidNative, Termux + proot-distro et UserLAnd.
- **Windows :** Winlator et Mobox.

## Avertissement

Multi-Android est un projet indépendant, sans lien avec Huawei, Google, Apple, Vivo, MediaTek ou Arm. HarmonyOS, HUAWEI, Pura, MateBook et AppGallery sont des marques de Huawei ; Android est une marque de Google LLC ; iOS est une marque d'Apple Inc. Ce dépôt ne contient aucun firmware HUAWEI, aucun logiciel Apple ni aucune image propriétaire Google. Les moteurs téléchargent les firmwares depuis les serveurs officiels de leurs éditeurs, et l'app ne renvoie que vers les sources et versions officielles.
