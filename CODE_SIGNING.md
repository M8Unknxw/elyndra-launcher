# Code signing policy

*Version française plus bas.*

The launcher is not code-signed yet, so Windows may show a warning the first time you run it. Only download it from the [Releases](https://github.com/M8Unknxw/elyndra-launcher/releases) of this repository.

## How releases are built

The Windows launcher is built only by GitHub Actions (`.github/workflows/launcher.yml`) from the public source code of this repository. A release is started by hand by the maintainer (Actions > Launcher > Run workflow > "publier"). No file is built or uploaded from a personal computer.

## Team roles

| Role | Who | What they can do |
| --- | --- | --- |
| Authors | anyone | propose a change (pull request) |
| Reviewers / committers | [@M8Unknxw](https://github.com/M8Unknxw) | merge changes into `main` |
| Publisher | [@M8Unknxw](https://github.com/M8Unknxw) | publish a release |

All members use multi-factor authentication on GitHub.

## What is published

- `Elyndra-Setup-X.Y.Z.exe` (the installer) and the launcher it installs.
- Nothing else: third-party mods are downloaded from Modrinth and keep their authors' files.

## Privacy

This program will not transfer any information to other networked systems unless specifically requested by the user or the person installing or operating it, except for what its normal operation needs:

- **Microsoft and Mojang**: signing in to the Minecraft account (on Microsoft's own page) and checking the account. The game token is only sent to Mojang.
- **The Elyndra website** (`elyndra.strator.gg`): server status, news, the player's profile card (with a pass issued after Mojang's check), and a diagnostic report only if the player chooses to send it.
- **Modrinth, Fabric and GitHub**: downloading mods, Fabric, the modpack files and launcher updates.

Details: [privacy policy](https://elyndra.strator.gg/confidentialite) (in French).

---

# Signature du launcher (version française)

Le launcher n'est pas encore signé : Windows peut afficher un avertissement à la première ouverture. Télécharge-le uniquement dans les [Releases](https://github.com/M8Unknxw/elyndra-launcher/releases) de ce dépôt.

## Construction

Le launcher Windows est construit uniquement par GitHub Actions (`.github/workflows/launcher.yml`), à partir du code public de ce dépôt. Une version est lancée à la main par le mainteneur (Actions > Launcher > Run workflow > « publier »). Aucun fichier n'est construit à la main ni envoyé depuis un ordinateur personnel.

## Rôles

| Rôle | Qui | Ce qu'il peut faire |
| --- | --- | --- |
| Auteurs | toute personne | proposer une modification (pull request) |
| Relecteurs et membres | [@M8Unknxw](https://github.com/M8Unknxw) | accepter une modification dans `main` |
| Responsable des versions | [@M8Unknxw](https://github.com/M8Unknxw) | publier une version |

Tous les membres utilisent l'authentification à deux facteurs sur GitHub.

## Ce qui est publié

- `Elyndra-Setup-X.Y.Z.exe` (l'installateur) et le launcher qu'il installe.
- Rien d'autre : les mods tiers sont téléchargés depuis Modrinth et gardent les fichiers de leurs auteurs.

## Vie privée

Le launcher ne transmet rien à d'autres systèmes, sauf ce qu'il faut pour son fonctionnement normal :

- **Microsoft et Mojang** : la connexion au compte Minecraft (sur la page de Microsoft) et la vérification du compte. Le jeton de jeu ne va que chez Mojang.
- **Le site d'Elyndra** (`elyndra.strator.gg`) : l'état du serveur, les actualités, la fiche du joueur (avec un laissez-passer donné après la vérification de Mojang), et un rapport de diagnostic seulement si le joueur choisit de l'envoyer.
- **Modrinth, Fabric et GitHub** : le téléchargement des mods, de Fabric, des fichiers du modpack et des mises à jour du launcher.

Les détails sont sur la page [Confidentialité](https://elyndra.strator.gg/confidentialite) du site.
