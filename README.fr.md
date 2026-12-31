<p align="center">
  <img src="docs/branding/banner.png" alt="Multi-Android" width="100%">
</p>

<p align="center">
  HarmonyOS, iOS (iDroid), Android (AEmulator), Linux (proot + terminal) et Windows (Wine + Box64) dans une seule application Android. Un seul package, une seule APK, aucune app externe.
</p>

<p align="center">
  <a href="LICENSE"><img src="https://img.shields.io/badge/license-AGPL--3.0-818cf8.svg" alt="Licence : AGPL-3.0"></a>
  <a href="https://github.com/cameleonnbss/Multi-Android/releases"><img src="https://img.shields.io/github/v/release/cameleonnbss/Multi-Android?label=release&color=22d3ee" alt="Dernière version"></a>
  <a href="https://github.com/cameleonnbss/Multi-Android/actions/workflows/build.yml"><img src="https://img.shields.io/github/actions/workflow/status/cameleonnbss/Multi-Android/build.yml?branch=main&label=build" alt="État de la compilation"></a>
  <img src="https://img.shields.io/badge/platform-Android%2012%2B%20%C2%B7%20arm64-818cf8?logo=android&logoColor=white" alt="Plateforme : Android 12+ · arm64">
</p>

<p align="center">
  <a href="README.md">English</a> · <b>Français</b> · <a href="README.ja.md">日本語</a> · <a href="README.zh.md">简体中文</a>
</p>

---

## Tout est intégré dans l'application

Multi-Android est une seule application Android pour tous les systèmes, avec le package `com.cameleonnbss.multiandroid` et une seule APK. **Tout est intégré dans l'application :** aucune app d'émulation séparée, aucun téléchargement d'APK pour un module, aucun renvoi vers le Play Store ou GitHub pour obtenir un moteur, et aucun root.

- **HarmonyOS :** moteur intégré. Il crée un conteneur, télécharge le firmware HarmonyOS depuis les serveurs HUAWEI et démarre le système dans l'application.
- **iOS :** moteur iDroid v0.14.1 intégré (module `:idroid`). Importez un IPSW et démarrez iOS dans l'application.
- **Android :** moteur AEmulator 0.0.0.3 intégré (module `:aemu`), plus le catalogue officiel de firmwares (LineageOS, GrapheneOS, /e/OS, Samsung, Xiaomi, Google Pixel, AOSP GSI et plus).
- **Linux :** proot 5.1.107.107, Talloc 2.6.0, libandroid-shmem 0.7, rootfs Alpine 3.25.1 et terminal intégrés. Téléchargez Alpine, Debian, Ubuntu Base, Arch Linux ARM ou Kali avec vérification SHA-256.
- **Windows :** Wine 10.10 + Box64 0.4.4 + Xvfb intégrés. Ouvrez un `.exe`, `.msi`, `.bat`, `.cmd` ou `.com` et sa fenêtre s'affiche dans l'application.

L'application s'ouvre sur un écran d'accueil clair : une carte par plateforme avec une icône simple et son statut de compatibilité. Les autorisations, les licences, À propos et l'actualisation du catalogue sont regroupés dans le menu en haut à droite.

<p align="center">
  <img src="docs/screenshots/home.png" alt="Écran d'accueil Multi-Android" width="320">
  &nbsp;&nbsp;
  <img src="docs/screenshots/about.png" alt="Écran À propos Multi-Android" width="320">
</p>

## Plateformes

La compatibilité a exactement trois libellés : **Compatible**, **Peut fonctionner** ou **Incompatible**. Un élément Incompatible désactive son téléchargement et son lancement, avec une raison courte.

| Plateforme | Moteur dans l'APK | Licence | Statut |
|---|---|---|---|
| **HarmonyOS** | Moteur de conteneur intégré, firmware depuis les serveurs HUAWEI (7 Go téléphone, 12 Go bureau) | AGPL-3.0 | Compatible sur GPU Adreno / Mali pris en charge, noyau 4.19+ |
| **iOS** | iDroid v0.14.1 (`:idroid`) : runtime natif, noyau, hôte GPU, import IPSW | GPL-3.0 (tiann/iDroid) | Compatible sur téléphones arm64 ; environ 13 Go libres nécessaires |
| **Android** | AEmulator 0.0.0.3 (`:aemu`) : QEMU patché, moteurs invités arm64, importateurs de firmwares, catalogue officiel | GPL-3.0 (uxazu/AEmulator) | Compatible sur téléphones arm64 ; 1 à 3 Go libres par firmware |
| **Linux** | proot 5.1.107.107, Talloc 2.6.0, libandroid-shmem 0.7, mini rootfs Alpine 3.25.1, terminal PTY | GPL-2.0 / LGPL-3.0 / MIT et autres | Compatible sur téléphones arm64 |
| **Applications et jeux Windows** | Wine 10.10, Box64 0.4.4, Xvfb, xdotool | LGPL-2.1 / MIT | Peut fonctionner sur téléphones compatibles ; 8 Go libres recommandés |
| Windows (système complet) | Nécessite un noyau Windows | — | Incompatible sur un téléphone Android non modifié |

## L'application

- **Autorisations au premier lancement :** explique les notifications (progression des téléchargements) et le stockage des firmwares (`Downloads/Multi-Android`) et les demande au bon moment.
- **Accueil :** titre, résumé du téléphone, cinq cartes de plateforme avec icône et statut, et un menu en haut à droite.
- **Pages de plateforme :** module moteur, firmwares téléchargeables depuis les sources officielles, progression en direct, **Télécharger**, **Lancer**, et **Téléchargements** pour mettre en pause, reprendre ou supprimer un téléchargement.
- **À propos :** nom, version, description courte, moteurs intégrés avec leur licence, lien vers le dépôt GitHub et bouton pour revoir les autorisations.
- **Licences :** la licence AGPL-3.0 de Multi-Android et chaque composant embarqué, lus depuis les assets de l'APK.
- **Thème :** une seule couleur d'accent (`#818CF8`), des surfaces bleu nuit et un écran de démarrage assorti ; aucune couleur par défaut d'Android.

## Installation

1. Ouvrez la [dernière version](https://github.com/cameleonnbss/Multi-Android/releases/tag/v0.7.1) et installez l'unique APK : **[`Multi-Android-0.7.1.apk`](https://github.com/cameleonnbss/Multi-Android/releases/download/v0.7.1/Multi-Android-0.7.1.apk)**. Son SHA-256 est dans `SHA256SUMS` sur la même version.
2. Requis : Android 12 ou plus récent sur un téléphone arm64.
3. Ouvrez **Multi-Android**, lisez les explications des autorisations et autorisez les notifications et le stockage.
4. Choisissez une plateforme sur l'accueil, ouvrez le module ou touchez **Télécharger** pour un firmware, puis touchez **Lancer** quand le fichier est prêt.

> Les builds GitHub Actions utilisent une clé de signature de débogage temporaire. Désinstallez toute ancienne APK Multi-Android avant d'installer cette version ; les conteneurs du moteur et les espaces des modules sont supprimés avec l'application.

## Compilation

`sh build.sh` produit `build/multi-android.apk`. GitHub Actions lance les contrôles du dépôt, les tests du moteur et la compilation, puis envoie l'unique APK. Les prérequis et les étapes sont dans [docs/building.md](docs/building.md) (en anglais). Autres notes : [fonctionnement](docs/how-it-works.md), [GPU Mali](docs/mali.md), [publier une version](docs/releasing.md).

## Licences et attributions

Multi-Android est publié sous [licence publique générale GNU Affero v3.0](LICENSE). Les composants intégrés gardent leur propre licence ; la liste complète est dans [THIRD_PARTY.md](THIRD_PARTY.md) et dans l'application sous **Menu → Licences**.

| Composant | Auteur / projet | Licence |
|---|---|---|
| Application, icône et bannière Multi-Android | cameleonnbss | AGPL-3.0 |
| Moteur HarmonyOS | Multi-Android, fork de Droidmony (NarYuki) ; portage Mali par adamk324, Mesa Turnip 27.0.0-devel et PanVK 26.3.0-devel | AGPL-3.0 |
| AEmulator 0.0.0.3 | uxazu | GPL-3.0 |
| iDroid v0.14.1 | tiann | GPL-3.0 |
| proot 5.1.107.107 | Termux / proot-me | GPL-2.0 |
| Talloc 2.6.0 / libandroid-shmem 0.7 | Samba / Termux | LGPL-3.0 / MIT |
| Mini rootfs Alpine Linux 3.25.1 | Alpine Linux | MIT et autres |
| Wine 10.10 | WineHQ | LGPL-2.1 |
| Box64 0.4.4 | ptitSeb | MIT |
| Xvfb, xdotool | X.Org / Jordan Sissel | MIT |
| Mesa, pilotes OpenHarmony, Material Symbols, AndroidX | Mesa, Huawei, Google, AOSP | MIT / Apache-2.0 et autres |

## Avertissement

Multi-Android est un projet indépendant, sans lien avec Huawei, Google, Apple, Vivo, MediaTek ou Arm. HarmonyOS, HUAWEI, Pura, MateBook et AppGallery sont des marques de Huawei ; Android est une marque de Google LLC ; iOS est une marque d'Apple Inc. Ce dépôt ne contient aucun firmware HUAWEI, aucun logiciel Apple ni aucune image propriétaire Google. Les moteurs téléchargent les firmwares depuis les serveurs officiels de leurs éditeurs, et l'app ne renvoie que vers les sources officielles de firmwares.
