"""Les images de l'interface de combat : attaques des quatre Voies, armure, médaillon vide. python3 outils/combat.py <pack elyndra>"""
import json, sys, os
import numpy as np
from PIL import Image
PK = sys.argv[1].rstrip('/') + '/'
G = os.path.join(os.path.dirname(os.path.abspath(__file__)), '../src/client/resources/assets/elyndra/textures/gui/')
D = G + 'combat/'; os.makedirs(D, exist_ok=True)
o = Image.new('RGBA', (64, 16))
for p in json.load(open(PK + 'font/rpg.json'))['providers']:
    if p['type'] != 'bitmap': continue
    for r, l in enumerate(p['chars']):
        for c, ch in enumerate(l):
            if 0xE280 <= ord(ch) <= 0xE283:
                t = Image.open(PK + 'textures/' + p['file'].split(':')[1]).convert('RGBA'); w, h = t.width // len(l), t.height // len(p['chars'])
                o.paste(t.crop((c * w, r * h, c * w + 16, r * h + 16)), (16 * (ord(ch) - 0xE280), 0))
o.save(D + 'attaque.png')
e = Image.open(PK + 'textures/font/hud/etats.png').convert('RGBA').crop((0, 0, 7, 8)); e.save(D + 'armure.png')
m = Image.open(G + 'groupe/cadre.png').convert('RGBA').crop((0, 0, 192, 200)); a = np.asarray(m).copy(); yy, xx = np.mgrid[0:200, 0:192]
a[..., 3] = np.where((np.hypot(xx - 96, yy - 91) < 89) | ((yy > 148) & (abs(xx - 96) < 50)), a[..., 3], 0)
# le milieu est percé dans le cadre du groupe : un fond sombre dessous
f = np.zeros_like(a); f[np.hypot(xx - 96, yy - 91) < 70] = (22, 14, 10, 255)
i = Image.alpha_composite(Image.fromarray(f), Image.fromarray(a)); i.save(D + 'medaillon.png'); i.resize((96, 100), Image.LANCZOS).save(D + 'medaillon_petit.png')
for n in ('medaillon', 'medaillon_petit'): open(D + n + '.png.mcmeta', 'w').write('{"texture":{"blur":true}}')
