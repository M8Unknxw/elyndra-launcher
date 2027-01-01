#!/usr/bin/env python3
"""Fabrique les emojis du chat et les petits signes des grades : images, polices et EmojisDonnees.java.

Dessins : Twemoji (graphismes sous licence CC-BY 4.0, voir textures/emojis/LISEZMOI.txt). Une image par taille EN PIXELS : chaque emoji se pose à un pixel pour un pixel, il reste net.
Ajouter un emoji : une ligne dans LISTE, puis relancer.

  npm pack @twemoji/svg && tar xzf twemoji-svg-*.tgz      (donne le dossier « package »)
  pip install pillow ; apt install librsvg2-bin
  python3 outils/emojis.py chemin/vers/package
"""
import io, json, pathlib, subprocess, sys
from PIL import Image
# emoji, nom (:nom:), raccourcis tapés au clavier
LISTE = """
🙂 sourire :) :-) =)
😃 content :D :-D =D
😄 rire ^^
😂 mdr :')
🤣 ptdr
😆 xd xD XD
😉 clin ;) ;-)
😊 timide
😍 amoureux
😘 bisou :* :-*
🥰 tendresse
😋 miam
😛 langue :p :P :-p :-P
😜 fou ;p ;P
😎 cool
🤩 etoiles
🥳 fete
🤔 hmm
😏 malin
😐 neutre :| :-|
🙄 yeux
😴 dodo
😅 oups
😬 gene
😕 bof :/ :-/
🙁 triste :( :-( =(
😢 larme :'(
😭 pleure ;(
😡 colere >:(
🤬 rage
😱 peur
😮 oh :o :O :-o :-O
😳 rougit
🥺 pitie
🤯 explose
🥶 froid
🥵 chaud
🤢 beurk
🤡 clown
👻 fantome
💀 mort
😈 diable >:) 3:)
🤖 robot
❤ coeur <3
🧡 orange
💛 jaune
💚 vert
💙 bleu
💜 violet
🖤 noir
💔 brise </3
💯 cent
👍 oui
👎 non
👏 bravo
🙌 youpi
🙏 merci
🤝 accord
👋 salut o/
💪 force
👀 regarde
✌ paix
👌 parfait
🤞 chance
🔥 feu
✨ magie
⭐ etoile
🌟 brille
⚡ eclair
💥 boum
❄ neige
🌙 lune
⚔ epees
🛡 bouclier
🏹 arc
🔮 boule
🧪 potion
📜 parchemin
🔑 cle
💎 diamant
💰 or
👑 couronne
🏆 trophee
🎁 cadeau
🐉 dragon
🐺 loup
🦋 papillon
🐔 poule
🍖 viande
🍺 biere
🎉 confettis
🎵 musique
✅ valide
❌ refuse
❓ question
❗ attention
"""
# signes d'une seule couleur, teintés par le mod (grille de 100)
def chemin(d, plus=""): return f'<path d="{d}" fill="#fff" {plus}/>'
SIGNES = [
    chemin("M50 2 L62 38 L98 50 L62 62 L50 98 L38 62 L2 50 L38 38 Z"),                                       # étoile : Divinité
    chemin("M50 4 L90 18 V50 C90 74 72 90 50 98 C28 90 10 74 10 50 V18 Z"),                                 # bouclier : équipe
    chemin("M4 26 L28 50 L50 12 L72 50 L96 26 L86 86 H14 Z"),                                               # couronne : Fondateur
    chemin("M50 4 L92 50 L50 96 L8 50 Z M50 30 L68 50 L50 70 L32 50 Z", 'fill-rule="evenodd"'),             # losange : titre de niveau
    chemin("M54 2 C60 26 88 40 88 66 C88 86 70 98 50 98 C30 98 12 86 12 66 C12 50 22 42 28 30 C32 42 38 46 42 46 C48 34 46 18 54 2 Z"),      # flamme : Éveil
    '<path d="M84 14 C72 62 58 84 36 84 C18 84 10 68 10 52 C10 34 20 18 36 18 C58 18 66 60 90 86" fill="none" stroke="#fff" stroke-width="15" stroke-linecap="round"/>',      # alpha
    '<circle cx="50" cy="50" r="41" fill="none" stroke="#fff" stroke-width="10"/><circle cx="35" cy="41" r="7" fill="#fff"/><circle cx="65" cy="41" r="7" fill="#fff"/><path d="M29 60 C36 76 64 76 71 60" fill="none" stroke="#fff" stroke-width="9" stroke-linecap="round"/>',      # le bouton
]
TAILLES = [14, 16, 18, 20, 22, 24, 26, 28, 32, 36, 40, 44, 48, 56, 64]      # les mêmes dans Emojis.java
CHAMP = [8, 16, 24, 32, 40, 48]                                            # le champ où l'on écrit : huit points, de l'échelle 1 à 6
COLS = 12
racine = pathlib.Path(__file__).resolve().parent.parent
res, source = racine / "src/client/resources/assets/elyndra", pathlib.Path(sys.argv[1])
lignes = [l.split() for l in LISTE.strip().splitlines()]
assert len({l[0] for l in lignes}) == len(lignes) and len({r for l in lignes for r in l[2:]}) == sum(len(l) - 2 for l in lignes) and len({l[1] for l in lignes}) == len(lignes), "un emoji, un nom ou un raccourci en double"
assert all(len(l[0]) == 1 for l in lignes), "un seul caractère par emoji"

def rendre(svg, t):
    return Image.open(io.BytesIO(subprocess.run(["rsvg-convert", "-w", str(t), "-h", str(t)], input=svg, stdout=subprocess.PIPE, check=True).stdout)).convert("RGBA")
def fichier(c):
    for n in (f"{ord(c):x}.svg", f"{ord(c):x}-fe0f.svg"):
        if (source / n).exists(): return (source / n).read_bytes()
    sys.exit(f"pas de dessin pour {c} ({ord(c):x})")
svgs = [fichier(l[0]) for l in lignes]
signes = [f'<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 100 100">{s}</svg>'.encode() for s in SIGNES]
codes = [l[0] for l in lignes]; codes += ["\0"] * (-len(codes) % COLS); debut = len(codes)
codes += [chr(0xE001 + i) for i in range(len(SIGNES))]; codes += ["\0"] * (-len(codes) % COLS)
rangs = ["".join(codes[i:i + COLS]) for i in range(0, len(codes), COLS)]
(res / "textures/emojis").mkdir(parents=True, exist_ok=True)
for v in list((res / "textures/emojis").glob("*.png")) + list((res / "font").glob("emoji_*.json")): v.unlink()
for t in sorted(set(TAILLES + CHAMP)):
    im = Image.new("RGBA", (COLS * t, len(rangs) * t))
    for i, s in enumerate(svgs): im.paste(rendre(s, t - 1), (i % COLS * t, i // COLS * t))          # un pixel d'air à droite et en bas
    k = max(6, round(t * .62)); haut = round((t - k) / 2)
    for i, s in enumerate(signes): n = debut + i; im.paste(rendre(s, k), (n % COLS * t, n // COLS * t + haut))
    im.quantize(256, method=Image.Quantize.FASTOCTREE, dither=Image.Dither.NONE).save(res / f"textures/emojis/{t}.png", optimize=True)
def police(nom, t, h, a):
    (res / f"font/{nom}.json").write_text(json.dumps({"providers": [{"type": "bitmap", "file": f"elyndra:emojis/{t}.png", "height": h, "ascent": a, "chars": rangs}]}) + "\n")
for t in TAILLES: police(f"emoji_{t}", t, t, round(t * .77))                 # centré sur les majuscules de la ligne
for i, t in enumerate(CHAMP): police(f"emoji_champ_{i + 1}", t, 8, 7)
(res / "textures/emojis/LISEZMOI.txt").write_text("Emojis : Twemoji, copyright Twitter, Inc. et autres contributeurs (https://github.com/jdecked/twemoji).\nGraphismes sous licence CC-BY 4.0 : https://creativecommons.org/licenses/by/4.0/\nRedimensionnés et rassemblés par outils/emojis.py. Les signes des grades (dernière rangée) sont dessinés pour Elyndra.\n")
j = lambda s: '"' + s.replace("\\", "\\\\").replace('"', '\\"') + '"'
(racine / "src/client/java/fr/elyndra/client/EmojisDonnees.java").write_text("package fr.elyndra.client;\n\n/** Écrit par outils/emojis.py : l'emoji, son nom, ses raccourcis. Ne pas modifier à la main. */\nfinal class EmojisDonnees {\n\tprivate EmojisDonnees() {}\n\tstatic final String[][] LISTE = {\n"
    + "".join("\t\t{ " + ", ".join(map(j, l)) + " },\n" for l in lignes) + "\t};\n}\n")
print(len(lignes), "emojis,", sum(f.stat().st_size for f in (res / "textures/emojis").glob("*.png")) // 1024, "Ko")
