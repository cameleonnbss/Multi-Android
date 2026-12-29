<p align="center">
  <img src="docs/branding/banner.svg" alt="Multi-Android" width="100%">
</p>

<p align="center">
  Faites tourner HarmonyOS, iOS (iDroid), Android, Linux et Windows sur votre téléphone Android. Une seule app, une seule configuration, téléchargements directs des firmwares.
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

Multi-Android est un fork de [NarYuki/Droidmony](https://github.com/NarYuki/Droidmony) avec une app centrale (le « hub ») qui réunit plusieurs systèmes derrière une seule entrée. Le hub fait une seule configuration (batterie, limites d'arrière-plan, autorisations, installation d'apps inconnues), puis affiche une carte par système avec le résultat pour votre téléphone. Son moteur HarmonyOS tourne sur le processeur du téléphone, sans root ni machine virtuelle ; les autres systèmes passent par des apps open source séparées que le hub installe depuis leurs versions officielles. La compatibilité dépend du téléphone : Snapdragon/Adreno est testé, MediaTek Dimensity avec Immortalis-G925 est en test, et les anciens Mali, Xclipse ou PowerVR ne sont pas pris en charge pour l'instant.

## Systèmes

| Système | Fonctionnement | État sur ce téléphone |
|---|---|---|
| **HarmonyOS** | Moteur Droidmony (ce fork) avec son téléchargeur de firmware intégré depuis les serveurs HUAWEI. Tourne sur le processeur du téléphone ; sans root, sans machine virtuelle. Firmware : 7 Go téléphone, 12 Go bureau. | Fonctionne sur Snapdragon/Adreno (testé). Mali/Immortalis en test : Xiaomi 15T Pro démarre ; Vivo X200 Pro attendu, non testé. |
| **iOS (iDroid)** | [iDroid](https://github.com/tiann/iDroid) (`dev.idroid.panel`), installé depuis sa version officielle GitHub. Le firmware « iOS (global) » est téléchargé dans iDroid depuis les serveurs Apple. | Dépend d'iDroid et du GPU. Le hub affiche compatible, peut fonctionner ou non compatible, avec la raison. |
| **Android** | [AEmulator](https://github.com/uxazu/AEmulator), l'émulateur open source. Intégration prévue. | Prévu. Le hub donne pour l'instant les liens officiels AOSP GSI, LineageOS et Limbo. |
| **Linux** | DroidLux, Andronix, Linux-For-Android, DroidNative, Termux + proot-distro ou UserLAnd. Sans root ; vitesse native ARM. | Fonctionne sur Android 11+ arm64. Environ 2 à 3 Go libres par distribution. |
| **Windows** | Winlator et Mobox (Wine + Box64/Box86, sans root) pour les apps Windows et les jeux anciens. Windows complet n'est pas possible sur un téléphone non modifié pour l'instant. | Peut fonctionner. Il faut 8 à 16 Go libres. Les fichiers Windows viennent de l'utilisateur ou des projets, pas du hub. Windows complet est prévu et s'affichera « En développement » dans l'app. |

## Installation

1. Ouvrez la [page des versions](https://github.com/cameleonnbss/Multi-Android/releases/tag/v0.2.1-enhanced) et installez d'abord l'**APK du hub** (`droid-harmony-hub-0.1.0-debug.apk`).
2. Ouvrez **Multi-Android**, faites la configuration unique, puis choisissez un système. Le hub télécharge le moteur ou les autres apps depuis leurs versions officielles, affiche le SHA-256 et ouvre l'installateur Android.
3. Pour HarmonyOS, ouvrez le moteur, vérifiez **Configuration requise**, créez un conteneur et démarrez-le. Sauvegardez votre travail : le premier démarrage sur un téléphone MediaTek Mali peut redémarrer le téléphone.

> Les builds GitHub Actions utilisent une clé de signature de débogage temporaire. Désinstallez une ancienne version de Droidmony avant d'installer le moteur ; ses conteneurs sont supprimés avec elle.

## Compatibilité

Le hub vérifie votre téléphone (SoC, GPU, RAM, espace libre) et affiche un état sur chaque carte : compatible, peut fonctionner ou non compatible, avec la raison. Tout système non compatible avec la puce ou le GPU du téléphone est marqué **non compatible** dans le hub. Le tableau complet des téléphones, la section Vivo X200 Pro et la liste de vérification sont dans [docs/devices.md](docs/devices.md).

## Compilation

Le moteur se compile avec `sh build.sh` et le hub avec `./gradlew :hub:assembleDebug` ; GitHub Actions compile les deux APK et lance les tests du moteur. Les prérequis et les étapes sont dans [docs/building.md](docs/building.md) (en anglais). Autres notes : [fonctionnement](docs/how-it-works.md), [GPU Mali](docs/mali.md), [publier une version](docs/releasing.md).

## Crédits et licences

Multi-Android est publié sous [licence AGPL-3.0](LICENSE). Il s'appuie sur le travail d'autres projets, crédités dans [THIRD_PARTY.md](THIRD_PARTY.md) :

- **Moteur HarmonyOS :** fork de [Droidmony](https://github.com/NarYuki/Droidmony) par NarYuki et ses contributeurs, sous AGPL-3.0 ; portage GPU Mali par [adamk324](https://github.com/adamk324), basé sur Turnip et PanVK de Mesa et sur [panvk-kbase-android](https://github.com/zenithblue-oss/panvk-kbase-android).
- **iOS :** [iDroid](https://github.com/tiann/iDroid) par tiann.
- **Émulation Android :** [AEmulator](https://github.com/uxazu/AEmulator) par uxazu.
- **Linux :** DroidLux, Andronix, Linux-For-Android, DroidNative, Termux + proot-distro et UserLAnd.
- **Windows :** Winlator et Mobox.

## Avertissement

Multi-Android est un projet indépendant, sans lien avec Huawei, Google, Apple, Vivo, MediaTek ou Arm. HarmonyOS, HUAWEI, Pura, MateBook et AppGallery sont des marques de Huawei ; Android est une marque de Google LLC ; iOS est une marque d'Apple Inc. Ce dépôt ne contient aucun firmware HUAWEI, aucun logiciel Apple ni aucune image propriétaire Google. Les moteurs téléchargent les firmwares depuis les serveurs officiels de leurs éditeurs, et le hub ne renvoie que vers les sources et versions officielles.
