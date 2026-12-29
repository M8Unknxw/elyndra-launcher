#!/usr/bin/env python3
"""Les images du cadre de groupe (Groupe.java), en couleur et en gris (à terre, déconnecté), en deux finesses.
   python3 outils/groupe.py <groupe.webp : le cadre sculpté, 800 × 200> <icones.png : les emblèmes en 26 × 27, ceux des Voies en 15 à 18>
   Demande numpy et pillow."""
import pathlib, sys
import numpy as np
from PIL import Image
RES = pathlib.Path(__file__).resolve().parent.parent / "src/client/resources/assets/elyndra/textures/gui"
def gris(im):
    a = np.array(im).astype(float); a[..., :3] = (a[..., :3] @ [.2126, .7152, .0722])[..., None]; return Image.fromarray(a.round().astype("uint8"))
def petit(im, l, h):                                                       # réduit sans que les bords noircissent
    a = np.array(im).astype(float) / 255; a[..., :3] *= a[..., 3:]
    n = [Image.fromarray(a[..., i].astype("float32")).resize((l, h), Image.LANCZOS) for i in range(4)]
    b = np.clip(np.stack([np.array(x) for x in n], -1), 0, 1); b[..., :3] = np.where(b[..., 3:] > 0, b[..., :3] / np.maximum(b[..., 3:], 1e-6), 0)
    return Image.fromarray((np.clip(b, 0, 1) * 255).round().astype("uint8"))
c = np.array(Image.open(sys.argv[1]).convert("RGBA")); c[:8] = 0; c = Image.fromarray(c)
i = Image.open(sys.argv[2]).convert("RGBA"); amis = Image.open(RES / "sprites/carte/amis.png").convert("RGBA")
y, x = np.mgrid[0:120, 0:120]; rond = np.clip(60.5 - np.hypot(x - 59.5, y - 59.5), 0, 1)
v = Image.new("RGBA", (600, 120))
for n in range(5):                                                         # 0 : Voie inconnue, puis feu, nécro, soin, nature
    s = (amis if n == 0 else i.crop((26 * (14 + n), 0, 26 * (15 + n), 27))).crop((3, 4, 23, 24)).resize((120, 120), Image.NEAREST)
    a = np.array(s).astype(float); a[..., 3] *= rond; v.paste(Image.fromarray(a.astype("uint8")), (120 * n, 0))
D = RES / "groupe"; D.mkdir(exist_ok=True)
for nom, im in (("cadre", c), ("voies", v)):
    for g, q in (("", im), ("_gris", gris(im))):
        q.save(D / f"{nom}{g}.png", optimize=True); petit(q, q.width // 2, q.height // 2).save(D / f"{nom}{g}_petit.png", optimize=True)
