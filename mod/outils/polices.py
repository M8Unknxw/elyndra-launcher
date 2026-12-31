#!/usr/bin/env python3
"""Génère les polices du mod, une par taille d'interface (1 à 10).

Minecraft dessine les lettres d'une police TTF à la taille `size * oversample`, puis les affiche
à `size * taille d'interface`. Si les deux ne sont pas égales, il les réduit ou les agrandit
en sautant des pixels : traits d'épaisseur inégale, lettres en escalier. Avec `oversample` égal
à la taille d'interface, chaque pixel de lettre tombe pile sur un pixel de l'écran.
Le mod choisit la bonne variante à l'ouverture de l'écran (Polices.java).

Lancer après avoir changé une taille ici : python3 outils/polices.py
"""
import json, pathlib

# nom: (fichier, taille, décalage vers le bas, largeur de l'espace ou None pour celle de la police)
# Alegreya Sans a une espace très étroite (0,16 em) et Minecraft n'applique pas le crénage :
# les mots se collent. On l'élargit à 0,25 em, comme dans un navigateur à cette taille.
POLICES = {
    "titre":   ("marcellus.ttf", 22, 10, None),
    "section": ("marcellus.ttf", 13, 3, None),
    "texte":   ("alegreya.ttf", 8.5, 0, 2.1),
    "gras":    ("alegreya_gras.ttf", 8.5, 0, 2.1),
    "rubrique": ("marcellus.ttf", 10, 1, None),          # titres des petits panneaux (crafts)
    "lieu":     ("marcellus.ttf", 6.5, -1, None),        # noms posés sur la grande carte
    "petit":    ("alegreya.ttf", 7, 0, 1.75),
    "chiffre":  ("alegreya.ttf", 7, 0, 1.75),            # coordonnées et distances : chiffres alignés (chiffres.ttf, les « lf » d'Alegreya Sans)
    "petitgras": ("alegreya_gras.ttf", 7, 0, 1.75),
    "croix":   ("alegreya_gras.ttf", 12, 2, None),
}
MAX = 10
dossier = pathlib.Path(__file__).resolve().parent.parent / "src/client/resources/assets/elyndra/font"
for vieux in (x for x in dossier.glob("*.json") if not x.name.startswith(("suivi_", "tera_", "chat_"))):   # celles-là : outils/suivi.py
    vieux.unlink()
for nom, (fichier, taille, dec, espace) in POLICES.items():
    for e in range(1, MAX + 1):
        p = {"providers": [
            {"type": "ttf", "file": "elyndra:" + fichier, "size": taille, "oversample": e, "shift": [0, dec], "skip": ""},
            {"type": "reference", "id": "minecraft:include/default"}]}
        if nom == "chiffre":
            p["providers"].insert(0, {**p["providers"][0], "file": "elyndra:chiffres.ttf"})
        if espace:  # le premier fournisseur qui connaît un caractère l'emporte
            p["providers"].insert(0, {"type": "space", "advances": {" ": espace}})
        (dossier / f"{nom}_{e}.json").write_text(json.dumps(p, indent=1) + "\n")
print(len(POLICES) * MAX, "polices écrites dans", dossier)

# les fenêtres façon TERA (Tera.java) : leurs mesures suivent celles du suivi des quêtes, pas la taille d'interface
def f(e): return e / 4 if e >= 3 else .6 if e == 2 else .5
for nom, fichier, croquis, espace in (("tera_somme", "alegreya_gras.ttf", 54, .18), ("tera_titre", "marcellus.ttf", 31, 0), ("tera_gros", "alegreya_gras.ttf", 36, .18), ("tera_dit", "suivi_moyen.ttf", 31, 0), ("tera_ditgras", "alegreya_gras.ttf", 31, .24), ("tera_nom", "marcellus.ttf", 46, 0)):
    for e, g in [(e, g) for g in ("", "g") for e in range(1, MAX + 1)]:           # « g » : les grandes fenêtres (Suivi.PLUS)
        t = int(croquis * f(e) * (1.125 if g else 1) + .5) / e
        l = [{"type": "ttf", "file": "elyndra:" + fichier, "size": t, "oversample": e, "shift": [0, 0], "skip": ""}, {"type": "reference", "id": "minecraft:include/default"}]
        if espace: l = [{"type": "space", "advances": {" ": t * espace}}, {**l[0], "file": "elyndra:suivi_chiffres_gras.ttf"}] + l
        (dossier / f"{nom}_{e}{g}.json").write_text(json.dumps({"providers": l}) + "\n")
