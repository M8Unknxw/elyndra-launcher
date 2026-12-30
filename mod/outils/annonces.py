#!/usr/bin/env python3
"""Le tableau d'annonces d'Honoré (EcranAnnonces) : planches de bois sombre, fiche de parchemin sombre, punaise dorée. python3 outils/annonces.py
Tout est calculé ici, rien ne vient d'ailleurs. Les planches se répètent ; les autres images sont adoucies à toute taille."""
import math
from pathlib import Path
import numpy as np
from PIL import Image, ImageDraw, ImageFilter
D = Path(__file__).resolve().parent.parent / 'src/client/resources/assets/elyndra/textures/gui/tera'
R = np.random.default_rng(1230)

def bruit(h, w, py, px):
    """Un bruit doux qui se répète. py, px : taille des taches."""
    a = R.random((max(1, h // py), max(1, w // px)))
    im = Image.fromarray((np.tile(a, (3, 3)) * 255).astype('uint8')).resize((3 * w, 3 * h), Image.BICUBIC)
    return np.asarray(im, float)[h:2 * h, w:2 * w] / 255 - .5
def garder(nom, a, clamp=True):
    Image.fromarray(np.clip(a, 0, 255).astype('uint8'), 'RGBA').save(D / f'{nom}.png', optimize=True)
    (D / f'{nom}.png.mcmeta').write_text('{"texture": {"blur": true, "clamp": %s}}\n' % str(clamp).lower())

# ---- quatre planches couchées, veinées, avec leurs clous
W, H, N = 512, 512, 4
p = H // N
v = np.zeros((H, W))
for i in range(N):
    y = np.arange(p)[:, None] / p
    onde = bruit(p, W, 32, 128) * .10
    veine = np.sin((y + onde) * 2 * math.pi * (5 + i % 3) + bruit(p, W, 16, 256) * 5) * .10 + bruit(p, W, 2, 128) * .22 + bruit(p, W, 1, 32) * .06
    bord = np.minimum(np.arange(p), p - 1 - np.arange(p))[:, None]
    v[i * p:(i + 1) * p] = .5 + (R.random() - .5) * .16 + veine - .30 * np.exp(-bord / 3.0) + .10 * np.exp(-np.abs(np.arange(p)[:, None] - 5) / 2.0)
    v[i * p] = v[(i + 1) * p - 1] = .02
v = np.clip(v, 0, 1)[..., None]
bois = np.array([20, 14, 11]) * (1 - v) + np.array([64, 45, 31]) * v
garder('annonces_bois', np.concatenate([bois, np.full((H, W, 1), 255)], 2), clamp=False)

# ---- la fiche : bords un peu rongés, coins usés, taches, un pli
W, H, M = 384, 360, 10
def rive(n, amp):
    t = np.arange(n) / n * 2 * math.pi
    return sum(amp / k * np.sin(k * t + R.random() * 7) for k in (3, 7, 13, 29)) + R.normal(0, .35, n)
g, d, h, b = M + rive(H, 1.7), W - M + rive(H, 1.7), M + rive(W, 1.7), H - M + rive(W, 1.7)
Y, X = np.mgrid[0:H, 0:W].astype(float)
dedans = np.minimum.reduce([X - g[:, None], d[:, None] - X, Y - h[None], b[None] - Y])
a = np.clip(dedans + .5, 0, 1)
t = .55 + bruit(H, W, 60, 64) * .30 + bruit(H, W, 12, 16) * .10 + bruit(H, W, 2, 4) * .05 + (.12 - .24 * Y / H)
t -= .42 * np.exp(-np.clip(dedans, 0, None) / 9) + .10 * np.exp(-np.clip(dedans, 0, None) / 40)
t += .16 * np.exp(-np.abs(dedans - 3.2) / 1.1)
t += .05 * np.exp(-np.abs(Y - H * .47 - 2) / 1.4) - .06 * np.exp(-np.abs(Y - H * .47) / 1.4)
t = np.clip(t, 0, 1)[..., None]
c = np.array([30, 23, 17]) * (1 - t) + np.array([98, 78, 54]) * t
garder('annonces_fiche', np.concatenate([c, a[..., None] * 255], 2))

# ---- son ombre, floue, pour la décoller du bois
o = np.asarray(Image.fromarray((a * 255).astype('uint8')).filter(ImageFilter.GaussianBlur(9)), float)
garder('annonces_ombre', np.concatenate([np.zeros((H, W, 3)), o[..., None]], 2))

# ---- la punaise : une tête d'or bombée, sa lumière et son ombre
n = 96
Y, X = np.mgrid[0:n, 0:n].astype(float) + .5
r = np.hypot(X - 48, Y - 44)
tete = np.clip(30 - r, 0, 1)
lum = np.clip(1 - np.hypot(X - 38, Y - 33) / 46, 0, 1)
c = np.array([92, 58, 16]) * (1 - lum[..., None]) + np.array([255, 226, 140]) * lum[..., None]
creux = np.exp(-((r - 18) / 2.2) ** 2)[..., None]
c = c * (1 - .28 * creux) + np.array([255, 246, 214]) * np.exp(-(np.hypot(X - 38, Y - 33) / 6) ** 2)[..., None] * .8
om = np.clip(1 - np.hypot(X - 52, Y - 53) / 38, 0, 1) ** 1.3 * .75
al = tete + om * (1 - tete)
c = c * (tete / np.maximum(al, 1e-6))[..., None]
garder('annonces_punaise', np.concatenate([c, al[..., None] * 255], 2))

# ---- le tampon « Vendu », penché, l'encre un peu mangée ; un par langue
from PIL import ImageFont
for nom, mot in (('fr', 'VENDU'), ('en', 'SOLD')):
    W, H = 420, 240
    im = Image.new('L', (W * 2, H * 2))
    d = ImageDraw.Draw(im)
    f = ImageFont.truetype(str(D.parents[2] / 'font/marcellus.ttf'), 176 if nom == 'fr' else 190)
    x0, y0, x1, y1 = d.textbbox((0, 0), mot, font=f)
    d.text((W - (x0 + x1) / 2, H - (y0 + y1) / 2), mot, font=f, fill=255, stroke_width=3, stroke_fill=255)
    l, h = (x1 - x0) / 2 + 46, (y1 - y0) / 2 + 40
    d.rounded_rectangle((W - l, H - h, W + l, H + h), 20, outline=255, width=11)
    d.rounded_rectangle((W - l + 19, H - h + 19, W + l - 19, H + h - 19), 10, outline=255, width=4)
    a = np.asarray(im.rotate(11, Image.BICUBIC).resize((W, H), Image.LANCZOS), float) / 255
    use = np.clip(.98 + bruit(H, W, 24, 30) * .9 + bruit(H, W, 2, 2) * .75, .25, 1)
    garder(f'annonces_tampon_{nom}', np.concatenate([np.full((H, W, 1), 226.), np.full((H, W, 1), 74.), np.full((H, W, 1), 50.), (a * use * 255)[..., None]], 2))
