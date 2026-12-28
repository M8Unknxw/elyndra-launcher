# Launcher Elyndra

Le launcher officiel du serveur Minecraft **Elyndra** (Minecraft 26.2, Fabric). Il installe le modpack, le garde à jour, installe Java tout seul et mène directement au serveur.

Site : https://elyndramc.fr

## Installer

Télécharge `Elyndra-Setup-x.y.z.exe` dans les [Releases](https://github.com/M8Unknxw/elyndra-launcher/releases) et lance-le. Le launcher se met ensuite à jour tout seul.

## Download (English)

Elyndra Launcher is a free, open-source (MIT) Windows launcher for the French Minecraft RPG server Elyndra. Download `Elyndra-Setup-x.y.z.exe` from the [Releases](https://github.com/M8Unknxw/elyndra-launcher/releases); it then updates itself.

The launcher is not code-signed yet, so Windows may show a warning the first time you run it. See [how releases are built](CODE_SIGNING.md) and the [privacy policy](https://elyndramc.fr/confidentialite).

## Comment ça marche

| Où | Quoi |
|---|---|
| `distribution/source.json` | La liste du modpack : version de Minecraft et de Fabric, mods et shaders (identifiants Modrinth). |
| `distribution/fichiers/` | Réglages imposés : remis à l'identique à chaque lancement (menu FancyMenu, etc.). |
| `distribution/premiers/` | Réglages de départ : posés une seule fois, le joueur peut ensuite les changer (options, serveurs, shaders). |
| `distribution/distribution.json` | Généré par l'action « Distribution ». Ne pas modifier à la main. |
| `distribution/distribution-equipe.json` | Généré en même temps : la même liste, avec le mod Elyndra à l'essai (`distribution/mods-equipe/`) s'il y en a un. |
| `app/` | L'interface du launcher. `app/assets/js/scripts/elyndra.js` relie l'écran principal au site. |
| `decors/` | Le village de Noël, construit et photographié dans le vrai Minecraft. Ses captures deviennent le fond (`app/assets/elyndra/img/noel/`, `elyndra-noel.js`). |

Les mods sont **toujours téléchargés depuis Modrinth**, jamais hébergés ici.

### Changer le modpack

1. Modifier `distribution/source.json` (ou les fichiers de `distribution/fichiers/` et `distribution/premiers/`).
2. Pousser sur `main` : l'action « Distribution » refait `distribution.json`. Les joueurs reçoivent la mise à jour au prochain lancement.
3. Pour reprendre les dernières versions des mods sans rien changer : onglet Actions, « Distribution », « Run workflow ».

### Publier une nouvelle version du launcher

1. Changer `version` dans `package.json` et `package-lock.json` (ex. `1.0.3`), écrire les notes de la version dans `notes-de-version/1.0.3.md` (voir `notes-de-version/LISEZMOI.md`), puis pousser sur `main`.
2. Onglet Actions, « Launcher », « Run workflow », cocher « publier » (et « obligatoire » seulement pour une mise à jour urgente).
3. L'action construit le `.exe` et le publie dans les Releases. Les launchers installés se mettent à jour seuls.

## Le mod Elyndra (`mod/`)

Mod Fabric côté joueur (rien à installer sur le serveur Paper), sous licence MIT (voir `mod/LICENSE` : le nom Elyndra, le logo et les images n'en font pas partie). Pour l'instant : l'écran des notes de mise à jour (touche N ou `/patchnote`, ouvert tout seul à l'arrivée sur Elyndra quand une note est nouvelle). Les notes viennent des actualités « Mise à jour » du site. Dans l'inventaire et à l'établi : tous les crafts d'Elyndra (`Crafts.java`), lus sur le site (`/assets/crafts/`, fabriqués avec l'Encyclopédie) ; c'est un livre, il ne déplace aucun objet et n'envoie rien au serveur. À l'entrée, le mod donne sa version au serveur d'Elyndra quand il la demande. En jeu, l'équipe d'Elyndra peut aussi demander une analyse (`Analyse.java`) : les mods chargés, les packs de textures activés (nom et description), le shader, et si l'on voit au travers de la pierre (`Roches.java` : c'est la forme dessinée qui compte, pas le nom du pack), rien d'autre du PC, et jamais à un autre serveur.

- Chaque envoi dans `mod/` lance l'action « Mod » : compilation, puis un vrai Minecraft 26.2 sans écran ouvre l'écran et prend des captures (branche `captures`, avec le jar d'essai).
- Pour le donner aux joueurs : onglet Actions, « Mod », « Run workflow », cocher « publier ». Le jar part dans `distribution/mods/` et le modpack est régénéré.
- Pour l'essayer avant : cocher « equipe » à la place. Le jar part dans `distribution/mods-equipe/` et seuls les launchers avec l'accès équipe le reçoivent (Paramètres > Accès équipe pour le couper). « publier » termine l'essai.
- Pour arrêter un essai sans publier : supprimer le jar de `distribution/mods-equipe/` sur `main`.

## Sécurité

- Aucun mot de passe, jeton ou secret dans ce dépôt (il est public).
- La connexion se fait uniquement par Microsoft. Le launcher ne voit jamais le mot de passe.
- Le jeton Minecraft ne quitte jamais l'ordinateur, sauf vers Mojang. Pour savoir qui joue, le site fait comme un serveur Minecraft : il donne un défi, le launcher l'annonce à Mojang, et le site demande à Mojang qui a répondu. Le site rend alors un laissez-passer signé (30 jours) qui ne sert qu'à lire la fiche du joueur.
- Le launcher est construit uniquement par GitHub Actions à partir de ce dépôt : voir [CODE_SIGNING.md](CODE_SIGNING.md).
- Les mises à jour viennent des Releases de ce dépôt ; le fichier téléchargé est vérifié par son empreinte (sha512) avant l'installation.
- Le launcher n'ouvre que des liens vers le site d'Elyndra, Discord et Modrinth.

## Crédits

Basé sur [Helios Launcher](https://github.com/dscalzi/HeliosLauncher) de Daniel Scalzi, sous licence MIT (voir `LICENSE.txt`), et sur `helios-core` (LGPL-3.0).
Elyndra n'est pas lié à Mojang ni à Microsoft.
