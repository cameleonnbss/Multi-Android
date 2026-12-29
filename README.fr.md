<p align="center">
  <img src="docs/branding/banner.svg" alt="Multi-Android" width="100%">
</p>

<p align="center">
  Les modules HarmonyOS, iOS (iDroid), Android, Linux et Windows dans une seule application Android. Un seul package, une seule APK, aucune app externe.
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

## Multi-Android, c'est quoi

Multi-Android est une seule application Android pour tous les systèmes, avec le package `com.cameleonnbss.multiandroid` et une seule APK. Tout se passe dans l'application : aucune app d'émulation séparée, aucun téléchargement d'APK pour un module, aucun renvoi vers le Play Store ou GitHub pour récupérer un moteur. C'est un fork d'un projet amont de moteur HarmonyOS sous AGPL-3.0.

L'application est organisée en pages claires :

- **Autorisations au premier lancement** : Multi-Android explique chaque autorisation Android et la demande au bon moment : notifications (progression des téléchargements) et stockage des firmwares (enregistrement dans `Téléchargements/Multi-Android`). Vous pouvez les gérer à nouveau depuis l'écran d'accueil.
- **Écran d'accueil** : cinq cartes de plateforme : **HarmonyOS**, **iOS**, **Android**, **Linux** et **Windows**. Chaque carte affiche un seul libellé de compatibilité et ouvre la page de la plateforme.
- **Pages de plateforme** : chaque page contient son module moteur et ses firmwares téléchargeables depuis les sources officielles, avec un bouton **Télécharger**, la progression en direct et un bouton **Lancer** quand le fichier est prêt. **Lancer** importe le fichier terminé dans le module de la plateforme, dans l'application.

La compatibilité a exactement trois libellés : **Compatible**, **Peut fonctionner** ou **Incompatible**. Un élément Incompatible masque ou désactive le téléchargement, avec une raison courte. Aucun téléchargement ne démarre pour un élément Incompatible.

## Modules de plateforme

| Plateforme | Ce qui est dans l'application |
|---|---|
| **HarmonyOS** | Moteur complet intégré. Il crée un conteneur, télécharge le firmware HarmonyOS depuis les serveurs HUAWEI (7 Go téléphone, 12 Go bureau) et démarre le système dans l'application. Aucune APK séparée. |
| **iOS** | Module iOS (iDroid, GPL-3.0) dans l'app : espace privé, import de firmwares IPSW, contrôle du format et de l'espace libre. Le cœur iDroid n'est pas encore fusionné dans l'APK ; le module affiche **En développement**. |
| **Android** | Module Android (AEmulator, GPL-3.0) dans l'app : espace privé, import des ZIP recovery, Odin tar.md5, images d'usine, GSI et images système, contrôle du format et de l'espace libre. Plus le catalogue officiel intégré : LineageOS, Evolution X, /e/OS, GrapheneOS, crDroid, Samsung, Vivo OriginOS, Xiaomi, OPPO, OnePlus, Nothing, Motorola, Honor, Huawei, Google Pixel, AOSP GSI et plus. Téléchargements directs ZIP, tar.md5, tgz et images, SHA-256 vérifié. Le cœur AEmulator n'est pas encore fusionné dans l'APK ; le module affiche **En développement**. |
| **Linux** | Moteur Linux fonctionnel dans l'app : proot (Termux, GPL-2.0), Talloc et libandroid-shmem sont dans l'APK, avec le mini rootfs Alpine (embarqué et téléchargeable depuis la page Linux). Le module extrait le rootfs dans l'espace privé et démarre un vrai shell Linux dans le terminal intégré. `apk add` fonctionne avec le réseau du téléphone. Les pages Debian, Ubuntu Base, Arch Linux ARM et Kali restent listées pour les archives rootfs tar.gz compatibles. |
| **Windows** | Module Windows (Wine, LGPL-2.1 ; Box64, MIT) dans l'app : espace privé pour les applications et jeux. Le runtime Wine et Box64 n'est pas encore fusionné dans l'APK ; le module affiche **En développement**. Windows complet est marqué Incompatible avec un bouton **« En développement »** désactivé. |

## Installation

1. Ouvrez la [page des versions](https://github.com/cameleonnbss/Multi-Android/releases/tag/v0.3.3) et installez l'unique APK : **`Multi-Android-0.3.3.apk`**. Son SHA-256 est dans `SHA256SUMS` sur la même version.
2. Ouvrez **Multi-Android**, lisez les explications des autorisations et autorisez les notifications et le stockage.
3. Choisissez une plateforme sur l'écran d'accueil. Sur la page de la plateforme, ouvrez le module ou touchez **Télécharger** pour un firmware. Suivez la progression, puis touchez **Lancer** quand le fichier est prêt. Le fichier est importé dans le module de l'application.
4. Utilisez **Téléchargements** en haut à droite d'une page plateforme pour mettre en pause, reprendre ou supprimer les téléchargements. La page du module importe aussi un fichier depuis votre téléphone.

> Les builds GitHub Actions utilisent une clé de signature de débogage temporaire. Désinstallez toute ancienne APK Multi-Android avant d'installer cette version ; les conteneurs du moteur et les espaces des modules sont supprimés avec l'application.

## Compilation

Tout se compile avec `sh build.sh` dans `build/multi-android.apk` ; GitHub Actions lance les contrôles du dépôt, les tests du moteur et cette compilation, puis envoie l'unique APK. Les prérequis et les étapes sont dans [docs/building.md](docs/building.md) (en anglais). Autres notes : [fonctionnement](docs/how-it-works.md), [GPU Mali](docs/mali.md), [publier une version](docs/releasing.md).

## Crédits et licences

Multi-Android est publié sous [licence AGPL-3.0](LICENSE). Il s'appuie sur le travail d'autres projets, crédités dans [THIRD_PARTY.md](THIRD_PARTY.md) :

- **Moteur HarmonyOS :** basé sur un projet amont sous AGPL-3.0 et ses contributeurs ; portage GPU Mali par [adamk324](https://github.com/adamk324), basé sur Turnip et PanVK de Mesa et sur [panvk-kbase-android](https://github.com/zenithblue-oss/panvk-kbase-android).
- **Module iOS :** basé sur [iDroid](https://github.com/tiann/iDroid) par tiann (GPL-3.0).
- **Module Android :** basé sur [AEmulator](https://github.com/uxazu/AEmulator) par uxazu (GPL-3.0).
- **Module Linux :** [proot](https://proot-me.github.io/) (GPL-2.0) et [Talloc](https://talloc.samba.org/) (LGPL-3.0) des paquets Termux, libandroid-shmem (Termux), et le mini rootfs officiel [Alpine Linux](https://alpinelinux.org/).
- **Module Windows :** basé sur [Wine](https://www.winehq.org/) (LGPL-2.1) et [Box64](https://github.com/ptitSeb/box64) (MIT).

## Avertissement

Multi-Android est un projet indépendant, sans lien avec Huawei, Google, Apple, Vivo, MediaTek ou Arm. HarmonyOS, HUAWEI, Pura, MateBook et AppGallery sont des marques de Huawei ; Android est une marque de Google LLC ; iOS est une marque d'Apple Inc. Ce dépôt ne contient aucun firmware HUAWEI, aucun logiciel Apple ni aucune image propriétaire Google. Les moteurs téléchargent les firmwares depuis les serveurs officiels de leurs éditeurs, et l'app ne renvoie que vers les sources officielles de firmwares.
