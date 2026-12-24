"""Images de l'écran « Rejoindre Elyndra » (EcranRejoindre.java) : le portail du menu, le cadre, les boutons.

  python3 mod/outils/rejoindre.py

Le portail et les boutons viennent du menu FancyMenu (distribution/fichiers/config/fancymenu/assets) : si le menu change, relancer.
"""
import os
import random
import sys
from PIL import Image, ImageDraw
import numpy as np
from scipy import ndimage as N

RACINE = os.path.dirname(os.path.dirname(os.path.dirname(os.path.abspath(__file__))))
sys.path.insert(0, os.path.join(RACINE, 'outils'))
from poulet import carre, decoupe  # noqa: E402

MENU = os.path.join(RACINE, 'distribution/fichiers/config/fancymenu/assets')
SORTIE = os.path.join(RACINE, 'mod/src/client/resources/assets/elyndra/textures/gui/rejoindre')
os.makedirs(SORTIE, exist_ok=True)


def ecrire(im, nom):
    im.save(os.path.join(SORTIE, nom))


# --- Le portail : mêmes couleurs que le shader du menu (title_screen.txt)
def sans_lisere(im):
    """Donne aux pixels transparents la couleur du bord : étirée et lissée, l'image n'a pas de contour sombre."""
    q = np.array(im.convert('RGBA'))
    _, (j, i) = N.distance_transform_edt(q[..., 3] < 8, return_indices=True)
    q[..., :3] = q[j, i, :3]
    return Image.fromarray(q)


for k in range(1, 5):
    ecrire(sans_lisere(Image.open(os.path.join(MENU, f'tourbillon_{k}.png'))), f'tourbillon_{k}.png')
n = 512
y, x = np.mgrid[:n, :n]
r = np.hypot(x - n / 2 + .5, y - n / 2 + .5) / (n / 2)
melange = lambda a, b, t: a + (b - a) * np.clip(t, 0, 1)[..., None]
violet, prune, nuit = (np.array(c, float) for c in ((90, 36, 176), (52, 20, 109), (17, 11, 32)))
f = r * .68
c = melange(melange(violet, prune, f / .32), nuit, (f - .32) / .36)
c += np.random.default_rng(1).random((n, n, 1)) - .5  # grain : pas de bandes dans le dégradé
ecrire(Image.fromarray(np.clip(np.round(c), 0, 255).astype('uint8')), 'fond.png')
n = 256
y, x = np.mgrid[:n, :n]
r = np.hypot(x - n / 2 + .5, y - n / 2 + .5) / (n / 2)
coeur, halo = np.array((241, 226, 255, 255.)), np.array((217, 184, 255, 204.))
ecrire(Image.fromarray(np.round(melange(melange(coeur, halo, (r - .15) / .3), np.array((217, 184, 255, 0.)), (r - .45) / .55)).astype('uint8')), 'lueur.png')


# --- Le cadre, dans le style des boutons du menu
def panneau(w, h, clair=0, coins=True, al=238):
    rnd = random.Random(w * h)
    q = np.zeros((h, w, 4), 'uint8')
    q[...] = (27 + clair, 17 + clair, 49 + clair * 2, al)
    for _ in range(w * h // 60):
        i, j, l, s = rnd.randrange(w), rnd.randrange(h), rnd.randrange(2, 7), rnd.choice((-4, 5))
        q[j, i:i + l, :3] = (27 + clair + s, 17 + clair + s, 49 + clair * 2 + s * 2)
    im = Image.fromarray(q)
    d = ImageDraw.Draw(im)
    d.rectangle((0, 0, w - 1, h - 1), outline=(10, 6, 20, 255))
    d.rectangle((1, 1, w - 2, h - 2), outline=(92, 66, 150, 255))
    d.line((1, h - 2, w - 2, h - 2), fill=(48, 32, 88, 255))
    d.line((w - 2, 1, w - 2, h - 2), fill=(60, 42, 106, 255))
    if coins:
        b = Image.open(os.path.join(MENU, 'btn_normal.png')).convert('RGBA')
        for (sx, sy), (dx, dy) in zip(((0, 0), (196, 0), (0, 16), (196, 16)), ((0, 0), (w - 4, 0), (0, h - 4), (w - 4, h - 4))):
            for j in range(4):
                for i in range(4):
                    p = b.getpixel((sx + i, sy + j))
                    if p[0] > p[1] > p[2] and p[0] - p[2] > 60:
                        im.putpixel((dx + i, dy + j), p[:3] + (255,))
    return im


cadre = panneau(280, 56)
cadre.paste(panneau(44, 44, 8, False), (6, 6))
ImageDraw.Draw(cadre).line((60, 22, 269, 22), fill=(66, 48, 110, 255))
ecrire(cadre, 'cadre.png')
for a, b in (('normal', 'normal'), ('hover', 'survol'), ('inactif', 'inactif')):
    ecrire(Image.open(os.path.join(MENU, f'btn_{a}.png')).convert('RGBA'), f'bouton_{b}.png')
ecrire(sans_lisere(carre(decoupe(), 256, 0)), 'poulet.png')
