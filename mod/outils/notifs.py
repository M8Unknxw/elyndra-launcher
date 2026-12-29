"""Les dessins des notifications (Notifs.java) : cloche, vote, cadeau, quelqu'un. Blancs, teintés par le mod.
textures/gui/notifs/signes_<taille>.png : quatre cases carrées, une image par taille d'interface, pour rester nettes.  python3 outils/notifs.py"""
from pathlib import Path
from PIL import Image, ImageDraw
D = Path(__file__).parent.parent / 'src/client/resources/assets/elyndra/textures/gui/notifs'; D.mkdir(parents=True, exist_ok=True)
S = 16                                                                     # suréchantillonnage, case de 36 points
def ligne(d, l, w=2.6):
    p = [(x * S, y * S) for x, y in l]; d.line(p, fill=255, width=int(w * S), joint='curve')
    for x, y in p: d.ellipse([x - w * S / 2, y - w * S / 2, x + w * S / 2, y + w * S / 2], fill=255)
def cloche(d):
    d.pieslice([9 * S, 6 * S, 27 * S, 24 * S], 180, 360, fill=255); d.rectangle([9 * S, 15 * S, 27 * S, 24 * S], fill=255)
    d.polygon([(9 * S, 22 * S), (27 * S, 22 * S), (31 * S, 28 * S), (5 * S, 28 * S)], fill=255); d.ellipse([16 * S, 3 * S, 20 * S, 8 * S], fill=255); d.pieslice([14 * S, 26 * S, 22 * S, 34 * S], 0, 180, fill=255)
def vote(d): ligne(d, [(6, 19), (6, 30), (30, 30), (30, 19)]); ligne(d, [(11, 15), (17, 21), (28, 7)], 3.4)
def cadeau(d):
    ligne(d, [(7, 17), (29, 17), (29, 31), (7, 31), (7, 17)]); ligne(d, [(5, 11), (31, 11), (31, 17), (5, 17), (5, 11)]); ligne(d, [(18, 11), (18, 31)])
    ligne(d, [(18, 11), (11, 9), (11, 4), (15, 4), (18, 11), (21, 4), (25, 4), (25, 9), (18, 11)], 2.2)
def quelqu_un(d): d.ellipse([12 * S, 5 * S, 24 * S, 17 * S], fill=255); d.pieslice([6 * S, 19 * S, 30 * S, 45 * S], 180, 360, fill=255)
for e in range(1, 11):
    f = e / 4 if e >= 3 else .6 if e == 2 else .5
    c = max(8, int(36 * f + .5)); im = Image.new('RGBA', (c * 4, c), (255, 255, 255, 0))
    for i, q in enumerate((cloche, vote, cadeau, quelqu_un)):
        m = Image.new('L', (36 * S, 36 * S), 0); q(ImageDraw.Draw(m)); m = m.resize((c, c), Image.LANCZOS)
        t = Image.new('RGBA', (c, c), (255, 255, 255, 255)); t.putalpha(m); im.paste(t, (i * c, 0))
    im.save(D / f'signes_{e}.png', optimize=True); (D / f'signes_{e}.png.mcmeta').write_text('{"texture": {"blur": true, "clamp": true}}\n')
