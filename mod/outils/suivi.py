#!/usr/bin/env python3
"""Génère les polices et les dessins du suivi des quêtes (Suivi.java), une version par taille d'interface (1 à 10).

Les mesures sont celles du croquis (1920 de large, taille d'interface 4) ; `facteur` doit rester le même que dans Suivi.java.
Dessins : textures/gui/suivi/signes_<taille>.png, six cases de (42 points + 2 pixels) : rond, « ! », boucle, coche, flèche, chevron.
Blancs : Suivi leur donne la couleur de la quête. fondu.png : un dégradé, pour les fonds qui s'effacent.

  python3 outils/suivi.py                                  dessins et fichiers des polices
  python3 outils/suivi.py --ttf <alegreya-sans-latin-500-normal.woff2>   refait aussi les deux polices suivi_*.ttf (fonttools, brotli)
Demande numpy et pillow.
"""
import json, math, pathlib, sys
import numpy as np
from PIL import Image

MAX = 10
RES = pathlib.Path(__file__).resolve().parent.parent / "src/client/resources/assets/elyndra"
def facteur(e): return e / 4 if e >= 3 else 0.6 if e == 2 else 0.5
def p(v, f): return math.floor(v * f + 0.5)

# ---- polices : nom, fichier, taille au croquis (pixels, taille d'interface 4), chiffres alignés
POLICES = {
    "suivi_titre":  ("marcellus.ttf", 25, None),
    "suivi_nom":    ("alegreya_gras.ttf", 27, "suivi_chiffres_gras.ttf"),
    "suivi_etape":  ("suivi_moyen.ttf", 21, None),
    "suivi_but":    ("suivi_moyen.ttf", 23, None),
    "suivi_compte": ("alegreya_gras.ttf", 23, "suivi_chiffres_gras.ttf"),
    "suivi_loin":   ("alegreya_gras.ttf", 22, "suivi_chiffres_gras.ttf"),
    "suivi_touche": ("alegreya_gras.ttf", 19, "suivi_chiffres_gras.ttf"),
}
for nom, (fichier, taille, chiffres) in POLICES.items():
    for e, G in [(e, G) for G in ("", "g") for e in range(1, MAX + 1)]:
        px = p(taille, facteur(e) * (1.125 if G else 1))
        ttf = lambda n: {"type": "ttf", "file": "elyndra:" + n, "size": px / e, "oversample": e, "shift": [0, 0], "skip": ""}
        l = [ttf(fichier), {"type": "reference", "id": "minecraft:include/default"}]
        if chiffres: l.insert(0, ttf(chiffres))                                     # le premier qui connaît un caractère l'emporte
        if nom != "suivi_titre": l.insert(0, {"type": "space", "advances": {" ": round(px * .18 / e, 4)}})
        (RES / "font" / f"{nom}_{e}{G}.json").write_text(json.dumps({"providers": l}, indent=1) + "\n")

if "--ttf" in sys.argv:
    from fontTools.ttLib import TTFont
    from fontTools import subset
    def chiffres_alignes(t):
        for tab in t["cmap"].tables:
            for c in "0123456789":
                n = tab.cmap.get(ord(c))
                if n and n + ".lf" in t.getGlyphOrder(): tab.cmap[ord(c)] = n + ".lf"
        return t
    def garder(t, codes, sortie):
        o = subset.Options(); o.layout_features = []; o.name_IDs = [0, 1, 2, 13, 14]; o.hinting = True
        s = subset.Subsetter(o); s.populate(unicodes=codes); s.subset(t); t.flavor = None; t.save(RES / "font" / sortie)
    garder(chiffres_alignes(TTFont(RES / "font/alegreya_gras.ttf")), [ord(c) for c in "0123456789"], "suivi_chiffres_gras.ttf")
    t = chiffres_alignes(TTFont(sys.argv[sys.argv.index("--ttf") + 1]))
    # Minecraft arrondit chaque lettre au pixel et ne rapproche pas les paires (« Ta », « rv ») : sans ça, les lignes sont plus larges qu'au croquis
    for n, (avance, g) in list(t["hmtx"].metrics.items()): t["hmtx"].metrics[n] = (max(0, avance - 9), g)
    garder(t, sorted(t.getBestCmap()), "suivi_moyen.ttf")

# ---- dessins, calculés huit fois plus fins puis réduits
S = 8
def segment(x, y, a, b):
    dx, dy = b[0] - a[0], b[1] - a[1]
    t = np.clip(((x - a[0]) * dx + (y - a[1]) * dy) / (dx * dx + dy * dy), 0, 1)
    return np.hypot(x - a[0] - t * dx, y - a[1] - t * dy)
def polygone(x, y, pts):
    d = np.zeros(x.shape, bool)
    for (x1, y1), (x2, y2) in zip(pts, pts[1:] + pts[:1]):
        if y1 != y2: d ^= ((y1 > y) != (y2 > y)) & (x < (x2 - x1) * (y - y1) / (y2 - y1) + x1)
    return d
def arc(depart, arrivee, r, n=48):                                     # grand arc, dans le sens inverse des aiguilles (SVG : a r r 0 1 0)
    (x1, y1), (x2, y2) = depart, arrivee
    mx, my, dx, dy = (x1 + x2) / 2, (y1 + y2) / 2, x2 - x1, y2 - y1
    d = math.hypot(dx, dy); h = math.sqrt(r * r - d * d / 4)
    cx, cy = min(((mx + s * h * dy / d, my - s * h * dx / d) for s in (1, -1)))   # le centre est à gauche
    a, b = math.atan2(y1 - cy, x1 - cx), math.atan2(y2 - cy, x2 - cx)
    if b > a: b -= 2 * math.pi
    return [(cx + r * math.cos(a + (b - a) * i / n), cy + r * math.sin(a + (b - a) * i / n)) for i in range(n + 1)]
def trace(x, y, pts, l): return np.minimum.reduce([segment(x, y, a, b) for a, b in zip(pts, pts[1:])]) <= l / 2

dossier = RES / "textures/gui/suivi"
dossier.mkdir(parents=True, exist_ok=True)
BLEND = '{"texture": {"blur": true, "clamp": true}}\n'
for e, G in [(e, G) for G in ("", "g") for e in range(1, MAX + 1)]:
    f = facteur(e) * (1.125 if G else 1); m = p(42, f); c = m + 2
    im = np.zeros((c, c * 6, 4), np.uint8); im[..., :3] = 255
    g = (np.arange(c * S) + .5) / S - c / 2                            # pixels, depuis le milieu de la case
    X, Y = np.meshgrid(g / f, g / f)
    x, y = X * (42 * f / m) + 21, Y * (42 * f / m) + 21
    r = np.hypot(x - 21, y - 21)
    def poser(i, a): im[:, i * c:(i + 1) * c, 3] = np.round(a.reshape(c, S, c, S).mean((1, 3)) * 255)
    fond = (r <= 20.5).astype(float); poser(0, fond)
    k = (r <= 15.5)[..., None] * np.array([7, 18, 28]) + (r > 15.5)[..., None] * np.array([4, 8, 13])
    im[:, :c, :3] = np.round(k.reshape(c, S, c, S, 3).mean((1, 3)))
    rond = np.where(np.abs(r - 17) <= 1.25, 1.0, np.where(r < 17, .16, 0.0))
    cri = polygone(x, y, [(18.6, 10), (23.4, 10), (22.4, 23), (19.6, 23)]) | (np.hypot(x - 21, y - 30.1) <= 2.6)
    boucle = trace(x, y, arc((29, 17), (29.8, 23.5), 9), 3.5) | trace(x, y, [(30, 11), (30, 17.5), (23.5, 17.5)], 3.5)
    coche = trace(x, y, [(13, 21.5), (18.5, 27), (29.5, 15)], 3.5)
    for i, s in enumerate((cri, boucle, coche)): poser(i + 1, np.maximum(rond, s))
    poser(4, polygone(X + 10, Y + 10, [(10, 1), (17, 18), (10, 14), (3, 18)]).astype(float))
    poser(5, trace(X + 9, Y + 9, [(4, 11.2), (9, 6.2), (14, 11.2)], 2.5).astype(float))
    Image.fromarray(im).save(dossier / f"signes_{e}{G}.png", optimize=True)
    (dossier / f"signes_{e}{G}.png.mcmeta").write_text(BLEND)
im = np.zeros((4, 64, 4), np.uint8); im[..., :3] = 255; im[..., 3] = np.round(np.linspace(0, 255, 64))
Image.fromarray(im).save(dossier / "fondu.png", optimize=True)
(dossier / "fondu.png.mcmeta").write_text(BLEND)
print("polices et dessins du suivi écrits")

# ---- les signes d'Elyndra, les mêmes qu'au-dessus des têtes (marqueurs.png du pack : 11 cases de 64) : nouvelle quête, puis à rendre
SOURCE = Image.open(pathlib.Path(__file__).resolve().parent / "marqueurs.png").convert("RGBA")
for e, G in [(e, G) for G in ("", "g") for e in range(1, MAX + 1)]:
    c = p(42, facteur(e) * (1.125 if G else 1)) + 2; bande = Image.new("RGBA", (6 * c, c))
    for n, k in enumerate((0, 1, 2, 3, 6, 7)):
        m = SOURCE.crop((64 * k, 0, 64 * k + 64, 64)); m = m.crop(m.getbbox())
        h = max(1, round(m.height * (c - 2) / 64)); m = m.convert("RGBa").resize((max(1, round(m.width * h / m.height)), h), Image.LANCZOS).convert("RGBA")
        bande.alpha_composite(m, (n * c + (c - m.width) // 2, (c - m.height) // 2))
    bande.save(dossier / f"marques_{e}{G}.png")
