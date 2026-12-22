# Launcher Elyndra

Le launcher officiel du serveur Minecraft **Elyndra** (Minecraft 26.2, Fabric). Il installe le modpack, le garde à jour, installe Java tout seul et mène directement au serveur.

Site : https://elyndra.strator.gg

## Installer

Télécharge `Elyndra-Setup-x.y.z.exe` dans les [Releases](https://github.com/UnknowMyNqme/elyndra-launcher/releases) et lance-le. Le launcher se met ensuite à jour tout seul.

## Comment ça marche

| Où | Quoi |
|---|---|
| `distribution/source.json` | La liste du modpack : version de Minecraft et de Fabric, mods et shaders (identifiants Modrinth). |
| `distribution/fichiers/` | Réglages imposés : remis à l'identique à chaque lancement (menu FancyMenu, etc.). |
| `distribution/premiers/` | Réglages de départ : posés une seule fois, le joueur peut ensuite les changer (options, serveurs, shaders). |
| `distribution/distribution.json` | Généré par l'action « Distribution ». Ne pas modifier à la main. |
| `app/` | L'interface du launcher. `app/assets/js/scripts/elyndra.js` relie l'écran principal au site. |

Les mods sont **toujours téléchargés depuis Modrinth**, jamais hébergés ici.

### Changer le modpack

1. Modifier `distribution/source.json` (ou les fichiers de `distribution/fichiers/` et `distribution/premiers/`).
2. Pousser sur `main` : l'action « Distribution » refait `distribution.json`. Les joueurs reçoivent la mise à jour au prochain lancement.
3. Pour reprendre les dernières versions des mods sans rien changer : onglet Actions, « Distribution », « Run workflow ».

### Publier une nouvelle version du launcher

1. Changer `version` dans `package.json` (ex. `1.0.1`).
2. Pousser une étiquette du même numéro : `git tag v1.0.1 && git push origin v1.0.1`.
3. L'action « Launcher » construit le `.exe` et le publie dans les Releases. Les launchers installés se mettent à jour seuls.

## Le mod Elyndra (`mod/`)

Mod Fabric côté joueur (rien à installer sur le serveur Paper). Pour l'instant : l'écran des notes de mise à jour (touche N ou `/patchnote`, ouvert tout seul à l'arrivée sur Elyndra quand une note est nouvelle). Les notes viennent des actualités « Mise à jour » du site.

- Chaque envoi dans `mod/` lance l'action « Mod » : compilation, puis un vrai Minecraft 26.2 sans écran ouvre l'écran et prend des captures (branche `captures`, avec le jar d'essai).
- Pour le donner aux joueurs : onglet Actions, « Mod », « Run workflow », cocher « publier ». Le jar part dans `distribution/mods/` et le modpack est régénéré.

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
