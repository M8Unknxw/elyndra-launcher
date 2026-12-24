"""Le poulet du logo, détouré sans rien redessiner : l'icône du launcher, de la fenêtre du jeu et du site.

  python3 outils/poulet.py [dossier du site]     écrit les icônes du launcher et du mod, et celles du site si son dossier est donné

Décision de Brandon (24/12/2026) : poulet entier, sans fond. Le pied droit touche une lettre du logo : on garde son propre trait.
Il ne fait que 239 pixels de large dans le logo. Si l'artiste donne l'original en grand, remplacer decoupe().
"""
import os
import sys
from PIL import Image
import numpy as np
from scipy import ndimage as N

RACINE = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))


def decoupe():
    im = np.array(Image.open(os.path.join(RACINE, 'app/assets/elyndra/img/logo.webp')).convert('RGBA'))
    r, g, b, a = [im[..., i].astype(int) for i in range(4)]
    yy, xx = np.mgrid[:im.shape[0], :im.shape[1]]
    zones, _ = N.label((a > 8) & (xx > 138) & (xx < 384) & (yy > 160) & (yy < 327))
    haut = zones == zones[290, 250]  # le corps, sans les plumes
    jaune = (g > 95) & (b < g * .6) & (r < 235) & (a > 100) & (xx > 165) & (xx < 356) & (yy > 318) & (yy < 367)
    zones, n = N.label(jaune)
    pattes = np.zeros_like(jaune)
    for i in range(1, n + 1):
        m = zones == i
        if m.sum() > 25 and yy[m].min() < 335:
            pattes |= m
    pattes = N.binary_dilation(pattes, iterations=2) & (a > 8) & (yy >= 318)
    tout = haut | pattes
    alpha = np.where(tout, a, 0).astype(float)
    voisin = N.binary_dilation((a > 120) & ~tout & (yy > 318))  # bord coupé contre la lettre : adouci
    alpha = np.where(pattes & ~haut & voisin, alpha * .6, alpha)
    im[..., 3] = alpha.astype('uint8')
    im[alpha == 0] = 0
    p = Image.fromarray(im)
    return p.crop(p.getbbox())


def carre(im, n, marge=.02, fond=None):
    """L'image entière dans un carré de n pixels, réduite en alpha prémultiplié (pas de liseré sombre)."""
    k = n * (1 - 2 * marge) / max(im.size)
    t = max(1, round(im.width * k)), max(1, round(im.height * k))
    q = np.array(im).astype(np.float32)
    q[..., :3] *= q[..., 3:] / 255
    q = np.stack([np.array(Image.fromarray(q[..., i]).resize(t, Image.LANCZOS)) for i in range(4)], -1)
    al = np.clip(q[..., 3:], 0, 255)
    rgb = np.where(al > 0, q[..., :3] * 255 / np.maximum(al, 1), 0)
    petit = Image.fromarray(np.concatenate([np.clip(rgb, 0, 255), al], -1).astype('uint8'))
    o = Image.new('RGBA', (n, n), fond or (0, 0, 0, 0))
    o.alpha_composite(petit, ((n - t[0]) // 2, (n - t[1]) // 2))
    return o


if __name__ == '__main__':
    p = decoupe()
    A = os.path.join(RACINE, 'app/assets')
    TAILLES = (16, 24, 32, 48, 64, 128, 256)
    carre(p, 512).save(os.path.join(RACINE, 'build/icon.png'))
    carre(p, 512).save(os.path.join(A, 'images/SealCircle.png'))
    images = [carre(p, n, 0 if n < 64 else .02) for n in TAILLES]
    images[-1].save(os.path.join(A, 'images/SealCircle.ico'), sizes=[(n, n) for n in TAILLES], append_images=images[:-1])
    carre(p, 32, 0).save(os.path.join(A, 'elyndra/img/icone-32.png'))
    mod = os.path.join(RACINE, 'mod/src/client/resources/assets/elyndra/textures/icone')
    os.makedirs(mod, exist_ok=True)
    for n, i in zip(TAILLES, images):
        i.save(os.path.join(mod, f'{n}.png'))
    if len(sys.argv) > 1:
        S = os.path.join(sys.argv[1], 'assets/img')
        carre(p, 32, 0).save(os.path.join(S, 'icone-32.png'))
        carre(p, 192).save(os.path.join(S, 'icone.png'))
        carre(p, 512).save(os.path.join(S, 'icone-512.png'))
        # Un téléphone remplit le vide en noir et arrondit les coins : là seulement, le fond nuit du site
        nuit = (17, 11, 32, 255)
        with Image.open(os.path.join(S, 'icone-telephone.png')) as i:
            t = i.width
        carre(p, t, .12, nuit).convert('RGB').save(os.path.join(S, 'icone-telephone.png'))
        carre(p, 512, .2, nuit).convert('RGB').save(os.path.join(S, 'icone-512-plein.png'))
