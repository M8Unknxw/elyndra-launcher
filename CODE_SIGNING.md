# Code signing policy

*Version française plus bas.*

Free code signing provided by [SignPath.io](https://signpath.io), certificate by [SignPath Foundation](https://signpath.org) (once the project is accepted).

## How releases are built

The Windows launcher is built only by GitHub Actions (`.github/workflows/launcher.yml`) from the public source code of this repository. A release is started by hand by the maintainer (Actions > Launcher > Run workflow > "publier"). No file is built or uploaded from a personal computer.

## Team roles

| Role | Who | What they can do |
| --- | --- | --- |
| Authors | anyone | propose a change (pull request) |
| Reviewers / committers | [@M8Unknxw](https://github.com/M8Unknxw) | merge changes into `main` |
| Approvers | [@M8Unknxw](https://github.com/M8Unknxw) | approve each signing request |

All members use multi-factor authentication on GitHub and on SignPath.

## What is signed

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

Signature de code gratuite fournie par [SignPath.io](https://signpath.io), certificat de [SignPath Foundation](https://signpath.org) (une fois le projet accepté).

## Construction

Le launcher Windows est construit uniquement par GitHub Actions (`.github/workflows/launcher.yml`), à partir du code public de ce dépôt. Une version est lancée à la main par le mainteneur (Actions > Launcher > Run workflow > « publier »). Aucun fichier n'est construit à la main ni envoyé depuis un ordinateur personnel.

## Rôles

| Rôle | Qui | Ce qu'il peut faire |
| --- | --- | --- |
| Auteurs | toute personne | proposer une modification (pull request) |
| Relecteurs et membres | [@M8Unknxw](https://github.com/M8Unknxw) | accepter une modification dans `main` |
| Approbateurs | [@M8Unknxw](https://github.com/M8Unknxw) | approuver chaque demande de signature d'une version |

Tous les membres utilisent l'authentification à deux facteurs sur GitHub et sur SignPath.

## Ce qui est signé

- `Elyndra-Setup-X.Y.Z.exe` (l'installateur) et le launcher qu'il installe.
- Rien d'autre : les mods tiers sont téléchargés depuis Modrinth et gardent la signature de leurs auteurs.

## Vie privée

Le launcher ne transmet rien à d'autres systèmes, sauf ce qu'il faut pour son fonctionnement normal :

- **Microsoft et Mojang** : la connexion au compte Minecraft (sur la page de Microsoft) et la vérification du compte. Le jeton de jeu ne va que chez Mojang.
- **Le site d'Elyndra** (`elyndra.strator.gg`) : l'état du serveur, les actualités, la fiche du joueur (avec un laissez-passer donné après la vérification de Mojang), et un rapport de diagnostic seulement si le joueur choisit de l'envoyer.
- **Modrinth, Fabric et GitHub** : le téléchargement des mods, de Fabric, des fichiers du modpack et des mises à jour du launcher.

Les détails sont sur la page [Confidentialité](https://elyndra.strator.gg/confidentialite) du site.
