#!/usr/bin/env python3
"""L'anneau et l'éclat de l'ouverture d'un coffre à clé (EcranOuverture.java). Dessinés par calcul : aucune image d'ailleurs. python3 outils/coffres.py"""
from pathlib import Path
import math
from PIL import Image
D = Path(__file__).resolve().parent.parent / 'src/client/resources/assets/elyndra/textures/gui/tera'
def faire(nom, f, n=256):
    im = Image.new('RGBA', (n, n)); px = im.load()
    for y in range(n):
        for x in range(n):
            u, v = (x + .5) / n * 2 - 1, (y + .5) / n * 2 - 1
            px[x, y] = (255, 255, 255, round(255 * max(0, min(1, f(u, v)))))
    im.save(D / (nom + '.png'), optimize=True)
    (D / (nom + '.png.mcmeta')).write_text('{"texture": {"blur": true, "clamp": true}}\n')
def anneau(u, v):
    r = math.hypot(u, v)
    return math.exp(-((r - .82) / .035) ** 2) + .35 * math.exp(-((r - .74) / .11) ** 2) if r < .99 else 0
def eclat(u, v):
    a, b = abs(u), abs(v)
    bras = lambda s, t: math.exp(-(t / (.012 + .05 * max(0, 1 - s) ** 3)) ** 2) * max(0, 1 - s) ** 1.6
    return bras(a, b) + bras(b, a) + .5 * math.exp(-((a * a + b * b) / .018))
def rai(u, v):
    """Un faisceau qui monte et s'ouvre : étroit et vif en bas, large et doux en haut."""
    h = (1 - v) / 2; l = .22 + .78 * h; a = abs(u) / l
    return 0 if a >= 1 else (math.cos(a * math.pi / 2) ** 1.5) * (1 - h) ** 1.15 * min(1, (1 - abs(v)) * 14)
faire('anneau', anneau); faire('eclat', eclat); faire('faisceau', rai)
