#!/usr/bin/env python3
"""Génère les polices des lignes du chat (ChatLignes.java) : une par taille de lettre EN PIXELS, pas par taille d'interface.

Le chat a sa propre taille (options du jeu) et le module aussi : ChatLignes prend la police la plus proche et la pose à un pixel pour un pixel, le texte reste net.
`size` vaut donc la taille en pixels et `oversample` 1 : l'ombre et le soulignement du jeu font alors un pixel, comme sur nos croquis.
Pas de renvoi vers la police du jeu : les caractères que la nôtre n'a pas gardent la leur (ChatLignes.connue).

  python3 outils/chat.py
"""
import json, pathlib
TAILLES = [11, 12, 13, 14, 15, 16, 17, 18, 19, 20, 21, 22, 23, 24, 26, 28, 30, 32, 35, 38, 42, 46, 52]     # les mêmes dans ChatLignes.java
dossier = pathlib.Path(__file__).resolve().parent.parent / "src/client/resources/assets/elyndra/font"
for vieux in dossier.glob("chat_*.json"): vieux.unlink()
for nom, fichiers in (("chat_moyen", ["suivi_moyen.ttf"]), ("chat_gras", ["suivi_chiffres_gras.ttf", "alegreya_gras.ttf"])):
    for t in TAILLES:
        l = [{"type": "space", "advances": {" ": round(t * .2, 2), "\u00a0": round(t * .2, 2)}}] + [{"type": "ttf", "file": "elyndra:" + f, "size": t, "oversample": 1, "shift": [0, 0], "skip": ""} for f in fichiers]
        (dossier / f"{nom}_{t}.json").write_text(json.dumps({"providers": l}) + "\n")
print(2 * len(TAILLES), "polices écrites dans", dossier)
