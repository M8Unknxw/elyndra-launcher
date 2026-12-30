#!/usr/bin/env python3
"""Les petits dessins des ambiances de boutique (Ambiance.java), tous blancs : le mod les teinte. python3 outils/ambiances.py (il faut rsvg-convert)."""
import io, math, subprocess
from pathlib import Path
from PIL import Image, ImageFilter
D = Path(__file__).resolve().parent.parent / 'src/client/resources/assets/elyndra/textures/gui/ambiance'
D.mkdir(parents=True, exist_ok=True)
def garder(nom, alpha):
    o = Image.new('RGBA', alpha.size, (255, 255, 255, 0))
    o.putalpha(alpha)
    o.save(D / f'{nom}.png', optimize=True)
    (D / f'{nom}.png.mcmeta').write_text('{"texture": {"blur": true, "clamp": true}}\n')
dents = ' '.join(f'<rect x="58" y="4" width="12" height="22" rx="2" transform="rotate({a} 64 64)"/>' for a in range(0, 360, 36))
spire = 'M' + ' L'.join(f'{64 + (4 + t * 1.55) * math.cos(t * .42):.1f} {64 + (4 + t * 1.55) * math.sin(t * .42):.1f}' for t in range(36))
S = {
 'feuille': '<path d="M12 116C20 60 50 20 116 12 112 76 74 110 26 108L64 62 18 112Z"/>',
 'petale': '<path d="M64 8C104 34 108 84 64 120 20 84 24 34 64 8Z" opacity=".9"/><path d="M64 24V108" stroke="#fff" stroke-width="3"/>',
 'bulle': '<circle cx="64" cy="64" r="52" fill="none" stroke="#fff" stroke-width="6"/><circle cx="64" cy="64" r="50" opacity=".14"/><path d="M34 52A34 34 0 0 1 58 32" fill="none" stroke="#fff" stroke-width="9" stroke-linecap="round"/>',
 'aile': '<path d="M124 66C100 10 40 -4 14 20 0 50 40 70 124 66Z"/><path d="M124 66C80 68 40 78 38 104 56 128 100 110 124 66Z" opacity=".75"/>',
 'copeau': '<path d="M20 90C10 40 60 10 92 34 116 56 92 92 66 82 48 72 58 50 74 56" fill="none" stroke="#fff" stroke-width="13" stroke-linecap="round"/>',
 'rouage': f'<path fill-rule="evenodd" d="M64 18A46 46 0 1 0 64 110 46 46 0 1 0 64 18ZM64 44A20 20 0 1 1 64 84 20 20 0 1 1 64 44Z"/>{dents}',
 'cle': '<path fill-rule="evenodd" d="M64 6A24 24 0 1 0 64 54 24 24 0 1 0 64 6ZM64 19A11 11 0 1 1 64 41 11 11 0 1 1 64 19Z"/><rect x="58" y="50" width="12" height="70" rx="3"/><rect x="66" y="96" width="24" height="10" rx="2"/><rect x="66" y="78" width="17" height="10" rx="2"/>',
 'sceau': '<path fill-rule="evenodd" d="M64 6C78 14 92 8 100 24 118 32 112 48 122 62 114 78 118 92 102 100 94 118 78 112 64 122 48 114 36 118 26 102 8 94 16 78 6 64 14 48 8 34 26 26 34 10 50 14 64 6ZM64 28A36 36 0 1 0 64 100 36 36 0 1 0 64 28Z"/><path d="M64 36L88 46V66C88 82 76 90 64 96 52 90 40 82 40 66V46Z"/>',
 'spirale': f'<path d="{spire}" fill="none" stroke="#fff" stroke-width="7" stroke-linecap="round"/><path d="{spire}" transform="rotate(120 64 64)" fill="none" stroke="#fff" stroke-width="5" opacity=".7"/><path d="{spire}" transform="rotate(240 64 64)" fill="none" stroke="#fff" stroke-width="5" opacity=".5"/>',
 'insigne': '<path fill-rule="evenodd" d="M64 6L112 24V62C112 92 90 112 64 122 38 112 16 92 16 62V24ZM64 34L72 54 94 55 77 69 83 90 64 78 45 90 51 69 34 55 56 54Z"/>',
 'marque': '<path d="M64 8L88 34 64 60 40 34ZM30 40L56 64 30 90 6 64ZM98 40L122 64 98 90 72 64ZM64 68L88 94 64 120 40 94Z"/>',
 'coeur': '<path d="M64 116C20 84 8 60 14 38 22 14 52 12 64 36 76 12 106 14 114 38 120 60 108 84 64 116Z"/>',
}
for nom, corps in S.items():
    svg = f'<svg xmlns="http://www.w3.org/2000/svg" width="128" height="128" viewBox="0 0 128 128" fill="#fff">{corps}</svg>'
    a = Image.open(io.BytesIO(subprocess.run(['rsvg-convert'], input=svg.encode(), capture_output=True, check=True).stdout)).convert('RGBA').split()[3]
    garder(nom, a.filter(ImageFilter.GaussianBlur(2.2)) if nom == 'spirale' else a)
garder('aile2', Image.open(D / 'aile.png').split()[3].transpose(Image.FLIP_LEFT_RIGHT))
# une bouffée de vapeur, et un pan d'aurore (net en bas, qui se perd vers le haut)
v = Image.new('L', (128, 128))
for y in range(128):
    for x in range(128):
        s = 0
        for cx, cy, r in ((64, 70, 46), (42, 62, 32), (86, 56, 34), (62, 42, 30)): s += max(0, 1 - math.hypot(x - cx, y - cy) / r) ** 1.4
        v.putpixel((x, y), int(255 * min(1, s * .7)))
garder('vapeur', v.filter(ImageFilter.GaussianBlur(3)))
v = Image.new('L', (128, 128))
for y in range(128):
    for x in range(128):
        k = y / 127
        v.putpixel((x, y), int(255 * math.sin(math.pi * x / 127) ** 1.6 * (k ** 1.7 if k < .86 else .774 * (1 - k) / .14)))
garder('voile', v)
planche = Image.new('RGB', (15 * 100, 100), (14, 25, 39))
for i, f in enumerate(sorted(D.glob('*.png'))): im = Image.open(f).resize((92, 92)); planche.paste(im, (i * 100 + 4, 4), im)
planche.save('/tmp/planche-ambiances.png')
