# Notes de version du launcher

Un fichier par version : `X.Y.Z.md` (même numéro que `version` dans `package.json`).
L'action « Launcher » refuse de publier si le fichier de la version manque.

Ce texte devient la description de la version sur GitHub (Releases) et s'affiche dans le launcher
(Paramètres > Mises à jour). Écrit pour les joueurs, en français, **court** (choix de Brandon) : quelques
lignes `- ...` sous `## Nouveautés`, `## Améliorations` ou `## Corrections`, une idée par ligne, sans détails.

Ne pas écrire le mot « obligatoire » dans les notes : les launchers 1.0.1 et 1.0.2 s'en servent pour
reconnaître une mise à jour à installer sans attendre. Pour une mise à jour urgente, cocher la case
« obligatoire » de l'action : elle s'occupe de tout.
