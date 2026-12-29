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

Multi-Android est une seule application Android pour tous les systèmes, avec le package `com.cameleonnbss.multiandroid` et une seule APK. C'est un fork d'un projet moteur HarmonyOS amont sous AGPL-3.0.

L'app est organisée en pages claires :

- **Onboarding des autorisations** : au premier lancement, Multi-Android explique chaque autorisation Android et la demande au bon moment : notifications (progression des téléchargements), stockage des firmwares (enregistrement dans `Downloads/Multi-Android`) et installation d'applications (pour installer AEmulator ou iDroid). Elles restent modifiables depuis l'écran d'accueil.
- **Écran d'accueil** : cinq cartes de plateformes : **HarmonyOS**, **iOS**, **Android**, **Linux** et **Windows**. Chaque carte affiche une seule étiquette de compatibilité et ouvre sa page.
- **Pages plateforme** : chaque page liste ses firmwares et applications téléchargeables depuis les sources officielles, avec un bouton **Télécharger**, la progression en direct et un bouton **Lancer** quand l'élément est prêt. Le moteur HarmonyOS intégré et le catalogue de 32 sources sont accessibles depuis ces pages.

La compatibilité utilise exactement trois étiquettes : **Compatible**, **Peut fonctionner** ou **Incompatible**. Un élément Incompatible masque ou désactive le téléchargement, avec une raison courte. Aucun téléchargement ne démarre pour un élément Incompatible.

## Plateformes

| Plateforme | Contenu de la page |
|---|---|
| **HarmonyOS** | Moteur intégré avec son téléchargeur de firmware depuis les serveurs HUAWEI (7 Go téléphone, 12 Go bureau). Un bouton lance le moteur. Aucun APK séparé. Les sources officielles Huawei sont aussi listées. |
| **iOS** | iDroid (`dev.idroid.panel`), téléchargé en un tap depuis sa version GitHub officielle et lancé depuis la page. Le firmware iOS est téléchargé dans iDroid. |
| **Android** | AEmulator (`app.aemu`, APK officiel `app.aemu.apk`, GPL-3.0) téléchargé en un tap, plus le catalogue intégré de 32 sources : LineageOS, Evolution X, /e/OS, GrapheneOS, crDroid, Samsung, Vivo OriginOS, Xiaomi, OPPO, OnePlus, Nothing, Honor, Huawei, Google Pixel, AOSP GSI et plus. Téléchargements directs ZIP, tar.md5, tgz et images, SHA-256 vérifié. |
| **Linux** | DroidLux, Termux, DroidNative, Linux-For-Android, Andronix, UserLAnd et proot-distro, avec téléchargements directs et pages officielles. |
| **Windows** | Winlator et Mobox pour les applications et jeux Windows. Windows complet est marqué Incompatible avec un bouton **« En développement »** désactivé. |

## Installation

1. Ouvrez la [page des versions](https://github.com/cameleonnbss/Multi-Android/releases/tag/v0.3.1) et installez l'unique APK : **`Multi-Android-0.3.1.apk`**. Son SHA-256 est dans `SHA256SUMS` sur la même version.
2. Ouvrez **Multi-Android**, lisez les explications des autorisations et autorisez les notifications et le stockage. L'installation d'applications peut être autorisée en même temps.
3. Choisissez une plateforme sur l'écran d'accueil. Sur la page de la plateforme, touchez **Télécharger** pour un firmware ou une app. Suivez la progression sur la page, puis touchez **Lancer** quand le fichier est prêt. Les firmwares s'ouvrent dans AEmulator s'il est installé ; les APK ouvrent l'installateur Android.
4. Utilisez **Téléchargements** en haut à droite d'une page plateforme pour mettre en pause, reprendre, supprimer ou ouvrir les fichiers terminés.

> Les builds GitHub Actions utilisent une clé de signature de débogage temporaire. Désinstallez toute ancienne APK Multi-Android avant d'installer cette version ; les conteneurs du moteur sont supprimés avec l'app.

## Compilation

Tout se compile avec `sh build.sh` dans `build/multi-android.apk` ; GitHub Actions lance les contrôles du dépôt, les tests du moteur et cette compilation, puis envoie l'unique APK. Les prérequis et les étapes sont dans [docs/building.md](docs/building.md) (en anglais). Autres notes : [fonctionnement](docs/how-it-works.md), [GPU Mali](docs/mali.md), [publier une version](docs/releasing.md).

## Crédits et licences

Multi-Android est publié sous [licence AGPL-3.0](LICENSE). Il s'appuie sur le travail d'autres projets, crédités dans [THIRD_PARTY.md](THIRD_PARTY.md) :

- **Moteur HarmonyOS :** basé sur un projet amont sous AGPL-3.0 et ses contributeurs ; portage GPU Mali par [adamk324](https://github.com/adamk324), basé sur Turnip et PanVK de Mesa et sur [panvk-kbase-android](https://github.com/zenithblue-oss/panvk-kbase-android).
- **iOS :** [iDroid](https://github.com/tiann/iDroid) par tiann.
- **Émulation Android :** [AEmulator](https://github.com/uxazu/AEmulator) par uxazu.
- **Linux :** DroidLux, Andronix, Linux-For-Android, DroidNative, Termux + proot-distro et UserLAnd.
- **Windows :** Winlator et Mobox.

## Avertissement

Multi-Android est un projet indépendant, sans lien avec Huawei, Google, Apple, Vivo, MediaTek ou Arm. HarmonyOS, HUAWEI, Pura, MateBook et AppGallery sont des marques de Huawei ; Android est une marque de Google LLC ; iOS est une marque d'Apple Inc. Ce dépôt ne contient aucun firmware HUAWEI, aucun logiciel Apple ni aucune image propriétaire Google. Les moteurs téléchargent les firmwares depuis les serveurs officiels de leurs éditeurs, et l'app ne renvoie que vers les sources et versions officielles.
