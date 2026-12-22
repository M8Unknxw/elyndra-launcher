# Signature du launcher (code signing policy)

Le launcher Elyndra pour Windows est construit uniquement par GitHub Actions (`.github/workflows/launcher.yml`), à partir du code public de ce dépôt, quand une étiquette `vX.Y.Z` est poussée sur `main`. Aucun fichier n'est construit à la main ni envoyé depuis un ordinateur personnel.

Une fois le projet accepté par SignPath Foundation :

> Free code signing provided by [SignPath.io](https://signpath.io), certificate by [SignPath Foundation](https://signpath.org).

## Rôles

| Rôle | Qui | Ce qu'il peut faire |
| --- | --- | --- |
| Auteurs | toute personne | proposer une modification (pull request) |
| Relecteurs et membres | [@UnknowMyNqme](https://github.com/UnknowMyNqme) | accepter une modification dans `main` |
| Approbateurs | [@UnknowMyNqme](https://github.com/UnknowMyNqme) | approuver chaque demande de signature d'une version |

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
